package io.github.quillraven.kfgeditor.ui

import io.github.quillraven.kfgeditor.config.Animations.Companion.NO_DIRECTION
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class SideTest {
    @Test
    fun `common direction names stand for their side`() {
        val names = listOf("WEST", "W", "LEFT", "UP_RIGHT", "NE")
        val sides = listOf(Side.WEST, Side.WEST, Side.WEST, Side.NORTH_EAST, Side.NORTH_EAST)

        assertEquals(sides, names.map { Side.of(it) })
    }

    @Test
    fun `other names stand for no side`() {
        assertNull(Side.of("FORWARD"))
        assertNull(Side.of(NO_DIRECTION))
    }

    @Test
    fun `the case of a direction name does not matter`() {
        assertEquals(listOf(Side.SOUTH, Side.NORTH_EAST), listOf("down", "north_east").map { Side.of(it) })
    }
}
