package fr.kestcequecepic.core

import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Mathematiques geodesiques sur l'ellipsoide WGS84 — 100 % locales,
 * aucun service externe.
 */
object GeoMath {

    private const val A = 6378137.0 // demi-grand axe (m)
    private const val F = 1.0 / 298.257223563
    private const val E2 = F * (2.0 - F)

    /** Vecteur Est/Nord/Haut (metres) entre l'observateur et la cible. */
    fun enuOf(
        obsLat: Double,
        obsLon: Double,
        obsAlt: Double,
        tgtLat: Double,
        tgtLon: Double,
        tgtAlt: Double,
    ): Enu {
        val o = geodeticToEcef(obsLat, obsLon, obsAlt)
        val t = geodeticToEcef(tgtLat, tgtLon, tgtAlt)
        val dx = t[0] - o[0]
        val dy = t[1] - o[1]
        val dz = t[2] - o[2]

        val lat = Math.toRadians(obsLat)
        val lon = Math.toRadians(obsLon)
        val sl = sin(lat)
        val cl = cos(lat)
        val so = sin(lon)
        val co = cos(lon)

        val e = -so * dx + co * dy
        val n = -sl * co * dx - sl * so * dy + cl * dz
        val u = cl * co * dx + cl * so * dy + sl * dz
        return Enu(e, n, u)
    }

    private fun geodeticToEcef(latDeg: Double, lonDeg: Double, altM: Double): DoubleArray {
        val lat = Math.toRadians(latDeg)
        val lon = Math.toRadians(lonDeg)
        val s = sin(lat)
        val c = cos(lat)
        val n = A / sqrt(1.0 - E2 * s * s)
        return doubleArrayOf(
            (n + altM) * c * cos(lon),
            (n + altM) * c * sin(lon),
            (n * (1.0 - E2) + altM) * s,
        )
    }
}

/** Coordonnees locales Est/Nord/Haut, avec les angles utiles a l'affichage. */
class Enu(val e: Double, val n: Double, val u: Double) {
    /** Azimut en degres (0 = nord, 90 = est). */
    val azimuthDeg: Double
        get() = (Math.toDegrees(atan2(e, n)) + 360.0) % 360.0

    /** Angle d'elevation au-dessus de l'horizon en degres. */
    val elevationDeg: Double
        get() = Math.toDegrees(atan2(u, sqrt(e * e + n * n)))

    /** Distance au sol en metres. */
    val groundDistM: Double
        get() = sqrt(e * e + n * n)
}

/**
 * Relèvement apparent (deg) dû à la réfraction atmosphérique standard, à ajouter
 * à une élévation géométrique. Même hypothèse (rayon 7/6) que la ligne de crête :
 * sans lui, un sommet à 200 km était dessiné 0,13° sous sa propre crête.
 */
fun refractionDeg(distM: Double): Double = Math.toDegrees(distM / (2.0 * 6371000.0) / 7.0)

/** Ramene un angle dans l'intervalle [-180, 180[. */
fun wrap180(deg: Double): Double = ((deg + 540.0) % 360.0) - 180.0

/** Ramene un angle dans l'intervalle [0, 360[. */
fun wrap360(deg: Double): Double = ((deg % 360.0) + 360.0) % 360.0

/**
 * Azimut VRAI (nord géographique) depuis l'azimut magnétique du capteur.
 *
 * RÈGLE (corrigée v0.6.2, l'audit a trouvé le signe inversé) :
 *   azimut vrai = azimut magnétique + déclinaison
 * (D positive = est : à Chamonix D=+3,2° → vrai = mag + 3,2°).
 * Le code soustrayait D → erreur de 2×D (~6,5° à Chamonix, ~22° en Islande).
 */
fun trueAzimuthDeg(
    magAzDeg: Double,
    declinationDeg: Double,
    compassOffsetDeg: Double = 0.0,
    calibAzOffsetDeg: Double = 0.0,
): Double = wrap360(magAzDeg + declinationDeg - compassOffsetDeg - calibAzOffsetDeg)

/**
 * Offset de calibration par repère connu : l'utilisateur vise le repère S
 * (azimut vrai S) avec une visée dont l'azimut brut (sans offset de calib)
 * est cameraAzRawDeg. On veut qu'après correction, l'azimut affiché vaille S :
 *   cameraAzRaw + D - compass - calib = S  =>  calib = cameraAzRaw - S
 * (cameraAzRaw ne doit PAS contenir l'ancien offset de calibration, sinon
 * les calibrations successives s'accumuleraient — bug corrigé v0.6.2.)
 */
fun calibAzOffsetDeg(sightAzDeg: Double, cameraAzRawDeg: Double): Double =
    wrap180(cameraAzRawDeg - sightAzDeg)
