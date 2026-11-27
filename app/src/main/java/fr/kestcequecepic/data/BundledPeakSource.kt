package fr.kestcequecepic.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import java.io.File
import java.io.FileOutputStream
import kotlin.math.cos

/**
 * Source SQLite embarquee dans l'APK (assets/peaks_europe.db),
 * copiee dans l'espace prive au premier acces.
 * Donnees (c) les contributeurs OpenStreetMap, licence ODbL.
 */
class BundledPeakSource private constructor(
    private val db: SQLiteDatabase,
) : PeakSource {

    override fun peaksWithin(latDeg: Double, lonDeg: Double, radiusKm: Double): List<Peak> {
        // Prefiltre par boite englobante via l'index, puis filtre de distance precise.
        val dLat = radiusKm / 111.32
        val dLon = radiusKm / (111.32 * cos(Math.toRadians(latDeg)).coerceAtLeast(0.01))
        val cosLat = cos(Math.toRadians(latDeg))

        val cursor = db.rawQuery(
            "SELECT id, name, name_fr, lat, lon, ele FROM peaks " +
                "WHERE lat BETWEEN ? AND ? AND lon BETWEEN ? AND ?",
            arrayOf(
                (latDeg - dLat), (latDeg + dLat),
                (lonDeg - dLon), (lonDeg + dLon),
            ).map { it.toString() }.toTypedArray(),
        )

        val result = ArrayList<Peak>(256)
        cursor.use {
            while (it.moveToNext()) {
                val lat = it.getDouble(2)
                val lon = it.getDouble(3)
                val dx = (lon - lonDeg) * 111.32 * cosLat
                val dy = (lat - latDeg) * 111.32
                if (dx * dx + dy * dy > radiusKm * radiusKm) continue
                result.add(readPeak(it))
            }
        }
        return result
    }

    override fun searchByName(normalizedPrefix: String, limit: Int): List<Peak> {
        if (normalizedPrefix.length < 2) return emptyList()
        val escaped = normalizedPrefix
            .replace("\\", "\\\\")
            .replace("%", "\\%")
            .replace("_", "\\_")
        if (escaped.isEmpty()) return emptyList()
        val cursor = db.rawQuery(
            "SELECT id, name, name_fr, lat, lon, ele FROM peaks " +
                "WHERE name_norm LIKE ? ESCAPE '\\' OR name_fr_norm LIKE ? ESCAPE '\\' " +
                "ORDER BY LENGTH(name_norm), name_norm LIMIT ?",
            arrayOf(escaped + "%", escaped + "%", limit.toString()),
        )
        val result = ArrayList<Peak>(limit)
        cursor.use {
            while (it.moveToNext()) {
                result.add(readPeak(it))
            }
        }
        return result
    }

    private fun readPeak(cursor: android.database.Cursor): Peak = Peak(
        id = cursor.getLong(0),
        name = cursor.getString(1),
        nameFr = cursor.getString(2)?.takeIf { it.isNotBlank() },
        latDeg = cursor.getDouble(3),
        lonDeg = cursor.getDouble(4),
        eleM = cursor.getInt(5),
    )

    companion object {
        private const val ASSET = "peaks_europe.db"

        /** La base est-elle embarquee dans cet APK ? */
        fun available(context: Context): Boolean =
            context.assets.list("").orEmpty().contains(ASSET)

        /**
         * Copie la base depuis les assets vers l'espace prive (premiere fois),
         * puis l'ouvre en lecture seule. A appeler hors du thread principal.
         */
        fun open(context: Context): BundledPeakSource {
            val file = File(context.filesDir, ASSET)
            if (!file.exists() || file.length() == 0L) {
                val tmp = File(context.filesDir, "$ASSET.tmp")
                context.assets.open(ASSET).use { input ->
                    FileOutputStream(tmp).use { output -> input.copyTo(output) }
                }
                if (file.exists()) file.delete()
                check(tmp.renameTo(file)) { "Copie de la base impossible" }
            }
            return BundledPeakSource(
                SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READONLY),
            )
        }
    }
}

/**
 * Choisit la source de donnees : base europeenne embarquee si presente,
 * sinon jeu de demonstration (APK construit avant la M1, tests, etc.).
 */
object PeakSourceFactory {
    fun create(context: Context): PeakSource =
        if (BundledPeakSource.available(context)) {
            BundledPeakSource.open(context)
        } else {
            DemoPeaksSource
        }
}
