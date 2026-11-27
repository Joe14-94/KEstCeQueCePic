package fr.kestcequecepic.core

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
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

    private val listener = object : SensorEventListener {
        private val rotation = FloatArray(9)
        private val remapped = FloatArray(9)
        private val orientation = FloatArray(3)

        override fun onSensorChanged(event: SensorEvent) {
            // Throttle ~30 Hz : la majorite des rafraichissements ne sont pas visibles.
            val now = event.timestamp
            if (now - lastAcceptNs < MIN_EVENT_INTERVAL_NS) return
            lastAcceptNs = now

            SensorManager.getRotationMatrixFromVector(rotation, event.values)
            // Portrait : on remappe l'axe Y ecran vers Z pour aligner sur la camera arriere.
            if (!SensorManager.remapCoordinateSystem(
                    rotation,
                    SensorManager.AXIS_X,
                    SensorManager.AXIS_Z,
                    remapped,
                )
            ) {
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

            _angles.value = OrientationAngles(lastAz, lastPitch, lastRoll)
        }

        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
    }

    private val magneticListener = object : SensorEventListener {
        override fun onSensorChanged(event: SensorEvent) {
            val now = System.currentTimeMillis()
            if (now - lastMagEmitMs < 500) return
            lastMagEmitMs = now
            val v = event.values
            _magFieldMicroT.value = sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2])
        }

        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
    }

    fun start() {
        sensor?.let {
            sensorManager.registerListener(listener, it, SensorManager.SENSOR_DELAY_GAME)
        }
        magSensor?.let {
            sensorManager.registerListener(magneticListener, it, SensorManager.SENSOR_DELAY_UI)
        }
    }

    fun stop() {
        sensorManager.unregisterListener(listener)
        sensorManager.unregisterListener(magneticListener)
    }

    companion object {
        private const val SMOOTH = 0.25
        private const val MIN_EVENT_INTERVAL_NS = 33_000_000L // ~30 Hz
    }
}
