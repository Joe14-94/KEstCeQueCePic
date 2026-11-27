"""M2 : téléchargement des tuiles Terrarium z8 (terrain d'Europe).

Source : AWS Open Data « Terrain Tiles » (ex-Mapzen), bucket public.
Encodage terrarium : altitude = (R*256^2 + G*256 + B) * 0.1 - 10000 m.
Sources primaires du jeu : SRTM (NASA) et GMTED2010 (USGS) — domaine public.

Couverture : lat 34-72 N, lon -31-45 E (belle et bien celle de la base sommets).
Reprise : une tuile déjà présente n'est pas retéléchargée.
"""
import concurrent.futures
import pathlib
import sys
import time
import urllib.request

ZOOM = 8
GRID = 1 << ZOOM  # 256 tuiles
LAT_MIN, LAT_MAX = 34.0, 72.0
LON_MIN, LON_MAX = -31.0, 45.0
URL = "https://s3.amazonaws.com/elevation-tiles-prod/terrarium/{z}/{x}/{y}.png"
OUT = pathlib.Path(r"C:\Users\Lui\KEstCeQueCePic\data-pipeline\raw\terrain_z8")
WORKERS = 6


def mercator_y(lat_deg):
    import math

    lat = math.radians(lat_deg)
    y = (1 - math.log(math.tan(lat) + 1 / math.cos(lat)) / math.pi) / 2
    return y * GRID


def tile_range():
    x_min = int((LON_MIN + 180) / 360 * GRID)
    x_max = int((LON_MAX + 180) / 360 * GRID)
    y_min = int(mercator_y(LAT_MAX))
    y_max = int(mercator_y(LAT_MIN))
    return x_min, x_max, y_min, y_max


def fetch(x, y):
    path = OUT / f"{x}_{y}.png"
    if path.exists() and path.stat().st_size > 100:
        return None  # déjà là (reprise)
    url = URL.format(z=ZOOM, x=x, y=y)
    for attempt in range(3):
        try:
            with urllib.request.urlopen(url, timeout=60) as resp:
                data = resp.read()
            if data[:4] == b"\x89PNG":
                path.write_bytes(data)
                return len(data)
            raise RuntimeError(f"pas un PNG ({len(data)} octets)")
        except Exception as exc:
            if attempt == 2:
                return f"ECHEC {x}_{y}: {exc!r}"
            time.sleep(2)
    return None


def main():
    OUT.mkdir(parents=True, exist_ok=True)
    x_min, x_max, y_min, y_max = tile_range()
    total = (x_max - x_min + 1) * (y_max - y_min + 1)
    print(f"z{ZOOM}: x {x_min}..{x_max}, y {y_min}..{y_max} -> {total} tuiles", flush=True)

    jobs = [(x, y) for y in range(y_min, y_max + 1) for x in range(x_min, x_max + 1)]
    done = 0
    failures = []
    with concurrent.futures.ThreadPoolExecutor(max_workers=WORKERS) as pool:
        for result in pool.map(lambda a: fetch(*a), jobs):
            done += 1
            if isinstance(result, str):
                failures.append(result)
            if done % 200 == 0:
                print(f"  {done}/{total}", flush=True)

    print(f"Termine : {done - len(failures)} tuiles OK, {len(failures)} echecs", flush=True)
    for f in failures[:20]:
        print("  ", f, flush=True)
    sys.exit(1 if failures else 0)


if __name__ == "__main__":
    main()
