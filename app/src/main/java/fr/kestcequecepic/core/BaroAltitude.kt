package fr.kestcequecepic.core

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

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

    private val listener = object : SensorEventListener {
        override fun onSensorChanged(event: SensorEvent) {
            lastPressure = event.values[0].toDouble()
            publish()
        }

        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
    }

    private fun publish() {
        if (lastPressure <= 0.0 || anchorPressure <= 0.0) {
            _altitudeM.value = null
            return
        }
        _altitudeM.value = anchoredAltitudeM(anchorPressure, anchorAltM, lastPressure)
    }

    /** Re-ancre la variation barometrique sur un fix GPS fiable. */
    fun reanchor(altM: Double) {
        if (altM > 1.0 && lastPressure > 0.0) {
            anchorAltM = altM
            anchorPressure = lastPressure
            publish()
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
