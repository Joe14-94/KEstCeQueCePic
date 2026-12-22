package fr.kestcequecepic.core

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Looper
import android.os.SystemClock
import androidx.core.content.ContextCompat
import androidx.core.location.LocationCompat
import androidx.core.location.altitude.AltitudeConverterCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Position courante de l'utilisateur (manuelle ou GPS). */
data class Position(
    val latDeg: Double,
    val lonDeg: Double,
    val altM: Double,
    val isManual: Boolean,
    val hasGpsFix: Boolean,
)

/**
 * GPS du telephone (récepteur satellite, 100 % hors-ligne).
 *
 * Corrections audit v0.6.3 :
 * - altitude corrigée ellipsoïde WGS84 -> niveau de la mer via
 *   AltitudeConverterCompat (EGM96 embarqué, exact, hors-ligne) ;
 * - filtre âge < 60 s et précision horizontale < 100 m ;
 * - getLastKnownLocation protégé (permission retirée à chaud) ;
 * - FINE ou COARSE acceptées.
 */
class LocationTracker(private val context: Context) {

    private val _gpsEnabled = MutableStateFlow(true)
    val gpsEnabled: StateFlow<Boolean> = _gpsEnabled.asStateFlow()

    fun hasPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
                PackageManager.PERMISSION_GRANTED

    companion object {
        const val MAX_FIX_AGE_MS = 60_000L
        const val MAX_FIX_ACCURACY_M = 100f

        /**
         * Âge du fix sur l'horloge MONOTONE du téléphone. L'heure affichée peut
         * être fausse (réglage manuel, hors réseau) : en avance de plus d'une
         * minute, elle faisait rejeter tous les fixes GPS (v0.7.1).
         */
        fun isFresh(nowElapsedNs: Long, fixElapsedNs: Long): Boolean =
            nowElapsedNs - fixElapsedNs <= MAX_FIX_AGE_MS * 1_000_000L
    }

    private fun accept(location: Location): Boolean =
        isFresh(SystemClock.elapsedRealtimeNanos(), location.elapsedRealtimeNanos) &&
            (!location.hasAccuracy() || location.accuracy <= MAX_FIX_ACCURACY_M)

    /**
     * Corrige l'altitude ellipsoïde -> MSL (EGM96) hors thread principal,
     * avec repli sur la grille GeoidHeight si la lib échoue.
     */
    private suspend fun toMsl(location: Location) {
        // Sans altitude mesurée, ne rien inventer (0 - N donnerait -48 m).
        if (!location.hasAltitude()) return
        val ellipsoid = location.altitude
        // AltitudeConverterCompat n'écrit PAS dans getAltitude() : il remplit le
        // champ MSL séparé (LocationCompat.getMslAltitudeMeters). L'ancien test
        // « altitude inchangée » retombait donc TOUJOURS sur la grille 4° (audit v0.7.0).
        val msl = runCatching {
            withContext(Dispatchers.IO) {
                AltitudeConverterCompat.addMslAltitudeToLocation(context, location)
            }
            if (LocationCompat.hasMslAltitude(location)) {
                LocationCompat.getMslAltitudeMeters(location)
            } else {
                null
            }
        }.getOrNull()
        location.altitude = msl ?: (ellipsoid - GeoidHeight.at(location.latitude, location.longitude))
    }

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

        suspend fun emit(location: Location) {
            if (!accept(location)) return
            toMsl(location)
            trySend(location)
        }

        fun startUpdates() {
            if (listener != null) return
            @SuppressLint("MissingPermission") // vérifié dans hasPermission()
            val last = runCatching {
                lm.getLastKnownLocation(LocationManager.GPS_PROVIDER)
            }.getOrNull()
            if (last != null) {
                // correction MSL en arrière-plan, puis émission
                launch { emit(last) }
            }
            val l = object : LocationListener {
                override fun onLocationChanged(location: Location) {
                    launch { emit(location) }
                }

                override fun onProviderDisabled(provider: String) = Unit
                override fun onProviderEnabled(provider: String) = Unit

                @Deprecated("Deprecated in Java")
                override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
            }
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
                if (enabled) startUpdates() else stopUpdates()
                delay(3_000)
            }
        }

        awaitClose {
            poll.cancel()
            stopUpdates()
        }
    }
}
