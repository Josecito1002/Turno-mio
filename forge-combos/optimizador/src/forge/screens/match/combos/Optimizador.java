package forge.screens.match.combos;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.Set;
import java.util.stream.IntStream;

/**
 * Busca la lista de Rocco que abre una línea antes, en promedio, jugando en solitario. Prueba cambios de una o dos
 * cartas sobre la mejor lista que lleva (con recocido simulado para no quedarse en un mínimo local), usa las mismas
 * barajadas para todas las listas (así la comparación es justa) y guarda lo que encuentra para seguir en otra tanda.
 *
 * Solo cambia cartas que el motor sabe usar (tierras, maná, tutores y piezas de la guía). La interacción y la protección
 * de tu lista se quedan fijas: jugando sin rival no sirven y el optimizador las quitaría todas.
 *
 * Uso: java forge.screens.match.combos.Optimizador guia.txt cartas.tsv mazo.txt excluidas.txt carpeta minutos partidas
 */
public class Optimizador {
    final Guia g;
    final Catalogo cat;
    final Solitario sol;
    final int partidas;
    final Set<String> relevantes = new HashSet<>();

    static class Lista implements Comparable<Lista> {
        final List<String> cartas;
        double media, t3, t4;
        int n;
        Lista(List<String> c) { cartas = new ArrayList<>(c); Collections.sort(cartas); }
        String clave() { return String.join(";", cartas); }
        @Override public int compareTo(Lista o) { return Double.compare(media, o.media); }
    }

    Optimizador(Guia g, Catalogo cat, int partidas) {
        this.g = g; this.cat = cat; this.partidas = partidas;
        this.sol = new Solitario(g, cat);
    }

    boolean relevante(String n) {
        String f = Catalogo.nombreForge(n);
        Catalogo.Info i = cat.cartas.get(n);
        if (i == null) return false;
        if (i.tierra() || g.cartas().contains(f) || g.tutor(f) != null || g.mana.containsKey(f) || g.turnoExtra.containsKey(f)) return true;
        Carta c = cat.carta(n);
        return c.daMana || c.daManaCriatura;
    }

    void evaluar(Lista l, int n) {
        int[] t = IntStream.range(0, n).parallel().map(i -> sol.partida(l.cartas, 1000003L * i + 17)).toArray();
        double s = 0;
        int a3 = 0, a4 = 0;
        for (int x : t) { s += x; if (x <= 3) a3++; if (x <= 4) a4++; }
        l.n = n;
        l.media = s / n;
        l.t3 = 100.0 * a3 / n;
        l.t4 = 100.0 * a4 / n;
    }

    static int tierras(Catalogo cat, List<String> l) {
        int k = 0;
        for (String n : l) if (cat.cartas.get(n).tierra()) k++;
        return k;
    }

    public static void main(String[] a) throws IOException {
        Locale.setDefault(Locale.ROOT);
        Guia g = Guia.leer(new String(Files.readAllBytes(Paths.get(a[0])), StandardCharsets.UTF_8));
        Catalogo cat = new Catalogo(a[1]);
        List<String> base = new ArrayList<>();
        for (String l : Files.readAllLines(Paths.get(a[2]), StandardCharsets.UTF_8)) {
            java.util.regex.Matcher m = java.util.regex.Pattern.compile("^\\s*(\\d+)\\s+(.+?)\\s*(\\(.*)?$").matcher(l);
            if (!m.find()) continue;
            String n = m.group(2).trim();
            if (Catalogo.nombreForge(n).equals(g.comandante)) continue;
            int k = Integer.parseInt(m.group(1));
            for (int i = 0; i < k; i++) base.add(n);
        }
        Set<String> excluidas = new HashSet<>();
        for (String l : Files.readAllLines(Paths.get(a[3]), StandardCharsets.UTF_8)) if (!l.trim().isEmpty() && !l.startsWith("#")) excluidas.add(l.trim());
        Path dir = Paths.get(a[4]);
        Files.createDirectories(dir);
        long fin = System.currentTimeMillis() + (long) (Double.parseDouble(a[5]) * 60000);
        int partidas = Integer.parseInt(a[6]);
        Optimizador o = new Optimizador(g, cat, partidas);

        // cartas que se pueden meter: las de las listas de torneo que el motor sabe usar
        List<String> pool = new ArrayList<>();
        for (String n : cat.cartas.keySet()) {
            if (excluidas.contains(n) || Catalogo.nombreForge(n).equals(g.comandante) || !o.relevante(n)) continue;
            pool.add(n);
        }
        Set<String> basicas = new HashSet<>(java.util.Arrays.asList("Forest", "Mountain", "Plains"));
        int t0 = tierras(cat, base);
        int minT = t0 - 4, maxT = t0 + 3;

        Lista suya = new Lista(base);
        o.evaluar(suya, partidas * 4);
        System.out.printf("Tu lista: media T%.2f, %.1f%% en T3, %.1f%% en T4 (%d partidas, %d cartas para cambiar, %d candidatas)%n",
                suya.media, suya.t3, suya.t4, partidas, base.stream().filter(o::relevante).count(), pool.size());

        // retomar
        List<Lista> mejores = leer(dir.resolve("mejores.tsv"));
        mejores.removeIf(l -> l.n < partidas || !l.cartas.stream().allMatch(cat.cartas::containsKey));
        Lista actual = mejores.isEmpty() ? suya : mejores.get(0);
        for (Lista l : mejores.subList(0, Math.min(3, mejores.size()))) o.evaluar(l, partidas * 4); // por si cambió la guía o el motor
        Collections.sort(mejores);
        if (!mejores.isEmpty()) actual = mejores.get(0);
        guardarMejor(mejores, suya);
        guardarMejor(mejores, actual);
        Random rnd = new Random(System.nanoTime());
        long inicio = System.currentTimeMillis();
        int iter = 0, aceptadas = 0;
        Set<String> vistas = new HashSet<>();
        for (Lista l : mejores) vistas.add(l.clave());
        long ultimoGuardado = System.currentTimeMillis();
        while (System.currentTimeMillis() < fin) {
            iter++;
            double avance = (System.currentTimeMillis() - inicio) / (double) Math.max(1, fin - inicio);
            double temp = 0.06 * (1 - avance) + 0.005;
            List<String> nueva = new ArrayList<>(actual.cartas);
            int cambios = rnd.nextDouble() < 0.3 ? 2 : 1;
            boolean ok = true;
            for (int c = 0; c < cambios && ok; c++) {
                List<String> quitables = new ArrayList<>();
                for (String n : nueva) if (o.relevante(n)) quitables.add(n);
                String fuera = quitables.get(rnd.nextInt(quitables.size()));
                String dentro = null;
                for (int k = 0; k < 50 && dentro == null; k++) {
                    String x = pool.get(rnd.nextInt(pool.size()));
                    if (x.equals(fuera) || (nueva.contains(x) && !basicas.contains(x))) continue;
                    dentro = x;
                }
                if (dentro == null) { ok = false; break; }
                nueva.remove(fuera);
                nueva.add(dentro);
            }
            int tt = tierras(cat, nueva);
            if (!ok || tt < minT || tt > maxT) continue;
            Lista l = new Lista(nueva);
            if (!vistas.add(l.clave())) continue;
            o.evaluar(l, partidas);
            // si parece la mejor, se confirma con cuatro veces más partidas (con pocas, la suerte engaña)
            if (l.media < mejores.get(0).media) o.evaluar(l, partidas * 4);
            double d = l.media - actual.media;
            if (d < 0 || rnd.nextDouble() < Math.exp(-d / temp)) { actual = l; aceptadas++; }
            guardarMejor(mejores, l);
            if (System.currentTimeMillis() - ultimoGuardado > 120000) {
                guardar(dir, mejores, suya, iter, aceptadas, cat);
                ultimoGuardado = System.currentTimeMillis();
                System.out.printf("%d listas probadas, mejor media T%.2f%n", iter, mejores.get(0).media);
            }
        }
        // confirmar las cinco mejores con diez veces más partidas
        for (int i = 0; i < Math.min(5, mejores.size()); i++) o.evaluar(mejores.get(i), partidas * 10);
        o.evaluar(suya, partidas * 10);
        Collections.sort(mejores);
        guardar(dir, mejores, suya, iter, aceptadas, cat);
        System.out.printf("Fin: %d listas probadas. Mejor: media T%.2f (la tuya T%.2f)%n", iter, mejores.get(0).media, suya.media);
    }

    static void guardarMejor(List<Lista> mejores, Lista l) {
        for (Lista x : mejores) if (x.clave().equals(l.clave())) { mejores.remove(x); break; }
        mejores.add(l);
        Collections.sort(mejores);
        while (mejores.size() > 30) mejores.remove(mejores.size() - 1);
    }

    static List<Lista> leer(Path p) throws IOException {
        List<Lista> out = new ArrayList<>();
        if (!Files.exists(p)) return out;
        for (String s : Files.readAllLines(p, StandardCharsets.UTF_8)) {
            String[] c = s.split("\t");
            if (c.length < 5 || c[0].equals("media")) continue;
            Lista l = new Lista(java.util.Arrays.asList(c[4].split(";")));
            l.media = Double.parseDouble(c[0]); l.t3 = Double.parseDouble(c[1]); l.t4 = Double.parseDouble(c[2]); l.n = Integer.parseInt(c[3]);
            out.add(l);
        }
        Collections.sort(out);
        return out;
    }

    static void guardar(Path dir, List<Lista> mejores, Lista suya, int iter, int aceptadas, Catalogo cat) throws IOException {
        StringBuilder t = new StringBuilder("media\tt3\tt4\tpartidas\tcartas\n");
        for (Lista l : mejores) t.append(String.format("%.3f\t%.1f\t%.1f\t%d\t%s%n", l.media, l.t3, l.t4, l.n, l.clave()));
        Files.write(dir.resolve("mejores.tsv"), t.toString().getBytes(StandardCharsets.UTF_8));
        StringBuilder md = new StringBuilder("# Mejores listas de Rocco (solitario, sin rival)\n\n");
        md.append(String.format("Tu lista: media turno %.2f, %.1f%% de las partidas abre una línea en el turno 3 o antes, %.1f%% en el 4 o antes (%d partidas).%n%n",
                suya.media, suya.t3, suya.t4, suya.n));
        md.append(String.format("En esta tanda: %d listas probadas, %d aceptadas como punto de partida.%n%n", iter, aceptadas));
        int k = 1;
        for (Lista l : mejores) {
            if (k > 10) break;
            List<String> mas = new ArrayList<>(l.cartas), menos = new ArrayList<>(suya.cartas);
            for (String x : suya.cartas) mas.remove(x);
            for (String x : l.cartas) menos.remove(x);
            md.append(String.format("## %d. Media turno %.2f · T3 %.1f%% · T4 %.1f%% (%d partidas)%n", k++, l.media, l.t3, l.t4, l.n));
            md.append("Entran: ").append(mas.isEmpty() ? "nada" : String.join(", ", new LinkedHashSet<>(mas))).append("\n\n");
            md.append("Salen: ").append(menos.isEmpty() ? "nada" : String.join(", ", new LinkedHashSet<>(menos))).append("\n\n");
        }
        Files.write(dir.resolve("mejores.md"), md.toString().getBytes(StandardCharsets.UTF_8));
        if (!mejores.isEmpty()) {
            // la mejor, lista para importar en Moxfield o en Forge
            StringBuilder dl = new StringBuilder("1 Rocco, Cabaretti Caterer\n");
            java.util.Map<String, Integer> cuenta = new java.util.TreeMap<>();
            for (String c : mejores.get(0).cartas) cuenta.merge(c, 1, Integer::sum);
            for (java.util.Map.Entry<String, Integer> x : cuenta.entrySet()) dl.append(x.getValue()).append(' ').append(x.getKey()).append('\n');
            Files.write(dir.resolve("mejor-lista.txt"), dl.toString().getBytes(StandardCharsets.UTF_8));
        }
    }
}
