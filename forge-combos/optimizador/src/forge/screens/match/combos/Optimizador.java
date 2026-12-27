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
        double media, t3, t4, gana; // gana: % de partidas ganadas en la mesa (modo mesa)
        int n;
        /** Lo que se minimiza: la media del turno, o en modo mesa las partidas que no ganas. */
        double costo() { return mesa != null ? 100 - gana + media / 100 : media; }
        Lista(List<String> c) { cartas = new ArrayList<>(c); Collections.sort(cartas); }
        String clave() { return String.join(";", cartas); }
        @Override public int compareTo(Lista o) { return Double.compare(costo(), o.costo()); }
    }

    Optimizador(Guia g, Catalogo cat, int partidas) {
        this.g = g; this.cat = cat; this.partidas = partidas;
        this.sol = new Solitario(g, cat);
    }

    static Mesa mesa;          // modo mesa: contra tres mazos meta (rivales.txt y defensa.txt)
    static int defensaMinima;  // cartas de interacción o protección que siempre se quedan
    static int defensaMaxima = 99;  // y como mucho (el modelo de mesa premia de más la interacción)
    static int cambiosMaximos = 99; // cartas distintas de tu lista como mucho (con pocas partidas, los cambios de más son suerte)
    static String resumen = "";

    int defensa(List<String> l) {
        int k = 0;
        if (mesa != null) for (String n : l) if (mesa.esDefensa(n) && !cat.cartas.get(n).tierra()) k++;
        return k;
    }

    boolean relevante(String n) {
        String f = Catalogo.nombreForge(n);
        if (mesa != null && mesa.esDefensa(n) && cat.cartas.containsKey(n)) return true;
        Catalogo.Info i = cat.cartas.get(n);
        if (i == null) return false;
        if (i.tierra() || g.cartas().contains(f) || g.tutor(f) != null || g.mana.containsKey(f) || g.turnoExtra.containsKey(f)) return true;
        Carta c = cat.carta(n);
        return c.daMana || c.daManaCriatura;
    }

    void evaluar(Lista l, int n) {
        int[] t = IntStream.range(0, n).parallel().map(i -> {
            long sem = 1000003L * i + 17;
            if (mesa == null) return sol.partida(l.cartas, sem);
            Solitario.Partida p = sol.jugar(l.cartas, sem);
            Mesa.Resultado r = mesa.jugar(p, sem);
            return p.turno + (r.gana ? 1000 : 0);
        }).toArray();
        double s = 0;
        int a3 = 0, a4 = 0, g = 0;
        for (int x : t) { if (x >= 1000) { g++; x -= 1000; } s += x; if (x <= 3) a3++; if (x <= 4) a4++; }
        l.gana = 100.0 * g / n;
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
        Path tandas = Paths.get(a[2]).toAbsolutePath().getParent().resolve("tandas.txt");
        if (Files.exists(tandas)) for (String l : Files.readAllLines(tandas, StandardCharsets.UTF_8)) {
            if (l.matches("^modo:\\s*mesa.*")) {
                Path d = tandas.getParent();
                mesa = Mesa.leer(d.resolve("rivales.txt"), d.resolve("defensa.txt"));
            }
            if (l.matches("^defensa-minima:\\s*\\d+.*")) defensaMinima = Integer.parseInt(l.replaceAll("[^0-9]", ""));
            if (l.matches("^defensa-maxima:\\s*\\d+.*")) defensaMaxima = Integer.parseInt(l.replaceAll("[^0-9]", ""));
            if (l.matches("^cambios-maximos:\\s*\\d+.*")) cambiosMaximos = Integer.parseInt(l.replaceAll("[^0-9]", ""));
        }
        if (mesa != null) {
            System.out.println("Modo mesa: " + mesa.rivales.size() + " mazos rivales, defensa entre " + defensaMinima + " y " + defensaMaxima + ", hasta " + cambiosMaximos + " cambios");
            resumen = mesa.resumenRivales(2000);
            System.out.print(resumen);
        }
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
        System.out.printf("Tu lista: media T%.2f, %.1f%% en T3, %.1f%% en T4, gana %.1f%% (%d partidas, %d cartas para cambiar, %d candidatas)%n",
                suya.media, suya.t3, suya.t4, suya.gana, partidas, base.stream().filter(o::relevante).count(), pool.size());

        // retomar (solo resultados del mismo modo)
        List<Lista> mejores = leer(dir.resolve("mejores.tsv"));
        mejores.removeIf(l -> (mesa != null) != (l.gana >= 0));
        mejores.removeIf(l -> l.n < partidas || !l.cartas.stream().allMatch(cat.cartas::containsKey));
        mejores.removeIf(l -> distintas(base, l.cartas) > cambiosMaximos || o.defensa(l.cartas) > Math.max(defensaMaxima, o.defensa(base))); // límites nuevos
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
            if (o.defensa(nueva) < Math.min(defensaMinima, Math.max(o.defensa(base), defensaMinima))) continue;
            if (o.defensa(nueva) > Math.max(defensaMaxima, o.defensa(base))) continue;
            if (distintas(base, nueva) > cambiosMaximos) continue;
            Lista l = new Lista(nueva);
            if (!vistas.add(l.clave())) continue;
            o.evaluar(l, partidas);
            // si parece la mejor, se confirma con cuatro veces más partidas (con pocas, la suerte engaña)
            if (l.costo() < mejores.get(0).costo()) o.evaluar(l, partidas * 4);
            double d = (l.costo() - actual.costo()) * (mesa != null ? 0.02 : 1);
            if (d < 0 || rnd.nextDouble() < Math.exp(-d / temp)) { actual = l; aceptadas++; }
            guardarMejor(mejores, l);
            if (System.currentTimeMillis() - ultimoGuardado > 120000) {
                guardar(dir, mejores, suya, iter, aceptadas, cat);
                ultimoGuardado = System.currentTimeMillis();
                System.out.printf("%d listas probadas, mejor media T%.2f, gana %.1f%%%n", iter, mejores.get(0).media, mejores.get(0).gana);
            }
        }
        // confirmar las cinco mejores con diez veces más partidas
        for (int i = 0; i < Math.min(5, mejores.size()); i++) o.evaluar(mejores.get(i), partidas * 10);
        o.evaluar(suya, partidas * 10);
        Collections.sort(mejores);
        guardar(dir, mejores, suya, iter, aceptadas, cat);
        System.out.printf("Fin: %d listas probadas. Mejor: media T%.2f, gana %.1f%% (la tuya T%.2f, %.1f%%)%n", iter, mejores.get(0).media, mejores.get(0).gana, suya.media, suya.gana);
    }

    /** Cuántas cartas de la nueva no están en tu lista (contando copias de básicas). */
    static int distintas(List<String> base, List<String> nueva) {
        List<String> resto = new ArrayList<>(base);
        int k = 0;
        for (String n : nueva) if (!resto.remove(n)) k++;
        return k;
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
            Lista l = new Lista(java.util.Arrays.asList(c[c.length - 1].split(";")));
            l.media = Double.parseDouble(c[0]); l.t3 = Double.parseDouble(c[1]); l.t4 = Double.parseDouble(c[2]); l.n = Integer.parseInt(c[3]);
            l.gana = c.length >= 6 ? Double.parseDouble(c[4]) : -1;
            out.add(l);
        }
        Collections.sort(out);
        return out;
    }

    static void guardar(Path dir, List<Lista> mejores, Lista suya, int iter, int aceptadas, Catalogo cat) throws IOException {
        StringBuilder t = new StringBuilder(mesa != null ? "media\tt3\tt4\tpartidas\tgana\tcartas\n" : "media\tt3\tt4\tpartidas\tcartas\n");
        for (Lista l : mejores) {
            if (mesa != null) t.append(String.format("%.3f\t%.1f\t%.1f\t%d\t%.2f\t%s%n", l.media, l.t3, l.t4, l.n, l.gana, l.clave()));
            else t.append(String.format("%.3f\t%.1f\t%.1f\t%d\t%s%n", l.media, l.t3, l.t4, l.n, l.clave()));
        }
        Files.write(dir.resolve("mejores.tsv"), t.toString().getBytes(StandardCharsets.UTF_8));
        StringBuilder md = new StringBuilder(mesa != null ? "# Mejores listas de Rocco (mesa de cuatro contra mazos meta)\n\n" : "# Mejores listas de Rocco (solitario, sin rival)\n\n");
        if (mesa != null) {
            md.append("Rivales (tres al azar en cada partida): ");
            for (int i = 0; i < mesa.rivales.size(); i++) md.append(i > 0 ? ", " : "").append(mesa.rivales.get(i).nombre);
            md.append(".\n\nSolos, sin nadie que los pare:\n\n");
            for (String x : resumen.split("\n")) if (!x.isEmpty()) md.append("- ").append(x).append("\n");
            md.append("\n");
            md.append(String.format("Tu lista: gana el %.1f%% de las partidas en la mesa; en solitario abre línea de media en el turno %.2f (%d partidas).%n%n", suya.gana, suya.media, suya.n));
        } else md.append(String.format("Tu lista: media turno %.2f, %.1f%% de las partidas abre una línea en el turno 3 o antes, %.1f%% en el 4 o antes (%d partidas).%n%n",
                suya.media, suya.t3, suya.t4, suya.n));
        md.append(String.format("En esta tanda: %d listas probadas, %d aceptadas como punto de partida.%n%n", iter, aceptadas));
        int k = 1;
        for (Lista l : mejores) {
            if (k > 10) break;
            List<String> mas = new ArrayList<>(l.cartas), menos = new ArrayList<>(suya.cartas);
            for (String x : suya.cartas) mas.remove(x);
            for (String x : l.cartas) menos.remove(x);
            if (mesa != null) md.append(String.format("## %d. Gana %.1f%% · media turno %.2f · T3 %.1f%% (%d partidas)%n", k++, l.gana, l.media, l.t3, l.n));
            else md.append(String.format("## %d. Media turno %.2f · T3 %.1f%% · T4 %.1f%% (%d partidas)%n", k++, l.media, l.t3, l.t4, l.n));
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
