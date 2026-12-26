package forge.screens.match.combos;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import forge.card.ColorSet;
import forge.card.mana.ManaCostShard;
import forge.game.spellability.SpellAbility;
import forge.game.Game;
import forge.game.GameStage;
import forge.game.card.Card;
import forge.game.phase.PhaseHandler;
import forge.game.player.Player;
import forge.game.zone.ZoneType;
import forge.gui.GuiBase;
import forge.localinstance.properties.ForgeConstants;

/**
 * Lee la partida de Forge, la copia en un {@link Estado} y le pide al motor las líneas abiertas de la guía de tu
 * comandante. Solo mira la partida: no cambia nada.
 *
 * <p>Las guías son archivos de texto. Se usan, en este orden (la última con el mismo comandante gana): las que trae el
 * APK, las de la carpeta Download/forge-combos del teléfono y las cargadas desde el portapapeles, que se guardan en la
 * carpeta de usuario de Forge (combos/).
 */
public final class EntrenadorCombos {
    private static final long CADA_MS = 400;

    private static long ultimo;
    private static Estado ultimaFoto;
    private static String firma = "";
    private static Guia activa;
    private static boolean commander;
    private static List<Linea> lineas = Collections.emptyList();
    private static int mana;
    private static ConsejoMulligan consejo;
    private static Boolean consejosVisibles;
    private static List<Guia> guias;
    private static final List<String> origenes = new ArrayList<>();

    private EntrenadorCombos() {}

    public static boolean activo() { return activa != null; }
    /** Partida de Commander con un jugador humano: el indicador se muestra aunque no haya guía, para poder cargarla. */
    public static boolean visible() { return commander; }
    public static Guia guia() { return activa; }
    public static List<Linea> lineas() { return lineas; }
    public static int mana() { return mana; }
    /** Líneas ya armadas: todo en el campo, lista para ganar. */
    public static int armadas() {
        int n = 0;
        for (Linea l : lineas) if (l.armada) n++;
        return n;
    }
    /** Consejo para la mano actual, solo mientras se decide el mulligan (null si no). */
    public static ConsejoMulligan consejo() { return consejosVisibles() ? consejo : null; }

    private static File archivoConsejos() {
        return new File(ForgeConstants.USER_DIR, "combos" + File.separator + "mulligan.txt");
    }

    public static synchronized boolean consejosVisibles() {
        if (consejosVisibles == null) {
            try {
                consejosVisibles = !new String(Files.readAllBytes(archivoConsejos().toPath()), StandardCharsets.UTF_8).trim().equals("no");
            } catch (Exception ex) {
                consejosVisibles = true;
            }
        }
        return consejosVisibles;
    }

    public static synchronized void cambiarConsejos(boolean ver) {
        consejosVisibles = ver;
        try {
            File f = archivoConsejos();
            f.getParentFile().mkdirs();
            Files.write(f.toPath(), (ver ? "si" : "no").getBytes(StandardCharsets.UTF_8));
        } catch (Exception ex) {
            // solo no se recuerda
        }
    }

    /** Lo que ve el entrenador ahora y qué líneas marca, para mandarlo cuando algo sale mal. */
    public static String informe() {
        Estado e = ultimaFoto;
        if (e == null || activa == null) return "El entrenador todavía no leyó la partida.";
        StringBuilder sb = new StringBuilder("Entrenador de combos: ").append(activa.nombre).append('\n').append(e.informe());
        for (Linea l : lineas) {
            sb.append(l.abierta ? "ABIERTA " : "cerrada ").append(l.titulo).append(l.abierta ? " (" + l.coste + ")" : ": " + l.falta).append('\n');
        }
        return sb.toString();
    }

    /** Las líneas cerradas ahora que se abren en tu próximo turno (al enderezar y con la tierra del turno). */
    private static void marcarProximoTurno(final Game game, final Player p, final Guia g, final List<Linea> ls) {
        boolean hayCerradas = false;
        for (Linea l : ls) if (!l.abierta) hayCerradas = true;
        if (!hayCerradas) return;
        Estado f = foto(game, p, g, true);
        String tierra = null; // la tierra de la mano que cuenta el próximo turno, si hay
        if (f.origen.contains("la tierra que bajes este turno"))
            for (Card c : p.getCardsIn(ZoneType.Hand)) if (tierra == null && c.isLand() && !c.getManaAbilities().isEmpty()) tierra = c.getName();
        List<Linea> luego = new MotorCombos(f, g).analizar();
        for (Linea l : ls) {
            if (l.abierta) continue;
            for (Linea x : luego) {
                if (!x.id.equals(l.id) || !x.abierta) continue;
                l.proximoTurno = true;
                l.costeProximo = x.coste;
                l.tierraProxima = tierra;
            }
        }
    }

    /** Final Fortune o Chance for Glory en la mano, y maná para lanzarlas: la línea del próximo turno se puede hacer ya. */
    static void turnoExtra(final Estado e, final Guia g, final List<Linea> ls) {
        for (java.util.Map.Entry<String, String> t : g.turnoExtra.entrySet()) {
            if (e.enMano(t.getKey()) == null) continue;
            String coste = t.getValue();
            String pips = coste.replaceAll("[0-9]", "");
            int total = pips.length();
            for (char ch : coste.toCharArray()) if (Character.isDigit(ch)) total += ch - '0';
            if (e.manaTotal() < total || !e.alcanzanColores(pips)) continue;
            for (Linea l : ls) if (l.proximoTurno && l.turnoExtra == null) l.turnoExtra = t.getKey() + " (" + coste + ")";
        }
    }

    /** Líneas que no puedes hacer ahora pero sí en tu próximo turno. */
    public static int proximas() {
        int n = 0;
        for (Linea l : lineas) if (l.proximoTurno) n++;
        return n;
    }

    public static int abiertas() {
        int n = 0;
        for (Linea l : lineas) if (l.abierta) n++;
        return n;
    }

    // ------------------------------------------------------------------------------------------------------------------
    // Guías
    // ------------------------------------------------------------------------------------------------------------------

    static File carpetaGuardadas() {
        return new File(ForgeConstants.USER_DIR, "combos");
    }

    private static File carpetaDescargas() {
        try {
            String d = GuiBase.getDownloadsDir();
            return d == null ? null : new File(d, "forge-combos");
        } catch (RuntimeException ex) {
            return null;
        }
    }

    private static void leerCarpeta(File dir, List<Guia> out) {
        if (dir == null || !dir.isDirectory()) return;
        File[] fs = dir.listFiles((d, n) -> n.toLowerCase().endsWith(".txt"));
        if (fs == null) return;
        java.util.Arrays.sort(fs);
        for (File f : fs) {
            try {
                Guia g = Guia.leer(new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8));
                if (!g.lineas.isEmpty()) {
                    out.add(g);
                    origenes.add(f.getPath());
                }
            } catch (Exception ex) {
                // archivo ilegible: se ignora
            }
        }
    }

    public static synchronized List<Guia> guias() {
        if (guias == null) {
            List<Guia> l = new ArrayList<>();
            origenes.clear();
            for (String t : GuiaIncluida.TEXTOS) {
                l.add(Guia.leer(t));
                origenes.add("incluida en la app");
            }
            leerCarpeta(carpetaDescargas(), l);
            leerCarpeta(carpetaGuardadas(), l);
            guias = l;
        }
        return guias;
    }

    /** Lee una guía pegada, la guarda en la carpeta de Forge y devuelve un resumen (o el error). */
    public static synchronized String guardar(String texto) {
        if (texto == null || texto.trim().isEmpty()) return "El portapapeles está vacío. Copia primero el texto de la guía.";
        Guia g = Guia.leer(texto);
        if (g.lineas.isEmpty()) return "Eso no parece una guía: no encontré ninguna [linea].\n\n" + g.resumen();
        if (g.comandante.isEmpty()) return "A la guía le falta la línea \"comandante: ...\" para saber cuándo usarla.";
        File dir = carpetaGuardadas();
        if (!dir.isDirectory() && !dir.mkdirs()) return "No pude crear la carpeta " + dir.getPath();
        String nombre = g.comandante.replaceAll("[^A-Za-z0-9]+", "-").toLowerCase() + ".txt";
        File f = new File(dir, nombre);
        try {
            Files.write(f.toPath(), texto.getBytes(StandardCharsets.UTF_8));
        } catch (Exception ex) {
            return "No pude guardar la guía: " + ex.getMessage();
        }
        guias = null;
        firma = "";
        ultimo = 0;
        return "Guía guardada y activa.\n\n" + g.resumen();
    }

    /** Borra las guías cargadas desde el portapapeles y vuelve a la que trae la app. */
    public static synchronized String borrarGuardadas() {
        File[] fs = carpetaGuardadas().listFiles((d, n) -> n.toLowerCase().endsWith(".txt"));
        int n = 0;
        if (fs != null) for (File f : fs) if (f.delete()) n++;
        guias = null;
        firma = "";
        ultimo = 0;
        return n == 0 ? "No había guías cargadas." : "Borré " + n + " guía(s) cargada(s). Se usa la que trae la app.";
    }

    public static synchronized String origen(Guia g) {
        List<Guia> l = guias();
        int i = l.indexOf(g);
        return i >= 0 && i < origenes.size() ? origenes.get(i) : "";
    }

    private static Guia guiaPara(Player p) {
        Guia elegida = null;
        for (Guia g : guias()) {
            for (Card c : p.getCommanders()) if (c.getName().equals(g.comandante)) elegida = g;
        }
        return elegida;
    }

    // ------------------------------------------------------------------------------------------------------------------
    // Partida
    // ------------------------------------------------------------------------------------------------------------------

    /** Se llama desde el dibujo de la pantalla; recalcula como mucho cada 400 ms y solo si algo cambió. */
    public static void refrescar(final Game game) {
        final long ahora = System.currentTimeMillis();
        if (ahora - ultimo < CADA_MS) return;
        ultimo = ahora;
        try {
            if (game == null || game.isGameOver() || !game.getRules().hasCommander()) {
                activa = null;
                commander = false;
                return;
            }
            Player yo = null;
            for (Player p : game.getPlayers()) {
                if (!p.isAI()) { yo = p; break; }
            }
            commander = yo != null;
            Guia g = yo == null ? null : guiaPara(yo);
            if (g == null) {
                activa = null;
                lineas = Collections.emptyList();
                return;
            }
            final String f = firma(game, yo) + System.identityHashCode(g);
            activa = g;
            if (f.equals(firma)) return;
            final Estado e = foto(game, yo, g);
            lineas = new MotorCombos(e, g).analizar();
            for (Linea l : lineas) Pago.planear(e, l);
            marcarProximoTurno(game, yo, g, lineas);
            turnoExtra(e, g, lineas);
            GameStage etapa = game.getAge();
            consejo = etapa == GameStage.Mulligan || etapa == GameStage.BeforeMulligan ? ConsejoMulligan.evaluar(e, g, cartasAlFondo(game, yo)) : null;
            ultimaFoto = e;
            mana = e.manaTotal();
            firma = f;
        } catch (RuntimeException ex) {
            // la partida cambió mientras la leíamos: se vuelve a intentar en la próxima vuelta
            firma = "";
        }
    }

    private static String firma(final Game game, final Player p) {
        StringBuilder sb = new StringBuilder();
        PhaseHandler ph = game.getPhaseHandler();
        sb.append(game.getAge()).append(ph.getPhase()).append(ph.isPlayerTurn(p)).append('|').append(p.getManaPool().totalMana()).append('|')
                .append(p.getLandsPlayedThisTurn()).append('|').append(p.getLife());
        for (ZoneType z : new ZoneType[] {ZoneType.Hand, ZoneType.Battlefield, ZoneType.Graveyard, ZoneType.Exile, ZoneType.Command}) {
            sb.append('|');
            for (Card c : p.getCardsIn(z)) {
                sb.append(c.getId());
                if (c.isTapped()) sb.append('t');
                if (c.isSick()) sb.append('s');
                sb.append(',');
            }
        }
        return sb.toString();
    }

    /** Colores que puede dar Chrome Mox desde la mano: los de las cartas que podría exiliar (de color, no tierra ni artefacto, no pieza). */
    static String coloresParaMox(final Player p, final Guia g, final Card mox) {
        java.util.Set<String> piezas = new java.util.HashSet<>();
        for (Guia.LineaDef d : g.lineas) piezas.addAll(d.piezas);
        StringBuilder sb = new StringBuilder();
        for (Card c : p.getCardsIn(ZoneType.Hand)) {
            if (c == mox || c.isLand() || c.isArtifact() || piezas.contains(c.getName()) || g.tutor(c.getName()) != null) continue;
            ColorSet col = c.getColor();
            if (col.hasWhite() && sb.indexOf("W") < 0) sb.append('W');
            if (col.hasBlue() && sb.indexOf("U") < 0) sb.append('U');
            if (col.hasBlack() && sb.indexOf("B") < 0) sb.append('B');
            if (col.hasRed() && sb.indexOf("R") < 0) sb.append('R');
            if (col.hasGreen() && sb.indexOf("G") < 0) sb.append('G');
        }
        return sb.toString();
    }

    /** Mulligan de Londres: cuántas cartas pondrás al fondo si te quedas esta mano (el primer mulligan es gratis). */
    static int cartasAlFondo(final Game game, final Player p) {
        try {
            int n = p.getStats().getMulliganCount();
            boolean gratis = game.getPlayers().size() > 2 || game.getRules().hasCommander();
            return Math.max(0, n - (gratis ? 1 : 0));
        } catch (RuntimeException ex) {
            return 0;
        }
    }

    static Carta carta(final Card c) {
        Carta k = new Carta(c.getName());
        k.vm = c.getCMC();
        k.fuerza = c.getNetPower();
        k.criatura = c.isCreature();
        k.artefacto = c.isArtifact();
        k.encantamiento = c.isEnchantment();
        k.tierra = c.isLand();
        k.planeswalker = c.isPlaneswalker();
        ColorSet col = c.getColor();
        k.verde = col.hasGreen();
        k.roja = col.hasRed();
        k.legendaria = c.getType().isLegendary();
        k.girada = c.isTapped();
        k.mareada = c.isSick();
        k.daMana = !c.getManaAbilities().isEmpty();
        k.daManaCriatura = c.isCreature() && k.daMana;
        k.pips = pips(c);
        if (k.daMana) k.colores = coloresQueDa(c);
        return k;
    }

    /** Símbolos de color del coste: {X}{R}{G}{W} da "RGW". Los híbridos y pirexianos no cuentan. */
    static String pips(final Card c) {
        StringBuilder sb = new StringBuilder();
        try {
            for (ManaCostShard s : c.getManaCost()) {
                if (!s.isMonoColor() || s.isPhyrexian() || s.isOr2Generic()) continue;
                if (s.isWhite()) sb.append('W');
                else if (s.isBlue()) sb.append('U');
                else if (s.isBlack()) sb.append('B');
                else if (s.isRed()) sb.append('R');
                else if (s.isGreen()) sb.append('G');
            }
        } catch (RuntimeException ex) {
            return "";
        }
        return sb.toString();
    }

    /** Colores que puede dar una carta con sus habilidades de maná: "G", "WG", "WUBRG", "C"... ("*" = según los colores en el campo) */
    static String coloresQueDa(final Card c) {
        StringBuilder sb = new StringBuilder();
        String imp = coloresImpronta(c);
        if (imp != null) return imp;
        for (SpellAbility sa : c.getManaAbilities()) {
            if (sa.getManaPart() == null) continue;
            // las que piden maná ({1},{T}: uno de cualquier color, como Talon Gates) solo cambian el color: no cuentan
            try { if (sa.getPayCosts() != null && sa.getPayCosts().hasManaCost()) continue; } catch (RuntimeException ex) { /* sin coste */ }
            String p = sa.getManaPart().getOrigProduced();
            if (p == null) continue;
            if (p.contains("EachColorAmong")) return "*";
            if (p.contains("Any") || p.contains("Chosen")) return "WUBRG";
            for (String t : p.replace("Combo", " ").trim().split("\\s+")) {
                if (t.length() == 1 && "WUBRGC".contains(t) && sb.indexOf(t) < 0) sb.append(t);
            }
        }
        return sb.length() == 0 ? "WUBRG" : sb.toString();
    }

    /** Chrome Mox (y parecidos): da los colores de la carta exiliada con él. "" si no da nada; null si no es de impronta. */
    /** Hay un permanente tuyo de ese tipo (Forest) para sacrificar; para el próximo turno vale también una tierra de ese tipo en la mano. */
    static boolean tieneTipo(Player p, String tipo, boolean proximo) {
        for (Card c : p.getCardsIn(ZoneType.Battlefield)) if (c.getType().hasStringType(tipo)) return true;
        if (proximo) for (Card c : p.getCardsIn(ZoneType.Hand)) if (c.isLand() && c.getType().hasStringType(tipo)) return true;
        return false;
    }

    static String coloresImpronta(final Card c) {
        boolean deImpronta = c.getName().equals("Chrome Mox");
        for (SpellAbility sa : c.getManaAbilities()) {
            if (sa.getManaPart() == null) continue;
            String p = sa.getManaPart().getOrigProduced();
            if (p != null && p.contains("Imprint")) deImpronta = true;
        }
        if (!deImpronta) return null;
        StringBuilder sb = new StringBuilder();
        try {
            for (Card i : c.getImprintedCards()) {
                ColorSet col = i.getColor();
                if (col.hasWhite() && sb.indexOf("W") < 0) sb.append('W');
                if (col.hasBlue() && sb.indexOf("U") < 0) sb.append('U');
                if (col.hasBlack() && sb.indexOf("B") < 0) sb.append('B');
                if (col.hasRed() && sb.indexOf("R") < 0) sb.append('R');
                if (col.hasGreen() && sb.indexOf("G") < 0) sb.append('G');
            }
        } catch (RuntimeException ex) {
            return null;
        }
        return sb.toString();
    }

    /** Como ConsejoMulligan.pagar, pero gasta también el origen de cada unidad y dice con qué se pagó (null si no alcanza). */
    static String pagarConOrigen(final Estado e, final String pips, final int total) {
        if (e.origen.size() != e.unidades.size()) return ConsejoMulligan.pagar(e.unidades, pips, total) ? "tu maná" : null;
        List<String> u = new ArrayList<>(e.unidades);
        List<String> o = new ArrayList<>(e.origen);
        java.util.LinkedHashMap<String, StringBuilder> usado = new java.util.LinkedHashMap<>();
        for (char p : pips.toCharArray()) {
            int mejor = -1;
            for (int i = 0; i < u.size(); i++) if (u.get(i).indexOf(p) >= 0 && (mejor < 0 || u.get(i).length() < u.get(mejor).length())) mejor = i;
            if (mejor < 0) return null;
            usar(usado, o.remove(mejor), String.valueOf(p));
            u.remove(mejor);
        }
        for (int n = pips.length(); n < total; n++) {
            if (u.isEmpty()) return null;
            int menos = 0;
            for (int i = 1; i < u.size(); i++) if (u.get(i).length() < u.get(menos).length()) menos = i;
            String col = u.remove(menos);
            usar(usado, o.remove(menos), col.length() == 1 ? col : "1");
        }
        e.unidades.clear(); e.unidades.addAll(u);
        e.origen.clear(); e.origen.addAll(o);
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

    private static void agregar(List<String> l, String colores, int n) {
        for (int i = 0; i < n; i++) l.add(colores);
    }

    private static int vida; // la tuya, para Treasonous Ogre
    private static int vocalesSticker = 4;
    private static boolean cradleEnBiblioteca, esgEnBiblioteca, tumbaEnBiblioteca;

    /** El sticker de nombre con más vocales distintas entre tus hojas de esta partida (4 si no se puede leer). */
    private static int vocalesSticker(final Player p) {
        int mejor = -1;
        try {
            for (forge.game.card.sticker.Sticker s : forge.game.card.sticker.StickerSheet.getAvailableStickers(p)) {
                if (s.getKind() == forge.game.card.sticker.StickerKind.NAME) mejor = Math.max(mejor, s.getUniqueVowelCount());
            }
        } catch (RuntimeException ex) {
            return 4;
        }
        return mejor < 0 ? 4 : mejor;
    }

    private static int valor(String v, int criaturas, int colores, int manoRival, int defecto) {
        if (v == null) return defecto;
        switch (v) {
            case "sticker-3": return Math.max(0, vocalesSticker - 3); // _____ Goblin: cuesta 3, da una R por vocal
            case "vida-3": return Math.max(0, (vida - 1) / 3); // 3 de vida por maná, sin quedarte en 0
            case "criaturas": return criaturas;
            case "colores": return Math.max(1, colores);
            case "mano-rival-3": return Math.max(0, manoRival - 3);
            case "pacto-esg": return esgEnBiblioteca ? 1 : 0; // Summoner's Pact busca Elvish Spirit Guide y la exilias
            case "cradle-1": return Math.max(cradleEnBiblioteca ? Math.max(0, criaturas - 1) : 0, tumbaEnBiblioteca ? 1 : 0); // Crop Rotation trae Gaea's Cradle o Ancient Tomb
            default:
                try {
                    return Integer.parseInt(v.trim());
                } catch (NumberFormatException ex) {
                    return defecto;
                }
        }
    }

    static Estado foto(final Game game, final Player p, final Guia g) { return foto(game, p, g, false); }

    /**
     * proximo: cómo estarías en la fase principal de tu próximo turno con las mismas cartas: todo enderezado, sin
     * mareo, la reserva vacía y con la tierra del turno.
     */
    static Estado foto(final Game game, final Player p, final Guia g, final boolean proximo) {
        Estado e = new Estado();
        PhaseHandler ph = game.getPhaseHandler();
        e.miTurno = proximo || ph.isPlayerTurn(p);
        try { e.empiezas = ph.getPlayerTurn() == null || ph.getPlayerTurn() == p; } catch (RuntimeException ex) { /* antes de empezar */ }
        e.fasePrincipal = proximo || (ph.getPhase() != null && ph.getPhase().isMain());
        e.vida = p.getLife();
        vida = e.vida;
        cradleEnBiblioteca = false;
        esgEnBiblioteca = false;
        tumbaEnBiblioteca = false;
        for (Card c : p.getCardsIn(ZoneType.Library)) {
            if (c.getName().equals("Gaea's Cradle")) cradleEnBiblioteca = true;
            if (c.getName().equals("Elvish Spirit Guide")) esgEnBiblioteca = true;
            if (c.getName().equals("Ancient Tomb")) tumbaEnBiblioteca = true;
        }
        vocalesSticker = vocalesSticker(p);
        e.vocalesSticker = vocalesSticker;

        int criaturas = 0;
        int mascara = 0;
        int extraElfo = 0;
        for (Card c : p.getCardsIn(ZoneType.Battlefield)) {
            if (c.isCreature()) criaturas++;
            if (!c.isLand()) mascara |= c.getColor().getColor();
            Guia.Mana m = g.mana.get(c.getName());
            if (m != null) extraElfo += m.extraPorElfo;
        }
        ColorSet enCampo = ColorSet.fromMask(mascara);
        e.coloresEnCampo = enCampo.countColors();
        StringBuilder cadaColor = new StringBuilder();
        if (enCampo.hasWhite()) cadaColor.append('W');
        if (enCampo.hasBlue()) cadaColor.append('U');
        if (enCampo.hasBlack()) cadaColor.append('B');
        if (enCampo.hasRed()) cadaColor.append('R');
        if (enCampo.hasGreen()) cadaColor.append('G');
        int manoRival = 0;
        for (Player o : p.getOpponents()) manoRival = Math.max(manoRival, o.getCardsIn(ZoneType.Hand).size());

        int manaCampo = proximo ? 0 : p.getManaPool().totalMana();
        if (!proximo) {
            // la reserva, con el color real de cada maná (el sticker del Goblin da R, Seething Song R...)
            int contados = 0;
            String[] letra = {"W", "U", "B", "R", "G", "C"};
            byte[] col = forge.card.MagicColor.WUBRGC;
            for (int i = 0; i < col.length; i++) {
                int n = p.getManaPool().getAmountOfColor(col[i]);
                agregar(e.unidades, letra[i], n);
                contados += n;
            }
            agregar(e.unidades, "WUBRG", Math.max(0, manaCampo - contados)); // lo que no se pudo leer: cualquiera
            e.origen("el maná que ya tienes en la reserva");
        }
        int grupo = 0;              // fuentes de un solo color (Lion's Eye Diamond)
        int mejorMana = 0;          // para Formidable Speaker: el permanente que más maná da
        String mejorColor = "WUBRG";
        String mejorNombre = null;
        int endereza = -1;
        for (Card c : p.getCardsIn(ZoneType.Battlefield)) {
            Guia.Mana me = g.mana.get(c.getName());
            if (me != null && me.endereza >= 0 && ((proximo && !(c.isTapped() && me.noEndereza)) || (!c.isTapped() && !c.isSick()))) endereza = endereza < 0 ? me.endereza : Math.min(endereza, me.endereza);
        }
        for (Card c : p.getCardsIn(ZoneType.Battlefield)) {
            Carta k = carta(c);
            Guia.Mana m = g.mana.get(c.getName());
            boolean sigueGirada = proximo && c.isTapped() && m != null && m.noEndereza; // Grim Monolith, Mana Vault
            if (proximo) { k.girada = sigueGirada; k.mareada = false; }
            boolean sinGirar = m != null && m.sinGirar;
            boolean sinSacrificio = m != null && m.sacrifica != null && !tieneTipo(p, m.sacrifica, proximo);
            if (c.isCreature() && (proximo || !c.isSick()) && !sinGirar && (m == null || m.sacrifica == null) && !c.getManaAbilities().isEmpty()) {
                // la giras para pagar y Village Bell-Ringer la endereza: da su maná otra vez
                e.manaEnderezable += valor(m == null ? null : m.campo, criaturas, e.coloresEnCampo, manoRival, 1) + extraElfo;
            }
            if (!c.getManaAbilities().isEmpty() && !sigueGirada && (proximo || sinGirar || (!c.isTapped() && !c.isSick()))) {
                k.mana = valor(m == null ? null : m.campo, criaturas, e.coloresEnCampo, manoRival, 1);
                if (c.isCreature() && !sinGirar && k.mana > 0) k.mana += extraElfo;
                String col = m != null && m.color != null ? m.color : coloresQueDa(c);
                if (coloresImpronta(c) != null) col = coloresImpronta(c); // Chrome Mox: el color de lo exiliado
                if (col.isEmpty()) k.mana = 0;   // Chrome Mox sin impronta (o con una incolora)
                if (sinSacrificio) k.mana = 0;   // Orcish Lumberjack sin un Forest que sacrificar
                manaCampo += k.mana;
                if (c.getCounters(forge.game.card.CounterEnumType.LUCK) > 0) col = "WUBRG"; // Gemstone Caverns con suerte
                if (k.mana > mejorMana && !sinGirar && (m == null || m.endereza < 0)) {
                    mejorMana = k.mana;
                    mejorNombre = c.getName();
                    mejorColor = col.equals("*") ? (cadaColor.length() > 0 ? cadaColor.substring(0, 1) : "G") : col;
                }
                if (col.equals("*")) {
                    // Bloom Tender / Faeburrow Elder: un maná de cada color entre tus permanentes
                    // (lo que pase del número de colores es la G extra de Badgermole Cub)
                    for (int i = 0; i < k.mana; i++) e.unidades.add(i < cadaColor.length() ? String.valueOf(cadaColor.charAt(i)) : "G");
                } else if (m != null && m.unColor) {
                    agregar(e.unidades, "=" + (char) ('a' + grupo++) + col, k.mana);
                } else {
                    int extraG = c.isCreature() && !sinGirar && k.mana > 0 ? extraElfo : 0;
                    agregar(e.unidades, col, k.mana - extraG);
                    agregar(e.unidades, "G", extraG);
                }
                e.origen(c.getName());
                if (m != null && m.nota != null && k.mana > 0) {
                    e.manaConNota += k.mana;
                    if (!e.notasMana.contains(m.nota)) e.notasMana.add(m.nota);
                    if (!e.notasManaCartas.contains(c.getName())) e.notasManaCartas.add(c.getName());
                }
            }
            e.campo.add(k);
        }
        if (endereza >= 0 && mejorMana > endereza) {
            // Formidable Speaker: paga {1}, gira y endereza el permanente que más maná da, y vuelve a girarlo
            int gana = mejorMana - endereza;
            manaCampo += gana;
            agregar(e.unidades, mejorColor, gana);
            e.origen("Formidable Speaker: endereza a " + (mejorNombre == null ? "tu mejor fuente" : mejorNombre) + " y gírala otra vez");
        }
        boolean tierraEnMano = false;
        int extra = 0;
        List<Carta> pendientes = new ArrayList<>(); // rituales y parecidos que cuestan maná (Jeska's Will, Grim Monolith)
        for (Card c : p.getCardsIn(ZoneType.Hand)) {
            Carta k = carta(c);
            e.mano.add(k);
            if (c.isLand() && !c.getManaAbilities().isEmpty()) tierraEnMano = true;
            Guia.Mana m = g.mana.get(c.getName());
            int r = m == null ? 0 : valor(m.mano, criaturas, e.coloresEnCampo, manoRival, 0);
            String colMano = m == null || m.color == null ? "WUBRG" : m.color;
            if (r > 0 && c.getName().equals("Chrome Mox")) {
                colMano = coloresParaMox(p, g, c);
                if (colMano.isEmpty()) r = 0; // nada que exiliar: no da maná
            }
            if (r > 0 && k.vm > 0 && !m.gratis) {
                pendientes.add(k); // se paga: va al final, con el resto del maná ya contado
            } else if (r > 0) {
                extra += r;
                agregar(e.unidades, colMano, r);
                e.origen(c.getName() + " (de la mano)");
                e.rapidasMano.add(c.getName());
                e.manaDeMano.put(c.getName(), r);
            }
        }
        if (e.miTurno && e.fasePrincipal && tierraEnMano && (proximo || p.getLandsPlayedThisTurn() < p.getMaxLandPlays())) {
            manaCampo += 1;
            StringBuilder t = new StringBuilder();
            for (Card c : p.getCardsIn(ZoneType.Hand)) {
                if (!c.isLand()) continue;
                for (char x : coloresQueDa(c).toCharArray()) if (t.indexOf(String.valueOf(x)) < 0) t.append(x);
            }
            e.unidades.add(t.length() == 0 ? "WUBRG" : t.toString());
            e.origen("la tierra que bajes este turno");
        }
        // los que cuestan: se pagan con sus colores (Jeska's Will pide R) y dan todo lo suyo; si no se pueden pagar no cuentan
        pendientes.sort(java.util.Comparator.comparingInt((Carta k) -> k.vm));
        for (Carta k : pendientes) {
            Guia.Mana m = g.mana.get(k.nombre);
            int r = valor(m.mano, criaturas, e.coloresEnCampo, manoRival, 0);
            String conQue = pagarConOrigen(e, k.pips, k.vm);
            if (conQue == null) continue;
            String col = m.color != null ? m.color : "WUBRG";
            String como = "";
            if ("cradle-1".equals(m.mano)) {
                boolean cuna = cradleEnBiblioteca && criaturas - 1 >= (tumbaEnBiblioteca ? 1 : 0);
                if (!cuna) col = "C";
                como = ", sacrificando una tierra que ya giraste, y busca " + (cuna ? "Gaea's Cradle (da " + criaturas + " G, una por criatura)" : "Ancient Tomb (da 2, y te hace 2 de daño)");
            } else if ("mano-rival-3".equals(m.mano)) {
                como = " (el rival con más cartas tiene " + manoRival + ")";
            }
            agregar(e.unidades, col, k.vm + r);
            e.origen(k.nombre);
            e.preparar.add("Lanza " + k.nombre + " (" + k.vm + ") pagando " + conQue + como + ": te da " + (k.vm + r) + (col.length() == 1 ? " " + col : "") + ".");
            extra += r;
            e.rapidasMano.add(k.nombre);
            e.manaDeMano.put(k.nombre, r);
        }
        e.manaCampo = manaCampo;
        e.manaMano = extra;

        for (Card c : p.getCardsIn(ZoneType.Graveyard)) e.cementerio.add(carta(c));
        for (Card c : p.getCardsIn(ZoneType.Exile)) e.exilio.add(carta(c));
        for (Card c : p.getCardsIn(ZoneType.Library)) e.biblioteca.add(carta(c));
        for (Card c : p.getCardsIn(ZoneType.Command)) e.mando.add(carta(c));
        for (Card c : p.getCommanders()) {
            if (c.getName().equals(g.comandante)) e.impuesto = 2 * p.getCommanderCast(c);
        }
        return e;
    }
}
