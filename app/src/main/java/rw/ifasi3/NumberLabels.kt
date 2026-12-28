package rw.ifasi3

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect

/** All coordinates here are canvas pixels. Drawing and hit testing use the same rectangles. */
internal data class NumberLabel(val number: Int, val anchor: Offset, val bounds: Rect)

internal fun numberLabel(
    number: Int, at: Offset, textWidth: Float, density: Float, selected: Boolean = false
): NumberLabel {
    // Include the 1.5 dp outer half of the stroke in both the collision and tap bounds.
    val rx = maxOf(textWidth/2 + 7*density, 11*density) + 1.5f*density
    val ry = (if (selected) 14.5f else 11.5f)*density
    return NumberLabel(number, at, Rect(at.x-rx, at.y-ry, at.x+rx, at.y+ry))
}

internal fun List<NumberLabel>.numberAt(point: Offset): Int? =
    firstOrNull { it.bounds.contains(point) }?.number

/** Keep uncrowded labels fixed. Move the others the shortest practical distance. */
internal fun layoutNumbers(
    labels: List<NumberLabel>, width: Float, height: Float, density: Float,
    spread: Boolean, topInset: Float, controls: Float, pin: Offset? = null, bottomInset: Float = 0f
): List<NumberLabel> {
    val top = maxOf(2f, topInset) * density
    val bottomPx = bottomInset * density
    val viewport = Rect(2*density, top, width-2*density, height - maxOf(2f, bottomInset) * density)
    val blocked = listOf(
        Rect(width-65*density, height - bottomPx - controls*density, width, height),
        Rect(0f, height - bottomPx - 70*density, 116*density, height),
        Rect(0f, height - bottomPx - 32*density, 165*density, height)
    )
    val pinBounds = pin?.let { Rect(it, 12 * density) }
    val placed = ArrayList<NumberLabel>(labels.size)
    fun fits(box: Rect): Boolean {
        if (box.left < viewport.left || box.right > viewport.right ||
            box.top < viewport.top || box.bottom > viewport.bottom) return false
        if (pinBounds?.overlaps(box) == true || blocked.any { it.overlaps(box) }) return false
        val padded = box.inflate(3 * density)
        return placed.none { it.bounds.overlaps(padded) }
    }
    val crowded = labels.filter { label ->
        if (fits(label.bounds)) {
            placed += label
            false
        } else true
    }
    if (!spread) return placed
    for (label in crowded) {
        var nearest: Rect? = null
        for (shift in offsets) {
            // Keep a nearby viable position over a long leader line. Only
            // extend the search when controls or other badges block it.
            if (nearest != null && shift.getDistanceSquared() > 80f * 80f) break
            val box = label.bounds.translate(shift * density)
            if (!fits(box)) continue
            if (nearest == null) nearest = box
            // Leave room for the dot and a visible line. Avoid covering the
            // anchor of a second section whose badge has yet to be placed.
            if (box.inflate(7 * density).contains(label.anchor)) continue
            val margin = box.inflate(4 * density)
            if (crowded.any { margin.contains(it.anchor) }) continue
            nearest = box
            break
        }
        nearest?.let { placed += label.copy(bounds = it) }
    }
    return placed
}

// Search a fixed grid in order of distance, only for visible labels in the selected zone.
private val offsets = buildList<Offset> {
    for (dy in -30..30) for (dx in -30..30) {
        if (dx*dx + dy*dy in 1..900) add(Offset(dx*5f, dy*5f))
    }
}.sortedBy { it.getDistanceSquared() }
