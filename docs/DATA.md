# Données embarquées — KEstCeQueCePic

Tout est dans l'APK (`app/src/main/assets/`), couverture Europe. Aucun téléchargement.

| Fichier | Contenu | Taille brute |
|---|---|---|
| `peaks_europe.db` | 376 613 repères nommés, dont 32 666 cols | 57 Mo |
| `trails_europe.db` | 640 932 sentiers passant à < 150 m d'un sommet ou col nommé | 102 Mo |
| `terrain/*.bin` | 741 tuiles d'altitude 2° × 2° | 341 Mo (~68 Mo compressés) |

APK release : ~194 Mo. Au premier lancement, les deux bases SQLite sont copiées dans
l'espace privé de l'application (~160 Mo de plus sur le téléphone) ; le terrain est lu
directement dans l'APK.

## Sommets et cols

- Source : OpenStreetMap via Overpass (`natural=peak`, `natural=saddle`, avec `name`).
- Table `peaks(id, name, name_fr, name_norm, name_fr_norm, lat, lon, ele, kind)`.
- `ele` vaut 0 quand OSM ne donne pas l'altitude (16 % des cols, 15 % des sommets) : l'application prend
  alors le sol du modèle de terrain.
- Scripts : `fetch_peaks_europe.py`, `fetch_saddles_europe.py`, `build_peaks_db.py`.

## Sentiers

- Source : OpenStreetMap, avec la difficulté `sac_scale` quand elle est renseignée.
- **Limite connue** : seuls les sentiers proches d'un repère nommé sont inclus. Autour de
  Pralognan, cela représente ~21 % des kilomètres de sentiers présents dans OSM. L'absence
  d'un sentier dans l'application ne prouve donc pas qu'il n'existe pas.
- Scripts : `fetch_trails_europe.py`, `build_trails_db.py`.

## Terrain

- Source : tuiles « Terrarium » z8 du jeu AWS Open Data *Terrain Tiles* (SRTM et GMTED2010,
  domaine public ; EU-DEM en Europe : « Contains modified Copernicus data »).
- Encodage constaté : `altitude = (R*256 + G) - 32768` (vérifié sur Chamonix 1041 m,
  Sallanches 562 m, Mont Blanc 4616 m).
- Grille : 15 secondes d'arc (~460 m/pixel), uint16 little-endian, ligne 0 = nord,
  altitudes bornées à [0, 9000] m.
- **Limite connue** : à cette résolution les sommets aigus sont rabotés (Mont Blanc 4616 m
  au lieu de 4807 m) et les falaises disparaissent. La pente ne suffit pas à juger un accès.
- Contrat application / pipeline : `data/TerrainSource.kt` et `build_terrain_pack.py`.

## Licences

Sommets, cols et sentiers : © Les contributeurs OpenStreetMap, ODbL (attribution dans
l'écran À propos et sur chaque photo). Modèle magnétique WMM2025 : NOAA/NCEI, domaine public.
