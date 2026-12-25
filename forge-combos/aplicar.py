"""Copia el entrenador de combos en una copia de Card-Forge/forge y engancha el indicador en MatchScreen.

Uso: python3 aplicar.py <carpeta de forge>
Falla si algún punto de enganche no está tal cual, para no compilar un Forge a medias.
"""
import pathlib
import shutil
import sys

forge = pathlib.Path(sys.argv[1])
aqui = pathlib.Path(__file__).resolve().parent
destino = forge / "forge-gui-mobile/src/forge/screens/match/combos"
destino.mkdir(parents=True, exist_ok=True)
for f in (aqui / "src/forge/screens/match/combos").glob("*.java"):
    shutil.copy(f, destino / f.name)

p = forge / "forge-gui-mobile/src/forge/screens/match/MatchScreen.java"
s = p.read_text(encoding="utf-8")


def cambiar(viejo, nuevo):
    global s
    if s.count(viejo) != 1:
        sys.exit(f"MatchScreen.java: no encuentro una sola vez: {viejo!r}")
    s = s.replace(viejo, nuevo)


cambiar("import forge.screens.match.views.*;\n",
        "import forge.screens.match.views.*;\nimport forge.screens.match.combos.BotonCombos;\n")
cambiar("    private final VDevMenu devMenu;\n",
        "    private final VDevMenu devMenu;\n    private final BotonCombos botonCombos; //entrenador de combos (Commander)\n")
cambiar("        playerViewSet = new HashSet<>();\n",
        "        playerViewSet = new HashSet<>();\n        botonCombos = add(new BotonCombos());\n")
cambiar("        bottomPlayerPrompt.setBounds(0, height - VPrompt.HEIGHT, width, VPrompt.HEIGHT);\n",
        "        bottomPlayerPrompt.setBounds(0, height - VPrompt.HEIGHT, width, VPrompt.HEIGHT);\n"
        "        if (botonCombos != null) {\n"
        "            botonCombos.setBounds(scrollerWidth - BotonCombos.ANCHO - Utils.scale(6),\n"
        "                    startY + (height - VPrompt.HEIGHT - startY - BotonCombos.ALTO) / 2f, BotonCombos.ANCHO, BotonCombos.ALTO);\n"
        "        }\n")
cambiar("""    protected void drawOverlay(Graphics g) {
        final GameView game = MatchController.instance.getGameView();
        if (game == null) {
            return;
        }
""", """    protected void drawOverlay(Graphics g) {
        final GameView game = MatchController.instance.getGameView();
        if (game == null) {
            return;
        }
        if (botonCombos != null) {
            botonCombos.actualizar();
        }
""")
p.write_text(s, encoding="utf-8")
print("Entrenador de combos aplicado en", destino)
