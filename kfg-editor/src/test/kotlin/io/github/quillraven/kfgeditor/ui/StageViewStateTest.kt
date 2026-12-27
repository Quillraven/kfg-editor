package io.github.quillraven.kfgeditor.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

class StageViewStateTest {
    private val sprite = IntSize(10, 10)
    private val view = StageViewState().apply { resize(IntSize(width = 100, height = 60), margin = 10) }

    @Test
    fun `the sprite is fitted into the center of the stage`() {
        val placement = view.placement(sprite)

        assertEquals(4, placement.scale)
        assertEquals(IntOffset(30, 10), placement.origin)
    }

    @Test
    fun `zooming keeps the point at the cursor in place until the view is reset`() {
        view.zoomBy(steps = 4, size = sprite, anchor = Offset(20f, 0f))

        assertEquals(8, view.zoom)
        assertEquals(Offset(20f, 0f), view.pan + Offset(5f, 0f) * 8f)
        view.reset()
        assertFalse(view.isChanged)
    }

    @Test
    fun `fractions of a scroll step add up`() {
        repeat(3) { view.scrollBy(delta = 0.25f, speed = 1, sprite, Offset.Zero) }
        assertFalse(view.isChanged)

        view.scrollBy(delta = 0.25f, speed = 1, sprite, Offset.Zero)
        assertEquals(5, view.zoom)
        view.scrollBy(delta = -1f, speed = 4, sprite, Offset.Zero)
        assertEquals(1, view.zoom)
    }

    @Test
    fun `a part of the sprite stays on the stage`() {
        view.moveBy(Offset(1000f, -1000f), sprite)

        assertEquals(Offset(60f, -40f), view.pan)
    }
}
