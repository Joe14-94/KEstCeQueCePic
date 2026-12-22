package fr.kestcequecepic.ui

import androidx.compose.runtime.Composable
import androidx.lifecycle.compose.LifecycleStartEffect
import fr.kestcequecepic.AppViewModel

/**
 * Capteurs actifs tant que l'écran appelant est affiché ET l'application au
 * premier plan. Un simple DisposableEffect ne voit pas le passage en
 * arrière-plan : boussole et GPS restaient demandés (v0.7.1).
 */
@Composable
fun SensorsWhileVisible(vm: AppViewModel, withBaroAnchor: Boolean = false) {
    LifecycleStartEffect(vm, withBaroAnchor) {
        vm.startOrientation()
        if (withBaroAnchor) vm.startBaroAnchor()
        onStopOrDispose {
            vm.stopOrientation()
            if (withBaroAnchor) vm.stopBaroAnchor()
        }
    }
}
