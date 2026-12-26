package forge.screens.match.combos;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

/**
 * Modo mesa del optimizador: tu partida en solitario en una mesa de cuatro contra tres mazos meta (rivales.txt). Cada
 * rival roba su lista y gana cuando arma uno de sus combos con el maná que tiene; los demás jugadores (tú incluido) le
 * responden con lo que tengan en la mano. En tu turno de combo te responden ellos, tu protección los para, y sus
 * frenos (Drannith Magistrate, Opposition Agent...) hay que quitarlos antes. Ganas si tu combo resuelve primero.
 */
class Mesa {
    static final int RONDAS = 12;

    static class Combo {
        final List<Set<String>> piezas = new ArrayList<>(); // cada hueco: las cartas que sirven
        int mana;
    }

    static class Rival {
        String nombre;
        final Set<String> comandantes = new HashSet<>();
        boolean azul, dobla, criaturas;
        double abierto = 0.75;
        int cartas = 99;
        final List<Combo> combos = new ArrayList<>();
        final Map<String, Set<String>> roles = new HashMap<>(); // carta -> roles (tutor, robo, rapido, contra-gratis...)
    }

    final List<Rival> rivales = new ArrayList<>();
    final Map<String, String> defensa = new HashMap<>(); // nombre -> clase

    static Mesa leer(Path rivales, Path defensa) throws IOException {
        Mesa m = new Mesa();
        Rival r = null;
        for (String l : Files.readAllLines(rivales, StandardCharsets.UTF_8)) {
            l = l.trim();
            if (l.isEmpty() || l.startsWith("#")) continue;
            if (l.startsWith("[rival]")) {
                r = new Rival();
                r.nombre = l.substring(7).trim();
                for (String c : r.nombre.split(" / ")) r.comandantes.add(c.trim());
                m.rivales.add(r);
                continue;
            }
            int i = l.indexOf(':');
            if (r == null || i < 0) continue;
            String k = l.substring(0, i).trim(), v = l.substring(i + 1).trim();
            switch (k) {
                case "azul": r.azul = v.equals("si"); break;
                case "dobla": r.dobla = v.equals("si"); break;
                case "criaturas": r.criaturas = v.equals("si"); break;
                case "abierto": r.abierto = Double.parseDouble(v); break;
                case "cartas": r.cartas = Integer.parseInt(v); break;
                case "gana": break; // formato viejo
                case "combo": {
                    Combo c = new Combo();
                    int eq = v.lastIndexOf('=');
                    c.mana = Integer.parseInt(v.substring(eq + 1).trim());
                    for (String hueco : v.substring(0, eq).split(" \\+ ")) {
                        Set<String> s = new HashSet<>();
                        for (String n : hueco.split("\\|")) if (!n.trim().isEmpty()) { s.add(n.trim()); r.roles.computeIfAbsent(n.trim(), x -> new HashSet<>()).add("pieza"); }
                        c.piezas.add(s);
                    }
                    r.combos.add(c);
                    break;
                }
                default:
                    for (String n : v.split(";")) if (!n.trim().isEmpty()) r.roles.computeIfAbsent(n.trim(), x -> new HashSet<>()).add(k);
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

    /** Un rival sentado: su biblioteca, su mano (lo que robó y no gastó) y sus frenos en la mesa. */
    private static class Sentado {
        Rival r;
        int asiento;
        List<String> mazo;
        int robadas;
        final List<String> mano = new ArrayList<>();   // todo lo que tiene (mano y permanentes), sin lo gastado
        final List<String> frenos = new ArrayList<>(); // frenos en la mesa
        int rapido;                                    // maná extra de permanentes que ya bajó
        final List<String> campo = new ArrayList<>();  // esos permanentes
        final List<String> pendientes = new ArrayList<>(); // permanentes de maná bajados este turno (dan desde el próximo)
        int esperar;                                   // ronda desde la que puede volver a intentar su combo

        boolean tiene(String rol, String n) {
            Set<String> s = r.roles.get(n);
            return s != null && s.contains(rol);
        }
    }

    static class Resultado { boolean gana; int ronda = -1; String ganador; }

    Resultado jugar(Solitario.Partida p, long semilla) {
        Random rnd = new Random(semilla * 31 + 7);
        Resultado res = new Resultado();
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
            s.mazo = new ArrayList<>();
            for (String n : s.r.roles.keySet()) if (!s.r.comandantes.contains(n)) s.mazo.add(n);
            while (s.mazo.size() < s.r.cartas) s.mazo.add("");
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
                    int r = tuCombo(p, ronda, mesa, usadas, rnd);
                    if (r == 0) { res.gana = true; res.ronda = ronda; return res; }
                    intento = ronda + r;
                    continue;
                }
                Sentado s = null;
                for (Sentado x : mesa) if (x.asiento == asiento) s = x;
                turnoRival(s, ronda, asiento == 0);
                if (ronda < s.esperar) continue;
                Combo c = puede(s, ronda);
                if (c == null) continue;
                // va por su combo: le responden los demás, y él se defiende con sus contrahechizos
                if (responden(s, mesa, p, ronda, usadas, rnd)) { s.esperar = ronda + 2; continue; }
                res.ganador = s.r.nombre;
                return res;
            }
        }
        return res;
    }

    private static void robar(Sentado s) {
        if (s.robadas >= s.mazo.size()) return;
        String c = s.mazo.get(s.robadas++);
        if (!c.isEmpty()) s.mano.add(c);
    }

    private void turnoRival(Sentado s, int ronda, boolean primero) {
        s.rapido += s.pendientes.size() * (s.r.dobla ? 2 : 1);
        s.campo.addAll(s.pendientes);
        s.pendientes.clear();
        if (ronda > 1 || !primero) robar(s);
        for (String n : new ArrayList<>(s.mano)) if (s.tiene("robo", n)) robar(s);
        for (String n : new ArrayList<>(s.mano)) {
            if (s.tiene("rapido", n)) { s.mano.remove(n); s.pendientes.add(n); }
            else if (ronda >= 2 && (s.tiene("freno-c", n) || s.tiene("freno-e", n) || s.tiene("freno-a", n))) { s.mano.remove(n); s.frenos.add(n); }
        }
    }

    /** El combo que puede hacer este turno (con tutores y maná), o null. Gasta los tutores que use. */
    private Combo puede(Sentado s, int ronda) {
        int rituales = 0, tutores = 0;
        for (String n : s.mano) { if (s.tiene("ritual", n)) rituales++; if (s.tiene("tutor", n) && !s.tiene("pieza", n)) tutores++; }
        int mana = ronda + s.rapido + rituales;
        for (Combo c : s.r.combos) {
            int faltan = faltan(c, s);
            if (faltan > tutores) continue;
            if (mana < c.mana + 2 * faltan) continue;
            int gastar = faltan;
            for (String n : new ArrayList<>(s.mano)) if (gastar > 0 && s.tiene("tutor", n) && !s.tiene("pieza", n)) { s.mano.remove(n); gastar--; }
            return c;
        }
        return null;
    }

    /** Huecos del combo que no tiene (cada carta llena un solo hueco; el comandante siempre está). */
    private static int faltan(Combo c, Sentado s) {
        List<String> libres = new ArrayList<>(s.mano);
        libres.addAll(s.pendientes);
        libres.addAll(s.campo);
        int f = 0;
        for (Set<String> hueco : c.piezas) {
            String usa = null;
            for (String n : hueco) if (s.r.comandantes.contains(n)) { usa = n; break; }
            if (usa != null) continue;
            for (String n : libres) if (hueco.contains(n)) { usa = n; break; }
            if (usa == null) f++; else libres.remove(usa);
        }
        return f;
    }

    /** ¿Alguien para el combo del rival? Los otros rivales con su interacción, y tú con la tuya. */
    private boolean responden(Sentado quien, List<Sentado> mesa, Solitario.Partida p, int ronda, List<String> usadas, Random rnd) {
        List<String[]> respuestas = new ArrayList<>(); // {carta, dueño}
        for (Sentado o : mesa) {
            if (o == quien) continue;
            String c = respuesta(o, false, false, !quien.r.criaturas, rnd);
            if (c != null) { o.mano.remove(c); respuestas.add(new String[] {c, o.r.nombre}); }
        }
        // tú: Silence u Orim's Chant, desvíos, o una quita si su combo usa criaturas (necesitas maná abierto)
        if (rnd.nextDouble() < 0.6) {
            for (String n : disponibles(p, ronda, usadas)) {
                String k = clase(n);
                boolean sirve = n.equals("Silence") || n.equals("Orim's Chant") || "desvia".equals(k)
                        || ("desvia-azul".equals(k) && quien.r.azul) || (k != null && k.startsWith("quita-") && k.contains("c") && quien.r.criaturas);
                if (sirve) { usadas.add(n); respuestas.add(new String[] {n, "tú"}); break; }
            }
        }
        for (String[] x : respuestas) {
            // él se defiende con un contrahechizo suyo
            String suya = respuesta(quien, true, false, false, rnd);
            if (suya != null) { quien.mano.remove(suya); continue; }
            return true;
        }
        return false;
    }

    /** Tu turno de combo. 0 si resuelve; si no, en cuántas rondas lo vuelves a intentar. */
    private int tuCombo(Solitario.Partida p, int ronda, List<Sentado> mesa, List<String> usadas, Random rnd) {
        List<String> mias = disponibles(p, ronda, usadas);
        // 1) frenos en la mesa: hay que quitarlos antes
        boolean frenado = false;
        for (Sentado s : mesa) {
            for (int f = s.frenos.size() - 1; f >= 0; f--) {
                String n = s.frenos.get(f);
                String tipo = s.tiene("freno-c", n) ? "c" : s.tiene("freno-e", n) ? "e" : "a";
                String q = null;
                for (String m : mias) { String c = clase(m); if (c != null && c.startsWith("quita-") && c.substring(6).contains(tipo)) { q = m; break; } }
                if (q != null) { mias.remove(q); usadas.add(q); s.frenos.remove(f); }
                else if (n.equals("Aven Mindcensor") && rnd.nextBoolean()) { /* esta vez la búsqueda sale igual */ }
                else frenado = true;
            }
        }
        if (frenado) return 1;
        // 2) sus respuestas: cada rival usa como mucho una
        boolean rejilla = false;
        for (String n : disponibles(p, ronda - 1, new ArrayList<>())) if ("rejilla".equals(clase(n)) && !usadas.contains(n)) rejilla = true;
        boolean sinContra = false, escudo = false;
        String silencio = null;
        for (String n : mias) if ("silencio".equals(clase(n))) { silencio = n; break; }
        List<Sentado> orden = new ArrayList<>(mesa);
        Collections.shuffle(orden, rnd);
        if (silencio != null) {
            // la protección primero: solo un contrahechizo la para
            mias.remove(silencio); usadas.add(silencio);
            for (Sentado s : orden) {
                String c = respuesta(s, true, rejilla, false, rnd);
                if (c == null) continue;
                s.mano.remove(c);
                if (negar(s, mias, usadas)) continue;
                return 2; // te contrarrestaron la Silence y luego el combo
            }
            return 0;
        }
        for (Sentado s : orden) {
            String c = respuesta(s, false, rejilla, false, rnd);
            if (c == null) continue;
            s.mano.remove(c);
            boolean esContra = s.tiene("contra", c) || s.tiene("contra-gratis", c) || s.tiene("contra-nocriatura", c) || s.tiene("contra-nocriatura-gratis", c);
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
            return 2; // te pararon: rearmas en un par de turnos
        }
        return 0;
    }

    /**
     * La respuesta que usa un rival, o null. soloContra: un contrahechizo. noCriatura: el hechizo clave no es una
     * criatura (Swan Song y Force of Negation sirven siempre).
     */
    private static String respuesta(Sentado s, boolean soloContra, boolean rejilla, boolean noCriatura, Random rnd) {
        String mejor = null;
        boolean abierto = rnd.nextDouble() < s.r.abierto;
        for (String c : s.mano) {
            Set<String> rs = s.r.roles.get(c);
            if (rs == null) continue;
            String tipo = null;
            for (String t : rs) if (t.startsWith("contra") || t.startsWith("quita")) tipo = t;
            if (tipo == null) continue;
            if (soloContra && !tipo.startsWith("contra")) continue;
            boolean gratis = tipo.endsWith("gratis");
            if (!gratis && (rejilla || !abierto)) continue;
            if (tipo.startsWith("contra-nocriatura") && !noCriatura && rnd.nextDouble() < 0.6) continue; // tu pieza clave suele ser criatura
            if (mejor == null || gratis) mejor = c;
        }
        return mejor;
    }

    /** ¿Tu protección para el contrahechizo que le tiran a tu Silence? */
    private boolean negar(Sentado s, List<String> mias, List<String> usadas) {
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

    /** Para el informe: en qué ronda gana de media cada rival si nadie más lo para (sin ti en la mesa). */
    String resumenRivales(int partidas) {
        StringBuilder sb = new StringBuilder();
        for (Rival r : rivales) {
            int suma = 0, ganan = 0;
            for (int i = 0; i < partidas; i++) {
                Random rnd = new Random(i * 7919L + 3);
                Sentado s = new Sentado();
                s.r = r;
                s.mazo = new ArrayList<>();
                for (String n : r.roles.keySet()) if (!r.comandantes.contains(n)) s.mazo.add(n);
                while (s.mazo.size() < r.cartas) s.mazo.add("");
                Collections.shuffle(s.mazo, rnd);
                for (int k = 0; k < 7; k++) robar(s);
                for (int ronda = 1; ronda <= RONDAS; ronda++) {
                    turnoRival(s, ronda, rnd.nextInt(4) == 0);
                    if (puede(s, ronda) != null) { suma += ronda; ganan++; break; }
                }
            }
            sb.append(String.format("%s: arma su combo de media en el turno %.1f (%d%% antes del turno %d)%n", r.nombre,
                    ganan == 0 ? 0.0 : suma / (double) ganan, 100 * ganan / partidas, RONDAS + 1));
        }
        return sb.toString();
    }

    static List<String> lista(String... s) { return Arrays.asList(s); }
}
