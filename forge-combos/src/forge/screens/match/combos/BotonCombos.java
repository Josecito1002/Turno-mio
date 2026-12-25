package forge.screens.match.combos;

import java.util.ArrayList;
import java.util.List;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.utils.Align;

import forge.Graphics;
import forge.assets.FSkinFont;
import forge.screens.match.MatchController;
import forge.toolbox.FDisplayObject;
import forge.toolbox.FOptionPane;
import forge.toolbox.GuiChoose;
import forge.util.Utils;

/**
 * Indicador pequeño en la pantalla de partida: cuántas líneas de combo tienes abiertas. Al tocarlo muestra cuáles son y
 * el paso a paso de la que elijas. Parpadea un momento cuando se abre una línea nueva.
 */
public class BotonCombos extends FDisplayObject {
    public static final float ANCHO = Utils.scale(92);
    public static final float ALTO = Utils.scale(28);
    private static final Color FONDO = new Color(0.08f, 0.10f, 0.13f, 0.85f);
    private static final Color VERDE = new Color(0.16f, 0.55f, 0.28f, 0.95f);
    private static final Color AMARILLO = new Color(1f, 0.82f, 0.35f, 1f);
    private static final Color BORDE = new Color(0.45f, 0.52f, 0.62f, 0.9f);

    private final FSkinFont fuente = FSkinFont.get(12);
    private int antes;
    private long brillaHasta;

    public BotonCombos() {
        setVisible(false);
    }

    /** Lo llama la pantalla en cada dibujo: lee la partida y decide si se muestra. */
    public void actualizar() {
        try {
            EntrenadorCombos.refrescar(MatchController.instance.getGameView().getGame());
        } catch (RuntimeException ex) {
            return;
        }
        setVisible(EntrenadorCombos.activo());
        int n = EntrenadorCombos.abiertas();
        if (n > antes) brillaHasta = System.currentTimeMillis() + 2500;
        antes = n;
    }

    @Override
    public void draw(Graphics g) {
        float w = getWidth(), h = getHeight();
        int n = EntrenadorCombos.abiertas();
        boolean brilla = System.currentTimeMillis() < brillaHasta;
        g.fillRoundRect(n > 0 ? VERDE : FONDO, 0, 0, w, h, h / 2);
        g.drawRoundRect(brilla ? Utils.scale(2) : 1f, brilla ? AMARILLO : BORDE, 0, 0, w, h, h / 2);
        String texto = n == 1 ? "1 línea" : n + " líneas";
        g.drawText(texto, fuente, brilla ? AMARILLO : Color.WHITE, 0, 0, w, h, false, Align.center, true);
    }

    @Override
    public boolean tap(float x, float y, int count) {
        abrirLista();
        return true;
    }

    /** Un elemento de la lista: su texto es lo que se ve en el selector. */
    private static class Opcion {
        final Linea linea;
        final String texto;
        Opcion(Linea l, String t) { linea = l; texto = t; }
        @Override public String toString() { return texto; }
    }

    private static void abrirLista() {
        List<Linea> todas = EntrenadorCombos.lineas();
        List<Opcion> ops = new ArrayList<>();
        for (Linea l : todas) if (l.abierta) ops.add(new Opcion(l, l.titulo + "  (" + l.coste + " de maná)"));
        ops.add(new Opcion(null, "Ver todas las líneas del mazo"));
        String titulo = ops.size() == 1
                ? "Ninguna línea abierta ahora (maná ~" + EntrenadorCombos.mana() + ")"
                : (ops.size() - 1) + " abiertas con ~" + EntrenadorCombos.mana() + " de maná";
        GuiChoose.oneOrNone(titulo, ops, o -> {
            if (o == null) return;
            if (o.linea == null) abrirTodas();
            else mostrar(o.linea);
        });
    }

    private static void abrirTodas() {
        List<Opcion> ops = new ArrayList<>();
        for (Linea l : EntrenadorCombos.lineas()) {
            ops.add(new Opcion(l, l.titulo + (l.abierta ? "  [abierta]" : "  [cerrada]")));
        }
        GuiChoose.oneOrNone("Líneas del mazo", ops, o -> {
            if (o != null) mostrar(o.linea);
        });
    }

    private static void mostrar(Linea l) {
        FOptionPane.showMessageDialog(l.texto(EntrenadorCombos.mana()), l.titulo);
    }
}
