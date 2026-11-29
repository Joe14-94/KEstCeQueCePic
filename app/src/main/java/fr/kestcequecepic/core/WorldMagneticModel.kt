package fr.kestcequecepic.core

import java.util.Calendar
import java.util.GregorianCalendar
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Modèle magnétique mondial WMM2025 (coefficients NOAA/NCEI, domaine public).
 * Calcule la déclinaison magnétique 100 % hors-ligne.
 *
 * Implémentation validée contre pygeomag : écart < 0,001° sur six points
 * de test (Chamonix, Paris, Oslo, Tenerife, Reykjavik, Nice — mer et
 * altitude) ; voir data-pipeline/scripts/test_wmm.py.
 */
object WorldMagneticModel {

    private const val A_WGS = 6378.137 // km
    private const val F_WGS = 1.0 / 298.257223563
    private const val E2 = F_WGS * (2.0 - F_WGS)
    private const val A_MAG = 6371.2 // km, rayon de référence géomagnétique
    private const val EPOCH = 2025.0
    private const val N_MAX = 12

    /** WMM2025.COF : n, m, g (nT), h (nT), dg (nT/an), dh (nT/an). */
    private val COF = arrayOf(
        doubleArrayOf(1.0, 0.0, -29351.8, 0.0, 12.0, 0.0),
        doubleArrayOf(1.0, 1.0, -1410.8, 4545.4, 9.7, -21.5),
        doubleArrayOf(2.0, 0.0, -2556.6, 0.0, -11.6, 0.0),
        doubleArrayOf(2.0, 1.0, 2951.1, -3133.6, -5.2, -27.7),
        doubleArrayOf(2.0, 2.0, 1649.3, -815.1, -8.0, -12.1),
        doubleArrayOf(3.0, 0.0, 1361.0, 0.0, -1.3, 0.0),
        doubleArrayOf(3.0, 1.0, -2404.1, -56.6, -4.2, 4.0),
        doubleArrayOf(3.0, 2.0, 1243.8, 237.5, 0.4, -0.3),
        doubleArrayOf(3.0, 3.0, 453.6, -549.5, -15.6, -4.1),
        doubleArrayOf(4.0, 0.0, 895.0, 0.0, -1.6, 0.0),
        doubleArrayOf(4.0, 1.0, 799.5, 278.6, -2.4, -1.1),
        doubleArrayOf(4.0, 2.0, 55.7, -133.9, -6.0, 4.1),
        doubleArrayOf(4.0, 3.0, -281.1, 212.0, 5.6, 1.6),
        doubleArrayOf(4.0, 4.0, 12.1, -375.6, -7.0, -4.4),
        doubleArrayOf(5.0, 0.0, -233.2, 0.0, 0.6, 0.0),
        doubleArrayOf(5.0, 1.0, 368.9, 45.4, 1.4, -0.5),
        doubleArrayOf(5.0, 2.0, 187.2, 220.2, 0.0, 2.2),
        doubleArrayOf(5.0, 3.0, -138.7, -122.9, 0.6, 0.4),
        doubleArrayOf(5.0, 4.0, -142.0, 43.0, 2.2, 1.7),
        doubleArrayOf(5.0, 5.0, 20.9, 106.1, 0.9, 1.9),
        doubleArrayOf(6.0, 0.0, 64.4, 0.0, -0.2, 0.0),
        doubleArrayOf(6.0, 1.0, 63.8, -18.4, -0.4, 0.3),
        doubleArrayOf(6.0, 2.0, 76.9, 16.8, 0.9, -1.6),
        doubleArrayOf(6.0, 3.0, -115.7, 48.8, 1.2, -0.4),
        doubleArrayOf(6.0, 4.0, -40.9, -59.8, -0.9, 0.9),
        doubleArrayOf(6.0, 5.0, 14.9, 10.9, 0.3, 0.7),
        doubleArrayOf(6.0, 6.0, -60.7, 72.7, 0.9, 0.9),
        doubleArrayOf(7.0, 0.0, 79.5, 0.0, -0.0, 0.0),
        doubleArrayOf(7.0, 1.0, -77.0, -48.9, -0.1, 0.6),
        doubleArrayOf(7.0, 2.0, -8.8, -14.4, -0.1, 0.5),
        doubleArrayOf(7.0, 3.0, 59.3, -1.0, 0.5, -0.8),
        doubleArrayOf(7.0, 4.0, 15.8, 23.4, -0.1, 0.0),
        doubleArrayOf(7.0, 5.0, 2.5, -7.4, -0.8, -1.0),
        doubleArrayOf(7.0, 6.0, -11.1, -25.1, -0.8, 0.6),
        doubleArrayOf(7.0, 7.0, 14.2, -2.3, 0.8, -0.2),
        doubleArrayOf(8.0, 0.0, 23.2, 0.0, -0.1, 0.0),
        doubleArrayOf(8.0, 1.0, 10.8, 7.1, 0.2, -0.2),
        doubleArrayOf(8.0, 2.0, -17.5, -12.6, 0.0, 0.5),
        doubleArrayOf(8.0, 3.0, 2.0, 11.4, 0.5, -0.4),
        doubleArrayOf(8.0, 4.0, -21.7, -9.7, -0.1, 0.4),
        doubleArrayOf(8.0, 5.0, 16.9, 12.7, 0.3, -0.5),
        doubleArrayOf(8.0, 6.0, 15.0, 0.7, 0.2, -0.6),
        doubleArrayOf(8.0, 7.0, -16.8, -5.2, -0.0, 0.3),
        doubleArrayOf(8.0, 8.0, 0.9, 3.9, 0.2, 0.2),
        doubleArrayOf(9.0, 0.0, 4.6, 0.0, -0.0, 0.0),
        doubleArrayOf(9.0, 1.0, 7.8, -24.8, -0.1, -0.3),
        doubleArrayOf(9.0, 2.0, 3.0, 12.2, 0.1, 0.3),
        doubleArrayOf(9.0, 3.0, -0.2, 8.3, 0.3, -0.3),
        doubleArrayOf(9.0, 4.0, -2.5, -3.3, -0.3, 0.3),
        doubleArrayOf(9.0, 5.0, -13.1, -5.2, 0.0, 0.2),
        doubleArrayOf(9.0, 6.0, 2.4, 7.2, 0.3, -0.1),
        doubleArrayOf(9.0, 7.0, 8.6, -0.6, -0.1, -0.2),
        doubleArrayOf(9.0, 8.0, -8.7, 0.8, 0.1, 0.4),
        doubleArrayOf(9.0, 9.0, -12.9, 10.0, -0.1, 0.1),
        doubleArrayOf(10.0, 0.0, -1.3, 0.0, 0.1, 0.0),
        doubleArrayOf(10.0, 1.0, -6.4, 3.3, 0.0, 0.0),
        doubleArrayOf(10.0, 2.0, 0.2, 0.0, 0.1, -0.0),
        doubleArrayOf(10.0, 3.0, 2.0, 2.4, 0.1, -0.2),
        doubleArrayOf(10.0, 4.0, -1.0, 5.3, -0.0, 0.1),
        doubleArrayOf(10.0, 5.0, -0.6, -9.1, -0.3, -0.1),
        doubleArrayOf(10.0, 6.0, -0.9, 0.4, 0.0, 0.1),
        doubleArrayOf(10.0, 7.0, 1.5, -4.2, -0.1, 0.0),
        doubleArrayOf(10.0, 8.0, 0.9, -3.8, -0.1, -0.1),
        doubleArrayOf(10.0, 9.0, -2.7, 0.9, -0.0, 0.2),
        doubleArrayOf(10.0, 10.0, -3.9, -9.1, -0.0, -0.0),
        doubleArrayOf(11.0, 0.0, 2.9, 0.0, 0.0, 0.0),
        doubleArrayOf(11.0, 1.0, -1.5, 0.0, -0.0, -0.0),
        doubleArrayOf(11.0, 2.0, -2.5, 2.9, 0.0, 0.1),
        doubleArrayOf(11.0, 3.0, 2.4, -0.6, 0.0, -0.0),
        doubleArrayOf(11.0, 4.0, -0.6, 0.2, 0.0, 0.1),
        doubleArrayOf(11.0, 5.0, -0.1, 0.5, -0.1, -0.0),
        doubleArrayOf(11.0, 6.0, -0.6, -0.3, 0.0, -0.0),
        doubleArrayOf(11.0, 7.0, -0.1, -1.2, -0.0, 0.1),
        doubleArrayOf(11.0, 8.0, 1.1, -1.7, -0.1, -0.0),
        doubleArrayOf(11.0, 9.0, -1.0, -2.9, -0.1, 0.0),
        doubleArrayOf(11.0, 10.0, -0.2, -1.8, -0.1, 0.0),
        doubleArrayOf(11.0, 11.0, 2.6, -2.3, -0.1, 0.0),
        doubleArrayOf(12.0, 0.0, -2.0, 0.0, 0.0, 0.0),
        doubleArrayOf(12.0, 1.0, -0.2, -1.3, 0.0, -0.0),
        doubleArrayOf(12.0, 2.0, 0.3, 0.7, -0.0, 0.0),
        doubleArrayOf(12.0, 3.0, 1.2, 1.0, -0.0, -0.1),
        doubleArrayOf(12.0, 4.0, -1.3, -1.4, -0.0, 0.1),
        doubleArrayOf(12.0, 5.0, 0.6, -0.0, -0.0, -0.0),
        doubleArrayOf(12.0, 6.0, 0.6, 0.6, 0.1, -0.0),
        doubleArrayOf(12.0, 7.0, 0.5, -0.1, -0.0, -0.0),
        doubleArrayOf(12.0, 8.0, -0.1, 0.8, 0.0, 0.0),
        doubleArrayOf(12.0, 9.0, -0.4, 0.1, 0.0, -0.0),
        doubleArrayOf(12.0, 10.0, -0.2, -1.0, -0.1, -0.0),
        doubleArrayOf(12.0, 11.0, -1.3, 0.1, -0.0, 0.0),
        doubleArrayOf(12.0, 12.0, -0.7, 0.2, -0.1, -0.1),
    )

    /** Déclinaison magnétique en degrés (positive = vers l'est). */
    fun declinationDeg(latDeg: Double, lonDeg: Double, altM: Double, timeMillis: Long): Double =
        fieldAt(latDeg, lonDeg, altM, decimalYear(timeMillis)).first

    /** Intensité totale du champ en nanoteslas (comparée au magnétomètre). */
    fun totalIntensityNanoT(latDeg: Double, lonDeg: Double, altM: Double, timeMillis: Long): Double =
        fieldAt(latDeg, lonDeg, altM, decimalYear(timeMillis)).second

    /** Déclinaison à une année décimale donnée — forme pure, testable (JUnit). */
    fun declinationDegAt(latDeg: Double, lonDeg: Double, altM: Double, yearDecimal: Double): Double =
        fieldAt(latDeg, lonDeg, altM, yearDecimal).first

    /** Intensité totale à une année décimale donnée — forme pure, testable. */
    fun totalIntensityNanoTAt(latDeg: Double, lonDeg: Double, altM: Double, yearDecimal: Double): Double =
        fieldAt(latDeg, lonDeg, altM, yearDecimal).second

    /** Champ géomagnétique : déclinaison (deg) + intensité totale (nT). */
    fun fieldAt(latDeg: Double, lonDeg: Double, altM: Double, yearDecimal: Double): Pair<Double, Double> {
        val phi = Math.toRadians(latDeg)
        val lam = Math.toRadians(lonDeg)
        val h = altM / 1000.0

        // Géodésique -> géocentrique (WGS84)
        val sPhi = sin(phi)
        val n = A_WGS / sqrt(1.0 - E2 * sPhi * sPhi)
        val x = (n + h) * cos(phi) * cos(lam)
        val y = (n + h) * cos(phi) * sin(lam)
        val z = (n * (1.0 - E2) + h) * sPhi
        val r = sqrt(x * x + y * y + z * z)
        val phiC = asin(z / r)

        val dt = yearDecimal - EPOCH

        val s = sin(phiC)
        val c = cos(phiC).coerceAtLeast(1e-12)

        // Legendre Schmidt semi-normalisées et dérivées (récursion Chapman-Bartels)
        val p = Array(13) { DoubleArray(13) }
        val dp = Array(13) { DoubleArray(13) }
        p[0][0] = 1.0
        p[1][0] = s
        p[1][1] = c
        dp[0][0] = 0.0
        dp[1][0] = c
        dp[1][1] = -s
        for (n in 2..N_MAX) {
            val k = sqrt((2.0 * n - 1.0) / (2.0 * n))
            p[n][n] = k * c * p[n - 1][n - 1]
            dp[n][n] = k * (c * dp[n - 1][n - 1] - s * p[n - 1][n - 1])
            for (m in 0 until n) {
                val knm = sqrt((n * n - m * m).toDouble())
                val knm1 = sqrt(((n - 1) * (n - 1) - m * m).toDouble())
                p[n][m] = ((2.0 * n - 1.0) * s * p[n - 1][m] - knm1 * p[n - 2][m]) / knm
                dp[n][m] = (
                    (2.0 * n - 1.0) * (c * p[n - 1][m] + s * dp[n - 1][m]) - knm1 * dp[n - 2][m]
                    ) / knm
            }
        }

        val ar = A_MAG / r
        var bx = 0.0 // nord (géocentrique)
        var by = 0.0 // est
        var bz = 0.0 // bas (vers le centre)
        for (row in COF) {
            val n = row[0].toInt()
            val m = row[1].toInt()
            val gct = row[2] + dt * row[4]
            val hct = row[3] + dt * row[5]
            val arn = ar.pow(n + 2.0)
            val cm = cos(m * lam)
            val sm = sin(m * lam)
            bz += arn * (n + 1) * (gct * cm + hct * sm) * p[n][m]
            bx -= arn * (gct * cm + hct * sm) * dp[n][m]
            by += arn * m * (gct * sm - hct * cm) * p[n][m] / c
        }

        // Rotation géocentrique -> géodésique
        val psi = phi - phiC
        val xg = bx * cos(psi) - bz * sin(psi)
        val zg = bz * cos(psi) + bx * sin(psi)
        val declination = Math.toDegrees(atan2(by, xg))
        val intensity = sqrt(xg * xg + by * by + zg * zg)
        return declination to intensity
    }

    /** Année décimale depuis l'horloge de l'appareil (hors-ligne). */
    private fun decimalYear(timeMillis: Long): Double {
        val cal = GregorianCalendar()
        cal.timeInMillis = timeMillis
        val year = cal.get(Calendar.YEAR)
        val dayOfYear = cal.get(Calendar.DAY_OF_YEAR)
        val daysInYear = if (cal.isLeapYear(year)) 366.0 else 365.0
        return year + (dayOfYear - 0.5) / daysInYear
    }

    /** Le WMM2025 embarqué est valide de 2025.0 à 2030.0 (5 ans). */
    fun isBeyondValidUntil(timeMillis: Long): Boolean = decimalYear(timeMillis) > 2030.0
}
