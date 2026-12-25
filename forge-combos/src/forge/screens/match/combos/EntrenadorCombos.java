package forge.screens.match.combos;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import forge.card.ColorSet;
import forge.game.Game;
import forge.game.card.Card;
import forge.game.phase.PhaseHandler;
import forge.game.player.Player;
import forge.game.zone.ZoneType;

/**
 * Lee la partida de Forge, la copia en un {@link Estado} y le pide al motor las líneas abiertas. Solo se activa en
 * partidas de Commander cuyo jugador humano usa el mazo de Rocco. No cambia nada del juego: solo mira.
 */
public final class EntrenadorCombos {
    private static final long CADA_MS = 400;

    private static long ultimo;
    private static String firma = "";
    private static boolean activo;
    private static List<Linea> lineas = Collections.emptyList();
    private static int mana;

    private EntrenadorCombos() {}

    public static boolean activo() { return activo; }
    public static List<Linea> lineas() { return lineas; }
    public static int mana() { return mana; }

    public static int abiertas() {
        int n = 0;
        for (Linea l : lineas) if (l.abierta) n++;
        return n;
    }

    /** Se llama desde el dibujo de la pantalla; recalcula como mucho cada 400 ms y solo si algo cambió. */
    public static void refrescar(final Game game) {
        final long ahora = System.currentTimeMillis();
        if (ahora - ultimo < CADA_MS) return;
        ultimo = ahora;
        try {
            if (game == null || game.isGameOver() || !game.getRules().hasCommander()) {
                activo = false;
                return;
            }
            Player yo = null;
            for (Player p : game.getPlayers()) {
                if (!p.isAI()) { yo = p; break; }
            }
            if (yo == null || !usaElMazo(yo)) {
                activo = false;
                return;
            }
            activo = true;
            final String f = firma(game, yo);
            if (f.equals(firma)) return;
            final Estado e = foto(game, yo);
            lineas = new MotorRocco(e).analizar();
            mana = e.manaTotal();
            firma = f;
        } catch (RuntimeException ex) {
            // la partida cambió mientras la leíamos: se vuelve a intentar en la próxima vuelta
            firma = "";
        }
    }

    private static boolean usaElMazo(final Player p) {
        Set<String> nombres = new HashSet<>();
        for (ZoneType z : new ZoneType[] {ZoneType.Library, ZoneType.Hand, ZoneType.Battlefield, ZoneType.Graveyard,
                ZoneType.Exile, ZoneType.Command}) {
            for (Card c : p.getCardsIn(z)) nombres.add(c.getName());
        }
        int n = 0;
        for (String s : MotorRocco.PIEZAS) if (nombres.contains(s)) n++;
        return n >= 8;
    }

    private static String firma(final Game game, final Player p) {
        StringBuilder sb = new StringBuilder();
        PhaseHandler ph = game.getPhaseHandler();
        sb.append(ph.getPhase()).append(ph.isPlayerTurn(p)).append('|').append(p.getManaPool().totalMana()).append('|')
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
        k.daManaCriatura = c.isCreature() && !c.getManaAbilities().isEmpty();
        return k;
    }

    /** Cartas cuya habilidad de maná no gira la carta (se sacrifican), así que valen aunque estén mareadas. */
    private static final Set<String> SIN_GIRAR = new HashSet<>(java.util.Arrays.asList("Tinder Wall", "Wild Cantor", "Lotus Petal"));

    private static int manaDe(final Card c, final int criaturas, final int colores) {
        switch (c.getName()) {
            case "Sol Ring": case "Ancient Tomb": case "Tinder Wall": case "Shaman of Forgotten Ways": case "Orcish Lumberjack":
                return 2;
            case "Mana Vault": case "Grim Monolith":
                return 3;
            case "Gaea's Cradle":
                return criaturas;
            case "Bloom Tender": case "Faeburrow Elder":
                return Math.max(1, colores);
            case "Springleaf Drum": case "Lion's Eye Diamond": case "High Market":
                return 0;
            default:
                return 1;
        }
    }

    static Estado foto(final Game game, final Player p) {
        Estado e = new Estado();
        PhaseHandler ph = game.getPhaseHandler();
        e.miTurno = ph.isPlayerTurn(p);
        e.fasePrincipal = ph.getPhase() != null && ph.getPhase().isMain();
        e.vida = p.getLife();

        int criaturas = 0;
        int mascara = 0;
        boolean badgermole = false;
        for (Card c : p.getCardsIn(ZoneType.Battlefield)) {
            if (c.isCreature()) criaturas++;
            if (!c.isLand()) mascara |= c.getColor().getColor();
            if (c.getName().equals("Badgermole Cub")) badgermole = true;
        }
        e.coloresEnCampo = ColorSet.fromMask(mascara).countColors();

        int manaCampo = p.getManaPool().totalMana();
        for (Card c : p.getCardsIn(ZoneType.Battlefield)) {
            Carta k = carta(c);
            if (!c.getManaAbilities().isEmpty() && !c.isTapped() && (!c.isSick() || SIN_GIRAR.contains(c.getName()))) {
                k.mana = manaDe(c, criaturas, e.coloresEnCampo);
                if (badgermole && c.isCreature() && !SIN_GIRAR.contains(c.getName())) k.mana++;
                manaCampo += k.mana;
            }
            e.campo.add(k);
        }
        boolean tierraEnMano = false;
        for (Card c : p.getCardsIn(ZoneType.Hand)) {
            e.mano.add(carta(c));
            if (c.isLand() && !c.getManaAbilities().isEmpty()) tierraEnMano = true;
        }
        if (e.miTurno && e.fasePrincipal && tierraEnMano && p.getLandsPlayedThisTurn() < p.getMaxLandPlays()) {
            manaCampo += 1;
        }
        e.manaCampo = manaCampo;
        e.manaMano = manaRapida(e, p);

        for (Card c : p.getCardsIn(ZoneType.Graveyard)) e.cementerio.add(carta(c));
        for (Card c : p.getCardsIn(ZoneType.Exile)) e.exilio.add(carta(c));
        for (Card c : p.getCardsIn(ZoneType.Library)) e.biblioteca.add(carta(c));
        for (Card c : p.getCardsIn(ZoneType.Command)) {
            e.mando.add(carta(c));
        }
        for (Card c : p.getCommanders()) {
            if (c.getName().equals(MotorRocco.ROCCO)) e.impuesto = 2 * p.getCommanderCast(c);
        }
        return e;
    }

    /** Maná extra de las cartas rápidas de la mano (lo que suman de más, ya descontado lo que cuestan). */
    private static int manaRapida(final Estado e, final Player p) {
        int extra = 0;
        int noTierras = 0;
        for (Carta c : e.mano) if (!c.tierra && !c.artefacto) noTierras++;
        int manoRival = 0;
        for (Player o : p.getOpponents()) manoRival = Math.max(manoRival, o.getCardsIn(ZoneType.Hand).size());
        List<String> usadas = new ArrayList<>();
        for (Carta c : e.mano) {
            int m;
            switch (c.nombre) {
                case "Elvish Spirit Guide": case "Simian Spirit Guide": case "Lotus Petal": case "Rite of Flame":
                case "Sol Ring": case "Grim Monolith": case "Tinder Wall":
                    m = 1; break;
                case "Seething Song": case "Mana Vault": case "_____ Goblin":
                    m = 2; break;
                case "Chrome Mox":
                    m = noTierras > 0 ? 1 : 0; break;
                case "Jeska's Will":
                    m = Math.max(0, manoRival - 3); break;
                default:
                    m = 0;
            }
            if (m > 0) {
                extra += m;
                usadas.add(c.nombre);
            }
        }
        e.rapidasMano.addAll(usadas);
        return extra;
    }
}
