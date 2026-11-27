# data-pipeline

Pipeline de construction des données embarquées (machine de développement ;
le téléphone, lui, ne télécharge jamais rien).

```
data-pipeline/
├── raw/       # données brutes téléchargées (Overpass, DEM) — .gitignore
├── scripts/   # scripts Python de construction
└── out/       # packs finaux prêts à embarquer dans app/src/main/assets
```

## Scripts

- `test_overpass_corse.py` — test de faisabilité Overpass (sommets nommés de
  Corse, JSON).

## À venir (M1)

- `fetch_peaks_europe.py` — téléchargement par secteurs (boîtes englobantes),
  reprise sur erreur, déduplication.
- `build_peaks_db.py` — filtrage (nom + altitude), normalisation des noms,
  construction du SQLite `peaks_europe.db`.

## À venir (M2)

- `fetch_dem_europe.py` — tuiles Copernicus GLO-30 sur l'Europe.
- `build_terrain_pack.py` — sous-échantillonnage (15"/30"), compression,
  découpage en tuiles prêtes à lire depuis `assets/terrain/`.
