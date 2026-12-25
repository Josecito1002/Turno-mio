package forge.screens.match.combos;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.utils.Align;

import forge.Forge;
import forge.Graphics;
import forge.assets.FSkinFont;
import forge.screens.match.MatchController;
import forge.toolbox.FDisplayObject;
import forge.toolbox.FOptionPane;
import forge.localinstance.properties.ForgeConstants;
import forge.toolbox.GuiChoose;
import forge.util.Utils;

/**
 * Indicador pequeño en la pantalla de partida: cuántas líneas de combo tienes abiertas. Al tocarlo muestra cuáles son y
 * el paso a paso de la que elijas, y deja cargar una guía nueva desde el portapapeles. Parpadea un momento cuando se
 * abre una línea nueva.
 */
public class BotonCombos extends FDisplayObject {
    public static final float ANCHO = Utils.scale(92);
    public static final float ALTO = Utils.scale(28);
    private static final Color FONDO = new Color(0.08f, 0.10f, 0.13f, 0.85f);
    private static final Color VERDE = new Color(0.16f, 0.55f, 0.28f, 0.95f);
    private static final Color AMARILLO = new Color(1f, 0.82f, 0.35f, 1f);
    private static final Color BORDE = new Color(0.45f, 0.52f, 0.62f, 0.9f);
    private static final Color DORADO = new Color(0.85f, 0.66f, 0.18f, 0.97f);
    private static final Color ROJO = new Color(0.62f, 0.18f, 0.16f, 0.95f);
    private static final Color GRIS = new Color(0.7f, 0.72f, 0.75f, 1f);

    private final FSkinFont fuente = FSkinFont.get(12);
    private int antes;
    private long brillaHasta;

    // Se puede arrastrar: se guarda cuánto se movió desde su sitio de siempre (y se recuerda entre partidas).
    private static float dx, dy;
    private static boolean leido;
    private float baseX, baseY, anchoPantalla, altoPantalla;

    public BotonCombos() {
        setVisible(false);
        if (!leido) {
            leido = true;
            try {
                String[] p = new String(Files.readAllBytes(archivoPosicion().toPath()), StandardCharsets.UTF_8).trim().split(" ");
                dx = Float.parseFloat(p[0]);
                dy = Float.parseFloat(p[1]);
            } catch (Exception ex) {
                dx = 0;
                dy = 0;
            }
        }
    }

    private static File archivoPosicion() {
        return new File(ForgeConstants.USER_DIR, "combos" + File.separator + "boton.txt");
    }

    /** Lo llama la pantalla al acomodar todo: su sitio de siempre, más lo que lo hayas arrastrado. */
    public void colocar(float x, float y, float anchoPantalla, float altoPantalla) {
        baseX = x;
        baseY = y;
        this.anchoPantalla = anchoPantalla;
        this.altoPantalla = altoPantalla;
        mover();
    }

    /** Lo que queda a la vista cuando lo escondes contra un borde. */
    private static final float PESTANA = Utils.scale(22);

    private void mover() {
        // se puede sacar casi todo por los lados: queda una pestaña con el número
        float x = Math.max(PESTANA - ANCHO, Math.min(anchoPantalla - PESTANA, baseX + dx));
        float y = Math.max(0, Math.min(altoPantalla - ALTO, baseY + dy));
        dx = x - baseX;
        dy = y - baseY;
        setBounds(x, y, ANCHO, ALTO);
    }

    @Override
    public boolean pan(float x, float y, float deltaX, float deltaY, boolean moreVertical) {
        dx += deltaX;
        dy += deltaY;
        mover();
        return true;
    }

    @Override
    public boolean panStop(float x, float y) {
        // si quedó a medias contra un borde, lo esconde del todo (pestaña) o lo saca entero
        float izq = getLeft(), der = anchoPantalla - getRight();
        if (izq < 0) dx += izq < -ANCHO / 2 ? -(ANCHO - PESTANA) - izq : -izq;
        else if (der < 0) dx += der < -ANCHO / 2 ? (ANCHO - PESTANA) + der : der;
        mover();
        guardarPosicion();
        return true;
    }

    /** Está escondido contra un borde: solo se ve la pestaña. */
    private boolean escondido() {
        return getLeft() < -1 || getRight() > anchoPantalla + 1;
    }

    /** Lo saca del borde para que se vea entero. */
    private void mostrarEntero() {
        if (getLeft() < 0) dx -= getLeft();
        else if (getRight() > anchoPantalla) dx -= getRight() - anchoPantalla;
        mover();
        guardarPosicion();
    }

    /** Mantener presionado lo devuelve a su sitio. */
    @Override
    public boolean longPress(float x, float y) {
        dx = 0;
        dy = 0;
        mover();
        guardarPosicion();
        return true;
    }

    private static void guardarPosicion() {
        try {
            File f = archivoPosicion();
            f.getParentFile().mkdirs();
            Files.write(f.toPath(), (dx + " " + dy).getBytes(StandardCharsets.UTF_8));
        } catch (Exception ex) {
            // no pasa nada: solo no se recuerda la posición
        }
    }

    /** Lo llama la pantalla en cada dibujo: lee la partida y decide si se muestra. */
    public void actualizar() {
        try {
            EntrenadorCombos.refrescar(MatchController.instance.getGameView().getGame());
        } catch (RuntimeException ex) {
            return;
        }
        setVisible(EntrenadorCombos.visible());
        int n = EntrenadorCombos.abiertas();
        if (n > antes) brillaHasta = System.currentTimeMillis() + 2500;
        antes = n;
    }

    @Override
    public void draw(Graphics g) {
        float w = getWidth(), h = getHeight();
        boolean activo = EntrenadorCombos.activo();
        int n = EntrenadorCombos.abiertas();
        boolean brilla = System.currentTimeMillis() < brillaHasta;
        g.fillRoundRect(n > 0 ? VERDE : FONDO, 0, 0, w, h, h / 2);
        g.drawRoundRect(brilla ? Utils.scale(2) : 1f, brilla ? AMARILLO : BORDE, 0, 0, w, h, h / 2);
        Color color = brilla ? AMARILLO : activo ? Color.WHITE : GRIS;
        if (escondido()) {
            // solo la pestaña: el número de líneas, del lado que se ve
            String corto = !activo ? "-" : String.valueOf(n);
            float px = getLeft() < 0 ? w - PESTANA : 0;
            g.drawText(corto, fuente, color, px, 0, PESTANA, h, false, Align.center, true);
            return;
        }
        ConsejoMulligan cm = activo ? EntrenadorCombos.consejo() : null;
        if (cm != null) {
            // durante el mulligan: el consejo para la mano
            Color fondo = cm.primerTurno > 0 ? VERDE : cm.corto.equals("Mulligan") ? ROJO : FONDO;
            g.fillRoundRect(fondo, 0, 0, w, h, h / 2);
            g.drawRoundRect(1f, BORDE, 0, 0, w, h, h / 2);
            g.drawText(cm.corto, fuente, Color.WHITE, 0, 0, w, h, false, Align.center, true);
            return;
        }
        if (activo && EntrenadorCombos.armadas() > 0) {
            g.fillRoundRect(DORADO, 0, 0, w, h, h / 2);
            g.drawRoundRect(Utils.scale(2), AMARILLO, 0, 0, w, h, h / 2);
            g.drawText("¡Combo!", fuente, Color.BLACK, 0, 0, w, h, false, Align.center, true);
            return;
        }
        int p = activo ? EntrenadorCombos.proximas() : 0;
        if (n == 0 && p > 0) {
            // nada ahora, pero sí en tu próximo turno
            g.fillRoundRect(AMARILLO, 0, 0, w, h, h / 2);
            g.drawRoundRect(1f, BORDE, 0, 0, w, h, h / 2);
            g.drawText(p == 1 ? "1 próx. turno" : p + " próx. turno", fuente, Color.BLACK, 0, 0, w, h, false, Align.center, true);
            return;
        }
        String texto = !activo ? "Sin guía" : n == 1 ? "1 línea" : n + " líneas";
        g.drawText(texto, fuente, color, 0, 0, w, h, false, Align.center, true);
    }

    @Override
    public boolean tap(float x, float y, int count) {
        if (escondido()) {
            mostrarEntero();
            return true;
        }
        ConsejoMulligan cm = EntrenadorCombos.activo() ? EntrenadorCombos.consejo() : null;
        if (cm != null) {
            List<Opcion> ops = new ArrayList<>();
            ops.add(new Opcion(null, "Ver el consejo para esta mano", () -> FOptionPane.showMessageDialog(cm.texto(), "Consejo de mulligan")));
            ops.add(new Opcion(null, "Esconder los consejos de mulligan", () -> EntrenadorCombos.cambiarConsejos(false)));
            ops.add(new Opcion(null, "Guía: cargar, ver o quitar", BotonCombos::menuGuia));
            GuiChoose.oneOrNone(cm.veredicto, ops, BotonCombos::elegir);
            return true;
        }
        abrirLista();
        return true;
    }

    /** Un elemento de la lista: su texto es lo que se ve en el selector. */
    private static class Opcion {
        final Linea linea;
        final String texto;
        final Runnable accion;
        Opcion(Linea l, String t, Runnable a) { linea = l; texto = t; accion = a; }
        @Override public String toString() { return texto; }
    }

    private static void abrirLista() {
        List<Opcion> ops = new ArrayList<>();
        int abiertas = 0;
        for (Linea l : EntrenadorCombos.lineas()) {
            if (!l.armada) continue;
            ops.add(new Opcion(l, "¡ARMADO! " + l.titulo + ": ver formas de ganar", null));
            abiertas++;
        }
        for (Linea l : EntrenadorCombos.lineas()) {
            if (!l.abierta || l.armada) continue;
            ops.add(new Opcion(l, l.titulo + "  (" + l.coste + " de maná)", null));
            abiertas++;
        }
        int proximas = 0;
        for (Linea l : EntrenadorCombos.lineas()) {
            if (!l.proximoTurno) continue;
            ops.add(new Opcion(l, "Próximo turno: " + l.titulo + "  (" + l.costeProximo + " de maná)", null));
            proximas++;
        }
        if (EntrenadorCombos.activo()) ops.add(new Opcion(null, "Ver todas las líneas de la guía", BotonCombos::abrirTodas));
        ops.add(new Opcion(null, "Guía: cargar, ver o quitar", BotonCombos::menuGuia));
        String titulo;
        if (!EntrenadorCombos.activo()) titulo = "No hay guía para tu comandante";
        else if (abiertas == 0 && proximas > 0) titulo = "Nada ahora (maná ~" + EntrenadorCombos.mana() + "), pero " + proximas
                + (proximas == 1 ? " se abre" : " se abren") + " en tu próximo turno";
        else if (abiertas == 0) titulo = "Ninguna línea abierta ahora (maná ~" + EntrenadorCombos.mana() + ")";
        else titulo = abiertas + (abiertas == 1 ? " abierta" : " abiertas") + " con ~" + EntrenadorCombos.mana() + " de maná";
        GuiChoose.oneOrNone(titulo, ops, BotonCombos::elegir);
    }

    private static void elegir(Opcion o) {
        if (o == null) return;
        if (o.accion != null) o.accion.run();
        else if (o.linea != null) mostrar(o.linea);
    }

    private static void abrirTodas() {
        List<Opcion> ops = new ArrayList<>();
        for (Linea l : EntrenadorCombos.lineas()) {
            ops.add(new Opcion(l, l.titulo + (l.abierta ? "  [abierta]" : l.proximoTurno ? "  [próximo turno]" : "  [cerrada]"), null));
        }
        GuiChoose.oneOrNone("Líneas de la guía", ops, BotonCombos::elegir);
    }

    private static void menuGuia() {
        List<Opcion> ops = new ArrayList<>();
        ops.add(new Opcion(null, "Cargar guía desde el portapapeles", () ->
                FOptionPane.showMessageDialog(EntrenadorCombos.guardar(Forge.getClipboard().getContents()), "Cargar guía")));
        Guia g = EntrenadorCombos.guia();
        if (g != null) {
            ops.add(new Opcion(null, "Ver la guía activa", () -> FOptionPane.showMessageDialog(
                    g.resumen() + "\n\nDe: " + EntrenadorCombos.origen(g), "Guía activa")));
        }
        ops.add(new Opcion(null, "Copiar lo que ve el entrenador", () -> {
            String t = EntrenadorCombos.informe();
            Forge.getClipboard().setContents(t);
            FOptionPane.showMessageDialog("Copiado al portapapeles. Pégalo en el chat para revisarlo.\n\n" + t, "Lo que ve el entrenador");
        }));
        boolean ver = EntrenadorCombos.consejosVisibles();
        ops.add(new Opcion(null, ver ? "Esconder los consejos de mulligan" : "Mostrar los consejos de mulligan",
                () -> EntrenadorCombos.cambiarConsejos(!ver)));
        ops.add(new Opcion(null, "Quitar las guías cargadas", () ->
                FOptionPane.showMessageDialog(EntrenadorCombos.borrarGuardadas(), "Guías")));
        GuiChoose.oneOrNone("Guía de combos", ops, BotonCombos::elegir);
    }

    private static void mostrar(Linea l) {
        FOptionPane.showMessageDialog(l.texto(EntrenadorCombos.mana()), l.titulo);
    }
}
