package fr.kestcequecepic.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.util.Log
import fr.kestcequecepic.core.FarPoints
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

    /**
     * Vrai si la base embarquée a la colonne `kind` (schéma v2, avec cols).
     * Une base v1 (sommets seuls) reste lisible : le SELECT s'adapte.
     */
    private val hasKindColumn: Boolean by lazy {
        runCatching {
            db.rawQuery("PRAGMA table_info(peaks)", emptyArray()).use { c ->
                while (c.moveToNext()) {
                    if (c.getString(1) == "kind") return@lazy true
                }
                false
            }
        }.getOrDefault(false)
    }

    private val selectCols: String
        get() = if (hasKindColumn) {
            "id, name, name_fr, lat, lon, ele, kind"
        } else {
            "id, name, name_fr, lat, lon, ele, 'peak'"
        }

    override fun peaksNear(latDeg: Double, lonDeg: Double, radiusKm: Double): List<Peak> {
        val cosLat = cosLat(latDeg)
        return query(
            "SELECT $selectCols FROM peaks WHERE lat BETWEEN ? AND ? AND lon BETWEEN ? AND ?",
            boxArgs(latDeg, lonDeg, radiusKm),
        ).filter {
            val dx = (it.lonDeg - lonDeg) * KM_PER_DEG * cosLat
            val dy = (it.latDeg - latDeg) * KM_PER_DEG
            dx * dx + dy * dy <= radiusKm * radiusKm
        }
    }

    /** L'index (lat, lon, ele) suffit : aucune lecture de la table. */
    override fun farPoints(latDeg: Double, lonDeg: Double, radiusKm: Double): FarPoints =
        runCatching {
            db.rawQuery(
                "SELECT id, lat, lon, ele FROM peaks " +
                    "WHERE lat BETWEEN ? AND ? AND lon BETWEEN ? AND ? AND ele > 0",
                boxArgs(latDeg, lonDeg, radiusKm),
            ).use { c ->
                val n = c.count
                val ids = LongArray(n)
                val lat = DoubleArray(n)
                val lon = DoubleArray(n)
                val ele = IntArray(n)
                var i = 0
                while (i < n && c.moveToNext()) {
                    ids[i] = c.getLong(0)
                    lat[i] = c.getDouble(1)
                    lon[i] = c.getDouble(2)
                    ele[i] = c.getInt(3)
                    i++
                }
                FarPoints(ids, lat, lon, ele)
            }
        }.getOrElse { e ->
            Log.e(TAG, "farPoints échoué : ${e.message}", e)
            FarPoints(LongArray(0), DoubleArray(0), DoubleArray(0), IntArray(0))
        }

    override fun peaksByIds(ids: LongArray): List<Peak> =
        ids.toList().chunked(500).flatMap { part ->
            // Entiers issus de la base elle-même : pas de texte utilisateur ici.
            query("SELECT $selectCols FROM peaks WHERE id IN (${part.joinToString(",")})", emptyArray())
        }

    override fun searchByName(tokens: List<String>, limit: Int): List<Peak> {
        if (tokens.sumOf { it.length } < 2) return emptyList()
        // Second essai plus lent (~8×), seulement si rien n'est trouvé :
        // « grossglockner » doit trouver « Großglockner ».
        return search(tokens, limit, "name_norm", "name_fr_norm")
            .ifEmpty { search(tokens.map(::foldLetters), limit, foldSql("name_norm"), foldSql("name_fr_norm")) }
    }

    private fun foldSql(column: String): String =
        LETTER_FOLDS.fold(column) { sql, (from, to) -> "replace($sql, '$from', '$to')" }

    private fun search(tokens: List<String>, limit: Int, name: String, nameFr: String): List<Peak> {
        fun esc(s: String) = s.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_")
        val phrase = esc(tokens.joinToString(" "))
        val args = ArrayList<String>()
        fun allTokens(col: String): String = tokens.joinToString(" AND ", "(", ")") {
            args.add("%" + esc(it) + "%")
            "$col LIKE ? ESCAPE '\\'"
        }
        val where = allTokens(name) + " OR " + allTokens(nameFr)
        // Les deux noms, ponctuation ramenée à des espaces, encadrés d'espaces.
        val words = "' ' || replace(replace($name || ' / ' || ifnull($nameFr, ''), " +
            "'-', ' '), '''', ' ') || ' '"
        args.add(phrase)
        args.add(phrase)
        args.add("% $phrase %")
        args.add("$phrase%")
        args.add("% $phrase%")
        args.add(limit.toString())
        return query(
            "SELECT $selectCols FROM peaks WHERE $where ORDER BY CASE " +
                "WHEN $name LIKE ? ESCAPE '\\' OR $nameFr LIKE ? ESCAPE '\\' THEN 0 " +
                "WHEN $words LIKE ? ESCAPE '\\' THEN 1 " +
                "WHEN $name LIKE ? ESCAPE '\\' THEN 2 " +
                "WHEN $words LIKE ? ESCAPE '\\' THEN 3 ELSE 4 END, " +
                "ifnull(ele, 0) DESC LIMIT ?",
            args.toTypedArray(),
        )
    }

    private fun cosLat(latDeg: Double): Double = cos(Math.toRadians(latDeg)).coerceAtLeast(0.01)

    private fun boxArgs(latDeg: Double, lonDeg: Double, radiusKm: Double): Array<String> {
        val dLat = radiusKm / KM_PER_DEG
        val dLon = radiusKm / (KM_PER_DEG * cosLat(latDeg))
        return arrayOf(
            (latDeg - dLat).toString(), (latDeg + dLat).toString(),
            (lonDeg - dLon).toString(), (lonDeg + dLon).toString(),
        )
    }

    private fun query(sql: String, args: Array<String>): List<Peak> = runCatching {
        db.rawQuery(sql, args).use { c ->
            buildList { while (c.moveToNext()) add(readPeak(c)) }
        }
    }.getOrElse { e ->
        Log.e(TAG, "requête échouée : ${e.message}", e)
        emptyList()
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
        private const val TAG = "KEstCeQueCePic.DB"
        private const val KM_PER_DEG = 111.32
        private const val ASSET = "peaks_europe.db"
        private const val VERSION_ASSET = "peaks_version.txt"

        /** La base est-elle embarquee dans cet APK ? */
        fun available(context: Context): Boolean =
            context.assets.list("").orEmpty().contains(ASSET)

        /** Version embarquée de la base (hash), ou null. */
        private fun bundledVersion(context: Context): String? = runCatching {
            context.assets.open(VERSION_ASSET).bufferedReader().readText().trim()
        }.getOrNull()

        /**
         * Copie la base depuis les assets vers l'espace prive SI elle est
         * absente OU si sa version diffère de la version embarquée (mise à
         * jour : ex. v1 -> v2 avec les cols). Puis ouvre en lecture seule.
         * Appel hors du thread principal.
         */
        fun open(context: Context): BundledPeakSource {
            val file = File(context.filesDir, ASSET)
            val versionFile = File(context.filesDir, "$ASSET.version")
            val wanted = bundledVersion(context)
            val localVersion = runCatching { versionFile.readText().trim() }.getOrNull()
            val needCopy =
                !file.exists() || file.length() == 0L ||
                    (wanted != null && wanted != localVersion)
            if (needCopy) {
                val tmp = File(context.filesDir, "$ASSET.tmp")
                context.assets.open(ASSET).use { input ->
                    FileOutputStream(tmp).use { output -> input.copyTo(output) }
                }
                if (file.exists()) file.delete()
                check(tmp.renameTo(file)) { "Copie de la base impossible" }
                if (wanted != null) versionFile.writeText(wanted)
            }
            return BundledPeakSource(
                SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READONLY),
            )
        }
    }
}
