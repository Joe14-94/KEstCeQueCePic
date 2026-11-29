package fr.kestcequecepic.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import java.io.File
import java.io.FileOutputStream

/**
 * Base des sentiers embarquée (assets/trails_europe.db), lue comme la base
 * des repères : copiée vers l'espace privé si la version embarquée diffère.
 *
 * Schéma : trails(id, name, sac, lat_min, lat_max, lon_min, lon_max, geom BLOB)
 * geom = varint de deltas int32 (1e-7 deg), pair (dlat, dlon) par point.
 */
class TrailSource private constructor(
    private val db: SQLiteDatabase,
) {

    /** Un sentier : id, nom, sac_scale, polyligne [(lat, lon)]. */
    data class Trail(
        val id: Long,
        val name: String?,
        val sacScale: String?,
        val points: List<Pair<Double, Double>>,
    )

    /** Sentiers dont la bbox intersecte le cercle (lat, lon, radiusKm). */
    fun trailsNear(latDeg: Double, lonDeg: Double, radiusKm: Double): List<Trail> {
        val dLat = radiusKm / 111.32
        val dLon = radiusKm / (111.32 * Math.cos(Math.toRadians(latDeg)).coerceAtLeast(0.01))
        val cursor = db.rawQuery(
            "SELECT id, name, sac, geom FROM trails " +
                "WHERE lat_min <= ? AND lat_max >= ? AND lon_min <= ? AND lon_max >= ?",
            arrayOf(
                (latDeg + dLat).toString(), (latDeg - dLat).toString(),
                (lonDeg + dLon).toString(), (lonDeg - dLon).toString(),
            ),
        )
        val out = ArrayList<Trail>(64)
        cursor.use {
            while (it.moveToNext() && out.size < 400) {
                val geom = it.getBlob(3)
                out.add(
                    Trail(
                        id = it.getLong(0),
                        name = it.getString(1),
                        sacScale = it.getString(2),
                        points = decodeGeom(geom),
                    ),
                )
            }
        }
        return out
    }

    companion object {
        private const val ASSET = "trails_europe.db"
        private const val VERSION_ASSET = "trails_version.txt"

        fun available(context: Context): Boolean =
            context.assets.list("").orEmpty().contains(ASSET)

        private fun bundledVersion(context: Context): String? = runCatching {
            context.assets.open(VERSION_ASSET).bufferedReader().readText().trim()
        }.getOrNull()

        fun open(context: Context): TrailSource? = runCatching {
            val file = File(context.filesDir, ASSET)
            val versionFile = File(context.filesDir, "$ASSET.version")
            val wanted = bundledVersion(context)
            val local = runCatching { versionFile.readText().trim() }.getOrNull()
            if (!file.exists() || (wanted != null && wanted != local)) {
                val tmp = File(context.filesDir, "$ASSET.tmp")
                context.assets.open(ASSET).use { input ->
                    FileOutputStream(tmp).use { o -> input.copyTo(o) }
                }
                if (file.exists()) file.delete()
                tmp.renameTo(file)
                if (wanted != null) versionFile.writeText(wanted)
            }
            TrailSource(
                SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READONLY),
            )
        }.getOrNull()

        /** Décode le BLOB varint -> liste de (lat, lon). */
        fun decodeGeom(blob: ByteArray): List<Pair<Double, Double>> {
            var pos = 0
            fun readVarint(): Int {
                var shift = 0
                var result = 0
                while (true) {
                    val b = blob[pos++].toInt() and 0xFF
                    result = result or ((b and 0x7F) shl shift)
                    if (b and 0x80 == 0) break
                    shift += 7
                }
                // un-zigzag
                return (result ushr 1) xor -(result and 1)
            }
            val n = run {
                var v = 0
                var shift = 0
                while (true) {
                    val b = blob[pos++].toInt() and 0xFF
                    v = v or ((b and 0x7F) shl shift)
                    if (b and 0x80 == 0) break
                    shift += 7
                }
                v
            }
            // NOTE: le compteur de tête est stocké en int32 LE (struct.pack "<i"), pas varint.
            // On relit proprement :
            pos = 0
            val count = java.nio.ByteBuffer.wrap(blob, 0, 4).order(java.nio.ByteOrder.LITTLE_ENDIAN).int
            pos = 4
            val out = ArrayList<Pair<Double, Double>>(count)
            var latAcc = 0
            var lonAcc = 0
            repeat(count) {
                val dlat = readVarint()
                val dlon = readVarint()
                latAcc += dlat
                lonAcc += dlon
                out.add(latAcc * 1e-7 to lonAcc * 1e-7)
            }
            return out
        }
    }
}
