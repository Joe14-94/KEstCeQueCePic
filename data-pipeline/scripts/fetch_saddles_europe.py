"""M1b : téléchargement de tous les cols nommes d'Europe via Overpass.

Même découpage/reprise que fetch_peaks_europe.py, requête natural=saddle.
Sortie : data-pipeline/raw/europe_tiles_saddle/*.json
"""
import json
import pathlib
import queue
import threading
import time
import urllib.parse
import urllib.request

EUROPE = (34.0, -31.0, 72.0, 45.0)
TILE = (3.0, 6.0)
MAX_DEPTH = 2
SLEEP_BETWEEN = 1.0
CLIENT_TIMEOUT = 90
SERVER_TIMEOUT = 90
RETRIES_BEFORE_SPLIT = 2
WORKERS = 2

ENDPOINTS = [
    "https://maps.mail.ru/osm/tools/overpass/api/interpreter",
    "https://overpass.kumi.systems/api/interpreter",
    "https://overpass-api.de/api/interpreter",
    "https://overpass.osm.jp/api/interpreter",
    "https://overpass.osm.ch/api/interpreter",
    "https://overpass.private.coffee/api/interpreter",
    "https://overpass.openstreetmap.fr/api/interpreter",
]

RAW = pathlib.Path(r"C:\Users\Lui\KEstCeQueCePic\data-pipeline\raw\europe_tiles_saddle")
RAW.mkdir(parents=True, exist_ok=True)

_lock = threading.Lock()
_stats = {"ok": 0, "cols": 0, "failed": []}
_print_lock = threading.Lock()


def log(msg):
    with _print_lock:
        print(msg, flush=True)


def tile_path(bbox, depth):
    s, w, n, e = bbox
    tag = "" if depth == 0 else f"_d{depth}"
    return RAW / f"t_{s:.1f}_{w:.1f}_{n:.1f}_{e:.1f}{tag}.json"


def subdivide(bbox):
    s, w, n, e = bbox
    mid_lat = (s + n) / 2
    mid_lon = (w + e) / 2
    return [
        (s, w, mid_lat, mid_lon),
        (s, mid_lon, mid_lat, e),
        (mid_lat, w, n, mid_lon),
        (mid_lat, mid_lon, n, e),
    ]


def fetch_tile(bbox, rotation):
    s, w, n, e = bbox
    query = (
        f"[out:json][timeout:{SERVER_TIMEOUT}];"
        f"node[natural=saddle][name]({s},{w},{n},{e});out;"
    )
    data = urllib.parse.urlencode({"data": query}).encode()
    last_err = None
    for i in range(len(ENDPOINTS)):
        endpoint = ENDPOINTS[(rotation + i) % len(ENDPOINTS)]
        req = urllib.request.Request(
            endpoint,
            data=data,
            headers={
                "Accept": "application/json",
                "User-Agent": "KEstCeQueCePic-data-pipeline/0.1 (offline app data build)",
            },
        )
        try:
            with urllib.request.urlopen(req, timeout=CLIENT_TIMEOUT) as resp:
                payload = resp.read()
            elements = json.loads(payload).get("elements", [])
            return payload, len(elements)
        except Exception as exc:
            last_err = exc
            log(f"    echec {endpoint} -> {exc!r}")
            time.sleep(1)
    raise RuntimeError(f"tous les miroirs ont echoue: {last_err!r}")


def process(bbox, depth, rotation, prefix):
    path = tile_path(bbox, depth)
    if path.exists():
        return
    if path.with_suffix(".split").exists():
        for sub in subdivide(bbox):
            process(sub, depth + 1, rotation, prefix)
            time.sleep(SLEEP_BETWEEN)
        return
    log(f"{prefix} {bbox}")
    payload = None
    for attempt in range(1 + RETRIES_BEFORE_SPLIT):
        try:
            payload, count = fetch_tile(bbox, rotation)
            break
        except RuntimeError as exc:
            if attempt >= RETRIES_BEFORE_SPLIT:
                log(f"    ECHEC -> subdivision ({exc})")
                if depth >= MAX_DEPTH:
                    path.with_suffix(".failed").touch()
                    with _lock:
                        _stats["failed"].append(str(path))
                    return
                path.with_suffix(".split").touch()
                for sub in subdivide(bbox):
                    process(sub, depth + 1, rotation, prefix)
                    time.sleep(SLEEP_BETWEEN)
                return
            log("    creux reseau, nouvel essai dans 15 s...")
            time.sleep(15)
    if payload is None:
        return
    with open(path, "wb") as f:
        f.write(payload)
    with _lock:
        _stats["ok"] += 1
        _stats["cols"] += count
        total = _stats["cols"]
    log(f"    ok : {count} cols (total {total})")


def worker(rotation, tile_queue, total, name):
    while True:
        try:
            i, bbox = tile_queue.get_nowait()
        except queue.Empty:
            return
        process(bbox, 0, rotation, f"[{i}/{total}] w{name}")
        time.sleep(SLEEP_BETWEEN)


def main():
    s0, w0, n0, e0 = EUROPE
    bboxes = []
    lat = s0
    while lat < n0 - 1e-9:
        lat2 = min(lat + TILE[0], n0)
        lon = w0
        while lon < e0 - 1e-9:
            lon2 = min(lon + TILE[1], e0)
            bboxes.append((lat, lon, lat2, lon2))
            lon = lon2
        lat = lat2

    total = len(bboxes)
    tile_queue = queue.Queue()
    for i, bbox in enumerate(bboxes, 1):
        tile_queue.put((i, bbox))
    log(f"{total} tuiles de COLS pour l'Europe — {WORKERS} travailleurs")

    threads = []
    for w in range(WORKERS):
        t = threading.Thread(target=worker, args=(w, tile_queue, total, w + 1), daemon=True)
        t.start()
        threads.append(t)
        time.sleep(2)
    for t in threads:
        t.join()
    log(f"Termine : {_stats['ok']} tuiles OK, {_stats['cols']} cols.")
    if _stats["failed"]:
        log(f"{len(_stats['failed'])} echecs")


if __name__ == "__main__":
    main()
