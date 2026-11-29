package fr.kestcequecepic.data

import org.junit.Assert.assertEquals
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Round-trip de l'encodage varint des géométries de sentiers. */
class TrailGeomTest {

    private fun encode(points: List<Pair<Double, Double>>): ByteArray {
        val out = ByteArray(4)
        ByteBuffer.wrap(out).order(ByteOrder.LITTLE_ENDIAN).putInt(points.size)
        val buf = java.io.ByteArrayOutputStream()
        buf.write(out)
        var prevLat = 0
        var prevLon = 0
        for ((lat, lon) in points) {
            val ilat = Math.round(lat * 1e7).toInt()
            val ilon = Math.round(lon * 1e7).toInt()
            buf.write(varint(ilat - prevLat))
            buf.write(varint(ilon - prevLon))
            prevLat = ilat
            prevLon = ilon
        }
        return buf.toByteArray()
    }

    private fun varint(v0: Int): ByteArray {
        var v = (v0 shl 1) xor (v0 shr 31)
        v = v and 0xFFFFFFFF.toInt()
        val out = java.io.ByteArrayOutputStream()
        while (v > 0x7F) {
            out.write((v and 0x7F) or 0x80)
            v = v ushr 7
        }
        out.write(v)
        return out.toByteArray()
    }

    @Test
    fun `encode-decode round trip`() {
        val points = listOf(
            45.4167 to 6.7167,
            45.4201 to 6.7289,
            45.4350 to 6.7410,
            45.4402 to 6.7555,
        )
        val decoded = TrailSource.decodeGeom(encode(points))
        assertEquals(points.size, decoded.size)
        for (i in points.indices) {
            assertEquals(points[i].first, decoded[i].first, 1e-6)
            assertEquals(points[i].second, decoded[i].second, 1e-6)
        }
    }

    @Test
    fun `valeurs négatives (ouest du méridien)`() {
        val points = listOf(48.85 to -0.35, 48.86 to -0.36, 48.87 to -0.37)
        val decoded = TrailSource.decodeGeom(encode(points))
        for (i in points.indices) {
            assertEquals(points[i].first, decoded[i].first, 1e-6)
            assertEquals(points[i].second, decoded[i].second, 1e-6)
        }
    }
}
