"""Writes the house collection: V9 migration (products) and backend/tryon-service/tools/designs.json (3D design of each
reference). tryon-service's seed (V2__seed_designs.sql) is regenerated from that file with its tools/seed_designs.py."""
import json, pathlib, re, unicodedata
ROOT = pathlib.Path(__file__).resolve().parents[3]
SAPH, MIN = 'Sapphire Crystal', 'Mineral Crystal'
STRAPS = {'black leather': ('leather', '#1b1a1a', 'Black Leather Strap'), 'brown leather': ('leather', '#5b351c', 'Brown Leather Strap'), 'tan leather': ('leather', '#a9713c', 'Tan Leather Strap'),
  'blue leather': ('leather', '#1d2c4d', 'Blue Leather Strap'), 'green leather': ('leather', '#24402f', 'Green Leather Strap'), 'red leather': ('leather', '#6d1c22', 'Red Leather Strap'),
  'black rubber': ('rubber', '#17181a', 'Black Rubber Strap'), 'blue rubber': ('rubber', '#16305e', 'Blue Rubber Strap'), 'orange rubber': ('rubber', '#c9581b', 'Orange Rubber Strap'), 'green rubber': ('rubber', '#2e4a36', 'Green Rubber Strap'), 'white rubber': ('rubber', '#e4e2dc', 'White Rubber Strap'),
  'green nato': ('nato', '#45503a', 'Green NATO Strap'), 'grey nato': ('nato', '#55585c', 'Grey NATO Strap'), 'sand nato': ('nato', '#a08a63', 'Sand NATO Strap'), 'navy nato': ('nato', '#1b2742', 'Navy NATO Strap'),
  'mesh': ('mesh', None, 'Milanese Mesh Bracelet'), 'steel': (None, None, 'Stainless Steel Bracelet'), 'five': (None, None, 'Five-link Steel Bracelet'), 'gold': (None, None, 'Gold-tone Bracelet'), 'ti': (None, None, 'Titanium Bracelet'), 'pvd': (None, None, 'Black Steel Bracelet')}
S, G, RG, T, B, K = 'Stainless Steel', 'Yellow Gold PVD Steel', 'Rose Gold PVD Steel', 'Titanium', 'Bronze', 'Black PVD Steel'
# family: code, brand id, category id, water, reserve, crystal, description, base design; rows: name, price, dial, mm, case, strap, movement, extra design
FAM = [
 ('AC', 4, 2, '50m', '42 hours', SAPH, 'A slim round dress watch made to slip under a shirt cuff.', dict(markers='thin', hands='thin', track=False), [
  ('Alba 38', 690, 'White', 38, S, 'black leather', 'AUTOMATIC', {}), ('Alba Noir 38', 690, 'Black', 38, S, 'black leather', 'AUTOMATIC', {}), ('Lucerna Moonphase', 1450, 'Blue', 40, S, 'blue leather', 'AUTOMATIC', dict(markers='roman', moon=True)),
  ('Aurora Rose 36', 890, 'Cream', 36, RG, 'brown leather', 'MANUAL', dict(markers='roman')), ('Serena Gold 34', 980, 'Champagne', 34, G, 'gold', 'QUARTZ', dict(links=5)), ('Vesper Salmon', 1190, 'Salmon', 39, S, 'brown leather', 'MANUAL', dict(subdials=[6], seconds=False)),
  ('Celeste Milano', 420, 'Silver', 38, S, 'mesh', 'QUARTZ', dict(date=3)), ('Diana Brillante 32', 2350, 'White', 32, RG, 'mesh', 'QUARTZ', dict(bezel='gems', markers='gems')), ('Nocturne Verde', 760, 'Green', 39, G, 'green leather', 'AUTOMATIC', dict(markers='baton', hands='baton')), ('Reserva Imperial', 3900, 'Blue', 40, RG, 'blue leather', 'MANUAL', dict(bezel='fluted', markers='roman', subdials=[6], seconds=False))]),
 ('AR', 4, 2, '30m', '38 hours', SAPH, 'A shaped dress watch with the geometry of the 1920s.', dict(shape='rect', width=.74, markers='roman', hands='thin', seconds=False), [
  ('Palacio Rectangular', 840, 'White', 34, S, 'black leather', 'QUARTZ', {}), ('Palacio Dorado', 990, 'Cream', 34, G, 'brown leather', 'QUARTZ', {}), ('Palacio Azul', 860, 'Blue', 34, S, 'blue leather', 'QUARTZ', dict(markers='baton')),
  ('Gatsby Rose', 1320, 'Black', 36, RG, 'black leather', 'MANUAL', dict(markers='thin')), ('Barril Classic', 1180, 'Silver', 38, S, 'brown leather', 'AUTOMATIC', dict(shape='tonneau', width=.8, markers='numerals')), ('Barril Nocturno', 1240, 'Black', 38, K, 'black leather', 'AUTOMATIC', dict(shape='tonneau', width=.8, markers='numerals')),
  ('Barril Carmesi', 1390, 'Red', 38, RG, 'red leather', 'AUTOMATIC', dict(shape='tonneau', width=.8)), ('Petite Ville 28', 640, 'Pink', 28, RG, 'mesh', 'QUARTZ', dict(markers='gems')), ('Deco Smeraldo', 1490, 'Green', 35, G, 'green leather', 'MANUAL', dict(markers='thin')), ('Coussin Heritage', 1150, 'Champagne', 37, G, 'tan leather', 'MANUAL', dict(shape='cushion', width=1, markers='numerals', hands='baton'))]),
 ('MD', 5, 3, '300m', '41 hours', SAPH, 'A diving watch with a unidirectional bezel and luminous markers.', dict(bezel='dive', markers='dots', hands='luminous', guards=True, date=3), [
  ('Arrecife 300', 780, 'Black', 42, S, 'steel', 'AUTOMATIC', {}), ('Arrecife Azul', 780, 'Blue', 42, S, 'blue rubber', 'AUTOMATIC', dict(bezelColor='#10264f')), ('Arrecife Naranja', 820, 'Orange', 44, S, 'orange rubber', 'AUTOMATIC', dict(bezelColor='#1c1c1f')),
  ('Abismo 1000', 1890, 'Black', 45, T, 'black rubber', 'AUTOMATIC', dict(hands='arrow', markers='arabic')), ('Coral Bronze', 1120, 'Green', 42, B, 'brown leather', 'AUTOMATIC', dict(bezelColor='#1d3b2c', lumeColor='#e8d9a8')), ('Laguna Turquesa', 640, 'Turquoise', 40, S, 'white rubber', 'AUTOMATIC', dict(bezelColor='#1f6f70')),
  ('Pacifico Negro PVD', 950, 'Black', 43, K, 'pvd', 'AUTOMATIC', dict(accent='#c8312f')), ('Marea Verde', 720, 'Green', 41, S, 'steel', 'AUTOMATIC', dict(bezelColor='#14402c', cyclops=True)), ('Bahia 36', 390, 'White', 36, S, 'white rubber', 'QUARTZ', dict(bezelColor='#16305e')), ('Profundo Vintage', 680, 'Cream', 39, S, 'sand nato', 'AUTOMATIC', dict(guards=False, lumeColor='#d9b978', date=None))]),
 ('MT', 5, 1, '100m', '70 hours', SAPH, 'A travel watch that follows a second time zone.', dict(bezel='gmt', markers='dots', hands='luminous', guards=True, date=3, gmtHand='#b3202c'), [
  ('Meridiano GMT', 1290, 'Black', 40, S, 'five', 'AUTOMATIC', dict(links=5)), ('Meridiano Oceano', 1290, 'Blue', 40, S, 'steel', 'AUTOMATIC', dict(bezelTop='#10264f', bezelBottom='#2f6fa5')), ('Meridiano Selva', 1340, 'Green', 40, S, 'green nato', 'AUTOMATIC', dict(bezelTop='#14402c', bezelBottom='#0f1012')),
  ('Meridiano Cafe', 1390, 'Brown', 40, RG, 'brown leather', 'AUTOMATIC', dict(bezelTop='#4a2c1b', bezelBottom='#1a1411', gmtHand='#d9997a')), ('Regata 42', 1150, 'White', 42, S, 'blue rubber', 'AUTOMATIC', dict(bezelTop='#10264f', bezelBottom='#8e1f2b')), ('Regata Titanio', 1680, 'Grey', 42, T, 'ti', 'AUTOMATIC', dict(bezelTop='#37393d', bezelBottom='#0f1012', gmtHand='#e0782f')),
  ('Boreal Explorer', 1080, 'White', 41, S, 'steel', 'AUTOMATIC', dict(bezel='dodecagon', gmtHand='#e0782f')), ('Austral Explorer', 1080, 'Black', 41, S, 'black rubber', 'AUTOMATIC', dict(bezel='dodecagon')), ('Equinoccio Gold', 2450, 'Black', 40, G, 'gold', 'AUTOMATIC', dict(bezelTop='#1a1411', bezelBottom='#1a1411', links=5)), ('Transatlantico PVD', 1420, 'Black', 43, K, 'black rubber', 'AUTOMATIC', dict(bezelTop='#222428', bezelBottom='#6d1420'))]),
 ('RC', 6, 4, '100m', '48 hours', SAPH, 'A racing chronograph with a tachymeter scale.', dict(bezel='tachymeter', subdials=[3,6,9], pushers=True, accent='#c8312f'), [
  ('Circuito Uno', 980, 'Black', 42, S, 'steel', 'AUTOMATIC', {}), ('Circuito Panda', 990, 'White', 41, S, 'black leather', 'AUTOMATIC', dict(subRing='#0b0c0f')), ('Circuito Azul', 990, 'Blue', 42, S, 'blue leather', 'AUTOMATIC', dict(subRing='#c9ccd1')),
  ('Pole Position', 1290, 'Red', 43, K, 'black rubber', 'AUTOMATIC', dict(accent='#f2f2f2')), ('Boxes Titanio', 1750, 'Grey', 43, T, 'ti', 'AUTOMATIC', dict(accent='#e0782f')), ('Gran Turismo Rose', 2850, 'Brown', 42, RG, 'brown leather', 'AUTOMATIC', dict(accent=None, bezelColor='#3a2317')),
  ('Cronometro 1965', 870, 'Cream', 39, S, 'tan leather', 'MANUAL', dict(bezel='smooth', subdials=[3,9], subFill='#2b2522', accent='#8e1f2b')), ('Curva Amarilla', 460, 'Yellow', 42, K, 'black rubber', 'QUARTZ', dict(subFill='#17181b')), ('Paddock Salmon', 1380, 'Salmon', 40, S, 'black leather', 'MANUAL', dict(bezel='smooth', subdials=[3,9])), ('Meta Dorada', 1990, 'Champagne', 41, G, 'gold', 'AUTOMATIC', dict(subRing='#0b0c0f', accent=None))]),
 ('RS', 6, 1, '100m', '60 hours', SAPH, 'A sports watch with an architectural case and an integrated bracelet.', dict(shape='octagon', bezel='octagon', integrated=True, date=3), [
  ('Octavia Azul', 1650, 'Blue', 41, S, 'steel', 'AUTOMATIC', {}), ('Octavia Negra', 1650, 'Black', 41, S, 'steel', 'AUTOMATIC', {}), ('Octavia Verde', 1690, 'Green', 41, S, 'steel', 'AUTOMATIC', {}), ('Octavia Rose', 3450, 'Brown', 41, RG, 'black rubber', 'AUTOMATIC', {}), ('Octavia Petite 33', 1350, 'Pink', 33, S, 'steel', 'QUARTZ', dict(markers='gems')),
  ('Octavia Stealth', 1980, 'Black', 42, K, 'pvd', 'AUTOMATIC', dict(accent='#c8312f')), ('Cuadrante 39', 1480, 'White', 39, S, 'black leather', 'AUTOMATIC', dict(shape=None, bezel='none', square=True, subdials=[3,9], pushers=True, integrated=False, date=6, accent='#c8312f')), ('Cuadrante Noir', 1520, 'Black', 39, K, 'black rubber', 'AUTOMATIC', dict(shape=None, bezel='none', square=True, subdials=[3,9], pushers=True, integrated=False, date=6, accent='#e0782f')), ('Cojin Deportivo', 890, 'Orange', 41, S, 'steel', 'AUTOMATIC', dict(shape='cushion', bezel='dive', integrated=False, markers='arabic')), ('Octavia Bicolor', 2250, 'Champagne', 39, S, 'five', 'AUTOMATIC', dict(links=5, twoTone='#d8a648'))]),
 ('CF', 7, 5, '100m', '80 hours', SAPH, 'A field and pilot watch with numerals that read at a glance.', dict(markers='numerals', hands='luminous', bezel='smooth'), [
  ('Explorador 38', 290, 'Black', 38, S, 'green nato', 'AUTOMATIC', {}), ('Explorador Arena', 290, 'Cream', 38, S, 'sand nato', 'AUTOMATIC', {}), ('Trinchera Verde', 340, 'Green', 40, K, 'green nato', 'AUTOMATIC', dict(lumeColor='#d9b978')), ('Piloto 43', 620, 'Black', 43, S, 'brown leather', 'AUTOMATIC', dict(hands='arrow')), ('Piloto Azul', 620, 'Blue', 43, S, 'tan leather', 'AUTOMATIC', dict(date=3)),
  ('Aviador Bronce', 890, 'Brown', 43, B, 'brown leather', 'MANUAL', dict(lumeColor='#e8d9a8', subdials=[6], seconds=False)), ('Expedicion Titanio', 1090, 'Grey', 41, T, 'black rubber', 'AUTOMATIC', dict(date=6)), ('Ferrocarril', 480, 'White', 40, S, 'black leather', 'MANUAL', dict(markers='numerals', hands='thin', accent='#c8312f')), ('Andes GMT', 940, 'Black', 41, S, 'grey nato', 'AUTOMATIC', dict(gmtHand='#e0782f', date=3)), ('Patagonia Crono', 780, 'Cream', 42, S, 'tan leather', 'QUARTZ', dict(subdials=[3,9], pushers=True, accent='#8e1f2b'))]),
 ('CM', 7, 6, '30m', None, MIN, 'A quiet, minimal watch for every day.', dict(markers='thin', hands='thin', track=False, seconds=False), [
  ('Norte 38', 120, 'White', 38, S, 'black leather', 'QUARTZ', {}), ('Norte Grafito', 130, 'Grey', 38, K, 'mesh', 'QUARTZ', {}), ('Norte Rose 34', 135, 'Pink', 34, RG, 'mesh', 'QUARTZ', {}), ('Silencio', 160, 'Black', 40, K, 'black leather', 'QUARTZ', dict(markers='none')), ('Bruma Azul', 150, 'Blue', 38, S, 'blue leather', 'QUARTZ', {}), ('Lienzo Violeta', 145, 'Purple', 36, RG, 'mesh', 'QUARTZ', {})]),
 ('CD', 7, 7, '50m', None, MIN, 'A digital watch with alarm and stopwatch.', dict(digital=True, shape='rect', width=.86), [
  ('Pixel 80', 75, 'Black', 35, S, 'steel', 'QUARTZ', {}), ('Pixel Oro', 90, 'Black', 35, G, 'gold', 'QUARTZ', {}), ('Pixel Stealth', 85, 'Black', 37, K, 'black rubber', 'QUARTZ', {}), ('Reto Azul', 70, 'Blue', 37, S, 'blue rubber', 'QUARTZ', {})]),
]
q = lambda v: 'NULL' if v is None else str(v) if isinstance(v, (int, float)) else "'" + v.replace("'", "''") + "'"
slug = lambda s: re.sub(r'[^a-z0-9]+', '-', unicodedata.normalize('NFD', s).encode('ascii', 'ignore').decode().lower()).strip('-')
rows, designs, n = [], {}, 12
for code, brand, cat, water, reserve, crystal, text, base, items in FAM:
    for i, (name, price, dial, mm, case, strap, move, extra) in enumerate(items, 1):
        n += 1
        ref = f'{code}-{i:02d}{mm}'
        kind, colour, label = STRAPS[strap]
        d = {**base, **extra}
        if kind: d['strap'] = kind
        if colour: d['strapColor'] = colour
        if 'twoTone' in d: d['twoTone'] = int(d['twoTone'][1:], 16)
        if strap == 'gold': label = 'Gold-tone Bracelet'
        designs[ref] = {k: v for k, v in d.items() if v is not None}
        s = slug(name)
        rows.append((f'a1b2c3d4-{n:04d}-4000-8000-{n:012d}', name, text, ref, brand, cat, price, 'USD', 3 + (n * 7) % 18, case, f'{mm}mm', move, water, crystal, dial, label,
            None if move == 'QUARTZ' else reserve, f'/images/products/3d/{s}-hero.webp', json.dumps([f'/images/products/3d/{s}-detail.webp', f'/images/products/3d/{s}-side.webp'])))
assert len(rows) == 80 and len({r[1] for r in rows}) == 80, len(rows)
sql = '''-- House collection: 80 watches designed for this store. Generated by tools/catalogue/generate.py
INSERT INTO categories (id, name, description, slug) VALUES
(5, 'Field', 'Field and pilot watches that read at a glance', 'field'),
(6, 'Minimalist', 'Quiet watches with only what is needed', 'minimalist'),
(7, 'Digital', 'Digital watches with alarm and stopwatch', 'digital');
SELECT setval('categories_id_seq', 7);

INSERT INTO brands (id, name, description, country, slug, story, image_url) VALUES
(4, 'Atelier Cronos', 'Dress watches of the house: slim, shaped and quietly detailed.', 'Switzerland', 'atelier-cronos', 'The dress collection designed by Cronos Geneve for this store.', '/images/products/3d/lucerna-moonphase-detail.webp'),
(5, 'Marina Cronos', 'Dive and travel watches of the house.', 'Switzerland', 'marina-cronos', 'The sea and travel collection designed by Cronos Geneve for this store.', '/images/products/3d/arrecife-azul-detail.webp'),
(6, 'Racing Cronos', 'Chronographs and sports watches of the house.', 'Switzerland', 'racing-cronos', 'The speed collection designed by Cronos Geneve for this store.', '/images/products/3d/circuito-panda-detail.webp'),
(7, 'Campo Cronos', 'Field, minimal and digital watches of the house.', 'Switzerland', 'campo-cronos', 'The everyday collection designed by Cronos Geneve for this store.', '/images/products/3d/piloto-azul-detail.webp');
SELECT setval('brands_id_seq', 7);

INSERT INTO products (id, name, description, reference_number, brand_id, category_id, price, currency, stock, case_material, case_diameter, movement_type, water_resistance, crystal_type, dial_color, strap_material, power_reserve, image_url, gallery_urls) VALUES
''' + ',\n'.join('(' + ', '.join(q(v) for v in r) + ')' for r in rows) + ';\n'
(ROOT / 'backend/catalog-service/src/main/resources/db/migration/V9__house_collection.sql').write_text(sql)

# Second batch: more Rolex and Patek Philippe. Prices are indicative; the 3D designs are illustrative and carry no logos.
O, WG, RGS, YG, RSS = 'Oystersteel', 'White Gold', 'Rose Gold', 'Yellow Gold', 'Oystersteel & Rose Gold'
DIVE = dict(bezel='dive', markers='dots', hands='luminous', guards=True)
R_, P_ = 1, 8
MORE = [ # ref, brand, category, name, price, dial, mm, case, strap label, strap kind/colour, movement, water, reserve, design, text
 ('124060', R_, 3, 'Rolex Submariner', 9100, 'Black', 41, O, 'Oyster Bracelet', None, 'AUTOMATIC', '300m', '70 hours', DIVE, 'The no-date version of the classic diving watch.'),
 ('126600', R_, 3, 'Rolex Sea-Dweller', 13250, 'Black', 43, O, 'Oyster Bracelet', None, 'AUTOMATIC', '1220m', '70 hours', {**DIVE, 'date': 3, 'cyclops': True, 'accent': None}, 'A professional diving watch for great depths.'),
 ('136660', R_, 3, 'Rolex Deepsea', 14650, 'Blue', 44, O, 'Oyster Bracelet', None, 'AUTOMATIC', '3900m', '70 hours', {**DIVE, 'date': 3}, 'A diving watch built for extreme pressure.'),
 ('124270', R_, 1, 'Rolex Explorer 36', 7250, 'Black', 36, O, 'Oyster Bracelet', None, 'AUTOMATIC', '100m', '70 hours', dict(markers='arabic', hands='luminous'), 'A sober exploration watch with luminous numerals.'),
 ('226570', R_, 1, 'Rolex Explorer II', 9650, 'White', 42, O, 'Oyster Bracelet', None, 'AUTOMATIC', '100m', '70 hours', dict(bezel='dodecagon', markers='dots', hands='luminous', date=3, cyclops=True, gmtHand='#e0782f', guards=True), 'A watch with a 24-hour hand for caves and polar days.'),
 ('126900', R_, 1, 'Rolex Air-King', 7450, 'Black', 40, O, 'Oyster Bracelet', None, 'AUTOMATIC', '100m', '70 hours', dict(markers='numerals', hands='luminous', guards=True, accent='#2f8a4e'), 'An aviation-inspired watch with bold numerals.'),
 ('126622', R_, 1, 'Rolex Yacht-Master 40', 12650, 'Grey', 40, O, 'Oyster Bracelet', None, 'AUTOMATIC', '100m', '70 hours', {**DIVE, 'date': 3, 'cyclops': True, 'bezelColor': '#8a8c90', 'accent': '#3f9cc0'}, 'A sailing watch with a raised bezel.'),
 ('228238', R_, 2, 'Rolex Day-Date 40', 39500, 'Champagne', 40, YG, 'President Bracelet', None, 'AUTOMATIC', '100m', '70 hours', dict(bezel='fluted', date=3, cyclops=True, links=5, markers='roman'), 'A gold dress watch that shows the day and the date.'),
 ('124300', R_, 2, 'Rolex Oyster Perpetual 41', 6500, 'Green', 41, O, 'Oyster Bracelet', None, 'AUTOMATIC', '100m', '70 hours', dict(), 'The essential automatic watch, with a smooth bezel.'),
 ('126711CHNR', R_, 1, 'Rolex GMT-Master II Rose', 16150, 'Black', 40, RSS, 'Oyster Bracelet', None, 'AUTOMATIC', '100m', '70 hours', {**DIVE, 'bezel': 'gmt', 'bezelTop': '#17120f', 'bezelBottom': '#4a2c1b', 'date': 3, 'cyclops': True, 'gmtHand': '#d9997a', 'twoTone': 0xd9997a}, 'A travel watch in steel and rose gold with a brown and black bezel.'),
 ('5811/1G', P_, 1, 'Patek Philippe Nautilus', 69800, 'Blue', 41, WG, 'White Gold Bracelet', None, 'AUTOMATIC', '30m', '45 hours', dict(shape='octagon', bezel='octagon', screws=False, integrated=True, date=3), 'A sports watch with a rounded octagonal bezel and integrated bracelet.'),
 ('5990/1A', P_, 4, 'Patek Philippe Nautilus Travel Time Chronograph', 68000, 'Blue', 40.5, S, 'Stainless Steel Bracelet', None, 'AUTOMATIC', '120m', '45 hours', dict(shape='octagon', bezel='octagon', screws=False, integrated=True, subdials=[6], pushers=True, seconds=False), 'A chronograph with a second time zone in an octagonal case.'),
 ('7118/1A', P_, 2, 'Patek Philippe Nautilus 35', 33400, 'Silver', 35, S, 'Stainless Steel Bracelet', None, 'AUTOMATIC', '60m', '45 hours', dict(shape='octagon', bezel='octagon', screws=False, integrated=True, date=3), 'The smaller version of the octagonal sports watch.'),
 ('5167A', P_, 1, 'Patek Philippe Aquanaut', 25800, 'Black', 40, S, 'Black Rubber Strap', ('rubber', '#17181a'), 'AUTOMATIC', '120m', '45 hours', dict(shape='octagon', bezel='octagon', screws=False, markers='arabic', hands='luminous', date=3), 'A contemporary sports watch on a composite strap.'),
 ('5227G', P_, 2, 'Patek Philippe Calatrava Date', 44500, 'Cream', 39, WG, 'Black Leather Strap', ('leather', '#1b1a1a'), 'AUTOMATIC', '30m', '45 hours', dict(date=3, markers='baton', track=False), 'The classic round dress watch, with date.'),
 ('6119R', P_, 2, 'Patek Philippe Calatrava Clous de Paris', 35200, 'Silver', 39, RGS, 'Brown Leather Strap', ('leather', '#4a2c1b'), 'MANUAL', '30m', '65 hours', dict(bezel='fluted', subdials=[6], seconds=False, track=False), 'A manual dress watch with a textured bezel.'),
 ('5524G', P_, 2, 'Patek Philippe Calatrava Pilot Travel Time', 58000, 'Blue', 42, WG, 'Tan Leather Strap', ('leather', '#a9713c'), 'AUTOMATIC', '60m', '45 hours', dict(markers='numerals', hands='luminous', subdials=[6], seconds=False), 'A pilot watch with a second time zone.'),
 ('5172G', P_, 4, 'Patek Philippe Chronograph', 81000, 'Blue', 41, WG, 'Blue Leather Strap', ('leather', '#1d2c4d'), 'MANUAL', '30m', '65 hours', dict(subdials=[3, 9], pushers=True, markers='numerals'), 'A hand-wound chronograph with a vintage character.'),
 ('5205G', P_, 2, 'Patek Philippe Annual Calendar', 58500, 'Blue', 40, WG, 'Black Leather Strap', ('leather', '#1b1a1a'), 'AUTOMATIC', '30m', '45 hours', dict(moon=True, track=False), 'A complication that needs one correction a year, with moon phases.'),
 ('5738R', P_, 2, 'Patek Philippe Golden Ellipse', 38500, 'Black', 34.5, RGS, 'Black Leather Strap', ('leather', '#1b1a1a'), 'AUTOMATIC', '30m', '48 hours', dict(shape='cushion', markers='thin', hands='thin', seconds=False, track=False), 'An extra-thin watch with an elliptical case.'),
]
more = []
for ref, brand, cat, name, price, dial, mm, case, label, strap, move, water, reserve, d, text in MORE:
    n += 1
    if strap: d = {**d, 'strap': strap[0], 'strapColor': strap[1]}
    designs[ref] = {k: v for k, v in d.items() if v is not None}
    s = slug(name)
    more.append((f'a1b2c3d4-{n:04d}-4000-8000-{n:012d}', name, text, ref, brand, cat, price, 'USD', 1 + n % 5, case, f'{mm}mm', move, water, SAPH, dial, label, reserve,
        f'/images/products/3d/{s}-hero.webp', json.dumps([f'/images/products/3d/{s}-detail.webp', f'/images/products/3d/{s}-side.webp'])))
sql = """-- More Rolex watches and the Patek Philippe maison (indicative prices). Generated by tools/catalogue/generate.py
INSERT INTO brands (id, name, description, country, slug, story, image_url) VALUES
(8, 'Patek Philippe', 'Independent Geneva watchmaking since 1839.', 'Switzerland', 'patek-philippe', 'Founded in Geneva in 1839, Patek Philippe is known for its Calatrava dress watches, its complications and the Nautilus of 1976.', '/images/products/3d/patek-philippe-calatrava-date-detail.webp');
SELECT setval('brands_id_seq', 8);

INSERT INTO products (id, name, description, reference_number, brand_id, category_id, price, currency, stock, case_material, case_diameter, movement_type, water_resistance, crystal_type, dial_color, strap_material, power_reserve, image_url, gallery_urls) VALUES
""" + ',\n'.join('(' + ', '.join(q(v) for v in r) + ')' for r in more) + ';\n'
(ROOT / 'backend/catalog-service/src/main/resources/db/migration/V10__more_rolex_and_patek.sql').write_text(sql)
# Third batch: nine more maisons. Prices and references are indicative; the 3D designs are illustrative and carry no logos.
AP, CA, TU, BR, IWC, JLC, GS, PA, TI, OM = 9, 10, 11, 12, 13, 14, 15, 16, 17, 2
RUB, BLUE_RUB = ('rubber', '#17181a'), ('rubber', '#16305e')
BLK, BRN, BLU = ('leather', '#1b1a1a'), ('leather', '#5b351c'), ('leather', '#1d2c4d')
OCTA = dict(shape='octagon', bezel='octagon', integrated=True)
MAISONS = [ # ref, brand, category, name, price, dial, mm, case, strap label, strap kind/colour, movement, water, reserve, design, text
 ('15510ST', AP, 1, 'Audemars Piguet Royal Oak Selfwinding', 29900, 'Blue', 41, S, 'Stainless Steel Bracelet', None, 'AUTOMATIC', '50m', '70 hours', {**OCTA, 'date': 3}, 'An octagonal sports watch with eight visible screws and an integrated bracelet.'),
 ('26420SO', AP, 4, 'Audemars Piguet Royal Oak Offshore Chronograph', 38000, 'Black', 43, S, 'Black Rubber Strap', RUB, 'AUTOMATIC', '100m', '70 hours', dict(shape='octagon', bezel='octagon', subdials=[3, 9], pushers=True, date=6), 'A bold octagonal chronograph on a rubber strap.'),
 ('15210BC', AP, 2, 'Audemars Piguet Code 11.59 Selfwinding', 31800, 'Blue', 41, WG, 'Blue Leather Strap', BLU, 'AUTOMATIC', '30m', '70 hours', dict(hands='thin', date=3), 'A round watch with an octagonal middle case and a double-curved crystal.'),
 ('WSTA0041', CA, 2, 'Cartier Tank Must', 3250, 'Silver', 34, S, 'Black Leather Strap', BLK, 'QUARTZ', '30m', None, dict(shape='rect', width=.74, markers='roman', hands='thin', seconds=False), 'The rectangular watch of 1917, with Roman numerals.'),
 ('WSSA0018', CA, 1, 'Cartier Santos de Cartier', 7750, 'Silver', 40, S, 'Stainless Steel Bracelet', None, 'AUTOMATIC', '100m', '42 hours', dict(square=True, bezel='none', markers='roman', hands='thin'), 'A square watch with a screwed bezel, first made for an aviator in 1904.'),
 ('WSBB0040', CA, 2, 'Cartier Ballon Bleu', 6900, 'Silver', 40, S, 'Stainless Steel Bracelet', None, 'AUTOMATIC', '30m', '42 hours', dict(markers='roman', hands='thin', guards=True), 'A round case with the crown set inside a protective arch.'),
 ('M79030N-0001', TU, 3, 'Tudor Black Bay 58', 4150, 'Black', 39, S, 'Stainless Steel Bracelet', None, 'AUTOMATIC', '200m', '70 hours', dict(bezel='dive', markers='dots', hands='luminous', lumeColor='#d9b978'), 'A 39 mm diver inspired by the Tudor dive watches of the 1950s.'),
 ('M25407N-0001', TU, 3, 'Tudor Pelagos 39', 4900, 'Black', 39, T, 'Titanium Bracelet', None, 'AUTOMATIC', '200m', '70 hours', dict(bezel='dive', hands='luminous', bezelColor='#1b1c1f'), 'A light titanium diving watch with a ceramic bezel.'),
 ('M79830RB-0001', TU, 1, 'Tudor Black Bay GMT', 4800, 'Black', 41, S, 'Stainless Steel Bracelet', None, 'AUTOMATIC', '200m', '70 hours', dict(bezel='gmt', bezelTop='#6d1420', bezelBottom='#10264f', markers='dots', hands='luminous', gmtHand='#d9b978', date=3, lumeColor='#d9b978'), 'A travel watch with a burgundy and blue bezel for a second time zone.'),
 ('AB0138', BR, 4, 'Breitling Navitimer B01 Chronograph 43', 9400, 'Black', 43, S, 'Stainless Steel Bracelet', None, 'AUTOMATIC', '30m', '70 hours', dict(bezel='fluted', subdials=[3, 6, 9], subFill='#d5d6d8', pushers=True), 'A pilot chronograph with a circular slide rule, first made in 1952.'),
 ('A17375', BR, 3, 'Breitling Superocean Automatic 42', 4900, 'Blue', 42, S, 'Blue Rubber Strap', BLUE_RUB, 'AUTOMATIC', '300m', '38 hours', dict(bezel='dive', bezelColor='#10264f', hands='luminous', accent='#e0782f'), 'A diving watch with bold luminous markers and an orange seconds hand.'),
 ('AB0134', BR, 4, 'Breitling Chronomat B01 42', 8600, 'Black', 42, S, 'Stainless Steel Bracelet', None, 'AUTOMATIC', '200m', '70 hours', dict(bezel='dodecagon', subdials=[3, 6, 9], pushers=True, subRing='#c9ccd1'), 'A sports chronograph with a rider-tab bezel and a rouleaux bracelet.'),
 ('IW371605', IWC, 4, 'IWC Portugieser Chronograph', 8900, 'Silver', 41, S, 'Black Leather Strap', BLK, 'AUTOMATIC', '30m', '46 hours', dict(subdials=[12, 6], pushers=True, markers='numerals', hands='thin'), 'A chronograph with two vertical counters and slim Arabic numerals.'),
 ('IW328201', IWC, 5, "IWC Pilot's Watch Mark XX", 5200, 'Black', 40, S, 'Stainless Steel Bracelet', None, 'AUTOMATIC', '100m', '120 hours', dict(markers='numerals', hands='luminous', date=3, bezel='smooth'), 'A legible pilot watch with a five-day power reserve.'),
 ('IW329301', IWC, 5, "IWC Big Pilot's Watch 43", 11100, 'Black', 43, S, 'Black Rubber Strap', RUB, 'AUTOMATIC', '100m', '60 hours', dict(markers='numerals', hands='luminous', bezel='smooth'), 'A large pilot watch with a conical crown made to be used with gloves.'),
 ('Q3858520', JLC, 2, 'Jaeger-LeCoultre Reverso Classic Large Small Seconds', 9600, 'Silver', 40, S, 'Black Leather Strap', BLK, 'MANUAL', '30m', '42 hours', dict(shape='rect', width=.66, markers='thin', hands='baton', subdials=[6], seconds=False), 'A case that turns over, made in 1931 to protect the glass during polo matches.'),
 ('Q1368430', JLC, 2, 'Jaeger-LeCoultre Master Ultra Thin Moon', 12300, 'Silver', 39, S, 'Brown Leather Strap', BRN, 'AUTOMATIC', '50m', '70 hours', dict(moon=True, hands='thin', track=False), 'A thin dress watch with a moon-phase display.'),
 ('Q9068681', JLC, 1, 'Jaeger-LeCoultre Polaris Date', 10400, 'Blue', 42, S, 'Blue Rubber Strap', BLUE_RUB, 'AUTOMATIC', '200m', '70 hours', dict(markers='arabic', hands='luminous', date=3, bezel='smooth'), 'A sports watch with an inner rotating bezel and luminous numerals.'),
 ('SBGA211', GS, 2, 'Grand Seiko Snowflake', 6600, 'White', 41, T, 'Titanium Bracelet', None, 'AUTOMATIC', '100m', '72 hours', dict(date=3), 'A Spring Drive watch with a textured white dial that recalls fresh snow.'),
 ('SLGH005', GS, 2, 'Grand Seiko White Birch', 9800, 'White', 40, S, 'Stainless Steel Bracelet', None, 'AUTOMATIC', '100m', '80 hours', dict(date=3), 'A high-beat watch whose dial recalls the bark of white birch trees.'),
 ('SBGW231', GS, 2, 'Grand Seiko Heritage 37', 5300, 'Cream', 37.3, S, 'Black Leather Strap', BLK, 'MANUAL', '30m', '72 hours', {}, 'A hand-wound watch with sharp, polished markers and hands.'),
 ('PAM01312', PA, 1, 'Panerai Luminor Marina', 8800, 'Black', 44, S, 'Brown Leather Strap', BRN, 'AUTOMATIC', '300m', '72 hours', dict(shape='cushion', width=1, guards=True, markers='arabic', hands='luminous', date=3, subdials=[9], seconds=False), 'A cushion case with a lever that locks the crown, from the watches of Italian navy divers.'),
 ('PAM00973', PA, 3, 'Panerai Submersible', 11000, 'Black', 42, S, 'Black Rubber Strap', RUB, 'AUTOMATIC', '300m', '72 hours', dict(shape='cushion', width=1, guards=True, bezel='dive', markers='dots', hands='luminous', date=3), 'A professional diving watch in a cushion case with a rotating bezel.'),
 ('220.10.41.21.03.004', OM, 1, 'Omega Seamaster Aqua Terra 150M', 6700, 'Blue', 41, S, 'Stainless Steel Bracelet', None, 'AUTOMATIC', '150m', '60 hours', dict(date=6), 'An everyday sports watch whose dial recalls the deck of a yacht.'),
 ('T137.407.11.041.00', TI, 1, 'Tissot PRX Powermatic 80', 725, 'Blue', 40, S, 'Stainless Steel Bracelet', None, 'AUTOMATIC', '100m', '80 hours', dict(integrated=True, date=3), 'A 1970s-style watch with an integrated bracelet and an 80-hour power reserve.'),
]
BRANDS = [ # id, name, description, country, slug, story, image (slug of one of its watches)
 (AP, 'Audemars Piguet', 'Haute horlogerie from the Vallee de Joux since 1875.', 'Switzerland', 'audemars-piguet', 'Founded in Le Brassus in 1875, Audemars Piguet changed the sports watch in 1972 with the octagonal Royal Oak.', 'audemars-piguet-royal-oak-selfwinding'),
 (CA, 'Cartier', 'Parisian jeweller and watchmaker since 1847.', 'France', 'cartier', 'Founded in Paris in 1847, Cartier made one of the first wristwatches, the Santos, in 1904, and the Tank in 1917.', 'cartier-tank-must'),
 (TU, 'Tudor', 'Robust tool watches since 1926.', 'Switzerland', 'tudor', 'Tudor was founded by Hans Wilsdorf, the founder of Rolex, to make strong and accessible watches; the Black Bay recalls its divers of the 1950s.', 'tudor-black-bay-58'),
 (BR, 'Breitling', 'Instruments for aviation since 1884.', 'Switzerland', 'breitling', 'Founded in Saint-Imier in 1884 by Leon Breitling, the maison made the Navitimer for pilots in 1952.', 'breitling-navitimer-b01-chronograph-43'),
 (IWC, 'IWC Schaffhausen', 'Engineering watches from Schaffhausen since 1868.', 'Switzerland', 'iwc-schaffhausen', 'Founded in 1868 by the American Florentine Ariosto Jones on the Rhine in Schaffhausen, IWC is known for its pilot watches and the Portugieser.', 'iwc-portugieser-chronograph'),
 (JLC, 'Jaeger-LeCoultre', 'The watchmakers of the Vallee de Joux since 1833.', 'Switzerland', 'jaeger-lecoultre', 'Founded in Le Sentier in 1833, Jaeger-LeCoultre created the Reverso in 1931, a case that turns over to protect the glass.', 'jaeger-lecoultre-reverso-classic-large-small-seconds'),
 (GS, 'Grand Seiko', 'Japanese precision and finishing since 1960.', 'Japan', 'grand-seiko', 'Grand Seiko was born in 1960 to make the most accurate and legible watch in Japan; its dials recall the seasons and the landscapes of the country.', 'grand-seiko-snowflake'),
 (PA, 'Panerai', 'Florentine instruments for divers since 1860.', 'Italy', 'panerai', 'Founded in Florence in 1860, Panerai made luminous instruments and watches for the divers of the Italian navy.', 'panerai-luminor-marina'),
 (TI, 'Tissot', 'Swiss watches for everyone, from Le Locle, since 1853.', 'Switzerland', 'tissot', 'Founded in Le Locle in 1853, Tissot makes accessible Swiss watches; the PRX brings back a design of 1978.', 'tissot-prx-powermatic-80'),
]
third = []
for ref, brand, cat, name, price, dial, mm, case, label, strap, move, water, reserve, d, text in MAISONS:
    n += 1
    if strap: d = {**d, 'strap': strap[0], 'strapColor': strap[1]}
    designs[ref] = {k: v for k, v in d.items() if v is not None}
    s = slug(name)
    third.append((f'a1b2c3d4-{n:04d}-4000-8000-{n:012d}', name, text, ref, brand, cat, price, 'USD', 2 + n % 6, case, f'{mm}mm', move, water, SAPH, dial, label, reserve,
        f'/images/products/3d/{s}-hero.webp', json.dumps([f'/images/products/3d/{s}-detail.webp', f'/images/products/3d/{s}-side.webp'])))
assert len(third) == 25 and len({r[1] for r in third}) == 25 and len({r[3] for r in third}) == 25
sql = """-- Nine more maisons and an Omega Aqua Terra (indicative prices and references). Generated by tools/catalogue/generate.py
INSERT INTO brands (id, name, description, country, slug, story, image_url) VALUES
""" + ',\n'.join('(' + ', '.join(q(v) for v in (i, name, desc, country, bslug, story, f'/images/products/3d/{img}-detail.webp')) + ')' for i, name, desc, country, bslug, story, img in BRANDS) + """;
SELECT setval('brands_id_seq', 17);

INSERT INTO products (id, name, description, reference_number, brand_id, category_id, price, currency, stock, case_material, case_diameter, movement_type, water_resistance, crystal_type, dial_color, strap_material, power_reserve, image_url, gallery_urls) VALUES
""" + ',\n'.join('(' + ', '.join(q(v) for v in r) + ')' for r in third) + ';\n'
(ROOT / 'backend/catalog-service/src/main/resources/db/migration/V11__more_maisons.sql').write_text(sql)
# Input of tryon-service's seed: run backend/tryon-service/tools/seed_designs.py afterwards to rebuild V2__seed_designs.sql.
(ROOT / 'backend/tryon-service/tools/designs.json').write_text(json.dumps(designs, indent=1) + '\n')
# The newest batch, in the shape the render page reads (see the 'Imágenes' notes): one product per line.
print(json.dumps({'content': [dict(name=r[1], referenceNumber=r[3], dialColor=r[14], caseDiameter=r[10], caseMaterial=r[9], movementType=r[11], imageUrl=r[17]) for r in third]}))
