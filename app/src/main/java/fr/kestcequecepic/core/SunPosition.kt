package fr.kestcequecepic.core

import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.tan

/**
 * Position du soleil (azimut, élévation) — équations solaires NOAA,
 * 100 % local (epoch ms + position). Précision ~0,5°, suffisante pour
 * le hillshade (ombrage du relief) et l'affichage du soleil.
 */
object SunPosition {

    /**
     * @return paire (azimutDeg 0=N 90=E sens horaire, elevationDeg) du soleil.
     */
    fun compute(latDeg: Double, lonDeg: Double, timeMillis: Long): Pair<Double, Double> {
        // Jour julien et nombre de jours depuis J2000.0
        val jd = timeMillis / 86400000.0 + 2440587.5
        val n = jd - 2451545.0
        // Longitude moyenne du soleil et anomalie moyenne
        val l = (280.460 + 0.9856474 * n) % 360.0
        val g = Math.toRadians((357.528 + 0.9856003 * n) % 360.0)
        // Longitude écliptique vraie et obliquité
        val lambda = Math.toRadians(l + 1.915 * sin(g) + 0.020 * sin(2 * g))
        val eps = Math.toRadians(23.439 - 0.0000004 * n)
        // Ascension droite et déclinaison
        val ra = atan2(cos(eps) * sin(lambda), cos(lambda))
        val dec = asin(sin(eps) * sin(lambda))
        // Temps sidéral local (degrés)
        val gmst = (280.46061837 + 360.98564736629 * n) % 360.0
        val lst = Math.toRadians(gmst + lonDeg)
        // Angle horaire
        val h = lst - ra
        val lat = Math.toRadians(latDeg)
        // Élévation
        val sinEl = sin(lat) * sin(dec) + cos(lat) * cos(dec) * cos(h)
        val el = asin(sinEl.coerceIn(-1.0, 1.0))
        // Azimut depuis le NORD, sens horaire (formule NOAA : atan2(sin H,
        // cos H sin lat − tan dec cos lat) donne l'azimut depuis le SUD,
        // positif vers l'ouest -> on ajoute 180°).
        val azFromSouth = atan2(sin(h), cos(h) * sin(lat) - tan(dec) * cos(lat))
        val az = (Math.toDegrees(azFromSouth) + 180.0 + 360.0) % 360.0
        return az to Math.toDegrees(el)
    }
}
