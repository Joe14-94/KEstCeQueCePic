package fr.kestcequecepic.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Regression du modele magnetique WMM2025 embarque.
 *
 * Les valeurs attendues ont ete validees contre pygeomag (reference
 * independante) : ecart 0.000 degre sur six points — voir
 * data-pipeline/scripts/test_wmm.py. Annee decimale 2026.9.
 */
class WorldMagneticModelTest {

    private data class Case(val name: String, val lat: Double, val lon: Double, val altM: Double, val expectedDeg: Double)

    private val cases = listOf(
        Case("Chamonix", 45.9231, 6.8702, 1035.0, 3.232),
        Case("Paris", 48.8566, 2.3522, 35.0, 2.104),
        Case("Oslo", 59.9139, 10.7522, 20.0, 5.090),
        Case("Tenerife", 28.2722, -16.6425, 2000.0, -3.620),
        Case("Reykjavik", 64.1466, -21.9426, 60.0, -11.015),
        Case("Nice", 43.7102, 7.2620, 15.0, 3.244),
    )

    @Test
    fun declinaison_conforme_a_la_reference() {
        for (c in cases) {
            val computed = WorldMagneticModel.declinationDegAt(c.lat, c.lon, c.altM, 2026.9)
            assertEquals("${c.name} : decinaison hors tolerance", c.expectedDeg, computed, 0.005)
        }
    }

    @Test
    fun intensite_totale_dans_le_domaine_terrestre() {
        for (c in cases) {
            val f = WorldMagneticModel.totalIntensityNanoTAt(c.lat, c.lon, c.altM, 2026.9)
            // Champ total au sol : ~22 000 a 67 000 nT selon le lieu.
            assertTrue("${c.name} : intensite incoherente ($f nT)", f in 22000.0..67000.0)
        }
    }
}
