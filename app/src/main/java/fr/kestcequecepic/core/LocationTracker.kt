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
 * Position via le GPS du telephone. Le GPS est un recepteur satellite :
 * il fonctionne sans aucune connexion reseau, meme en mode avion.
 *
 * Surveille aussi l'etat du recepteur : si l'utilisateur coupe le GPS
 * dans les reglages du telephone, l'interface est prevenu (gpsEnabled).
 */
class LocationTracker(private val context: Context) {

    private val _gpsEnabled = MutableStateFlow(true)

    /** Vrai si le GPS est active dans les reglages du telephone. */
    val gpsEnabled: StateFlow<Boolean> = _gpsEnabled.asStateFlow()

    fun hasPermission(): Boolean =
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION,
        ) == PackageManager.PERMISSION_GRANTED

    fun locations(): Flow<Location?> = callbackFlow {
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
            lm.getLastKnownLocation(LocationManager.GPS_PROVIDER)?.let { trySend(it) }
            val l = object : LocationListener {
                override fun onLocationChanged(location: Location) {
                    trySend(location)
                }

                override fun onProviderDisabled(provider: String) = Unit
                override fun onProviderEnabled(provider: String) = Unit

                @Deprecated("Deprecated in Java")
                override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
            }
            try {
                lm.requestLocationUpdates(
                    LocationManager.GPS_PROVIDER,
                    8_000L, // autonomie : 8 s suffit largement pour viser des sommets a des km
                    8f,
                    l,
                    Looper.getMainLooper(),
                )
                listener = l
            } catch (e: SecurityException) {
                trySend(null)
            }
        }

        // Sonde l'etat du recepteur toutes les 3 s : gere l'activaton/la coupure
        // du GPS pendant que l'app est ouverte.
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
