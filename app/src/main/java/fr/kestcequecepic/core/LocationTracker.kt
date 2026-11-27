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
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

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
 */
class LocationTracker(private val context: Context) {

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
        lm.getLastKnownLocation(LocationManager.GPS_PROVIDER)?.let { trySend(it) }

        if (!lm.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
            trySend(null)
            close()
            return@callbackFlow
        }

        val listener = object : LocationListener {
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
                4_000L,
                5f,
                listener,
                Looper.getMainLooper(),
            )
        } catch (e: SecurityException) {
            trySend(null)
            close()
            return@callbackFlow
        }

        awaitClose { lm.removeUpdates(listener) }
    }
}
