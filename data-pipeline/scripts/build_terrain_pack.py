"""M2 : construit le pack terrain embarqué depuis les tuiles Terrarium z8.

Reprojection Mercator -> grille lat/lon de 15 arc-secondes (~460 m/pixel),
tuiles de 2 degres x 2 degres (480 x 480 pixels), altitude uint16
little-endian en metres, ligne 0 = bord NORD.

Contrat avec l'app (data/TerrainSource.kt) : nommage terrain/t_N{lat}_{E|W}{lon}.bin,
valeurs clampées [0, 9000].

Sortie : data-pipeline/out/terrain/*.bin  (copie manuelle vers app/src/main/assets/)
"""
import math
import pathlib

import numpy as np
from PIL import Image

ZOOM = 8
GRID_PX = (1 << ZOOM) * 256  # 65536 pixels globaux
TILE_DEG = 2
TILE_PX = 480  # 15 arc-secondes
SRC = pathlib.Path(r"C:\Users\Lui\KEstCeQueCePic\data-pipeline\raw\terrain_z8")
OUT = pathlib.Path(r"C:\Users\Lui\KEstCeQueCePic\data-pipeline\out\terrain")
LAT_SW = range(34, 72, TILE_DEG)  # 34..70
LON_SW = range(-32, 46, TILE_DEG)  # -32..44

ELEV_SCALE = 0.1
ELEV_OFFSET = -10000.0
CLAMP_MAX = 9000


def mercator_py(lat_deg):
    lat = math.radians(lat_deg)
    y = (1 - math.log(math.tan(lat) + 1 / math.cos(lat)) / math.pi) / 2
    return y * GRID_PX


def load_src_block(x0, y0, x1, y1):
    """Assemble un bloc global (x0..x1, y0..y1) depuis les tuiles z8 en RAM.

    Le bloc commence a la FRONTIERE DE TUILE (tx0*256, ty0*256) — pas en
    (x0, y0) : les coordonnees locales de l'appelant doivent en tenir compte.
    Retourne (bloc, origine_x, origine_y).
    """
    tx0, tx1 = x0 // 256, x1 // 256
    ty0, ty1 = y0 // 256, y1 // 256
    cols = []
    for ty in range(ty0, ty1 + 1):
        row = []
        for tx in range(tx0, tx1 + 1):
            path = SRC / f"{tx}_{ty}.png"
            if path.exists() and path.stat().st_size > 100:
                img = np.asarray(Image.open(path).convert("RGB"), dtype=np.uint16)
            else:
                img = np.zeros((256, 256, 3), dtype=np.uint16)
            row.append(img)
        cols.append(np.concatenate(row, axis=1))
    block = np.concatenate(cols, axis=0)
    return block, tx0 * 256, ty0 * 256


def build_tile(sw_lat, sw_lon):
    # Grille sortie : ligne 0 = nord de la tuile.
    rows = np.arange(TILE_PX)
    cols = np.arange(TILE_PX)
    lats = sw_lat + TILE_DEG - (rows + 0.5) * TILE_DEG / TILE_PX
    lons = sw_lon + (cols + 0.5) * TILE_DEG / TILE_PX

    px = (lons + 180.0) / 360.0 * GRID_PX
    py = np.empty_like(lats)
    for i, lat in enumerate(lats):
        py[i] = mercator_py(lat)
    px = px.astype(np.int64).clip(0, GRID_PX - 1)
    py = py.astype(np.int64).clip(0, GRID_PX - 1)

    x0, x1 = int(px.min()), int(px.max()) + 1
    y0, y1 = int(py.min()), int(py.max()) + 1
    block, bx, by = load_src_block(x0, y0, x1, y1)

    # Decodage EMPIRIQUE du bucket (PNG RGB 8 bits) — valide sur points connus :
    #   Chamonix 1041 m, Sallanches 562 m, Mont Blanc 4616 m.
    #   altitude = (R*256 + G) - 32768   (B = fraction de metre, negligee).
    # NB : le decodage terrarium documente ((R*256^2+G*256+B)*0.1-10000) ne
    # correspond PAS a ce qui est servi sur ce bucket aujourd'hui.
    elev = block[:, :, 0].astype(np.float64) * 256.0 + block[:, :, 1].astype(np.float64) - 32768.0

    # Echantillonnage voisin le plus proche — coordonnees locales relatives
    # a l'ORIGINE DU BLOC (frontiere de tuile), pas a la fenetre demandee.
    local_y = np.clip(py - by, 0, elev.shape[0] - 1)
    local_x = np.clip(px - bx, 0, elev.shape[1] - 1)
    samples = elev[local_y[:, None], local_x[None, :]]

    out = np.clip(samples, 0, CLAMP_MAX).astype("<u2")
    return out


def tile_name(sw_lat, sw_lon):
    hemi = "W" if sw_lon < 0 else "E"
    return f"t_N{sw_lat}_{hemi}{abs(sw_lon):03d}.bin"


def main():
    OUT.mkdir(parents=True, exist_ok=True)
    total = 0
    count = 0
    for sw_lat in LAT_SW:
        for sw_lon in LON_SW:
            arr = build_tile(sw_lat, sw_lon)
            path = OUT / tile_name(sw_lat, sw_lon)
            arr.tofile(path)
            total += arr.nbytes
            count += 1
            if count % 40 == 0:
                print(f"  {count} tuiles, {total / 1e6:.0f} Mo", flush=True)
    print(f"Termine : {count} tuiles, {total / 1e6:.1f} Mo bruts", flush=True)

    # Auto-controle : altitude a Chamonix (45.9231, 6.8702) ~ 1035 m
    lat, lon = 45.9231, 6.8702
    sw_lat = int(lat // TILE_DEG) * TILE_DEG
    sw_lon = int(lon // TILE_DEG) * TILE_DEG
    arr = np.fromfile(OUT / tile_name(sw_lat, sw_lon), dtype="<u2").reshape(TILE_PX, TILE_PX)
    col = int((lon - sw_lon) / TILE_DEG * TILE_PX)
    row = int((sw_lat + TILE_DEG - lat) / TILE_DEG * TILE_PX)
    print(f"Controle Chamonix : {arr[row, col]} m attendu ~900-1200", flush=True)


if __name__ == "__main__":
    main()
