package fr.kestcequecepic.core

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.view.Surface
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.abs
import kotlin.math.sqrt

/** Angles d'orientation du telephone en degres. */
data class OrientationAngles(
    val azimuthDeg: Double,
    val pitchDeg: Double,
    val rollDeg: Double,
)

/**
 * Orientation du dispositif via le capteur de vecteur de rotation
 * (fusion magnetometre + accelerometre + gyroscope). Totalement local.
 *
 * Mode economie (C5) : quand la batterie passe sous le seuil, on
 * re-enregistre le capteur a SENSOR_DELAY_NORMAL (5x moins frequent) —
 * la boussole reste utilisable, juste moins fluide.
 */
class DeviceOrientation(context: Context) {

    private val sensorManager =
        context.getSystemService(Context.SENSOR_SERVICE) as SensorManager

    /** Rotation vector complet (nord magnetique) sinon rotation "jeu". */
    private val sensor: Sensor? =
        sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
            ?: sensorManager.getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR)

    /** Vrai si un capteur d'orientation existe. */
    val hasOrientationSensor: Boolean = sensor != null

    /** Vrai si le nord est magnetique (rotation vector complet). */
    val hasAbsoluteNorth: Boolean = sensor?.type == Sensor.TYPE_ROTATION_VECTOR

    private val _angles = MutableStateFlow(OrientationAngles(0.0, 0.0, 0.0))
    val angles: StateFlow<OrientationAngles> = _angles.asStateFlow()

    /** Intensite du champ magnetique ambiant (µT), echantillonne ~0,5 Hz. */
    private val _magFieldMicroT = MutableStateFlow(0f)
    val magFieldMicroT: StateFlow<Float> = _magFieldMicroT.asStateFlow()

    /**
     * Vrai si Android signale un magnétomètre mal calibré (précision LOW ou
     * UNRELIABLE) : l'utilisateur doit décrire un « 8 » avec le téléphone.
     * Avant l'audit v0.7.0, cette information était ignorée.
     */
    private val _needsCalibration = MutableStateFlow(false)
    val needsCalibration: StateFlow<Boolean> = _needsCalibration.asStateFlow()

    private fun onMagAccuracy(accuracy: Int) {
        _needsCalibration.value = accuracy == SensorManager.SENSOR_STATUS_UNRELIABLE ||
            accuracy == SensorManager.SENSOR_STATUS_ACCURACY_LOW
    }

    private val magSensor: Sensor? =
        sensorManager.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD)

    private var lastAcceptNs = 0L
    private var lastMagEmitMs = 0L

    // Autonomie : bande morte d'emission — quand le telephone ne bouge
    // vraiment pas, on n'emet RIEN (plus de recompositions a 30 Hz pour
    // des variations invisibles du bruit capteur).
    private var emittedAz = 0.0
    private var emittedPitch = 0.0
    private var emittedRoll = 0.0
    private var hasEmitted = false

    /** Rotation d'ecran courante (Surface.ROTATION_0/90/180/270). */
    @Volatile
    private var displayRotation = Surface.ROTATION_0

    /** Appelee par l'interface quand l'orientation de l'ecran change. */
    fun onDisplayRotationChanged(rotation: Int) {
        displayRotation = rotation
    }

    // --- Diagnostic (écran dédié) ---
    /** Nombre d'événements capteur reçus depuis start(). */
    @Volatile var eventCount = 0L
        private set
    /** Horloge murale (ms) du dernier événement accepté. */
    @Volatile var lastEventAtMs = 0L
        private set

    /** Type réel du capteur utilisé (TYPE_ROTATION_VECTOR=11, GAME=15), ou null. */
    val actualSensorType: Int?
        get() = sensor?.type

    /**
     * Vrai si le système REFUSE l'activation du capteur d'orientation
     * (tuile « Capteurs désactivés », économiseur agressif...).
     */
    @Volatile
    var rotationRegistrationOk = false
        private set

    /** Mode economie d'energie (batterie faible) : capteur re-enregistre lentement. */
    @Volatile
    var powerSave = false
        private set

    private val listener = object : SensorEventListener {
        private val rotation = FloatArray(9)
        private val remapped = FloatArray(9)
        private val orientation = FloatArray(3)

        // Filtre médian sur l'azimut (anti-pics du magnétomètre en intérieur,
        // retour terrain : « la boussole se déplace alors que le téléphone est fixe »).
        private val azWindow = ArrayDeque<Double>(MEDIAN_WINDOW)

        override fun onSensorChanged(event: SensorEvent) {
            // Throttle : event.timestamp est BUGGÉ sur certains appareils ;
            // on utilise l'horloge systeme. En mode eco, on saute 4 events/5.
            val now = System.nanoTime()
            val interval = if (powerSave) MIN_EVENT_INTERVAL_NS * 5 else MIN_EVENT_INTERVAL_NS
            if (now - lastAcceptNs < interval) return
            lastAcceptNs = now

            SensorManager.getRotationMatrixFromVector(rotation, event.values)
            // Remappage selon l'orientation de l'ecran (table standard des
            // applications boussole-camera).
            val (axisX, axisY) = when (displayRotation) {
                Surface.ROTATION_90 -> SensorManager.AXIS_Y to SensorManager.AXIS_MINUS_Z
                Surface.ROTATION_180 -> SensorManager.AXIS_MINUS_X to SensorManager.AXIS_MINUS_Z
                Surface.ROTATION_270 -> SensorManager.AXIS_MINUS_Y to SensorManager.AXIS_Z
                else -> SensorManager.AXIS_X to SensorManager.AXIS_Z
            }
            if (!SensorManager.remapCoordinateSystem(rotation, axisX, axisY, remapped)) {
                return
            }
            SensorManager.getOrientation(remapped, orientation)

            val az = Math.toDegrees(orientation[0].toDouble())
            val pitch = Math.toDegrees(orientation[1].toDouble())
            val roll = Math.toDegrees(orientation[2].toDouble())

            // Filtre médian sur l'azimut (les pics isolés sont écartés).
            azWindow.addLast(az)
            if (azWindow.size > MEDIAN_WINDOW) azWindow.removeFirst()
            val azF = if (azWindow.size >= 3) {
                azWindow.sorted()[azWindow.size / 2]
            } else {
                az
            }

            // Lissage exponentiel (anti-tremblement), avec rebouclage de l'azimut.
            lastAz += SMOOTH * wrap180(azF - lastAz)
            lastPitch += SMOOTH * (pitch - lastPitch)
            lastRoll += SMOOTH * (roll - lastRoll)
            eventCount++
            lastEventAtMs = System.currentTimeMillis()

            // Bande morte élargie : sous 0,15° on n'émet rien (le bruit du
            // magnétomètre en intérieur faisait « dériver » la boussole fixe).
            val moved = !hasEmitted ||
                abs(wrap180(lastAz - emittedAz)) > AZ_DEADBAND_DEG ||
                abs(lastPitch - emittedPitch) > ANGLE_DEADBAND_DEG ||
                abs(lastRoll - emittedRoll) > ROLL_DEADBAND_DEG
            if (moved) {
                hasEmitted = true
                emittedAz = lastAz
                emittedPitch = lastPitch
                emittedRoll = lastRoll
                _angles.value = OrientationAngles(lastAz, lastPitch, lastRoll)
            }
        }

        private var lastAz = 0.0
        private var lastPitch = 0.0
        private var lastRoll = 0.0

        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
    }

    private val magneticListener = object : SensorEventListener {
        override fun onSensorChanged(event: SensorEvent) {
            onMagAccuracy(event.accuracy)
            val now = System.currentTimeMillis()
            if (now - lastMagEmitMs < 2_000) return // autonomie : 0,5 Hz suffit
            lastMagEmitMs = now
            val v = event.values
            _magFieldMicroT.value = sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2])
        }

        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = onMagAccuracy(accuracy)
    }

    private var running = false

    fun start() {
        running = true
        val delay = if (powerSave) SensorManager.SENSOR_DELAY_NORMAL else SensorManager.SENSOR_DELAY_GAME
        rotationRegistrationOk =
            sensor?.let {
                sensorManager.registerListener(listener, it, delay)
            } ?: false
        magSensor?.let {
            sensorManager.registerListener(magneticListener, it, SensorManager.SENSOR_DELAY_UI)
        }
    }

    /** Active/desactive le mode economie. Ne rallume PAS si les capteurs sont arrêtés (bug audit). */
    fun setPowerSave(enabled: Boolean) {
        if (powerSave == enabled) return
        powerSave = enabled
        if (running) {
            stop()
            start()
        }
    }

    fun stop() {
        running = false
        sensorManager.unregisterListener(listener)
        sensorManager.unregisterListener(magneticListener)
    }

    companion object {
        private const val SMOOTH = 0.12 // lissage fort (0.25 = trop réactif au bruit)
        private const val MIN_EVENT_INTERVAL_NS = 33_000_000L // ~30 Hz
        private const val MEDIAN_WINDOW = 5
        private const val AZ_DEADBAND_DEG = 0.15
        private const val ANGLE_DEADBAND_DEG = 0.15
        private const val ROLL_DEADBAND_DEG = 0.3
    }
}
