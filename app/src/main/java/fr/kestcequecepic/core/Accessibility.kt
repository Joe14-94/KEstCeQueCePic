package fr.kestcequecepic.core

import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/**
 * Accessibilité d'un repère depuis la position courante, calculée depuis le
 * modèle de terrain embarqué : profil d'altitude le long de la ligne droite
 * position -> repère, échantillonné tous les ~100 m.
 *
 * Classification :
 * - TRAIL : pente max sur les 300 derniers m < 30° (sentier normal) ;
 * - DIFFICULT : 30-40° (sentier exposé / éboulis) ;
 * - TECHNICAL : > 40° (escalade / hors sentier) -> l'ETA n'est PAS affiché
 *   (ou affiché avec avertissement selon le réglage utilisateur).
 *
 * NB : c'est une approximation "ligne droite" — le vrai tracé du sentier est
 * inconnu hors-ligne (sauf si on embarque les ways proches des repères,
 * prévu en v2 du pipeline). La pente max reste un bon filtre anti-escalade.
 */
object Accessibility {

    enum class Level { TRAIL, DIFFICULT, TECHNICAL }

    data class Profile(
        val level: Level,
        val maxSlopeDegNear: Double, // pente max sur les 300 derniers m
        val avgSlopeDeg: Double,     // pente moyenne sur tout le trajet
        val dPlusCumulM: Int,        // dénivelé CUMULÉ (somme des hausses) — pour l'ETA
        val dMinusCumulM: Int,       // idem, somme des baisses
        val samples: Int,
    )

    /**
     * @param sampler (lat, lon) -> altitude m (le DEM embarqué)
     * @param fromLat/fromLon position courante ; toLat/toLon repère
     * @param toAltM altitude du repère ; fromAltM altitude courante
     */
    fun profile(
        sampler: (Double, Double) -> Double,
        fromLat: Double,
        fromLon: Double,
        fromAltM: Double,
        toLat: Double,
        toLon: Double,
        toAltM: Double,
    ): Profile {
        // Distance au sol (equirectangulaire, suffisante pour un profil)
        val dx = (toLon - fromLon) * 111320.0 * cos(Math.toRadians(fromLat))
        val dy = (toLat - fromLat) * 111320.0
        val distM = sqrt(dx * dx + dy * dy).coerceAtLeast(1.0)

        val step = 100.0
        val n = (distM / step).toInt().coerceIn(1, 600)
        var maxNear = 0.0
        var sumSlope = 0.0
        var dPlusCumul = 0.0
        var dMinusCumul = 0.0
        // Profil 100 % DEM, extrémités comprises (audit v0.7.0) : comparer
        // l'altitude EXACTE du sommet (OSM) au DEM lissé (~460 m/pixel, qui
        // écrête les sommets de 100-300 m) créait une « marche » artificielle
        // sur le dernier pas -> pentes fantômes et niveau TECHNICAL surestimé.
        var prevH = sampler(fromLat, fromLon)
        var prevD = 0.0
        var samples = 0
        for (i in 1..n) {
            val d = distM * i / n
            val frac = i.toDouble() / n
            val lat = fromLat + (toLat - fromLat) * frac
            val lon = fromLon + (toLon - fromLon) * frac
            val h = sampler(lat, lon)
            val dh = h - prevH
            val dd = d - prevD
            if (dd > 1.0) {
                val slope = Math.toDegrees(atan2(dh, dd))
                val absSlope = kotlin.math.abs(slope)
                sumSlope += absSlope
                samples++
                if (dh > 0) dPlusCumul += dh else dMinusCumul -= dh // cumuls (pas le net)
                if (distM - d <= 300.0) maxNear = maxOf(maxNear, absSlope)
                prevH = h
                prevD = d
            }
        }
        // Pente globale
        val totalSlope = Math.toDegrees(atan2(toAltM - fromAltM, distM))
        val avgSlope = if (samples > 0) sumSlope / samples else kotlin.math.abs(totalSlope)

        val level = when {
            maxNear > 40.0 -> Level.TECHNICAL
            maxNear > 30.0 -> Level.DIFFICULT
            else -> Level.TRAIL
        }
        return Profile(level, maxNear, avgSlope, dPlusCumul.toInt(), dMinusCumul.toInt(), samples)
    }
}
