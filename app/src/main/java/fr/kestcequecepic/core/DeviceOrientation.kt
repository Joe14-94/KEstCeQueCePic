package fr.kestcequecepic.core

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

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
 * Conventions portrait : l'azimut est la direction de visee (0 = nord),
 * le tangage est positif quand le haut du telephone monte.
 */
class DeviceOrientation(context: Context) {

    private val sensorManager =
        context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val sensor: Sensor? =
        sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
    private val magSensor: Sensor? =
        sensorManager.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD)

    private val _angles = MutableStateFlow(OrientationAngles(0.0, 0.0, 0.0))
    val angles: StateFlow<OrientationAngles> = _angles.asStateFlow()

    /** Intensite du champ magnetique ambiant (µT), echantillonne ~1 Hz. */
    private val _magFieldMicroT = MutableStateFlow(0f)
    val magFieldMicroT: StateFlow<Float> = _magFieldMicroT.asStateFlow()

    private var lastAz = 0.0
    private var lastPitch = 0.0
    private var lastRoll = 0.0
    private var lastMagEmitMs = 0L

    private val listener = object : SensorEventListener {
        private val rotation = FloatArray(9)
        private val remapped = FloatArray(9)
        private val orientation = FloatArray(3)

        override fun onSensorChanged(event: SensorEvent) {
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
            _magFieldMicroT.value =
                kotlin.math.sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2])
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
    }
}
