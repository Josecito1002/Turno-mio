package forge.screens.match.combos;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Líneas de combo del mazo de Rocco, Cabaretti Caterer (cEDH, "Chain-Linked Cafeteria" con Pia y Phyrexian Dreadnought).
 *
 * <p>Para cada línea busca la ruta más barata con lo que tienes en mano, en el campo, en el cementerio y en la zona de
 * mando, y la compara con el maná que puedes sacar. Los tutores se encadenan (por ejemplo Rocco con X=3 busca a Pia, y
 * Pia busca Food Chain), cada carta se usa una sola vez y no se cuentan los colores del maná: es una ayuda para ver la
 * línea, no un juez de reglas.
 */
public class MotorRocco {
    // nombres de carta tal como los usa Forge
    public static final String ROCCO = "Rocco, Cabaretti Caterer";
    static final String KIKI = "Kiki-Jiki, Mirror Breaker";
    static final String BELL = "Village Bell-Ringer";
    static final String FELIDAR = "Felidar Guardian";
    static final String COERCIVE = "Coercive Recruiter";
    static final String JOLLY = "The Jolly Balloon Man";
    static final String FOOD = "Food Chain";
    static final String SQUEE = "Squee, the Immortal";
    static final String KARMIC = "Karmic Guide";
    static final String ALTAR = "Ashnod's Altar";
    static final String PIA = "Pia, Aether Ascetic";
    static final String ACADEMY = "Academy Rector";
    static final String ARENA = "Arena Rector";
    static final String VIVIEN = "Vivien on the Hunt";
    static final String POD = "Birthing Pod";
    static final String FINALE = "Finale of Devastation";
    static final String RHYTHM = "Nature's Rhythm";
    static final String EVOLUTION = "Eldritch Evolution";
    static final String PACT = "Summoner's Pact";
    static final String IMPERIAL = "Imperial Recruiter";
    static final String SPEAKER = "Formidable Speaker";
    static final String RANGER = "Ranger-Captain of Eos";
    static final String DREADNOUGHT = "Phyrexian Dreadnought";
    static final String FURY = "Fury";
    static final String PYRO = "Pyrokinesis";
    static final String THUNDERCLAP = "Thunderclap";
    static final String PLUNGE = "Infernal Plunge";
    static final String METAMORPHOSIS = "Metamorphosis";
    static final String QUARRY = "Lazotep Quarry";
    static final String MARKET = "High Market";
    static final String MINSC = "Minsc & Boo, Timeless Heroes";
    static final String WIREWOOD = "Wirewood Symbiote";
    static final String BLOOM = "Bloom Tender";
    static final String FAEBURROW = "Faeburrow Elder";
    static final String FALLAJI = "Fallaji Wayfarer";

    /** Cartas que indican que el mazo es este: el entrenador solo se muestra si tienes al menos varias. */
    public static final List<String> PIEZAS = Arrays.asList(ROCCO, KIKI, BELL, FELIDAR, COERCIVE, JOLLY, FOOD, SQUEE,
            KARMIC, ACADEMY, ARENA, VIVIEN, POD, PIA, DREADNOUGHT, WIREWOOD, FALLAJI);

    static final String GANAR_TOKENS = "Gana: con fichas con prisa infinitas, pasa a combate y ataca con todas.";
    static final String GANAR_MANA = "Con maná infinito: activa a Minsc & Boo (-2) sacrificando a Rocco y relánzalo una y otra vez,"
            + " o usa los bucles de Felidar/Bell-Ringer para robar el mazo y rematar fuera de combate.";

    private final Estado e;

    public MotorRocco(Estado e) { this.e = e; }

    // ------------------------------------------------------------------------------------------------------------------
    // Rutas
    // ------------------------------------------------------------------------------------------------------------------

    /** Una forma de conseguir algo: cuánto maná pide, qué cartas gasta y los pasos. */
    static class Ruta {
        int coste, vida;
        final Set<String> usa = new HashSet<>();
        final List<String> pasos = new ArrayList<>();
        final List<String> notas = new ArrayList<>();
        boolean dejaRocco; // Rocco queda en el campo (sirve de criatura de 3 para Vivien o Pod)

        Ruta() {}
        Ruta(int coste, String paso, String... usa) {
            this.coste = coste;
            if (paso != null) pasos.add(paso);
            this.usa.addAll(Arrays.asList(usa));
        }

        boolean choca(Ruta o) {
            for (String s : o.usa) if (usa.contains(s)) return true;
            return false;
        }

        /** Esta ruta y luego la otra, o null si gastan la misma carta. */
        Ruta mas(Ruta o) {
            if (o == null || choca(o)) return null;
            Ruta r = new Ruta();
            r.coste = coste + o.coste;
            r.vida = vida + o.vida;
            r.usa.addAll(usa); r.usa.addAll(o.usa);
            r.pasos.addAll(pasos); r.pasos.addAll(o.pasos);
            for (String n : notas) if (!r.notas.contains(n)) r.notas.add(n);
            for (String n : o.notas) if (!r.notas.contains(n)) r.notas.add(n);
            r.dejaRocco = dejaRocco || o.dejaRocco;
            return r;
        }

        Ruta paso(int extra, String texto) {
            Ruta r = mas(new Ruta(extra, texto));
            return r;
        }

        Ruta nota(String n) {
            if (!notas.contains(n)) notas.add(n);
            return this;
        }
    }

    static final Comparator<Ruta> POR_COSTE = Comparator.comparingInt((Ruta r) -> r.coste).thenComparingInt(r -> r.vida)
            .thenComparingInt(r -> r.usa.size());

    private static List<Ruta> mejores(List<Ruta> l, int n) {
        l.removeIf(r -> r == null);
        l.sort(POR_COSTE);
        return l.size() > n ? new ArrayList<>(l.subList(0, n)) : l;
    }

    private static boolean libre(Ruta r, Set<String> veto) {
        for (String s : r.usa) if (veto.contains(s)) return false;
        return true;
    }

    private int vm(String n) {
        Carta c = e.datos(n);
        return c == null ? 0 : c.vm;
    }

    private String rocco(int x) {
        int total = x + 3 + e.impuesto;
        if (e.enMando(ROCCO) != null) {
            return "Lanza a Rocco desde la zona de mando con X=" + x + " (" + (x + 3) + " de maná"
                    + (e.impuesto > 0 ? " + " + e.impuesto + " de impuesto = " + total : "") + ")";
        }
        return "Lanza a Rocco desde tu mano con X=" + x + " (" + (x + 3) + " de maná)";
    }

    /** Rutas para poner a Rocco a buscar: desde la zona de mando, desde la mano, o devolviéndolo con Wirewood. */
    private List<Ruta> lanzarRocco(int x) {
        List<Ruta> out = new ArrayList<>();
        if (e.enMando(ROCCO) != null) {
            Ruta r = new Ruta(x + 3 + e.impuesto, null, ROCCO);
            r.dejaRocco = true;
            out.add(r);
        } else if (e.enMano(ROCCO) != null) {
            Ruta r = new Ruta(x + 3, null, ROCCO);
            r.dejaRocco = true;
            out.add(r);
        } else if (e.enCampo(ROCCO) != null && e.enCampo(WIREWOOD) != null) {
            Ruta r = new Ruta(x + 3, "Activa Wirewood Symbiote: devuelve a Rocco (es elfo) a tu mano y endereza un elfo de maná",
                    ROCCO, WIREWOOD);
            r.dejaRocco = true;
            out.add(r);
        }
        return out;
    }

    /** Carta de la mano para descartar a Pia o a Formidable Speaker. Squee es la mejor: luego se lanza desde el cementerio. */
    private String descarte(String tutor, Set<String> veto) {
        if (e.enMano(SQUEE) != null && !veto.contains("desc:" + SQUEE)) return SQUEE;
        for (Carta c : e.mano) {
            if (c.nombre.equals(tutor) || veto.contains(c.nombre) || PIEZAS.contains(c.nombre)) continue;
            if (c.tierra) return c.nombre;
        }
        for (Carta c : e.mano) {
            if (c.nombre.equals(tutor) || veto.contains(c.nombre) || PIEZAS.contains(c.nombre)) continue;
            return c.nombre;
        }
        return null;
    }

    private static String claveDescarte(String carta) {
        return carta.equals(SQUEE) ? "desc:" + SQUEE : carta;
    }

    /**
     * Criatura para sacrificar con valor de maná exacto (o mínimo si exacto es false): una del campo que no sea pieza, o
     * Phyrexian Dreadnought desde la mano (1 de maná; se sacrifica con su habilidad en la pila).
     */
    private List<Ruta> forraje(int valor, boolean exacto, Set<String> veto) {
        List<Ruta> out = new ArrayList<>();
        List<Carta> cand = new ArrayList<>(e.campo);
        cand.sort(Comparator.comparingInt((Carta c) -> c.daManaCriatura ? 1 : 0).thenComparingInt(c -> c.vm));
        int vistos = 0;
        for (Carta c : cand) {
            if (!c.criatura || veto.contains(c.nombre)) continue;
            if (exacto ? c.vm != valor : c.vm < valor) continue;
            out.add(new Ruta(0, null, c.nombre));
            if (++vistos >= 3) break;
        }
        if (e.enMano(DREADNOUGHT) != null && !veto.contains(DREADNOUGHT) && (exacto ? valor == 1 : valor <= 1)) {
            out.add(new Ruta(1, "Lanza Phyrexian Dreadnought (1); con su habilidad de entrar en la pila, úsalo de sacrificio",
                    DREADNOUGHT));
        }
        return out;
    }

    private static String nombreCorto(String n) {
        int i = n.indexOf(',');
        return i > 0 ? n.substring(0, i) : n;
    }

    // ------------------------------------------------------------------------------------------------------------------
    // Poner una carta en el campo
    // ------------------------------------------------------------------------------------------------------------------

    /**
     * Rutas para tener la carta en el campo. Con nuevo=true tiene que entrar ahora (para usar su habilidad al entrar).
     * prof limita cuántos tutores se encadenan.
     */
    List<Ruta> alCampo(String n, int prof, boolean nuevo, Set<String> veto) {
        List<Ruta> out = new ArrayList<>();
        Carta c = e.datos(n);
        if (c == null || veto.contains(n)) return out;
        if (!nuevo && e.enCampo(n) != null) {
            out.add(new Ruta(0, null, n));
            return out;
        }
        if (e.enMano(n) != null) {
            out.add(new Ruta(c.vm, "Lanza " + nombreCorto(n) + " (" + c.vm + ")", n));
        }
        if (n.equals(SQUEE) && (e.enCementerio(n) != null || e.enExilio(n) != null)) {
            out.add(new Ruta(3, "Lanza a Squee desde " + (e.enCementerio(n) != null ? "el cementerio" : "el exilio") + " (3)", n));
        }
        if (e.enBiblioteca(n) != null && prof > 0) {
            if (c.criatura) out.addAll(tutoresCriatura(n, c, prof, veto));
            if (c.encantamiento) out.addAll(tutoresEncantamiento(n, c, prof, veto));
            if (c.planeswalker) out.addAll(tutoresPlaneswalker(n, prof, veto));
        }
        out.removeIf(r -> r == null || !libre(r, veto));
        for (Ruta r : out) r.usa.add(n);
        return mejores(out, 12);
    }

    private List<Ruta> tutoresCriatura(String n, Carta c, int prof, Set<String> veto) {
        List<Ruta> out = new ArrayList<>();
        int m = c.vm;
        String corto = nombreCorto(n);
        Set<String> veto2 = new HashSet<>(veto);
        veto2.add(n);

        for (Ruta r : lanzarRocco(m)) {
            out.add(r.paso(0, rocco(m) + " y pon a " + corto + " en el campo"));
        }
        if (e.enMano(FINALE) != null) {
            out.add(new Ruta(m + 2, "Lanza Finale of Devastation con X=" + m + " (" + (m + 2) + ") y pon a " + corto + " en el campo", FINALE));
        }
        if (e.enMano(RHYTHM) != null) {
            out.add(new Ruta(m + 2, "Lanza Nature's Rhythm con X=" + m + " (" + (m + 2) + ") y pon a " + corto + " en el campo", RHYTHM));
        }
        if (e.enMano(EVOLUTION) != null) {
            for (Ruta f : forraje(Math.max(0, m - 2), false, veto2)) {
                String sac = f.usa.iterator().next();
                Ruta r = f.mas(new Ruta(3, "Lanza Eldritch Evolution (3) sacrificando a " + nombreCorto(sac)
                        + " y pon a " + corto + " en el campo", EVOLUTION));
                out.add(r);
            }
        }
        Carta pod = e.enCampo(POD);
        if ((pod != null && !pod.girada) || e.enMano(POD) != null) {
            for (Ruta f : forraje(m - 1, true, veto2)) {
                String sac = f.usa.iterator().next();
                Ruta base = pod != null ? new Ruta(0, null, POD) : new Ruta(4, "Lanza Birthing Pod (4, o 3 y 2 de vida)", POD);
                Ruta r = base.mas(f);
                if (r != null) out.add(r.paso(2, "Activa Birthing Pod (2) sacrificando a " + nombreCorto(sac) + " y pon a " + corto + " en el campo"));
            }
        }
        if (e.enCampo(VIVIEN) != null) {
            for (Ruta f : forraje(m - 1, true, veto2)) {
                String sac = f.usa.iterator().next();
                Ruta r = new Ruta(0, null, VIVIEN).mas(f);
                if (r != null) out.add(r.paso(0, "Vivien +2: sacrifica a " + nombreCorto(sac) + " y pon a " + corto + " en el campo"));
            }
        }
        // a la mano, y luego se lanza
        if (e.enMano(PACT) != null && c.verde) {
            out.add(new Ruta(m, "Lanza Summoner's Pact (0) buscando a " + corto + ", y lánzalo (" + m + ")", PACT)
                    .nota("Summoner's Pact: paga {2}{G}{G} en tu próximo mantenimiento o pierdes."));
        }
        if (prof > 1) {
            if (c.fuerza <= 2) {
                for (Ruta t : alCampo(IMPERIAL, prof - 1, true, veto2)) {
                    out.add(t.paso(m, "Imperial Recruiter entra: busca a " + corto + " (fuerza 2 o menos) y lánzalo (" + m + ")"));
                }
            }
            for (Ruta t : alCampo(SPEAKER, prof - 1, true, veto2)) {
                String d = descarte(SPEAKER, t.usa);
                if (d == null) continue;
                Ruta r = t.mas(new Ruta(m, "Formidable Speaker entra: descarta " + nombreCorto(d) + ", busca a " + corto
                        + " y lánzalo (" + m + ")", claveDescarte(d)));
                out.add(r);
            }
            if (m <= 1) {
                for (Ruta t : alCampo(RANGER, prof - 1, true, veto2)) {
                    out.add(t.paso(m, "Ranger-Captain of Eos entra: busca a " + corto + " y lánzalo (" + m + ")"));
                }
            }
        }
        return out;
    }

    private List<Ruta> tutoresEncantamiento(String n, Carta c, int prof, Set<String> veto) {
        List<Ruta> out = new ArrayList<>();
        Set<String> veto2 = new HashSet<>(veto);
        veto2.add(n);
        String corto = nombreCorto(n);
        // Pia: descarta y busca el encantamiento a la mano
        for (Ruta t : alCampo(PIA, prof - 1, true, veto2)) {
            String d = descarte(PIA, t.usa);
            if (d == null) continue;
            Ruta r = t.mas(new Ruta(c.vm, "Pia entra: descarta " + nombreCorto(d) + ", busca " + corto + " y lánzalo (" + c.vm + ")",
                    claveDescarte(d)));
            out.add(r);
        }
        // Academy Rector: al morir pone el encantamiento en el campo
        out.addAll(rectora(ACADEMY, corto, prof, veto2));
        return out;
    }

    private List<Ruta> tutoresPlaneswalker(String n, int prof, Set<String> veto) {
        Set<String> veto2 = new HashSet<>(veto);
        veto2.add(n);
        return rectora(ARENA, nombreCorto(n), prof, veto2);
    }

    /** Poner (o tener) una Rectora en el campo y matarla para que busque lo que haga falta. */
    private List<Ruta> rectora(String rector, String busca, int prof, Set<String> veto) {
        List<Ruta> out = new ArrayList<>();
        List<Ruta> llegar = alCampo(rector, prof - 1, false, veto);
        for (Ruta l : llegar) {
            Set<String> v = new HashSet<>(veto);
            v.addAll(l.usa);
            for (Ruta k : matar(rector, v)) {
                Ruta r = l.mas(k);
                if (r != null) out.add(r.paso(0, nombreCorto(rector) + " muere: exíliala y pon " + busca + " en el campo"));
            }
        }
        return mejores(out, 6);
    }

    private boolean otraRoja(String sin, Set<String> veto) {
        for (Carta c : e.mano) if (c.roja && !c.nombre.equals(sin) && !veto.contains(c.nombre)) return true;
        return false;
    }

    /** Formas de matar a una Rectora (1/2) que ya está en el campo. */
    private List<Ruta> matar(String rector, Set<String> veto) {
        String r = nombreCorto(rector);
        List<Ruta> out = new ArrayList<>();
        if (e.enMano(DREADNOUGHT) != null && !veto.contains(DREADNOUGHT)) {
            out.add(new Ruta(1, "Lanza Phyrexian Dreadnought (1): al entrar, sacrifica a Dreadnought junto con " + r
                    + " (suman 13 de fuerza)", DREADNOUGHT));
        }
        if (e.enMano(FURY) != null && otraRoja(FURY, veto)) {
            out.add(new Ruta(0, "Evoca a Fury exiliando otra carta roja de tu mano y hazle daño a " + r, FURY));
        }
        if (e.enMano(PYRO) != null && otraRoja(PYRO, veto)) {
            out.add(new Ruta(0, "Lanza Pyrokinesis gratis (exilia una carta roja) y hazle daño a " + r, PYRO));
        }
        if (e.enMano(THUNDERCLAP) != null) {
            boolean montana = false;
            for (Carta c : e.campo) if (c.nombre.equals("Mountain") || c.nombre.equals("Sacred Foundry") || c.nombre.equals("Stomping Ground")) montana = true;
            out.add(new Ruta(montana ? 0 : 3, "Lanza Thunderclap " + (montana ? "sacrificando una Montaña" : "(3)") + " contra " + r, THUNDERCLAP));
        }
        if (e.enCampo(ALTAR) != null) out.add(new Ruta(-2, "Sacrifica a " + r + " con Ashnod's Altar (te da 2)", ALTAR));
        Carta q = e.enCampo(QUARRY);
        if (q != null && !q.girada) out.add(new Ruta(-1, "Gira Lazotep Quarry sacrificando a " + r + " (te da 1)", QUARRY));
        Carta hm = e.enCampo(MARKET);
        if (hm != null && !hm.girada) out.add(new Ruta(0, "Gira High Market sacrificando a " + r, MARKET));
        if (e.enMano(PLUNGE) != null) out.add(new Ruta(-2, "Lanza Infernal Plunge (1) sacrificando a " + r + " (te da RRR)", PLUNGE));
        if (e.enMano(METAMORPHOSIS) != null) {
            out.add(new Ruta(1, "Lanza Metamorphosis (1) sacrificando a " + r + " (te da 5 de un color, solo para criaturas:"
                    + " sirve para Squee o para relanzar a Rocco)", METAMORPHOSIS));
        }
        if (e.enMano(EVOLUTION) != null) out.add(new Ruta(3, "Lanza Eldritch Evolution (3) sacrificando a " + r
                + " (además buscas una criatura de 6 o menos)", EVOLUTION));
        if (e.enCampo(MINSC) != null) out.add(new Ruta(0, "Minsc & Boo -2: sacrifica a " + r, MINSC));
        Carta pod = e.enCampo(POD);
        if (pod != null && !pod.girada) out.add(new Ruta(2, "Activa Birthing Pod (2) sacrificando a " + r
                + " (además buscas una criatura de 5)", POD));
        if (e.enCampo(VIVIEN) != null) out.add(new Ruta(0, "Vivien +2 sacrificando a " + r, VIVIEN));
        if (e.enMano(FURY) != null && !otraRoja(FURY, veto)) out.add(new Ruta(5, "Lanza Fury (5) y hazle daño a " + r, FURY));
        out.removeIf(x -> !libre(x, veto));
        return mejores(out, 4);
    }

    // ------------------------------------------------------------------------------------------------------------------
    // Juntar piezas
    // ------------------------------------------------------------------------------------------------------------------

    /** La ruta más barata que deja todas las piezas en el campo sin gastar dos veces la misma carta. */
    Ruta juntar(List<String> piezas, Set<String> vetoBase, boolean[] faltaPieza, List<String> faltan) {
        List<List<Ruta>> ops = new ArrayList<>();
        for (String p : piezas) {
            Set<String> veto = new HashSet<>(vetoBase);
            veto.addAll(piezas);
            veto.remove(p);
            List<Ruta> l = alCampo(p, 3, false, veto);
            if (l.isEmpty()) {
                faltaPieza[0] = true;
                faltan.add(nombreCorto(p));
            }
            ops.add(l);
        }
        if (faltaPieza[0]) return null;
        Ruta[] mejor = new Ruta[1];
        buscar(ops, 0, new Ruta(), mejor);
        return mejor[0];
    }

    private void buscar(List<List<Ruta>> ops, int i, Ruta acc, Ruta[] mejor) {
        if (mejor[0] != null && acc.coste >= mejor[0].coste + 6) return;
        if (i == ops.size()) {
            if (mejor[0] == null || POR_COSTE.compare(acc, mejor[0]) < 0) mejor[0] = acc;
            return;
        }
        for (Ruta r : ops.get(i)) {
            Ruta n = acc.mas(r);
            if (n != null) buscar(ops, i + 1, n, mejor);
        }
    }

    /** Hay una criatura que gira por maná y puede girarse ya (no está mareada). */
    private boolean dorkListo(String sin) {
        for (Carta c : e.campo) if (c.criatura && c.daManaCriatura && c.lista() && !c.nombre.equals(sin)) return true;
        return false;
    }

    private boolean dorkCualquiera(String sin) {
        for (Carta c : e.campo) if (c.criatura && c.daManaCriatura && !c.nombre.equals(sin)) return true;
        return false;
    }

    // ------------------------------------------------------------------------------------------------------------------
    // Catálogo
    // ------------------------------------------------------------------------------------------------------------------

    public List<Linea> analizar() {
        List<Linea> out = new ArrayList<>();
        out.add(combo("kiki-bell", "Kiki-Jiki + Village Bell-Ringer", "Fichas con prisa infinitas y maná infinito con tus elfos.",
                Arrays.asList(KIKI, BELL), 0, null, Arrays.asList(
                        "Si Bell-Ringer aún no está, lánzalo con destello y, con su habilidad en la pila, gira tus elfos de maná.",
                        "Gira a Kiki-Jiki: copia de Village Bell-Ringer con prisa.",
                        "La copia entra y endereza todas tus criaturas, Kiki-Jiki incluido (gira los elfos antes de que resuelva).",
                        "Repite: fichas 1/4 con prisa y maná infinitos.", GANAR_TOKENS)));
        out.add(combo("kiki-felidar", "Kiki-Jiki + Felidar Guardian", "Fichas 1/4 con prisa infinitas.",
                Arrays.asList(KIKI, FELIDAR), 0, null, Arrays.asList(
                        "Gira a Kiki-Jiki: copia de Felidar Guardian con prisa.",
                        "La copia entra: parpadea a Kiki-Jiki, que vuelve enderezado (tiene prisa).",
                        "Repite cuantas veces quieras.", GANAR_TOKENS)));
        out.add(combo("kiki-coercive", "Kiki-Jiki + Coercive Recruiter", "Fichas 4/3 con prisa infinitas, robas todas las criaturas y maná infinito.",
                Arrays.asList(KIKI, COERCIVE), 0, null, Arrays.asList(
                        "Gira a Kiki-Jiki: copia de Coercive Recruiter con prisa.",
                        "Cada Recruiter dispara: con un disparo endereza a Kiki-Jiki; con los demás endereza elfos de maná o roba criaturas rivales.",
                        "Repite: fichas, maná y todas las criaturas de la mesa son tuyas hasta el final del turno.", GANAR_TOKENS)));
        out.add(combo("jolly-bell", "Jolly Balloon Man + Village Bell-Ringer", "Globos 1/1 voladores con prisa infinitos y maná infinito.",
                Arrays.asList(JOLLY, BELL), 1, "jolly-bell", Arrays.asList(
                        "En tu fase principal: paga {1} y gira a Jolly Balloon Man para copiar a Village Bell-Ringer.",
                        "La copia endereza todas tus criaturas: el elfo de maná vuelve a pagar el {1} y Jolly vuelve a estar listo.",
                        "Repite: globos con prisa infinitos (y maná si tienes dos o más elfos).", GANAR_TOKENS)));
        out.add(combo("jolly-coercive", "Jolly Balloon Man + Coercive Recruiter", "Globos 4/3 con prisa infinitos y robas todas las criaturas.",
                Arrays.asList(JOLLY, COERCIVE), 1, "jolly-coercive", Arrays.asList(
                        "En tu fase principal: paga {1} (con un elfo) y gira a Jolly para copiar a Coercive Recruiter.",
                        "Con dos disparos de Recruiter endereza a Jolly y al elfo de maná (gana prisa); los demás, para robar criaturas.",
                        "Repite cuantas veces quieras.", GANAR_TOKENS)));
        out.add(combo("food-squee", "Food Chain + Squee", "Maná infinito para lanzar criaturas y entradas/salidas infinitas.",
                Arrays.asList(FOOD, SQUEE), 0, "food-squee", Arrays.asList(
                        "Exilia a Squee con Food Chain: RRRR solo para criaturas.",
                        "Lanza a Squee desde el exilio con 3 de eso: sobra 1. Repite para maná infinito (cambia de color cuando quieras).",
                        "Exilia a Rocco con Food Chain (mándalo a la zona de mando) y relánzalo: primero busca protección"
                                + " (Voice of Victory, Jennifer Walters o Ranger-Captain of Eos) para que no te respondan.",
                        "Exilia y relanza a Rocco con X=5: busca a Kiki-Jiki.",
                        "Una vez más: busca a Village Bell-Ringer o Felidar Guardian y arma fichas con prisa infinitas.",
                        GANAR_TOKENS)));
        out.add(combo("felidar-karmic-altar", "Felidar + Karmic Guide + Ashnod's Altar", "Maná incoloro infinito y entradas/salidas infinitas.",
                Arrays.asList(KARMIC, ALTAR, FELIDAR), 0, "felidar-entra", Arrays.asList(
                        "Lanza (o pon) a Felidar Guardian con Karmic Guide en el campo; su habilidad apunta a Karmic Guide.",
                        "Con la habilidad en la pila, sacrifica a Felidar con Ashnod's Altar (2 de maná).",
                        "Karmic parpadea, vuelve y devuelve a Felidar del cementerio; Felidar parpadea a Karmic otra vez. Repite.",
                        "Usa el maná incoloro para Rocco con X enorme y busca a Kiki-Jiki y Bell-Ringer/Felidar.", GANAR_TOKENS)));
        out.add(combo("kiki-karmic-altar", "Kiki-Jiki + Karmic Guide + Ashnod's Altar", "Maná incoloro infinito y fichas Karmic con prisa.",
                Arrays.asList(KIKI, KARMIC, ALTAR), 0, null, Arrays.asList(
                        "Gira a Kiki-Jiki apuntando a Karmic Guide y, con la habilidad en la pila, sacrifica a Kiki-Jiki con Ashnod's Altar.",
                        "La copia de Karmic entra con prisa y devuelve a Kiki-Jiki del cementerio (tiene prisa).",
                        "Sacrifica la copia (2 de maná) y repite.", GANAR_MANA)));
        out.add(vivien());
        out.add(pod());
        out.add(fallaji());
        out.add(jollyBloom());
        out.add(imperial());
        return out;
    }

    /** Línea de dos o tres piezas que se juntan con la ruta más barata. */
    private Linea combo(String id, String titulo, String resumen, List<String> piezas, int extra, String condicion, List<String> bucle) {
        Linea l = new Linea(id, titulo, resumen);
        boolean[] falta = {false};
        List<String> faltan = new ArrayList<>();
        Ruta r = juntar(piezas, Collections.emptySet(), falta, faltan);
        for (String p : piezas) if (e.datos(p) == null) { l.falta = "no tienes " + nombreCorto(p) + " en el mazo"; return l; }
        if (r == null) {
            l.falta = faltan.isEmpty() ? "no hay forma de juntar las piezas con lo que tienes"
                    : "no tienes cómo conseguir " + String.join(" ni ", faltan);
            l.pasos.addAll(bucle);
            return l;
        }
        String cond = condicion == null ? null : condicion(condicion, r);
        if (cond != null) {
            l.falta = cond;
            l.pasos.addAll(bucle);
            return l;
        }
        terminar(l, r.paso(extra, null), bucle);
        return l;
    }

    private String condicion(String c, Ruta r) {
        switch (c) {
            case "jolly-bell":
                return dorkListo(JOLLY) ? null : "necesitas un elfo de maná sin mareo para pagar el {1} de Jolly en cada vuelta";
            case "jolly-coercive":
                return dorkCualquiera(JOLLY) ? null : "necesitas una criatura que gire por maná para pagar el {1} de Jolly";
            case "felidar-entra":
                return e.enCampo(FELIDAR) == null ? null : "Felidar ya está en el campo; necesitas que entre de nuevo";
            case "food-squee":
                pagarSqueeConFoodChain(r);
                return null;
            default:
                return null;
        }
    }

    /**
     * Con Food Chain en el campo, Squee se paga exiliando otra criatura de 2 o más (Pia o Rocco que acaban de entrar, o una
     * del campo): la primera vez no cuesta maná aparte.
     */
    private void pagarSqueeConFoodChain(Ruta r) {
        if (e.enCampo(SQUEE) != null) return;
        String exilio = null;
        for (String n : new String[] {PIA, ROCCO, SPEAKER, IMPERIAL}) {
            Carta c = e.datos(n);
            if (r.usa.contains(n) && c != null && c.criatura && (e.enCampo(n) != null || r.dejaRocco || !n.equals(ROCCO))) { exilio = n; break; }
        }
        if (exilio == null) {
            for (Carta c : e.campo) if (c.criatura && c.vm >= 2 && !r.usa.contains(c.nombre)) { exilio = c.nombre; break; }
        }
        boolean descartada = r.usa.contains("desc:" + SQUEE);
        for (int i = 0; i < r.pasos.size(); i++) {
            String p = r.pasos.get(i);
            if (p.startsWith("Lanza Squee") || p.startsWith("Lanza a Squee")) {
                String desde = descartada || e.enCementerio(SQUEE) != null ? " desde el cementerio" : e.enExilio(SQUEE) != null ? " desde el exilio" : "";
                if (exilio != null) {
                    int mana = vm(exilio) + 1;
                    r.pasos.set(i, "Exilia a " + nombreCorto(exilio) + " con Food Chain (" + mana + " de maná para criaturas) y lanza a Squee" + desde + " con eso");
                    r.coste -= 3;
                } else {
                    r.pasos.set(i, "Lanza a Squee" + desde + " (3)");
                }
            }
        }
    }

    private void terminar(Linea l, Ruta r, List<String> bucle) {
        l.coste = Math.max(0, r.coste);
        l.vida = r.vida;
        l.pasos.addAll(r.pasos);
        l.pasos.addAll(bucle);
        l.notas.addAll(r.notas);
        l.abierta = l.coste <= e.manaTotal();
        if (!l.abierta) {
            l.falta = "te faltan " + (l.coste - e.manaTotal()) + " de maná (pide " + l.coste + ", tienes ~" + e.manaTotal() + ")";
        } else if (l.coste > e.manaCampo && !e.rapidasMano.isEmpty()) {
            l.notas.add("Cuenta con el maná rápido de tu mano: " + String.join(", ", e.rapidasMano) + ".");
        }
        if (!e.miTurno || !e.fasePrincipal) l.notas.add("La mayoría de los pasos son a velocidad de conjuro: hazlo en tu fase principal.");
    }

    private String faltanDeBiblioteca(String... cartas) {
        List<String> f = new ArrayList<>();
        for (String c : cartas) if (e.enBiblioteca(c) == null) f.add(nombreCorto(c));
        return f.isEmpty() ? null : String.join(", ", f);
    }

    private static final List<String> CADENA_VIVIEN = Arrays.asList(
            "Vivien +2: sacrifica una criatura de 3 (Rocco sirve) y pon a Felidar Guardian; parpadea a Vivien.",
            "Vivien +2: sacrifica a Felidar y pon a Karmic Guide; devuelve a Felidar, que parpadea a Vivien.",
            "Vivien +2: sacrifica a Felidar y pon a Kiki-Jiki.",
            "Gira a Kiki-Jiki copiando a Karmic Guide: devuelve a Felidar, que parpadea a Kiki-Jiki.",
            "Kiki-Jiki + Felidar: fichas 1/4 con prisa infinitas.", GANAR_TOKENS);

    /** Vivien on the Hunt en el campo (directo, desde la mano o con Arena Rector) y la cadena Felidar → Karmic → Kiki. */
    private Linea vivien() {
        Linea l = new Linea("vivien", "Vivien on the Hunt (Arena Rector)", "La línea principal: Rocco busca a Arena Rector, muere, llega Vivien y encadena Felidar, Karmic y Kiki.");
        if (e.datos(VIVIEN) == null) { l.falta = "no tienes a Vivien en el mazo"; return l; }
        String fal = faltanDeBiblioteca(FELIDAR, KARMIC, KIKI);
        if (fal != null) {
            l.falta = "la cadena busca en la biblioteca y ya no están: " + fal + " (mira las líneas de Kiki-Jiki o Felidar)";
            l.pasos.addAll(CADENA_VIVIEN);
            return l;
        }
        Set<String> veto = new HashSet<>(Arrays.asList(FELIDAR, KARMIC, KIKI));
        List<Ruta> rutas = new ArrayList<>();
        for (Ruta v : alCampo(VIVIEN, 3, false, veto)) {
            // hace falta una criatura de 3 que sacrificar después
            if (v.dejaRocco || e.enCampo(ROCCO) != null && !v.usa.contains(ROCCO)) {
                rutas.add(v);
                continue;
            }
            Set<String> v2 = new HashSet<>(veto);
            v2.addAll(v.usa);
            for (Ruta f : forraje(3, true, v2)) {
                Ruta r = v.mas(f);
                if (r != null) rutas.add(r);
            }
            for (Ruta rr : lanzarRocco(0)) { // Rocco con X=0 solo para tener una criatura de 3
                Ruta r = v.mas(rr);
                if (r != null) rutas.add(r.paso(0, "Lanza a Rocco con X=0 solo para tener una criatura de 3"));
            }
        }
        rutas = mejores(rutas, 1);
        if (rutas.isEmpty()) {
            l.falta = "no tienes cómo poner a Vivien en el campo con una criatura de 3 para sacrificar";
            l.pasos.addAll(CADENA_VIVIEN);
            return l;
        }
        terminar(l, rutas.get(0), CADENA_VIVIEN);
        return l;
    }

    private static final List<String> CADENA_POD = Arrays.asList(
            "Birthing Pod (2): sacrifica una criatura de 3 y pon a Felidar Guardian; parpadea a Pod (vuelve enderezado).",
            "Birthing Pod (2): sacrifica a Felidar y pon a Karmic Guide; devuelve a Felidar, que parpadea a Pod.",
            "Birthing Pod (2): sacrifica a Felidar y pon a Kiki-Jiki.",
            "Gira a Kiki-Jiki copiando a Karmic Guide: devuelve a Felidar, que parpadea a Kiki-Jiki.",
            "Kiki-Jiki + Felidar: fichas 1/4 con prisa infinitas.", GANAR_TOKENS);

    private Linea pod() {
        Linea l = new Linea("pod", "Birthing Pod", "Pod + una criatura de 3 + 6 de maná: Felidar → Karmic → Kiki-Jiki.");
        if (e.datos(POD) == null) { l.falta = "no tienes Birthing Pod en el mazo"; return l; }
        String fal = faltanDeBiblioteca(FELIDAR, KARMIC, KIKI);
        if (fal != null) {
            l.falta = "la cadena busca en la biblioteca y ya no están: " + fal;
            l.pasos.addAll(CADENA_POD);
            return l;
        }
        Ruta base;
        Carta pod = e.enCampo(POD);
        if (pod != null && !pod.girada) base = new Ruta(0, null, POD);
        else if (e.enMano(POD) != null) base = new Ruta(4, "Lanza Birthing Pod (4, o 3 y 2 de vida)", POD);
        else {
            l.falta = pod != null ? "Birthing Pod está girado" : "no tienes Birthing Pod en mano ni en el campo (Enlightened Tutor lo deja para el próximo turno)";
            l.pasos.addAll(CADENA_POD);
            return l;
        }
        Set<String> veto = new HashSet<>(Arrays.asList(FELIDAR, KARMIC, KIKI, POD));
        List<Ruta> rutas = new ArrayList<>();
        for (Ruta f : forraje(3, true, veto)) rutas.add(base.mas(f));
        for (Ruta rr : lanzarRocco(0)) {
            Ruta r = base.mas(rr);
            if (r != null) rutas.add(r.paso(0, "Lanza a Rocco con X=0 para tener la criatura de 3"));
        }
        rutas = mejores(rutas, 1);
        if (rutas.isEmpty()) {
            l.falta = "no tienes una criatura de 3 para empezar";
            l.pasos.addAll(CADENA_POD);
            return l;
        }
        Ruta r = rutas.get(0).paso(6, null);
        r.notas.add("Cada activación de Pod puede pagar {G/P} con 2 de vida: 3 de maná y 6 de vida en vez de 6 de maná.");
        terminar(l, r, CADENA_POD);
        return l;
    }

    /** Las líneas de Fallaji Wayfarer: Bloom Tender/Faeburrow + Wirewood Symbiote y Rocco sin impuesto. */
    private Linea fallaji() {
        Linea l = new Linea("fallaji", "Líneas de Fallaji Wayfarer", "Rocco sin impuesto + Wirewood + Bloom Tender o Faeburrow Elder: Rocco busca varias veces seguidas.");
        String elder = null;
        for (String n : new String[] {BLOOM, FAEBURROW}) {
            Carta c = e.enCampo(n);
            if (c != null && c.lista()) { elder = n; break; }
        }
        List<String> pasosJolly = Arrays.asList(
                "Lanza a Rocco con X=3 (6) y busca a Fallaji Wayfarer: ahora todas tus criaturas tienen convocar en hechizos multicolor y Wayfarer es de todos los colores.",
                "Wirewood Symbiote: devuelve a Rocco a tu mano y endereza a " + (elder == null ? "Bloom Tender/Faeburrow" : nombreCorto(elder)) + ".",
                "Gira " + (elder == null ? "el elfo" : nombreCorto(elder)) + " por WUBRG y convoca con Wirewood y Wayfarer: Rocco con X=3 busca a Jolly Balloon Man (te sobra una G).",
                "Paga la G y gira a Jolly para copiar a Wirewood Symbiote.",
                "La copia de Symbiote devuelve a Rocco y endereza el elfo otra vez.",
                "Gira el elfo por WUBRG y convoca con la copia: Rocco con X=3 busca a Village Bell-Ringer.",
                "Ahora tienes maná infinito, globos con prisa infinitos y búsquedas de Rocco infinitas.", GANAR_TOKENS);
        List<String> pasosKiki = Arrays.asList(
                "Lanza a Rocco con X=3 (6) y busca a Fallaji Wayfarer.",
                "Wirewood Symbiote: devuelve a Rocco y endereza el elfo.",
                "Gira el elfo por WUBRG y convoca con Wirewood, Wayfarer y otra criatura (o 1 de maná): Rocco con X=5 busca a Kiki-Jiki.",
                "Kiki-Jiki copia a Wirewood Symbiote: devuelve a Rocco y endereza el elfo.",
                "Gira el elfo por WUBRG y convoca con la copia: Rocco con X=3 busca a Village Bell-Ringer.",
                "Kiki-Jiki + Bell-Ringer: maná infinito y fichas con prisa infinitas.", GANAR_TOKENS);
        if (e.datos(FALLAJI) == null) { l.falta = "no tienes Fallaji Wayfarer"; return l; }
        if (elder == null) { l.falta = "necesitas Bloom Tender o Faeburrow Elder en el campo, sin mareo y enderezado"; l.pasos.addAll(pasosJolly); return l; }
        if (e.enCampo(WIREWOOD) == null) { l.falta = "necesitas Wirewood Symbiote en el campo"; l.pasos.addAll(pasosJolly); return l; }
        boolean roccoListo = e.enMano(ROCCO) != null || e.enMando(ROCCO) != null && e.impuesto == 0;
        if (!roccoListo) { l.falta = "Rocco tiene que estar en tu mano o en la zona de mando sin impuesto"; l.pasos.addAll(pasosJolly); return l; }
        if (e.enBiblioteca(FALLAJI) == null) { l.falta = "Fallaji Wayfarer ya no está en la biblioteca"; l.pasos.addAll(pasosJolly); return l; }
        Ruta r = new Ruta(6, null, ROCCO, WIREWOOD, elder, FALLAJI);
        if (e.enBiblioteca(JOLLY) != null && e.enBiblioteca(BELL) != null) {
            terminar(l, r, pasosJolly);
        } else if (e.enBiblioteca(KIKI) != null && e.enBiblioteca(BELL) != null) {
            terminar(l, r.paso(1, null), pasosKiki);
        } else {
            l.falta = "faltan en la biblioteca Jolly/Kiki-Jiki y Village Bell-Ringer";
            l.pasos.addAll(pasosJolly);
        }
        return l;
    }

    /** Jolly en mano copia a Bloom Tender/Faeburrow para pagar a Rocco, que busca a Bell-Ringer. */
    private Linea jollyBloom() {
        Linea l = new Linea("jolly-bloom", "Jolly Balloon Man copia tu Bloom Tender", "Jolly duplica a Bloom Tender/Faeburrow para pagar a Rocco, que busca a Village Bell-Ringer.");
        String elder = null;
        Carta ce = null;
        for (String n : new String[] {BLOOM, FAEBURROW}) {
            Carta c = e.enCampo(n);
            if (c != null && c.lista()) { elder = n; ce = c; break; }
        }
        List<String> pasos = Arrays.asList(
                "Lanza a Jolly Balloon Man (3) sin usar " + (elder == null ? "a Bloom Tender/Faeburrow" : "a " + nombreCorto(elder)) + ".",
                "Paga {1} y gira a Jolly para copiar " + (elder == null ? "el elfo" : "a " + nombreCorto(elder)) + " (la copia tiene prisa).",
                "Gira los dos elfos: cada uno da un maná por color entre tus permanentes.",
                "Lanza a Rocco con X=3 y busca a Village Bell-Ringer: endereza todo, incluido Jolly.",
                "Jolly + Bell-Ringer: maná infinito y globos con prisa infinitos.", GANAR_TOKENS);
        if (e.enMano(JOLLY) == null) { l.falta = "necesitas a Jolly Balloon Man en la mano"; l.pasos.addAll(pasos); return l; }
        if (elder == null) { l.falta = "necesitas Bloom Tender o Faeburrow Elder en el campo, sin mareo"; l.pasos.addAll(pasos); return l; }
        if (e.enBiblioteca(BELL) == null) { l.falta = "Village Bell-Ringer ya no está en la biblioteca"; l.pasos.addAll(pasos); return l; }
        List<Ruta> rr = lanzarRocco(3);
        if (rr.isEmpty()) { l.falta = "Rocco no está disponible para lanzar"; l.pasos.addAll(pasos); return l; }
        int colores = Math.max(e.coloresEnCampo, 3); // Jolly aporta rojo y blanco, el elfo verde
        int rocco = rr.get(0).coste;
        int otros = 4 + Math.max(0, rocco - 2 * colores); // Jolly + activación, y lo que no cubran los dos elfos
        Ruta r = new Ruta(otros, null, JOLLY, elder, ROCCO, BELL);
        l.coste = otros;
        l.abierta = otros <= e.manaTotal() - ce.mana;
        if (!l.abierta) l.falta = "necesitas " + otros + " de maná sin contar " + nombreCorto(elder);
        l.pasos.addAll(r.pasos);
        l.pasos.addAll(pasos);
        return l;
    }

    /** Imperial Recruiter busca a Kiki-Jiki; Kiki copia a Recruiter para buscar a Bell-Ringer o Felidar. */
    private Linea imperial() {
        Linea l = new Linea("imperial", "Imperial Recruiter → Kiki-Jiki", "Recruiter busca a Kiki-Jiki; Kiki copia a Recruiter y la copia busca la segunda pieza.");
        List<String> pasos = Arrays.asList(
                "Imperial Recruiter entra: busca a Kiki-Jiki.",
                "Lanza a Kiki-Jiki (5).",
                "Gira a Kiki-Jiki copiando a Imperial Recruiter: la copia busca a Village Bell-Ringer (o a Felidar Guardian).",
                "Lanza a Bell-Ringer (3) o a Felidar (4).",
                "Kiki-Jiki + la segunda pieza: fichas con prisa infinitas.", GANAR_TOKENS);
        if (e.datos(IMPERIAL) == null) { l.falta = "no tienes Imperial Recruiter"; return l; }
        if (e.enBiblioteca(KIKI) == null) { l.falta = "Kiki-Jiki ya no está en la biblioteca (mira las otras líneas de Kiki)"; l.pasos.addAll(pasos); return l; }
        if (e.enBiblioteca(BELL) == null && e.enBiblioteca(FELIDAR) == null) { l.falta = "Bell-Ringer y Felidar ya no están en la biblioteca"; l.pasos.addAll(pasos); return l; }
        int segunda = e.enBiblioteca(BELL) != null ? 3 : 4;
        Set<String> veto = new HashSet<>(Arrays.asList(KIKI, BELL, FELIDAR));
        List<Ruta> llegar = alCampo(IMPERIAL, 2, true, veto);
        if (llegar.isEmpty()) { l.falta = "no tienes cómo poner a Imperial Recruiter en el campo"; l.pasos.addAll(pasos); return l; }
        terminar(l, llegar.get(0).paso(5 + segunda, null), pasos);
        return l;
    }
}
