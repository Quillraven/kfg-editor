package io.github.quillraven.kfgeditor.ui

import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.round
import kotlin.math.min

/** Where the stage draws a sprite: its top left corner [origin] and the size of a sprite pixel. */
internal class SpritePlacement(val origin: IntOffset, val scale: Int) {
    fun toStage(x: Float, y: Float) = Offset(origin.x + x * scale, origin.y + y * scale)
}

internal class StageViewState {
    /** The screen pixels per sprite pixel, or null to fit the sprite into the stage. */
    var zoom by mutableStateOf<Int?>(null)
        private set

    /** The screen pixels from the center of the stage to the center of the sprite. */
    var pan by mutableStateOf(Offset.Zero)
        private set
    val isChanged: Boolean by derivedStateOf { zoom != null || pan != Offset.Zero }

    private var stageSize by mutableStateOf(IntSize.Zero)

    /** The screen pixels around a fitted sprite, and of a moved one that stay on the stage. */
    private var margin by mutableIntStateOf(0)

    fun resize(stageSize: IntSize, margin: Int) {
        this.stageSize = stageSize
        this.margin = margin
    }

    fun scale(size: IntSize): Int = zoom ?: min(
        (stageSize.width - margin * 2) / size.width,
        (stageSize.height - margin * 2) / size.height,
    ).coerceIn(ZOOM_RANGE)

    fun placement(size: IntSize): SpritePlacement {
        val scale = scale(size)
        val centered = IntOffset(
            x = (stageSize.width - size.width * scale) / 2,
            y = (stageSize.height - size.height * scale) / 2,
        )
        return SpritePlacement(centered + pan.round(), scale)
    }

    /** Moves the view by the [movement]; a part of the sprite's area, as wide as the margin, stays on the stage. */
    fun moveBy(movement: Offset, size: IntSize) {
        pan = limit(pan + movement, size)
    }

    /**
     * Zooms by [steps] screen pixels per sprite pixel. The point at [anchor], in screen pixels from the center of the
     * stage, keeps its place.
     */
    fun zoomBy(steps: Int, size: IntSize, anchor: Offset = Offset.Zero) {
        val oldZoom = scale(size)
        val newZoom = (oldZoom + steps).coerceIn(ZOOM_RANGE)
        zoom = newZoom
        pan = limit(anchor - (anchor - pan) * (newZoom.toFloat() / oldZoom), size)
    }

    fun reset() {
        zoom = null
        pan = Offset.Zero
    }

    private fun limit(pan: Offset, size: IntSize): Offset {
        val scale = scale(size)
        val maxX = ((stageSize.width + size.width * scale) / 2f - margin).coerceAtLeast(0f)
        val maxY = ((stageSize.height + size.height * scale) / 2f - margin).coerceAtLeast(0f)
        return Offset(pan.x.coerceIn(-maxX, maxX), pan.y.coerceIn(-maxY, maxY))
    }

    private companion object {
        val ZOOM_RANGE = 1..64
    }
}
