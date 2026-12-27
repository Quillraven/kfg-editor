package io.github.quillraven.kfgeditor.ui

import androidx.compose.ui.unit.IntRect
import io.github.quillraven.kfgeditor.config.Bounds
import io.github.quillraven.kfgeditor.config.Geometry
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

internal data class Handle(val x: Int, val y: Int) {
    fun positionOn(bounds: Bounds): Pair<Float, Float> =
        bounds.x + bounds.width * (x + 1) / 2f to bounds.y + bounds.height * (y + 1) / 2f

    companion object {
        val MOVE = Handle(0, 0)
    }
}

internal val Geometry.resizeHandles: List<Handle>
    get() {
        if (this == Geometry.POINT) return emptyList()

        val all = (-1..1).flatMap { x -> (-1..1).map { y -> Handle(x, y) } } - Handle.MOVE
        return if (this == Geometry.CIRCLE) all.filter { it.x == 0 || it.y == 0 } else all
    }

internal fun fitBounds(geometry: Geometry, content: IntRect): Bounds {
    val width = content.width.toFloat()
    val height = content.height.toFloat()
    val left = content.left.toFloat()
    val top = content.top.toFloat()
    if (geometry != Geometry.CIRCLE) return Bounds(left, top, width, height)

    val diameter = max(width, height)
    return Bounds(left + (width - diameter) / 2f, top + (height - diameter) / 2f, diameter, diameter)
}

internal fun dragBounds(bounds: Bounds, geometry: Geometry, handle: Handle, dx: Float, dy: Float): Bounds {
    val moveX = dx.roundToInt().toFloat()
    val moveY = dy.roundToInt().toFloat()
    val (x, y, width, height) = bounds
    if (handle == Handle.MOVE) return bounds.copy(x = x + moveX, y = y + moveY)

    if (geometry == Geometry.CIRCLE) {
        val change = if (handle.x != 0) moveX * handle.x else moveY * handle.y
        val diameter = max(width + change * 2f, 1f)
        val shift = (width - diameter) / 2f
        return Bounds(x + shift, y + shift, diameter, diameter)
    }

    val left = if (handle.x < 0) (x + moveX).coerceAtMost(x + width - 1f) else x
    val top = if (handle.y < 0) (y + moveY).coerceAtMost(y + height - 1f) else y
    val right = if (handle.x > 0) (x + width + moveX).coerceAtLeast(x + 1f) else x + width
    val bottom = if (handle.y > 0) (y + height + moveY).coerceAtLeast(y + 1f) else y + height
    return Bounds(left, top, right - left, bottom - top)
}

internal fun handleAt(bounds: Bounds, geometry: Geometry, x: Float, y: Float, reach: Float): Handle? {
    val handle = geometry.resizeHandles.firstOrNull {
        val [handleX, handleY] = it.positionOn(bounds)
        abs(x - handleX) <= reach && abs(y - handleY) <= reach
    }
    return handle ?: Handle.MOVE.takeIf { bounds.contains(x, y, if (geometry == Geometry.POINT) reach else 0f) }
}
