"""Test de faisabilite Overpass : sommets nommes de Corse.

Objectif M1 : valider que l'API Overpass (OpenStreetMap) peut fournir
la base des sommets d'Europe. Ici : petit secteur (Corse).

Rotation sur plusieurs miroirs publics : les instances sont souvent
surchargees (502/504), le script essaie les unes apres les autres.
"""
import json
import time
import urllib.parse
import urllib.request

QUERY = "[out:json][timeout:120];node[natural=peak][name](41.3,8.5,43.2,9.7);out;"
ENDPOINTS = [
    "https://overpass.openstreetmap.fr/api/interpreter",
    "https://overpass.private.coffee/api/interpreter",
    "https://maps.mail.ru/osm/tools/overpass/api/interpreter",
    "https://overpass.kumi.systems/api/interpreter",
    "https://overpass-api.de/api/interpreter",
]
OUT = r"C:\Users\Lui\KEstCeQueCePic\data-pipeline\raw\peaks_corse.json"


def try_endpoint(endpoint):
    data = urllib.parse.urlencode({"data": QUERY}).encode()
    req = urllib.request.Request(
        endpoint,
        data=data,
        headers={
            "Accept": "application/json",
            "User-Agent": "KEstCeQueCePic-data-pipeline/0.1 (offline app data build)",
        },
    )
    with urllib.request.urlopen(req, timeout=120) as resp:
        payload = resp.read()
    parsed = json.loads(payload)
    return payload, parsed["elements"]


def main() -> None:
    last_err = None
    for endpoint in ENDPOINTS:
        try:
            print("Essai :", endpoint, flush=True)
            payload, elements = try_endpoint(endpoint)
            print("Endpoint OK :", endpoint)
            print("Sommets nommes en Corse :", len(elements))
            first = elements[0]
            print(
                "Exemple :",
                first["tags"].get("name"),
                "/",
                first["tags"].get("ele", "?"),
                "m /",
                first["lat"],
                first["lon"],
            )
            with open(OUT, "wb") as f:
                f.write(payload)
            return
        except Exception as exc:
            last_err = exc
            print("Echec :", endpoint, "->", repr(exc), flush=True)
            time.sleep(2)
    raise SystemExit(f"Tous les endpoints ont echoue : {last_err}")


if __name__ == "__main__":
    main()
