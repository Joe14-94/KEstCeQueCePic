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

    override fun peaksForView(
        latDeg: Double,
        lonDeg: Double,
        nearRadiusKm: Double,
        farRadiusKm: Double,
        farLimit: Int,
    ): List<Peak> {
        // Autonomie : deux requetes ciblÃ©es au lieu d'un balayage complet
        // du rayon 300 km (~27 000 sommets autour de Pralognan).
        val near = queryBox(latDeg, lonDeg, nearRadiusKm, refine = true, limit = 0)
        val far = queryBox(latDeg, lonDeg, farRadiusKm, refine = false, limit = farLimit)
        return (near + far).distinctBy { it.id }
    }

    private fun queryBox(
        latDeg: Double,
        lonDeg: Double,
        radiusKm: Double,
        refine: Boolean,
        limit: Int,
    ): List<Peak> {
        val dLat = radiusKm / 111.32
        val cosLat = cos(Math.toRadians(latDeg)).coerceAtLeast(0.01)
        val dLon = radiusKm / (111.32 * cosLat)
        val sql = buildString {
            append("SELECT id, name, name_fr, lat, lon, ele, kind FROM peaks ")
            append("WHERE lat BETWEEN ? AND ? AND lon BETWEEN ? AND ? ")
            if (limit > 0) {
                append("AND ele IS NOT NULL ORDER BY ele DESC LIMIT ?")
            }
        }
        val args = mutableListOf(
            (latDeg - dLat).toString(),
            (latDeg + dLat).toString(),
            (lonDeg - dLon).toString(),
            (lonDeg + dLon).toString(),
        )
        if (limit > 0) {
            args.add(limit.toString())
        }

        val result = ArrayList<Peak>(if (limit > 0) limit else 256)
        runCatching {
            val cursor = db.rawQuery(sql, args.toTypedArray())
            cursor.use {
                while (it.moveToNext()) {
                    // Indices : 0=id, 1=name, 2=name_fr, 3=lat, 4=lon, 5=ele, 6=kind.
                    // (Le bug v0.2.0-v0.3.1 : lat/lon lus en 2/3 = name_fr/lat ->
                    // SQLiteException au premier nom non numerique.)
                    val lat = it.getDouble(3)
                    val lon = it.getDouble(4)
                    if (refine) {
                        val dx = (lon - lonDeg) * 111.32 * cosLat
                        val dy = (lat - latDeg) * 111.32
                        if (dx * dx + dy * dy > radiusKm * radiusKm) continue
                    }
                    result.add(readPeak(it))
                }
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
        // DEUX requetes separees (chacune utilise SON index B-tree) puis merge :
        // un OR sur deux colonnes LIKE forÃ§ait un SCAN complet des 297k lignes
        // a chaque frappe (mesurÃ© : SCAN peaks + temp b-tree, 35 ms+ par recherche).
        val pattern = escaped + "%"
        val byLocal = rawQueryIndexed("name_norm", pattern, limit)
        val byFr = rawQueryIndexed("name_fr_norm", pattern, limit)
        return (byLocal + byFr)
            .distinctBy { it.id }
            .sortedWith(compareBy({ it.name.length }, { it.name }))
            .take(limit)
    }

    private fun rawQueryIndexed(column: String, pattern: String, limit: Int): List<Peak> {
        val cursor = db.rawQuery(
            "SELECT id, name, name_fr, lat, lon, ele, kind FROM peaks " +
                "WHERE $column LIKE ? ESCAPE '\\' LIMIT ?",
            arrayOf(pattern, limit.toString()),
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
        kind = if (cursor.getString(6) == "saddle") PeakKind.SADDLE else PeakKind.PEAK,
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
