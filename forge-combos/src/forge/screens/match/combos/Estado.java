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
    /** Maná del campo que tiene un precio (como Lion's Eye Diamond) y su aviso. */
    public int manaConNota;
    public final List<String> notasMana = new ArrayList<>();
    public int vida = 40;
    public int impuesto;     // impuesto de comandante actual de Rocco
    public boolean miTurno, fasePrincipal;
    public int coloresEnCampo;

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
