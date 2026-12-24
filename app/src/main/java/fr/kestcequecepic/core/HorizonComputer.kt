package fr.kestcequecepic.core

import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.sin
import kotlin.math.sin as sinr

/**
 * Calcul de l'horizon terrain (M2) : pour chaque azimut, l'angle maximum
 * du relief visible en tenant compte de la courbure terrestre et de la
 * réfraction standard (rayon effectif 7/6).
 *
 * Forme pure : le terrain est fourni par un échantillonneur
 * (lat, lon) -> altitude_m — testable unitairement.
 */
object HorizonComputer {

    private const val EARTH_R = 6371000.0
    private const val R_EFF = EARTH_R * 7.0 / 6.0 // réfraction standard
    private const val AZ_STEP_DEG = 0.5
    const val AZ_COUNT = 720 // 360 / 0.5
    // Rayons commençant à ~900 m : à ~460 m/pixel, le pixel propre de
    // l'observateur peut être 400+ m au-dessus du vrai sol en pente —
    // il produisait une muraille fantôme à +49° (retour terrain v0.4.3/v0.4.4).
    private const val D_START = 900.0 // m
    private const val D_GROWTH = 1.02 // 1.035 donnait un pas de ~10 km à 300 km
    private const val D_MAX = 300_000.0
    // Sous tout relief possible. À -8,6° (avant v0.9.0), un repère vu plus bas depuis
    // un sommet passait pour masqué alors que rien n'était devant lui.
    private const val BEST_INIT = -1.5 // rad

    /** Hauteur de l'œil au-dessus du sol (m) — le point de vue reel. */
    const val EYE_HEIGHT_M = 1.6

    /** Écart max toléré sous le sol du DEM avant de juger l'altitude déclarée absurde. */
    private const val MAX_BELOW_DEM_M = 600.0

    /**
     * Altitude de l'observateur UTILISÉE PARTOUT (ligne de crête ET sommets) :
     * l'altitude déclarée (GPS, baromètre ou saisie manuelle) prime quand elle
     * est plausible ; sinon (champ laissé vide = 0 m, GPS aberrant) le sol du
     * DEM. Avant, seule la crête était ancrée : avec une position manuelle sans
     * altitude, les sommets étaient vus depuis 0 m (+17° de trop à 4 km).
     */
    fun anchorAltitudeM(declaredM: Double, demGroundM: Double?): Double = when {
        demGroundM == null -> declaredM
        // 0 exactement = « non renseignée » (champ vide, fix GPS sans altitude).
        // Sans ce cas, un sol sous 600 m passait le test de plausibilité et la
        // vue était calculée depuis 0 m (v0.7.1). Au bord de la mer, DEM ≈ 0.
        declaredM == 0.0 -> demGroundM
        declaredM > demGroundM - MAX_BELOW_DEM_M -> declaredM
        else -> demGroundM
    }

    /** Lissage du profil final : moyenne glissante sur ±[SMOOTH_RADIUS] bacs. */
    private const val SMOOTH_RADIUS = 2

    /**
     * @param sampler (lat, lon) -> altitude terrain en mètres (double, interpolable)
     * @param dMaxM portée max des rayons (m)
     * @return angle d'horizon en radians pour AZ_COUNT azimuts (pas de 0,5°).
     */
    fun compute(
        sampler: (Double, Double) -> Double,
        obsLatDeg: Double,
        obsLonDeg: Double,
        obsAltM: Double,
        dMaxM: Double = D_MAX,
    ): FloatArray = computeProfile(sampler, obsLatDeg, obsLonDeg, obsAltM, dMaxM).line

    /**
     * Relief vu depuis un point : la ligne de crête, et pour chaque azimut
     * l'angle MAX du relief déjà franchi à chaque distance.
     *
     * La crête seule ne suffit pas à dire si un sommet est masqué : elle contient
     * aussi le relief situé DERRIÈRE lui (v0.7.1 : 26 % des repères visibles
     * cachés à tort sur 6 sites simulés).
     */
    class Profile(
        /** Ligne de crête lissée (radians par azimut de 0,5°). */
        val line: FloatArray,
        private val cumMax: Array<FloatArray>,
    ) {
        /** Angle max (deg) du relief DEVANT un point ; -90 si aucun relief échantillonné. */
        fun maxBeforeDeg(azDeg: Double, distM: Double): Double {
            // Le dernier pixel (~460 m) avant le repère est sa propre pente.
            val limit = distM - OWN_SLOPE_M
            if (limit < D_START) return -90.0
            val steps = cumMax[0].size
            val k = (ln(limit / D_START) / ln(D_GROWTH) + 1e-9).toInt().coerceIn(0, steps - 1)
            val pos = wrap360(azDeg) / AZ_STEP_DEG
            val i0 = pos.toInt() % AZ_COUNT
            val frac = pos - pos.toInt()
            val rad = cumMax[i0][k] * (1.0 - frac) + cumMax[(i0 + 1) % AZ_COUNT][k] * frac
            return Math.toDegrees(rad)
        }

        /**
         * Relief franchi à des distances croissantes : des silhouettes emboîtées (radians
         * par azimut), de la plus PROCHE à la plus lointaine. Peintes de la plus lointaine
         * à la plus proche, elles font ressortir les crêtes situées devant l'horizon.
         */
        fun layers(count: Int): List<FloatArray> {
            val steps = cumMax[0].size
            return (1..count).map { n ->
                val k = (steps * n / count - 1).coerceIn(0, steps - 1)
                smooth(FloatArray(AZ_COUNT) { cumMax[it][k] })
            }
        }
    }

    private fun smooth(raw: FloatArray): FloatArray = FloatArray(AZ_COUNT) { i ->
        var sum = 0f
        for (o in -SMOOTH_RADIUS..SMOOTH_RADIUS) sum += raw[(i + o + AZ_COUNT) % AZ_COUNT]
        sum / (2 * SMOOTH_RADIUS + 1)
    }

    private const val OWN_SLOPE_M = 800.0

    fun computeProfile(
        sampler: (Double, Double) -> Double,
        obsLatDeg: Double,
        obsLonDeg: Double,
        obsAltM: Double,
        dMaxM: Double = D_MAX,
    ): Profile {
        val horizon = FloatArray(AZ_COUNT)
        val steps = generateSequence(D_START) { it * D_GROWTH }.takeWhile { it <= dMaxM }.count()
            .coerceAtLeast(1)
        val cumMax = Array(AZ_COUNT) { FloatArray(steps) { BEST_INIT.toFloat() } }
        val latRad = Math.toRadians(obsLatDeg)
        val sinLat = sinr(latRad)
        val cosLat = cos(latRad)

        for (i in 0 until AZ_COUNT) {
            val azRad = Math.toRadians(i * AZ_STEP_DEG)
            val sinAz = sinr(azRad)
            val cosAz = cos(azRad)

            var best = BEST_INIT
            var d = D_START
            var k = 0
            while (d <= dMaxM) {
                val delta = d / EARTH_R
                val cosDelta = cos(delta)
                val sinDelta = sinr(delta)
                // Destination du grand cercle (sphère — précision suffisante à 300 km)
                val sinLat2 = sinLat * cosDelta + cosLat * sinDelta * cosAz
                val lat2 = Math.toDegrees(asin(sinLat2)) // DEGRES pour l'echantillonneur
                val lon2 = obsLonDeg + Math.toDegrees(
                    atan2(sinAz * sinDelta * cosLat, cosDelta - sinLat * sinLat2),
                )
                val h = sampler(lat2, lon2)
                // Altitude 0 (niveau de la mer) est un terrain VALIDE : toujours
                // calculer — l'horizon marin doit se dessiner correctement.
                // Abaissement apparent dû à la courbure (avec réfraction)
                val drop = d * d / (2.0 * R_EFF)
                val angle = atan2(h - obsAltM - drop, d)
                if (angle > best) best = angle
                cumMax[i][k++] = best.toFloat()
                d *= D_GROWTH
            }
            horizon[i] = best.toFloat()
        }
        // Lissage du profil : le relief reel est lisse a l'oeil ; le brut
        // produisait des dents de scie visibles (retour terrain v0.4.x).
        return Profile(smooth(horizon), cumMax)
    }

    /** Angle d'horizon au bac le plus proche pour un azimut (deg). */
    fun angleAt(horizon: FloatArray, azDeg: Double): Float {
        val az = ((azDeg % 360.0) + 360.0) % 360.0
        return horizon[(az / AZ_STEP_DEG).toInt() % AZ_COUNT]
    }

    /**
     * Angle d'horizon INTERPOLE lineairement entre les bacs de 0,5° :
     * sans interpolation, la silhouette presentait des marches d'escalier
     * de ~9 px (runs horizontaux + sauts verticaux) — retour terrain v0.4.2.
     */
    fun angleAtInterp(horizon: FloatArray, azDeg: Double): Float {
        val az = ((azDeg % 360.0) + 360.0) % 360.0
        val pos = az / AZ_STEP_DEG
        val i0 = pos.toInt() % AZ_COUNT
        val i1 = (i0 + 1) % AZ_COUNT
        val frac = (pos - pos.toInt()).toFloat()
        return horizon[i0] * (1f - frac) + horizon[i1] * frac
    }

    /** Elevation apparente d'un point à distance d, avec courbure+réfraction. */
    fun apparentElevationRad(hTarget: Double, hObserver: Double, distM: Double): Double {
        val drop = distM * distM / (2.0 * R_EFF)
        return atan2(hTarget - hObserver - drop, distM)
    }
}
