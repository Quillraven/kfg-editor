package io.github.quillraven.kfgeditor.ui

import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.IntSize
import io.github.quillraven.kfgeditor.ClipFrame
import io.github.quillraven.kfgeditor.HERO_FILE
import io.github.quillraven.kfgeditor.HeroCfg
import io.github.quillraven.kfgeditor.boxGame
import io.github.quillraven.kfgeditor.config.Animations.Companion.NO_DIRECTION
import io.github.quillraven.kfgeditor.config.load
import io.github.quillraven.kfgeditor.config.shape
import io.github.quillraven.kfgeditor.project.kfgProject
import java.io.File
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull

class EditorStateTest {
    private val dir: File = Files.createTempDirectory("kfg-editor").toFile()

    private fun state(vararg files: Pair<String, String>): EditorState {
        files.forEach { [name, text] -> dir.resolve(name).writeText(text) }
        val project = boxGame(dir, "*.cfg")
        return EditorState(project, project.load())
    }

    @AfterTest
    fun cleanUp() {
        dir.deleteRecursively()
    }

    @Test
    fun `an object opens with the first type of the enum`() {
        val state = state(HERO_FILE)

        assertEquals("hero", state.selected?.name)
        assertEquals("STAND", state.animation)
        assertEquals(NO_DIRECTION, state.direction)
        assertEquals(listOf(100, 200), state.frames.map { it.millis })
    }

    @Test
    fun `the animation starts over after its last frame`() {
        val state = state(HERO_FILE)

        state.showNextFrame()
        assertEquals(1, state.frameIdx)
        state.showNextFrame()
        assertEquals(0, state.frameIdx)
    }

    @Test
    fun `pausing counts frames beyond both ends of the animation`() {
        val state = state(HERO_FILE)

        state.pauseAt(-1)
        assertEquals(1, state.frameIdx)
        assertFalse(state.isPlaying)
    }

    @Test
    fun `picking selects the smallest shape first and then the ones below`() {
        val state = state(HERO_FILE)
        fun pick() = state.selection.apply { pick(x = 20f, y = 45f, spriteHeight = 50) }.single?.role?.name

        assertEquals(listOf("Feet", "Body", "Feet"), listOf(pick(), pick(), pick()))
        state.selection.pick(x = 49f, y = 1f, spriteHeight = 50)
        assertNull(state.selection.single)
    }

    @Test
    fun `a point is picked by a click next to it`() {
        // the body is at (1, 1)
        val hero = HERO_FILE.second.replace(""""body": { "x": 0, "y": 0""", """"body": { "x": 1, "y": 1""")
        dir.resolve("hero.cfg").writeText(hero)
        val project = kfgProject("Test", dir.path, dir.path, pixelsPerUnit = 10f) {
            val spot = shape("Spot", color = Color.Red) {
                point(HeroCfg::body)
            }
            category<HeroCfg>("Heroes", "*.cfg") {
                shapes(spot)
                animations(HeroCfg::clips) {
                    image { it.image }
                    duration(ClipFrame::time)
                }
            }
        }
        val state = EditorState(project, project.load())

        state.selection.pick(x = 12f, y = 39f, spriteHeight = 50)
        assertEquals("Spot", state.selection.single?.role?.name)
        state.selection.pick(x = 13f, y = 40f, spriteHeight = 50)
        assertNull(state.selection.single)
    }

    @Test
    fun `hidden shapes cannot be picked`() {
        val state = state(HERO_FILE)

        state.selection.toggleRole(state.shapes.first { it.role.name == "Feet" }.role)
        state.selection.pick(x = 20f, y = 45f, spriteHeight = 50)
        assertEquals("Body", state.selection.single?.role?.name)
    }

    @Test
    fun `the selection of a frame shape ends with its frame and the one of an object shape stays`() {
        val state = state(HERO_FILE)
        val [hit, body] = state.shapes

        state.selection.select(hit)
        state.pauseAt(1)
        assertNull(state.selection.single)
        state.selection.select(body)
        state.pauseAt(0)
        assertEquals(body, state.selection.single)
    }

    @Test
    fun `opening an object fits it into the stage again`() {
        val state = state(HERO_FILE)
        state.view.zoomBy(steps = 1, size = IntSize(10, 10))

        state.open(state.objectsOf(state.category).single())

        assertFalse(state.view.isChanged)
    }

    @Test
    fun `the search ignores the case`() {
        val state = state(HERO_FILE, "villain.cfg" to """{ "clips": { "STAND": [{ "image": "v", "time": 1 }] } }""")

        assertEquals(listOf("hero", "villain"), state.objectsOf(state.category).map { it.name })
        state.query.setTextAndPlaceCursorAtEnd("VILL")
        assertEquals(listOf("villain"), state.objectsOf(state.category).map { it.name })
    }
}
