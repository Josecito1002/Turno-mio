package forge.screens.match.combos;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Una guía de combos leída de un archivo de texto: tutores, formas de matar criaturas propias, maná de cada carta y las
 * líneas con sus pasos. El formato está en forge-combos/FORMATO.md.
 */
public class Guia {
    public String nombre = "";
    public String comandante = "";
    public String ganar = "";
    public final List<Tutor> tutores = new ArrayList<>();
    public final List<Matar> matar = new ArrayList<>();
    public final Map<String, Especial> especiales = new HashMap<>();
    public final Map<String, Mana> mana = new HashMap<>();
    public final List<LineaDef> lineas = new ArrayList<>();
    public static class Copia { public String carta; public int coste; public boolean legendarias; }
    public final List<Copia> copias = new ArrayList<>(); // lo que copia criaturas con habilidad al entrar (Kiki-Jiki, Jolly)
    public final java.util.Map<String, String> turnoExtra = new java.util.LinkedHashMap<>(); // carta → coste (RR, 1RW)
    public final List<GanarDef> formasGanar = new ArrayList<>();
    /** Problemas encontrados al leer (claves desconocidas, números mal escritos...). */
    public final List<String> avisos = new ArrayList<>();

    public static class Tutor {
        public String carta, fuente = "mano", busca = "criatura", a = "campo", paso = "", nota = "";
        public boolean verde, descarta;
        public int fuerzaMax = 99, vmMax = 99;
        public int costeBase;
        public boolean costeConX;
        public String sacrificaOp; // ">=" o "=" (null: no sacrifica)
        public int sacrificaDesplaz;
        public String reinicioCarta, reinicioPaso;
        public String desde = "biblioteca"; // de dónde saca la carta: biblioteca, cementerio o las dos
    }

    public static class Matar {
        public String carta, fuente = "mano", paso = "";
        public int coste;
        public int devuelve = -1;    // devuelve-vm: maná solo para criaturas = valor de maná de la víctima + esto (Metamorphosis: 1)
        public final List<String> requiere = new ArrayList<>();
    }

    public static class Especial {
        public final Set<String> lanzableDesde = new HashSet<>();
        public boolean descartarPrimero, sacrificioDesdeMano;
        public boolean exiliaPorMana; // como Food Chain: exilia una criatura tuya y da su valor + 1 para lanzar criaturas
    }

    public static class Mana {
        public String campo, mano, nota, color;
        public String entra;          // maná que da al entrar al campo por cualquier vía (Rocco, Pod...): número, sticker o enderezar
        public boolean sinGirar;
        public int extraPorElfo;
        public int endereza = -1;
        public boolean unColor;
        public String sacrifica;      // pide sacrificar un permanente de este tipo (Orcish Lumberjack: Forest); sin uno no da maná
        public boolean noEndereza;    // no se endereza en tu enderezo (Grim Monolith, Mana Vault): si está girada, sigue así el próximo turno
        public boolean gratis;        // se usa sin pagar su coste (las guías espirituales se exilian de la mano)       // todo lo que da es de un solo color (Lion's Eye Diamond: tres de un color)     // {N},{T}: endereza otro permanente (Formidable Speaker): repite el mejor maná del campo
    }

    public static class LineaDef {
        public String titulo, resumen = "";
        public final List<String> piezas = new ArrayList<>();
        public int extra;
        public int vidaAhorra, vidaPaga;   // vida: 8 = 4 → pagando 8 de vida (maná pirexiano) pide 4 de maná menos
        public final List<String> requiere = new ArrayList<>();
        public final List<String> pasos = new ArrayList<>();
        public final List<String> notas = new ArrayList<>();
        public final List<String> da = new ArrayList<>(); // lo que deja el combo armado: fichas-prisa, mana-infinito...
    }

    /** Una forma de ganar cuando el combo ya está armado. */
    public static class GanarDef {
        public String titulo, resumen = "";
        public final List<String> necesita = new ArrayList<>(); // cosas que tiene que dar la línea (todas)
        public final List<String> cartas = new ArrayList<>();   // cartas que tienen que estar a tu alcance (todas)
        public final List<String> enJuego = new ArrayList<>();  // en tu mano o en el campo (no sirven en la biblioteca)
        public final List<String> enCampo = new ArrayList<>();  // ya en el campo
        public final List<String> pasos = new ArrayList<>();
        public final List<String> notas = new ArrayList<>();
    }

    public Especial especial(String carta) {
        Especial e = especiales.get(carta);
        return e == null ? new Especial() : e;
    }

    public Tutor tutor(String carta) {
        for (Tutor t : tutores) if (t.carta.equals(carta)) return t;
        return null;
    }

    /** Todas las cartas que nombra la guía: sirve para saber si el mazo del jugador es el de la guía. */
    public Set<String> cartas() {
        Set<String> s = new HashSet<>();
        for (Tutor t : tutores) s.add(t.carta);
        for (LineaDef l : lineas) s.addAll(l.piezas);
        if (!comandante.isEmpty()) s.add(comandante);
        return s;
    }

    private static List<String> lista(String v, String sep) {
        List<String> out = new ArrayList<>();
        for (String s : v.split(sep)) {
            s = s.trim();
            if (!s.isEmpty()) out.add(s);
        }
        return out;
    }

    private int entero(String v, int linea) {
        try {
            return Integer.parseInt(v.trim());
        } catch (NumberFormatException ex) {
            avisos.add("línea " + linea + ": se esperaba un número y dice \"" + v + "\"");
            return 0;
        }
    }

    public static Guia leer(String texto) {
        Guia g = new Guia();
        String tipo = null;
        Object actual = null;
        String[] lineas = texto.replace("\r", "").split("\n");
        for (int i = 0; i < lineas.length; i++) {
            int n = i + 1;
            String l = lineas[i].trim();
            if (l.isEmpty() || l.startsWith("#")) continue;
            if (l.startsWith("[")) {
                int c = l.indexOf(']');
                if (c < 0) { g.avisos.add("línea " + n + ": falta ]"); continue; }
                tipo = l.substring(1, c).trim().toLowerCase();
                String nombre = l.substring(c + 1).trim();
                switch (tipo) {
                    case "tutor": { Tutor t = new Tutor(); t.carta = nombre; g.tutores.add(t); actual = t; break; }
                    case "matar": { Matar m = new Matar(); m.carta = nombre; g.matar.add(m); actual = m; break; }
                    case "carta": { Especial e = g.especiales.computeIfAbsent(nombre, k -> new Especial()); actual = e; break; }
                    case "mana": { Mana m = g.mana.computeIfAbsent(nombre, k -> new Mana()); actual = m; break; }
                    case "linea": case "línea": { LineaDef d = new LineaDef(); d.titulo = nombre; g.lineas.add(d); actual = d; tipo = "linea"; break; }
                    case "ganar": { GanarDef d = new GanarDef(); d.titulo = nombre; g.formasGanar.add(d); actual = d; break; }
                    default: g.avisos.add("línea " + n + ": tipo de bloque desconocido [" + tipo + "]"); actual = null;
                }
                continue;
            }
            int dp = l.indexOf(':');
            if (dp < 0) { g.avisos.add("línea " + n + ": no entiendo \"" + l + "\""); continue; }
            String clave = l.substring(0, dp).trim().toLowerCase();
            String valor = l.substring(dp + 1).trim();
            if (actual == null) {
                switch (clave) {
                    case "guia": case "guía": g.nombre = valor; break;
                    case "comandante": g.comandante = valor; break;
                    case "ganar": g.ganar = valor; break;
                    case "copia":
                        // Kiki-Jiki, Mirror Breaker = 0; The Jolly Balloon Man = 1 legendarias: copian criaturas tuyas del campo
                        for (String p : valor.split(";")) {
                            String[] kv = p.split("=");
                            if (kv.length != 2) continue;
                            String[] w = kv[1].trim().split("\\s+");
                            Copia c = new Copia();
                            c.carta = kv[0].trim();
                            try { c.coste = Integer.parseInt(w[0]); } catch (NumberFormatException ex) { g.avisos.add("línea " + n + ": coste de copia no válido"); }
                            c.legendarias = w.length > 1 && w[1].toLowerCase().startsWith("legendaria");
                            g.copias.add(c);
                        }
                        break;
                    case "turno-extra":
                        // Final Fortune = RR; Chance for Glory = 1RW: hechizos que dan un turno extra
                        for (String p : valor.split(";")) {
                            String[] kv = p.split("=");
                            if (kv.length == 2) g.turnoExtra.put(kv[0].trim(), kv[1].trim().toUpperCase());
                        }
                        break;
                    default: g.avisos.add("línea " + n + ": clave desconocida \"" + clave + "\"");
                }
                continue;
            }
            if (!g.campo(actual, clave, valor, n)) g.avisos.add("línea " + n + ": clave desconocida \"" + clave + "\" en [" + tipo + "]");
        }
        return g;
    }

    private boolean campo(Object o, String clave, String v, int n) {
        if (o instanceof Tutor) {
            Tutor t = (Tutor) o;
            switch (clave) {
                case "fuente": t.fuente = v.toLowerCase(); return true;
                case "a": t.a = v.toLowerCase(); return true;
                case "paso": t.paso = v; return true;
                case "nota": t.nota = v; return true;
                case "descarta": t.descarta = si(v); return true;
                case "desde": t.desde = v.toLowerCase(); return true;
                case "busca":
                    for (String p : v.toLowerCase().split("\\s+")) {
                        if (p.equals("verde")) t.verde = true;
                        else if (p.startsWith("fuerza<=")) t.fuerzaMax = entero(p.substring(8), n);
                        else if (p.startsWith("vm<=")) t.vmMax = entero(p.substring(4), n);
                        else t.busca = p;
                    }
                    return true;
                case "coste": {
                    String c = v.replace(" ", "").toUpperCase();
                    if (c.startsWith("X")) {
                        t.costeConX = true;
                        t.costeBase = c.length() > 1 ? entero(c.substring(1).replace("+", ""), n) : 0;
                    } else t.costeBase = entero(c, n);
                    return true;
                }
                case "sacrifica": {
                    String c = v.replace(" ", "").toLowerCase();
                    if (c.startsWith("vm>=x")) { t.sacrificaOp = ">="; t.sacrificaDesplaz = c.length() > 5 ? entero(c.substring(5).replace("+", ""), n) : 0; }
                    else if (c.startsWith("vm=x")) { t.sacrificaOp = "="; t.sacrificaDesplaz = c.length() > 4 ? entero(c.substring(4).replace("+", ""), n) : 0; }
                    else avisos.add("línea " + n + ": sacrifica debe ser vm>=X-n o vm=X-n");
                    return true;
                }
                case "reinicio": {
                    int b = v.indexOf('|');
                    t.reinicioCarta = (b < 0 ? v : v.substring(0, b)).trim();
                    t.reinicioPaso = b < 0 ? "Usa " + t.reinicioCarta + " para devolver al comandante a tu mano" : v.substring(b + 1).trim();
                    return true;
                }
                default: return false;
            }
        }
        if (o instanceof Matar) {
            Matar m = (Matar) o;
            switch (clave) {
                case "fuente": m.fuente = v.toLowerCase(); return true;
                case "coste": m.coste = entero(v, n); return true;
                case "paso": m.paso = v; return true;
                case "requiere": m.requiere.addAll(lista(v, ";")); return true;
                case "devuelve-vm": m.devuelve = entero(v, n); return true;
                default: return false;
            }
        }
        if (o instanceof Especial) {
            Especial e = (Especial) o;
            switch (clave) {
                case "lanzable-desde": for (String s : lista(v.toLowerCase(), ",")) e.lanzableDesde.add(s); return true;
                case "descartar-primero": e.descartarPrimero = si(v); return true;
                case "sacrificio-desde-mano": e.sacrificioDesdeMano = si(v); return true;
                case "exilia-por-mana": e.exiliaPorMana = si(v); return true;
                default: return false;
            }
        }
        if (o instanceof Mana) {
            Mana m = (Mana) o;
            switch (clave) {
                case "campo": m.campo = v.toLowerCase(); return true;
                case "mano": m.mano = v.toLowerCase(); return true;
                case "sin-girar": m.sinGirar = si(v); return true;
                case "extra-por-elfo": m.extraPorElfo = entero(v, n); return true;
                case "nota": m.nota = v; return true;
                case "entra": m.entra = v.toLowerCase().trim(); return true;
                case "endereza": m.endereza = entero(v, n); return true;
                case "un-color": m.unColor = si(v); return true;
                case "gratis": m.gratis = si(v); return true;
                case "no-endereza": m.noEndereza = si(v); return true;
                case "sacrifica": m.sacrifica = v.trim(); return true;
                case "color": m.color = v.toUpperCase().replaceAll("[^WUBRGC]", ""); return true;
                default: return false;
            }
        }
        if (o instanceof LineaDef) {
            LineaDef d = (LineaDef) o;
            switch (clave) {
                case "resumen": d.resumen = v; return true;
                case "piezas": d.piezas.addAll(lista(v, ";")); return true;
                case "extra": d.extra = entero(v, n); return true;
                case "vida": {
                    String[] p = v.split("=");
                    d.vidaPaga = entero(p[0].trim(), n);
                    if (p.length > 1) d.vidaAhorra = entero(p[1].trim(), n);
                    return true;
                }
                case "requiere": d.requiere.addAll(lista(v, ";")); return true;
                case "paso": d.pasos.add(v); return true;
                case "nota": d.notas.add(v); return true;
                case "da": d.da.addAll(lista(v.toLowerCase(), "[;,]")); return true;
                default: return false;
            }
        }
        if (o instanceof GanarDef) {
            GanarDef d = (GanarDef) o;
            switch (clave) {
                case "resumen": d.resumen = v; return true;
                case "necesita": d.necesita.addAll(lista(v.toLowerCase(), "[;,]")); return true;
                case "cartas": d.cartas.addAll(lista(v, ";")); return true;
                case "en-mano-o-campo": d.enJuego.addAll(lista(v, ";")); return true;
                case "en-campo": d.enCampo.addAll(lista(v, ";")); return true;
                case "paso": d.pasos.add(v); return true;
                case "nota": d.notas.add(v); return true;
                default: return false;
            }
        }
        return false;
    }

    private static boolean si(String v) {
        v = v.trim().toLowerCase();
        return v.equals("si") || v.equals("sí") || v.equals("true") || v.equals("1");
    }

    /** Resumen para mostrar al cargar una guía. */
    public String resumen() {
        Map<String, Integer> m = new LinkedHashMap<>();
        m.put("líneas", lineas.size());
        m.put("tutores", tutores.size());
        m.put("formas de matar", matar.size());
        m.put("formas de ganar", formasGanar.size());
        StringBuilder sb = new StringBuilder(nombre.isEmpty() ? "(sin nombre)" : nombre);
        if (!comandante.isEmpty()) sb.append("\nComandante: ").append(comandante);
        sb.append("\n");
        for (Map.Entry<String, Integer> e : m.entrySet()) sb.append(e.getValue()).append(' ').append(e.getKey()).append(", ");
        sb.setLength(sb.length() - 2);
        if (!avisos.isEmpty()) {
            sb.append("\n\nAvisos:\n");
            for (int i = 0; i < Math.min(8, avisos.size()); i++) sb.append("• ").append(avisos.get(i)).append("\n");
            if (avisos.size() > 8) sb.append("• y ").append(avisos.size() - 8).append(" más");
        }
        return sb.toString().trim();
    }
}
