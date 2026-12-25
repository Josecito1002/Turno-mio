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
    public final List<String> notas = new ArrayList<>();
    public final List<String> otras = new ArrayList<>(); // otras formas de armarla, en una línea cada una

    public Linea(String id, String titulo, String resumen) {
        this.id = id;
        this.titulo = titulo;
        this.resumen = resumen;
    }

    public String texto(int manaTotal) {
        StringBuilder sb = new StringBuilder();
        sb.append(resumen).append("\n\n");
        if (abierta) {
            sb.append("Maná que pide: ").append(coste).append(" (tienes ~").append(manaTotal).append(")");
            if (vida > 0) sb.append(", y ").append(vida).append(" de vida");
            sb.append("\n\n");
        } else if (!falta.isEmpty()) {
            sb.append("No está abierta: ").append(falta).append("\n\n");
        }
        int i = 1;
        for (String p : pasos) sb.append(i++).append(". ").append(p).append("\n");
        if (!otras.isEmpty()) {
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
