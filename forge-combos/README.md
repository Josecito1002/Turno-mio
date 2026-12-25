# Entrenador de combos para Forge (mazo de Rocco)

Agrega a Forge 2.0.16 para Android un indicador en la pantalla de partida que cuenta las líneas de combo abiertas del
mazo de Rocco, Cabaretti Caterer (cEDH), según tu mano, tu campo, tu cementerio, la zona de mando y el maná que puedes
sacar. Al tocarlo muestra las líneas abiertas; al elegir una, su paso a paso. "Ver todas las líneas" muestra también
las cerradas y qué les falta.

- Solo aparece en partidas de Commander y si el jugador humano usa este mazo (al menos 8 piezas clave).
- Solo mira la partida: no juega ni cambia nada.
- El maná es una estimación (no cuenta colores). Las rutas usan cada carta una sola vez y encadenan tutores.

## Archivos

- `src/forge/screens/match/combos/MotorRocco.java`: las líneas y la búsqueda de rutas (Java puro, sin Forge).
- `EntrenadorCombos.java`: copia la partida de Forge a un `Estado`. `BotonCombos.java`: el indicador y los diálogos.
- `aplicar.py`: copia los archivos en una copia de Card-Forge/forge y engancha el indicador en `MatchScreen`.
- `prueba/`: manos de ejemplo (`javac` + `java`, sin Forge). `Mazo.java` tiene las 100 cartas con datos de Scryfall.
- El APK lo compila `.github/workflows/forge-combos-apk.yml` y lo publica en el Release `forge-android-2.0.16-combos`.

## Líneas

Kiki-Jiki con Village Bell-Ringer, Felidar Guardian o Coercive Recruiter; Jolly Balloon Man con Bell-Ringer o Recruiter;
Food Chain + Squee (con Pia o Academy Rector); Karmic Guide + Ashnod's Altar con Felidar o Kiki; Vivien on the Hunt
(Arena Rector); Birthing Pod; Fallaji Wayfarer; Jolly copiando a Bloom Tender; Imperial Recruiter → Kiki-Jiki.
Fuentes: el primer "Chain-Linked Cafeteria" (Moxfield) y Commander Spellbook, más Pia, Aether Ascetic (busca Food
Chain descartando a Squee) y Phyrexian Dreadnought (mata una Rectora por 1 de maná).
