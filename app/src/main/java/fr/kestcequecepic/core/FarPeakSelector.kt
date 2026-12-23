package fr.kestcequecepic.core

import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/** Repères lointains, en tableaux (jusqu'à ~100 000 points : pas d'objet par point). */
class FarPoints(val ids: LongArray, val lat: DoubleArray, val lon: DoubleArray, val eleM: IntArray) {
    val size: Int get() = ids.size
}

/**
 * Choix des sommets lointains à étiqueter : VISIBLES, et répartis sur l'horizon.
 *
 * Avant (v0.7.2), on prenait les N plus hauts dans 300 km sans regarder s'ils
 * étaient cachés : à Pralognan les 160 l'étaient, et depuis Grenoble le Grand Pic
 * de Belledonne (21 km, en pleine vue) n'était jamais proposé.
 */
object FarPeakSelector {

    private const val EARTH_R = 6371000.0
    private const val SECTOR_DEG = 10.0
    private const val SECTORS = 36

    /** Même tolérance que l'affichage « visible » (deg). */
    private const val TOLERANCE_DEG = 0.12

    /**
     * @param perSector nombre de sommets gardés par secteur de 10° : une moitié
     *   parmi les plus hauts dans le ciel, l'autre parmi les plus hauts en altitude
     * @return identifiants choisis
     */
    fun select(
        points: FarPoints,
        obsLatDeg: Double,
        obsLonDeg: Double,
        obsAltM: Double,
        profile: HorizonComputer.Profile?,
        minDistM: Double,
        maxDistM: Double,
        perSector: Int,
    ): LongArray {
        val lat1 = Math.toRadians(obsLatDeg)
        val sin1 = sin(lat1)
        val cos1 = cos(lat1)
        val byAngle = List(SECTORS) { Best((perSector + 1) / 2) }
        val byEle = List(SECTORS) { Best(perSector) }
        for (i in 0 until points.size) {
            val lat2 = Math.toRadians(points.lat[i])
            val dLon = Math.toRadians(points.lon[i] - obsLonDeg)
            val cos2 = cos(lat2)
            val sLat = sin((lat2 - lat1) / 2)
            val sLon = sin(dLon / 2)
            val dist = 2 * EARTH_R * asin(sqrt(sLat * sLat + cos1 * cos2 * sLon * sLon).coerceAtMost(1.0))
            if (dist < minDistM || dist > maxDistM) continue
            val az = wrap360(Math.toDegrees(atan2(sin(dLon) * cos2, cos1 * sin(lat2) - sin1 * cos2 * cos(dLon))))
            val el = Math.toDegrees(
                HorizonComputer.apparentElevationRad(points.eleM[i].toDouble(), obsAltM, dist),
            )
            if (profile != null && el < profile.maxBeforeDeg(az, dist) - TOLERANCE_DEG) continue
            val s = (az / SECTOR_DEG).toInt() % SECTORS
            byAngle[s].offer(points.ids[i], el)
            byEle[s].offer(points.ids[i], points.eleM[i].toDouble())
        }
        val out = LinkedHashSet<Long>()
        for (s in 0 until SECTORS) {
            val chosen = LinkedHashSet<Long>()
            chosen.addAll(byAngle[s].ids())
            for (id in byEle[s].ids()) if (chosen.size < perSector) chosen.add(id)
            out.addAll(chosen)
        }
        return out.toLongArray()
    }

    /** Les [n] meilleurs scores vus, du meilleur au moins bon (n petit : insertion simple). */
    private class Best(private val n: Int) {
        private val id = LongArray(n)
        private val score = DoubleArray(n)
        private var size = 0

        fun offer(newId: Long, s: Double) {
            if (n == 0 || (size == n && s <= score[n - 1])) return
            var k = if (size < n) size++ else n - 1
            while (k > 0 && score[k - 1] < s) {
                score[k] = score[k - 1]
                id[k] = id[k - 1]
                k--
            }
            score[k] = s
            id[k] = newId
        }

        fun ids(): List<Long> = id.take(size)
    }
}
