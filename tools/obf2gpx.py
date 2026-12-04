#!/usr/bin/env python3
"""obf2gpx — вытащить точки интереса (POI) из офлайн-карты OsmAnd (*.obf) в GPX.

Зачем: OsmAnd хранит POI внутри `.obf`, а Азимут читает GPX. Конвертация нужна
редко (раз-два на регион), поэтому это отдельный инструмент для компьютера, а не
функция приложения.

Использование:
    python tools/obf2gpx.py Russia_adygeya_asia.obf -o adygea-poi.gpx
    python tools/obf2gpx.py map.obf -o poi.gpx --bbox 43.5,38.5,45.5,41.5
    python tools/obf2gpx.py map.obf -o poi.gpx --categories water,food,sight
    python tools/obf2gpx.py map.obf -o poi.csv --csv

Формат OBF (проверено на файлах OsmAnd 4.x):
  * заголовок — protobuf: version(1), dateCreated(18);
  * далее части: [1 байт key, wire type = 6][4 байта длины big-endian][protobuf];
  * поля частей: 4 транспорт, 6 карта, 7 адреса, 8 POI, 9 роутинг;
  * в части POI: 1 имя, 2 границы, 3 таблицы категорий, 4 именной индекс,
    5 таблица подтипов (там имена тегов), 9 блоки данных с атомами;
  * координаты атома: плитка (zoom, x, y) блока + смещения dx/dy в единицах 24 зума.
"""
import argparse
import math
import struct
import sys

# --- чтение переменных/зигзаг-чисел -----------------------------------------


def read_varint(buf, i):
    result = 0
    shift = 0
    while True:
        b = buf[i]
        i += 1
        result |= (b & 0x7F) << shift
        if not (b & 0x80):
            return result, i
        shift += 7


def zigzag(value):
    return (value >> 1) ^ -(value & 1)


def fields(buf, start, end):
    """Итератор полей protobuf; wire type 6 — их собственная длина fixed32 BE."""
    i = start
    while i < end:
        key, i = read_varint(buf, i)
        num, wt = key >> 3, key & 7
        if wt == 0:
            value, i = read_varint(buf, i)
            yield num, 0, value
        elif wt == 6:
            length = struct.unpack(">I", buf[i:i + 4])[0]
            i += 4
            yield num, 6, buf[i:i + length]
            i += length
        elif wt == 2:
            length, i = read_varint(buf, i)
            yield num, 2, buf[i:i + length]
            i += length
        elif wt == 5:
            value = struct.unpack(">I", buf[i:i + 4])[0]
            i += 4
            yield num, 5, value
        elif wt == 1:
            value = struct.unpack(">Q", buf[i:i + 8])[0]
            i += 8
            yield num, 1, value
        else:
            return


# --- разбор файла ------------------------------------------------------------


def split_parts(data):
    """Заголовок + части файла -> список (field, bytes)."""
    i = 0
    # заголовок: version, dateCreated (обычные protobuf-поля)
    while i < len(data):
        key, j = read_varint(data, i)
        num, wt = key >> 3, key & 7
        if wt == 0:
            _, i = read_varint(data, j)
            if num in (1, 18, 32, 33):
                continue
            break
        if wt == 2:  # owner
            length, i = read_varint(data, j)
            i += length
            continue
        break
    parts = []
    while i + 5 <= len(data):
        key = data[i]
        num = key >> 3
        length = struct.unpack(">I", data[i + 1:i + 5])[0]
        i += 5
        parts.append((num, data[i:i + length]))
        i += length
    return parts


def parse_categories(poi):
    cats = []
    for num, wt, value in fields(poi, 0, len(poi)):
        if num == 3 and wt == 2:
            name, subs = None, []
            for n2, w2, v2 in fields(value, 0, len(value)):
                if n2 == 1 and w2 == 2:
                    name = v2.decode("utf-8", "replace")
                elif n2 == 3 and w2 == 2:
                    subs.append(v2.decode("utf-8", "replace"))
            cats.append((name, subs))
    return cats


def parse_subtypes(poi):
    subs = []
    for num, wt, value in fields(poi, 0, len(poi)):
        if num == 5 and wt == 2:
            for n2, w2, v2 in fields(value, 0, len(value)):
                if n2 == 4 and w2 == 2:
                    name, tag = None, None
                    for n3, w3, v3 in fields(v2, 0, len(v2)):
                        if n3 == 1 and w3 == 2:
                            name = v3.decode("utf-8", "replace")
                        elif n3 == 2 and w3 == 2:
                            tag = v3.decode("utf-8", "replace")
                    subs.append((name, tag))
    return subs


def category_name(cats, cid):
    cat_order = cid & 0x7F
    sub_order = cid >> 7
    if cat_order < len(cats):
        name, subs = cats[cat_order]
        if sub_order < len(subs):
            return f"{name}/{subs[sub_order]}"
        return name or str(cid)
    return str(cid)


# категория OSM -> категория Азимута (PoiTypes)
def to_azimut(full):
    cat, _, sub = full.partition("/")
    if cat in ("natural", "waterway"):
        if sub in ("waterfall",):
            return "sight"
        return "water"
    if cat == "tourism":
        if sub in ("alpine_hut", "wilderness_hut", "shelter", "guest_house", "hostel", "hotel"):
            return "shelter"
        if sub in ("camp_site", "caravan_site", "picnic_site"):
            return "camp"
        if sub in ("attraction", "viewpoint", "museum", "artwork", "archaeological_site"):
            return "sight"
        return "sight"
    if cat == "amenity":
        if sub in ("fuel", "charging_station"):
            return "fuel"
        if sub in ("pharmacy", "hospital", "clinic", "doctors", "dentist"):
            return "medical"
        if sub in ("cafe", "restaurant", "fast_food", "food_court", "pub", "bar", "biergarten"):
            return "food"
        if sub in ("parking", "bus_station", "taxi", "ferry_terminal"):
            return "transport"
        if sub in ("drinking_water", "water_point", "fountain"):
            return "water"
        if sub in ("shelter",):
            return "shelter"
        return "other"
    if cat == "shop":
        return "food"
    if cat in ("historic", "man_made"):
        return "sight"
    if cat == "highway" and sub in ("bus_stop", "rest_area", "services"):
        return "transport"
    if cat == "landuse" or cat == "leisure":
        return "sight"
    if cat == "emergency":
        return "medical"
    return "other"


def tile_to_lon(x31):
    return x31 / 2 ** 31 * 360.0 - 180.0


def tile_to_lat(y31):
    n = math.pi - 2 * math.pi * y31 / 2 ** 31
    return math.degrees(math.atan(math.sinh(n)))


def extract_pois(poi, bbox=None):
    cats = parse_categories(poi)
    subtypes = parse_subtypes(poi)
    name_tags = {i for i, (name, tag) in enumerate(subtypes) if (tag or name) == "name"}
    out = []
    for num, wt, block in fields(poi, 0, len(poi)):
        if num != 9 or wt != 6:
            continue
        zoom = px = py = 0
        for n2, w2, v2 in fields(block, 0, len(block)):
            if n2 == 1 and w2 == 0:
                zoom = v2
            elif n2 == 2 and w2 == 0:
                px = v2
            elif n2 == 3 and w2 == 0:
                py = v2
        if zoom == 0:
            continue
        for n2, w2, atom in fields(block, 0, len(block)):
            if n2 != 5 or w2 != 2:
                continue
            dx = dy = None
            cs, tc, tv = [], [], []
            elo = 0
            for n3, w3, v3 in fields(atom, 0, len(atom)):
                if n3 == 2 and w3 == 0:
                    dx = zigzag(v3)
                elif n3 == 3 and w3 == 0:
                    dy = zigzag(v3)
                elif n3 == 4 and w3 == 0:
                    cs.append(v3)
                elif n3 == 14 and w3 == 0:
                    tc.append(v3)
                elif n3 == 12 and w3 == 0:
                    elo = v3
                elif n3 == 15 and w3 == 2:
                    tv.append(v3.decode("utf-8", "replace"))
            if dx is None:
                continue
            name = None
            for pos, cid in enumerate(tc):
                if cid in name_tags and pos < len(tv):
                    name = tv[pos]
                    break
            if not name and tv:
                # Индексные id текстовых категорий в разных версиях расходятся,
                # поэтому первый текст — запасной вариант имени.
                name = tv[0]
            if not name:
                continue
            lon = tile_to_lon((px << (31 - zoom)) + (dx << 7))
            lat = tile_to_lat((py << (31 - zoom)) + (dy << 7))
            if bbox:
                lat_min, lon_min, lat_max, lon_max = bbox
                if not (lat_min <= lat <= lat_max and lon_min <= lon <= lon_max):
                    continue
            full = category_name(cats, cs[0]) if cs else "other"
            out.append(
                {
                    "name": name,
                    "lat": lat,
                    "lon": lon,
                    "category": full,
                    "azimut": to_azimut(full),
                    "elo": elo,
                }
            )
    return out


# --- запись ------------------------------------------------------------------


def xml_escape(text):
    return (
        text.replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace('"', "&quot;")
    )


def write_gpx(points, path, title):
    with open(path, "w", encoding="utf-8", newline="\n") as f:
        f.write('<?xml version="1.0" encoding="UTF-8"?>\n')
        f.write('<gpx version="1.1" creator="azimut obf2gpx" xmlns="http://www.topografix.com/GPX/1/1">\n')
        f.write(f"  <metadata><name>{xml_escape(title)}</name></metadata>\n")
        for p in points:
            f.write(f'  <wpt lat="{p["lat"]:.6f}" lon="{p["lon"]:.6f}">\n')
            f.write(f'    <name>{xml_escape(p["name"])}</name>\n')
            f.write(f'    <desc>{xml_escape(p["category"])}</desc>\n')
            f.write(f'    <type>{xml_escape(p["azimut"])}</type>\n')
            f.write(f'    <sym>{xml_escape(p["category"])}</sym>\n')
            f.write("  </wpt>\n")
        f.write("</gpx>\n")


def write_csv(points, path):
    import csv

    with open(path, "w", encoding="utf-8", newline="") as f:
        w = csv.writer(f)
        w.writerow(["lat", "lon", "name", "description", "category"])
        for p in points:
            w.writerow([f'{p["lat"]:.6f}', f'{p["lon"]:.6f}', p["name"], p["category"], p["azimut"]])


def main():
    ap = argparse.ArgumentParser(description="POI из карты OsmAnd (.obf) в GPX для Азимута")
    ap.add_argument("obf", help="файл .obf (например Russia_adygeya_asia.obf)")
    ap.add_argument("-o", "--out", default="azimut-poi.gpx", help="куда писать (по умолчанию azimut-poi.gpx)")
    ap.add_argument("--bbox", help="latMin,lonMin,latMax,lonMax — только эта область")
    ap.add_argument("--categories", help="оставить только категории Азимута: water,food,sight,...")
    ap.add_argument("--limit", type=int, default=0, help="ограничить число точек")
    ap.add_argument(
        "--top",
        type=int,
        default=0,
        help="по N самых заметных точек в каждой категории (рейтинг OBF), 0 = все",
    )
    ap.add_argument("--csv", action="store_true", help="писать CSV вместо GPX")
    args = ap.parse_args()

    data = open(args.obf, "rb").read()
    parts = split_parts(data)
    poi = None
    for num, payload in parts:
        if num == 8:
            poi = payload
    if poi is None:
        print("В файле нет POI-части — это, похоже, не карта OsmAnd", file=sys.stderr)
        return 2

    bbox = None
    if args.bbox:
        bbox = tuple(float(x) for x in args.bbox.split(","))
        if len(bbox) != 4:
            print("--bbox: нужно четыре числа latMin,lonMin,latMax,lonMax", file=sys.stderr)
            return 2

    points = extract_pois(poi, bbox)
    if args.categories:
        wanted = {c.strip() for c in args.categories.split(",") if c.strip()}
        points = [p for p in points if p["azimut"] in wanted]
    # дубликаты: одинаковое имя в пределах ~10 м
    seen = set()
    unique = []
    for p in points:
        key = (p["name"], round(p["lat"], 5), round(p["lon"], 5))
        if key in seen:
            continue
        seen.add(key)
        unique.append(p)
    points = unique
    if args.top > 0:
        # Самое ценное в первую очередь: у объектов OBF есть рейтинг заметности,
        # поэтому «топ-N в категории» даёт осмысленный набор вместо 60 тысяч точек.
        by_cat = {}
        for p in points:
            by_cat.setdefault(p["azimut"], []).append(p)
        picked = []
        for cat_points in by_cat.values():
            cat_points.sort(key=lambda p: p.get("elo", 0), reverse=True)
            picked.extend(cat_points[: args.top])
        points = picked
    if args.limit > 0:
        points = points[: args.limit]

    name = args.obf.replace("\\", "/").split("/")[-1].rsplit(".", 1)[0]
    if args.csv:
        write_csv(points, args.out)
    else:
        write_gpx(points, args.out, f"POI {name}")
    print(f"Точек: {len(points)} -> {args.out}")
    if points:
        cats = {}
        for p in points:
            cats[p["azimut"]] = cats.get(p["azimut"], 0) + 1
        print("По категориям Азимута:", ", ".join(f"{k}={v}" for k, v in sorted(cats.items())))
    return 0


if __name__ == "__main__":
    sys.exit(main())
