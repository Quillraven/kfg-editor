package io.github.quillraven.kfgeditor.ui

import io.github.quillraven.kfgeditor.boxGame
import io.github.quillraven.kfgeditor.config.load
import kotlin.io.path.createTempDirectory
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

class ImageSwitchTest {
    private val dir = createTempDirectory("kfg-switch").toFile()

    @BeforeTest
    fun writeGame() {
        listOf("old/stand_0", "old/stand_1", "old/jump_0", "big/stand_0", "big/stand_1", "big/stand_2", "same/stand_0",
            "same/stand_1", "same/jump_0").forEach {
            dir.resolve("$it.png").apply { parentFile.mkdirs() }.createNewFile()
        }
        dir.resolve("hero.cfg").writeText(
            """{
                "image": "old",
                "body": { "x": 0, "y": 0, "width": 4, "height": 4 },
                "clips": {
                    "STAND": [
                        { "image": "stand_0", "time": 0.3 },
                        { "image": "stand_1", "time": 0.2, "hits": [{ "x": 2, "y": 3, "radius": 1 }] }
                    ],
                    "JUMP": [{ "image": "jump_0", "time": 0.1, "hits": [{ "x": 1, "y": 1, "radius": 1 }] }]
                }
            }""",
        )
    }

    @AfterTest
    fun cleanUp() {
        dir.deleteRecursively()
    }

    private fun state(): EditorState {
        val project = boxGame(dir, "hero.cfg")
        return EditorState(project, project.load())
    }

    private fun EditorState.switchTo(sprite: String): ImageSwitch {
        val obj = assertNotNull(selected)
        return assertNotNull(editing.planImageSwitch(obj, sprite))
    }

    private fun EditorState.json() = selected?.content?.json.toString()

    @Test
    fun `frames keep their data by position and new ones get the defaults`() {
        val state = state()
        val switch = state.switchTo("big/stand_0")

        assertEquals(listOf("Stand: 2 → 3 frames", "Jump: removed, removes the shapes of 1 frame"), switch.changes)
        state.editing.switchImage(switch)

        assertEquals(
            """{"image":"big","body":{"x":0.0,"y":0.0,"width":4.0,"height":4.0},"clips":{"STAND":[""" +
                """{"image":"stand_0","time":0.3},""" +
                """{"image":"stand_1","time":0.2,"hits":[{"x":2.0,"y":3.0,"radius":1.0}]},""" +
                """{"image":"stand_2","time":0.5}]}}""",
            state.json(),
        )
    }

    @Test
    fun `a switch with the same frames changes only the path and is undone at once`() {
        val state = state()
        val before = state.json()
        val switch = state.switchTo("same/stand_0")

        assertEquals(emptyList(), switch.changes)
        state.editing.switchImage(switch)
        assertEquals(before.replace("\"old\"", "\"same\""), state.json())

        state.editing.undo()
        assertEquals(before, state.json())
        state.editing.redo()
        assertEquals("same", state.editing.imagePathOf(assertNotNull(state.selected)))
    }

    @Test
    fun `only the folders of new objects are offered`() {
        val state = state()

        assertEquals(
            listOf("big/stand_0", "old/stand_0", "same/stand_0"),
            state.editing.switchableSprites(assertNotNull(state.selected)),
        )
    }
}
