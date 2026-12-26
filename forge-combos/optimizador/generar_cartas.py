"""Genera cartas.tsv (datos de Scryfall) para el optimizador: tu mazo + todas las cartas de las listas de torneo.
Uso: python3 generar_cartas.py decklist.txt listas-edhtop16.json > cartas.tsv"""
import json, re, sys, time, urllib.request

def nombres_mazo(path):
    out = []
    for l in open(path, encoding='utf-8'):
        m = re.match(r'^\s*(\d+)\s+(.+?)\s*(\(.*)?$', l)
        if m: out.append(m.group(2).strip())
    return out

mazo = nombres_mazo(sys.argv[1])
listas = json.load(open(sys.argv[2], encoding='utf-8'))['listas']
todas = list(dict.fromkeys(mazo + [n for v in listas.values() for n in v]))
datos = {}
for i in range(0, len(todas), 70):
    lote = [{'name': n.split(' // ')[0]} for n in todas[i:i + 70]]
    req = urllib.request.Request('https://api.scryfall.com/cards/collection', data=json.dumps({'identifiers': lote}).encode(),
                                 headers={'Content-Type': 'application/json', 'User-Agent': 'combos-optimizador/1.0', 'Accept': 'application/json'})
    r = json.load(urllib.request.urlopen(req, timeout=60))
    for c in r['data']:
        datos[c['name']] = c
        datos[c['name'].split(' // ')[0]] = c
    for nf in r.get('not_found', []): print('# no encontrada:', nf, file=sys.stderr)
    time.sleep(0.2)

print('nombre\tpips\tvm\tfuerza\ttipos\tcolores_mana\tlegendaria\ttexto')
for n in todas:
    c = datos.get(n) or datos.get(n.split(' // ')[0])
    if c is None: continue
    cara = c['card_faces'][0] if 'card_faces' in c and 'mana_cost' not in c else c
    coste = cara.get('mana_cost', c.get('mana_cost', '')) or ''
    pips = ''.join(s for s in re.findall(r'\{([WUBRG])\}', coste))
    tipo = cara.get('type_line', c.get('type_line', ''))
    tipos = ','.join(t for t in ['Creature', 'Artifact', 'Enchantment', 'Land', 'Planeswalker', 'Instant', 'Sorcery'] if t in tipo.split('//')[0])
    try: fuerza = int(cara.get('power', c.get('power', '0')))
    except ValueError: fuerza = 0
    prod = ''.join(c.get('produced_mana', []))
    texto = (cara.get('oracle_text', c.get('oracle_text', '')) or '').replace('\n', ' | ').replace('\t', ' ')
    verde = 'G' in c.get('colors', cara.get('colors', []))
    roja = 'R' in c.get('colors', cara.get('colors', []))
    leg = 'Legendary' in tipo.split('//')[0]
    nombre = n
    print('\t'.join([nombre, pips, str(int(c.get('cmc', 0))), str(fuerza), tipos + (',verde' if verde else '') + (',roja' if roja else ''),
                     prod, 'si' if leg else 'no', texto[:400]]))
