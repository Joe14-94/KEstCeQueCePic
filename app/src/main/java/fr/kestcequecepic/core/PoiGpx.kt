package fr.kestcequecepic.core

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import fr.kestcequecepic.data.FavPoint
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Export / import des POI (favoris + waypoints perso) au format GPX 1.1,
 * 100 % hors-ligne.
 *
 * Emplacement d'export : Téléchargements/KEstCeQueCePic/POI.gpx
 * (via MediaStore sur Android 10+, sans aucune permission — le fichier est
 * visible dans le gestionnaire de fichiers et réutilisable par n'importe
 * quelle appli GPS : OsmAnd, Gaia, Garmin Connect...).
 */
object PoiGpx {

    const val EXPORT_NAME = "POI.gpx"

    /** Sérialise les points en GPX 1.1. */
    fun toGpx(points: List<FavPoint>): String = buildString {
        appendLine("""<?xml version="1.0" encoding="UTF-8"?>""")
        appendLine(
            """<gpx version="1.1" creator="KEstCeQueCePic" xmlns="http://www.topografix.com/GPX/1/1">""",
        )
        for (p in points) {
            // Locale.US obligatoire : en locale FR, %.6f produit une VIRGULE
            // (45,416700) — invalide en GPX qui exige un point décimal.
            append(
                "  <wpt lat=\"%.6f\" lon=\"%.6f\">".format(
                    Locale.US,
                    p.latDeg,
                    p.lonDeg,
                ),
            )
            if (p.eleM > 0) append("<ele>${p.eleM}</ele>")
            append("<name>${escapeXml(p.name)}</name>")
            if (p.custom) append("<type>waypoint perso</type>")
            appendLine("</wpt>")
        }
        appendLine("</gpx>")
    }

    private fun escapeXml(s: String): String = s
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")

    /**
     * Écrit le GPX dans Téléchargements/KEstCeQueCePic/POI.gpx.
     * @return chemin/URI lisible, ou message d'erreur.
     */
    fun export(context: Context, points: List<FavPoint>): String {
        val content = toGpx(points)
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        return try {
            if (Build.VERSION.SDK_INT >= 29) {
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, EXPORT_NAME)
                    put(MediaStore.Downloads.MIME_TYPE, "application/gpx+xml")
                    put(
                        MediaStore.Downloads.RELATIVE_PATH,
                        Environment.DIRECTORY_DOWNLOADS + "/KEstCeQueCePic",
                    )
                    put(MediaStore.Downloads.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                    ?: return "Échec : MediaStore indisponible"
                resolver.openOutputStream(uri)?.use { it.write(content.toByteArray()) }
                values.clear()
                values.put(MediaStore.Downloads.IS_PENDING, 0)
                // Nomme aussi avec la date pour conserver un historique
                values.put(MediaStore.Downloads.DISPLAY_NAME, "POI_$stamp.gpx")
                resolver.update(uri, values, null, null)
                "Exporté : Téléchargements/KEstCeQueCePic/POI_$stamp.gpx (${points.size} points)"
            } else {
                // Android 8-9 : stockage externe app (pas de permission en fallback)
                val dir = File(
                    context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS),
                    "KEstCeQueCePic",
                ).apply { mkdirs() }
                val file = File(dir, "POI_$stamp.gpx")
                file.writeText(content)
                "Exporté : ${file.absolutePath}"
            }
        } catch (e: Exception) {
            "Échec de l'export : ${e.message}"
        }
    }

    /**
     * Lit un GPX (via SAF, aucune permission) et renvoie les points trouvés.
     * Parsing tolérant : tout <wpt lat= lon=> est pris, <name> et <ele> optionnels.
     */
    fun parse(context: Context, uri: Uri): List<FavPoint> = runCatching {
        val parser = XmlPullParserFactory.newInstance().newPullParser()
        context.contentResolver.openInputStream(uri)?.use { input ->
            parser.setInput(input, "UTF-8")
        } ?: return emptyList()

        val out = mutableListOf<FavPoint>()
        var lat = 0.0
        var lon = 0.0
        var name = ""
        var ele = 0
        var inWpt = false
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.START_TAG) {
                when (parser.name) {
                    "wpt" -> {
                        inWpt = true
                        lat = parser.getAttributeValue(null, "lat")?.toDoubleOrNull() ?: 0.0
                        lon = parser.getAttributeValue(null, "lon")?.toDoubleOrNull() ?: 0.0
                        name = ""
                        ele = 0
                    }
                    "name" -> if (inWpt) name = parser.nextText()
                    "ele" -> if (inWpt) ele = parser.nextText().trim().toDoubleOrNull()?.toInt() ?: 0
                }
            } else if (event == XmlPullParser.END_TAG && parser.name == "wpt" && inWpt) {
                if (lat != 0.0 || lon != 0.0) {
                    out.add(
                        FavPoint(
                            id = -System.currentTimeMillis() - out.size,
                            name = name.ifBlank { "Point importé" },
                            latDeg = lat,
                            lonDeg = lon,
                            eleM = ele,
                            custom = true,
                        ),
                    )
                }
                inWpt = false
            }
            event = parser.next()
        }
        out
    }.getOrDefault(emptyList())
}
