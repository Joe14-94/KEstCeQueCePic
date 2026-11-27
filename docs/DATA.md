# Plan de données — KEstCeQueCePic

Objectif : **tout embarquer dans l'APK** (modèle B), couverture Europe.

## M1 — Sommets d'Europe (OpenStreetMap)

- **Source** : Overpass API — `node[natural=peak][name]` sur boîtes englobantes
  par grands secteurs (pour contourner les limites de temps de réponse).
- **Test de faisabilité** : requête Corse → `data-pipeline/raw/peaks_corse.json`
  (script `data-pipeline/scripts/test_overpass_corse.py`).
- **Volumétrie attendue** : 300 000 – 800 000 sommets nommés en Europe ;
  SQLite ≈ 40–80 Mo brut, ≈ 20–40 Mo compressé dans l'APK.
- **Schéma cible** :
  `peaks(id INTEGER PK, name TEXT, lat REAL, lon REAL, ele INTEGER)`
  + index de recherche par boîte englobante (latitude/longitude).
- **Tags utiles** : `name`, `ele` (altitude), éventuellement `name:fr` / priorité
  de la langue locale.
- **Licence** : ODbL — attribution obligatoire « © Les contributeurs
  OpenStreetMap » (écran À propos ✓).

## M2 — Terrain (silhouettes d'horizon)

- **Source** : Copernicus DEM GLO-30 (tuiles 1°×1°, accès libre sur AWS,
  sans compte) — « Contains modified Copernicus data ».
- **Résolutions envisagées** :
  - 15 arc-secondes (~460 m/pixel) sur l'Europe : ≈ 120–160 Mo compressé ;
  - 30 arc-secondes (~1 km) : ≈ 35–50 Mo compressé.
- **Décision** : viser 15" ; retomber sur 30" si l'APK dépasse ~200 Mo.
- **Stockage** : `app/src/main/assets/terrain/` (lecture directe via
  `AssetManager`, pas de copie au premier lancement).
- **Rendu** : échantillonnage de rayons d'azimut (tous les ~0,2°) sur
  100–200 km, élévation max par direction → silhouette polygone sous Canvas.

## Taille APK cible

| Composant | Estimation |
|---|---|
| Code + UI | ~10 Mo |
| Sommets Europe | ~20–40 Mo |
| Terrain 15" | ~120–160 Mo |
| **Total** | **≈ 100–200 Mo** |

Un APK > 150 Mo n'est plus publiable tel quel sur Google Play, mais se
distribue très bien en APK direct ou via F-Droid (limite ~200 Mo) — cohérent
avec l'objectif « zéro traceur » (Google Play lui-même profile les
installations).
