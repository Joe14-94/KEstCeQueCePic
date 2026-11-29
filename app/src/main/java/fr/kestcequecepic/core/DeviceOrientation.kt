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
 * Repli : si le vecteur de rotation complet est absent (tablettes sans
 * magnetometre), on utilise le vecteur de rotation "jeu" (gyro+accel,
 * sans nord absolu) — l'utilisateur est prevenu par l'interface.
 *
 * Emissions limitees a ~30 Hz (la recomposition a 50 Hz coutait plus
 * cher qu'elle ne valait).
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

    /** Intensite du champ magnetique ambiant (µT), echantillonne ~1 Hz. */
    private val _magFieldMicroT = MutableStateFlow(0f)
    val magFieldMicroT: StateFlow<Float> = _magFieldMicroT.asStateFlow()

    private val magSensor: Sensor? =
        sensorManager.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD)

    private var lastAz = 0.0
    private var lastPitch = 0.0
    private var lastRoll = 0.0
    private var lastAcceptNs = 0L
    private var lastMagEmitMs = 0L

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
     * Vrai si le système a REFUSÉ l'activation du capteur d'orientation
     * (tuile Pixel « Capteurs désactivés », économiseur de batterie agressif...).
     * AVANT v0.4.2, cet échec était silencieux : boussole figée sans explication.
     */
    @Volatile
    var rotationRegistrationOk = false
        private set

    fun start() {
        rotationRegistrationOk =
            sensor?.let {
                sensorManager.registerListener(listener, it, SensorManager.SENSOR_DELAY_GAME)
            } ?: false
        magSensor?.let {
            sensorManager.registerListener(magneticListener, it, SensorManager.SENSOR_DELAY_UI)
        }
    }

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

    private val listener = object : SensorEventListener {
        private val rotation = FloatArray(9)
        private val remapped = FloatArray(9)
        private val orientation = FloatArray(3)

        override fun onSensorChanged(event: SensorEvent) {
            // Throttle ~30 Hz. NB : event.timestamp est BUGGÉ sur certains
            // appareils (microsecondes présentées comme nanosecondes) et
            // rejetait alors TOUS les evenements (boussole figée). On utilise
            // l'horloge systeme, fiable partout.
            val now = System.nanoTime()
            if (now - lastAcceptNs < MIN_EVENT_INTERVAL_NS) return
            lastAcceptNs = now

            SensorManager.getRotationMatrixFromVector(rotation, event.values)
            // Remappage selon l'orientation de l'ecran (table standard des
            // applications boussole-camera) : l'azimut reste la direction de
            // visee de la camera, portrait comme paysage.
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

            // Lissage exponentiel (anti-tremblement), avec rebouclage de l'azimut.
            lastAz += SMOOTH * wrap180(az - lastAz)
            lastPitch += SMOOTH * (pitch - lastPitch)
            lastRoll += SMOOTH * (roll - lastRoll)
            eventCount++
            lastEventAtMs = System.currentTimeMillis()

            // Bande morte : n'emet que si le mouvement depasse le seuil
            // sous-pixel (~0,04 deg < 1 px d'ecran).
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

        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
    }

    private val magneticListener = object : SensorEventListener {
        override fun onSensorChanged(event: SensorEvent) {
            val now = System.currentTimeMillis()
            if (now - lastMagEmitMs < 2_000) return // autonomie : 0,5 Hz suffit
            lastMagEmitMs = now
            val v = event.values
            _magFieldMicroT.value = sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2])
        }

        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
    }

    fun stop() {
        sensorManager.unregisterListener(listener)
        sensorManager.unregisterListener(magneticListener)
    }

    companion object {
        private const val SMOOTH = 0.25
        private const val MIN_EVENT_INTERVAL_NS = 33_000_000L // ~30 Hz
        private const val AZ_DEADBAND_DEG = 0.04
        private const val ANGLE_DEADBAND_DEG = 0.04
        private const val ROLL_DEADBAND_DEG = 0.2
    }
}
