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
    public final int[] manaPorTurno = new int[TURNOS + 1];
    public int tierras, fuentes, piezas;
    public String veredicto = "";
    public String corto = "";               // lo que dice el botón

    private final Guia g;

    private ConsejoMulligan(Guia g) { this.g = g; }

    /** e: la mano a evaluar (mano, mando y biblioteca). No se modifica. */
    public static ConsejoMulligan evaluar(Estado e, Guia g) {
        ConsejoMulligan c = new ConsejoMulligan(g);
        c.simular(e);
        return c;
    }

    private Guia.Mana datos(Carta c) { return g.mana.get(c.nombre); }

    private boolean esFuente(Carta c) {
        if (c.tierra) return false;
        Guia.Mana m = datos(c);
        if (m != null && m.campo != null) return true;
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
            default:
                try { return Math.max(0, Integer.parseInt(v.trim())); } catch (NumberFormatException ex) { return 1; }
        }
    }

    private void simular(Estado e) {
        List<Carta> mano = new ArrayList<>(e.mano);
        List<Carta> campo = new ArrayList<>();
        List<Carta> listas = new ArrayList<>(); // fuentes que ya pueden dar maná
        java.util.Set<String> clave = g.cartas();
        for (Carta c : mano) {
            if (c.tierra) tierras++;
            else if (esFuente(c)) fuentes++;
            if (clave.contains(c.nombre) || g.tutor(c.nombre) != null) piezas++;
        }
        for (int t = 1; t <= TURNOS; t++) {
            listas.clear();
            for (Carta c : campo) { c.mareada = false; listas.add(c); } // empieza tu turno: ya no están mareadas
            // baja una tierra (la primera que dé maná; si no, cualquiera)
            Carta tierra = null;
            for (Carta c : mano) if (c.tierra && (tierra == null || valor(c, 0) > valor(tierra, 0))) tierra = c;
            if (tierra != null) { mano.remove(tierra); campo.add(copia(tierra, false)); listas.add(campo.get(campo.size() - 1)); }
            int criaturas = 0;
            for (Carta c : campo) if (c.criatura) criaturas++;
            int mana = 0;
            for (Carta c : listas) mana += valor(c, criaturas);
            manaPorTurno[t] = mana;
            // ¿se abre algo con lo que hay, antes de gastar en fuentes?
            if (probar(e, mano, campo, mana, t)) break;
            // baja fuentes de maná, de la más barata a la más cara
            List<Carta> fs = new ArrayList<>();
            for (Carta c : mano) if (esFuente(c)) fs.add(c);
            fs.sort(Comparator.comparingInt((Carta c) -> c.vm));
            for (Carta f : fs) {
                if (f.vm > mana) continue;
                mana -= f.vm;
                mano.remove(f);
                Carta k = copia(f, f.criatura && !sinGirar(f));
                campo.add(k);
                if (!k.mareada) mana += valor(k, criaturas + (k.criatura ? 1 : 0));
            }
            if (probar(e, mano, campo, mana, t)) break;
        }
        if (primerTurno > 0 && primerTurno <= 3) {
            veredicto = "Quédatela: con estas cartas ya se abre una línea en el turno " + primerTurno + ".";
            corto = "Mano: T" + primerTurno;
        } else if (primerTurno == 4) {
            veredicto = "Buena: se abre una línea en el turno 4 si no te interrumpen.";
            corto = "Mano: T4";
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

    private boolean sinGirar(Carta c) {
        Guia.Mana m = datos(c);
        return m != null && m.sinGirar;
    }

    private static Carta copia(Carta c, boolean mareada) {
        Carta k = new Carta(c.nombre);
        k.vm = c.vm; k.fuerza = c.fuerza; k.criatura = c.criatura; k.artefacto = c.artefacto;
        k.encantamiento = c.encantamiento; k.tierra = c.tierra; k.planeswalker = c.planeswalker; k.verde = c.verde;
        k.roja = c.roja; k.legendaria = c.legendaria; k.daManaCriatura = c.daManaCriatura; k.daMana = c.daMana;
        k.pips = c.pips; k.mareada = mareada;
        return k;
    }

    private boolean probar(Estado base, List<Carta> mano, List<Carta> campo, int mana, int t) {
        Estado e = new Estado();
        e.miTurno = true;
        e.fasePrincipal = true;
        e.mano.addAll(mano);
        e.campo.addAll(campo);
        e.biblioteca.addAll(base.biblioteca);
        e.mando.addAll(base.mando);
        e.cementerio.addAll(base.cementerio);
        e.coloresEnCampo = 3;
        int extra = 0;
        for (Carta c : mano) {
            Guia.Mana m = datos(c);
            if (m == null || m.mano == null) continue;
            try { int r = Integer.parseInt(m.mano.trim()); if (r > 0) { extra += r; e.rapidasMano.add(c.nombre); } } catch (NumberFormatException ex) { /* mano-rival-3 y otros */ }
        }
        e.manaCampo = mana;
        e.manaMano = extra;
        for (Carta c : e.campo) c.mana = c.criatura && c.daManaCriatura && !c.mareada ? 1 : 0;
        List<Linea> abiertas = new ArrayList<>();
        for (Linea l : new MotorCombos(e, g).analizar()) if (l.abierta) abiertas.add(l);
        if (abiertas.isEmpty()) return false;
        primerTurno = t;
        for (Linea l : abiertas) lineas.add(l.titulo);
        return true;
    }

    public String texto() {
        StringBuilder sb = new StringBuilder(veredicto).append("\n\n");
        sb.append("Tierras: ").append(tierras).append(" · fuentes de maná: ").append(fuentes)
                .append(" · piezas o tutores de la guía: ").append(piezas).append("\n");
        sb.append("Maná al empezar cada turno (sin contar robos):");
        for (int t = 1; t <= TURNOS; t++) {
            if (primerTurno > 0 && t > primerTurno) break;
            sb.append(" T").append(t).append(" ~").append(manaPorTurno[t]);
        }
        sb.append("\n");
        if (primerTurno > 0) {
            sb.append("\nLíneas que se abren en el turno ").append(primerTurno).append(":\n");
            for (String l : lineas) sb.append("• ").append(l).append("\n");
            sb.append("\nEl paso a paso lo ves en esas líneas cuando llegue el turno.");
        }
        sb.append("\n\nCuenta solo las 7 cartas de la mano: cada robo la mejora. No mira los colores ni lo que haga la mesa.");
        return sb.toString().trim();
    }
}
