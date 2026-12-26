# Formato de las guías de combos

Una guía es un archivo de texto (UTF-8). La que trae la app es `guias/rocco.txt`; úsala de ejemplo.

**Cómo cargar una guía en Forge:** copia todo el texto del archivo, abre una partida de Commander, toca el indicador
de la derecha → "Guía: cargar, ver o quitar" → "Cargar guía desde el portapapeles". La app la revisa, te dice si
encontró algo raro y la guarda. También lee los `.txt` de la carpeta `Download/forge-combos` del teléfono, si Forge
tiene permiso para leerla. Si dos guías son del mismo comandante, gana la última cargada.

## Reglas generales

- `#` al principio de la línea: comentario.
- Un bloque empieza con `[tipo] Nombre` y sigue con líneas `clave: valor`.
- Los nombres de carta van en inglés, exactamente como los muestra Forge (con comas y apóstrofos).
- Las listas de cartas se separan con `;` (piezas, requiere) y las alternativas con `|`.

## Cabecera

```
guia: Nombre de la guía
comandante: Rocco, Cabaretti Caterer      # la guía se usa cuando este es tu comandante
ganar: Texto que reemplaza {ganar} en los pasos
```

## [tutor]

```
[tutor] Eldritch Evolution
fuente: mano            # comandante | mano (hechizo) | campo (habilidad) | entra (al entrar) | muere (al morir)
busca: criatura         # criatura | encantamiento | planeswalker | artefacto | carta, y filtros: verde, fuerza<=2, vm<=1
a: campo                # campo | mano (si es mano, el motor suma lo que cuesta lanzar la carta)
coste: 3                # número o X+n (X = valor de maná de lo que busca)
sacrifica: vm>=X-2      # opcional: vm>=X-n o vm=X-n
descarta: si            # opcional: pide descartar otra carta
reinicio: Wirewood Symbiote | texto del paso   # solo comandante: carta que lo devuelve a la mano para relanzarlo
paso: Texto, con {carta} {x} {coste} {sac} {desc}
nota: Aviso que se muestra si se usa
```

`fuente: muere` (las Rectoras) usa los bloques `[matar]` para matarla.

## [matar]

Formas de matar una criatura propia (para disparar habilidades al morir).

```
[matar] Phyrexian Dreadnought
fuente: entra           # mano | campo | entra (mata al entrar: vale lanzarla o que un tutor la ponga en el campo)
coste: 0                # negativo si te devuelve maná (Ashnod's Altar: -2)
devuelve-vm: 1          # opcional: devuelve maná para criaturas = valor de maná de la víctima + 1 (Metamorphosis)
requiere: otra-roja     # opcional: otra-roja | en-campo:Mountain|Sacred Foundry
paso: Texto con {victima}
```

## [carta]

```
[carta] Squee, the Immortal
lanzable-desde: cementerio, exilio
descartar-primero: si          # es la primera opción al descartar para un tutor
sacrificio-desde-mano: si      # se puede lanzar para usarla de sacrificio (Phyrexian Dreadnought)
exilia-por-mana: si           # como Food Chain: exilia una criatura tuya y da su valor + 1 para criaturas (permite relanzar al comandante)
```

## [mana]

Por defecto, cada permanente que da maná, enderezado y sin mareo, cuenta 1.

```
[mana] Gaea's Cradle
campo: criaturas       # número | criaturas | colores (colores entre tus permanentes)
mano: 1                # maná de más que suma si la tienes en la mano (rituales, guías espirituales)
sin-girar: si          # vale aunque esté mareada (se sacrifica en vez de girarse)
extra-por-elfo: 1      # cada criatura que gira por maná da esto de más (Badgermole Cub)
nota: texto            # aviso que sale en la línea cuando necesita ese maná (Lion's Eye Diamond)
color: R               # de qué color es ese maná (W U B R G, C = incoloro). Si falta, se lee de la carta en el campo y en la mano cuenta como cualquiera
```

`mano: mano-rival-3` = cartas en la mano rival más grande menos 3 (Jeska's Will).
`entra: 2` = maná que da al entrar al campo por cualquier vía (Rocco, Pod, Vivien); también `entra: sticker` (_____ Goblin) y `entra: enderezar` (Village Bell-Ringer: lo que dan tus criaturas de maná giradas).
`mano: sticker-3` = vocales distintas de tu mejor sticker de nombre menos 3 (_____ Goblin); lo lee de tus hojas de la partida.
`campo: vida-3` = un maná por cada 3 de vida, sin bajar de 1 de vida (Treasonous Ogre).

## [linea]

```
[linea] Kiki-Jiki + Felidar Guardian
resumen: Qué consigue
piezas: Kiki-Jiki, Mirror Breaker; Felidar Guardian   # tienen que acabar en el campo; el motor busca cómo
vida: 8 = 4             # opcional: pagando 8 de vida (maná pirexiano) pide 4 de maná menos
extra: 0                # maná que pide además de juntar las piezas
requiere: ...           # condiciones, separadas por ;
paso: Un paso (se repite la clave por cada paso). Puede usar {ganar} y {listo}.
nota: Aviso al final
```

Condiciones de `requiere`:

| Condición | Significa |
| --- | --- |
| `en-campo:A\|B` | todas esas cartas en el campo |
| `listo:A\|B` | una de ellas en el campo, enderezada y sin mareo (se puede nombrar en los pasos con `{listo}`) |
| `en-mano:A` | en la mano |
| `en-biblioteca:A\|B` | todas siguen en la biblioteca (para cadenas de búsqueda) |
| `alguna-en-biblioteca:A\|B` | al menos una sigue en la biblioteca |
| `no-en-campo:A` | no está en el campo (tiene que entrar de nuevo) |
| `entra:A` | la carta tiene que entrar ahora (por su habilidad al entrar); el motor busca cómo |
| `sacrificio:3` | una criatura de valor 3 para sacrificar (el comandante sirve si quedó en el campo) |
| `comandante` | el comandante está en la mano o en la zona de mando |
| `comandante-sin-impuesto` | en la mano, o en la zona de mando sin impuesto |
| `elfo-listo` | una criatura de maná sin mareo |
| `elfo` | una criatura de maná, aunque esté mareada |
| `pagar-con-food-chain:A` | la primera vez A se paga exiliando otra criatura con Food Chain |

## Formas de ganar

Cada `[linea]` puede decir qué deja cuando está armada, con `da:` (separado por comas):
`fichas-prisa`, `mana-infinito`, `mana-criaturas` (como Food Chain), `mana-incoloro`, `robar-criaturas`. Puedes
inventar otras palabras: solo tienen que coincidir con las de `necesita:`.

```
[ganar] Minsc & Boo (sin combate)
resumen: 3 de daño por vuelta sacrificando a Rocco.
necesita: mana-infinito                 # todo lo que pide tiene que estar en el "da:" de la línea
en-mano-o-campo: Minsc & Boo, Timeless Heroes   # tiene que estar en tu mano o en el campo
en-campo: ...                           # tiene que estar ya en el campo
cartas: Felidar Guardian                # a tu alcance: mano, campo, biblioteca o zona de mando
paso: ...
nota: ...
```

Cuando una línea abierta tiene todas sus piezas en el campo y no pide maná, el botón se pone dorado ("¡Combo!") y al
tocarlo ves primero las formas de ganar que te quedan.

## Añadidos (diciembre 2026, 2)

- Cabecera `turno-extra: Final Fortune = RR; Chance for Glory = 1RW`: si una línea solo se abre en tu próximo turno y
  tienes uno de esos en la mano con maná para lanzarlo, el entrenador te dice que la puedes hacer ya en el turno extra.
- Tutor `desde: cementerio` (o `biblioteca, cementerio`): de dónde saca la carta. Karmic Guide devuelve criaturas del
  cementerio; Finale of Devastation busca en los dos sitios. Sin `desde`, solo biblioteca.
- Requisitos de línea `en-cementerio:Carta` y `en-campo-o-cementerio:Carta`.
- Requisito `gana-con:A + B|C + D|E`: la línea deja maná pero para ganar hay que buscar más cartas. Se abre solo si alguna combinación (cartas unidas con `+`) sigue en la mano, la biblioteca, el campo o la zona de mando.
- Requisito `relanzar-comandante: X`: la ruta deja al comandante en el campo y Food Chain; se exilia al comandante (y lo
  que dejó la ruta, como Pia) y se relanza desde la zona de mando con ese X, impuesto incluido.
- Para sacrificar (Eldritch Evolution, Pod, Vivien) ahora también sirven criaturas de la mano que no sean piezas y el
  comandante lanzado con X=0.
- Cabecera `copia: Kiki-Jiki, Mirror Breaker = 0; The Jolly Balloon Man = 1 legendarias`: si un tutor que busca al entrar
  (Imperial Recruiter, Formidable Speaker, Ranger-Captain, Pia) ya está en el campo, esa carta hace una copia que vuelve a
  buscar (el número es lo que cuesta; `legendarias` si también copia legendarias).
- `mano: cradle-1` (Crop Rotation): trae Gaea's Cradle de la biblioteca; da una G por criatura, menos el coste.
- `[mana]` con `endereza: N` (Formidable Speaker): si está lista, paga N y endereza el permanente que más maná da; se
  cuenta lo que da de más.
- `reinicio:` también vale en tutores que buscan al entrar (Formidable Speaker con Wirewood Symbiote): si ya está en el
  campo, se devuelve a la mano y se vuelve a lanzar.
- `[mana]` con `un-color: si` (Lion's Eye Diamond): todo lo que da sale de un mismo color.
- `[mana]` con `gratis: si`: se usa sin pagar su coste aunque tenga valor de maná (Simian y Elvish Spirit Guide).
- `[mana]` con `no-endereza: si`: no se endereza en tu paso de enderezar (Grim Monolith, Mana Vault). Si está girada, el entrenador no cuenta su maná para el próximo turno.
- `[mana]` con `sacrifica: Forest`: para dar maná pide sacrificar un permanente de ese tipo (Orcish Lumberjack). Si no tienes uno en el campo, no cuenta su maná, y Village Bell-Ringer no lo repite.
- `mano: pacto-esg` (Summoner's Pact): busca Elvish Spirit Guide y la exilias por una G.
