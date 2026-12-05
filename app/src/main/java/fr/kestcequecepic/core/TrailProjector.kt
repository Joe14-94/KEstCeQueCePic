package fr.kestcequecepic.core

import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

/**
 * Difficulté d'un sentier selon l'échelle SAC (tag OSM `sac_scale`),
 * normalisée : les valeurs brutes d'OSM sont hétérogènes (« T2 - mountain
 * hiking trail », « mountain_hiking;hiking », fautes de frappe…).
 */
enum class SacLevel {
    UNKNOWN, T1, T2, T3, T4, T5, T6;

    companion object {
        private val BY_NAME = mapOf(
            "strolling" to T1,
            "hiking" to T1,
            "mountain_hiking" to T2,
            "muntain_hiking" to T2,
            "demanding_mountain_hiking" to T3,
            "alpine_hiking" to T4,
            "demanding_alpine_hiking" to T5,
            "difficult_alpine_hiking" to T6,
        )

        /**
         * Valeur brute -> niveau. Plusieurs valeurs (« a;b ») : on garde la
         * PLUS DIFFICILE (le plus prudent). Inconnu -> UNKNOWN.
         */
        fun parse(raw: String?): SacLevel {
            if (raw.isNullOrBlank()) return UNKNOWN
            var best = UNKNOWN
            for (token in raw.split(';')) {
                val t = token.trim().lowercase()
                val level = BY_NAME[t] ?: Regex("^t([1-6])\\b").find(t)?.let {
                    entries[it.groupValues[1].toInt()]
                } ?: UNKNOWN
                if (level.ordinal > best.ordinal) best = level
            }
            return best
        }
    }
}

/**
 * Sentier prêt à dessiner : angles calculés UNE FOIS par position (pas à
 * chaque image). `visible[i]` = faux si le point est caché par le relief.
 */
class ProjectedTrail(
    val level: SacLevel,
    val azDeg: FloatArray,
    val elDeg: FloatArray,
    val visible: BooleanArray,
)

/**
 * Projection des sentiers dans le repère de l'observateur.
 *
 * Tout se fait dans le repère du modèle de terrain (DEM) : l'altitude de
 * chaque point ET celle de l'observateur viennent du même DEM. Le biais du
 * DEM (~460 m/pixel, lissé) se compense donc entre les deux — un sentier à
 * 1 km dessiné avec une altitude absolue de 0 m (bug v0.7.0) ou mélangé à
 * l'altitude GPS tombait plusieurs degrés à côté.
 *
 * Masquage : pour chaque azimut (pas 0,5°), on marche le long du rayon et on
 * mémorise l'angle MAX du relief déjà franchi ; un point est caché si le
 * relief situé AVANT lui (à distance plus courte) monte plus haut que lui.
 */
object TrailProjector {

    private const val EARTH_R = 6371000.0
    private const val R_EFF = EARTH_R * 7.0 / 6.0 // réfraction standard
    private const val AZ_STEP_DEG = 0.5
    private const val AZ_COUNT = 720
    private const val STEP_M = 50.0

    /** Sous cette distance, le DEM ne résout pas le relief : toujours visible. */
    private const val ALWAYS_VISIBLE_M = 300.0

    /** Tolérance de masquage (deg) : le DEM est lissé, on ne cache que les cas nets. */
    private const val OCCLUSION_MARGIN_DEG = 0.4

    /**
     * @param trails liste (niveau, polyligne [(lat, lon)])
     * @param sampler (lat, lon) -> altitude DEM (m)
     * @param maxDistM portée des rayons de masquage (rayon de recherche)
     */
    fun project(
        trails: List<Pair<SacLevel, List<Pair<Double, Double>>>>,
        obsLatDeg: Double,
        obsLonDeg: Double,
        sampler: (Double, Double) -> Double,
        maxDistM: Double = 6000.0,
        eyeHeightM: Double = HorizonComputer.EYE_HEIGHT_M,
    ): List<ProjectedTrail> {
        if (trails.isEmpty()) return emptyList()
        val obsAlt = sampler(obsLatDeg, obsLonDeg) + eyeHeightM
        val steps = (maxDistM / STEP_M).toInt() + 1
        val occluder = occlusionProfile(sampler, obsLatDeg, obsLonDeg, obsAlt, steps)

        val cosLat = cos(Math.toRadians(obsLatDeg))
        return trails.map { (level, points) ->
            val n = points.size
            val az = FloatArray(n)
            val el = FloatArray(n)
            val vis = BooleanArray(n)
            for (i in 0 until n) {
                val (lat, lon) = points[i]
                // Plan tangent local : précision largement suffisante à < 10 km.
                val east = (lon - obsLonDeg) * 111320.0 * cosLat
                val north = (lat - obsLatDeg) * 111320.0
                val d = kotlin.math.sqrt(east * east + north * north)
                val h = sampler(lat, lon)
                val a = wrap360(Math.toDegrees(atan2(east, north)))
                val e = elevationDeg(h, obsAlt, d)
                az[i] = a.toFloat()
                el[i] = e.toFloat()
                vis[i] = d < ALWAYS_VISIBLE_M ||
                    e >= occluder.maxBefore(a, d - STEP_M) - OCCLUSION_MARGIN_DEG
            }
            ProjectedTrail(level, az, el, vis)
        }
    }

    private fun elevationDeg(h: Double, obsAlt: Double, d: Double): Double {
        val drop = d * d / (2.0 * R_EFF)
        return Math.toDegrees(atan2(h - obsAlt - drop, max(d, 1.0)))
    }

    /** Angle max du relief cumulé, par azimut et par pas de distance. */
    private class Occluder(private val cumMax: Array<FloatArray>, private val steps: Int) {
        fun maxBefore(azDeg: Double, distM: Double): Double {
            if (distM <= STEP_M) return -90.0
            val bin = ((azDeg / AZ_STEP_DEG).toInt() % AZ_COUNT + AZ_COUNT) % AZ_COUNT
            val k = ((distM / STEP_M).toInt() - 1).coerceIn(0, steps - 1)
            return cumMax[bin][k].toDouble()
        }
    }

    private fun occlusionProfile(
        sampler: (Double, Double) -> Double,
        obsLat: Double,
        obsLon: Double,
        obsAlt: Double,
        steps: Int,
    ): Occluder {
        val cosLat = cos(Math.toRadians(obsLat))
        val cumMax = Array(AZ_COUNT) { FloatArray(steps) }
        for (b in 0 until AZ_COUNT) {
            val azRad = Math.toRadians(b * AZ_STEP_DEG)
            val se = sin(azRad)
            val cn = cos(azRad)
            var best = -90.0
            for (k in 0 until steps) {
                val d = (k + 1) * STEP_M
                if (d >= ALWAYS_VISIBLE_M) {
                    val lat = obsLat + d * cn / 111320.0
                    val lon = obsLon + d * se / (111320.0 * cosLat)
                    best = max(best, elevationDeg(sampler(lat, lon), obsAlt, d))
                }
                cumMax[b][k] = best.toFloat()
            }
        }
        return Occluder(cumMax, steps)
    }
}
