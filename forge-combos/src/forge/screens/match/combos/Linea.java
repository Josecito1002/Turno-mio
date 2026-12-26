package forge.screens.match.combos;

import java.util.ArrayList;
import java.util.List;

/** Una línea de combo con su estado en la partida actual. */
public class Linea {
    public final String id;
    public final String titulo;
    public final String resumen;     // qué consigue
    public boolean abierta;
    public int coste;                // maná total que pide la mejor ruta encontrada
    public int vida;                 // vida que paga, si aplica
    public String falta = "";        // por qué no está abierta
    public final List<String> pasos = new ArrayList<>();
    public final List<Integer> costePaso = new ArrayList<>(); // maná de cada uno de los primeros pasos (los de la ruta)
    public final List<String> pipsPaso = new ArrayList<>();
    public final List<String> pago = new ArrayList<>();       // cómo pagar cada paso: "Gira Chrome Mox (G), Bloom Tender (W)"
    public final List<String> antes = new ArrayList<>();
    public final java.util.Set<String> usa = new java.util.HashSet<>(); // cartas que usa la ruta (para no pagar con ellas)      // lo que hay que hacer antes (lanzar al Goblin para su maná)
    public final List<String> notas = new ArrayList<>();
    public final List<String> otras = new ArrayList<>(); // otras formas de armarla, en una línea cada una
    public String tierraProxima;      // la tierra de la mano que bajarías el próximo turno (null: no cuenta ninguna)
    public boolean proximoTurno;     // cerrada ahora, pero se abre en tu próximo turno con las mismas cartas
    public int costeProximo;
    public String turnoExtra;        // hechizo de la mano que te da ese próximo turno ahora mismo (Final Fortune)
    public boolean armada;           // ya está armada: todas las piezas en el campo y no pide maná
    public final List<String> ganar = new ArrayList<>(); // formas de ganar que te deja, cada una ya con sus pasos

    public Linea(String id, String titulo, String resumen) {
        this.id = id;
        this.titulo = titulo;
        this.resumen = resumen;
    }

    public String texto(int manaTotal) {
        StringBuilder sb = new StringBuilder();
        if (armada) {
            // ya está todo: lo primero es cómo ganar
            sb.append("¡COMBO ARMADO! Ya tienes todo en el campo.\n").append(resumen).append("\n");
            if (!ganar.isEmpty()) {
                sb.append("\nFormas de ganar con esto:\n");
                for (String o : ganar) sb.append(o).append("\n");
            }
            sb.append("\nEl bucle:\n");
            int i = 1;
            for (String p : pasos) sb.append(i++).append(". ").append(p).append("\n");
        } else {
            sb.append(resumen).append("\n\n");
            if (abierta) {
                sb.append("Maná que pide: ").append(coste).append(" (tienes ~").append(manaTotal).append(")");
                if (vida > 0) sb.append(", y ").append(vida).append(" de vida");
                sb.append("\n\n");
            } else if (!falta.isEmpty()) {
                sb.append("No está abierta: ").append(falta).append("\n\n");
                if (proximoTurno) sb.append("En tu próximo turno sí: al enderezar todo")
                        .append(tierraProxima != null ? " y bajar " + tierraProxima : " (sin contar tierra nueva: no tienes una en la mano, y lo que robes no se cuenta)")
                        .append(" tendrás lo que pide (").append(costeProximo).append(" de maná). Guarda las piezas.\n\n");
                if (proximoTurno && turnoExtra != null) sb.append("O ya mismo: lanza ").append(turnoExtra)
                        .append(" y hazla en el turno extra (pierdes al final de ese turno, así que tiene que ganar ahí).\n\n");
            }
            int i = 1;
            if (abierta && !antes.isEmpty()) {
                sb.append("Antes, saca el maná:\n");
                for (String a : antes) sb.append("• ").append(a).append("\n");
                sb.append("\n");
            }
            for (String p : pasos) {
                sb.append(i).append(". ").append(p).append("\n");
                if (abierta && i - 1 < pago.size() && !pago.get(i - 1).isEmpty()) sb.append("   → ").append(pago.get(i - 1)).append("\n");
                i++;
            }
            if (!ganar.isEmpty()) {
                sb.append("\nFormas de ganar con esto:\n");
                for (String o : ganar) sb.append(o).append("\n");
            }
        }
        if (!otras.isEmpty() && !armada) {
            sb.append("\nOtras formas de armarla:\n");
            for (String o : otras) sb.append("• ").append(o).append("\n");
        }
        if (!notas.isEmpty()) {
            sb.append("\n");
            for (String n : notas) sb.append("• ").append(n).append("\n");
        }
        return sb.toString().trim();
    }
}
