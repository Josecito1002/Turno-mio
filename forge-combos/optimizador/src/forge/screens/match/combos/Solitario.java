package forge.screens.match.combos;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/**
 * Una partida en solitario (sin rival): baraja, roba 7, hace mulligan si el consejo lo pide (el primero gratis, hasta
 * dos), y juega tierra y maná cada turno robando una carta, hasta que se abre una línea de la guía.
 */
class Solitario {
    static final int TURNOS = 8;
    static final int SIN_LINEA = TURNOS + 1;

    final Guia g;
    final Catalogo cat;

    Solitario(Guia g, Catalogo cat) { this.g = g; this.cat = cat; }

    /** Una partida jugada: el turno en que se abre la línea y las cartas que viste, en orden (mano y luego robos). */
    static class Partida {
        int turno;
        boolean empiezas;
        final List<String> vistas = new ArrayList<>();

        /** Cartas que tienes vistas al empezar tu turno t (la mano y los robos hasta ese turno). */
        int vistasEn(int t) {
            return Math.min(vistas.size(), manoN + Math.max(0, empiezas ? t - 1 : t));
        }
        int manoN;
    }

    /** Turno en que se abre la primera línea (SIN_LINEA si no se abre en TURNOS turnos). */
    int partida(List<String> mazo, long semilla) {
        return jugar(mazo, semilla).turno;
    }

    Partida jugar(List<String> mazo, long semilla) {
        Random rnd = new Random(semilla);
        boolean empiezas = rnd.nextBoolean();
        for (int mull = 0; ; mull++) {
            List<Carta> bib = new ArrayList<>();
            for (String n : mazo) bib.add(cat.carta(n));
            Collections.shuffle(bib, rnd);
            List<Carta> mano = new ArrayList<>(bib.subList(0, 7));
            bib.subList(0, 7).clear();
            // London: a partir del segundo mulligan (el primero es gratis) pones cartas abajo
            for (int k = 0; k < mull - 1; k++) {
                Carta peor = peor(mano);
                mano.remove(peor);
                bib.add(peor);
            }
            Estado e = estado(mano, bib, empiezas);
            if (mull < 2) {
                ConsejoMulligan c = ConsejoMulligan.evaluar(estado(new ArrayList<>(mano), bib, empiezas), g);
                if (c.corto.equals("Mulligan")) continue;
            }
            List<Carta> robos = new ArrayList<>(bib.subList(0, Math.min(TURNOS, bib.size())));
            int t = ConsejoMulligan.jugar(e, g, robos, TURNOS);
            Partida p = new Partida();
            p.turno = t < 0 ? SIN_LINEA : t;
            p.empiezas = empiezas;
            p.manoN = mano.size();
            for (Carta c : mano) p.vistas.add(c.nombre);
            for (int i = 0; i < Math.min(14, bib.size()); i++) p.vistas.add(bib.get(i).nombre);
            return p;
        }
    }

    private Estado estado(List<Carta> mano, List<Carta> bib, boolean empiezas) {
        Estado e = new Estado();
        e.miTurno = true;
        e.fasePrincipal = true;
        e.empiezas = empiezas;
        e.vida = 40;
        e.vocalesSticker = 5; // la hoja de stickers que más sale entre las tres
        e.mano.addAll(mano);
        e.biblioteca.addAll(bib);
        e.mando.add(cat.carta(g.comandante));
        return e;
    }

    /** La carta que menos aporta, para ponerla abajo: ni tierra, ni maná, ni pieza ni tutor de la guía. */
    private Carta peor(List<Carta> mano) {
        java.util.Set<String> clave = g.cartas();
        int tierras = 0;
        for (Carta c : mano) if (c.tierra) tierras++;
        for (Carta c : mano) {
            if (c.tierra || clave.contains(c.nombre) || g.tutor(c.nombre) != null || g.mana.containsKey(c.nombre) || c.daMana || c.daManaCriatura) continue;
            return c;
        }
        if (tierras > 3) for (Carta c : mano) if (c.tierra) return c;
        return mano.get(mano.size() - 1);
    }
}
