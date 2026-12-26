package forge.screens.match.combos;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.List;

/** Manos de ejemplo para comprobar que el motor ve las líneas que debe ver. Se corre con javac, sin Forge. */
public class PruebaMotor {
    static int fallos = 0;
    static Guia guia;

    static Estado estado(int mana, String[] mano, String[] campo, String[] cementerio) {
        Estado e = new Estado();
        e.miTurno = true;
        e.fasePrincipal = true;
        e.coloresEnCampo = 3;
        for (Carta c : Mazo.todas()) {
            if (c.nombre.equals(guia.comandante)) e.mando.add(c);
            else e.biblioteca.add(c);
        }
        mover(e, mano, e.mano, false);
        mover(e, campo, e.campo, true);
        mover(e, cementerio, e.cementerio, false);
        e.manaCampo = mana;
        for (int i = 0; i < mana; i++) e.unidades.add("WUBRG");
        return e;
    }

    /** El mismo estado pero con maná de colores concretos: "GGGGGG" = seis verdes. */
    static Estado colores(Estado e, String... unidades) {
        e.unidades.clear();
        e.unidades.addAll(java.util.Arrays.asList(unidades));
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
        List<Linea> ls = new MotorCombos(e, guia).analizar();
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
        for (Linea l : new MotorCombos(e, guia).analizar()) if (l.id.equals(id)) System.out.println("--- " + l.titulo + "\n" + l.texto(e.manaTotal()) + "\n");
    }

    public static void main(String[] args) throws Exception {
        guia = Guia.leer(new String(Files.readAllBytes(Paths.get(args.length > 0 ? args[0] : "../guias/rocco.txt")), StandardCharsets.UTF_8));
        System.out.println(guia.resumen());
        if (!guia.avisos.isEmpty()) fallos++;
        String[] nada = {};
        Estado a = estado(6, new String[] {"Pia, Aether Ascetic", "Squee, the Immortal", "Forest"}, nada, nada);
        caso("Pia + Squee en mano, 6 de maná", a, "Food Chain + Squee", "!Kiki-Jiki + Felidar Guardian");
        detalle(a, "Food Chain + Squee");

        Estado b = estado(8, new String[] {"Phyrexian Dreadnought", "Plains"}, nada, nada);
        caso("Rocco en mando, Dreadnought en mano, 8 de maná", b, "Vivien on the Hunt (Arena Rector)", "!Birthing Pod");
        detalle(b, "Vivien on the Hunt (Arena Rector)");

        Estado c = estado(6, nada, new String[] {"Bloom Tender", "Wirewood Symbiote", "Forest", "Plains"}, nada);
        caso("Bloom Tender + Wirewood, 6 de maná", c, "Líneas de Fallaji Wayfarer");
        detalle(c, "Líneas de Fallaji Wayfarer");

        Estado d = estado(3, new String[] {"Felidar Guardian"}, new String[] {"Kiki-Jiki, Mirror Breaker"}, nada);
        caso("Kiki en campo, Felidar en mano, 3 de maná", d, "!Kiki-Jiki + Felidar Guardian");
        Estado d2 = estado(4, new String[] {"Felidar Guardian"}, new String[] {"Kiki-Jiki, Mirror Breaker"}, nada);
        caso("Kiki en campo, Felidar en mano, 4 de maná", d2, "Kiki-Jiki + Felidar Guardian");

        Estado f = estado(7, new String[] {"Birthing Pod", "Forest"}, new String[] {"Imperial Recruiter"}, nada);
        caso("Pod en mano + criatura de 3, 7 de maná (con 8 de vida en vez de 4 de maná)", f, "Birthing Pod");
        Estado f3 = estado(7, new String[] {"Birthing Pod", "Forest"}, new String[] {"Imperial Recruiter"}, nada);
        f3.vida = 8;
        caso("Pod en mano + criatura de 3, 7 de maná y solo 8 de vida", f3, "!Birthing Pod");
        Estado f2 = estado(10, new String[] {"Birthing Pod", "Forest"}, new String[] {"Imperial Recruiter"}, nada);
        caso("Pod en mano + criatura de 3, 10 de maná", f2, "Birthing Pod");
        detalle(f2, "Birthing Pod");

        Estado g = estado(2, nada, new String[] {"The Jolly Balloon Man", "Village Bell-Ringer", "*Llanowar Elves"}, nada);
        caso("Jolly + Bell-Ringer, elfo mareado", g, "!Jolly Balloon Man + Village Bell-Ringer");
        Estado g2 = estado(2, nada, new String[] {"The Jolly Balloon Man", "Village Bell-Ringer", "Llanowar Elves"}, nada);
        caso("Jolly + Bell-Ringer, elfo listo", g2, "Jolly Balloon Man + Village Bell-Ringer");

        Estado h = estado(1, nada, nada, nada);
        caso("Nada, 1 de maná", h, "!Kiki-Jiki + Village Bell-Ringer", "!Food Chain + Squee", "!Vivien on the Hunt (Arena Rector)");

        Estado i = estado(11, new String[] {"Imperial Recruiter"}, new String[] {"Llanowar Elves"}, nada);
        caso("Imperial Recruiter en mano, 11 de maná", i, "Imperial Recruiter → Kiki-Jiki");
        detalle(i, "Imperial Recruiter → Kiki-Jiki");

        // colores: Pia y Food Chain piden G cada una. Con una sola fuente verde no llega; con dos sí.
        Estado c1 = colores(estado(6, new String[] {"Pia, Aether Ascetic", "Squee, the Immortal"}, nada, nada), "G", "R", "R", "R", "C", "C");
        caso("Pia + Squee, una sola G", c1, "!Food Chain + Squee");
        Estado c2 = colores(estado(6, new String[] {"Pia, Aether Ascetic", "Squee, the Immortal"}, nada, nada), "G", "WG", "R", "R", "C", "C");
        caso("Pia + Squee, dos fuentes que dan G", c2, "Food Chain + Squee");
        detalle(c1, "Food Chain + Squee");

        // combo armado y formas de ganar
        Estado w1 = estado(0, nada, new String[] {"Kiki-Jiki, Mirror Breaker", "Felidar Guardian"}, nada);
        Linea kf = null;
        for (Linea l : new MotorCombos(w1, guia).analizar()) if (l.id.equals("Kiki-Jiki + Felidar Guardian")) kf = l;
        System.out.println("=== Kiki + Felidar en el campo\n" + kf.texto(0));
        if (kf == null || !kf.armada || kf.ganar.isEmpty() || !kf.ganar.get(0).contains("Combate")) { System.out.println("  FALLO: debería estar armada y con Combate"); fallos++; }
        Estado w2 = estado(0, nada, new String[] {"Food Chain", "Squee, the Immortal", "Minsc & Boo, Timeless Heroes"}, nada);
        Linea fc = null;
        for (Linea l : new MotorCombos(w2, guia).analizar()) if (l.id.equals("Food Chain + Squee")) fc = l;
        boolean minsc = false;
        for (String s : fc.ganar) minsc |= s.contains("Minsc & Boo con Food Chain");
        System.out.println("=== Food Chain + Squee + Minsc en el campo: armada " + fc.armada + ", Minsc " + minsc);
        if (!fc.armada || !minsc) { System.out.println("  FALLO: Food Chain armada debería ofrecer Minsc con Food Chain"); fallos++; }

        // Food Chain y Rocco en el campo, Squee en la biblioteca: exiliar a Rocco y relanzarlo con X=3 por Squee
        Estado fr = estado(2, nada, new String[] {"Food Chain", "Rocco, Cabaretti Caterer", "Formidable Speaker", "Badgermole Cub", "Tataru Taru", "Elvish Mystic", "Forest"}, nada);
        fr.impuesto = 2;
        caso("Food Chain + Rocco en el campo, Squee en la biblioteca", fr, "Food Chain + Squee");
        detalle(fr, "Food Chain + Squee");
        // Formidable Speaker + Minsc en la mano: Speaker busca a Academy Rector, Minsc la mata y llega Food Chain
        Estado sm = estado(12, new String[] {"Formidable Speaker", "Minsc & Boo, Timeless Heroes", "Defense Grid"}, new String[] {"Rocco, Cabaretti Caterer", "Badgermole Cub", "Forest"}, nada);
        sm.impuesto = 2;
        caso("Speaker + Minsc en la mano, Rocco en el campo, 12 de maná", sm, "Food Chain + Squee", "Vivien on the Hunt (Arena Rector)");

        // Rocco en la zona de mando con X=1 trae a Dreadnought, que se sacrifica con Academy Rector: llega Food Chain y Squee ya está
        Estado dr = estado(6, nada, new String[] {"Academy Rector", "Squee, the Immortal", "Badgermole Cub"}, nada);
        caso("Academy Rector y Squee en el campo, Rocco en mando, 6 de maná", dr, "Food Chain + Squee");
        detalle(dr, "Food Chain + Squee");

        // Metamorphosis sacrificando a Academy Rector: Food Chain; Rocco y Speaker exiliados con Food Chain pagan Rocco X=3 por Squee
        Estado mt = estado(3, new String[] {"Metamorphosis", "Silence"}, new String[] {"Rocco, Cabaretti Caterer", "Academy Rector", "Formidable Speaker", "Elvish Mystic"}, nada);
        mt.impuesto = 2;
        caso("Metamorphosis + Academy Rector, Rocco en el campo, 5 de maná", mt, "Food Chain + Squee");
        detalle(mt, "Food Chain + Squee");

        // Nature's Rhythm por Pia, Food Chain, y Rocco + Faeburrow exiliados pagan Rocco X=3 por Squee (8 con Grim Monolith)
        Estado nr = estado(8, new String[] {"Nature's Rhythm", "Grim Monolith", "Voice of Victory"}, new String[] {"Rocco, Cabaretti Caterer", "Birds of Paradise", "Faeburrow Elder", "City of Brass", "Mana Confluence"}, nada);
        nr.impuesto = 2;
        caso("Nature's Rhythm, Rocco, Birds y Faeburrow en el campo, 8 de maná", nr, "Food Chain + Squee");

        // Birthing Pod pagando los símbolos pirexianos con vida: 6 de maná y 8 de vida, sacrificando a Rocco (vm 3)
        Estado bp = estado(6, new String[] {"Birthing Pod", "Tataru Taru"}, new String[] {"Rocco, Cabaretti Caterer", "Delighted Halfling", "Badgermole Cub", "Mana Confluence", "Mana Vault"}, nada);
        bp.vida = 38;
        caso("Birthing Pod en la mano, Rocco en el campo, 6 de maná y 38 de vida", bp, "Birthing Pod");

        // con el LED Rocco X=4 se paga, pero el LED descarta Infernal Plunge, que se lanza después: no está abierta
        Estado ld = estado(8, new String[] {"Metamorphosis", "Grim Monolith", "Jennifer Walters", "Infernal Plunge"}, new String[] {"Orcish Lumberjack", "Stomping Ground", "Lion's Eye Diamond"}, nada);
        ld.manaConNota = 3;
        caso("LED pagaría a Rocco X=4 pero descarta Infernal Plunge", ld, "!Vivien on the Hunt (Arena Rector)");

        // Village Bell-Ringer entra y endereza a tus elfos: Nature's Rhythm por Bell-Ringer primero, luego Rocco X=5 por Kiki
        Estado vb = estado(10, new String[] {"Shaman of Forgotten Ways", "Jeska's Will", "Ruby, Daring Tracker", "Grim Monolith", "Nature's Rhythm"}, new String[] {"Avacyn's Pilgrim", "Faeburrow Elder", "Temple Garden"}, nada);
        vb.manaEnderezable = 3;
        caso("Bell-Ringer endereza 3 de maná, 10 de maná, Rocco en mando", vb, "Kiki-Jiki + Village Bell-Ringer", "Vivien on the Hunt (Arena Rector)");

        // Rocco X=3 trae a _____ Goblin (5 R al entrar) y es la criatura de 3 para Birthing Pod
        Estado gb = estado(7, new String[] {"Birthing Pod", "Plains"}, nada, nada);
        gb.vocalesSticker = 5;
        caso("Pod en mano, Rocco en mando, 7 de maná: Rocco trae al Goblin de sacrificio", gb, "Birthing Pod");

        // Lazotep Quarry: o da maná o sacrifica; con 7 contando su maná, Rocco X=4 + sacrificar con ella no alcanza
        Estado lq = estado(7, new String[] {"Ashnod's Altar", "Pia, Aether Ascetic", "Treasonous Ogre", "Jeska's Will"}, new String[] {"Delighted Halfling", "Stomping Ground", "Lazotep Quarry", "Lotus Petal"}, nada);
        caso("Lazotep Quarry no da maná y sacrifica a la vez", lq, "!Vivien on the Hunt (Arena Rector)");

        // Pia busca Food Chain y Food Chain paga a Rocco desde la zona de mando exiliando a Pia y al Halfling (más 1 de color)
        Estado pf = estado(8, new String[] {"Ashnod's Altar", "Pia, Aether Ascetic", "Treasonous Ogre", "Jeska's Will"}, new String[] {"Delighted Halfling", "Stomping Ground", "Lazotep Quarry", "Lotus Petal"}, nada);
        caso("Pia + Food Chain paga a Rocco desde el mando, 8 de maná", pf, "Food Chain + Squee");
        Estado pf2 = estado(6, new String[] {"Ashnod's Altar", "Pia, Aether Ascetic", "Treasonous Ogre", "Jeska's Will"}, new String[] {"Delighted Halfling", "Stomping Ground", "Lazotep Quarry", "Lotus Petal"}, nada);
        caso("Lo mismo con 6: falta el color que Food Chain no da", pf2, "!Food Chain + Squee");

        // Chrome Mox exilia una carta de color que no sea pieza; London: elige qué poner al fondo
        Estado mx = estado(0, new String[] {"Mountain", "Chrome Mox", "Pyrokinesis", "Forest", "Birds of Paradise", "Pia, Aether Ascetic", "Squee, the Immortal"}, nada, nada);
        ConsejoMulligan kx = ConsejoMulligan.evaluar(mx, guia);
        System.out.println("=== Mulligan con Chrome Mox: " + kx.corto + "\n" + kx.texto());
        if (!String.join(" ", kx.plan).contains("exiliando")) { System.out.println("  FALLO: el plan debería decir qué exilia Chrome Mox"); fallos++; }
        Estado lo = estado(0, new String[] {"Forest", "Temple Garden", "Plains", "Birds of Paradise", "Pia, Aether Ascetic", "Squee, the Immortal", "Sol Ring", "Pyrokinesis", "Defense Grid"}, nada, nada);
        ConsejoMulligan kl = ConsejoMulligan.evaluar(lo, guia, 2);
        System.out.println("=== Mulligan a 5 (2 al fondo): " + kl.corto + " abajo " + kl.abajo);
        if (kl.abajo.size() != 2 || kl.abajo.contains("Pia, Aether Ascetic") || kl.abajo.contains("Squee, the Immortal")) { System.out.println("  FALLO: debería poner abajo 2 cartas que no sean Pia ni Squee"); fallos++; }
        // consejo de mulligan
        Estado m1 = estado(0, new String[] {"Forest", "Temple Garden", "Plains", "Birds of Paradise", "Pia, Aether Ascetic", "Squee, the Immortal", "Sol Ring"}, nada, nada);
        ConsejoMulligan k1 = ConsejoMulligan.evaluar(m1, guia);
        System.out.println("=== Mulligan, mano con Pia + Squee: " + k1.corto + "\n" + k1.texto());
        if (k1.primerTurno < 1 || k1.primerTurno > 3) { System.out.println("  FALLO: debería abrir línea en T1-T3"); fallos++; }
        Estado m2 = estado(0, new String[] {"Forest", "Pyrokinesis", "Defense Grid", "Squee, the Immortal", "Infernal Plunge", "Ashnod's Altar", "Fury"}, nada, nada);
        ConsejoMulligan k2 = ConsejoMulligan.evaluar(m2, guia);
        System.out.println("=== Mulligan, una tierra y nada de maná: " + k2.corto);
        if (!k2.corto.equals("Mulligan")) { System.out.println("  FALLO: debería pedir mulligan"); fallos++; }
        // Lion's Eye Diamond y rituales rojos con solo tierras verde y blanca: no es turno 1 (el LED descarta la mano y los rituales piden R)
        Estado m3 = estado(0, new String[] {"Forest", "Lion's Eye Diamond", "Rite of Flame", "Seething Song", "Squee, the Immortal", "Pia, Aether Ascetic", "Plains"}, nada, nada);
        ConsejoMulligan k3 = ConsejoMulligan.evaluar(m3, guia);
        System.out.println("=== Mulligan, LED + rituales sin rojo: " + k3.corto);
        if (k3.primerTurno == 1) { System.out.println("  FALLO: no debería decir turno 1"); fallos++; }
        // Lion's Eye Diamond da tres de UN color: con 1 más de reserva no paga R, G y W de Rocco
        Estado led1 = colores(estado(4, new String[] {"Thunderclap", "Jennifer Walters"}, new String[] {"*Arena Rector", "Lion's Eye Diamond"}, nada),
                "WUBRG", "=aWUBRG", "=aWUBRG", "=aWUBRG");
        caso("LED de un solo color + 1: Rocco X=1 no se paga", led1, "!Vivien on the Hunt (Arena Rector)");
        Estado led2 = colores(estado(5, new String[] {"Thunderclap", "Jennifer Walters"}, new String[] {"*Arena Rector", "Lion's Eye Diamond"}, nada),
                "G", "W", "=aRUBGW", "=aWUBRG", "=aWUBRG");
        caso("LED rojo + G + W: Rocco X=1 sí", led2, "Vivien on the Hunt (Arena Rector)");
                // Wirewood devuelve a Formidable Speaker, que vuelve a buscar (Rocco con impuesto 4 pediría 12)
        Estado ws = estado(8, new String[] {"Silence", "Forest"}, new String[] {"Formidable Speaker", "Wirewood Symbiote", "Village Bell-Ringer"}, nada);
        ws.impuesto = 4;
        caso("Wirewood + Formidable Speaker buscan a Kiki", ws, "Kiki-Jiki + Village Bell-Ringer");
        // Jolly + Bell-Ringer + Altar no pide elfos
        caso("Jolly + Bell-Ringer + Altar sin elfos", estado(1, nada, new String[] {"The Jolly Balloon Man", "Village Bell-Ringer", "Ashnod's Altar"}, nada),
                "Jolly Balloon Man + Village Bell-Ringer + Ashnod's Altar", "!Jolly Balloon Man + Village Bell-Ringer");
                // Jolly copia a Pia (ya en el campo): la copia busca Food Chain
        caso("Jolly copia a Pia por Food Chain", estado(4, new String[] {"Silence"}, new String[] {"The Jolly Balloon Man", "Pia, Aether Ascetic", "Squee, the Immortal"}, nada),
                "Food Chain + Squee");
        caso("Sin Jolly, Pia en el campo no vuelve a buscar", estado(4, new String[] {"Silence"}, new String[] {"Pia, Aether Ascetic", "Squee, the Immortal"}, nada),
                "!Food Chain + Squee");
                // Karmic Guide devuelve del cementerio: Felidar (en el campo o en el cementerio) y Kiki-Jiki
        caso("Felidar en el campo, Karmic en mano, Altar", estado(5, new String[] {"Karmic Guide", "Silence"}, new String[] {"Felidar Guardian", "Ashnod's Altar"}, nada),
                "Karmic Guide devuelve a Felidar (Ashnod's Altar)");
        caso("Felidar en el cementerio, Karmic en mano, Altar", estado(5, new String[] {"Karmic Guide", "Silence"}, new String[] {"Ashnod's Altar"}, new String[] {"Felidar Guardian"}),
                "Karmic Guide devuelve a Felidar (Ashnod's Altar)");
        caso("Kiki-Jiki en el cementerio, Karmic en mano, Altar", estado(5, new String[] {"Karmic Guide"}, new String[] {"Ashnod's Altar"}, new String[] {"Kiki-Jiki, Mirror Breaker"}),
                "Karmic Guide devuelve a Kiki-Jiki (Ashnod's Altar)");
        // Eldritch Evolution sacrificando a Rocco con X=0: 3 + 3
        caso("Evolution sacrifica a Rocco (X=0) por Kiki-Jiki", estado(6, new String[] {"Eldritch Evolution", "Silence"}, new String[] {"Village Bell-Ringer"}, nada),
                "Kiki-Jiki + Village Bell-Ringer");
        // Finale también busca en el cementerio
        caso("Finale X=4 trae a Felidar del cementerio", estado(6, new String[] {"Finale of Devastation"}, new String[] {"Kiki-Jiki, Mirror Breaker"}, new String[] {"Felidar Guardian"}),
                "Kiki-Jiki + Felidar Guardian");
        // Rocco → Pia → Food Chain → exiliar a Rocco y Pia → Rocco otra vez → Squee: 6 + 3 + 1
        caso("Rocco dos veces con Food Chain, 10", estado(10, new String[] {"Silence"}, nada, nada), "Food Chain relanza a Rocco (busca a Squee)");
        caso("Rocco dos veces con Food Chain, 9", estado(9, new String[] {"Silence"}, nada, nada), "!Food Chain relanza a Rocco (busca a Squee)");
                // una sola tierra (Gemstone Caverns sin suerte: solo C) y Pilgrim, que pide G: mulligan
        Estado m4 = estado(0, new String[] {"Nature's Rhythm", "Imperial Recruiter", "Gemstone Caverns", "Silence", "Avacyn's Pilgrim", "Treasonous Ogre", "Vivien on the Hunt"}, nada, nada);
        ConsejoMulligan k4 = ConsejoMulligan.evaluar(m4, guia);
        System.out.println("=== Mulligan, una tierra incolora + Pilgrim: " + k4.corto);
        if (!k4.corto.equals("Mulligan")) { System.out.println("  FALLO: debería pedir mulligan"); fallos++; }
                // Infernal Plunge da maná solo después de lanzar a Rocco: con 5 no se paga Rocco con X=4 (7)
        Estado pl = estado(5, new String[] {"Infernal Plunge"}, nada, nada);
        caso("Infernal Plunge y 5 de maná: Rocco X=4 pide 7 antes de que Plunge devuelva", pl, "!Vivien on the Hunt (Arena Rector)");

        // Tablero de Jose (T6): Pact se usa de tutor, así que su G no paga nada; Recruiter se descarta a Pia y no se exilia
        Estado jw = estado(7, new String[] {"Summoner's Pact", "Imperial Recruiter", "Jeska's Will", "Vivien on the Hunt", "Crop Rotation"},
                new String[] {"Stomping Ground", "Birds of Paradise", "Avacyn's Pilgrim", "Temple Garden"}, nada);
        jw.unidades.clear(); jw.origen.clear();
        jw.unidades.add("G"); jw.origen("Summoner's Pact (de la mano)");
        for (int q = 0; q < 4; q++) { jw.unidades.add("R"); jw.origen("Jeska's Will"); }
        for (int q = 0; q < 2; q++) { jw.unidades.add("G"); jw.origen("Crop Rotation"); }
        jw.rapidasMano.add("Summoner's Pact"); jw.rapidasMano.add("Crop Rotation"); jw.rapidasMano.add("Jeska's Will");
        jw.manaDeMano.put("Summoner's Pact", 1); jw.manaDeMano.put("Crop Rotation", 1); jw.manaDeMano.put("Jeska's Will", 1);
        for (Linea l : new MotorCombos(jw, guia).analizar()) {
            if (!l.titulo.equals("Food Chain + Squee")) continue;
            Pago.planear(jw, l);
            String tx = l.texto(jw.manaTotal());
            System.out.println("=== Food Chain + Squee con Pact de tutor: " + (l.abierta ? "abierta" : "cerrada"));
            if (!l.abierta || tx.contains("de Summoner's Pact") || tx.contains("Exilia a Imperial Recruiter")) {
                System.out.println("  FALLO:\n" + tx); fallos++;
            }
        }

        // Tablero de Jose (LED): Esper Sentinel en la mano se lanza primero y se exilia con Food Chain para Rocco; el LED se rompe al pagar
        Estado lj = estado(8, new String[] {"Food Chain", "Felidar Guardian", "Silence"}, new String[] {"Mana Vault", "Sacred Foundry", "Lion's Eye Diamond", "Esper Sentinel"}, nada);
        lj.unidades.clear(); lj.origen.clear();
        for (int q = 0; q < 3; q++) { lj.unidades.add("C"); lj.origen("Mana Vault"); }
        lj.unidades.add("RW"); lj.origen("Sacred Foundry");
        lj.unidades.add("GW"); lj.origen("Savannah");
        for (int q = 0; q < 3; q++) { lj.unidades.add("=aWUBRG"); lj.origen("Lion's Eye Diamond"); }
        lj.manaCampo = 8; lj.manaMano = 0; lj.manaConNota = 3; lj.notasManaCartas.add("Lion's Eye Diamond");
        for (Linea l : new MotorCombos(lj, guia).analizar()) {
            if (!l.titulo.equals("Food Chain + Squee")) continue;
            Pago.planear(lj, l);
            String tx = l.texto(lj.manaTotal());
            System.out.println("=== Food Chain + Squee con LED: " + (l.abierta ? "abierta" : "cerrada")); if (System.getenv("VER") != null) System.out.println(tx);
            // Food Chain se paga con Savannah y Vault; el LED se rompe con Food Chain en la pila y paga a Rocco
            if (!l.abierta || !tx.contains("Food Chain en la pila, mantén prioridad y rompe Lion's Eye Diamond") || l.pago.get(0).contains("de Lion's Eye")) {
                System.out.println("  FALLO:\n" + tx); fallos++;
            }
        }

        System.out.println(fallos == 0 ? "\nTODO BIEN" : "\nFALLOS: " + fallos);
        if (fallos > 0) System.exit(1);
    }
}
