package fr.kestcequecepic.core

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.abs

/**
 * Altitude barometrique : suit les variations de pression avec une precision
 * de quelques metres, ancre sur l'altitude GPS des qu'un fix est disponible.
 *
 * Sans ancre (pas encore de fix GPS), aucune altitude n'est publiee —
 * l'atmosphere standard serait trop incertaine (±100 m selon la meteo).
 *
 * Totalement local : capteur de pression du telephone, aucune assistance.
 */
class BaroAltitude(context: Context) {

    private val sensorManager =
        context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val sensor: Sensor? = sensorManager.getDefaultSensor(Sensor.TYPE_PRESSURE)

    /** Vrai si le telephone possede un barometre. */
    val hasSensor: Boolean = sensor != null

    private val _altitudeM = MutableStateFlow<Double?>(null)
    val altitudeM: StateFlow<Double?> = _altitudeM.asStateFlow()

    private var anchorPressure = 0.0 // hPa au moment de l'ancre GPS
    private var anchorAltM = 0.0
    private var lastPressure = 0.0
    private var lastEmitMs = 0L

    private val listener = object : SensorEventListener {
        override fun onSensorChanged(event: SensorEvent) {
            lastPressure = event.values[0].toDouble()
            publish()
        }

        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
    }

    private fun publish(force: Boolean = false) {
        if (lastPressure <= 0.0 || anchorPressure <= 0.0) {
            _altitudeM.value = null
            return
        }
        // Autonomie : le barometre produit ~5 evenements/s ; on n'emet
        // qu'a 1 Hz maximum ET seulement si l'altitude a reellement bouge
        // de plus de 1 m (le bruit de mesure reste silencieux).
        val now = System.currentTimeMillis()
        if (!force) {
            if (now - lastEmitMs < 1_000) return
            val last = _altitudeM.value
            if (last != null) {
                val candidate = anchoredAltitudeM(anchorPressure, anchorAltM, lastPressure)
                if (abs(candidate - last) < 1.0) return
            }
        }
        lastEmitMs = now
        _altitudeM.value = anchoredAltitudeM(anchorPressure, anchorAltM, lastPressure)
    }

    /** Re-ancre la variation barometrique sur un fix GPS fiable. */
    fun reanchor(altM: Double) {
        if (altM > 1.0 && lastPressure > 0.0) {
            anchorAltM = altM
            anchorPressure = lastPressure
            publish(force = true)
        }
    }

    fun start() {
        sensor?.let {
            sensorManager.registerListener(listener, it, SensorManager.SENSOR_DELAY_NORMAL)
        }
    }

    fun stop() {
        sensorManager.unregisterListener(listener)
    }

    companion object {
        /**
         * Altitude par variation relative depuis un point d'ancre :
         * h2 - h1 = 44330 * ((p1/p2)^(1/5.255) - 1)  (atmosphere standard).
         */
        fun anchoredAltitudeM(anchorPressure: Double, anchorAltM: Double, pressure: Double): Double =
            anchorAltM + 44330.0 * (Math.pow(anchorPressure / pressure, 1.0 / 5.255) - 1.0)

        /** Altitude atmosphere standard (1013,25 hPa au niveau de la mer). */
        fun standardAltitudeM(pressure: Double): Double =
            44330.0 * (1.0 - Math.pow(pressure / 1013.25, 1.0 / 5.255))
    }
}
