package fr.kestcequecepic.ui

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import fr.kestcequecepic.core.HorizonComputer
import fr.kestcequecepic.core.OrientationAngles
import fr.kestcequecepic.core.wrap180
import fr.kestcequecepic.data.MarkerKind
import fr.kestcequecepic.data.PeakSight
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max

/**
 * "Photographier la vue" : grave la superposition AR (boussole, horizon,
 * silhouette, etiquettes) sur la photo, en appliquant la MEME rotation de
 * roulis que l'ecran (audit : sinon la photo ne correspond plus a la vue).
 * 100 % local. Fichier source en UTF-8 pur (pas de BOM, pas de double encodage).
 */
object PhotoSaver {

    private const val MAX_OUTPUT_DIM_PX = 4096

    fun saveWithOverlay(
        context: Context,
        photo: Bitmap,
        rotationDegrees: Int,
        screenW: Float,
        screenH: Float,
        angles: OrientationAngles,
        hFovDeg: Double,
        vFovDeg: Double,
        sights: List<PeakSight>,
        metrics: OverlayMetrics,
        horizonAngles: FloatArray? = null,
        rollDeg: Float = 0f,
    ): String {
        // 1. Redressement + plafond de resolution en UNE passe (anti-OOM).
        var bitmap = photo
        val matrix = Matrix()
        if (rotationDegrees != 0) matrix.postRotate(rotationDegrees.toFloat())
        val maxDim = max(bitmap.width, bitmap.height).toFloat()
        if (maxDim > MAX_OUTPUT_DIM_PX) {
            val downScale = MAX_OUTPUT_DIM_PX / maxDim
            matrix.postScale(downScale, downScale)
        }
        if (!matrix.isIdentity) {
            bitmap = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        }

        // 2. Recadrage central a l'aspect de l'ecran (mimique FILL_CENTER de l'aperçu).
        val targetAspect = screenW / screenH
        val photoAspect = bitmap.width.toFloat() / bitmap.height.toFloat()
        val crop = if (photoAspect > targetAspect) {
            val cropW = (bitmap.height * targetAspect).toInt()
            Bitmap.createBitmap(bitmap, (bitmap.width - cropW) / 2, 0, cropW, bitmap.height)
        } else {
            val cropH = (bitmap.width / targetAspect).toInt()
            Bitmap.createBitmap(bitmap, 0, (bitmap.height - cropH) / 2, bitmap.width, cropH)
        }

        // 3. Composition : photo + superposition, AVEC rotation de roulis identique a l'ecran.
        val out = Bitmap.createBitmap(crop.width, crop.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawBitmap(crop, 0f, 0f, null)
        val scale = crop.width / screenW
        canvas.save()
        canvas.scale(scale, scale)
        if (rollDeg != 0f) {
            canvas.rotate(-rollDeg, screenW / 2f, screenH / 2f)
        }
        OverlayBitmapRenderer.draw(
            canvas = canvas,
            w = screenW,
            h = screenH,
            centerAz = angles.azimuthDeg,
            centerEl = -angles.pitchDeg,
            hFovDeg = hFovDeg,
            vFovDeg = vFovDeg,
            sights = sights,
            metrics = metrics,
            horizonAngles = horizonAngles,
        )
        canvas.restore()

        // 4. Enregistrement (MediaStore, aucune permission sur API 29+).
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val name = "KEstCeQueCePic_$stamp.jpg"
        return try {
            if (Build.VERSION.SDK_INT >= 29) {
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, name)
                    put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                    put(
                        MediaStore.Images.Media.RELATIVE_PATH,
                        Environment.DIRECTORY_PICTURES + "/KEstCeQueCePic",
                    )
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                    ?: return "Echec : galerie indisponible"
                resolver.openOutputStream(uri)?.use { out.compress(Bitmap.CompressFormat.JPEG, 92, it) }
                values.clear()
                values.put(MediaStore.Images.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
                "Photo enregistree dans Pictures/KEstCeQueCePic"
            } else {
                val dir = File(context.getExternalFilesDir(Environment.DIRECTORY_PICTURES), "KEstCeQueCePic")
                dir.mkdirs()
                val file = File(dir, name)
                file.outputStream().use { out.compress(Bitmap.CompressFormat.JPEG, 92, it) }
                "Photo enregistree : ${file.absolutePath}"
            }
        } catch (e: Exception) {
            "Echec de l'enregistrement : ${e.message}"
        }
    }
}

/**
 * Rendu de la superposition sur un android.graphics.Canvas (photos).
 * Miroir de PeakOverlay, independant de Compose.
 */
object OverlayBitmapRenderer {

    fun draw(
        canvas: Canvas,
        w: Float,
        h: Float,
        centerAz: Double,
        centerEl: Double,
        hFovDeg: Double,
        vFovDeg: Double,
        sights: List<PeakSight>,
        metrics: OverlayMetrics,
        horizonAngles: FloatArray? = null,
    ) {
        if (w <= 0f || h <= 0f) return
        val m = metrics
        val pxPerDegX = (w / hFovDeg).toFloat()
        val pxPerDegY = (h / vFovDeg).toFloat()

        val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.DEFAULT_BOLD
            textAlign = Paint.Align.CENTER
        }
        val namePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            typeface = Typeface.DEFAULT_BOLD
            textSize = m.nameFontSizePx
        }
        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFB9C7C4.toInt()
            textSize = m.subFontSizePx
        }

        // --- Horizon ---
        val horizonY = h / 2f - (0.0 - centerEl).toFloat() * pxPerDegY
        if (horizonY in -80f..(h + 80f)) {
            linePaint.color = 0x38FFFFFF
            linePaint.strokeWidth = w / 900f
            canvas.drawLine(0f, horizonY, w, horizonY, linePaint)
        }

        // --- Ruban de boussole ---
        var az = ceil((centerAz - hFovDeg / 2.0) / 15.0) * 15.0
        textPaint.textSize = m.compassFontSizePx
        textPaint.color = 0xFFFFC178.toInt()
        while (az <= centerAz + hFovDeg / 2.0) {
            val x = w / 2f + wrap180(az - centerAz).toFloat() * pxPerDegX
            val major = (((az % 90.0) + 360.0) % 360.0) == 0.0
            val tickH = if (major) h * 0.018f else h * 0.009f
            linePaint.color = if (major) 0xCCFFFFFF.toInt() else 0x59FFFFFF
            linePaint.strokeWidth = if (major) w / 400f else w / 800f
            canvas.drawLine(x, 0f, x, tickH, linePaint)
            if (major) {
                val label = when (((az % 360.0) + 360.0) % 360.0) {
                    0.0 -> "N"
                    90.0 -> "E"
                    180.0 -> "S"
                    270.0 -> "O"
                    else -> null
                }
                if (label != null) {
                    canvas.drawText(label, x, tickH + m.compassFontSizePx * 1.3f, textPaint)
                }
            }
            az += 15.0
        }

        // --- Silhouette du terrain ---
        if (horizonAngles != null) {
            val path = android.graphics.Path()
            var started = false
            var x = 0f
            val step = 6f
            while (x <= w) {
                val azHere = centerAz + ((x - w / 2f) / pxPerDegX.toDouble())
                val elDeg = Math.toDegrees(HorizonComputer.angleAtInterp(horizonAngles, azHere).toDouble())
                val y = h / 2f - (elDeg - centerEl).toFloat() * pxPerDegY
                if (y.isFinite()) {
                    if (started) path.lineTo(x, y) else { path.moveTo(x, y); started = true }
                }
                x += step
            }
            if (started) {
                path.lineTo(w, h)
                path.lineTo(0f, h)
                path.close()
                val fillPaint = Paint().apply { color = 0x14000000; isAntiAlias = true }
                canvas.drawPath(path, fillPaint)
                val strokePath = android.graphics.Path()
                var sx = 0f
                var sStarted = false
                while (sx <= w) {
                    val azHere = centerAz + ((sx - w / 2f) / pxPerDegX.toDouble())
                    val elDeg = Math.toDegrees(HorizonComputer.angleAtInterp(horizonAngles, azHere).toDouble())
                    val y = h / 2f - (elDeg - centerEl).toFloat() * pxPerDegY
                    if (y.isFinite()) {
                        if (sStarted) strokePath.lineTo(sx, y) else { strokePath.moveTo(sx, y); sStarted = true }
                    }
                    sx += step
                }
                val silhouettePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    color = 0x73FFFFFF.toInt()
                    strokeWidth = w / 500f
                }
                canvas.drawPath(strokePath, silhouettePaint)
            }
        }

        // --- Sommets ---
        val occupied = ArrayList<RectF>(sights.size)
        for (sight in sights) {
            if (sight.visibility == fr.kestcequecepic.data.Visibility.HIDDEN) continue
            val dx = wrap180(sight.azDeg - centerAz)
            if (abs(dx) > hFovDeg / 2.0 + 6.0) continue
            val px = w / 2f + dx.toFloat() * pxPerDegX
            val py = h / 2f - (sight.elDeg - centerEl).toFloat() * pxPerDegY
            if (py !in -60f..(h + 60f)) continue

            val sub = subText(sight)
            val nameW = namePaint.measureText(sight.displayName)
            val subW = subPaint.measureText(sub)
            val boxW = max(nameW, subW)
            val boxH = namePaint.fontSpacing + subPaint.fontSpacing
            val spot = LabelPlacement.place(
                px, py, boxW, boxH,
                isSaddle = sight.peak.kind == fr.kestcequecepic.data.PeakKind.SADDLE,
                stemLenPx = m.stemLenPx,
                labelGapPx = m.labelGapPx,
            ) { l, t, r, bt -> occupied.none { it.intersects(l, t, r, bt) } } ?: continue
            val topLeftX = spot.left
            val topLeftY = spot.top
            occupied.add(RectF(topLeftX, topLeftY, topLeftX + boxW, topLeftY + boxH))

            val (stemArgb, dotArgb) = markerColors(sight)
            linePaint.color = stemArgb.toInt()
            linePaint.strokeWidth = w / 600f
            val stemStart = py + if (spot.below) m.stemStartGapPx else -m.stemStartGapPx
            canvas.drawLine(px, stemStart, px, spot.stemEndY, linePaint)
            val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = dotArgb.toInt() }
            canvas.drawCircle(px, py, m.dotRadiusPx * 1.4f, dotPaint)

            namePaint.alpha = (labelAlpha(sight) * 255).toInt()
            subPaint.alpha = (labelAlpha(sight) * 255).toInt()

            // Lisibilite plein soleil : fond sombre arrondi + halo noir.
            val padX = w / 140f
            val padY = w / 260f
            val bg = Paint().apply { color = 0x99000000.toInt(); isAntiAlias = true }
            canvas.drawRoundRect(
                topLeftX - padX,
                topLeftY - padY,
                topLeftX + boxW + padX,
                topLeftY + boxH + padY,
                w / 90f,
                w / 90f,
                bg,
            )
            val haloName = Paint(namePaint).apply {
                style = Paint.Style.STROKE
                strokeWidth = w / 220f
                color = 0xCC000000.toInt()
            }
            val haloSub = Paint(subPaint).apply {
                style = Paint.Style.STROKE
                strokeWidth = w / 260f
                color = 0xCC000000.toInt()
            }
            canvas.drawText(sight.displayName, topLeftX, topLeftY + namePaint.fontSpacing * 0.9f, haloName)
            canvas.drawText(sub, topLeftX, topLeftY + namePaint.fontSpacing + subPaint.fontSpacing * 0.9f, haloSub)
            canvas.drawText(sight.displayName, topLeftX, topLeftY + namePaint.fontSpacing * 0.9f, namePaint)
            canvas.drawText(sub, topLeftX, topLeftY + namePaint.fontSpacing + subPaint.fontSpacing * 0.9f, subPaint)
            namePaint.alpha = 255
            subPaint.alpha = 255
        }

        // --- Attribution (ASCII pur : pas de risque d'encodage) ---
        val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xB3FFFFFF.toInt()
            textSize = m.subFontSizePx * 0.95f
        }
        val footer = "KEstCeQueCePic - (c) OpenStreetMap contributors (ODbL) - terrain SRTM/GMTED/EU-DEM"
        val footerW = footerPaint.measureText(footer)
        val pad = m.subFontSizePx * 0.6f
        val bgPaint = Paint().apply { color = 0x66000000 }
        val bottomMargin = m.subFontSizePx * 2.2f
        canvas.drawRect(
            pad,
            h - bottomMargin - footerPaint.fontSpacing - pad,
            pad + footerW + pad,
            h - bottomMargin,
            bgPaint,
        )
        canvas.drawText(footer, pad + pad / 2, h - bottomMargin - pad, footerPaint)
    }
}
