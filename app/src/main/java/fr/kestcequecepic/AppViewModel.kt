package fr.kestcequecepic

import android.app.Application
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.edit
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import fr.kestcequecepic.core.Accessibility
import fr.kestcequecepic.core.BaroAltitude
import fr.kestcequecepic.core.BatteryMonitor
import fr.kestcequecepic.core.DeviceOrientation
import fr.kestcequecepic.core.EtaCalculator
import fr.kestcequecepic.core.FarPeakSelector
import fr.kestcequecepic.core.FarPoints
import fr.kestcequecepic.core.GeoMath
import fr.kestcequecepic.core.HorizonComputer
import fr.kestcequecepic.core.LocationTracker
import fr.kestcequecepic.core.OrientationAngles
import fr.kestcequecepic.core.PanoramaView
import fr.kestcequecepic.core.Position
import fr.kestcequecepic.core.ReleaseInfo
import fr.kestcequecepic.core.SacLevel
import fr.kestcequecepic.core.SettingsKeys
import fr.kestcequecepic.core.UpdateChecker
import fr.kestcequecepic.core.WorldMagneticModel
import fr.kestcequecepic.core.favoritesFromJson
import fr.kestcequecepic.core.favoritesToJson
import fr.kestcequecepic.core.refractionDeg
import fr.kestcequecepic.core.setManualPosition
import fr.kestcequecepic.core.calibAzOffsetDeg
import fr.kestcequecepic.core.setUiSettings
import fr.kestcequecepic.core.settingsStore
import fr.kestcequecepic.core.trueAzimuthDeg
import fr.kestcequecepic.core.wrap180
import fr.kestcequecepic.data.BundledPeakSource
import fr.kestcequecepic.data.Changelog
import fr.kestcequecepic.data.DemoPeaksSource
import fr.kestcequecepic.data.FavPoint
import fr.kestcequecepic.data.MarkerKind
import fr.kestcequecepic.data.Peak
import fr.kestcequecepic.data.PeakKind
import fr.kestcequecepic.data.PeakSight
import fr.kestcequecepic.data.PeakSource
import fr.kestcequecepic.data.AppVersion
import fr.kestcequecepic.data.TerrainSource
import fr.kestcequecepic.data.TrailSource
import fr.kestcequecepic.data.Visibility
import fr.kestcequecepic.data.searchTokens
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.roundToInt

/** Quelle base de sommets alimente l'application (affichee a l'utilisateur). */
enum class DataSource {
    /** Base europeenne presente dans l'APK, copie en cours vers l'espace prive. */
    PREPARING_EUROPE,

    /** Base europeenne operationnelle. */
    EUROPE,

    /** Jeu de demonstration (~60 sommets) — base absente ou corrompue. */
    DEMO,
}

/**
 * Chef d'orchestre : capteurs -> position/orientation -> sommets projetables.
 * Toutes les donnees vivent dans l'appareil, rien n'en sort.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class AppViewModel(app: Application) : AndroidViewModel(app) {

    private val orientationSensor = DeviceOrientation(app)
    private val tracker = LocationTracker(app)
    private val baro = BaroAltitude(app)
    private val terrain = TerrainSource(app)
    private val batteryMonitor = BatteryMonitor(app)

    /** Mode economie batterie (< 15 %, hors charge) : capteurs/GPS ralentis. */
    val powerSave: StateFlow<Boolean> = batteryMonitor.powerSave

    /** Vrai si le pack terrain (silhouettes) est embarqué dans cet APK. */
    val terrainAvailable: Boolean
        get() = terrain.isAvailable()

    // --- Version installée & détection de mise à jour (hors-ligne) ---

    private val packageInfo = runCatching {
        app.packageManager.getPackageInfo(app.packageName, 0)
    }.getOrNull()

    private val currentVersionCode: Int =
        if (android.os.Build.VERSION.SDK_INT >= 28) {
            packageInfo?.longVersionCode?.toInt() ?: 0
        } else {
            @Suppress("DEPRECATION")
            packageInfo?.versionCode ?: 0
        }

    /** Version installée pour affichage : « 0.1.1 (2) ». */
    val installedVersion: String =
        "${packageInfo?.versionName ?: "?"} ($currentVersionCode)"

    /** Nouvelle version détectée au lancement : (version, première installation ?). */
    private val _whatsNew = MutableStateFlow<Pair<AppVersion, Boolean>?>(null)
    val whatsNew: StateFlow<Pair<AppVersion, Boolean>?> = _whatsNew.asStateFlow()

    fun dismissWhatsNew() {
        _whatsNew.value = null
    }

    // --- Nouvelle version sur GitHub (opt-in, seul accès réseau de l'app) ---

    sealed interface UpdateState {
        data object Idle : UpdateState
        data object Checking : UpdateState
        data object UpToDate : UpdateState
        data class Available(val release: ReleaseInfo) : UpdateState
        data class Failed(val reason: String) : UpdateState
    }

    private val _updateState = MutableStateFlow<UpdateState>(UpdateState.Idle)

    /** Résultat de la dernière vérification (affiché dans Réglages). */
    val updateState: StateFlow<UpdateState> = _updateState.asStateFlow()

    private val _updateNotice = MutableStateFlow<ReleaseInfo?>(null)

    /** Nouvelle version à signaler par une fenêtre au lancement (null = rien). */
    val updateNotice: StateFlow<ReleaseInfo?> = _updateNotice.asStateFlow()

    private val installedVersionName: String = packageInfo?.versionName ?: "0"

    /**
     * Vérifie la dernière release GitHub. [manual] = bouton « Vérifier maintenant » :
     * ignore l'intervalle de 24 h et la version « ignorée ».
     */
    fun checkForUpdate(manual: Boolean) {
        if (_updateState.value == UpdateState.Checking) return
        viewModelScope.launch {
            val app = getApplication<Application>()
            val prefs = app.settingsStore.data.first()
            if (!manual) {
                if (prefs[SettingsKeys.UPDATE_CHECK] != true) return@launch
                val last = prefs[SettingsKeys.LAST_UPDATE_CHECK_MS] ?: 0L
                if (System.currentTimeMillis() - last < UpdateChecker.AUTO_INTERVAL_MS) return@launch
            }
            _updateState.value = UpdateState.Checking
            val result = withContext(Dispatchers.IO) { runCatching { UpdateChecker.fetchLatest() } }
            result.onSuccess { release ->
                app.settingsStore.edit { it[SettingsKeys.LAST_UPDATE_CHECK_MS] = System.currentTimeMillis() }
                if (UpdateChecker.isNewer(release.versionName, installedVersionName)) {
                    _updateState.value = UpdateState.Available(release)
                    val dismissed = prefs[SettingsKeys.DISMISSED_UPDATE_TAG]
                    if (manual || dismissed != release.tag) _updateNotice.value = release
                } else {
                    _updateState.value = UpdateState.UpToDate
                }
            }.onFailure { e ->
                _updateState.value = UpdateState.Failed(
                    if (e is java.io.IOException) "pas de connexion ou GitHub injoignable"
                    else e.message ?: e.javaClass.simpleName,
                )
            }
        }
    }

    fun setUpdateCheck(enabled: Boolean) {
        viewModelScope.launch {
            getApplication<Application>().settingsStore.edit { it[SettingsKeys.UPDATE_CHECK] = enabled }
            if (enabled) checkForUpdate(manual = true) else _updateState.value = UpdateState.Idle
        }
    }

    /** Ferme la fenêtre ; [ignoreThisVersion] = ne plus la signaler automatiquement. */
    fun dismissUpdateNotice(ignoreThisVersion: Boolean) {
        val release = _updateNotice.value ?: return
        _updateNotice.value = null
        if (ignoreThisVersion) {
            viewModelScope.launch {
                getApplication<Application>().settingsStore.edit {
                    it[SettingsKeys.DISMISSED_UPDATE_TAG] = release.tag
                }
            }
        }
    }

    /** Vrai si le telephone possede un barometre. */
    val hasBaroSensor: Boolean = baro.hasSensor

    /** Altitude barometrique ancoree sur le GPS (m), ou null tant que non ancoree. */
    val baroAltitudeM: StateFlow<Double?> = baro.altitudeM

    // --- Source de donnees : ouverture explicite, etats visibles ---

    @Volatile // ouverte sur IO, lue par les calculs
    private var peakSource: PeakSource? = null

    val dataSource = MutableStateFlow(
        if (BundledPeakSource.available(app)) DataSource.PREPARING_EUROPE else DataSource.DEMO,
    )

    init {
        // Copie de la base embarquee des le demarrage (pas a la premiere apparition
        // des etiquettes) : l'attente est signalee via dataSource.
        if (dataSource.value == DataSource.PREPARING_EUROPE) {
            android.util.Log.i("KEstCeQueCePic.DB", "copie initiale de la base en cours...")
            viewModelScope.launch(Dispatchers.IO) {
                runCatching { BundledPeakSource.open(getApplication()) }
                    .onSuccess { source ->
                        peakSource = source
                        dataSource.value = DataSource.EUROPE
                        android.util.Log.i("KEstCeQueCePic.DB", "base EUROPE ouverte OK")
                    }
                    .onFailure { e ->
                        android.util.Log.e("KEstCeQueCePic.DB", "ouverture base ECHEC: ${e.message}", e)
                        peakSource = DemoPeaksSource
                        dataSource.value = DataSource.DEMO
                    }
            }
        }
    }

    private fun peakSourceOrCreate(): PeakSource =
        peakSource ?: DemoPeaksSource.also { peakSource = it }

    // --- Orientation (boussole magnetique) ---

    val angles: StateFlow<OrientationAngles> = orientationSensor.angles

    /** Intensite magnetique ambiante mesuree par le telephone (µT). */
    val magFieldMicroT: StateFlow<Float> = orientationSensor.magFieldMicroT

    /** Vrai si Android signale une boussole à calibrer (geste en 8). */
    val compassNeedsCalibration: StateFlow<Boolean> = orientationSensor.needsCalibration

    /** Vrai si l'appareil possede un capteur d'orientation. */
    val hasOrientationSensor: Boolean = orientationSensor.hasOrientationSensor

    /** Vrai si le nord est magnetique (vecteur de rotation complet). */
    val hasAbsoluteNorth: Boolean = orientationSensor.hasAbsoluteNorth

    /**
     * Vrai si le système REFUSE l'activation du capteur d'orientation
     * (tuile « Capteurs désactivés », économiseur agressif) — l'app l'affiche
     * clairement au lieu d'une boussole figée sans explication.
     */
    val compassBlocked: Boolean
        get() = orientationSensor.hasOrientationSensor &&
            !orientationSensor.rotationRegistrationOk

    /** Signale la rotation d'ecran au capteur (mode paysage : axes remappes). */
    fun onDisplayRotationChanged(screenRotation: Int) =
        orientationSensor.onDisplayRotationChanged(screenRotation)

    fun startOrientation() {
        orientationSensor.start()
        baro.start()
    }

    fun stopOrientation() {
        orientationSensor.stop()
        baro.stop()
    }

    /** Incremente apres chaque changement de permission pour relancer le flux GPS. */
    val permissionTick = MutableStateFlow(0)

    // --- Reglages ---

    data class AppSettings(
        val labelDensity: Int = 1, // 0 peu, 1 normal, 2 beaucoup
        val keepScreenOn: Boolean = false,
        val maxBrightness: Boolean = false,
        val compassOffsetDeg: Double = 0.0,
        val calibAzOffsetDeg: Double = 0.0,
        val calibElOffsetDeg: Double = 0.0,
        val nameLanguage: Int = 0, // 0 = local, 1 = francais
        val baroAltitude: Boolean = true,
        val showSaddles: Boolean = true,
        val paceFlatKmh: Double = 5.0,
        val paceUpMph: Double = 600.0,
        val paceDownMph: Double = 1000.0,
        val paceTerrainFactor: Double = 1.0,
        val etaOnTechnical: Boolean = false,
        val showTrails: Boolean = true,
        val updateCheck: Boolean = false,
    )

    val settings: StateFlow<AppSettings> = app.settingsStore.data
        .catch { emit(emptyPreferences()) }
        .map { p ->
            AppSettings(
                p[SettingsKeys.LABEL_DENSITY] ?: 1,
                p[SettingsKeys.KEEP_SCREEN_ON] ?: false,
                p[SettingsKeys.MAX_BRIGHTNESS] ?: false,
                (p[SettingsKeys.COMPASS_OFFSET_DEG] ?: 0f).toDouble(),
                (p[SettingsKeys.CALIB_AZ_OFFSET_DEG] ?: 0f).toDouble(),
                (p[SettingsKeys.CALIB_EL_OFFSET_DEG] ?: 0f).toDouble(),
                p[SettingsKeys.NAME_LANGUAGE] ?: 0,
                p[SettingsKeys.BARO_ALTITUDE] ?: true,
                p[SettingsKeys.SHOW_SADDLES] ?: true,
                (p[SettingsKeys.PACE_FLAT_KMH] ?: 5f).toDouble(),
                (p[SettingsKeys.PACE_UP_MPH] ?: 600f).toDouble(),
                (p[SettingsKeys.PACE_DOWN_MPH] ?: 1000f).toDouble(),
                (p[SettingsKeys.PACE_TERRAIN] ?: 1f).toDouble(),
                p[SettingsKeys.PACE_ETA_TECHNICAL] ?: false,
                p[SettingsKeys.SHOW_TRAILS] ?: true,
                p[SettingsKeys.UPDATE_CHECK] ?: false,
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

    fun setCompassOffset(deg: Double) {
        viewModelScope.launch {
            getApplication<Application>().setUiSettings(compassOffsetDeg = deg)
        }
    }

    /**
     * Calibration par repère connu : l'utilisateur voit `sight` exactement dans
     * la direction de visée courante. On enregistre l'offset entre l'azimut/
     * l'élévation calculés du repère et la visée réelle de la caméra.
     *
     * @param cameraAzDeg azimut vrai courant de la caméra (deg)
     * @param cameraElDeg élévation courante de la caméra (deg, positif vers le haut)
     */
    fun calibrateOnSight(sight: PeakSight, cameraAzRawDeg: Double, cameraElDeg: Double) {
        // cameraAzRawDeg = azimut VRAI de la visée SANS l'offset de calibration
        // (sinon les calibrations successives s'accumuleraient — bug audit).
        val azOffset = calibAzOffsetDeg(sight.azDeg, cameraAzRawDeg)
        val elOffset = sight.elDeg - cameraElDeg
        viewModelScope.launch {
            getApplication<Application>().setUiSettings(
                calibAzOffsetDeg = azOffset,
                calibElOffsetDeg = elOffset,
            )
        }
    }

    /** Remet la calibration par repère à zéro (le décalage manuel reste). */
    fun resetCalibration() {
        viewModelScope.launch {
            getApplication<Application>().setUiSettings(
                calibAzOffsetDeg = 0.0,
                calibElOffsetDeg = 0.0,
            )
        }
    }

    /** Langue d'affichage des noms : 0 = local, 1 = francais (name:fr OSM). */
    fun setNameLanguage(lang: Int) {
        viewModelScope.launch {
            getApplication<Application>().setUiSettings(nameLanguage = lang)
        }
    }

    fun setUseBaroAltitude(enabled: Boolean) {
        viewModelScope.launch {
            getApplication<Application>().setUiSettings(useBaroAltitude = enabled)
        }
    }

    /** Affiche ou non les cols (natural=saddle) dans la vue et la recherche. */
    fun setShowSaddles(enabled: Boolean) {
        viewModelScope.launch {
            getApplication<Application>().setUiSettings(showSaddles = enabled)
        }
    }

    fun setPace(flatKmh: Double, upMph: Double, downMph: Double, terrainFactor: Double) {
        viewModelScope.launch {
            getApplication<Application>().setUiSettings(
                paceFlatKmh = flatKmh,
                paceUpMph = upMph,
                paceDownMph = downMph,
                paceTerrain = terrainFactor,
            )
        }
    }

    fun setEtaOnTechnical(enabled: Boolean) {
        viewModelScope.launch {
            getApplication<Application>().setUiSettings(etaOnTechnical = enabled)
        }
    }

    fun setShowTrails(enabled: Boolean) {
        viewModelScope.launch {
            getApplication<Application>().setUiSettings(showTrails = enabled)
        }
    }

    /**
     * ETA + accessibilité vers un repère, calculés À LA DEMANDE (fiche ouverte) :
     * profil de pente depuis le DEM embarqué + règle de Naismith paramétrée.
     * Zéro coût tant qu'aucune fiche n'est ouverte.
     */
    data class EtaInfo(
        val etaText: String?,
        val access: Accessibility.Access,
        /** Cotation de la voie cotée la plus facile, ou UNKNOWN. */
        val sacLevel: SacLevel,
        val dPlusM: Int,
        val dMinusM: Int,
        val maxSlopeDeg: Double,
    )

    suspend fun computeEtaFor(sight: PeakSight): EtaInfo? =
        withContext(Dispatchers.Default) {
            val pos = position.value?.let { observerView(it) } ?: return@withContext null
            val s = settings.value
            // Altitude absente de la base (~16 % des cols) : sol du DEM. Avant, le
            // repère était supposé à 1 m, d'où une descente fictive énorme.
            val targetAltM = if (sight.peak.eleM > 0) sight.peak.eleM.toDouble()
            else terrainAltOrNull(sight.peak.latDeg, sight.peak.lonDeg) ?: pos.altM
            val prof = Accessibility.profile(
                sampler = { lat, lon -> terrain.elevationAtBilinear(lat, lon) },
                fromLat = pos.latDeg, fromLon = pos.lonDeg, fromAltM = pos.altM,
                toLat = sight.peak.latDeg, toLon = sight.peak.lonDeg,
                toAltM = targetAltM,
            )
            // Dénivelés CUMULÉS du profil (montées ET descentes intermédiaires),
            // jamais inférieurs au dénivelé net. Avant (audit v0.7.0), le cumul
            // était calculé puis ignoré : l'ETA utilisait le net.
            val netPlus = (targetAltM - pos.altM).toInt().coerceAtLeast(0)
            val netMinus = (pos.altM - targetAltM).toInt().coerceAtLeast(0)
            val dPlus = prof.dPlusCumulM.coerceAtLeast(netPlus)
            val dMinus = prof.dMinusCumulM.coerceAtLeast(netMinus)
            val pace = EtaCalculator.Pace(
                flatKmh = s.paceFlatKmh,
                upMph = s.paceUpMph,
                downMph = s.paceDownMph,
                terrainFactor = s.paceTerrainFactor,
            )
            val summitTrails = trailLevelsAt(sight.peak.latDeg, sight.peak.lonDeg)
            val access = Accessibility.assess(prof.level, summitTrails, targetAltM.toInt())
            val etaText =
                if (access == Accessibility.Access.TECHNICAL && !s.etaOnTechnical) {
                    null // pas d'ETA affiché si accès technique et réglage désactivé
                } else {
                    EtaCalculator.compute(
                        distKm = sight.groundDistKm,
                        dPlusM = dPlus,
                        dMinusM = dMinus,
                        steepDescent = prof.maxSlopeDegNear > 25.0,
                        pace = pace,
                    ).format()
                }
            EtaInfo(
                etaText,
                access,
                summitTrails.filter { it != SacLevel.UNKNOWN }.minOrNull() ?: SacLevel.UNKNOWN,
                dPlus,
                dMinus,
                prof.maxSlopeDegNear,
            )
        }

    /** Niveaux des sentiers qui arrivent au repère (vide si aucun, ou base illisible). */
    private suspend fun trailLevelsAt(lat: Double, lon: Double): List<SacLevel> =
        withContext(Dispatchers.IO) {
            runCatching {
                trailSourceOrOpen()
                    ?.trailsNear(lat, lon, Accessibility.TRAIL_AT_SUMMIT_M / 1000.0)
                    ?.filter {
                        Accessibility.distanceToTrailM(lat, lon, it.points) <= Accessibility.TRAIL_AT_SUMMIT_M
                    }
                    ?.map { SacLevel.parse(it.sacScale) }
            }.getOrNull() ?: emptyList()
        }

    // --- Favoris & waypoints personnels (stockage local) ---

    val favorites: StateFlow<List<FavPoint>> = app.settingsStore.data
        .catch { emit(emptyPreferences()) }
        .map { p -> favoritesFromJson(p[SettingsKeys.FAVORITES_JSON] ?: "[]") }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private fun updateFavorites(transform: (List<FavPoint>) -> List<FavPoint>) {
        viewModelScope.launch {
            // ATOMIQUE (audit) : on relit le JSON courant DANS edit{} puis on
            // applique la transformation — deux appuis rapides ne se perdent plus.
            runCatching {
                val app = getApplication<Application>()
                app.settingsStore.edit { p ->
                    val current = favoritesFromJson(p[SettingsKeys.FAVORITES_JSON] ?: "[]")
                    p[SettingsKeys.FAVORITES_JSON] = favoritesToJson(transform(current))
                }
            }
        }
    }

    /** Ajoute/retire un sommet (ou waypoint) — le coeur de la fiche. */
    fun toggleFavorite(peak: Peak, displayName: String = peak.name) {
        // La décision ajout/retrait se fait sur l'état LU DANS edit{} : deux
        // appuis rapides donnent bien ajout puis retrait (audit v0.7.0).
        updateFavorites { current ->
            if (current.any { it.id == peak.id }) {
                current.filterNot { it.id == peak.id }
            } else {
                current + FavPoint(peak.id, displayName, peak.latDeg, peak.lonDeg, peak.eleM, custom = false)
            }
        }
    }

    fun removePoint(id: Long) {
        updateFavorites { current -> current.filterNot { it.id == id } }
    }

    /** Annule une suppression : remet le point à sa place dans la liste. */
    fun restorePoint(point: FavPoint, index: Int) {
        updateFavorites { current ->
            if (current.any { it.id == point.id }) current
            else current.toMutableList().apply { add(index.coerceIn(0, size), point) }
        }
    }

    /**
     * Importe des points (GPX) en évitant les doublons proches (< ~50 m),
     * y compris entre points du même fichier.
     * @return le nombre de points ajoutés (estimé sur l'état affiché ; la
     * fusion réelle se fait atomiquement sur l'état stocké).
     */
    fun importPoints(points: List<FavPoint>): Int {
        updateFavorites { current -> mergeWithoutDuplicates(current, points) }
        val before = favorites.value
        return mergeWithoutDuplicates(before, points).size - before.size
    }

    private fun mergeWithoutDuplicates(current: List<FavPoint>, incoming: List<FavPoint>): List<FavPoint> {
        val merged = current.toMutableList()
        for (p in incoming) {
            val duplicate = merged.any {
                Math.abs(it.latDeg - p.latDeg) < 0.0005 && Math.abs(it.lonDeg - p.lonDeg) < 0.0005
            }
            if (!duplicate) merged.add(p)
        }
        return merged
    }

    /** Enregistre un waypoint personnel (nom libre, ex. « mon bivouac »). */
    fun addCustomPoint(name: String, lat: Double, lon: Double, eleM: Int) {
        val point = FavPoint(
            id = -System.currentTimeMillis(),
            name = name.ifBlank { "Point perso" },
            latDeg = lat,
            lonDeg = lon,
            eleM = eleM,
            custom = true,
        )
        updateFavorites { current -> current + point }
    }

    // --- Position (GPS hors-ligne ou manuelle) ---

    /** Vrai si le GPS est active dans les reglages du telephone. */
    val gpsEnabled: StateFlow<Boolean> = tracker.gpsEnabled

    val location = combine(permissionTick, powerSave) { tick, eco -> tick to eco }
        .flatMapLatest { (_, eco) -> tracker.locations(powerSave = eco) }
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

    val position: StateFlow<Position?> =
        combine(manual, location, baro.altitudeM, settings) { m, gps, baroAlt, s ->
            when {
                m.enabled -> Position(m.lat, m.lon, m.altM.toDouble(), isManual = true, hasGpsFix = gps != null)
                gps != null -> {
                    // gps.altitude est DÉJÀ au-dessus de la mer : LocationTracker
                    // la convertit (EGM96). Ne pas re-soustraire le géoïde ici
                    // (double correction = ~50 m trop bas, audit v0.7.0).
                    val alt = if (s.baroAltitude && baroAlt != null) baroAlt else gps.altitude
                    Position(gps.latitude, gps.longitude, alt, isManual = false, hasGpsFix = true)
                }
                else -> null
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(10_000), null)

    /**
     * Position « stable » : les variations reelles (~11 m, 1 m d'altitude)
     * passent, le bruit du barometre et du GPS reste silencieux. Tous les
     * calculs lourds (sommets, horizon, declinaison) s'y abonnent — cle de
     * l'autonomie : 5 Hz -> quelques recalculs par minute en marche.
     */
    private val positionStable: Flow<Position?> = position
        .map { pos ->
            pos?.let {
                Triple(
                    Math.round(it.latDeg * 10000.0),
                    Math.round(it.lonDeg * 10000.0),
                    Math.round(it.altM).toLong(),
                ) to it
            }
        }
        .distinctUntilChanged { old, new -> old?.first == new?.first }
        .map { it?.second }

    /**
     * Declinaison magnetique a la position courante (degres, positive = est).
     * Modele WMM2025 (NOAA) embarque, calcule 100 % hors-ligne.
     */
    val declinationDeg: StateFlow<Double> = positionStable
        .map { pos ->
            pos?.let {
                WorldMagneticModel.declinationDeg(
                    it.latDeg, it.lonDeg, it.altM, System.currentTimeMillis(),
                )
            } ?: 0.0
        }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(10_000), 0.0)

    /**
     * Azimut VRAI courant (avec déclinaison + décalage manuel + calibration),
     * pour TOUS les écrans (audit : les listes l'ignoraient avant).
     */
    val cameraAzimuthDeg: StateFlow<Double?> = combine(angles, declinationDeg, settings, positionStable) { a, d, s, pos ->
        if (pos == null) null
        else trueAzimuthDeg(a.azimuthDeg, d, s.compassOffsetDeg, s.calibAzOffsetDeg)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(10_000), null)


    /** Vrai si le champ magnetique ambiant s'ecarte du champ attendu (WMM). */
    val compassDisturbed: StateFlow<Boolean> =
        combine(magFieldMicroT, positionStable) { measured, pos ->
            if (measured <= 0f || pos == null) {
                false
            } else {
                val expectedNanoT = WorldMagneticModel.totalIntensityNanoT(
                    pos.latDeg, pos.lonDeg, pos.altM, System.currentTimeMillis(),
                )
                // Audit : erreur d'unites — le telephone mesure en µT (~47),
                // le WMM renvoie des nT (~47 000) -> l'alerte etait TOUJOURS
                // affichee. On compare en µT.
                abs(measured - expectedNanoT / 1000.0) > DISTURBANCE_THRESHOLD_MICRO_T
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(10_000), false)

    // --- Sentiers proches (surimpression, M3) ---
    // Ouverture retentée à chaque besoin tant qu'elle échoue (un `by lazy`
    // gardait null pour toute la durée du processus après un seul échec).
    @Volatile
    private var trailSource: TrailSource? = null

    @Synchronized // la fiche et la surimpression peuvent l'ouvrir en même temps
    private fun trailSourceOrOpen(): TrailSource? =
        trailSource ?: TrailSource.open(getApplication())?.also { trailSource = it }

    /** Dernière requête SQL (centre + résultat) : réutilisée tant qu'on reste à < 500 m. */
    private var trailCache: Triple<Double, Double, List<TrailSource.Trail>>? = null

    private fun rawTrailsNear(lat: Double, lon: Double): List<TrailSource.Trail> {
        trailCache?.let { (cLat, cLon, list) ->
            val dy = (lat - cLat) * 111320.0
            val dx = (lon - cLon) * 111320.0 * Math.cos(Math.toRadians(lat))
            if (dx * dx + dy * dy < TRAIL_REQUERY_M * TRAIL_REQUERY_M) return list
        }
        val list = trailSourceOrOpen()?.trailsNear(lat, lon, TRAIL_RADIUS_KM) ?: return emptyList()
        trailCache = Triple(lat, lon, list)
        return list
    }

    /**
     * Sentiers PROJETÉS (azimut/élévation/masquage) : calculés une fois par
     * position, hors du thread principal — le dessin ne fait plus que placer
     * des points (avant : ~100 000 calculs trigonométriques par image).
     */
    val trails: StateFlow<List<fr.kestcequecepic.core.ProjectedTrail>> =
        // Clé sans altitude : la projection utilise le sol du DEM, inutile de la
        // refaire à chaque mètre de dénivelé.
        combine(
            positionStable.distinctUntilChanged { a, b -> a?.latDeg == b?.latDeg && a?.lonDeg == b?.lonDeg },
            settings.map { it.showTrails }.distinctUntilChanged(),
        ) { pos, show ->
            if (pos == null || !show || !terrain.isAvailable()) {
                emptyList()
            } else {
                runCatching {
                    val raw = rawTrailsNear(pos.latDeg, pos.lonDeg)
                    fr.kestcequecepic.core.TrailProjector.project(
                        trails = raw.map { fr.kestcequecepic.core.SacLevel.parse(it.sacScale) to it.points },
                        obsLatDeg = pos.latDeg,
                        obsLonDeg = pos.lonDeg,
                        sampler = { lat, lon -> terrain.elevationAtBilinear(lat, lon) },
                        maxDistM = TRAIL_RADIUS_KM * 1000.0 + 1000.0,
                    )
                }.onFailure { e ->
                    android.util.Log.w("KEstCeQueCePic.TRAILS", "projection echouee: ${e.message}", e)
                }.getOrDefault(emptyList())
            }
        }
            .flowOn(Dispatchers.IO) // la 1re ouverture copie ~100 Mo
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(10_000), emptyList())

    // --- Sommets visibles (importance : altitude d'abord, proximité ensuite) ---

    /** Relief vu d'une position (profil nul si le pack terrain est absent). */
    private class HorizonView(val pos: Position, val profile: HorizonComputer.Profile?)

    /**
     * Horizon terrain : recalculé uniquement quand l'utilisateur se déplace
     * vraiment (~50 m, ~300 m en mode éco, ou 10 m d'altitude) — jamais à chaque
     * fix. Null tant que la position est inconnue.
     */
    private val horizonView: StateFlow<HorizonView?> = combine(positionStable, powerSave) { pos, eco -> pos to eco }
        .map { (pos, eco) ->
            pos?.let {
                val scale = if (eco) 300.0 else 2000.0
                Triple(
                    Math.round(it.latDeg * scale),
                    Math.round(it.lonDeg * scale),
                    Math.round(it.altM / 10.0),
                ) to it
            }
        }
        .distinctUntilChanged { old, new -> old?.first == new?.first }
        .map { keyed ->
            keyed?.second?.let { observerView(it) }?.let { pos ->
                // Blindage : aucun calcul terrain ne doit pouvoir tuer l'app.
                val profile = if (!terrain.isAvailable()) null else runCatching {
                    HorizonComputer.computeProfile(
                        sampler = { lat, lon -> terrain.elevationAtBilinear(lat, lon) },
                        obsLatDeg = pos.latDeg,
                        obsLonDeg = pos.lonDeg,
                        obsAltM = pos.altM + HorizonComputer.EYE_HEIGHT_M,
                    )
                }.getOrNull()
                HorizonView(pos, profile)
            }
        }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(10_000), null)

    /** Ligne de crête à dessiner (voir [horizonView]). */
    val horizon: StateFlow<FloatArray?> = horizonView
        .map { it?.profile?.line }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(10_000), null)

    /** Silhouettes emboîtées du relief, pour le panorama dessiné (proche -> lointain). */
    val reliefLayers: StateFlow<List<FloatArray>> = horizonView
        .map { it?.profile?.layers(RELIEF_LAYERS) ?: emptyList() }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(10_000), emptyList())

    // --- Panorama dessiné, orienté au doigt (sans caméra ni boussole) ---

    private val _panorama = MutableStateFlow<PanoramaView?>(null)

    /** Vue du panorama, ou null quand l'écran montre la caméra. */
    val panorama: StateFlow<PanoramaView?> = _panorama.asStateFlow()

    /** Passe de la caméra au panorama sans changer de direction. */
    fun enterPanorama(azDeg: Double, elDeg: Double) {
        _panorama.value = PanoramaView(azDeg, elDeg.coerceIn(-PanoramaView.MAX_EL_DEG, PanoramaView.MAX_EL_DEG))
    }

    fun leavePanorama() {
        _panorama.value = null
    }

    fun dragPanorama(dxPx: Float, dyPx: Float, zoomBy: Float, w: Float, h: Float) {
        _panorama.update { it?.dragged(dxPx, dyPx, zoomBy, w, h) }
    }

    fun aimPanorama(azDeg: Double, elDeg: Double) {
        _panorama.update { it?.aimedAt(azDeg, elDeg) }
    }

    /** « Voir depuis ici » : position simulée à cet endroit, et panorama. */
    fun viewFrom(lat: Double, lon: Double, eleM: Double, placeName: String?) {
        setManualPosition(true, lat, lon, eleM.toFloat())
        _panorama.value = PanoramaView(cameraAzimuthDeg.value ?: 0.0, 0.0, placeName = placeName)
    }

    /** Fin de simulation : GPS et caméra. La position saisie reste enregistrée. */
    fun backToGps() {
        leavePanorama()
        viewModelScope.launch {
            runCatching {
                getApplication<Application>().settingsStore.edit { it[SettingsKeys.MANUAL_ENABLED] = false }
            }
        }
    }

    /** Points lointains bruts : relus seulement après ~2 km de déplacement. */
    private class FarCache(val source: PeakSource, val lat: Double, val lon: Double, val points: FarPoints)

    @Volatile
    private var farCache: FarCache? = null

    private fun farPointsNear(source: PeakSource, lat: Double, lon: Double): FarPoints {
        farCache?.let {
            val dy = (lat - it.lat) * 111.32
            val dx = (lon - it.lon) * 111.32 * Math.cos(Math.toRadians(lat))
            if (it.source === source && dx * dx + dy * dy < FAR_REQUERY_KM * FAR_REQUERY_KM) return it.points
        }
        val points = source.farPoints(lat, lon, RADIUS_KM + FAR_REQUERY_KM)
        farCache = FarCache(source, lat, lon, points)
        return points
    }

    /** Sommets lointains VISIBLES, répartis par secteur (voir [FarPeakSelector]). */
    private val farPeaks: StateFlow<List<Peak>> = combine(
        horizonView,
        dataSource,
        settings.map { it.labelDensity }.distinctUntilChanged(),
    ) { view, ds, density ->
        if (view == null || ds == DataSource.PREPARING_EUROPE) {
            emptyList()
        } else {
            runCatching {
                val source = peakSourceOrCreate()
                val ids = FarPeakSelector.select(
                    points = farPointsNear(source, view.pos.latDeg, view.pos.lonDeg),
                    obsLatDeg = view.pos.latDeg,
                    obsLonDeg = view.pos.lonDeg,
                    obsAltM = view.pos.altM + HorizonComputer.EYE_HEIGHT_M,
                    profile = view.profile,
                    minDistM = NEAR_KM * 1000.0,
                    maxDistM = RADIUS_KM * 1000.0,
                    perSector = FAR_PER_SECTOR[density.coerceIn(0, FAR_PER_SECTOR.size - 1)],
                )
                // Au loin, seuls les sommets : un col à 80 km n'aide pas à se repérer.
                source.peaksByIds(ids).filter { it.kind == PeakKind.PEAK }
            }.getOrElse { e ->
                android.util.Log.e("KEstCeQueCePic.SIGHTS", "sommets lointains : ${e.message}", e)
                emptyList()
            }
        }
    }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(10_000), emptyList())

    val sights: StateFlow<List<PeakSight>> =
        combine(
            positionStable, settings, favorites, dataSource,
            combine(horizonView, farPeaks) { view, far -> view?.profile to far },
        ) { pos, s, favs, ds, (hz, far) ->
            computeSights(pos, s, favs, ds, hz, far)
        }
            .flowOn(Dispatchers.Default)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(10_000), emptyList())

    private fun computeSights(
        pos0: Position?,
        settings: AppSettings,
        favorites: List<FavPoint>,
        ds: DataSource,
        horizon: HorizonComputer.Profile?,
        far: List<Peak>,
    ): List<PeakSight> = runCatching {
        if (pos0 == null) return emptyList()
        // Même altitude d'observateur que la ligne de crête (sinon les sommets
        // et la crête ne sont pas dans le même repère).
        val pos = observerView(pos0)
        // Pendant la preparation de la base, pas d'etiquettes — l'etat est
        // affiche dans la barre de statut.
        if (ds == DataSource.PREPARING_EUROPE) return emptyList()

        val nameLang = settings.nameLanguage
        val candidates = (peakSourceOrCreate().peaksNear(pos.latDeg, pos.lonDeg, NEAR_KM) + far)
            .distinctBy { it.id }
            .filter { settings.showSaddles || it.kind != PeakKind.SADDLE }

        // Un favori déjà en base garde sa fiche (type, altitude, nom) mais prend
        // la couleur des favoris : avant, le doublon le ramenait à un sommet ordinaire.
        val favById = favorites.associateBy { it.id }
        val candidateIds = candidates.mapTo(HashSet()) { it.id }
        val pool = candidates.map { p ->
            p.toSight(pos, if (p.id in favById) MarkerKind.FAVORITE else MarkerKind.PEAK, nameLang)
        } + favorites.filter { fav ->
            val dx = (fav.lonDeg - pos.lonDeg) * 111.32 * Math.cos(Math.toRadians(pos.latDeg))
            val dy = (fav.latDeg - pos.latDeg) * 111.32
            fav.id !in candidateIds && dx * dx + dy * dy <= RADIUS_KM * RADIUS_KM
        }.map { it.toSight(pos, nameLang) }

        return pool
            // Le repère où l'on se tient n'a pas de direction.
            .filter { it.groundDistKm > HERE_KM }
            .map { it.withVisibility(horizon) }
            // Ordre d'importance pour l'affichage : favoris et points perso d'abord
            // (l'utilisateur les a choisis), puis altitude.
            .sortedWith(
                compareByDescending<PeakSight> { it.kind != MarkerKind.PEAK }
                    .thenByDescending { it.peak.eleM },
            )
    }.getOrElse { e ->
        android.util.Log.e("KEstCeQueCePic.SIGHTS", "computeSights echoue: ${e.message}", e)
        emptyList()
    }

    /** Masquage par le relief situé DEVANT le repère (une crête derrière lui ne le cache pas). */
    private fun PeakSight.withVisibility(horizon: HorizonComputer.Profile?): PeakSight {
        // Sommets proches (< 2 km) : le DEM à ~460 m/pixel ne résout pas le relief immédiat.
        // Au-delà de la portée du calcul (recherche lointaine), on ne se prononce pas.
        if (horizon == null || groundDistKm < 2.0 || groundDistKm > RADIUS_KM) return this
        val reliefDeg = horizon.maxBeforeDeg(azDeg, groundDistKm * 1000.0)
        return copy(
            visibility = when {
                elDeg < reliefDeg - 1.5 -> Visibility.HIDDEN // fortement masqué
                elDeg < reliefDeg - 0.12 -> Visibility.DIMMED // légèrement masqué
                else -> Visibility.VISIBLE
            },
        )
    }

    /** Position avec l'altitude d'observateur effective (voir anchorAltitudeM). */
    private fun observerView(pos: Position): Position {
        val dem = terrainAltOrNull(pos.latDeg, pos.lonDeg, bilinear = false)
        val alt = HorizonComputer.anchorAltitudeM(pos.altM, dem)
        return if (alt == pos.altM) pos else pos.copy(altM = alt)
    }

    private fun terrainAltOrNull(lat: Double, lon: Double, bilinear: Boolean = true): Double? =
        runCatching {
            if (!terrain.isAvailable()) {
                null
            } else if (bilinear) {
                terrain.elevationAtBilinear(lat, lon)
            } else {
                terrain.elevationAt(lat, lon).toDouble()
            }
        }.getOrNull()

    private fun Peak.toSight(
        pos: Position,
        kind: MarkerKind = MarkerKind.PEAK,
        nameLang: Int = 0,
    ): PeakSight {
        // Altitude absente de la base (~16 % des cols, 0 m en base) : le sol du
        // DEM, sinon le point était dessiné au niveau de la mer, sous le relief.
        val tgtAlt = if (eleM > 0) eleM.toDouble() else terrainAltOrNull(latDeg, lonDeg) ?: 0.0
        val enu = GeoMath.enuOf(pos.latDeg, pos.lonDeg, pos.altM, latDeg, lonDeg, tgtAlt)
        val dEle = if (eleM > 0 && pos.altM > 1.0) (eleM - pos.altM).roundToInt() else 0
        val display = if (nameLang == 1 && !nameFr.isNullOrBlank()) nameFr!! else name
        return PeakSight(
            this,
            enu.azimuthDeg,
            enu.elevationDeg + refractionDeg(enu.groundDistM),
            enu.groundDistM / 1000.0,
            dEle,
            kind,
            display,
        )
    }

    private fun FavPoint.toSight(pos: Position, nameLang: Int = 0): PeakSight =
        Peak(
            id = id,
            name = name,
            latDeg = latDeg,
            lonDeg = lonDeg,
            eleM = eleM,
        ).toSight(pos, if (custom) MarkerKind.CUSTOM else MarkerKind.FAVORITE, nameLang)

    /** Recherche de sommet par mots du nom, avec angles et distances. */
    suspend fun searchSights(rawPrefix: String): List<PeakSight> {
        val tokens = searchTokens(rawPrefix)
        if (tokens.sumOf { it.length } < 2) return emptyList()
        return withContext(Dispatchers.Default) {
            val pos = position.value?.let { observerView(it) }
            val nameLang = settings.value.nameLanguage
            val profile = horizonView.value?.profile
            val favIds = favorites.value.mapTo(HashSet()) { it.id }
            peakSourceOrCreate().searchByName(tokens, SEARCH_LIMIT).map { p ->
                if (pos == null) {
                    PeakSight(p, 0.0, 0.0, 0.0, 0)
                } else {
                    val kind = if (p.id in favIds) MarkerKind.FAVORITE else MarkerKind.PEAK
                    p.toSight(pos, kind, nameLang).withVisibility(profile)
                }
            }
        }
    }

    fun setManualPosition(enabled: Boolean, lat: Double, lon: Double, altM: Float) {
        viewModelScope.launch {
            runCatching {
                getApplication<Application>().setManualPosition(enabled, lat, lon, altM)
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        batteryMonitor.stop()
        stopOrientation()
    }

    // --- Diagnostic capteurs (écran dédié) ---

    data class SensorDiagnostics(
        val rotationSensorType: Int?,
        val rotationSensorName: String,
        val eventCount: Long,
        val lastEventAgeMs: Long,
        val azimuthDeg: Double,
        val pitchDeg: Double,
        val rollDeg: Double,
        val declinationDeg: Double,
        val magMeasuredMicroT: Float,
        val magExpectedMicroT: Double?,
        val baroAltitudeM: Double?,
        val gpsEnabled: Boolean,
        val positionSource: String,
        val positionCoords: String,
        val horizonComputed: Boolean,
        val horizonMinDeg: Float?,
        val horizonMaxDeg: Float?,
        val dataSource: DataSource,
        val terrainAvailable: Boolean,
    )

    /** Instantané des capteurs pour l'écran de diagnostic (pull, pas de flux). */
    fun readDiagnostics(): SensorDiagnostics {
        val app = getApplication<Application>()
        val pos = position.value
        val hz = horizon.value
        val sensorType = orientationSensor.actualSensorType
        return SensorDiagnostics(
            rotationSensorType = sensorType,
            rotationSensorName = when (sensorType) {
                android.hardware.Sensor.TYPE_ROTATION_VECTOR -> "ROTATION_VECTOR (nord magnétique)"
                android.hardware.Sensor.TYPE_GAME_ROTATION_VECTOR -> "GAME_ROTATION_VECTOR (nord non magnétique !)"
                null -> "ABSENT"
                else -> "type $sensorType"
            },
            eventCount = orientationSensor.eventCount,
            lastEventAgeMs = if (orientationSensor.lastEventAtMs == 0L) -1 else System.currentTimeMillis() - orientationSensor.lastEventAtMs,
            azimuthDeg = angles.value.azimuthDeg,
            pitchDeg = angles.value.pitchDeg,
            rollDeg = angles.value.rollDeg,
            declinationDeg = declinationDeg.value,
            magMeasuredMicroT = magFieldMicroT.value,
            magExpectedMicroT = pos?.let {
                runCatching {
                    // WMM en nT -> affiche en µT (meme unite que la mesure)
                    WorldMagneticModel.totalIntensityNanoT(
                        it.latDeg, it.lonDeg, it.altM, System.currentTimeMillis(),
                    ) / 1000.0
                }.getOrNull()
            },
            baroAltitudeM = baroAltitudeM.value,
            gpsEnabled = tracker.gpsEnabled.value,
            positionSource = when {
                pos == null -> "aucune"
                pos.isManual -> "manuelle (simulation)"
                else -> "GPS"
            },
            positionCoords = pos?.let {
                "%.4f, %.4f · %.0f m".format(it.latDeg, it.lonDeg, it.altM)
            } ?: "—",
            horizonComputed = hz != null,
            horizonMinDeg = hz?.minOf { Math.toDegrees(it.toDouble()) }?.toFloat(),
            horizonMaxDeg = hz?.maxOf { Math.toDegrees(it.toDouble()) }?.toFloat(),
            dataSource = dataSource.value,
            terrainAvailable = terrain.isAvailable(),
        )
    }

    companion object {
        private const val RADIUS_KM = 300.0
        private const val NEAR_KM = 15.0
        private const val SEARCH_LIMIT = 30
        private const val TRAIL_RADIUS_KM = 5.0
        private const val TRAIL_REQUERY_M = 500.0
        private const val DISTURBANCE_THRESHOLD_MICRO_T = 15.0
        private const val FAR_REQUERY_KM = 2.0
        private const val RELIEF_LAYERS = 24
        private const val HERE_KM = 0.03

        /** Sommets lointains gardés par secteur de 10°, selon la densité choisie. */
        private val FAR_PER_SECTOR = intArrayOf(3, 6, 10)
    }

    /**
     * Vrai si la date depasse la validite du modele WMM embarque (2030) :
     * au-dela, la declinaison est extrapolee — l'utilisateur est prevenu.
     */
    val wmmExpired: StateFlow<Boolean> = powerSave // meme duree de vie d'abonnement
        .map { WorldMagneticModel.isBeyondValidUntil(System.currentTimeMillis()) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    init {
        // L'ancrage barométrique sur le GPS est démarré/arrêté PAR LA VUE CAMÉRA
        // (startBaroAnchor/stopBaroAnchor) — avant (bug audit), un collect dans
        // l'init gardait le GPS allumé 24/7 même hors de l'app.
        // Mode eco : capteurs re-enregistrés lentement sous le seuil batterie.
        viewModelScope.launch {
            powerSave.collect { eco -> orientationSensor.setPowerSave(eco) }
        }
        batteryMonitor.start()
    }

    private var baroAnchorJob: kotlinx.coroutines.Job? = null

    /** Ancrage barométrique actif uniquement pendant la vue caméra. */
    fun startBaroAnchor() {
        if (baroAnchorJob?.isActive == true) return
        baroAnchorJob = viewModelScope.launch {
            location.collect { fix ->
                // Uniquement sur fix FIABLE (précision < 20 m), corrigé du géoïde.
                fix?.let {
                    // Précision VERTICALE (audit : accuracy = horizontal).
                    val vAcc = if (it.hasVerticalAccuracy()) it.verticalAccuracyMeters else 20f
                    if (vAcc < 15f) {
                        val altMsl = it.altitude // déjà corrigée MSL par LocationTracker
                        val current = baro.altitudeM.value
                        // On ne re-ancore que si l'écart est significatif (>15 m)
                        // ou au premier fix — sinon le baro hérite du bruit GPS.
                        if (current == null || Math.abs(current - altMsl) > 15.0) {
                            baro.reanchor(altMsl)
                        }
                    }
                }
            }
        }
    }

    fun stopBaroAnchor() {
        baroAnchorJob?.cancel()
        baroAnchorJob = null
    }

    init {
        // « Quoi de neuf » 100 % hors-ligne : compare la version installee
        // a la derniere vue. Si nouvelle version -> ecran « Quoi de neuf » avec
        // les ameliorations embarquees dans l'APK.
        viewModelScope.launch {
            val app = getApplication<Application>()
            val lastSeen =
                app.settingsStore.data.first()[SettingsKeys.LAST_SEEN_VERSION_CODE] ?: 0
            if (currentVersionCode > 0) {
                app.settingsStore.edit {
                    it[SettingsKeys.LAST_SEEN_VERSION_CODE] = currentVersionCode
                }
            }
            if (currentVersionCode > lastSeen) {
                Changelog.versions.firstOrNull { it.versionCode == currentVersionCode }
                    ?.let { entry -> _whatsNew.value = entry to (lastSeen == 0) }
            }
            // Nouvelle version publiée ? (uniquement si l'utilisateur l'a activé)
            checkForUpdate(manual = false)
        }
    }
}
