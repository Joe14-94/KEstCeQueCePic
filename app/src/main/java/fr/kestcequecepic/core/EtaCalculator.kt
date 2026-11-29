package fr.kestcequecepic.core

/**
 * Estimation du temps de marche (ETA) — règle de Naismith-Douglas,
 * paramétrable par l'utilisateur. 100 % local.
 *
 * Formule : temps = dist / vitessePlat + D+ / montee + D- / descente
 * (descente comptée négativement si douce, nulle si raide — les genoux
 * ralentissent, cf. ajustements Tranter).
 */
object EtaCalculator {

    /** Allure de l'utilisateur, réglable dans Réglages. */
    data class Pace(
        val flatKmh: Double = 5.0,     // km/h à plat
        val upMph: Double = 600.0,     // m/h en montée
        val downMph: Double = 1000.0,  // m/h en descente douce
        val terrainFactor: Double = 1.0, // 1.0 normal, 1.3 éboulis/neige, 1.5 groupe lent
    )

    data class EtaResult(
        val hours: Double,
        val dPlusM: Int,
        val dMinusM: Int,
        val steepDescent: Boolean,
    ) {
        /** "2 h 10" */
        fun format(): String {
            val totalMin = (hours * 60).toInt()
            return "${totalMin / 60} h ${"%02d".format(totalMin % 60)}"
        }
    }

    /**
     * @param distKm distance à vol d'oiseau (le sentier est plus long : on applique
     *   un facteur de sinuosité paramétrable, 1.15 par défaut)
     * @param dPlusM / dMinusM dénivelés depuis la position courante
     * @param sinuosity facteur sentier vs vol d'oiseau
     */
    fun compute(
        distKm: Double,
        dPlusM: Int,
        dMinusM: Int,
        steepDescent: Boolean,
        pace: Pace,
        sinuosity: Double = 1.15,
    ): EtaResult {
        val realDistKm = distKm * sinuosity
        var hours = realDistKm / pace.flatKmh
        if (dPlusM > 0) hours += dPlusM / pace.upMph
        // Descente : comptée si douce ; si raide, on ralentit (pénalité x1,5).
        if (dMinusM > 0) {
            hours += if (steepDescent) dMinusM / (pace.downMph / 1.5) else dMinusM / pace.downMph
        }
        hours *= pace.terrainFactor
        return EtaResult(hours, dPlusM, dMinusM, steepDescent)
    }
}
