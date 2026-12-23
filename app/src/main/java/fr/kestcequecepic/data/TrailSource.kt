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

    /**
     * Sentiers dont la bbox intersecte le cercle (lat, lon, radiusKm), les
     * [limit] PLUS PROCHES (distance au centre de leur bbox). L'ancien code
     * gardait les 400 premiers renvoyés par SQLite, dans un ordre arbitraire.
     */
    fun trailsNear(latDeg: Double, lonDeg: Double, radiusKm: Double, limit: Int = 400): List<Trail> {
        val dLat = radiusKm / 111.32
        val cosLat = Math.cos(Math.toRadians(latDeg)).coerceAtLeast(0.01)
        val dLon = radiusKm / (111.32 * cosLat)
        data class Row(val id: Long, val name: String?, val sac: String?, val geom: ByteArray, val dist2: Double)
        val rows = ArrayList<Row>(256)
        db.rawQuery(
            "SELECT id, name, sac, geom, lat_min, lat_max, lon_min, lon_max FROM trails " +
                // lat_min >= ? : sans cette borne, SQLite parcourt tout l'index au sud
                // de la position (jusqu'à 100 ms, contre 3 ms).
                "WHERE lat_min <= ? AND lat_max >= ? AND lon_min <= ? AND lon_max >= ? AND lat_min >= ?",
            arrayOf(
                (latDeg + dLat).toString(), (latDeg - dLat).toString(),
                (lonDeg + dLon).toString(), (lonDeg - dLon).toString(),
                (latDeg - dLat - MAX_LAT_EXTENT_DEG).toString(),
            ),
        ).use {
            while (it.moveToNext()) {
                val cLat = (it.getDouble(4) + it.getDouble(5)) / 2.0
                val cLon = (it.getDouble(6) + it.getDouble(7)) / 2.0
                val dy = cLat - latDeg
                val dx = (cLon - lonDeg) * cosLat
                rows.add(Row(it.getLong(0), it.getString(1), it.getString(2), it.getBlob(3), dx * dx + dy * dy))
            }
        }
        return rows.sortedBy { it.dist2 }.take(limit).map {
            Trail(id = it.id, name = it.name, sacScale = it.sac, points = decodeGeom(it.geom))
        }
    }

    companion object {
        /** Majorant de l'étendue d'un sentier en latitude (max constaté : 0,278°). */
        private const val MAX_LAT_EXTENT_DEG = 0.5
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
                // Renommage VÉRIFIÉ : un échec (stockage plein…) ne doit pas
                // laisser une base absente ouverte silencieusement.
                check(tmp.renameTo(file)) { "Copie de la base des sentiers impossible" }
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
            // En-tête : nombre de points en int32 little-endian (struct.pack "<i").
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
