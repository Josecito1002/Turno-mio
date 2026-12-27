# Optimizador del mazo de Rocco

Juega partidas en solitario (sin rival) con variantes de tu lista y mide en qué turno se abre la primera línea de la
guía. Usa el mismo motor que el entrenador del APK, así que solo es tan bueno como la guía: una línea que el
entrenador no ve, el optimizador tampoco la cuenta.

- `mazo.txt`: tu lista (el punto de partida). `excluidas.txt`: cartas que no quieres probar (Mox Diamond).
- `cartas.tsv`: datos de Scryfall de tu mazo y de las 48 listas de torneo de edhtop16 (`generar_cartas.py`).
- Cambia solo cartas que el motor sabe usar: tierras, maná, tutores, piezas de la guía y turnos extra. Tu interacción y
  tu protección (Silence, Force of Vigor, Deflecting Swat...) se quedan fijas: sin rival no sirven y las quitaría todas.
- Cada partida: baraja, mulligan con el consejo (el primero gratis), juega tierra y maná cada turno robando. Mide el
  turno en que se abre una línea (9 si no se abre en 8 turnos). Todas las listas se prueban con las mismas barajadas.
- Busca con cambios de 1 o 2 cartas y recocido simulado; lo que parece mejor se confirma con 4 veces más partidas, y al
  final de cada tanda las 5 mejores con 10 veces más.

Resultados en `resultados/`: `mejores.md` (para leer), `mejor-lista.txt` (para importar), `mejores.tsv` (para retomar).

Para arrancar 4 tandas (~22 horas en GitHub Actions): cambia `tandas.txt` y súbelo. Para correrlo en tu PC:

    javac -encoding UTF-8 -d /tmp/opt src/forge/screens/match/combos/{Carta,Estado,Linea,Guia,MotorCombos,ConsejoMulligan,Pago}.java optimizador/src/forge/screens/match/combos/*.java
    java -cp /tmp/opt forge.screens.match.combos.Optimizador guias/rocco.txt optimizador/cartas.tsv optimizador/mazo.txt optimizador/excluidas.txt optimizador/resultados 60 400

(desde la carpeta forge-combos; 60 = minutos, 400 = partidas por lista).

## Modo mesa (`modo: mesa` en `tandas.txt`)

En vez de medir solo el turno, juega cada partida en una mesa de cuatro contra tres de los mazos de `rivales.txt`
(Kinnan, Kraum/Tymna, Rograkh/Silas y Tayam, de edhtop16). Cada rival roba su lista y juega como dice su primer: baja su
maná rápido, roba de más con Rhystic Study y parecidas, usa tutores y gana cuando arma uno de sus combos (Kinnan +
Basalt Monolith, Thassa's Oracle + Consultation, Underworld Breach + LED + Brain Freeze, Devoted Druid con Tayam...) con
el maná que tiene. Los demás jugadores, tú incluido, le responden con lo que tengan en la mano, y él se defiende con sus
contrahechizos. En tu turno de combo te responden ellos (lo que no es gratis necesita maná abierto), sus frenos
(Drannith Magistrate, Opposition Agent...) hay que quitarlos antes, y tu defensa (`defensa.txt`: Silence y parecidas,
Defense Grid, Veil of Summer, Deflecting Swat, las quitas) los para. Se ordena por partidas ganadas, y siempre se
quedan al menos `defensa-minima` cartas de defensa (sin contar tierras). Los resultados del modo solitario quedaron en
`resultados-solitario/`.

Como el modelo de mesa premia de más la interacción, `defensa-maxima` pone un tope (8), y `cambios-maximos` (15) limita
cuántas cartas distintas de tu lista puede tener una lista probada: con pocas partidas, los cambios de más entran por
suerte. La primera tanda sin esos límites quedó en `resultados-mesa-sin-limites/` (21 cartas de defensa, 38 cambios).
