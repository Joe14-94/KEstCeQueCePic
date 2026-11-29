package fr.kestcequecepic.core

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Looper
import androidx.core.content.ContextCompat
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/** Position courante de l'utilisateur (manuelle ou GPS). */
data class Position(
    val latDeg: Double,
    val lonDeg: Double,
    val altM: Double,
    val isManual: Boolean,
    val hasGpsFix: Boolean,
)

/**
 * Position via le GPS du telephone (récepteur satellite, hors-ligne).
 *
 * Corrections audit v0.6.2 :
 * - getLastKnownLocation dans un try (SecurityException si permission retirée) ;
 * - filtre sur l'AGE (< 60 s) et la PRÉCISION (< 100 m) : un fix vieux de
 *   plusieurs jours ne doit pas positionner l'utilisateur à l'autre bout du pays ;
 * - l'altitude GPS (ellipsoïde WGS84) est corrigée du géoïde N -> altitude mer.
 */
class LocationTracker(private val context: Context) {

    private val _gpsEnabled = MutableStateFlow(true)
    val gpsEnabled: StateFlow<Boolean> = _gpsEnabled.asStateFlow()

    fun hasPermission(): Boolean =
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION,
        ) == PackageManager.PERMISSION_GRANTED

    companion object {
        const val MAX_FIX_AGE_MS = 60_000L
        const val MAX_FIX_ACCURACY_M = 100f
    }

    private fun accept(location: Location): Boolean =
        System.currentTimeMillis() - location.time <= MAX_FIX_AGE_MS &&
            (!location.hasAccuracy() || location.accuracy <= MAX_FIX_ACCURACY_M)

    /** Altitude au-dessus de la MER (GPS ellipsoïde corrigé du géoïde). */
    private fun altM(location: Location): Double =
        location.altitude - GeoidHeight.at(location.latitude, location.longitude)

    fun locations(powerSave: Boolean = false): Flow<Location?> = callbackFlow {
        val lm = context.getSystemService(LocationManager::class.java)

        if (!hasPermission()) {
            trySend(null)
            close()
            return@callbackFlow
        }

        var listener: LocationListener? = null

        fun stopUpdates() {
            listener?.let { runCatching { lm.removeUpdates(it) } }
            listener = null
        }

        fun startUpdates() {
            if (listener != null) return
            runCatching {
                lm.getLastKnownLocation(LocationManager.GPS_PROVIDER)
                    ?.takeIf { accept(it) }
                    ?.let { trySend(it) }
            }
            val l = object : LocationListener {
                override fun onLocationChanged(location: Location) {
                    if (accept(location)) trySend(location)
                }

                override fun onProviderDisabled(provider: String) = Unit
                override fun onProviderEnabled(provider: String) = Unit

                @Deprecated("Deprecated in Java")
                override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
            }
            // Autonomie : 8 s/8 m en normal, 30 s/50 m en mode eco batterie.
            val minTime = if (powerSave) 30_000L else 8_000L
            val minDist = if (powerSave) 50f else 8f
            try {
                lm.requestLocationUpdates(
                    LocationManager.GPS_PROVIDER,
                    minTime,
                    minDist,
                    l,
                    Looper.getMainLooper(),
                )
                listener = l
            } catch (e: SecurityException) {
                trySend(null)
            }
        }

        val poll = launch {
            while (isActive) {
                val enabled = runCatching {
                    lm.isProviderEnabled(LocationManager.GPS_PROVIDER)
                }.getOrDefault(false)
                _gpsEnabled.value = enabled
                if (enabled) {
                    startUpdates()
                } else {
                    stopUpdates()
                }
                delay(3_000)
            }
        }

        awaitClose {
            poll.cancel()
            stopUpdates()
        }
    }
}
