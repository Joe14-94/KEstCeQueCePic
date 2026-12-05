package fr.kestcequecepic.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fr.kestcequecepic.core.HorizonComputer
import fr.kestcequecepic.core.OrientationAngles
import fr.kestcequecepic.core.wrap180
import fr.kestcequecepic.data.MarkerKind
import fr.kestcequecepic.data.PeakKind
import fr.kestcequecepic.data.PeakSight
import fr.kestcequecepic.data.Visibility
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

/**
 * Un sommet positionne sur l'ecran : calcule UNE FOIS, utilise a la fois
 * pour le dessin (Canvas) et pour le test de tape.
 */
data class PeakLayout(
    val sight: PeakSight,
    val px: Float,
    val py: Float,
    val topLeft: Offset,
    val nameLayout: TextLayoutResult,
    val subLayout: TextLayoutResult,
    val hitRect: Rect,
    /** Bout de la tige côté étiquette (au-dessus du repère, ou dessous pour un col). */
    val stemEndY: Float = py,
    val labelBelow: Boolean = false,
) {
    val marker: Offset get() = Offset(px, py)
}

/** Constantes de mise en page (px), partagees entre dessin, test de tap et rendu photo. */
data class OverlayMetrics(
    val hFovDeg: Double,
    val vFovDeg: Double,
    val stemLenPx: Float,
    val stemStartGapPx: Float,
    val dotRadiusPx: Float,
    val labelGapPx: Float,
    val hitPadPx: Float,
    val nameFontSizePx: Float,
    val subFontSizePx: Float,
    val compassFontSizePx: Float,
    val nameStyle: TextStyle,
    val subStyle: TextStyle,
)

@Composable
fun rememberOverlayMetrics(): OverlayMetrics {
    val density = LocalDensity.current
    return remember(density) {
        with(density) {
            OverlayMetrics(
                hFovDeg = 62.0, // remplace par le FOV reel de la camera des qu'elle est prete
                vFovDeg = 45.0, // idem, axe VERTICAL — ne pas confondre avec l'horizontal !
                stemLenPx = 20.dp.toPx(),
                stemStartGapPx = 4.dp.toPx(),
                dotRadiusPx = 2.5.dp.toPx(),
                labelGapPx = 5.dp.toPx(),
                hitPadPx = 18.dp.toPx(),
                nameFontSizePx = 13.sp.toPx(),
                subFontSizePx = 11.sp.toPx(),
                compassFontSizePx = 14.sp.toPx(),
                nameStyle = TextStyle(
                    color = Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                ),
                subStyle = TextStyle(color = Color(0xFFB9C7C4), fontSize = 11.sp),
            )
        }
    }
}

/**
 * Cache des mesures de texte : les noms ne changent pas d'une image a
 * l'autre — sans cache, ~260 mesures par image a 30 Hz saturaient le GC.
 * Appelé uniquement depuis le thread principal (dessin + tap).
 */
private val textLayoutCache = HashMap<Pair<String, TextStyle>, TextLayoutResult>()

private fun measureCached(measurer: TextMeasurer, text: String, style: TextStyle): TextLayoutResult {
    if (textLayoutCache.size > 800) textLayoutCache.clear()
    return textLayoutCache.getOrPut(text to style) { measurer.measure(text, style) }
}

/**
 * Positionne les sommets visibles, DANS L'ORDRE D'IMPORTANCE donne par
 * l'appelant (altitude d'abord) : les sommets majeurs gagnent la place,
 * l'anti-chevauchement saute les suivants.
 *
 * Echelles SEPIPEES : azimuth en px/deg horizontal, elevation en px/deg
 * VERTICAL (vFOV ~40-45 deg en portrait) — un seul et meme px/deg pour les
 * deux axes ecrasait les elevations d'un facteur ~3,2 (retour terrain v0.4.3).
 */
fun layoutPeaks(
    w: Float,
    h: Float,
    centerAz: Double,
    centerEl: Double,
    sights: List<PeakSight>,
    measurer: TextMeasurer,
    m: OverlayMetrics,
): List<PeakLayout> {
    if (w <= 0f || h <= 0f) return emptyList()
    val pxPerDegX = (w / m.hFovDeg).toFloat()
    val pxPerDegY = (h / m.vFovDeg).toFloat()
    val occupied = ArrayList<Rect>(sights.size)
    val out = ArrayList<PeakLayout>(sights.size)

    for (sight in sights) {
        if (sight.visibility == Visibility.HIDDEN) continue // fortement masqué : invisible
        val dx = wrap180(sight.azDeg - centerAz)
        if (abs(dx) > m.hFovDeg / 2.0 + 6.0) continue
        val px = w / 2f + dx.toFloat() * pxPerDegX
        val py = h / 2f - (sight.elDeg - centerEl).toFloat() * pxPerDegY
        if (py !in -60f..(h + 60f)) continue

        val nameLayout = measureCached(measurer, sight.displayName, m.nameStyle)
        val subLayout = measureCached(measurer, subText(sight), m.subStyle)
        val boxW = max(nameLayout.size.width, subLayout.size.width).toFloat()
        val boxH = (nameLayout.size.height + subLayout.size.height).toFloat()
        val spot = LabelPlacement.place(
            px, py, boxW, boxH,
            isSaddle = sight.peak.kind == PeakKind.SADDLE,
            stemLenPx = m.stemLenPx,
            labelGapPx = m.labelGapPx,
        ) { l, t, r, b -> occupied.none { it.overlaps(Rect(l, t, r, b)) } } ?: continue
        val topLeft = Offset(spot.left, spot.top)
        val labelRect = Rect(topLeft, Size(boxW, boxH))
        occupied.add(labelRect)

        // Zone cliquable : etiquette + tige + repere, un peu elargie.
        val hitRect = Rect(
            left = px - m.hitPadPx,
            top = min(labelRect.top - m.hitPadPx * 0.5f, py - m.hitPadPx),
            right = labelRect.right + m.hitPadPx,
            bottom = max(labelRect.bottom + m.hitPadPx * 0.5f, py + m.hitPadPx),
        )
        out.add(
            PeakLayout(
                sight, px, py, topLeft, nameLayout, subLayout, hitRect,
                stemEndY = spot.stemEndY,
                labelBelow = spot.below,
            ),
        )
    }
    return out
}

/** Sous-ligne d'etiquette : altitude · dénivelé · distance · type. */
fun subText(sight: PeakSight): String = buildString {
    if (sight.peak.kind == PeakKind.SADDLE) {
        append("col · ")
    }
    if (sight.peak.eleM > 0) {
        append(sight.peak.eleM)
        append(" m")
    }
    if (sight.dEleM != 0) {
        if (isNotEmpty()) append(" · ")
        append("Δ%+d m".format(sight.dEleM))
    }
    if (isNotEmpty()) append(" · ")
    append(
        if (sight.groundDistKm >= 10) {
            "%.0f km".format(sight.groundDistKm)
        } else {
            "%.1f km".format(sight.groundDistKm)
        },
    )
}

/** Sommet le plus probable sous le doigt (null si aucun). */
fun peakAt(
    tap: Offset,
    w: Float,
    h: Float,
    centerAz: Double,
    centerEl: Double,
    sights: List<PeakSight>,
    measurer: TextMeasurer,
    m: OverlayMetrics,
    rollDeg: Float = 0f,
): PeakSight? {
    // L'overlay est dessiné tourné de -roll ; pour tester le tap, on remet le
    // point dans le repère de l'overlay (rotation inverse autour du centre).
    val tapLocal = if (rollDeg != 0f) {
        val rad = Math.toRadians(rollDeg.toDouble()) // inverse de -rollDeg
        val cx = w / 2f
        val cy = h / 2f
        val dx = tap.x - cx
        val dy = tap.y - cy
        Offset(
            cx + (dx * Math.cos(rad) - dy * Math.sin(rad)).toFloat(),
            cy + (dx * Math.sin(rad) + dy * Math.cos(rad)).toFloat(),
        )
    } else {
        tap
    }
    val layouts = layoutPeaks(w, h, centerAz, centerEl, sights, measurer, m)
    layouts
        .filter { it.hitRect.contains(tapLocal) }
        .minByOrNull { (it.marker - tapLocal).getDistanceSquared() }
        ?.let { return it.sight }
    // Secours : repere le plus proche si le doigt est rate de peu.
    val radiusPx = m.hitPadPx * 2f
    return layouts
        .minByOrNull { (it.marker - tapLocal).getDistanceSquared() }
        ?.takeIf { (it.marker - tapLocal).getDistanceSquared() <= radiusPx * radiusPx }
        ?.sight
}

/**
 * Superposition AR : ruban de boussole, ligne d'horizon, silhouette du
 * terrain (M2), etiquettes de sommets, reticule central. Les sommets
 * masques par le relief sont estompes.
 */
@Composable
fun PeakOverlay(
    angles: OrientationAngles,
    sights: List<PeakSight>,
    textMeasurer: TextMeasurer,
    metrics: OverlayMetrics,
    horizon: FloatArray? = null,
    trails: List<fr.kestcequecepic.core.ProjectedTrail> = emptyList(),
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        // Roulis (audit) : si le téléphone est penché, l'image caméra est penchée
        // aussi -> on tourne TOUT l'overlay de -roll autour du centre.
        // (drawScope.rotate, en degrés, autour du centre de l'écran.)
        val rollDeg = angles.rollDeg.toFloat()
        if (w <= 0f || h <= 0f) return@Canvas

        // Roulis (audit) : le téléphone penché fait tourner l'image caméra ;
        // on tourne tout l'overlay de -roll autour du centre pour coller à l'image.
        // Roulis (audit corrige) : UNE SEULE rotation, pivot = centre de l'écran.
        // (l'ancien code faisait translate(+c) + rotate(pivot=c) + translate(-c) :
        //  le pivot devenait (w,h) = coin bas-droit -> décalage de ~110 px à 5°.)
        drawContext.transform.rotate(
            -rollDeg,
            androidx.compose.ui.geometry.Offset(w / 2f, h / 2f),
        )

        val centerAz = angles.azimuthDeg
        // Le tangage du capteur est negatif quand on vise vers le haut.
        val centerEl = -angles.pitchDeg
        val m = metrics
        val pxPerDegX = (w / m.hFovDeg).toFloat()
        val pxPerDegY = (h / m.vFovDeg).toFloat()

        // --- Ligne d'horizon (elevation 0 deg) ---
        val horizonY = h / 2f - (0.0 - centerEl).toFloat() * pxPerDegY
        if (horizonY in -80f..(h + 80f)) {
            drawLine(
                color = Color.White.copy(alpha = 0.22f),
                start = Offset(0f, horizonY),
                end = Offset(w, horizonY),
                strokeWidth = 1.dp.toPx(),
            )
        }

        // --- Ruban de boussole : graduations tous les 15 deg ---
        var az = ceil((centerAz - m.hFovDeg / 2.0) / 15.0) * 15.0
        while (az <= centerAz + m.hFovDeg / 2.0) {
            val x = w / 2f + wrap180(az - centerAz).toFloat() * pxPerDegX
            val major = (((az % 90.0) + 360.0) % 360.0) == 0.0
            val tickH = (if (major) 14.dp else 7.dp).toPx()
            drawLine(
                color = Color.White.copy(alpha = if (major) 0.8f else 0.35f),
                start = Offset(x, 0f),
                end = Offset(x, tickH),
                strokeWidth = (if (major) 2.dp else 1.dp).toPx(),
            )
            if (major) {
                val label = when (((az % 360.0) + 360.0) % 360.0) {
                    0.0 -> "N"
                    90.0 -> "E"
                    180.0 -> "S"
                    270.0 -> "O"
                    else -> null
                }
                if (label != null) {
                    val layout = measureCached(
                        measurer = textMeasurer,
                        text = label,
                        style = TextStyle(
                            color = Color(0xFFFFC178),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                        ),
                    )
                    drawText(
                        layout,
                        topLeft = Offset(x - layout.size.width / 2f, tickH + 4.dp.toPx()),
                    )
                }
            }
            az += 15.0
        }

        // --- Silhouette du terrain (M2) : profil d'horizon réel ---
        // NB : les angles du calculateur sont en RADIANS — convertir en
        // degrés avant le dessin (bug v0.3.0-v0.4.0 : silhouette écrasée
        // 57× trop près de la ligne d'horizon).
        horizon?.let { hz ->
            val path = Path()
            var started = false
            var x = 0f
            val step = 6f
            while (x <= w) {
                val azHere = centerAz + ((x - w / 2f) / pxPerDegX.toDouble())
                val elDeg = Math.toDegrees(HorizonComputer.angleAtInterp(hz, azHere).toDouble())
                val y = h / 2f - (elDeg - centerEl).toFloat() * pxPerDegY
                // Skia plante sur toute coordonnée non finie — garde-fou.
                if (!y.isFinite() || !x.isFinite()) break
                if (!started) {
                    path.moveTo(x, y)
                    started = true
                } else {
                    path.lineTo(x, y)
                }
                x += step
            }
            if (started) {
                // Masse du relief légèrement assombrie sous la silhouette :
                // rend la ligne LISIBLE contre le paysage (style PeakFinder).
                path.lineTo(w, h)
                path.lineTo(0f, h)
                path.close()
                drawPath(path = path, color = Color(0x14000000))
                // Tracé de la crête lui-même
                val stroke = Path()
                var sx = 0f
                var sStarted = false
                while (sx <= w) {
                    val azHere = centerAz + ((sx - w / 2f) / pxPerDegX.toDouble())
                    val elDeg = Math.toDegrees(HorizonComputer.angleAtInterp(hz, azHere).toDouble())
                    val y = h / 2f - (elDeg - centerEl).toFloat() * pxPerDegY
                    if (y.isFinite()) {
                        if (!sStarted) {
                            stroke.moveTo(sx, y)
                            sStarted = true
                        } else {
                            stroke.lineTo(sx, y)
                        }
                    }
                    sx += step
                }
                drawPath(
                    path = stroke,
                    color = Color(0x73FFFFFF),
                    style = Stroke(width = 1.5.dp.toPx()),
                )
            }
        }

        // --- Sentiers projetés (M3) : sous les étiquettes, couleur selon l'échelle SAC ---
        // Les angles sont PRÉCALCULÉS (ViewModel) : ici, on ne fait que placer
        // les points. Le tracé est COUPÉ (et non relié) quand un point sort du
        // champ, est masqué par le relief ou saute de l'autre côté du nord.
        if (trails.isNotEmpty()) {
            val halfFov = m.hFovDeg / 2.0 + 5.0
            val paths = HashMap<fr.kestcequecepic.core.SacLevel, Path>()
            for (trail in trails) {
                val path = paths.getOrPut(trail.level) { Path() }
                var penDown = false
                var prevDx = 0.0
                for (i in trail.azDeg.indices) {
                    val dx = wrap180(trail.azDeg[i] - centerAz)
                    val usable = trail.visible[i] && abs(dx) <= halfFov &&
                        (!penDown || abs(dx - prevDx) < 30.0)
                    if (!usable) {
                        penDown = false
                        continue
                    }
                    val px = w / 2f + dx.toFloat() * pxPerDegX
                    val py = h / 2f - (trail.elDeg[i] - centerEl).toFloat() * pxPerDegY
                    if (penDown) path.lineTo(px, py) else path.moveTo(px, py)
                    penDown = true
                    prevDx = dx
                }
            }
            val trailStroke = Stroke(
                width = 2.2.dp.toPx(),
                cap = androidx.compose.ui.graphics.StrokeCap.Round,
                join = androidx.compose.ui.graphics.StrokeJoin.Round,
            )
            for ((level, path) in paths) {
                drawPath(path = path, color = sacColor(level), alpha = 0.75f, style = trailStroke)
            }
        }

        // --- Sommets (positions partagees avec le test de tap) ---
        val items = layoutPeaks(w, h, centerAz, centerEl, sights, textMeasurer, m)
        for (item in items) {
            if (item.sight.visibility == Visibility.HIDDEN) continue
            // Profondeur visuelle : 1er plan / 2nd plan / arriere-plan
            // (couleurs), sommets faiblement masques (grises).
            val (stemArgb, dotArgb) = markerColors(item.sight)
            val stemColor = Color(stemArgb)
            val dotColor = Color(dotArgb)
            val textAlpha = labelAlpha(item.sight)
            drawLine(
                color = stemColor,
                start = Offset(
                    item.px,
                    item.py + if (item.labelBelow) m.stemStartGapPx else -m.stemStartGapPx,
                ),
                end = Offset(item.px, item.stemEndY),
                strokeWidth = 1.5.dp.toPx(),
            )
            drawCircle(
                color = dotColor,
                radius = m.dotRadiusPx * dotScale(item.sight),
                center = item.marker,
            )

            // Lisibilité en plein soleil : fond sombre arrondi + halo noir
            // derrière le texte (standard des applications AR).
            val padX = 6.dp.toPx()
            val padY = 3.dp.toPx()
            val boxW = maxOf(item.nameLayout.size.width, item.subLayout.size.width).toFloat()
            val boxH = item.nameLayout.size.height + item.subLayout.size.height
            val bgRect = Rect(
                item.topLeft.x - padX,
                item.topLeft.y - padY,
                item.topLeft.x + boxW + padX,
                item.topLeft.y + boxH + padY,
            )
            drawRoundRect(
                color = Color(0x99000000),
                topLeft = Offset(bgRect.left, bgRect.top),
                size = Size(bgRect.width, bgRect.height),
                cornerRadius = CornerRadius(6.dp.toPx()),
                style = Fill,
            )
            // Halo : passe 1 contour noir épais, passe 2 texte blanc plein.
            drawText(
                item.nameLayout,
                topLeft = item.topLeft,
                color = Color(0xCC000000),
                drawStyle = Stroke(width = 3.dp.toPx() / 3f),
            )
            drawText(
                item.nameLayout,
                topLeft = item.topLeft,
                color = Color.White.copy(alpha = textAlpha),
            )
            drawText(
                item.subLayout,
                topLeft = Offset(item.topLeft.x, item.topLeft.y + item.nameLayout.size.height),
                color = Color(0xCC000000),
                drawStyle = Stroke(width = 2.dp.toPx() / 3f),
            )
            drawText(
                item.subLayout,
                topLeft = Offset(item.topLeft.x, item.topLeft.y + item.nameLayout.size.height),
                color = Color(0xFFD8E4E1).copy(alpha = textAlpha),
            )
        }

        // --- Reticule central ---
        drawCircle(
            color = Color.White.copy(alpha = 0.7f),
            radius = 5.dp.toPx(),
            center = Offset(w / 2f, h / 2f),
            style = Stroke(width = 1.5.dp.toPx()),
        )
        // (fin de rotation implicite : le Canvas Compose se réinitialise à chaque frame)
    }
}


/** Couleur d'un sentier selon sa difficulté (sac_scale OSM). */
fun sacColor(level: fr.kestcequecepic.core.SacLevel): Color = when (level) {
    fr.kestcequecepic.core.SacLevel.T1 -> Color(0xFF6EC1FF) // bleu : randonnée facile
    fr.kestcequecepic.core.SacLevel.T2 -> Color(0xFFFFC178) // orange : montagne
    fr.kestcequecepic.core.SacLevel.T3 -> Color(0xFFFF8A65) // rouge-orange : montagne exigeante
    fr.kestcequecepic.core.SacLevel.T4 -> Color(0xFFE53935) // rouge : alpin
    // T5/T6 (alpin exigeant/difficile) : les PLUS dangereux, couleur la plus
    // marquée — ils étaient gris « inconnu » avant (1 061 sentiers, audit).
    fr.kestcequecepic.core.SacLevel.T5, fr.kestcequecepic.core.SacLevel.T6 -> Color(0xFFD500F9)
    fr.kestcequecepic.core.SacLevel.UNKNOWN -> Color(0xFFB9C7C4) // gris : non renseigné
}
