package fr.kestcequecepic

import android.app.Application
import androidx.datastore.preferences.core.emptyPreferences
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import fr.kestcequecepic.core.DeviceOrientation
import fr.kestcequecepic.core.GeoMath
import fr.kestcequecepic.core.LocationTracker
import fr.kestcequecepic.core.OrientationAngles
import fr.kestcequecepic.core.Position
import fr.kestcequecepic.core.SettingsKeys
import fr.kestcequecepic.core.WorldMagneticModel
import fr.kestcequecepic.core.favoritesFromJson
import fr.kestcequecepic.core.favoritesToJson
import fr.kestcequecepic.core.setFavoritesJson
import fr.kestcequecepic.core.setManualPosition
import fr.kestcequecepic.core.setUiSettings
import fr.kestcequecepic.core.settingsStore
import fr.kestcequecepic.data.DemoPeaksSource
import fr.kestcequecepic.data.FavPoint
import fr.kestcequecepic.data.MarkerKind
import fr.kestcequecepic.data.Peak
import fr.kestcequecepic.data.PeakSight
import fr.kestcequecepic.data.PeakSource
import fr.kestcequecepic.data.PeakSourceFactory
import fr.kestcequecepic.data.normalizeName
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Chef d'orchestre : capteurs -> position/orientation -> sommets projetables.
 * Toutes les donnees vivent dans l'appareil, rien n'en sort.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class AppViewModel(app: Application) : AndroidViewModel(app) {

    private val orientationSensor = DeviceOrientation(app)
    private val tracker = LocationTracker(app)

    /**
     * Source de sommets, initialisee paresseusement HORS du thread principal.
     * Repli automatique sur le jeu de demonstration en cas d'absence/erreur.
     */
    private var peakSource: PeakSource? = null

    private fun peakSourceOrCreate(): PeakSource =
        peakSource ?: runCatching {
            PeakSourceFactory.create(getApplication())
        }.getOrElse { DemoPeaksSource }.also { peakSource = it }

    // --- Orientation (boussole magnetique) ---

    val angles: StateFlow<OrientationAngles> = orientationSensor.angles

    /** Intensite magnetique ambiante mesuree par le telephone (µT). */
    val magFieldMicroT: StateFlow<Float> = orientationSensor.magFieldMicroT

    fun startOrientation() = orientationSensor.start()

    fun stopOrientation() = orientationSensor.stop()

    /** Incremente apres chaque changement de permission pour relancer le flux GPS. */
    val permissionTick = MutableStateFlow(0)

    // --- Reglages ---

    data class AppSettings(
        val labelDensity: Int = 1, // 0 peu, 1 normal, 2 beaucoup
        val keepScreenOn: Boolean = false,
        val maxBrightness: Boolean = false,
    )

    val settings: StateFlow<AppSettings> = app.settingsStore.data
        .catch { emit(emptyPreferences()) }
        .map { p ->
            AppSettings(
                p[SettingsKeys.LABEL_DENSITY] ?: 1,
                p[SettingsKeys.KEEP_SCREEN_ON] ?: false,
                p[SettingsKeys.MAX_BRIGHTNESS] ?: false,
            )
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())

    fun setLabelDensity(density: Int) {
        viewModelScope.launch {
            getApplication<Application>().setUiSettings(labelDensity = density)
        }
    }

    fun setKeepScreenOn(enabled: Boolean) {
        viewModelScope.launch {
            getApplication<Application>().setUiSettings(keepScreenOn = enabled)
        }
    }

    fun setMaxBrightness(enabled: Boolean) {
        viewModelScope.launch {
            getApplication<Application>().setUiSettings(maxBrightness = enabled)
        }
    }

    // --- Favoris & waypoints personnels (stockage local) ---

    val favorites: StateFlow<List<FavPoint>> = app.settingsStore.data
        .catch { emit(emptyPreferences()) }
        .map { p -> favoritesFromJson(p[SettingsKeys.FAVORITES_JSON] ?: "[]") }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private fun writeFavorites(points: List<FavPoint>) {
        viewModelScope.launch {
            getApplication<Application>().setFavoritesJson(favoritesToJson(points))
        }
    }

    /** Ajoute/retire un sommet des favoris. */
    fun toggleFavorite(peak: Peak) {
        val current = favorites.value
        val next =
            if (current.any { it.id == peak.id }) {
                current.filterNot { it.id == peak.id }
            } else {
                current + FavPoint(peak.id, peak.name, peak.latDeg, peak.lonDeg, peak.eleM, custom = false)
            }
        writeFavorites(next)
    }

    /** Enregistre un waypoint personnel (nom libre, ex. « mon bivouac »). */
    fun addCustomPoint(name: String, lat: Double, lon: Double, eleM: Int) {
        val trimmed = name.ifBlank { "Point perso" }
        writeFavorites(
            favorites.value +
                FavPoint(
                    id = -System.currentTimeMillis(),
                    name = trimmed,
                    latDeg = lat,
                    lonDeg = lon,
                    eleM = eleM,
                    custom = true,
                ),
        )
    }

    fun removePoint(id: Long) {
        writeFavorites(favorites.value.filterNot { it.id == id })
    }

    // --- Position (GPS hors-ligne ou manuelle) ---

    val location = permissionTick
        .flatMapLatest { tracker.locations() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(10_000), null)

    private data class ManualPos(
        val enabled: Boolean,
        val lat: Double,
        val lon: Double,
        val altM: Float,
    )

    private val manual = app.settingsStore.data
        .catch { emit(emptyPreferences()) }
        .map { p ->
            ManualPos(
                p[SettingsKeys.MANUAL_ENABLED] ?: false,
                p[SettingsKeys.MANUAL_LAT] ?: 0.0,
                p[SettingsKeys.MANUAL_LON] ?: 0.0,
                p[SettingsKeys.MANUAL_ALT_M] ?: 0f,
            )
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, ManualPos(false, 0.0, 0.0, 0f))

    val position: StateFlow<Position?> = combine(manual, location) { m, gps ->
        when {
            m.enabled -> Position(m.lat, m.lon, m.altM.toDouble(), isManual = true, hasGpsFix = gps != null)
            gps != null -> Position(gps.latitude, gps.longitude, gps.altitude, isManual = false, hasGpsFix = true)
            else -> null
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(10_000), null)

    /**
     * Declinaison magnetique a la position courante (degres, positive = est).
     * Modele WMM2025 (NOAA) embarque, calcule 100 % hors-ligne.
     */
    val declinationDeg: StateFlow<Double> = position
        .map { pos ->
            pos?.let {
                WorldMagneticModel.declinationDeg(
                    it.latDeg, it.lonDeg, it.altM, System.currentTimeMillis(),
                )
            } ?: 0.0
        }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(10_000), 0.0)

    /** Vrai si le champ magnetique ambiant s'ecarte du champ attendu (WMM). */
    val compassDisturbed: StateFlow<Boolean> =
        combine(magFieldMicroT, position) { measured, pos ->
            if (measured <= 0f || pos == null) {
                false
            } else {
                val expected = WorldMagneticModel.totalIntensityNanoT(
                    pos.latDeg, pos.lonDeg, pos.altM, System.currentTimeMillis(),
                )
                abs(measured - expected) > DISTURBANCE_THRESHOLD_MICRO_T
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(10_000), false)

    // --- Sommets visibles (importance : altitude d'abord, proximité ensuite) ---

    val sights: StateFlow<List<PeakSight>> =
        combine(position, settings, favorites) { pos, s, favs ->
            computeSights(pos, s, favs)
        }
            .flowOn(Dispatchers.Default)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(10_000), emptyList())

    private fun computeSights(
        pos: Position?,
        settings: AppSettings,
        favorites: List<FavPoint>,
    ): List<PeakSight> {
        if (pos == null) return emptyList()

        // Sommets + favoris/waypoints, angles precalcules une fois par position.
        val pool = peakSourceOrCreate()
            .peaksWithin(pos.latDeg, pos.lonDeg, RADIUS_KM)
            .map { it.toSight(pos, MarkerKind.PEAK) } +
            favorites.mapNotNull { fav ->
                val within = run {
                    val dx = (fav.lonDeg - pos.lonDeg) * 111.32 * Math.cos(Math.toRadians(pos.latDeg))
                    val dy = (fav.latDeg - pos.latDeg) * 111.32
                    dx * dx + dy * dy <= RADIUS_KM * RADIUS_KM
                }
                if (!within) null else fav.toSight(pos)
            }

        // Selection : tout ce qui est proche + les plus hauts sommets au loin.
        val cap = DISPLAY_CAPS[settings.labelDensity.coerceIn(0, DISPLAY_CAPS.size - 1)]
        val near = pool.filter { it.groundDistKm <= NEAR_KM }
        val important = pool
            .filter { it.groundDistKm > NEAR_KM }
            .sortedByDescending { it.peak.eleM }
            .take(cap)

        return (near + important)
            .distinctBy { it.peak.id }
            .sortedByDescending { it.peak.eleM } // ordre d'importance pour l'affichage
    }

    private fun Peak.toSight(pos: Position, kind: MarkerKind = MarkerKind.PEAK): PeakSight {
        val enu = GeoMath.enuOf(pos.latDeg, pos.lonDeg, pos.altM, latDeg, lonDeg, eleM.toDouble())
        val dEle = if (eleM > 0 && pos.altM > 1.0) (eleM - pos.altM).roundToInt() else 0
        return PeakSight(this, enu.azimuthDeg, enu.elevationDeg, enu.groundDistM / 1000.0, dEle, kind)
    }

    private fun FavPoint.toSight(pos: Position): PeakSight =
        Peak(
            id = id,
            name = name,
            latDeg = latDeg,
            lonDeg = lonDeg,
            eleM = eleM,
        ).toSight(pos, if (custom) MarkerKind.CUSTOM else MarkerKind.FAVORITE)

    /** Recherche de sommet par prefixe de nom, avec angles et distances. */
    suspend fun searchSights(rawPrefix: String): List<PeakSight> {
        val prefix = normalizeName(rawPrefix)
        if (prefix.length < 2) return emptyList()
        return withContext(Dispatchers.Default) {
            val pos = position.value
            peakSourceOrCreate().searchByName(prefix, SEARCH_LIMIT).map { p ->
                if (pos == null) {
                    PeakSight(p, 0.0, 0.0, 0.0, 0)
                } else {
                    p.toSight(pos)
                }
            }
        }
    }

    fun setManualPosition(enabled: Boolean, lat: Double, lon: Double, altM: Float) {
        viewModelScope.launch {
            getApplication<Application>().setManualPosition(enabled, lat, lon, altM)
        }
    }

    companion object {
        private const val RADIUS_KM = 300.0
        private const val NEAR_KM = 15.0
        private const val SEARCH_LIMIT = 30
        private const val DISTURBANCE_THRESHOLD_MICRO_T = 15.0
        private val DISPLAY_CAPS = intArrayOf(80, 160, 260)
    }
}
