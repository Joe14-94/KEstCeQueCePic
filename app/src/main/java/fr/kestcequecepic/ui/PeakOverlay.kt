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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fr.kestcequecepic.core.OrientationAngles
import fr.kestcequecepic.core.ScreenProjection
import fr.kestcequecepic.data.MarkerKind
import fr.kestcequecepic.data.PeakKind
import fr.kestcequecepic.data.PeakSight
import fr.kestcequecepic.data.Visibility
import kotlin.math.ceil
import kotlin.math.floor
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
 * Position ecran : projection perspective, voir [ScreenProjection].
 */
fun layoutPeaks(
    w: Float,
    h: Float,
    centerAz: Double,
    centerEl: Double,
    sights: List<PeakSight>,
    measurer: TextMeasurer,
    m: OverlayMetrics,
    selectedId: Long? = null, // repère choisi : montré même si le relief le masque
): List<PeakLayout> {
    if (w <= 0f || h <= 0f) return emptyList()
    val proj = ScreenProjection(w, h, m.hFovDeg, m.vFovDeg, centerAz, centerEl)
    val occupied = ArrayList<Rect>(sights.size)
    val out = ArrayList<PeakLayout>(sights.size)

    for (sight in sights) {
        if (sight.visibility == Visibility.HIDDEN && sight.peak.id != selectedId) continue
        if (!proj.mayBeVisible(sight.azDeg) || !proj.project(sight.azDeg, sight.elDeg)) continue
        val px = proj.x
        val py = proj.y
        if (px !in -w * SIDE_MARGIN..w * (1f + SIDE_MARGIN)) continue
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

private val SELECTED_COLOR = Color(0xFFFFC178)

/** Marge laterale (fraction de la largeur) : une etiquette part a droite de son repere. */
internal const val SIDE_MARGIN = 0.17f

/** Azimuts des graduations de boussole (tous les 15 deg) autour de la visee. */
internal fun compassTicks(proj: ScreenProjection): List<Double> {
    val half = min(proj.azHalfRangeDeg, 90.0)
    val first = ceil((proj.centerAzDeg - half) / 15.0).toInt()
    val last = floor((proj.centerAzDeg + half) / 15.0).toInt()
    return (first..last).map { it * 15.0 }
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
    selectedId: Long? = null,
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
    val layouts = layoutPeaks(w, h, centerAz, centerEl, sights, measurer, m, selectedId)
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
    selectedId: Long? = null,
    reliefLayers: List<FloatArray>? = null, // non null = panorama dessiné, sans caméra
    modifier: Modifier = Modifier,
) {
    // Un Canvas est muet pour un lecteur d'écran : on renvoie vers la liste, accessible.
    val spoken = Modifier.semantics {
        contentDescription = "Vue augmentée des sommets. Le bouton Liste et recherche " +
            "donne les mêmes repères sous forme de texte."
    }
    Canvas(modifier = modifier.fillMaxSize().then(spoken)) {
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
        val proj = ScreenProjection(w, h, m.hFovDeg, m.vFovDeg, centerAz, centerEl)

        val horizonY = if (proj.project(centerAz, 0.0)) proj.y else Float.NaN
        reliefLayers?.let { drawPanorama(it, proj, horizonY) }

        // --- Ligne d'horizon (elevation 0 deg) : droite en perspective ---
        if (horizonY in -80f..(h + 80f)) {
            drawLine(
                color = Color.White.copy(alpha = 0.22f),
                start = Offset(0f, horizonY),
                end = Offset(w, horizonY),
                strokeWidth = 1.dp.toPx(),
            )
        }

        // --- Ruban de boussole : graduations tous les 15 deg ---
        for (az in compassTicks(proj)) {
            if (!proj.project(az, centerEl) || proj.x !in 0f..w) continue
            val x = proj.x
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
        }

        // --- Silhouette du terrain (M2) : profil d'horizon réel ---
        horizon?.let { hz ->
            val pts = proj.ridge(hz)
            if (pts.size >= 4) {
                val stroke = Path().apply {
                    moveTo(pts[0], pts[1])
                    for (i in 2 until pts.size step 2) lineTo(pts[i], pts[i + 1])
                }
                // Masse du relief légèrement assombrie sous la silhouette :
                // rend la ligne LISIBLE contre le paysage (style PeakFinder).
                val mass = Path().apply {
                    addPath(stroke)
                    lineTo(pts[pts.size - 2], h * 2f)
                    lineTo(pts[0], h * 2f)
                    close()
                }
                if (reliefLayers == null) drawPath(path = mass, color = Color(0x14000000))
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
            val paths = HashMap<fr.kestcequecepic.core.SacLevel, Path>()
            for (trail in trails) {
                val path = paths.getOrPut(trail.level) { Path() }
                traceTrail(trail, proj, path::moveTo, path::lineTo)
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
        val items = layoutPeaks(w, h, centerAz, centerEl, sights, textMeasurer, m, selectedId)
        for (item in items) {
            val selected = item.sight.peak.id == selectedId
            // Profondeur visuelle : 1er plan / 2nd plan / arriere-plan
            // (couleurs), sommets faiblement masques (grises).
            val (stemArgb, dotArgb) = markerColors(item.sight)
            val stemColor = Color(stemArgb)
            val dotColor = Color(dotArgb)
            val textAlpha = if (selected) 1f else labelAlpha(item.sight)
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
            if (selected) {
                drawCircle(
                    color = SELECTED_COLOR,
                    radius = 9.dp.toPx(),
                    center = item.marker,
                    style = Stroke(width = 2.5.dp.toPx()),
                )
            }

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
            if (selected) {
                drawRoundRect(
                    color = SELECTED_COLOR,
                    topLeft = Offset(bgRect.left, bgRect.top),
                    size = Size(bgRect.width, bgRect.height),
                    cornerRadius = CornerRadius(6.dp.toPx()),
                    style = Stroke(width = 2.dp.toPx()),
                )
            }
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

        // --- Reticule central (caméra seulement : en panorama, rien à viser) ---
        if (reliefLayers == null) drawCircle(
            color = Color.White.copy(alpha = 0.7f),
            radius = 5.dp.toPx(),
            center = Offset(w / 2f, h / 2f),
            style = Stroke(width = 1.5.dp.toPx()),
        )
        // (fin de rotation implicite : le Canvas Compose se réinitialise à chaque frame)
    }
}


private val SKY_TOP = Color(0xFF2B5570)
private val SKY_HORIZON = Color(0xFFC3D6DE)
private val RELIEF_FAR = Color(0xFF9DB4C0)
private val RELIEF_NEAR = Color(0xFF2A3F38)

/** Ciel puis silhouettes du relief, de la plus lointaine (brumeuse) à la plus proche. */
private fun DrawScope.drawPanorama(layers: List<FloatArray>, proj: ScreenProjection, horizonY: Float) {
    val w = size.width
    val h = size.height
    val skyEnd = if (horizonY.isNaN()) h else horizonY
    drawRect(
        Brush.verticalGradient(
            listOf(SKY_TOP, SKY_HORIZON),
            startY = skyEnd - h * 0.6f,
            endY = skyEnd,
        ),
    )
    val path = Path()
    for (i in layers.indices.reversed()) {
        val pts = proj.ridge(layers[i])
        if (pts.size < 4) continue
        path.rewind()
        path.moveTo(pts[0], pts[1])
        for (k in 2 until pts.size step 2) path.lineTo(pts[k], pts[k + 1])
        path.lineTo(max(pts[pts.size - 2], w), h * 3f)
        path.lineTo(min(pts[0], 0f), h * 3f)
        path.close()
        drawPath(path, lerp(RELIEF_NEAR, RELIEF_FAR, i / (layers.size - 1f).coerceAtLeast(1f)))
    }
}

/**
 * Trace un sentier projeté, à l'écran comme sur la photo. Le tracé est COUPÉ (et
 * non relié) quand un point sort du champ ou est masqué par le relief.
 */
internal inline fun traceTrail(
    trail: fr.kestcequecepic.core.ProjectedTrail,
    proj: ScreenProjection,
    moveTo: (Float, Float) -> Unit,
    lineTo: (Float, Float) -> Unit,
) {
    var penDown = false
    for (i in trail.azDeg.indices) {
        val az = trail.azDeg[i].toDouble()
        if (!trail.visible[i] || !proj.mayBeVisible(az) || !proj.project(az, trail.elDeg[i].toDouble())) {
            penDown = false
            continue
        }
        if (penDown) lineTo(proj.x, proj.y) else moveTo(proj.x, proj.y)
        penDown = true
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
