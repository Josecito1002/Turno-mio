package forge.screens.match.combos;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Busca, para cada línea de una {@link Guia}, la ruta más barata con lo que tienes en mano, en el campo, en el cementerio
 * y en la zona de mando, y la compara con el maná que puedes sacar. Los tutores se encadenan (por ejemplo el comandante
 * busca a Pia y Pia busca Food Chain), cada carta se usa una sola vez y no se cuentan los colores del maná: es una ayuda
 * para ver la línea, no un juez de reglas. Java puro: se prueba sin Forge.
 */
public class MotorCombos {
    private final Estado e;
    private final Guia g;

    public MotorCombos(Estado e, Guia g) {
        this.e = e;
        this.g = g;
    }

    // ------------------------------------------------------------------------------------------------------------------
    // Rutas
    // ------------------------------------------------------------------------------------------------------------------

    /** Una forma de conseguir algo: cuánto maná pide, qué cartas gasta y los pasos. */
    static class Ruta {
        int coste;
        int pico;               // lo más que hay que tener a la vez en algún momento (el maná que dan los pasos llega después)
        final Set<String> usa = new HashSet<>();
        final List<String> pasos = new ArrayList<>();
        final List<Integer> costePaso = new ArrayList<>(); // maná de cada paso (negativo si da maná), para explicar cómo pagar
        final List<String> pipsPaso = new ArrayList<>();   // colores que pide cada paso
        int sinPaso;            // maná que aún no tiene paso (se pega al primero que llegue)
        String pipsSinPaso = "";
        final List<String> notas = new ArrayList<>();
        boolean dejaComandante; // el comandante queda en el campo (sirve de criatura para sacrificar)
        String pips = "";       // símbolos de color que piden los hechizos que lanza
        int entrada;            // lo que pide el primer paso: ningún ahorro posterior lo baja

        Ruta() {}

        /** El maná que tienes que tener para hacerla entera, en orden. */
        int pide() { return Math.max(entrada, Math.max(coste, pico)); }
        Ruta(int coste, String paso, String... usa) {
            this.coste = coste;
            this.pico = Math.max(0, coste);
            this.entrada = this.pico;
            if (paso != null && !paso.isEmpty()) { pasos.add(paso); costePaso.add(coste); pipsPaso.add(""); }
            else sinPaso = coste;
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
            r.pico = Math.max(pico, coste + o.pico);
            r.entrada = pasos.isEmpty() && coste == 0 ? o.entrada : entrada;
            r.usa.addAll(usa); r.usa.addAll(o.usa);
            r.pasos.addAll(pasos); r.pasos.addAll(o.pasos);
            r.costePaso.addAll(costePaso); r.costePaso.addAll(o.costePaso);
            r.pipsPaso.addAll(pipsPaso); r.pipsPaso.addAll(o.pipsPaso);
            if (pasos.isEmpty() && !o.pasos.isEmpty()) {
                // lo que pedía esta parte sin texto (lanzar al comandante) se paga en el primer paso de la otra
                r.costePaso.set(0, r.costePaso.get(0) + sinPaso);
                r.pipsPaso.set(0, pipsSinPaso + r.pipsPaso.get(0));
                r.sinPaso = o.sinPaso; r.pipsSinPaso = o.pipsSinPaso;
            } else if (!pasos.isEmpty() && o.pasos.isEmpty()) {
                int k = pasos.size() - 1;
                r.costePaso.set(k, r.costePaso.get(k) + o.sinPaso);
                r.pipsPaso.set(k, r.pipsPaso.get(k) + o.pipsSinPaso);
            } else if (pasos.isEmpty()) {
                r.sinPaso = sinPaso + o.sinPaso; r.pipsSinPaso = pipsSinPaso + o.pipsSinPaso;
            }
            for (String n : notas) if (!r.notas.contains(n)) r.notas.add(n);
            for (String n : o.notas) if (!r.notas.contains(n)) r.notas.add(n);
            r.dejaComandante = dejaComandante || o.dejaComandante;
            r.pips = pips + o.pips;
            return r;
        }

        Ruta paso(int extra, String texto) {
            return mas(new Ruta(extra, texto));
        }

        Ruta conPips(String p) {
            pips = pips + (p == null ? "" : p);
            if (p != null && !pipsPaso.isEmpty()) pipsPaso.set(pipsPaso.size() - 1, pipsPaso.get(pipsPaso.size() - 1) + p);
            else if (p != null) pipsSinPaso += p;
            return this;
        }

        Ruta nota(String n) {
            if (n != null && !n.isEmpty() && !notas.contains(n)) notas.add(n);
            return this;
        }
    }

    static final Comparator<Ruta> POR_COSTE = Comparator.comparingInt((Ruta r) -> r.pide()).thenComparingInt(r -> r.usa.size());

    private static List<Ruta> mejores(List<Ruta> l, int n) {
        l.removeIf(r -> r == null);
        l.sort(POR_COSTE);
        return l.size() > n ? new ArrayList<>(l.subList(0, n)) : l;
    }

    private static boolean libre(Ruta r, Set<String> veto) {
        for (String s : r.usa) if (veto.contains(s)) return false;
        return true;
    }

    static String corto(String n) {
        int i = n.indexOf(',');
        return i > 0 ? n.substring(0, i) : n;
    }

    /** Cambia {clave} por su valor; deja tal cual lo que no conoce, como {1} o {G}. */
    static String texto(String plantilla, String... pares) {
        String s = plantilla;
        for (int i = 0; i + 1 < pares.length; i += 2) s = s.replace("{" + pares[i] + "}", pares[i + 1]);
        return s;
    }

    private String ganar(String s) {
        return s.replace("{ganar}", g.ganar);
    }

    // ------------------------------------------------------------------------------------------------------------------
    // Comandante, descartes y sacrificios
    // ------------------------------------------------------------------------------------------------------------------

    private String pips(String n) {
        Carta c = e.datos(n);
        return c == null ? "" : c.pips;
    }

    private boolean esComandante(String n) {
        return n.equals(g.comandante);
    }

    /** Rutas para lanzar al comandante con un coste dado (sin contar el impuesto): desde la zona de mando, la mano o reiniciándolo. */
    private List<Ruta> lanzarComandante(Guia.Tutor t, int coste) {
        List<Ruta> out = new ArrayList<>();
        String c = t.carta;
        Ruta r = null;
        if (e.enMando(c) != null) {
            r = new Ruta(coste + e.impuesto, null, c);
            if (e.impuesto > 0) r.nota("Incluye " + e.impuesto + " de impuesto de comandante.");
        } else if (e.enMano(c) != null) {
            r = new Ruta(coste, null, c);
        } else if (e.enCampo(c) != null && t.reinicioCarta != null && e.enCampo(t.reinicioCarta) != null) {
            r = new Ruta(coste, t.reinicioPaso, c, t.reinicioCarta);
        }
        Ruta fc = e.enCampo(c) != null ? relanzarConFoodChain(c, coste) : null;
        if (fc != null) {
            fc.dejaComandante = true;
            out.add(fc);
        }
        if (r != null) {
            r.conPips(pips(c));
            r.dejaComandante = true;
            out.add(r);
        }
        return out;
    }

    /**
     * Con Food Chain en el campo y el comandante también: exilia al comandante (vuelve a la zona de mando) y, si hace
     * falta, otras criaturas tuyas, y relánzalo con ese maná (solo sirve para criaturas, de cualquier color).
     */
    /** Las Rectoras: valen más muriendo (buscan) que exiliadas con Food Chain. */
    private boolean muereBusca(String n) {
        Guia.Tutor t = g.tutor(n);
        return t != null && t.fuente.equals("muere");
    }

    private Ruta relanzarConFoodChain(String cmd, int coste) {
        String fuente = null;
        for (Carta x : e.campo) if (g.especial(x.nombre).exiliaPorMana) { fuente = x.nombre; break; }
        // o una pieza de la línea que se está armando (llega antes, en los pasos)
        if (fuente == null && fcDeLaLinea) for (String p : piezasLinea) if (g.especial(p).exiliaPorMana) { fuente = p; break; }
        Carta rc = e.enCampo(cmd);
        if (fuente == null || rc == null) return null;
        int pide = coste + e.impuesto;
        int pool = rc.vm + 1;
        List<String> exiliadas = new ArrayList<>();
        List<Carta> otras = new ArrayList<>();
        // cualquier criatura que no sea pieza de esta línea; las de maná también, después de girarlas (Food Chain no pide
        // que estén enderezadas), pero al final
        for (Carta x : e.campo) {
            if (x.criatura && !x.tierra && !x.nombre.equals(cmd) && !piezasLinea.contains(x.nombre) && !muereBusca(x.nombre)) otras.add(x);
        }
        otras.sort(Comparator.comparingInt((Carta x) -> x.daManaCriatura ? 1 : 0).thenComparingInt(x -> -x.vm));
        // cada exilio da maná de un solo color: Rocco pide R, G y W, así que hacen falta tantos exilios como colores
        int colores = rc.pips.length();
        for (Carta x : otras) {
            if (pool >= pide && exiliadas.size() + 1 >= colores) break;
            pool += x.vm + 1;
            exiliadas.add(x.nombre);
        }
        String extra = exiliadas.isEmpty() ? "" : " y a " + String.join(", ", corto(exiliadas));
        int sinColor = Math.max(0, colores - exiliadas.size() - 1); // colores que pagas con maná normal
        Ruta r = new Ruta(Math.max(sinColor, pide - pool),
                "Exilia a " + corto(cmd) + " con " + corto(fuente) + extra + " (" + pool + " de maná para criaturas); "
                        + corto(cmd) + " vuelve a la zona de mando"
                        + (colores > 1 ? " (pide cada exilio de un color distinto: " + rc.pips + ")" : ""), cmd);
        r.usa.addAll(exiliadas);
        for (String x : exiliadas) r.usa.add("fc:" + x); // ya exiliadas: no se pueden volver a exiliar
        if (e.impuesto > 0) r.nota("Relanzar a " + corto(cmd) + " paga " + e.impuesto + " de impuesto de comandante (con maná de Food Chain).");
        return r;
    }

    private static List<String> corto(List<String> l) {
        List<String> o = new ArrayList<>();
        for (String s : l) o.add(corto(s));
        return o;
    }

    /** Carta de la mano para descartar a un tutor que pide descarte. Las marcadas "descartar-primero" van antes. */
    private String descarte(String tutor, Set<String> veto) {
        for (Carta c : e.mano) {
            if (g.especial(c.nombre).descartarPrimero && !veto.contains("desc:" + c.nombre)) return c.nombre;
        }
        Set<String> piezas = g.cartas();
        Set<String> utiles = new HashSet<>(); // mejor no descartar lo que mata Rectoras
        for (Guia.Matar m : g.matar) utiles.add(m.carta);
        utiles.addAll(e.rapidasMano); // ni el maná que ya se contó (Grim Monolith, rituales)
        for (Carta c : e.mano) if (g.mana.containsKey(c.nombre)) utiles.add(c.nombre);
        for (int pasada = 0; pasada < 4; pasada++) {
            for (Carta c : e.mano) {
                if (c.nombre.equals(tutor) || veto.contains(c.nombre)) continue;
                if (pasada == 2) {
                    // una pieza que esta ruta no usa (si luego la usa, la ruta no junta las cartas y se descarta)
                    if (piezas.contains(c.nombre) && !e.rapidasMano.contains(c.nombre) && !g.mana.containsKey(c.nombre)) return c.nombre;
                    continue;
                }
                if (piezas.contains(c.nombre)) continue;
                if (pasada == 0 && !c.tierra) continue;
                if (pasada == 1 && utiles.contains(c.nombre)) continue;
                return c.nombre;
            }
        }
        return null;
    }

    /** Maná que ya se contó de una carta de la mano que se descarta: hay que reponerlo. */
    private int costeDescarte(String carta) {
        if (!e.rapidasMano.contains(carta)) return 0;
        Integer n = e.manaDeMano.get(carta);
        if (n != null) return n;
        Guia.Mana m = g.mana.get(carta);
        if (m == null || m.mano == null) return 1;
        try { return Math.max(0, Integer.parseInt(m.mano.trim())); } catch (NumberFormatException ex) { return 1; }
    }

    private String claveDescarte(String carta) {
        return g.especial(carta).descartarPrimero ? "desc:" + carta : carta;
    }

    /** Criatura para sacrificar con valor de maná exacto (o mínimo): una del campo, o una de la mano marcada para eso. */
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
        for (Carta c : e.mano) {
            if (!c.criatura || veto.contains(c.nombre) || !g.especial(c.nombre).sacrificioDesdeMano) continue;
            if (exacto ? c.vm != valor : c.vm < valor) continue;
            out.add(new Ruta(c.vm, "Lanza " + corto(c.nombre) + " (" + c.vm + "); con su habilidad de entrar en la pila, úsalo de sacrificio", c.nombre).conPips(c.pips));
        }
        // cualquier otra criatura de la mano que no sea pieza: se lanza y luego se sacrifica
        for (Carta c : e.mano) {
            if (!c.criatura || veto.contains(c.nombre) || g.especial(c.nombre).sacrificioDesdeMano || piezasLinea.contains(c.nombre)) continue;
            if (g.cartas().contains(c.nombre) || g.tutor(c.nombre) != null || c.nombre.equals(g.comandante)) continue;
            if (exacto ? c.vm != valor : c.vm < valor) continue;
            out.add(new Ruta(c.vm, "Lanza " + corto(c.nombre) + " (" + c.vm + ") para sacrificarla", c.nombre).conPips(c.pips));
        }
        // el comandante con X=0, solo para tener una criatura de su valor
        Carta cmd = e.datos(g.comandante);
        Guia.Tutor tc = g.tutor(g.comandante);
        if (cmd != null && tc != null && !veto.contains(g.comandante) && e.enCampo(g.comandante) == null && (exacto ? cmd.vm == valor : cmd.vm >= valor)) {
            for (Ruta rc : lanzarComandante(tc, tc.costeBase)) {
                Ruta x = rc.paso(0, "Lanza a " + corto(g.comandante) + " con X=0 (" + (tc.costeBase + e.impuesto) + " de maná), solo para tener una criatura de " + cmd.vm);
                if (x != null) out.add(x);
            }
        }
        return out;
    }

    private static String nombreSacrificio(Ruta f) {
        return corto(f.usa.iterator().next());
    }

    // ------------------------------------------------------------------------------------------------------------------
    // Poner una carta en el campo
    // ------------------------------------------------------------------------------------------------------------------

    private boolean busca(Guia.Tutor t, Carta c) {
        switch (t.busca) {
            case "criatura": if (!c.criatura) return false; break;
            case "encantamiento": if (!c.encantamiento) return false; break;
            case "planeswalker": if (!c.planeswalker) return false; break;
            case "artefacto": if (!c.artefacto) return false; break;
            case "carta": break;
            default: return false;
        }
        return (!t.verde || c.verde) && c.fuerza <= t.fuerzaMax && c.vm <= t.vmMax;
    }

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
        if (e.enMano(n) != null) out.add(new Ruta(c.vm, "Lanza " + corto(n) + " (" + c.vm + ")", n).conPips(c.pips));
        Guia.Especial es = g.especial(n);
        if (es.lanzableDesde.contains("cementerio") && e.enCementerio(n) != null) {
            out.add(new Ruta(c.vm, "Lanza " + corto(n) + " desde el cementerio (" + c.vm + ")", n).conPips(c.pips));
        }
        if (es.lanzableDesde.contains("exilio") && e.enExilio(n) != null) {
            out.add(new Ruta(c.vm, "Lanza " + corto(n) + " desde el exilio (" + c.vm + ")", n).conPips(c.pips));
        }
        if (e.enBiblioteca(n) != null && prof > 0) out.addAll(tutores(n, c, prof, veto, "biblioteca"));
        if (e.enCementerio(n) != null && prof > 0) out.addAll(tutores(n, c, prof, veto, "cementerio")); // Karmic Guide, Finale
        out.removeIf(r -> r == null || !libre(r, veto));
        for (Ruta r : out) r.usa.add(n);
        // lo que da al entrar (_____ Goblin, Tinder Wall, Village Bell-Ringer...): se resta después de pagar la ruta
        int da = manaAlEntrar(n);
        if (da > 0) {
            List<Ruta> con = new ArrayList<>();
            for (Ruta r : out) {
                Ruta x = r.mas(new Ruta(-da, textoEntra(n, da)));
                con.add(x != null ? x : r);
            }
            out = con;
        }
        return mejores(out, 12);
    }

    /** Maná que da la carta al entrar al campo (0 si nada, o si ya se contó como maná de la mano). */
    private int manaAlEntrar(String n) {
        Guia.Mana m = g.mana.get(n);
        if (m == null || m.entra == null || e.rapidasMano.contains(n)) return 0;
        switch (m.entra) {
            case "sticker": return e.vocalesSticker;
            case "enderezar": return e.manaEnderezable;
            default:
                try { return Math.max(0, Integer.parseInt(m.entra)); } catch (NumberFormatException ex) { return 0; }
        }
    }

    private String textoEntra(String n, int da) {
        Guia.Mana m = g.mana.get(n);
        String cn = corto(n);
        if ("enderezar".equals(m.entra)) return cn + " entra: endereza tus criaturas de maná y vuelve a girarlas (" + da + " más)";
        if ("sticker".equals(m.entra)) return cn + " entra: ponle tu sticker de nombre con más vocales y te da " + da + " R";
        String col = m.color != null && !m.color.isEmpty() ? " " + m.color.substring(0, 1).repeat(da) : "";
        return cn + " entra: te da " + da + " de maná" + col;
    }

    private List<Ruta> tutores(String n, Carta c, int prof, Set<String> veto, String zona) {
        List<Ruta> out = new ArrayList<>();
        int m = c.vm;
        Set<String> veto2 = new HashSet<>(veto);
        veto2.add(n);
        for (Guia.Tutor t : g.tutores) {
            if (t.carta.equals(n) || veto2.contains(t.carta) || !busca(t, c) || !t.desde.contains(zona)) continue;
            int coste = t.costeBase + (t.costeConX ? m : 0);
            String paso = texto(t.paso, "carta", corto(n), "x", String.valueOf(m), "coste", String.valueOf(coste));
            int lanzar = t.a.equals("mano") ? m : 0; // si lo deja en la mano, luego hay que lanzarlo
            String pasoLanzar = t.a.equals("mano") ? "Lanza " + corto(n) + " (" + m + ")" : null;

            List<Ruta> bases = new ArrayList<>();
            switch (t.fuente) {
                case "comandante":
                    if (!esComandante(t.carta)) break;
                    bases.addAll(lanzarComandante(t, coste));
                    break;
                case "mano":
                    // si ya se contó como maná (Summoner's Pact por Elvish Spirit Guide), usarlo de tutor cuesta ese maná
                    if (e.enMano(t.carta) != null) bases.add(new Ruta(coste + (e.rapidasMano.contains(t.carta) ? 1 : 0), null, t.carta).conPips(pips(t.carta)));
                    break;
                case "campo": {
                    Carta tc = e.enCampo(t.carta);
                    Carta tm = e.enMano(t.carta);
                    if (tc != null && !(tc.girada && !tc.planeswalker)) bases.add(new Ruta(coste, null, t.carta));
                    else if (tm != null) bases.add(new Ruta(tm.vm + coste, "Lanza " + corto(t.carta) + " (" + tm.vm + ")", t.carta).conPips(tm.pips));
                    break;
                }
                case "entra":
                    if (prof > 1) {
                        for (Ruta r : alCampo(t.carta, prof - 1, true, veto2)) bases.add(r.paso(coste, null));
                    }
                    // ya en el campo: Kiki-Jiki o Jolly hacen una copia que vuelve a buscar
                    Carta yaEsta = e.enCampo(t.carta);
                    // o Wirewood Symbiote la devuelve a la mano (es elfo) y se vuelve a lanzar
                    if (yaEsta != null && !veto2.contains(t.carta) && t.reinicioCarta != null && e.enCampo(t.reinicioCarta) != null && !veto2.contains(t.reinicioCarta)) {
                        bases.add(new Ruta(coste + yaEsta.vm, t.reinicioPaso, t.carta, t.reinicioCarta).conPips(yaEsta.pips));
                    }
                    if (yaEsta != null && !veto2.contains(t.carta)) {
                        for (Guia.Copia cp : g.copias) {
                            Carta k = e.enCampo(cp.carta);
                            if (k == null || k.girada || veto2.contains(cp.carta) || cp.carta.equals(t.carta) || yaEsta.legendaria && !cp.legendarias) continue;
                            bases.add(new Ruta(coste + cp.coste, "Gira a " + corto(cp.carta) + (cp.coste > 0 ? " (paga " + cp.coste + ")" : "")
                                    + " para hacer una copia de " + corto(t.carta) + ", que entra y busca", cp.carta));
                        }
                    }
                    break;
                case "muere":
                    if (prof > 1) bases.addAll(muere(t.carta, prof, veto2));
                    break;
                default:
                    break;
            }
            for (Ruta b : bases) {
                Ruta r = b;
                if (t.sacrificaOp != null) {
                    int v = m + t.sacrificaDesplaz;
                    Set<String> v2 = new HashSet<>(veto2);
                    v2.addAll(r.usa);
                    for (Ruta f : forraje(Math.max(0, v), t.sacrificaOp.equals("="), v2)) {
                        Ruta rf = r.mas(f);
                        if (rf != null) {
                            rf = rf.paso(0, texto(paso, "sac", nombreSacrificio(f)));
                            if (pasoLanzar != null) rf = rf.mas(new Ruta(lanzar, pasoLanzar).conPips(c.pips));
                            out.add(rf.nota(t.nota));
                        }
                    }
                    continue;
                }
                if (t.descarta) {
                    String d = descarte(t.carta, r.usa);
                    if (d == null) continue;
                    r = r.mas(new Ruta(costeDescarte(d), texto(paso, "desc", corto(d)), claveDescarte(d), "tirada:" + d));
                    if (r == null) continue;
                } else {
                    r = r.paso(0, paso);
                }
                if (pasoLanzar != null) r = r.mas(new Ruta(lanzar, pasoLanzar).conPips(c.pips));
                out.add(r.nota(t.nota));
            }
        }
        return out;
    }

    /** Tener (o poner) una criatura con habilidad al morir en el campo y matarla. */
    private List<Ruta> muere(String carta, int prof, Set<String> veto) {
        List<Ruta> out = new ArrayList<>();
        for (Ruta l : alCampo(carta, prof - 1, false, veto)) {
            Set<String> v = new HashSet<>(veto);
            v.addAll(l.usa);
            for (Ruta k : matar(carta, v, prof - 1)) {
                Ruta r = l.mas(k);
                if (r != null) out.add(r);
            }
        }
        return mejores(out, 6);
    }

    private boolean otraRoja(String sin, Set<String> veto) {
        for (Carta c : e.mano) if (c.roja && !c.nombre.equals(sin) && !veto.contains(c.nombre)) return true;
        return false;
    }

    private boolean cumple(String req, String carta, Set<String> veto) {
        if (req.equals("otra-roja")) return otraRoja(carta, veto);
        if (req.startsWith("en-campo:")) {
            for (String s : req.substring(9).split("\\|")) if (e.enCampo(s.trim()) != null) return true;
            return false;
        }
        return true;
    }

    /** Formas de matar a una criatura propia que está en el campo. */
    private Carta vmDe(String n) {
        for (List<Carta> l : Arrays.asList(e.campo, e.mano, e.biblioteca, e.cementerio, e.exilio, e.mando)) {
            Carta c = Estado.buscar(l, n);
            if (c != null) return c;
        }
        return null;
    }

    private List<Ruta> matar(String victima, Set<String> veto, int prof) {
        List<Ruta> out = new ArrayList<>();
        for (Guia.Matar m : g.matar) {
            if (veto.contains(m.carta) || m.carta.equals(victima)) continue;
            if (m.fuente.equals("entra")) {
                // mata al entrar (Phyrexian Dreadnought): sirve lanzarla o que un tutor la ponga en el campo (Rocco X=1)
                Set<String> v = new HashSet<>(veto);
                v.add(victima);
                for (Ruta l : alCampo(m.carta, Math.max(1, prof), true, v)) {
                    Ruta r = l.mas(new Ruta(m.coste, texto(m.paso, "victima", corto(victima))));
                    if (r != null) { r.usa.add("fc:" + victima); out.add(r); } // ya muerta: Food Chain no la puede exiliar
                }
                continue;
            }
            boolean ok;
            Carta enMano = null;
            if (m.fuente.equals("campo")) {
                Carta c = e.enCampo(m.carta);
                ok = c != null && !(c.tierra && c.girada);
                if (!ok) {
                    // un permanente de la mano (Minsc & Boo, Ashnod's Altar...): se lanza primero
                    Carta h = e.enMano(m.carta);
                    if (h != null && !h.tierra) { ok = true; enMano = h; }
                }
            } else ok = e.enMano(m.carta) != null;
            if (!ok) continue;
            boolean req = true;
            for (String r : m.requiere) req &= cumple(r, m.carta, veto);
            if (!req) continue;
            Ruta r = new Ruta(m.coste, texto(m.paso, "victima", corto(victima)), m.carta);
            if (m.devuelve >= 0) {
                // Metamorphosis: se paga primero y luego da maná para criaturas según la víctima (Rocco, Squee... son criaturas)
                Carta v = vmDe(victima);
                if (v != null) r.coste = m.coste - (v.vm + m.devuelve);
            }
            if (!m.fuente.equals("campo")) r.conPips(pips(m.carta));
            r.usa.add("fc:" + victima); // ya muerta: Food Chain no la puede exiliar
            if (enMano != null) {
                Ruta l = new Ruta(enMano.vm, "Lanza " + corto(m.carta) + " (" + enMano.vm + ")").conPips(enMano.pips);
                r = l.mas(r);
            }
            out.add(r);
        }
        return mejores(out, 4);
    }

    // ------------------------------------------------------------------------------------------------------------------
    // Juntar piezas
    // ------------------------------------------------------------------------------------------------------------------

    private List<String> piezasLinea = new ArrayList<>();
    private boolean fcDeLaLinea; // se puede contar con el Food Chain que trae la línea (no mientras se busca a él mismo)

    private List<Ruta> juntar(List<String> piezas, Ruta base, List<String> faltan) {
        piezasLinea = piezas;
        List<List<Ruta>> ops = new ArrayList<>();
        for (String p : piezas) {
            Set<String> veto = new HashSet<>(piezas);
            veto.remove(p);
            veto.addAll(base.usa);
            fcDeLaLinea = !g.especial(p).exiliaPorMana;
            List<Ruta> l = alCampo(p, 3, false, veto);
            fcDeLaLinea = false;
            if (l.isEmpty()) faltan.add(corto(p));
            ops.add(l);
        }
        if (!faltan.isEmpty()) return new ArrayList<>();
        List<Ruta> todas = new ArrayList<>();
        buscar(ops, 0, base, todas);
        if (ops.size() > 1) {
            // al revés también: lo que devuelve maná al entrar (Bell-Ringer, Goblin) conviene hacerlo primero
            List<List<Ruta>> rev = new ArrayList<>(ops);
            Collections.reverse(rev);
            buscar(rev, 0, base, todas);
        }
        return mejores(todas, 10);
    }

    private void buscar(List<List<Ruta>> ops, int i, Ruta acc, List<Ruta> todas) {
        if (todas.size() > 400) return;
        if (i == ops.size()) {
            todas.add(acc);
            return;
        }
        for (Ruta r : ops.get(i)) {
            Ruta n = acc.mas(r);
            if (n != null) buscar(ops, i + 1, n, todas);
        }
    }

    private boolean dork(boolean listo, Set<String> sin) {
        for (Carta c : e.campo) {
            if (c.criatura && c.daManaCriatura && !sin.contains(c.nombre) && (!listo || c.lista())) return true;
        }
        return false;
    }

    // ------------------------------------------------------------------------------------------------------------------
    // Líneas
    // ------------------------------------------------------------------------------------------------------------------

    public List<Linea> analizar() {
        List<Linea> out = new ArrayList<>();
        for (Guia.LineaDef d : g.lineas) {
            Linea l = new Linea(d.titulo, d.titulo, d.resumen);
            try {
                evaluar(d, l);
            } catch (RuntimeException ex) {
                l.abierta = false;
                l.falta = "error al evaluar la línea: " + ex;
            }
            out.add(l);
        }
        return out;
    }

    private void evaluar(Guia.LineaDef d, Linea l) {
        List<String> pasos = new ArrayList<>();
        for (String p : d.pasos) pasos.add(ganar(p));
        for (String p : d.piezas) {
            if (e.datos(p) == null) { cerrar(l, "no tienes " + corto(p) + " en el mazo", pasos); return; }
        }
        Ruta base = new Ruta();
        String listo = null;
        List<String> posteriores = new ArrayList<>();
        // condiciones que no dependen de la ruta
        for (String req : d.requiere) {
            String r = req.trim();
            String k = r.contains(":") ? r.substring(0, r.indexOf(':')).trim().toLowerCase() : r.toLowerCase();
            String v = r.contains(":") ? r.substring(r.indexOf(':') + 1).trim() : "";
            String[] cartas = v.isEmpty() ? new String[0] : v.split("\\|");
            for (int i = 0; i < cartas.length; i++) cartas[i] = cartas[i].trim();
            switch (k) {
                case "en-campo":
                    for (String c : cartas) if (e.enCampo(c) == null) { cerrar(l, "necesitas a " + corto(c) + " en el campo", pasos); return; }
                    base.usa.addAll(Arrays.asList(cartas));
                    break;
                case "listo": {
                    for (String c : cartas) { Carta x = e.enCampo(c); if (x != null && x.lista()) { listo = c; break; } }
                    if (listo == null) { cerrar(l, "necesitas en el campo, sin mareo y enderezada, a " + o(cartas), pasos); return; }
                    base.usa.add(listo);
                    break;
                }
                case "en-mano":
                    for (String c : cartas) if (e.enMano(c) == null) { cerrar(l, "necesitas a " + corto(c) + " en la mano", pasos); return; }
                    base.usa.addAll(Arrays.asList(cartas));
                    break;
                case "en-biblioteca": {
                    List<String> f = new ArrayList<>();
                    for (String c : cartas) if (e.enBiblioteca(c) == null) f.add(corto(c));
                    if (!f.isEmpty()) { cerrar(l, "ya no están en la biblioteca: " + String.join(", ", f), pasos); return; }
                    base.usa.addAll(Arrays.asList(cartas));
                    break;
                }
                case "gana-con": {
                    // la línea deja maná pero para ganar hay que buscar más piezas: alguna combinación tiene que seguir a tu alcance
                    boolean alguna = false;
                    for (String alt : cartas) {
                        boolean todas = true;
                        for (String c : alt.split("\\s*\\+\\s*")) {
                            if (c.isEmpty()) continue;
                            if (e.enBiblioteca(c) == null && e.enMano(c) == null && e.enCampo(c) == null && e.enMando(c) == null) todas = false;
                        }
                        if (todas) { alguna = true; break; }
                    }
                    if (!alguna) { cerrar(l, "no te queda con qué ganar después: falta alguna de " + o(cartas), pasos); return; }
                    break;
                }
                case "alguna-en-biblioteca": {
                    boolean alguna = false;
                    for (String c : cartas) if (e.enBiblioteca(c) != null) { alguna = true; base.usa.add(c); }
                    if (!alguna) { cerrar(l, "ya no queda en la biblioteca ninguna de: " + o(cartas), pasos); return; }
                    break;
                }
                case "en-cementerio":
                    for (String c : cartas) if (e.enCementerio(c) == null) { cerrar(l, "necesitas a " + corto(c) + " en tu cementerio", pasos); return; }
                    base.usa.addAll(Arrays.asList(cartas));
                    break;
                case "en-campo-o-cementerio":
                    for (String c : cartas) if (e.enCampo(c) == null && e.enCementerio(c) == null) { cerrar(l, "necesitas a " + corto(c) + " en el campo o en tu cementerio", pasos); return; }
                    base.usa.addAll(Arrays.asList(cartas));
                    break;
                case "no-en-campo":
                    for (String c : cartas) if (e.enCampo(c) != null) { cerrar(l, corto(c) + " ya está en el campo; tiene que entrar de nuevo", pasos); return; }
                    break;
                case "comandante-sin-impuesto":
                    if (e.enMano(g.comandante) == null && !(e.enMando(g.comandante) != null && e.impuesto == 0)) {
                        cerrar(l, "el comandante tiene que estar en tu mano o en la zona de mando sin impuesto", pasos); return;
                    }
                    base.usa.add(g.comandante);
                    break;
                case "comandante":
                    if (e.enMano(g.comandante) == null && e.enMando(g.comandante) == null) { cerrar(l, "el comandante no está disponible para lanzar", pasos); return; }
                    base.usa.add(g.comandante);
                    break;
                case "elfo-listo":
                    if (!dork(true, new HashSet<>(d.piezas))) { cerrar(l, "necesitas una criatura de maná sin mareo", pasos); return; }
                    break;
                case "elfo":
                    if (!dork(false, new HashSet<>(d.piezas))) { cerrar(l, "necesitas una criatura que gire por maná", pasos); return; }
                    break;
                default:
                    posteriores.add(r);
            }
        }
        // entrar ahora (por su habilidad al entrar)
        for (String r : new ArrayList<>(posteriores)) {
            if (!r.toLowerCase().startsWith("entra:")) continue;
            posteriores.remove(r);
            String c = r.substring(6).trim();
            Set<String> veto = new HashSet<>(base.usa);
            List<Ruta> llegar = alCampo(c, 3, true, veto);
            if (llegar.isEmpty()) { cerrar(l, "no tienes cómo poner a " + corto(c) + " en el campo", pasos); return; }
            base = base.mas(llegar.get(0));
            if (base == null) { cerrar(l, "no tienes cómo poner a " + corto(c) + " en el campo", pasos); return; }
        }
        List<String> faltan = new ArrayList<>();
        List<Ruta> candidatas = d.piezas.isEmpty() ? new ArrayList<>(Arrays.asList(base)) : juntar(d.piezas, base, faltan);
        if (candidatas.isEmpty()) {
            cerrar(l, faltan.isEmpty() ? "no hay forma de juntar las piezas sin repetir cartas" : "no tienes cómo conseguir " + String.join(" ni ", faltan), pasos);
            return;
        }
        List<Ruta> listas = new ArrayList<>();
        String porQue = null;
        // la criatura para sacrificar puede salir de varios sitios: se prueban todos (lo que conviene depende del resto)
        List<Ruta> expandidas = new ArrayList<>();
        for (Ruta c : candidatas) {
            List<Ruta> vs = new ArrayList<>();
            vs.add(c);
            for (String req : posteriores) {
                if (!req.toLowerCase().startsWith("sacrificio")) continue;
                int vm = Integer.parseInt(req.substring(req.indexOf(':') + 1).trim());
                List<Ruta> sig = new ArrayList<>();
                for (Ruta x : vs) sig.addAll(sacrificios(x, vm));
                vs = sig;
                if (vs.isEmpty()) porQue = "necesitas una criatura de " + vm + " para sacrificar";
            }
            expandidas.addAll(vs);
        }
        for (Ruta c : expandidas) {
            Ruta r = c;
            for (String req : posteriores) {
                String k = req.contains(":") ? req.substring(0, req.indexOf(':')).trim().toLowerCase() : req.toLowerCase();
                String v = req.contains(":") ? req.substring(req.indexOf(':') + 1).trim() : "";
                if (k.equals("sacrificio")) {
                    continue;
                } else if (k.equals("relanzar-comandante")) {
                    r = relanzarComandante(r, Integer.parseInt(v.trim()));
                    if (r == null) { porQue = "no te queda " + corto(g.comandante) + " en el campo con Food Chain para relanzarlo"; break; }
                } else if (k.equals("pagar-con-food-chain")) {
                    pagarConFoodChain(r, v);
                } else if (!l.notas.contains("Requisito que no entiendo: " + req)) {
                    l.notas.add("Requisito que no entiendo: " + req);
                }
            }
            if (r != null) listas.add(r.paso(d.extra, null));
        }
        if (listas.isEmpty()) { cerrar(l, porQue, pasos); return; }
        listas.sort(POR_COSTE);
        Ruta r = listas.get(0);
        boolean pagable = false;
        for (Ruta x : listas) {
            if (x.pide() <= e.manaTotal() && e.alcanzanColores(x.pips) && ledDescarta(x) == null) { r = x; pagable = true; break; }
        }
        if (!pagable && d.vidaAhorra > 0 && e.vida > d.vidaPaga) {
            // maná pirexiano: la misma ruta pagando vida en vez de maná
            for (Ruta x : listas) {
                Ruta v = x.mas(new Ruta(-d.vidaAhorra, null));
                if (v == null) continue;
                v.pico = Math.max(0, x.pico - d.vidaAhorra);
                v.entrada = Math.max(0, x.entrada - d.vidaAhorra);
                if (v.pide() <= e.manaTotal() && e.alcanzanColores(v.pips) && ledDescarta(v) == null) {
                    r = v;
                    l.vida = d.vidaPaga;
                    r.nota("Pagas " + d.vidaPaga + " de vida en vez de " + d.vidaAhorra + " de maná (los símbolos pirexianos).");
                    break;
                }
            }
        }
        if (listo != null) for (int i = 0; i < pasos.size(); i++) pasos.set(i, pasos.get(i).replace("{listo}", corto(listo)));
        terminar(l, r, pasos);
        if (l.abierta) otras(l, r, listas);
        l.notas.addAll(d.notas);
        if (l.abierta) {
            boolean todas = !d.piezas.isEmpty();
            for (String p : d.piezas) if (e.enCampo(p) == null) todas = false;
            l.armada = todas && l.coste <= 0;
            formasDeGanar(l, d);
        }
    }

    /** Formas de ganar de la guía que te deja esta línea, con las cartas que todavía tienes a tu alcance. */
    private void formasDeGanar(Linea l, Guia.LineaDef d) {
        for (Guia.GanarDef w : g.formasGanar) {
            if (!d.da.containsAll(w.necesita)) continue;
            boolean hay = true;
            for (String c : w.cartas) {
                if (e.enCampo(c) == null && e.enMano(c) == null && e.enBiblioteca(c) == null && e.enMando(c) == null) hay = false;
            }
            for (String c : w.enJuego) if (e.enCampo(c) == null && e.enMano(c) == null) hay = false;
            for (String c : w.enCampo) if (e.enCampo(c) == null) hay = false;
            if (!hay) continue;
            StringBuilder sb = new StringBuilder("▸ ").append(w.titulo);
            if (!w.resumen.isEmpty()) sb.append(": ").append(w.resumen);
            int i = 1;
            for (String p : w.pasos) sb.append("\n   ").append(i++).append(") ").append(p);
            for (String n : w.notas) sb.append("\n   • ").append(n);
            l.ganar.add(sb.toString());
        }
        if (l.ganar.isEmpty() && !g.formasGanar.isEmpty()) {
            // ninguna forma de ganar de la guía sirve con lo que deja esta línea: el paso de ganar no apunta a nada
            for (int i = 0; i < l.pasos.size(); i++) {
                if (l.pasos.get(i).equals(g.ganar)) l.pasos.set(i, "Con lo que te deja el combo, busca la pieza que falta para ganar (por ejemplo Kiki-Jiki y Felidar Guardian).");
            }
        }
    }

    /** Hasta tres formas más de llegar a la misma línea, con otras cartas, que también se pueden pagar. */
    private void otras(Linea l, Ruta mejor, List<Ruta> listas) {
        List<Set<String>> vistas = new ArrayList<>();
        vistas.add(mejor.usa);
        for (Ruta r : listas) {
            if (l.otras.size() >= 3) break;
            if (r == mejor || r.pide() > e.manaTotal() || !e.alcanzanColores(r.pips) || ledDescarta(r) != null || vistas.contains(r.usa) || r.pasos.isEmpty()) continue;
            vistas.add(r.usa);
            l.otras.add("Pide " + r.pide() + ": " + String.join(" → ", r.pasos));
        }
    }

    private static String o(String[] cartas) {
        List<String> c = new ArrayList<>();
        for (String s : cartas) c.add(corto(s));
        return String.join(" o ", c);
    }

    /** Una criatura del valor pedido para sacrificar después: el comandante si queda en el campo, otra del campo, o lanzar al comandante con X=0. */
    private List<Ruta> sacrificios(Ruta r, int vm) {
        Carta cmd = e.datos(g.comandante);
        List<Ruta> out = new ArrayList<>();
        if (cmd != null && cmd.vm == vm && (r.dejaComandante || e.enCampo(g.comandante) != null && !r.usa.contains(g.comandante))) { out.add(r); return out; }
        Set<String> v = new HashSet<>(r.usa);
        List<Ruta> traidas = new ArrayList<>();
        for (Ruta f : forraje(vm, true, v)) {
            Ruta x = r.mas(f);
            if (x != null) traidas.add(x);
        }
        // o traer una criatura de ese valor de la biblioteca (Rocco con X=vm), mejor si da maná al entrar
        for (Carta c : e.biblioteca) {
            if (!c.criatura || c.vm != vm || v.contains(c.nombre) || piezasLinea.contains(c.nombre)) continue;
            for (Ruta t : alCampo(c.nombre, 1, true, v)) {
                // primero (así su maná al entrar ayuda a pagar lo demás)
                Ruta tt = t.mas(new Ruta(0, corto(c.nombre) + " es tu criatura de " + vm + " para sacrificar en el paso que la pide"));
                Ruta x = tt == null ? null : tt.mas(r);
                if (x != null) traidas.add(x);
            }
        }
        traidas.sort(POR_COSTE);
        // la más barata ahora y la que más maná deja (lo que da al entrar cuenta para los pasos siguientes)
        if (!traidas.isEmpty()) out.add(traidas.get(0));
        traidas.sort(Comparator.comparingInt((Ruta x) -> x.coste).thenComparingInt(Ruta::pide));
        if (!traidas.isEmpty() && !out.contains(traidas.get(0))) out.add(traidas.get(0));
        return out;
    }

    /**
     * Con Food Chain en el campo, la carta (Squee) se paga la primera vez exiliando otra criatura de 2 o más que la ruta
     * dejó en el campo (el tutor que entró o el comandante) o una que ya estaba.
     */
    private void pagarConFoodChain(Ruta r, String carta) {
        if (e.enCampo(carta) != null) return;
        String exilio = null;
        for (String n : r.usa) {
            Carta c = e.datos(n);
            if (c == null || !c.criatura || c.vm < 2 || n.equals(carta) || r.usa.contains("fc:" + n) || r.usa.contains("tirada:" + n) || e.enMano(n) != null && !r.usa.contains(n)) continue;
            Guia.Tutor t = g.tutor(n);
            boolean entra = t != null && (t.fuente.equals("entra") || t.fuente.equals("comandante") && r.dejaComandante);
            if (entra || e.enCampo(n) != null) { exilio = n; break; }
        }
        if (exilio == null) for (Carta c : e.campo) if (c.criatura && c.vm >= 2 && !r.usa.contains(c.nombre)) { exilio = c.nombre; break; }
        String cc = corto(carta);
        boolean descartada = r.usa.contains("desc:" + carta);
        for (int i = 0; i < r.pasos.size(); i++) {
            String p = r.pasos.get(i);
            if (!p.startsWith("Lanza " + cc)) continue;
            String desde = descartada || e.enCementerio(carta) != null ? " desde el cementerio" : e.enExilio(carta) != null ? " desde el exilio" : "";
            if (exilio != null) {
                int mana = e.datos(exilio).vm + 1;
                r.pasos.set(i, "Exilia a " + corto(exilio) + " con Food Chain (" + mana + " de maná para criaturas) y lanza a " + cc + desde + " con eso");
                r.coste -= e.datos(carta).vm;
                r.pico = Math.max(r.coste, r.pico - e.datos(carta).vm);
                if (r.costePaso.size() == r.pasos.size()) { r.costePaso.set(i, Math.max(0, r.costePaso.get(i) - e.datos(carta).vm)); r.pipsPaso.set(i, ""); }
                String sp = e.datos(carta).pips;
                int k = r.pips.indexOf(sp);
                if (!sp.isEmpty() && k >= 0) r.pips = r.pips.substring(0, k) + r.pips.substring(k + sp.length());
            } else {
                r.pasos.set(i, "Lanza a " + cc + desde + " (" + e.datos(carta).vm + ")");
            }
            return;
        }
        comandanteConFoodChain(r);
    }

    /**
     * Food Chain ya en el campo y la ruta lanza al comandante desde la zona de mando (Rocco X=3 por Squee): págalo
     * exiliando criaturas que la ruta dejó en el campo (Pia) o que ya tenías, de la más cara a la más barata.
     */
    /**
     * La ruta deja al comandante en el campo y consigue Food Chain (Rocco → Pia → Food Chain): exilia al comandante y lo
     * que la ruta dejó en el campo, y relánzalo desde la zona de mando con X (impuesto incluido) para una segunda búsqueda.
     */
    private Ruta relanzarComandante(Ruta r, int x) {
        String cmd = g.comandante;
        Carta rc = e.datos(cmd);
        if (rc == null) return null;
        boolean lanzado = r.usa.contains(cmd) && r.dejaComandante;
        boolean yaEsta = e.enCampo(cmd) != null && !r.usa.contains(cmd);
        if (!lanzado && !yaEsta || r.usa.contains("fc:" + cmd)) return null;
        int impuesto = e.impuesto + (lanzado && e.enMando(cmd) != null ? 2 : 0);
        int pide = x + rc.vm + impuesto;
        int pool = rc.vm + 1;
        List<String> ex = new ArrayList<>();
        List<Carta> cand = new ArrayList<>();
        for (String n : r.usa) {
            Carta c = e.datos(n);
            if (c == null || !c.criatura || n.equals(cmd) || r.usa.contains("fc:" + n) || r.usa.contains("tirada:" + n) || piezasLinea.contains(n) || muereBusca(n)) continue;
            Guia.Tutor t = g.tutor(n);
            if ((t != null && t.fuente.equals("entra")) || e.enCampo(n) != null) cand.add(c);
        }
        for (Carta c : e.campo) if (c.criatura && !c.tierra && !c.nombre.equals(cmd) && !r.usa.contains(c.nombre) && !piezasLinea.contains(c.nombre) && !muereBusca(c.nombre) && !cand.contains(c)) cand.add(c);
        cand.sort(Comparator.comparingInt((Carta c) -> c.daManaCriatura ? 1 : 0).thenComparingInt(c -> -c.vm));
        int colores = rc.pips.length();
        for (Carta c : cand) {
            if (pool >= pide && ex.size() + 1 >= colores) break;
            pool += c.vm + 1;
            ex.add(c.nombre);
        }
        int sinColor = Math.max(0, colores - ex.size() - 1);
        int coste = Math.max(sinColor, pide - pool);
        String otras = ex.isEmpty() ? "" : " y a " + String.join(", ", corto(ex));
        Ruta n = r.paso(coste, "Exilia a " + corto(cmd) + otras + " con Food Chain (" + pool + " de maná para criaturas, cada exilio de un solo color) y relanza a "
                + corto(cmd) + " desde la zona de mando con X=" + x + " (pide " + pide + (impuesto > 0 ? ", con " + impuesto + " de impuesto" : "") + ")"
                + (coste > 0 ? ": pones " + coste + " de maná normal" : ""));
        if (n == null) return null;
        n.usa.add("fc:" + cmd);
        for (String s : ex) { n.usa.add(s); n.usa.add("fc:" + s); }
        return n;
    }

    private void comandanteConFoodChain(Ruta r) {
        Carta cmd = e.datos(g.comandante);
        if (cmd == null || e.enMando(g.comandante) == null) return;
        String pref = "Lanza a " + corto(g.comandante) + " con X=";
        int i = -1;
        int pide = 0;
        int fc = -1;
        for (int j = 0; j < r.pasos.size(); j++) {
            String p = r.pasos.get(j);
            if (fc < 0 && p.contains("Food Chain") && (p.startsWith("Lanza Food Chain") || p.contains("pon Food Chain"))) fc = j;
            if (fc >= 0 && j > fc && p.startsWith(pref)) {
                java.util.regex.Matcher mt = java.util.regex.Pattern.compile("\\((\\d+) de maná\\)").matcher(p);
                if (mt.find()) { i = j; pide = Integer.parseInt(mt.group(1)); }
                break;
            }
        }
        if (i < 0 && e.enCampo("Food Chain") != null) {
            for (int j = 0; j < r.pasos.size(); j++) {
                String p = r.pasos.get(j);
                if (!p.startsWith(pref)) continue;
                java.util.regex.Matcher mt = java.util.regex.Pattern.compile("\\((\\d+) de maná\\)").matcher(p);
                if (mt.find()) { i = j; pide = Integer.parseInt(mt.group(1)); }
                break;
            }
        }
        if (i < 0) return;
        pide += e.impuesto;
        List<Carta> cand = new ArrayList<>();
        for (String n : r.usa) {
            Carta c = e.datos(n);
            if (c == null || !c.criatura || n.equals(g.comandante) || r.usa.contains("fc:" + n) || r.usa.contains("tirada:" + n) || piezasLinea.contains(n)) continue;
            Guia.Tutor t = g.tutor(n);
            if ((t != null && t.fuente.equals("entra")) || e.enCampo(n) != null) cand.add(c);
        }
        for (Carta c : e.campo) if (c.criatura && !r.usa.contains(c.nombre) && !piezasLinea.contains(c.nombre) && !muereBusca(c.nombre) && !cand.contains(c)) cand.add(c);
        cand.sort(Comparator.comparingInt((Carta c) -> c.daManaCriatura ? 1 : 0).thenComparingInt(c -> -c.vm));
        int pool = 0;
        List<String> ex = new ArrayList<>();
        String cp = cmd.pips;
        for (Carta c : cand) {
            if (pool >= pide && ex.size() >= cp.length()) break;
            pool += c.vm + 1;
            ex.add(c.nombre);
        }
        // si falta, una criatura barata de la mano: la lanzas antes (cuesta su maná) y al exiliarla da uno más
        List<Carta> deMano = new ArrayList<>();
        for (Carta c : e.mano) {
            if (pool >= pide && ex.size() >= cp.length()) break;
            if (!c.criatura || c.tierra || c.nombre.equals(g.comandante) || r.usa.contains(c.nombre) || piezasLinea.contains(c.nombre) || muereBusca(c.nombre) || g.tutor(c.nombre) != null) continue;
            if (c.vm > 3 || ex.contains(c.nombre)) continue;
            deMano.add(c);
            pool += c.vm + 1;
            ex.add(c.nombre);
        }
        if (ex.isEmpty()) return;
        // cada exilio paga un color de Rocco; los que falten se pagan con maná normal
        int sinColor = Math.max(0, cp.length() - ex.size());
        int ahorro = Math.min(pool, pide - sinColor);
        String pagados = cp.substring(0, Math.min(cp.length(), ex.size()));
        for (char ch : pagados.toCharArray()) {
            int k = r.pips.indexOf(ch);
            if (k >= 0) r.pips = r.pips.substring(0, k) + r.pips.substring(k + 1);
        }
        if (r.costePaso.size() == r.pasos.size()) {
            // el plan de pago (Pago) conserva los colores de Rocco: el maná de Food Chain los puede pagar
            r.costePaso.add(i, -ahorro);
            r.pipsPaso.add(i, "");
        }
        r.pasos.add(i, "Exilia a " + String.join(", ", corto(ex)) + " con Food Chain (" + pool + " de maná para criaturas) para pagar a "
                + corto(g.comandante) + " (cada exilio da un solo color)");
        r.coste -= ahorro;
        r.pico = Math.max(r.coste, r.pico - ahorro);
        // las de la mano se lanzan al principio, antes de romper Lion's Eye Diamond
        for (int j = deMano.size() - 1; j >= 0; j--) {
            Carta c = deMano.get(j);
            boolean conPasos = r.costePaso.size() == r.pasos.size();
            r.pasos.add(0, "Lanza " + corto(c.nombre) + " (" + c.vm + ") para exiliarla después con Food Chain");
            if (conPasos) { r.costePaso.add(0, c.vm); r.pipsPaso.add(0, c.pips); }
            r.coste += c.vm;
            r.pico = Math.max(r.pico, r.coste);
            r.pips += c.pips;
        }
        for (String n : ex) { r.usa.add(n); r.usa.add("fc:" + n); }
    }

    static String simbolos(String pips) {
        StringBuilder sb = new StringBuilder();
        for (char c : pips.toCharArray()) sb.append('{').append(c).append('}');
        return sb.toString();
    }

    private void cerrar(Linea l, String porque, List<String> pasos) {
        l.abierta = false;
        l.falta = porque;
        l.pasos.addAll(pasos);
    }

    /**
     * Si la ruta necesita el maná de Lion's Eye Diamond (descarta la mano), la carta de la mano que lanza después, o null
     * si no hay problema. Lo que lanza en el primer paso sí vale (se lanza antes de romperlo, o con el LED en respuesta).
     */
    private String ledDescarta(Ruta r) {
        if (e.manaConNota <= 0 || r.pide() <= e.manaTotal() - e.manaConNota) return null;
        // lo que lanzas de la mano en los primeros pasos seguidos vale: rompes el LED al pagar el último de ellos
        int k = 0;
        while (k < r.pasos.size() && r.pasos.get(k).startsWith("Lanza ")) {
            boolean deMano = false;
            for (String n : r.usa) if (e.enMano(n) != null && r.pasos.get(k).startsWith("Lanza " + corto(n))) deMano = true;
            if (!deMano) break;
            k++;
        }
        if (k == 0) k = 1;
        for (String n : r.usa) {
            if (e.enMano(n) == null || r.usa.contains("desc:" + n) || e.rapidasMano.contains(n)) continue;
            boolean antes = false;
            for (int j = 0; j < k && j < r.pasos.size(); j++) if (r.pasos.get(j).startsWith("Lanza " + corto(n))) antes = true;
            if (antes) continue;
            return corto(n);
        }
        return null;
    }

    private void terminar(Linea l, Ruta r, List<String> bucle) {
        l.coste = r.pide();
        l.pasos.addAll(r.pasos);
        if (r.costePaso.size() == r.pasos.size()) { l.costePaso.addAll(r.costePaso); l.pipsPaso.addAll(r.pipsPaso); }
        l.usa.addAll(r.usa);
        l.pasos.addAll(bucle);
        l.notas.addAll(r.notas);
        String led = ledDescarta(r);
        l.abierta = l.coste <= e.manaTotal() && e.alcanzanColores(r.pips) && led == null;
        if (led != null && l.coste <= e.manaTotal()) {
            l.falta = "solo alcanza con el maná de " + (e.notasManaCartas.isEmpty() ? "Lion's Eye Diamond" : String.join(", ", e.notasManaCartas)) + ", y al usarlo descartas " + led
                    + ", que la ruta lanza después (sin eso tienes ~" + (e.manaTotal() - e.manaConNota) + ", pide " + l.coste + ")";
        } else if (l.coste > e.manaTotal()) {
            l.falta = "te faltan " + (l.coste - e.manaTotal()) + " de maná (pide " + l.coste + ", tienes ~" + e.manaTotal() + ")";
        } else if (!l.abierta) {
            l.falta = "no te dan los colores: la ruta pide " + simbolos(r.pips) + " y puedes sacar " + e.resumenColores();
        } else if (l.coste > e.manaCampo && !e.rapidasMano.isEmpty()) {
            l.notas.add("Cuenta con el maná rápido de tu mano: " + String.join(", ", e.rapidasMano) + ".");
        }
        if (l.abierta && l.coste > e.manaTotal() - e.manaConNota) l.notas.addAll(e.notasMana);
        if (!e.miTurno || !e.fasePrincipal) l.notas.add("Casi todo va a velocidad de conjuro: hazlo en tu fase principal.");
    }
}
