package forge.screens.match.combos;

import java.util.ArrayList;
import java.util.List;

/** Foto de la partida desde el punto de vista del jugador humano. */
public class Estado {
    public final List<Carta> mano = new ArrayList<>();
    public final List<Carta> campo = new ArrayList<>();
    public final List<Carta> cementerio = new ArrayList<>();
    public final List<Carta> exilio = new ArrayList<>();
    public final List<Carta> biblioteca = new ArrayList<>();
    public final List<Carta> mando = new ArrayList<>();
    /** Maná que puedes sacar ahora de tus permanentes, la reserva y la tierra que aún puedes jugar. */
    public int manaCampo;
    /** Maná extra que dan las cartas rápidas de tu mano (guías, Lotus Petal, rituales...). */
    public int manaMano;
    public final List<String> rapidasMano = new ArrayList<>();
    public final java.util.Map<String, Integer> manaDeMano = new java.util.HashMap<>(); // maná neto que se contó de cada carta de la mano
    /** Maná del campo que tiene un precio (como Lion's Eye Diamond) y su aviso. */
    public int manaConNota;
    public final List<String> notasMana = new ArrayList<>();
    public int vocalesSticker = 4;
    public int manaEnderezable;      // lo que darían tus criaturas de maná ya giradas si se enderezan (Village Bell-Ringer)   // _____ Goblin: vocales distintas del mejor sticker de nombre que tienes a mano
    public final List<String> notasManaCartas = new ArrayList<>(); // las cartas de ese maná (Lion's Eye Diamond)
    public int vida = 40;
    public int impuesto;     // impuesto de comandante actual de Rocco
    public boolean miTurno, fasePrincipal;
    public boolean empiezas = true;  // eres el primer jugador (Gemstone Caverns no entra con suerte)
    public int coloresEnCampo;
    /**
     * Cada maná que puedes sacar, con los colores que puede ser: "G", "WUBRG", "C"... Si está vacía (pruebas sin
     * colores) no se comprueban los colores.
     */
    public final List<String> unidades = new ArrayList<>();
    /** De dónde sale cada unidad (misma posición que unidades): "Chrome Mox", "_____ Goblin (al entrar)"... */
    public final List<String> origen = new ArrayList<>();
    /** Lo que hay que hacer antes para tener ese maná: "Gira Elvish Mystic para lanzar _____ Goblin ({2}{R})". */
    public final List<String> preparar = new ArrayList<>();

    /** Pone el origen a las unidades nuevas que aún no lo tienen. */
    public void origen(String nombre) {
        while (origen.size() < unidades.size()) origen.add(nombre);
    }

    /** ¿Se pueden pagar estos símbolos de color con las unidades de maná? (emparejamiento, cada unidad una vez) */
    public boolean alcanzanColores(String pips) {
        if (unidades.isEmpty() || pips.isEmpty()) return true;
        if (pips.length() > unidades.size()) return false;
        // unidades "=a...": las de una misma fuente que da todo de un solo color (Lion's Eye Diamond): se prueba cada color
        java.util.List<Character> grupos = new java.util.ArrayList<>();
        for (String u : unidades) if (u.startsWith("=") && u.length() > 1 && !grupos.contains(u.charAt(1))) grupos.add(u.charAt(1));
        if (!grupos.isEmpty()) return conGrupos(pips, grupos, 0, new java.util.HashMap<>());
        return emparejar(pips);
    }

    private boolean conGrupos(String pips, java.util.List<Character> grupos, int i, java.util.Map<Character, Character> elegido) {
        if (i == grupos.size()) {
            java.util.List<String> copia = new java.util.ArrayList<>(unidades);
            unidades.clear();
            for (String u : copia) {
                if (u.startsWith("=") && u.length() > 1) {
                    char c = elegido.get(u.charAt(1));
                    unidades.add(u.substring(2).indexOf(c) >= 0 ? String.valueOf(c) : "");
                } else unidades.add(u);
            }
            boolean ok = emparejar(pips);
            unidades.clear();
            unidades.addAll(copia);
            return ok;
        }
        for (char c : "WUBRG".toCharArray()) {
            elegido.put(grupos.get(i), c);
            if (conGrupos(pips, grupos, i + 1, elegido)) return true;
        }
        return false;
    }

    private boolean emparejar(String pips) {
        int[] duenio = new int[unidades.size()];
        java.util.Arrays.fill(duenio, -1);
        for (int i = 0; i < pips.length(); i++) {
            if (!aumentar(pips, i, duenio, new boolean[unidades.size()])) return false;
        }
        return true;
    }

    private boolean aumentar(String pips, int i, int[] duenio, boolean[] visto) {
        char c = pips.charAt(i);
        for (int u = 0; u < unidades.size(); u++) {
            if (visto[u] || unidades.get(u).indexOf(c) < 0) continue;
            visto[u] = true;
            if (duenio[u] < 0 || aumentar(pips, duenio[u], duenio, visto)) { duenio[u] = i; return true; }
        }
        return false;
    }

    /** Cuántas unidades pueden dar cada color, para explicarlo: "W 1 · R 0 · G 5". */
    public String resumenColores() {
        StringBuilder sb = new StringBuilder();
        for (char c : "WUBRG".toCharArray()) {
            int n = 0;
            for (String u : unidades) if (u.indexOf(c, u.startsWith("=") ? 2 : 0) >= 0) n++;
            if (n == 0 && (c == 'U' || c == 'B')) continue;
            if (sb.length() > 0) sb.append(" · ");
            sb.append(c).append(' ').append(n);
        }
        return sb.toString();
    }

    public int manaTotal() { return manaCampo + manaMano; }

    static Carta buscar(List<Carta> l, String n) {
        for (Carta c : l) if (c.nombre.equals(n)) return c;
        return null;
    }
    public Carta enCampo(String n) { return buscar(campo, n); }
    public Carta enMano(String n) { return buscar(mano, n); }
    public Carta enBiblioteca(String n) { return buscar(biblioteca, n); }
    public Carta enCementerio(String n) { return buscar(cementerio, n); }
    public Carta enExilio(String n) { return buscar(exilio, n); }
    public Carta enMando(String n) { return buscar(mando, n); }

    /** Lo que ve el entrenador, en texto, para revisar por qué marca o no una línea. */
    public String informe() {
        StringBuilder sb = new StringBuilder();
        sb.append("Maná: ~").append(manaTotal()).append(" (campo ").append(manaCampo).append(", mano ").append(manaMano)
                .append(") · colores ").append(coloresEnCampo).append(" · impuesto ").append(impuesto)
                .append(miTurno ? " · tu turno" : " · turno rival").append(fasePrincipal ? ", fase principal" : "").append('\n');
        if (!unidades.isEmpty()) sb.append("Colores que puedes sacar: ").append(resumenColores()).append('\n');
        sb.append("Mejor sticker de nombre: ").append(vocalesSticker).append(" vocales\n");
        sb.append("Mano: ").append(nombres(mano, false)).append('\n');
        sb.append("Campo: ").append(nombres(campo, true)).append('\n');
        sb.append("Cementerio: ").append(nombres(cementerio, false)).append('\n');
        sb.append("Exilio: ").append(nombres(exilio, false)).append('\n');
        sb.append("Mando: ").append(nombres(mando, false)).append('\n');
        return sb.toString();
    }

    private static String nombres(List<Carta> l, boolean detalle) {
        if (l.isEmpty()) return "-";
        StringBuilder sb = new StringBuilder();
        for (Carta c : l) {
            if (sb.length() > 0) sb.append("; ");
            sb.append(c.nombre);
            if (detalle) {
                String d = (c.girada ? " girada" : "") + (c.mareada ? " mareada" : "") + (c.mana > 0 ? " maná " + c.mana : "");
                if (!d.isEmpty()) sb.append(" (").append(d.trim()).append(')');
            }
        }
        return sb.toString();
    }

    /** Busca la carta en cualquier zona, para saber su valor de maná o fuerza. */
    public Carta datos(String n) {
        Carta c = enBiblioteca(n);
        if (c == null) c = enMano(n);
        if (c == null) c = enCampo(n);
        if (c == null) c = enCementerio(n);
        if (c == null) c = enExilio(n);
        if (c == null) c = enMando(n);
        return c;
    }
}
