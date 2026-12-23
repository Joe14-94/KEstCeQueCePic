package fr.kestcequecepic.ui

import android.hardware.display.DisplayManager
import android.os.Handler
import android.os.Looper
import android.view.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.lifecycle.compose.LifecycleStartEffect
import fr.kestcequecepic.AppViewModel

/**
 * Capteurs actifs tant que l'écran appelant est affiché ET l'application au
 * premier plan. Un simple DisposableEffect ne voit pas le passage en
 * arrière-plan : boussole et GPS restaient demandés (v0.7.1).
 */
@Composable
fun SensorsWhileVisible(vm: AppViewModel, withBaroAnchor: Boolean = false) {
    // Rotation d'écran : écoutée ici, donc juste sur TOUS les écrans à capteurs.
    // Un DisplayListener voit aussi le retournement 90° <-> 270°, qu'Android ne
    // signale pas comme un changement de configuration.
    val context = LocalContext.current
    val view = LocalView.current
    DisposableEffect(view) {
        val manager = context.getSystemService(DisplayManager::class.java)
        fun publish() = vm.onDisplayRotationChanged(view.display?.rotation ?: Surface.ROTATION_0)
        val listener = object : DisplayManager.DisplayListener {
            override fun onDisplayAdded(displayId: Int) = Unit
            override fun onDisplayRemoved(displayId: Int) = Unit
            override fun onDisplayChanged(displayId: Int) = publish()
        }
        publish()
        manager.registerDisplayListener(listener, Handler(Looper.getMainLooper()))
        onDispose { manager.unregisterDisplayListener(listener) }
    }
    LifecycleStartEffect(vm, withBaroAnchor) {
        vm.startOrientation()
        if (withBaroAnchor) vm.startBaroAnchor()
        onStopOrDispose {
            vm.stopOrientation()
            if (withBaroAnchor) vm.stopBaroAnchor()
        }
    }
}
