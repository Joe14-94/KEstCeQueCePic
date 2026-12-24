# KEstCeQueCePic

Identifiez les sommets autour de vous — **hors-ligne, zéro traceur**, dans l'esprit de PeakFinder.

## Licences

- **Code : GPLv3** (voir `LICENSE`) — les versions distribuées doivent publier leurs sources.
- **Données sommets, cols et sentiers : © Les contributeurs OpenStreetMap, licence ODbL** (base embarquée, attribuée dans l'app et sur les photos).
- Modèle magnétique WMM2025 : coefficients NOAA/NCEI du domaine public.
- Terrain : tuiles Terrarium (AWS Open Data) = SRTM/GMTED2010 (domaine public) + EU-DEM en Europe (Contains modified Copernicus data).

## Promesses
- **Hors-ligne par défaut** : aucune connexion réseau. Seule exception, opt-in dans Réglages : « Me prévenir des nouvelles versions » (au plus une requête GET anonyme par jour vers l'API publique GitHub Releases, sans position ni identifiant).
- Pas de publicité, pas d'analytique, pas de compte, pas de service Google.
- Données embarquées dans l'APK : sommets, cols et sentiers d'Europe (OpenStreetMap, ODbL) + modèle de terrain (SRTM/GMTED/EU-DEM).

## Fonctions
- Vue caméra : sommets, cols, ligne de crête et sentiers proches, en portrait et en paysage.
- Panorama dessiné, orienté au doigt, depuis sa position ou n'importe quel sommet.
- Fiche : altitude, distance, accès d'après les sentiers cotés, temps indicatif, calibration.
- Recherche par nom, favoris et points personnels, import et export GPX.
- Photo avec étiquettes ; position manuelle pour préparer une sortie.

Voir `docs/ARCHITECTURE.md` et `docs/DATA.md` (sources, volumes, limites connues).

## Construire / signer
- JDK 21 et Gradle sont locaux dans `tools/` (non committes).
- Signature release : creer `keystore/kestcequecepic.keystore` + `keystore/keystore.properties`
  (voir `app/build.gradle.kts`) — ce dossier est dans .gitignore, NE JAMAIS le publier.
- APK debug : `gradlew.bat assembleDebug`
- APK release signe : `gradlew.bat assembleRelease` (repli signature debug si keystore absent).
- Tests et lint : `gradlew.bat testDebugUnitTest lintDebug` (lancés aussi par GitHub Actions à chaque push).
