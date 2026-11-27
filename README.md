# KEstCeQueCePic

Identifiez les sommets autour de vous — **100 % hors-ligne, zéro traceur**, dans l'esprit de PeakFinder.

## Promesses
- **Pas de permission INTERNET** : Android interdit physiquement toute connexion réseau à l'app.
- Pas de publicité, pas d'analytique, pas de compte, pas de service Google.
- Données embarquées dans l'APK : sommets d'Europe (OpenStreetMap, ODbL) + modèle de terrain (Copernicus DEM).

## Construire
- JDK 21 (Temurin) et Gradle 8.14.2 gérés localement dans `tools/`.
- `gradlew.bat assembleDebug` → APK dans `app/build/outputs/apk/debug/`.

## Feuille de route
| Jalon | Contenu | État |
|---|---|---|
| M0 | Squelette + vue caméra AR (capteurs, géodésie, étiquettes) sur sommets de démonstration | en cours |
| M1 | Base SQLite des sommets d'Europe (Overpass/OSM) embarquée | à venir |
| M2 | Silhouettes de terrain (DEM Copernicus sous-échantillonné) | à venir |
| M3 | Calage fin : FOV caméra réel, calibration boussole, liste des sommets visibles | à venir |

Voir `docs/ARCHITECTURE.md` et `docs/DATA.md`.

## Construire / signer
- JDK 21 et Gradle sont locaux dans `tools/` (non committes).
- Signature release : creer `keystore/kestcequecepic.keystore` + `keystore/keystore.properties`
  (voir `app/build.gradle.kts`) � ce dossier est dans .gitignore, NE JAMAIS le publier.
- APK debug : `gradlew.bat assembleDebug`
- APK release signe : `gradlew.bat assembleRelease` (repli signature debug si keystore absent).
