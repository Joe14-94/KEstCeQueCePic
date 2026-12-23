# data-pipeline

Construction des données embarquées, sur la machine de développement (le téléphone ne
télécharge jamais rien). Résultats, volumes et limites : voir `../docs/DATA.md`.

- `raw/` : données téléchargées (Overpass, tuiles d'altitude), hors dépôt
- `out/` : bases prêtes à copier dans `app/src/main/assets`, hors dépôt
- `scripts/fetch_*.py` : téléchargement ; `scripts/build_*.py` : construction
- `scripts/verify_*.py`, `test_*.py` : contrôles
