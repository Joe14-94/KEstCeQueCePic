package fr.kestcequecepic.core

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Surveillance batterie 100 % locale (BroadcastReceiver système, aucun réseau).
 * Mode éco sous LOW_BATTERY_PCT si le téléphone n'est pas en charge :
 * capteurs ré-enregistrés lentement, GPS espacé, horizon moins recalculé.
 */
class BatteryMonitor(context: Context) {

    private val appContext = context.applicationContext

    private val _powerSave = MutableStateFlow(false)
    val powerSave: StateFlow<Boolean> = _powerSave.asStateFlow()

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context, intent: Intent) {
            if (intent.action != Intent.ACTION_BATTERY_CHANGED) return
            val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
            val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
            val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
            val charging =
                status == BatteryManager.BATTERY_STATUS_CHARGING ||
                    status == BatteryManager.BATTERY_STATUS_FULL
            _powerSave.value = !charging && level >= 0 && (level * 100 / scale) < LOW_BATTERY_PCT
        }
    }

    fun start() {
        val filter = IntentFilter(Intent.ACTION_BATTERY_CHANGED)
        appContext.registerReceiver(receiver, filter)
        // État initial immédiat
        val sticky = appContext.registerReceiver(null, filter)
        sticky?.let { receiver.onReceive(appContext, it) }
    }

    fun stop() {
        runCatching { appContext.unregisterReceiver(receiver) }
    }

    companion object {
        /** Seuil de déclenchement du mode éco (% batterie, hors charge). */
        const val LOW_BATTERY_PCT = 15
    }
}
