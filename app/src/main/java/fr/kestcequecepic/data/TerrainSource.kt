package fr.kestcequecepic.data

import android.content.Context
import android.util.LruCache
import java.io.BufferedInputStream
import java.io.DataInputStream
import java.io.EOFException
import kotlin.math.abs
import kotlin.math.floor

/**
 * Modèle de terrain embarqué (M2) : tuiles de 2°x2° à 15 arc-secondes
 * (~460 m/pixel), altitude 16 bits little-endian en mètres, lues
 * DIRECTEMENT depuis les assets (aucune copie au premier lancement).
 *
 * Contrat avec data-pipeline/scripts/build_terrain_pack.py :
 * - grille de 480x480 pixels par tuile de 2° ;
 * - ligne 0 = bord NORD de la tuile ;
 * - valeurs clampées [0, 9000] m ; hors zone couverte -> 0 (niveau mer).
 *
 * Source primaire : SRTM / GMTED2010 — domaine public (tuiles Terrarium).
 */
class TerrainSource(private val context: Context) {

    private val cache = LruCache<String, ShortArray>(16) // ~7,4 Mo max

    @Volatile
    private var available: Boolean? = null

    /** Vrai si le pack terrain est embarqué dans cet APK. */
    fun isAvailable(): Boolean {
        available?.let { return it }
        val ok = runCatching {
            context.assets.open(SAMPLE_TILE).close()
        }.isSuccess
        available = ok
        return ok
    }

    /**
     * Altitude du terrain (m) aux coordonnées, ou 0 hors zone couverte.
     * Appelé massivement par le calcul d'horizon — reste volontairement
     * simple (voisin le plus proche, LruCache).
     */
    fun elevationAt(latDeg: Double, lonDeg: Double): Int {
        val swLat = floor(latDeg / TILE_DEG).toInt() * TILE_DEG
        val swLon = floor(lonDeg / TILE_DEG).toInt() * TILE_DEG
        val name = tileName(swLat, swLon)
        val tile = tile(name) ?: return 0
        val col = ((lonDeg - swLon) / TILE_DEG * TILE_PX).toInt().coerceIn(0, TILE_PX - 1)
        val row = ((swLat + TILE_DEG - latDeg) / TILE_DEG * TILE_PX).toInt()
            .coerceIn(0, TILE_PX - 1) // ligne 0 = nord
        return tile[row * TILE_PX + col].toInt() and 0xFFFF
    }

    /**
     * Altitude INTERPOLÉE bilinéairement dans le pixel du DEM — le voisin le
     * plus proche produisait des pics artificiels et des crêtes en dents de
     * scie (retour terrain : « la crête n'a aucun rapport avec la réalité »).
     * Utilisée par le calcul d'horizon ; [elevationAt] reste pour le sol local.
     */
    fun elevationAtBilinear(latDeg: Double, lonDeg: Double): Double {
        val swLat = floor(latDeg / TILE_DEG) * TILE_DEG
        val swLon = floor(lonDeg / TILE_DEG) * TILE_DEG
        val name = tileName(swLat.toInt(), swLon.toInt())
        val tile = tile(name) ?: return 0.0
        val fx = (lonDeg - swLon) / TILE_DEG * TILE_PX - 0.5
        val fy = (swLat + TILE_DEG - latDeg) / TILE_DEG * TILE_PX - 0.5
        val x0 = fx.toInt().coerceIn(0, TILE_PX - 2)
        val y0 = fy.toInt().coerceIn(0, TILE_PX - 2)
        val tx = (fx - x0).toFloat().coerceIn(0f, 1f)
        val ty = (fy - y0).toFloat().coerceIn(0f, 1f)
        fun px(r: Int, c: Int) = (tile[r * TILE_PX + c].toInt() and 0xFFFF).toDouble()
        val h00 = px(y0, x0)
        val h10 = px(y0, x0 + 1)
        val h01 = px(y0 + 1, x0)
        val h11 = px(y0 + 1, x0 + 1)
        return h00 * (1 - tx) * (1 - ty) + h10 * tx * (1 - ty) +
            h01 * (1 - tx) * ty + h11 * tx * ty
    }

    /** Tuile en cache, ou null hors couverture (retenu aussi : sinon chaque point la rouvrait). */
    private fun tile(name: String): ShortArray? {
        val t = cache.get(name) ?: (loadTile(name) ?: MISSING).also { cache.put(name, it) }
        return t.takeIf { it.isNotEmpty() }
    }

    private fun loadTile(name: String): ShortArray? = runCatching {
        val result = ShortArray(TILE_PX * TILE_PX)
        context.assets.open(name).use { raw ->
            DataInputStream(BufferedInputStream(raw, 1 shl 16)).use { input ->
                for (i in result.indices) {
                    val lo = input.read()
                    val hi = input.read()
                    if (lo < 0 || hi < 0) throw EOFException("tuile tronquee: $name")
                    result[i] = ((hi shl 8) or lo).toShort()
                }
            }
        }
        result
    }.getOrNull()

    companion object {
        const val TILE_DEG = 2
        const val TILE_PX = 480 // 15 arc-secondes x 2 degres
        private val MISSING = ShortArray(0)
        private const val SAMPLE_TILE = "terrain/t_N44_E006.bin"

        fun tileName(swLat: Int, swLon: Int): String =
            "terrain/t_N${swLat}_" +
                (if (swLon < 0) "W" else "E") + abs(swLon).toString().padStart(3, '0') + ".bin"
    }
}
