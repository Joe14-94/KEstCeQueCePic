# KEstCeQueCePic

Identifiez les sommets autour de vous — **hors-ligne, zéro traceur**, dans l'esprit de PeakFinder.

## Licences

- **Code : GPLv3** (voir `LICENSE`) — les versions distribuées doivent publier leurs sources.
- **Données sommets : © Les contributeurs OpenStreetMap, licence ODbL** (base embarquée, attribuée dans l'app et sur les photos).
- Modèle magnétique WMM2025 : coefficients NOAA/NCEI du domaine public.
- Terrain (livré v0.3) : tuiles Terrarium (AWS Open Data) = SRTM/GMTED2010 (domaine public) + EU-DEM en Europe (Contains modified Copernicus data).

## Promesses
- **Hors-ligne par défaut** : aucune connexion réseau. Seule exception, opt-in dans Réglages : « Me prévenir des nouvelles versions » (au plus une requête GET anonyme par jour vers l'API publique GitHub Releases, sans position ni identifiant).
- Pas de publicité, pas d'analytique, pas de compte, pas de service Google.
- Données embarquées dans l'APK : sommets d'Europe (OpenStreetMap, ODbL) + modèle de terrain (Copernicus DEM).

## Construire
- JDK 21 (Temurin) et Gradle 8.14.2 gérés localement dans `tools/`.
- `gradlew.bat assembleDebug` → APK dans `app/build/outputs/apk/debug/`.

## Feuille de route
| Jalon | Contenu | État |
|---|---|---|
| M0 | Squelette + vue caméra AR (capteurs, géodésie, étiquettes) | ✅ |
| M1 | Base SQLite des sommets d'Europe (Overpass/OSM) embarquée — **297 110 sommets, 36 Mo** | ✅ |
| M2 | Silhouettes de terrain + occlusion — **741 tuiles 15" (~460 m/pixel), SRTM/GMTED domaine public** | ✅ |
| M3 | Reste : occlusion fine, i18n, cols/refuges/lacs | à venir |

Voir `docs/ARCHITECTURE.md` et `docs/DATA.md`.

## Construire / signer
- JDK 21 et Gradle sont locaux dans `tools/` (non committes).
- Signature release : creer `keystore/kestcequecepic.keystore` + `keystore/keystore.properties`
  (voir `app/build.gradle.kts`) — ce dossier est dans .gitignore, NE JAMAIS le publier.
- APK debug : `gradlew.bat assembleDebug`
- APK release signe : `gradlew.bat assembleRelease` (repli signature debug si keystore absent).
