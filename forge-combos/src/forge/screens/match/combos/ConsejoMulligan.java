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

    private final Guia g;

    private ConsejoMulligan(Guia g) { this.g = g; }

    /** e: la mano a evaluar (mano, mando y biblioteca). No se modifica. */
    public static ConsejoMulligan evaluar(Estado e, Guia g) {
        ConsejoMulligan c = new ConsejoMulligan(g);
        c.simular(e, java.util.Collections.emptyList(), TURNOS);
        return c;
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
        java.util.Set<Carta> trabadas = new java.util.HashSet<>(); // Grim Monolith / Mana Vault girados: no se enderezan
        for (int t = 1; t <= turnos; t++) {
            if ((t > 1 || !e.empiezas) && roba.hasNext()) { Carta r = roba.next(); mano.add(r); robados.add(r); }
            listas.clear();
            for (Carta c : campo) { c.mareada = false; if (!trabadas.contains(c)) listas.add(c); } // empieza tu turno: ya no están mareadas
            // baja una tierra (la primera que dé maná; si no, cualquiera)
            Carta tierra = null;
            for (Carta c : mano) if (c.tierra && (tierra == null || valor(c, 0) > valor(tierra, 0))) tierra = c;
            if (tierra != null) { mano.remove(tierra); campo.add(copia(tierra, false)); listas.add(campo.get(campo.size() - 1)); }
            int criaturas = 0;
            for (Carta c : campo) if (c.criatura) criaturas++;
            List<String> unidades = new ArrayList<>();
            for (Carta c : listas) agregar(unidades, c, valor(c, criaturas));
            manaPorTurno[t] = unidades.size();
            int deOtras = 0, gastado = 0;
            for (Carta c : listas) if (!noEndereza(c)) deOtras += valor(c, criaturas);
            // ¿se abre algo con lo que hay, antes de gastar en fuentes?
            if (probar(e, mano, campo, unidades, t, false) || probar(e, mano, campo, unidades, t, true)) break;
            // baja fuentes de maná, de la más barata a la más cara (pagando sus colores)
            List<Carta> fs = new ArrayList<>();
            for (Carta c : mano) if (esFuente(c)) fs.add(c);
            fs.sort(Comparator.comparingInt((Carta c) -> c.vm));
            for (Carta f : fs) {
                if (!pagar(unidades, f.pips, f.vm)) continue;
                mano.remove(f);
                gastado += f.vm;
                Carta k = copia(f, f.criatura && !sinGirar(f));
                campo.add(k);
                if (!k.mareada) agregar(unidades, k, valor(k, criaturas + (k.criatura ? 1 : 0)));
            }
            if (probar(e, mano, campo, unidades, t, false) || probar(e, mano, campo, unidades, t, true)) break;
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
        for (int i = 0; i < n; i++) u.add(col);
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
            if (m.mano.trim().equals("sticker-3")) {
                // _____ Goblin: se paga entero y da una R por vocal del sticker
                if (!pagar(u, c.pips, c.vm)) continue;
                for (int i = 0; i < base.vocalesSticker; i++) u.add(col);
                e.rapidasMano.add(c.nombre);
                e.manaDeMano.put(c.nombre, Math.max(0, base.vocalesSticker - c.vm));
                continue;
            }
            int r = Integer.parseInt(m.mano.trim());
            if (esHechizo(c)) {
                if (!pagar(u, c.pips, c.vm)) continue;
                r += c.vm;
            }
            for (int i = 0; i < r; i++) u.add(col);
            e.rapidasMano.add(c.nombre);
            e.manaDeMano.put(c.nombre, esHechizo(c) ? r - c.vm : r);
        }
        // el maná del LED llega al final: lo que haya en la mano ya se lanzó o se descarta, así que no paga rituales
        if (led != null) for (int i = valor(led, 0); i > 0; i--) u.add("=lWUBRG"); // tres de un mismo color
        e.unidades.addAll(u);
        e.manaCampo = u.size();
        e.manaMano = 0;
        for (Carta c : e.campo) c.mana = c.criatura && c.daManaCriatura && !c.mareada ? 1 : 0;
        List<Linea> abiertas = new ArrayList<>();
        for (Linea l : new MotorCombos(e, g).analizar()) if (l.abierta) abiertas.add(l);
        if (abiertas.isEmpty()) return false;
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
        if (gemaExilia != null) sb.append("Gemstone Caverns: como no empiezas, ponla en el campo antes del turno 1 exiliando ").append(gemaExilia).append(".\n");
        sb.append("Maná al empezar cada turno (sin contar robos):");
        for (int t = 1; t <= TURNOS; t++) {
            if (primerTurno > 0 && t > primerTurno) break;
            sb.append(" T").append(t).append(" ~").append(manaPorTurno[t]);
        }
        sb.append("\n");
        if (primerTurno > 0) {
            sb.append("\nLíneas que se abren en el turno ").append(primerTurno).append(":\n");
            for (String l : lineas) sb.append("• ").append(l).append("\n");
            if (usaNota != null) sb.append("\nSolo sale usando ").append(usaNota).append(": rómpelo con la línea ya en marcha"
                    + " (con Food Chain o el disparo de Pia en la pila, manteniendo prioridad), porque te descarta la mano.\n");
            sb.append("\nTurno ").append(primerTurno).append(" quiere decir que, jugando bien la tierra y el maná de cada turno,"
                    + " ganas en tu fase principal de ese turno. El paso a paso lo ves en esas líneas cuando llegue.");
        }
        sb.append("\n\nCuenta solo las 7 cartas de la mano: cada robo la mejora. Lion's Eye Diamond cuenta solo si sin él no sale nada."
                + " No mira lo que haga la mesa.");
        return sb.toString().trim();
    }
}
