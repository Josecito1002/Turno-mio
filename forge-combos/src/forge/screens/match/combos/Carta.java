package forge.screens.match.combos;

/** Lo que el motor de combos necesita saber de una carta: se copia del juego para no leer el estado vivo de Forge. */
public class Carta {
    public final String nombre;
    public int vm;          // valor de maná (en el campo, Rocco cuenta X = 0)
    public int fuerza;
    public boolean criatura, artefacto, encantamiento, tierra, planeswalker, verde, roja, legendaria;
    public boolean girada, mareada, prisa;
    public boolean suerte;   // Gemstone Caverns con contador de suerte: da cualquier color
    public int mana;        // maná que da girándola ahora (0 si no da o no puede)
    public boolean daMana;         // tiene alguna habilidad de maná (tierras, artefactos, criaturas)
    public boolean daManaCriatura; // criatura con habilidad de maná (cuenta como "elfo de maná")
    public String colores = "";    // colores de maná que da ("G", "WUBRG", "C", "*" = según los colores en el campo; "" = no se sabe)
    public String pips = "";       // símbolos de color de su coste, como "RGW" para Rocco (sin genéricos, híbridos ni pirexianos)

    public Carta(String nombre) { this.nombre = nombre; }

    public Carta vm(int v) { vm = v; return this; }
    public Carta fuerza(int f) { fuerza = f; return this; }
    public Carta criatura() { criatura = true; return this; }
    public Carta artefacto() { artefacto = true; return this; }
    public Carta encantamiento() { encantamiento = true; return this; }
    public Carta tierra() { tierra = true; return this; }
    public Carta planeswalker() { planeswalker = true; return this; }
    public Carta verde() { verde = true; return this; }
    public Carta roja() { roja = true; return this; }
    public Carta legendaria() { legendaria = true; return this; }
    public Carta girada() { girada = true; return this; }
    public Carta mareada() { mareada = true; return this; }
    public Carta mana(int m) { mana = m; return this; }
    public Carta pips(String p) { pips = p; return this; }
    public Carta colores(String c) { colores = c; return this; }
    public Carta dork() { daManaCriatura = true; return this; }

    /** Puede girarse ahora (por ejemplo para dar maná o activar a Kiki-Jiki). */
    public boolean lista() { return !girada && (!criatura || !mareada || prisa); }

    @Override public String toString() { return nombre; }
}
