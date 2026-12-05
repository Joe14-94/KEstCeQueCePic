"""M1 : construction de la base SQLite embarquee depuis les tuiles Overpass.

Entree : data-pipeline/raw/europe_tiles/*.json
Sortie : data-pipeline/out/peaks_europe.db

Schema :
  peaks(id INTEGER PRIMARY KEY, name TEXT NOT NULL, lat REAL, lon REAL, ele INTEGER)
  index couvrant (lat, lon, ele) pour les requetes par boite englobante.

Donnees (c) les contributeurs OpenStreetMap, licence ODbL.
"""
import json
import pathlib
import re
import sqlite3
import unicodedata

RAW = pathlib.Path(r"C:\Users\Lui\KEstCeQueCePic\data-pipeline\raw\europe_tiles")
RAW_SADDLE = pathlib.Path(r"C:\Users\Lui\KEstCeQueCePic\data-pipeline\raw\europe_tiles_saddle")
OUT = pathlib.Path(r"C:\Users\Lui\KEstCeQueCePic\data-pipeline\out\peaks_europe.db")

ELE_RE = re.compile(r"\s*(-?\d+(?:[.,]\d+)?)")


def parse_ele(value):
    """'4808' -> 4808 ; '4 808 m' -> 4808 ; None/invalide -> None."""
    if value is None:
        return None
    match = ELE_RE.match(str(value))
    if not match:
        return None
    try:
        return int(float(match.group(1).replace(",", ".")))
    except ValueError:
        return None


def norm_name(name):
    """Minuscules + accents retires : recherche insensible a la casse/diacritiques."""
    nfd = unicodedata.normalize("NFD", name.lower().strip())
    return "".join(ch for ch in nfd if not unicodedata.combining(ch))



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


def main():
    files = sorted(RAW.glob("t_*.json")) + sorted(RAW_SADDLE.glob("t_*.json"))
    if not files:
        raise SystemExit(f"Aucune tuile trouvee dans {RAW} ni {RAW_SADDLE}")

    OUT.parent.mkdir(parents=True, exist_ok=True)
    if OUT.exists():
        OUT.unlink()

    con = sqlite3.connect(OUT)
    con.execute("PRAGMA page_size=4096")
    con.execute("PRAGMA journal_mode=OFF")
    con.executescript(
        """
        CREATE TABLE peaks(
            id INTEGER PRIMARY KEY,
            name TEXT NOT NULL,
            name_fr TEXT,
            name_norm TEXT NOT NULL,
            name_fr_norm TEXT,
            lat REAL NOT NULL,
            lon REAL NOT NULL,
            ele INTEGER,
            kind TEXT NOT NULL DEFAULT 'peak'   -- 'peak' (natural=peak) ou 'saddle' (natural=saddle)
        );
        CREATE INDEX idx_peaks_bbox ON peaks(lat, lon, ele);
        CREATE INDEX idx_peaks_name ON peaks(name_norm);
        CREATE INDEX idx_peaks_name_fr ON peaks(name_fr_norm);
        CREATE INDEX idx_peaks_kind ON peaks(kind);
        """
    )

    total = 0
    bad = []
    for i, path in enumerate(files, 1):
        try:
            with open(path, encoding="utf-8") as f:
                data = json.load(f)
        except (json.JSONDecodeError, UnicodeDecodeError, OSError):
            bad.append(path.name)
            continue
        problem = tile_problem(data)
        if problem:
            print(f"ERREUR tuile {path.name} : {problem}", flush=True)
            bad.append(path.name)
            continue
        rows = []
        for el in data.get("elements", []):
            tags = el.get("tags") or {}
            name = tags.get("name")
            if not name:
                continue
            # Nom francais quand OpenStreetMap le fournit (name:fr),
            # sinon None — l'affichage retombera sur le nom local.
            name_fr = tags.get("name:fr")
            if not name_fr:
                name_fr = None
            kind = "saddle" if path.parent.name.endswith("saddle") else "peak"
            rows.append(
                (
                    el["id"],
                    name,
                    name_fr,
                    norm_name(name),
                    norm_name(name_fr) if name_fr else None,
                    el["lat"],
                    el["lon"],
                    parse_ele(tags.get("ele")),
                    kind,
                )
            )
        con.executemany(
            "INSERT OR IGNORE INTO peaks(id, name, name_fr, name_norm, name_fr_norm, lat, lon, ele, kind) "
            "VALUES(?,?,?,?,?,?,?,?,?)",
            rows,
        )
        total += len(rows)
        if i % 25 == 0:
            print(f"  {i}/{len(files)} tuiles, {total} lignes", flush=True)

    con.commit()
    con.execute("PRAGMA user_version=2")  # schéma v2 : colonne kind (peak/saddle)
    con.execute("VACUUM")
    con.commit()

    count = con.execute("SELECT COUNT(*) FROM peaks").fetchone()[0]
    with_ele = con.execute("SELECT COUNT(*) FROM peaks WHERE ele IS NOT NULL").fetchone()[0]
    saddles = con.execute("SELECT COUNT(*) FROM peaks WHERE kind='saddle'").fetchone()[0]
    con.close()

    size_mb = OUT.stat().st_size / 1024 / 1024
    print(f"Base ecrite : {OUT}")
    print(f"  sommets+cols uniques : {count}")
    print(f"    dont cols (saddle) : {saddles}")
    print(f"  avec altitude   : {with_ele}")
    print(f"  taille          : {size_mb:.1f} Mo")

    if bad:
        print(f"ECHEC : {len(bad)} tuile(s) illisible(s) ou en erreur — version NON publiée :")
        for name in bad[:20]:
            print("   ", name)
        raise SystemExit(1)

    # Version embarquée : hash de la base -> asset peaks_version.txt,
    # pour que l'app recopie la base sur les installations existantes.
    import hashlib
    assets = pathlib.Path(r"C:\Users\Lui\KEstCeQueCePic\app\src\main\assets")
    assets.mkdir(parents=True, exist_ok=True)
    digest = hashlib.sha256(OUT.read_bytes()).hexdigest()[:16]
    import shutil
    shutil.copy(OUT, assets / "peaks_europe.db")  # version et base toujours appariées
    (assets / "peaks_version.txt").write_text(digest)
    print(f"  version embarquee : {digest}")
    if bad:
        print(f"  AVERTISSEMENT : {len(bad)} tuiles illisibles ignorees (relancer fetch) :")
        for name in bad[:10]:
            print("   ", name)


if __name__ == "__main__":
    main()
