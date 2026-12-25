package forge.screens.match.combos;

import java.util.Arrays;
import java.util.List;

/** Manos de ejemplo para comprobar que el motor ve las líneas que debe ver. Se corre con javac, sin Forge. */
public class PruebaMotor {
    static int fallos = 0;

    static Estado estado(int mana, String[] mano, String[] campo, String[] cementerio) {
        Estado e = new Estado();
        e.miTurno = true;
        e.fasePrincipal = true;
        e.coloresEnCampo = 3;
        for (Carta c : Mazo.todas()) {
            if (c.nombre.equals(MotorRocco.ROCCO)) e.mando.add(c);
            else e.biblioteca.add(c);
        }
        mover(e, mano, e.mano, false);
        mover(e, campo, e.campo, true);
        mover(e, cementerio, e.cementerio, false);
        e.manaCampo = mana;
        return e;
    }

    static void mover(Estado e, String[] nombres, List<Carta> zona, boolean campo) {
        for (String n : nombres) {
            boolean mareada = n.startsWith("*");
            String nombre = mareada ? n.substring(1) : n;
            Carta c = Estado.buscar(e.biblioteca, nombre);
            if (c == null) c = Estado.buscar(e.mando, nombre);
            if (c == null) throw new IllegalArgumentException("no está: " + nombre);
            e.biblioteca.remove(c);
            e.mando.remove(c);
            if (campo && mareada) c.mareada = true;
            if (campo && c.daManaCriatura) c.mana = 1;
            zona.add(c);
        }
    }

    static void caso(String titulo, Estado e, String... esperadas) {
        List<Linea> ls = new MotorRocco(e).analizar();
        System.out.println("=== " + titulo + " (maná " + e.manaTotal() + ")");
        for (Linea l : ls) {
            System.out.println((l.abierta ? "  ABIERTA " : "  cerrada ") + l.titulo + (l.abierta ? " [" + l.coste + "]" : " — " + l.falta));
        }
        for (String id : esperadas) {
            boolean neg = id.startsWith("!");
            String clave = neg ? id.substring(1) : id;
            Linea l = ls.stream().filter(x -> x.id.equals(clave)).findFirst().orElse(null);
            if (l == null || l.abierta == neg) {
                System.out.println("  FALLO: " + id);
                fallos++;
            }
        }
    }

    static void detalle(Estado e, String id) {
        for (Linea l : new MotorRocco(e).analizar()) if (l.id.equals(id)) System.out.println("--- " + l.titulo + "\n" + l.texto(e.manaTotal()) + "\n");
    }

    public static void main(String[] args) {
        String[] nada = {};
        Estado a = estado(6, new String[] {"Pia, Aether Ascetic", "Squee, the Immortal", "Forest"}, nada, nada);
        caso("Pia + Squee en mano, 6 de maná", a, "food-squee", "!kiki-felidar");
        detalle(a, "food-squee");

        Estado b = estado(8, new String[] {"Phyrexian Dreadnought", "Plains"}, nada, nada);
        caso("Rocco en mando, Dreadnought en mano, 8 de maná", b, "vivien", "!pod");
        detalle(b, "vivien");

        Estado c = estado(6, nada, new String[] {"Bloom Tender", "Wirewood Symbiote", "Forest", "Plains"}, nada);
        caso("Bloom Tender + Wirewood, 6 de maná", c, "fallaji");
        detalle(c, "fallaji");

        Estado d = estado(3, new String[] {"Felidar Guardian"}, new String[] {"Kiki-Jiki, Mirror Breaker"}, nada);
        caso("Kiki en campo, Felidar en mano, 3 de maná", d, "!kiki-felidar");
        Estado d2 = estado(4, new String[] {"Felidar Guardian"}, new String[] {"Kiki-Jiki, Mirror Breaker"}, nada);
        caso("Kiki en campo, Felidar en mano, 4 de maná", d2, "kiki-felidar");

        Estado f = estado(7, new String[] {"Birthing Pod", "Forest"}, new String[] {"Imperial Recruiter"}, nada);
        caso("Pod en mano + criatura de 3, 7 de maná", f, "!pod");
        Estado f2 = estado(10, new String[] {"Birthing Pod", "Forest"}, new String[] {"Imperial Recruiter"}, nada);
        caso("Pod en mano + criatura de 3, 10 de maná", f2, "pod");
        detalle(f2, "pod");

        Estado g = estado(2, nada, new String[] {"The Jolly Balloon Man", "Village Bell-Ringer", "*Llanowar Elves"}, nada);
        caso("Jolly + Bell-Ringer, elfo mareado", g, "!jolly-bell");
        Estado g2 = estado(2, nada, new String[] {"The Jolly Balloon Man", "Village Bell-Ringer", "Llanowar Elves"}, nada);
        caso("Jolly + Bell-Ringer, elfo listo", g2, "jolly-bell");

        Estado h = estado(1, nada, nada, nada);
        caso("Nada, 1 de maná", h, "!kiki-bell", "!food-squee", "!vivien");

        Estado i = estado(11, new String[] {"Imperial Recruiter"}, new String[] {"Llanowar Elves"}, nada);
        caso("Imperial Recruiter en mano, 11 de maná", i, "imperial");
        detalle(i, "imperial");

        System.out.println(fallos == 0 ? "\nTODO BIEN" : "\nFALLOS: " + fallos);
        if (fallos > 0) System.exit(1);
    }
}
