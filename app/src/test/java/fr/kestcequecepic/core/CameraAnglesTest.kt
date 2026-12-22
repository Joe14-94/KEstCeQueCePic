package fr.kestcequecepic.core

import android.view.Surface
import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.math.cos
import kotlin.math.sin

/** Visée calculée pour les 4 orientations d'écran (paysage faux jusqu'en v0.7.1). */
class CameraAnglesTest {

    /** Matrice appareil -> monde d'un téléphone visant (az, el), penché de roll (sens horaire). */
    private fun pose(displayRotation: Int, azDeg: Double, elDeg: Double, rollDeg: Double): FloatArray {
        val a = Math.toRadians(azDeg)
        val e = Math.toRadians(elDeg)
        val r = Math.toRadians(rollDeg)
        val forward = doubleArrayOf(sin(a) * cos(e), cos(a) * cos(e), sin(e))
        val right0 = doubleArrayOf(cos(a), -sin(a), 0.0)
        val up0 = doubleArrayOf(-sin(a) * sin(e), -cos(a) * sin(e), cos(e))
        val right = DoubleArray(3) { right0[it] * cos(r) - up0[it] * sin(r) }
        val up = DoubleArray(3) { right0[it] * sin(r) + up0[it] * cos(r) }
        fun neg(v: DoubleArray) = DoubleArray(3) { -v[it] }
        // Axes X et Y de l'appareil selon la rotation de l'écran.
        val (x, y) = when (displayRotation) {
            Surface.ROTATION_90 -> up to neg(right)
            Surface.ROTATION_180 -> neg(right) to neg(up)
            Surface.ROTATION_270 -> neg(up) to right
            else -> right to up
        }
        val z = neg(forward)
        return FloatArray(9) { i -> listOf(x, y, z)[i % 3][i / 3].toFloat() }
    }

    @Test
    fun `la visee est retrouvee dans les 4 orientations`() {
        val rotations = listOf(
            Surface.ROTATION_0, Surface.ROTATION_90, Surface.ROTATION_180, Surface.ROTATION_270,
        )
        for (rot in rotations) for (az in listOf(0.0, 40.0, 200.0, 315.0))
            for (el in listOf(-30.0, 0.0, 10.0, 45.0)) for (roll in listOf(-8.0, 0.0, 5.0)) {
                val c = "rotation $rot, az $az, el $el, roulis $roll"
                val got = CameraAngles.compute(pose(rot, az, el, roll), rot)
                assertEquals(c, 0.0, wrap180(got.azimuthDeg - az), 0.01)
                assertEquals(c, -el, got.pitchDeg, 0.01)
                assertEquals(c, roll, got.rollDeg, 0.01)
            }
    }
}
