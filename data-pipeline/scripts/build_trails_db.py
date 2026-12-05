"""M3 : construit la base des sentiers embarquée depuis les ways bruts.

Filtrage (sinon plusieurs Go) : on ne garde que les ways dont au moins un
nœud est à moins de NEAR_M (150 m) d'un repère nommé (sommet/col de peaks_europe.db).
Décimation des polylignes (~1 point / 40 m, max 250 points/way).
Encodage geom : deltas int32 en 1e-7 deg, encodés varint -> BLOB compact.

Sortie : data-pipeline/out/trails_europe.db (+ copie vers app/src/main/assets)
Schéma : trails(id PK, name, sac, lat_min, lat_max, lon_min, lon_max, geom BLOB)
         index spatiale sur (lat_min, lat_max, lon_min, lon_max)
"""
import json
import math
import pathlib
import sqlite3
import struct
import sys

TRAILS_RAW = pathlib.Path(r"C:\Users\Lui\KEstCeQueCePic\data-pipeline\raw\europe_tiles_trails")
PEAKS_DB = pathlib.Path(r"C:\Users\Lui\KEstCeQueCePic\app\src\main\assets\peaks_europe.db")
OUT = pathlib.Path(r"C:\Users\Lui\KEstCeQueCePic\data-pipeline\out\trails_europe.db")
ASSETS = pathlib.Path(r"C:\Users\Lui\KEstCeQueCePic\app\src\main\assets")

NEAR_M = 150.0          # un way est gardé si un nœud est à moins de 150 m d'un repère (200 m dépassait 120 Mo)
CELL_DEG = 0.02         # grille spatiale des repères (~2 km)
DECIMATE_M = 40.0       # un point gardé tous les ~40 m
MAX_POINTS = 250



def tile_problem(data):
    """Tuile Overpass inexploitable : erreur serveur ou miroir régional (sans
    date de base OSM). Ces tuiles « vides mais valides » ont créé les trous
    de données (Alpes orientales, sentiers de la Vanoise...)."""
    remark = data.get("remark") or ""
    if "runtime error" in remark or "timed out" in remark or "out of memory" in remark:
        return remark[:120]
    ts = str((data.get("osm3s") or {}).get("timestamp_osm_base", ""))
    if not (len(ts) > 10 and ts[4] == "-" and ts[10] == "T"):
        return f"base OSM non mondiale (timestamp_osm_base={ts!r})"
    return None


def load_peaks():
    con = sqlite3.connect(PEAKS_DB)
    rows = con.execute("SELECT lat, lon FROM peaks WHERE name IS NOT NULL").fetchall()
    con.close()
    return rows


def build_grid(peaks):
    grid = {}
    for lat, lon in peaks:
        key = (int(lat / CELL_DEG), int(lon / CELL_DEG))
        grid.setdefault(key, []).append((lat, lon))
    return grid


def near_peak(grid, lat, lon):
    """Vrai si un repère est à moins de NEAR_M."""
    ci = int(lat / CELL_DEG)
    cj = int(lon / CELL_DEG)
    # chercher dans la cellule et les 8 voisines (CELL_DEG*111km >> NEAR_M)
    best = 1e18
    for di in (-1, 0, 1):
        for dj in (-1, 0, 1):
            for plat, plon in grid.get((ci + di, cj + dj), ()):
                d = (plat - lat) * 111320.0
                e = (plon - lon) * 111320.0 * math.cos(math.radians(lat))
                dist2 = d * d + e * e
                if dist2 < best:
                    best = dist2
    return best <= NEAR_M * NEAR_M


def encode_geom(points):
    """points: [(lat, lon)] -> BLOB varint de deltas int32 (1e-7 deg)."""
    out = bytearray()
    prev = (0, 0)
    out += struct.pack("<i", len(points))
    for lat, lon in points:
        dlat = int(round(lat * 1e7)) - prev[0]
        dlon = int(round(lon * 1e7)) - prev[1]
        out += varint(dlat)
        out += varint(dlon)
        prev = (int(round(lat * 1e7)), int(round(lon * 1e7)))
    return bytes(out)


def varint(v):
    # zigzag + varint
    v = (v << 1) ^ (v >> 31)
    v &= 0xFFFFFFFF
    out = bytearray()
    while v > 0x7F:
        out.append((v & 0x7F) | 0x80)
        v >>= 7
    out.append(v)
    return bytes(out)


def decimate(points):
    if len(points) <= 2:
        return points
    out = [points[0]]
    acc = 0.0
    prev = points[0]
    for p in points[1:-1]:
        dlat = (p[0] - prev[0]) * 111320.0
        dlon = (p[1] - prev[1]) * 111320.0 * math.cos(math.radians(p[0]))
        acc += math.hypot(dlat, dlon)
        if acc >= DECIMATE_M:
            out.append(p)
            acc = 0.0
            if len(out) >= MAX_POINTS:
                break
        prev = p
    out.append(points[-1])
    return out


def main():
    print("chargement des repères...", flush=True)
    peaks = load_peaks()
    grid = build_grid(peaks)
    print(f"{len(peaks)} repères, grille {len(grid)} cellules", flush=True)

    OUT.parent.mkdir(parents=True, exist_ok=True)
    if OUT.exists():
        OUT.unlink()
    con = sqlite3.connect(OUT)
    con.executescript(
        """
        CREATE TABLE trails(
            id INTEGER PRIMARY KEY,
            name TEXT,
            sac TEXT,
            lat_min REAL, lat_max REAL, lon_min REAL, lon_max REAL,
            geom BLOB NOT NULL
        );
        CREATE INDEX idx_trails_bbox ON trails(lat_min, lat_max, lon_min, lon_max);
        """
    )

    files = sorted(TRAILS_RAW.glob("t_*.json"))
    print(f"{len(files)} tuiles de sentiers", flush=True)
    kept = 0
    total_ways = 0
    skipped_bad = 0
    bad_tiles = []
    for i, path in enumerate(files, 1):
        try:
            with open(path, encoding="utf-8") as f:
                data = json.load(f)
        except (json.JSONDecodeError, UnicodeDecodeError, OSError):
            skipped_bad += 1
            continue
        problem = tile_problem(data)
        if problem:
            # Réponse Overpass abandonnée ou régionale : refuser la construction
            # plutôt que d'embarquer un trou silencieux.
            print(f"ERREUR tuile {path.name} : {problem}", flush=True)
            bad_tiles.append(path.name)
            continue
        elements = data.get("elements", [])
        nodes = {}
        ways = []
        for el in elements:
            if el.get("type") == "node":
                nodes[el["id"]] = (el["lat"], el["lon"])
            elif el.get("type") == "way":
                ways.append(el)
        total_ways += len(ways)
        rows = []
        for w in ways:
            pts = [nodes[r] for r in w.get("nodes", []) if r in nodes]
            if len(pts) < 2:
                continue
            if not any(near_peak(grid, lat, lon) for lat, lon in pts):
                continue
            pts = decimate(pts)
            lats = [p[0] for p in pts]
            lons = [p[1] for p in pts]
            tags = w.get("tags") or {}
            rows.append(
                (
                    w["id"],
                    tags.get("name"),
                    tags.get("sac_scale"),
                    min(lats), max(lats), min(lons), max(lons),
                    encode_geom(pts),
                )
            )
        if rows:
            con.executemany(
                "INSERT OR IGNORE INTO trails(id,name,sac,lat_min,lat_max,lon_min,lon_max,geom) VALUES(?,?,?,?,?,?,?,?)",
                rows,
            )
            kept += len(rows)
        if i % 20 == 0:
            print(f"  {i}/{len(files)} tuiles, {total_ways} ways vus, {kept} gardés", flush=True)

    con.commit()
    con.execute("VACUUM")
    con.commit()
    n = con.execute("SELECT COUNT(*) FROM trails").fetchone()[0]
    con.close()

    size_mb = OUT.stat().st_size / 1e6
    print(f"Termine : {n} sentiers gardés / {total_ways} ways bruts ({skipped_bad} tuiles illisibles)")
    print(f"Taille base : {size_mb:.1f} Mo")

    if bad_tiles:
        print(f"{len(bad_tiles)} tuile(s) Overpass en erreur — base NON copiée dans l'APK.")
        print("Supprimer ces tuiles et relancer fetch_trails_europe.py :", ", ".join(bad_tiles))
        sys.exit(1)
    if skipped_bad:
        print(f"{skipped_bad} tuile(s) illisible(s) — base NON copiée dans l'APK.")
        sys.exit(1)

    if size_mb < 120:
        ASSETS.mkdir(parents=True, exist_ok=True)
        import shutil
        shutil.copy(OUT, ASSETS / "trails_europe.db")
        import hashlib
        digest = hashlib.sha256((ASSETS / "trails_europe.db").read_bytes()).hexdigest()[:16]
        (ASSETS / "trails_version.txt").write_text(digest)
        print(f"copié dans assets, version {digest}")
    else:
        print("TROP GROS pour l'APK — resserrer NEAR_M et relancer")
        sys.exit(2)


if __name__ == "__main__":
    main()
