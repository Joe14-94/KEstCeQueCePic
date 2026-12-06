# Architecture — KEstCeQueCePic

## Principe directeur

Application « PeakFinder-like » **hors-ligne** :

- aucun accès réseau par défaut. Depuis la v0.7.1, la permission INTERNET sert
  UNIQUEMENT à la vérification de nouvelle version (`core/UpdateChecker.kt`),
  désactivée par défaut : un GET anonyme vers l'API GitHub Releases, au plus
  une fois par jour, sans position ni identifiant ;
- aucune dépendance Google Play Services / Firebase / publicité ;
- toutes les données (sommets, terrain) sont embarquées dans l'APK ;
- pas de compte, pas d'analytique, `allowBackup=false` (aucune sauvegarde cloud).

## Chaîne de traitement AR (M0)

1. **Position** — `LocationTracker` : `LocationManager` avec `GPS_PROVIDER`
   (récepteur satellite, fonctionne en mode avion), dernier fix connu en cache,
   mises à jour toutes les 4 s / 5 m. Alternative : position manuelle (DataStore).
2. **Orientation** — `DeviceOrientation` : capteur `TYPE_ROTATION_VECTOR`
   (fusion magnétomètre + accéléromètre + gyroscope), remappage portrait
   (`AXIS_X → AXIS_Z`), lissage exponentiel (anti-tremblement).
3. **Géodésie** — `GeoMath` : WGS84 (ellipsoïde) → ECEF → ENU local →
   azimut / élévation / distance au sol pour chaque sommet.
4. **Projection écran** — `PeakOverlay` : azimut central = direction de visee ;
   échelle pixels/degré ≈ FOV caméra (62° par défaut en M0).
5. **Rendu Canvas** — ruban de boussole (N/E/S/O), ligne d'horizon,
   marqueurs + étiquettes (nom, altitude, distance) avec anti-chevauchement.

Le calcul des angles (coûteux) est fait une fois par changement de position ;
la projection écran (très légère) est refaite à chaque image capteur (~50 Hz).

## Modules

```
fr.kestcequecepic
├── MainActivity            — point d'entrée unique, edge-to-edge
├── AppViewModel            — orchestration capteurs/position/sommets
├── core/
│   ├── GeoMath             — géodésie WGS84, ENU, angles
│   ├── DeviceOrientation   — capteur de rotation → azimut/tangage/roulis
│   ├── LocationTracker     — GPS satellite hors-ligne
│   └── SettingsStore       — DataStore (position manuelle)
├── data/
│   ├── Peaks               — Peak / PeakSight / PeakSource
│   └── DemoPeaksSource     — ~60 sommets européens (M0 ; remplacé en M1)
└── ui/
    ├── App                 — thème sombre + navigation simple
    ├── CameraScreen       — CameraX + permissions + état
    ├── PeakOverlay        — dessin AR (boussole, horizon, sommets)
    ├── ManualPositionScreen
    └── AboutScreen
```

## Limites connues M0 (à traiter en M3)

- FOV fixe (62°) au lieu des caractéristiques réelles de la caméra ;
- signe du tangage (élévation) à valider sur appareil réel ;
- pas encore de silhouette de terrain (M2 : DEM Copernicus embarqué) ;
- pas de calibration magnétique manuelle ;
- jeu de démonstration ~60 sommets (M1 : base OSM complète d'Europe).
