package forge.screens.match.combos;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Consejo para el mulligan: juega tus primeros turnos con las 7 cartas que tienes (sin contar robos), bajando una tierra
 * por turno y tus fuentes de maná, y mira en qué turno se abre la primera línea de la guía.
 */
public class ConsejoMulligan {
    public static final int TURNOS = 4;

    public int primerTurno = -1;            // turno en que se abre la primera línea (-1: ninguna en 4 turnos)
    public final List<String> lineas = new ArrayList<>();
    public int[] manaPorTurno = new int[TURNOS + 1];
    public int tierras, fuentes, piezas;
    public String gemaExilia;               // la carta que exilia Gemstone Caverns si no empiezas
    public String usaNota;                  // si la línea solo sale usando Lion's Eye Diamond (o parecida): su nombre
    public String veredicto = "";
    public String corto = "";               // lo que dice el botón
    public final List<String> plan = new ArrayList<>(); // qué hacer cada turno hasta la línea: "T1: baja Forest; lanza Birds..."
    public Linea mejor;                     // la línea que se abre, con sus pasos y cómo pagarlos
    public final List<String> abajo = new ArrayList<>(); // mulligan de Londres: las cartas que conviene poner al fondo

    private final Guia g;

    private ConsejoMulligan(Guia g) { this.g = g; }

    /** e: la mano a evaluar (mano, mando y biblioteca). No se modifica. */
    public static ConsejoMulligan evaluar(Estado e, Guia g) {
        return evaluar(e, g, 0);
    }

    /**
     * nAbajo: cuántas cartas hay que poner al fondo al quedártela (mulligan de Londres). Prueba cada forma de elegirlas
     * y se queda con la que abre una línea antes (y si empatan, con más maná y más piezas).
     */
    public static ConsejoMulligan evaluar(Estado e, Guia g, int nAbajo) {
        if (nAbajo <= 0 || nAbajo >= e.mano.size()) {
            ConsejoMulligan c = new ConsejoMulligan(g);
            c.simular(e, java.util.Collections.emptyList(), TURNOS);
            return c;
        }
        ConsejoMulligan mejor = null;
        List<List<Carta>> opciones = new ArrayList<>();
        combinar(e.mano, nAbajo, 0, new ArrayList<>(), opciones);
        for (List<Carta> fuera : opciones) {
            Estado k = sinCartas(e, fuera);
            ConsejoMulligan c = new ConsejoMulligan(g);
            c.simular(k, java.util.Collections.emptyList(), TURNOS);
            for (Carta x : fuera) c.abajo.add(x.nombre);
            if (mejor == null || c.puntos() > mejor.puntos()) mejor = c;
        }
        return mejor;
    }

    private long puntos() {
        long t = primerTurno > 0 ? 10 - primerTurno : 0;
        int m3 = Math.min(99, manaPorTurno[3]);
        return t * 1000000L + (m3 >= 3 ? 100000L : 0) + piezas * 10000L + m3 * 100L + tierras + fuentes;
    }

    private static void combinar(List<Carta> l, int n, int desde, List<Carta> actual, List<List<Carta>> out) {
        if (actual.size() == n) { out.add(new ArrayList<>(actual)); return; }
        for (int i = desde; i < l.size(); i++) {
            actual.add(l.get(i));
            combinar(l, n, i + 1, actual, out);
            actual.remove(actual.size() - 1);
        }
    }

    /** La misma foto pero sin esas cartas en la mano (van al fondo de la biblioteca: no se roban en estos turnos). */
    private static Estado sinCartas(Estado e, List<Carta> fuera) {
        Estado k = new Estado();
        k.mano.addAll(e.mano);
        for (Carta c : fuera) k.mano.remove(c);
        k.biblioteca.addAll(e.biblioteca);
        k.mando.addAll(e.mando);
        k.cementerio.addAll(e.cementerio);
        k.vida = e.vida;
        k.vocalesSticker = e.vocalesSticker;
        k.empiezas = e.empiezas;
        return k;
    }

    /**
     * Para el optimizador: juega la mano robando robos (uno por turno, desde el turno 2 si empiezas) durante turnos
     * turnos. Devuelve el turno en que se abre la primera línea, o -1.
     */
    public static int jugar(Estado e, Guia g, List<Carta> robos, int turnos) {
        ConsejoMulligan c = new ConsejoMulligan(g);
        c.simular(e, robos, turnos);
        return c.primerTurno;
    }

    private final List<Carta> robados = new ArrayList<>();

    private Guia.Mana datos(Carta c) { return g.mana.get(c.nombre); }

    private boolean esFuente(Carta c) {
        if (c.tierra) return false;
        Guia.Mana m = datos(c);
        if (m != null && m.nota != null) return false; // como Lion's Eye Diamond: descarta la mano, no sirve para planear
        if (m != null && m.campo != null) return !m.campo.trim().equals("0");
        return c.daMana || c.daManaCriatura;
    }

    private int valor(Carta c, int criaturas) {
        Guia.Mana m = datos(c);
        String v = m == null ? null : m.campo;
        if (v == null) return 1;
        switch (v) {
            case "criaturas": return criaturas;
            case "colores": return 2;
            case "mano-rival-3": return 0;
            case "vida-3": return 13; // con 40 de vida
            default:
                try { return Math.max(0, Integer.parseInt(v.trim())); } catch (NumberFormatException ex) { return 1; }
        }
    }

    private void simular(Estado e, List<Carta> robos, int turnos) {
        manaPorTurno = new int[Math.max(turnos, TURNOS) + 1];
        java.util.Iterator<Carta> roba = robos.iterator();
        List<Carta> mano = new ArrayList<>(e.mano);
        List<Carta> campo = new ArrayList<>();
        List<Carta> listas = new ArrayList<>(); // fuentes que ya pueden dar maná
        java.util.Set<String> clave = g.cartas();
        for (Carta c : mano) {
            if (c.tierra) tierras++;
            else if (esFuente(c)) fuentes++;
            if (clave.contains(c.nombre) || g.tutor(c.nombre) != null) piezas++;
        }
        // Gemstone Caverns si no empiezas: entra antes del turno 1 con suerte (cualquier color) exiliando otra carta
        Carta gema = null;
        for (Carta c : mano) if (c.nombre.equals("Gemstone Caverns")) gema = c;
        if (gema != null && !e.empiezas && mano.size() > 1) {
            mano.remove(gema);
            Carta k = copia(gema, false);
            k.suerte = true;
            campo.add(k);
            Carta fuera = null;
            for (Carta c : mano) if (!c.tierra && !clave.contains(c.nombre) && g.tutor(c.nombre) == null && !esFuente(c)) fuera = c;
            if (fuera == null) for (Carta c : mano) if (!clave.contains(c.nombre)) fuera = c;
            if (fuera != null) { mano.remove(fuera); gemaExilia = fuera.nombre; }
        }
        origen.clear();
        java.util.Set<Carta> trabadas = new java.util.HashSet<>(); // Grim Monolith / Mana Vault girados: no se enderezan
        for (int t = 1; t <= turnos; t++) {
            if ((t > 1 || !e.empiezas) && roba.hasNext()) { Carta r = roba.next(); mano.add(r); robados.add(r); }
            listas.clear();
            for (Carta c : campo) { c.mareada = false; if (!trabadas.contains(c)) listas.add(c); } // empieza tu turno: ya no están mareadas
            // baja una tierra (la primera que dé maná; si no, cualquiera)
            Carta tierra = null;
            for (Carta c : mano) if (c.tierra && (tierra == null || valor(c, 0) > valor(tierra, 0))) tierra = c;
            if (tierra != null) { mano.remove(tierra); campo.add(copia(tierra, false)); listas.add(campo.get(campo.size() - 1)); }
            hoy = new StringBuilder();
            if (tierra != null) hoy.append("baja ").append(tierra.nombre);
            int criaturas = 0;
            for (Carta c : campo) if (c.criatura) criaturas++;
            List<String> unidades = new ArrayList<>();
            origen.clear();
            for (Carta c : listas) agregar(unidades, c, valor(c, criaturas));
            manaPorTurno[t] = unidades.size();
            int deOtras = 0, gastado = 0;
            for (Carta c : listas) if (!noEndereza(c)) deOtras += valor(c, criaturas);
            // ¿se abre algo con lo que hay, antes de gastar en fuentes?
            if (probar(e, mano, campo, unidades, t, false) || probar(e, mano, campo, unidades, t, true)) { anotar(t); break; }
            // baja fuentes de maná, de la más barata a la más cara (pagando sus colores)
            List<Carta> fs = new ArrayList<>();
            for (Carta c : mano) if (esFuente(c)) fs.add(c);
            fs.sort(Comparator.comparingInt((Carta c) -> c.vm));
            for (Carta f : fs) {
                if (!mano.contains(f)) continue; // ya se exilió con Chrome Mox
                Carta imp = null;
                if (esImpronta(f)) {
                    imp = impronta(mano, f, unidades);
                    if (imp == null) continue; // sin nada que exiliar no da maná
                }
                List<String> antesU = new ArrayList<>(unidades);
                List<String> antesO = new ArrayList<>(origen);
                String conQue = pagarO(unidades, f.pips, f.vm);
                if (conQue == null) { unidades.clear(); unidades.addAll(antesU); origen.clear(); origen.addAll(antesO); continue; }
                mano.remove(f);
                gastado += f.vm;
                Carta k = copia(f, f.criatura && !sinGirar(f));
                if (imp != null) {
                    mano.remove(imp);
                    k.colores = coloresDe(imp);
                }
                campo.add(k);
                if (!k.mareada) agregar(unidades, k, valor(k, criaturas + (k.criatura ? 1 : 0)));
                if (hoy.length() > 0) hoy.append("; ");
                hoy.append("lanza ").append(f.nombre);
                if (f.vm > 0 && !conQue.isEmpty()) hoy.append(" pagando ").append(conQue);
                if (imp != null) hoy.append(" exiliando ").append(imp.nombre).append(" (da ").append(k.colores).append(")");
                if (k.mareada) hoy.append(" (mareada: da maná el próximo turno)");
            }
            if (probar(e, mano, campo, unidades, t, false) || probar(e, mano, campo, unidades, t, true)) { anotar(t); break; }
            plan.add("T" + t + ": " + (hoy.length() == 0 ? "nada (pasa el turno)" : hoy));
            // si para bajar fuentes hizo falta el maná de un Grim Monolith o Mana Vault, se queda girado
            if (gastado > deOtras) for (Carta c : listas) if (noEndereza(c)) trabadas.add(c);
        }
        if (primerTurno > 0 && primerTurno <= 3) {
            veredicto = "Quédatela: con estas cartas ya se abre una línea en el turno " + primerTurno + ".";
            corto = "Mano: T" + primerTurno + (usaNota != null ? " LED" : "");
        } else if (primerTurno == 4) {
            veredicto = "Buena: se abre una línea en el turno 4 si no te interrumpen.";
            corto = "Mano: T4" + (usaNota != null ? " LED" : "");
        } else if (manaPorTurno[3] < 3) {
            veredicto = "Mulligan: en tu turno 3 solo llegas a ~" + manaPorTurno[3] + " de maná con estas cartas.";
            corto = "Mulligan";
        } else if (tierras + fuentes < 2) {
            veredicto = "Mulligan: muy poco maná (" + tierras + " tierras y " + fuentes + " fuentes).";
            corto = "Mulligan";
        } else if (tierras == 0) {
            veredicto = "Mulligan: sin tierras.";
            corto = "Mulligan";
        } else if (piezas == 0) {
            veredicto = "Floja: tiene maná pero ninguna pieza ni tutor de la guía. Solo si el resto de la mesa es lenta.";
            corto = "Mano floja";
        } else {
            veredicto = "Jugable: no se ve combo en 4 turnos solo con estas cartas, pero tiene maná y " + piezas
                    + (piezas == 1 ? " pieza o tutor" : " piezas o tutores") + ". Depende de lo que robes.";
            corto = "Mano: ?";
        }
    }

    /** Colores que da una fuente: los de la guía, los leídos de la carta, o cualquiera si no se sabe. */
    private String colores(Carta c) {
        if (c.suerte) return "WUBRG";
        Guia.Mana m = datos(c);
        if (m != null && m.color != null && !m.color.isEmpty()) return m.color;
        return c.colores.isEmpty() || c.colores.equals("*") ? "WUBRG" : c.colores;
    }

    private void agregar(List<String> u, Carta c, int n) {
        String col = colores(c);
        for (int i = 0; i < n; i++) { u.add(col); if (origen.size() < u.size()) origen.add(c.nombre); }
    }

    /**
     * Gasta unidades para pagar un coste: primero los símbolos de color, luego lo genérico con las unidades menos
     * flexibles. Devuelve false (sin gastar nada) si no alcanza.
     */
    static boolean pagar(List<String> u, String pips, int total) {
        List<String> copia = new ArrayList<>(u);
        for (char p : pips.toCharArray()) {
            String mejor = null;
            for (String x : copia) if (x.indexOf(p) >= 0 && (mejor == null || x.length() < mejor.length())) mejor = x;
            if (mejor == null) return false;
            copia.remove(mejor);
        }
        int generico = total - pips.length();
        for (int i = 0; i < generico; i++) {
            if (copia.isEmpty()) return false;
            String menos = copia.get(0);
            for (String x : copia) if (x.length() < menos.length()) menos = x;
            copia.remove(menos);
        }
        u.clear();
        u.addAll(copia);
        return true;
    }

    private boolean noEndereza(Carta c) {
        Guia.Mana m = datos(c);
        return m != null && m.noEndereza;
    }

    private boolean sinGirar(Carta c) {
        Guia.Mana m = datos(c);
        return m != null && m.sinGirar;
    }

    private StringBuilder hoy = new StringBuilder();
    private final List<String> origen = new ArrayList<>(); // de dónde sale cada unidad de maná del turno simulado

    private void anotar(int t) {
        plan.add("T" + t + ": " + (hoy.length() == 0 ? "" : hoy + "; ") + "haz la línea" + (mejor != null ? " " + mejor.titulo : ""));
    }

    /** Chrome Mox: exilia una carta de color de la mano y da sus colores. */
    private static boolean esImpronta(Carta c) {
        return c.nombre.equals("Chrome Mox");
    }

    /** La carta a exiliar con Chrome Mox: una de color que no sea pieza, tutor ni maná; mejor si da un color que falta. */
    private Carta impronta(List<Carta> mano, Carta mox, List<String> unidades) {
        java.util.Set<String> clave = g.cartas();
        java.util.Set<String> piezas = new java.util.HashSet<>();
        for (Guia.LineaDef d : g.lineas) piezas.addAll(d.piezas);
        Carta mejorC = null;
        int mejorP = -1;
        for (Carta c : mano) {
            if (c == mox || c.tierra || c.artefacto || coloresDe(c).isEmpty()) continue;
            if (piezas.contains(c.nombre) || g.tutor(c.nombre) != null || esFuente(c) || datos(c) != null) continue;
            // mejor una carta que la guía no use; si no, una de interacción (Pyrokinesis) antes que nada
            int p = clave.contains(c.nombre) ? 0 : 100;
            for (char x : coloresDe(c).toCharArray()) {
                boolean hay = false;
                for (String u : unidades) if (u.indexOf(x) >= 0) hay = true;
                if (!hay) p++;
            }
            if (p > mejorP) { mejorP = p; mejorC = c; }
        }
        return mejorC;
    }

    private static String coloresDe(Carta c) {
        StringBuilder sb = new StringBuilder();
        for (char x : c.pips.toCharArray()) if ("WUBRG".indexOf(x) >= 0 && sb.indexOf(String.valueOf(x)) < 0) sb.append(x);
        return sb.toString();
    }

    /** Como pagar, pero gasta también el origen y dice con qué se pagó ("" si no costaba nada, null si no alcanza). */
    private String pagarO(List<String> u, String pips, int total) {
        if (origen.size() != u.size()) return pagar(u, pips, total) ? "" : null;
        List<String> cu = new ArrayList<>(u);
        List<String> co = new ArrayList<>(origen);
        java.util.LinkedHashMap<String, StringBuilder> usado = new java.util.LinkedHashMap<>();
        for (char p : pips.toCharArray()) {
            int m = -1;
            for (int i = 0; i < cu.size(); i++) if (cu.get(i).indexOf(p) >= 0 && (m < 0 || cu.get(i).length() < cu.get(m).length())) m = i;
            if (m < 0) return null;
            usar(usado, co.remove(m), String.valueOf(p));
            cu.remove(m);
        }
        for (int n = pips.length(); n < total; n++) {
            if (cu.isEmpty()) return null;
            int m = 0;
            for (int i = 1; i < cu.size(); i++) if (cu.get(i).length() < cu.get(m).length()) m = i;
            String col = cu.remove(m);
            usar(usado, co.remove(m), col.length() == 1 ? col : "1");
        }
        u.clear(); u.addAll(cu);
        origen.clear(); origen.addAll(co);
        StringBuilder sb = new StringBuilder();
        for (java.util.Map.Entry<String, StringBuilder> x : usado.entrySet()) {
            if (sb.length() > 0) sb.append(", ");
            sb.append(x.getValue()).append(" de ").append(x.getKey());
        }
        return sb.toString();
    }

    private static void usar(java.util.Map<String, StringBuilder> usado, String quien, String como) {
        StringBuilder sb = usado.get(quien);
        if (sb == null) usado.put(quien, new StringBuilder(como)); else sb.append('+').append(como);
    }

    private static Carta copia(Carta c, boolean mareada) {
        Carta k = new Carta(c.nombre);
        k.vm = c.vm; k.fuerza = c.fuerza; k.criatura = c.criatura; k.artefacto = c.artefacto;
        k.encantamiento = c.encantamiento; k.tierra = c.tierra; k.planeswalker = c.planeswalker; k.verde = c.verde;
        k.roja = c.roja; k.legendaria = c.legendaria; k.daManaCriatura = c.daManaCriatura; k.daMana = c.daMana;
        k.pips = c.pips; k.colores = c.colores; k.mareada = mareada;
        return k;
    }

    /**
     * conNota: cuenta también el maná de las cartas con nota (Lion's Eye Diamond: 3 de cualquier color, gratis, pero te
     * descarta la mano). Solo se prueba si sin ellas no sale nada.
     */
    private boolean probar(Estado base, List<Carta> mano, List<Carta> campo, List<String> unidadesCampo, int t, boolean conNota) {
        String nota = null;
        if (conNota) {
            for (Carta c : mano) {
                Guia.Mana m = datos(c);
                if (m != null && m.nota != null && m.campo != null && valor(c, 0) > 0) { nota = c.nombre; break; }
            }
            if (nota == null) return false;
        }
        Estado e = new Estado();
        e.miTurno = true;
        e.fasePrincipal = true;
        e.mano.addAll(mano);
        e.campo.addAll(campo);
        List<String> u = new ArrayList<>(unidadesCampo);
        List<String> guardado = new ArrayList<>(origen);
        boolean conOrigen = origen.size() == u.size();
        List<String> preparar = new ArrayList<>();
        Carta led = null;
        for (Carta c : mano) if (c.nombre.equals(nota)) led = c;
        if (led != null) e.mano.remove(led);
        e.biblioteca.addAll(base.biblioteca);
        e.biblioteca.removeAll(robados);
        e.mando.addAll(base.mando);
        e.cementerio.addAll(base.cementerio);
        e.coloresEnCampo = 3;
        e.vida = base.vida > 0 ? base.vida : 40;          // para pagar con vida (Birthing Pod, Treasonous Ogre)
        e.vocalesSticker = base.vocalesSticker;
        e.empiezas = base.empiezas;
        for (Carta c : campo) {
            // Village Bell-Ringer endereza tus criaturas de maná ya listas
            if (c.criatura && !c.mareada && (c.daMana || c.daManaCriatura) && !sinGirar(c)) e.manaEnderezable += valor(c, 0);
        }
        // maná rápido de la mano: los rituales se pagan con su color (Rite of Flame pide R) y dan su valor + lo que suman;
        // las guías espirituales, Lotus Petal y parecidos dan lo suyo gratis
        List<Carta> rapidas = new ArrayList<>();
        for (Carta c : mano) {
            Guia.Mana m = datos(c);
            if (m == null || m.mano == null || m.nota != null) continue;
            if (m.mano.trim().equals("sticker-3")) { rapidas.add(c); continue; }
            try { if (Integer.parseInt(m.mano.trim()) > 0) rapidas.add(c); } catch (NumberFormatException ex) { /* mano-rival-3 y otros */ }
        }
        rapidas.sort(Comparator.comparingInt((Carta c) -> esHechizo(c) ? 1 : 0)); // primero lo gratis
        for (Carta c : rapidas) {
            Guia.Mana m = datos(c);
            String col = m.color != null && !m.color.isEmpty() ? m.color : "WUBRG";
            if (esImpronta(c)) {
                // Chrome Mox desde la mano: da el color de la carta que exilia (sin ninguna, nada)
                Carta imp = impronta(mano, c, u);
                if (imp == null || e.mano.indexOf(imp) < 0) continue;
                e.mano.remove(imp);
                col = coloresDe(imp);
                preparar.add("Lanza Chrome Mox exiliando " + imp.nombre + ": da " + col + ".");
            }
            if (m.mano.trim().equals("sticker-3")) {
                // _____ Goblin: se paga entero y da una R por vocal del sticker
                String con = pagarO(u, c.pips, c.vm);
                if (con == null) continue;
                preparar.add("Lanza " + c.nombre + " (" + c.vm + ") pagando " + con + ": te da " + base.vocalesSticker + " " + col + ".");
                for (int i = 0; i < base.vocalesSticker; i++) { u.add(col); origen.add(c.nombre); }
                e.rapidasMano.add(c.nombre);
                e.manaDeMano.put(c.nombre, Math.max(0, base.vocalesSticker - c.vm));
                continue;
            }
            int r = Integer.parseInt(m.mano.trim());
            if (esHechizo(c)) {
                String con = pagarO(u, c.pips, c.vm);
                if (con == null) continue;
                r += c.vm;
                preparar.add("Lanza " + c.nombre + " (" + c.vm + ") pagando " + con + ": te da " + r + (col.length() == 1 ? " " + col : "") + ".");
            }
            for (int i = 0; i < r; i++) { u.add(col); origen.add(c.nombre + (esHechizo(c) ? "" : " (de la mano)")); }
            e.rapidasMano.add(c.nombre);
            e.manaDeMano.put(c.nombre, esHechizo(c) ? r - c.vm : r);
        }
        // el maná del LED llega al final: lo que haya en la mano ya se lanzó o se descarta, así que no paga rituales
        if (led != null) for (int i = valor(led, 0); i > 0; i--) { u.add("=lWUBRG"); origen.add(led.nombre); } // tres de un mismo color
        e.unidades.addAll(u);
        if (conOrigen && origen.size() == u.size()) e.origen.addAll(origen);
        e.preparar.addAll(preparar);
        origen.clear();
        origen.addAll(guardado);
        e.manaCampo = u.size();
        e.manaMano = 0;
        for (Carta c : e.campo) c.mana = c.criatura && c.daManaCriatura && !c.mareada ? 1 : 0;
        List<Linea> abiertas = new ArrayList<>();
        for (Linea l : new MotorCombos(e, g).analizar()) if (l.abierta) abiertas.add(l);
        if (abiertas.isEmpty()) return false;
        mejor = abiertas.get(0);
        for (Linea l : abiertas) if (l.coste < mejor.coste) mejor = l;
        Pago.planear(e, mejor);
        primerTurno = t;
        usaNota = nota;
        for (Linea l : abiertas) lineas.add(l.titulo);
        return true;
    }

    /** Instantáneo o conjuro (un ritual): hay que lanzarlo y pagar su coste. */
    private static boolean esHechizo(Carta c) {
        return !c.criatura && !c.artefacto && !c.encantamiento && !c.tierra && !c.planeswalker;
    }

    public String texto() {
        StringBuilder sb = new StringBuilder(veredicto).append("\n\n");
        sb.append("Tierras: ").append(tierras).append(" · fuentes de maná: ").append(fuentes)
                .append(" · piezas o tutores de la guía: ").append(piezas).append("\n");
        if (!abajo.isEmpty()) sb.append("Al quedártela, pon al fondo: ").append(String.join(", ", abajo)).append(".\n");
        if (gemaExilia != null) sb.append("Gemstone Caverns: como no empiezas, ponla en el campo antes del turno 1 exiliando ").append(gemaExilia).append(".\n");
        sb.append("Maná al empezar cada turno (sin contar robos):");
        for (int t = 1; t <= TURNOS; t++) {
            if (primerTurno > 0 && t > primerTurno) break;
            sb.append(" T").append(t).append(" ~").append(manaPorTurno[t]);
        }
        sb.append("\n");
        if (!plan.isEmpty()) {
            sb.append("\nCómo jugarla (sin contar robos):\n");
            for (String x : plan) sb.append("• ").append(x).append("\n");
        }
        if (primerTurno > 0) {
            sb.append("\nLíneas que se abren en el turno ").append(primerTurno).append(":\n");
            for (String l : lineas) sb.append("• ").append(l).append("\n");
            if (usaNota != null) sb.append("\nSolo sale usando ").append(usaNota).append(": rómpelo con la línea ya en marcha"
                    + " (con Food Chain o el disparo de Pia en la pila, manteniendo prioridad), porque te descarta la mano.\n");
            if (mejor != null) {
                sb.append("\nLa línea en el turno ").append(primerTurno).append(": ").append(mejor.titulo).append("\n");
                if (!mejor.antes.isEmpty()) for (String a : mejor.antes) sb.append("• ").append(a).append("\n");
                for (int i = 0; i < mejor.pasos.size(); i++) {
                    sb.append(i + 1).append(". ").append(mejor.pasos.get(i)).append("\n");
                    if (i < mejor.pago.size() && !mejor.pago.get(i).isEmpty()) sb.append("   → ").append(mejor.pago.get(i)).append("\n");
                }
            }
            sb.append("\nTurno ").append(primerTurno).append(" quiere decir que, jugando así la tierra y el maná de cada turno,"
                    + " ganas en tu fase principal de ese turno.");
        }
        sb.append("\n\nCuenta solo las 7 cartas de la mano: cada robo la mejora. Lion's Eye Diamond cuenta solo si sin él no sale nada."
                + " No mira lo que haga la mesa.");
        return sb.toString().trim();
    }
}
