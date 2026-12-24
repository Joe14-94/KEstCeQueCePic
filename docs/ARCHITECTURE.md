# Architecture — KEstCeQueCePic

## Principe directeur

- Aucun accès réseau par défaut. La permission INTERNET sert uniquement à la vérification
  de nouvelle version (`core/UpdateChecker.kt`), désactivée par défaut : un GET anonyme vers
  l'API GitHub Releases, au plus une fois par jour, sans position ni identifiant.
- Aucune dépendance Google Play Services, Firebase ou publicitaire ; pas de compte.
- Toutes les données sont embarquées (voir `DATA.md`) ; `allowBackup=false`.

## De la position à l'écran

1. **Position** — `LocationTracker` : GPS seul, altitude ramenée au niveau de la mer (EGM96),
   âge du fix mesuré sur l'horloge monotone. Ou position manuelle.
2. **Orientation** — `DeviceOrientation` lit le vecteur de rotation, `CameraAngles` en tire
   azimut, tangage et roulis pour les 4 orientations d'écran ; filtre médian puis lissage.
   Le nord vrai vient de `WorldMagneticModel` (WMM2025, valide jusqu'en 2030).
3. **Relief** — `HorizonComputer.computeProfile` : 720 azimuts, 900 m à 300 km, réfraction
   standard (rayon 7/6). Donne la ligne de crête et, par azimut, le relief déjà franchi à
   chaque distance.
4. **Choix des repères** — tous ceux à moins de 15 km, plus les sommets lointains de
   `FarPeakSelector` : non cachés, et répartis par secteur de 10°.
5. **Masquage** — un repère n'est comparé qu'au relief situé devant lui : au-delà de 0,12°
   dessous il est grisé, au-delà de 1,5° il n'est plus affiché.
6. **Projection** — `ScreenProjection` (perspective) avec le champ réellement visible
   (`VisibleFov`), partagée par l'écran, le test de tap et la photo.

Panorama : `core/PanoramaView` remplace les capteurs et la caméra par une direction réglée au
doigt ; `Profile.layers` donne les silhouettes emboîtées que `PeakOverlay` peint.

Les étapes 3 à 5 ne sont refaites que si la position change ; l'étape 6 à chaque mesure
des capteurs (30 Hz au plus).

## Où trouver quoi

- `AppViewModel` : relie capteurs, position, bases et écrans.
- `core/` : calculs, presque tous purs et testés sur JVM.
- `data/` : bases SQLite, tuiles de terrain, journal des versions.
- `ui/` : écrans Compose. `SensorEffects` démarre et arrête les capteurs avec l'écran.

## Limites connues

- Pas de test automatique des écrans ni du ViewModel : caméra, boussole et mode paysage
  se vérifient sur un téléphone.
- Relief à ~460 m/pixel : rien n'est affirmé à moins de 2 km.
- Textes en français uniquement.
