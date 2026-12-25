package io.github.quillraven.kfgeditor.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.quillraven.kfgeditor.config.Bounds
import io.github.quillraven.kfgeditor.config.Geometry
import io.github.quillraven.kfgeditor.config.Shape
import io.github.quillraven.kfgeditor.config.ShapeId
import io.github.quillraven.kfgeditor.config.ShapeRole

/** How many sprite pixels next to a point a click still picks it. */
private const val POINT_PICK_MARGIN = 2f

/** A drag of the [handle] of [shapes], each with its bounds in sprite pixels when the drag started. */
internal class ShapeDrag(val shapes: List<Pair<Shape, Bounds>>, val handle: Handle, val spriteHeight: Int)

/** The shapes of the [state] that are selected, hovered, hidden or copied. */
internal class ShapeSelection(private val state: EditorState) {
    private var ids by mutableStateOf(emptySet<ShapeId>())
    val selected: List<Shape>
        get() = state.shapes.filter { it.id in ids }

    /** The selected shape if it is the only one. */
    val single: Shape?
        get() = selected.singleOrNull()
    var copied = emptyList<Shape>()
        private set
    var hovered by mutableStateOf<Shape?>(null)
    var hiddenRoles by mutableStateOf(emptySet<ShapeRole>())
        private set
    val visible: List<Shape>
        get() = state.shapes.filter { it.role !in hiddenRoles }

    /** Selects the shapes with these [ids], also ones that are about to be added. */
    fun select(ids: Set<ShapeId>) {
        this.ids = ids
    }

    fun clear() {
        ids = emptySet()
    }

    /** Ends the selection of the frame shapes, as their ids stand for other ones on another frame. */
    fun dropFrameShapes() {
        ids = ids.filterNot { it.isFrameShape }.toSet()
    }

    fun select(shape: Shape?) {
        if (shape != null) state.pause()
        ids = setOfNotNull(shape?.id)
    }

    /** Selects all visible shapes that the [area], in pixels of a sprite that is [spriteHeight] high, touches. */
    fun selectArea(area: Bounds, spriteHeight: Int) {
        state.pause()
        ids = visible
            .filter { state.project.toPixels(it.bounds, spriteHeight).intersects(area) }
            .map { it.id }
            .toSet()
    }

    fun copy() {
        selected.takeIf { it.isNotEmpty() }?.let { copied = it }
    }

    /**
     * Selects a shape at this pixel of a sprite that is [spriteHeight] pixels high, the smallest one first. Again at
     * the same place, it selects the next one below.
     */
    fun pick(x: Float, y: Float, spriteHeight: Int) {
        val hits = visible
            .map { it to state.project.toPixels(it.bounds, spriteHeight) }
            .filter { [shape, bounds] ->
                bounds.contains(x, y, margin = if (shape.geometry == Geometry.POINT) POINT_PICK_MARGIN else 0f)
            }
            .sortedBy { [_, bounds] -> bounds.area }
            .map { [shape, _] -> shape }
        select(if (hits.isEmpty()) null else hits[(hits.indexOf(single) + 1) % hits.size])
    }

    /**
     * What a drag from this pixel changes: the selected shapes if it starts on one of them, even below others,
     * otherwise the smallest shape there, which it selects. Returns null next to all shapes. [reach] is how many
     * pixels from a handle still count; only a single selected shape is resized.
     */
    fun startDrag(x: Float, y: Float, reach: Float, spriteHeight: Int): ShapeDrag? {
        val candidates = visible
            .sortedBy { it.bounds.area }
            .sortedByDescending { it.id in ids }
        for (shape in candidates) {
            val bounds = state.project.toPixels(shape.bounds, spriteHeight)
            val margin = if (shape.geometry == Geometry.POINT) maxOf(reach, POINT_PICK_MARGIN) else reach
            val handle = handleAt(bounds, shape.geometry, x, y, margin) ?: continue
            val isResize = handle != Handle.MOVE && shape.id == single?.id
            state.pause()
            if (shape.id !in ids) select(shape)
            val dragged = if (isResize) listOf(shape) else selected
            return ShapeDrag(
                shapes = dragged.map { it to state.project.toPixels(it.bounds, spriteHeight) },
                handle = if (isResize) handle else Handle.MOVE,
                spriteHeight = spriteHeight,
            )
        }
        return null
    }

    fun toggleRole(role: ShapeRole) {
        hiddenRoles = if (role in hiddenRoles) hiddenRoles - role else hiddenRoles + role
    }
}
