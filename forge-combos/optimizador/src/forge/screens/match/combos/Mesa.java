package forge.screens.match.combos;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * Modo mesa del optimizador: tu partida en solitario contra tres mazos meta. Los rivales roban de verdad sus listas; en
 * tu turno de combo responden con lo que tengan en la mano (contrahechizos y quitas), y tu protección los para. Los
 * frenos (Drannith Magistrate, Opposition Agent...) hay que quitarlos antes. Cada rival gana en su turno de muerte si
 * no lo frenas. Ganas si tu combo resuelve antes de que gane alguno.
 */
class Mesa {
    static final int RONDAS = 12;

    static class Rival {
        String nombre;
        double gana = 6;
        boolean azul;
        int cartas = 99;
        final List<String[]> interaccion = new ArrayList<>(); // {clase, nombre}
    }

    final List<Rival> rivales = new ArrayList<>();
    final Map<String, String> defensa = new HashMap<>(); // nombre (de Forge) -> clase

    static Mesa leer(Path rivales, Path defensa) throws IOException {
        Mesa m = new Mesa();
        Rival r = null;
        for (String l : Files.readAllLines(rivales, StandardCharsets.UTF_8)) {
            l = l.trim();
            if (l.isEmpty() || l.startsWith("#")) continue;
            if (l.startsWith("[rival]")) { r = new Rival(); r.nombre = l.substring(7).trim(); m.rivales.add(r); continue; }
            int i = l.indexOf(':');
            if (r == null || i < 0) continue;
            String k = l.substring(0, i).trim(), v = l.substring(i + 1).trim();
            switch (k) {
                case "gana": r.gana = Double.parseDouble(v); break;
                case "azul": r.azul = v.equals("si"); break;
                case "cartas": r.cartas = Integer.parseInt(v); break;
                default: for (String n : v.split(";")) if (!n.trim().isEmpty()) r.interaccion.add(new String[] {k, n.trim()});
            }
        }
        for (String l : Files.readAllLines(defensa, StandardCharsets.UTF_8)) {
            l = l.trim();
            if (l.isEmpty() || l.startsWith("#")) continue;
            int i = l.indexOf(':');
            if (i < 0) continue;
            String k = l.substring(0, i).trim();
            for (String n : l.substring(i + 1).split(";")) if (!n.trim().isEmpty()) {
                m.defensa.put(n.trim(), k);
                m.defensa.put(Catalogo.nombreForge(n.trim()), k);
            }
        }
        return m;
    }

    boolean esDefensa(String n) {
        return defensa.containsKey(n) || defensa.containsKey(Catalogo.nombreForge(n));
    }

    private String clase(String n) {
        String c = defensa.get(n);
        return c != null ? c : defensa.get(Catalogo.nombreForge(n));
    }

    /** Un rival en la partida: su mano y lo que ya bajó. */
    private static class Sentado {
        Rival r;
        int asiento;
        int muerte;
        List<String[]> mazo;
        int robadas;
        final List<String[]> mano = new ArrayList<>();
        final List<String[]> frenos = new ArrayList<>(); // en el campo, con la ronda y asiento en que bajaron
        final List<int[]> cuando = new ArrayList<>();
    }

    /** Resultado de una partida en la mesa: si ganaste y en qué ronda (o -1). */
    static class Resultado { boolean gana; int ronda = -1; }

    Resultado jugar(Solitario.Partida p, long semilla) {
        Random rnd = new Random(semilla * 31 + 7);
        Resultado res = new Resultado();
        // asientos: si empiezas eres el 0; si no, uno de los otros
        int yo = p.empiezas ? 0 : 1 + rnd.nextInt(3);
        List<Rival> pool = new ArrayList<>(rivales);
        Collections.shuffle(pool, rnd);
        List<Sentado> mesa = new ArrayList<>();
        int a = 0;
        for (int i = 0; i < 3; i++) {
            if (a == yo) a++;
            Sentado s = new Sentado();
            s.r = pool.get(i % pool.size());
            s.asiento = a++;
            s.muerte = Math.max(3, (int) Math.round(s.r.gana + rnd.nextGaussian() * 1.2));
            s.mazo = new ArrayList<>();
            for (String[] x : s.r.interaccion) s.mazo.add(x);
            while (s.mazo.size() < s.r.cartas) s.mazo.add(null);
            Collections.shuffle(s.mazo, rnd);
            for (int k = 0; k < 7; k++) robar(s);
            mesa.add(s);
        }
        List<String> usadas = new ArrayList<>(); // tu defensa ya gastada
        int intento = p.turno <= Solitario.TURNOS ? p.turno : Integer.MAX_VALUE;
        for (int ronda = 1; ronda <= RONDAS; ronda++) {
            for (int asiento = 0; asiento < 4; asiento++) {
                if (asiento == yo) {
                    if (ronda < intento) continue;
                    List<String> mias = disponibles(p, ronda, usadas);
                    // 1) frenos en la mesa: hay que quitarlos antes
                    boolean frenado = false;
                    for (Sentado s : mesa) {
                        for (int f = s.frenos.size() - 1; f >= 0; f--) {
                            String tipo = s.frenos.get(f)[0].substring(6); // freno-c -> c
                            String q = null;
                            for (String n : mias) { String c = clase(n); if (c != null && c.startsWith("quita-") && c.substring(6).contains(tipo)) { q = n; break; } }
                            if (q != null) { mias.remove(q); usadas.add(q); s.frenos.remove(f); }
                            else if (s.frenos.get(f)[1].equals("Aven Mindcensor") && rnd.nextBoolean()) { /* esta vez la búsqueda sale igual */ }
                            else frenado = true;
                        }
                    }
                    if (frenado) { intento = ronda + 1; continue; }
                    // 2) respuestas: cada rival usa como mucho una
                    boolean rejilla = false;
                    for (String n : disponibles(p, ronda - 1, new ArrayList<>())) if ("rejilla".equals(clase(n)) && !usadas.contains(n)) rejilla = true;
                    boolean sinContra = false, escudo = false;
                    String silencio = null;
                    for (String n : mias) if ("silencio".equals(clase(n))) { silencio = n; break; }
                    boolean resuelve = true;
                    List<Sentado> orden = new ArrayList<>(mesa);
                    Collections.shuffle(orden, rnd);
                    if (silencio != null) {
                        // la protección primero: solo un contrahechizo la para
                        mias.remove(silencio); usadas.add(silencio);
                        boolean parado = false;
                        for (Sentado s : orden) {
                            String[] c = respuesta(s, true, rejilla, rnd);
                            if (c == null) continue;
                            if (!negar(c, s, mias, usadas)) { s.mano.remove(c); parado = true; break; }
                            s.mano.remove(c);
                        }
                        if (!parado) { res.gana = true; res.ronda = ronda; return res; }
                    }
                    for (Sentado s : orden) {
                        String[] c = respuesta(s, false, rejilla, rnd);
                        if (c == null) continue;
                        s.mano.remove(c);
                        boolean esContra = c[0].startsWith("contra");
                        if (esContra && sinContra) continue;
                        if (!esContra && escudo) continue;
                        String usa = null;
                        for (String n : mias) {
                            String k = clase(n);
                            if (esContra && "sincontra".equals(k)) { usa = n; sinContra = true; break; }
                            if (!esContra && "escudo".equals(k)) { usa = n; escudo = true; break; }
                        }
                        if (usa == null) for (String n : mias) {
                            String k = clase(n);
                            if ("desvia".equals(k) || ("desvia-azul".equals(k) && s.r.azul)) { usa = n; break; }
                        }
                        if (usa != null) { mias.remove(usa); usadas.add(usa); continue; }
                        resuelve = false;
                        break;
                    }
                    if (resuelve) { res.gana = true; res.ronda = ronda; return res; }
                    intento = ronda + 2; // te pararon: rearmas en un par de turnos
                    continue;
                }
                Sentado s = null;
                for (Sentado x : mesa) if (x.asiento == asiento) s = x;
                if (ronda > 1 || asiento > 0) robar(s);
                // baja sus frenos desde su turno 2
                if (ronda >= 2) for (int k = s.mano.size() - 1; k >= 0; k--) {
                    String[] c = s.mano.get(k);
                    if (c[0].startsWith("freno")) { s.frenos.add(c); s.mano.remove(k); }
                }
                if (ronda >= s.muerte) {
                    // va a ganar: tu interacción (o la protección de turno) puede frenarlo una vez
                    List<String> mias = disponibles(p, ronda, usadas);
                    String q = null;
                    for (String n : mias) { String c = clase(n); if (c != null && (c.startsWith("quita") || c.equals("silencio") || c.startsWith("desvia"))) { q = n; break; } }
                    if (q != null && rnd.nextDouble() < 0.4) { usadas.add(q); s.muerte = ronda + 2; continue; }
                    return res; // ganó un rival
                }
            }
        }
        return res;
    }

    private static void robar(Sentado s) {
        if (s.robadas >= s.mazo.size()) return;
        String[] c = s.mazo.get(s.robadas++);
        if (c != null) s.mano.add(c);
    }

    /** La respuesta que usa un rival, o null. soloContra: para parar tu Silence. */
    private static String[] respuesta(Sentado s, boolean soloContra, boolean rejilla, Random rnd) {
        String[] mejor = null;
        for (String[] c : s.mano) {
            if (soloContra && !c[0].startsWith("contra")) continue;
            if (c[0].startsWith("freno")) continue;
            boolean gratis = c[0].endsWith("gratis");
            if (!gratis && rejilla) continue;
            if (c[0].startsWith("contra-nocriatura") && rnd.nextDouble() < 0.6) continue; // tu pieza clave suele ser criatura
            if (!gratis && rnd.nextDouble() < 0.25) continue; // sin maná abierto
            if (mejor == null || gratis) mejor = c;
        }
        return mejor;
    }

    /** ¿Tu protección para el contrahechizo que le tiran a tu Silence? */
    private boolean negar(String[] c, Sentado s, List<String> mias, List<String> usadas) {
        for (String n : mias) {
            String k = clase(n);
            if ("sincontra".equals(k) || "desvia".equals(k) || ("desvia-azul".equals(k) && s.r.azul)) { mias.remove(n); usadas.add(n); return true; }
        }
        return false;
    }

    /** Tu defensa a mano (o en el campo) al empezar tu turno de esa ronda, sin la ya gastada. */
    private List<String> disponibles(Solitario.Partida p, int ronda, List<String> usadas) {
        List<String> out = new ArrayList<>();
        int n = p.vistasEn(Math.max(0, ronda));
        List<String> gastadas = new ArrayList<>(usadas);
        for (int i = 0; i < n; i++) {
            String c = p.vistas.get(i);
            if (!esDefensa(c)) continue;
            if (gastadas.remove(c)) continue;
            out.add(c);
        }
        return out;
    }
}
