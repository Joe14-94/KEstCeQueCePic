package fr.kestcequecepic.ui

/** Emplacement retenu pour une étiquette : coin haut-gauche + bout de la tige. */
data class LabelSpot(
    val left: Float,
    val top: Float,
    /** Ordonnée du bout de la tige (côté étiquette). */
    val stemEndY: Float,
    /** Vrai si l'étiquette pend SOUS le repère (cols). */
    val below: Boolean,
)

/**
 * Placement anti-chevauchement des étiquettes, partagé par l'écran et la photo.
 *
 * Les sommets sont posés par altitude décroissante, étiquette AU-DESSUS du
 * repère. Un col est par nature plus bas que ses voisins : avec la même règle
 * il perdait toujours la place (simulation à Pralognan : 0 col affiché sur
 * 14 non masqués). Les cols pendent donc SOUS leur repère — un créneau où les
 * sommets ne se posent jamais — et ne montent au-dessus qu'en repli.
 */
object LabelPlacement {
    /**
     * @param isFree (gauche, haut, droite, bas) -> vrai si la zone est libre
     * @return l'emplacement, ou null si aucune position n'est libre
     */
    fun place(
        px: Float,
        py: Float,
        boxW: Float,
        boxH: Float,
        isSaddle: Boolean,
        stemLenPx: Float,
        labelGapPx: Float,
        isFree: (Float, Float, Float, Float) -> Boolean,
    ): LabelSpot? {
        val left = px + labelGapPx
        val above = LabelSpot(left, py - stemLenPx - boxH, py - stemLenPx, below = false)
        val below = LabelSpot(left, py + stemLenPx, py + stemLenPx, below = true)
        val order = if (isSaddle) listOf(below, above) else listOf(above)
        return order.firstOrNull { isFree(it.left, it.top, it.left + boxW, it.top + boxH) }
    }
}
