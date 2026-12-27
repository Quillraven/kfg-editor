package io.github.quillraven.kfgeditor.ui

import androidx.compose.ui.unit.IntRect
import io.github.quillraven.kfgeditor.HERO_FILE
import io.github.quillraven.kfgeditor.HeroCfg
import io.github.quillraven.kfgeditor.boxGame
import io.github.quillraven.kfgeditor.config.Bounds
import io.github.quillraven.kfgeditor.config.Geometry
import io.github.quillraven.kfgeditor.config.load
import io.github.quillraven.kfgeditor.project.kfgProject
import java.io.File
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class EditingTest {
    private val dir: File = Files.createTempDirectory("kfg-editor").toFile()
    private val file = dir.resolve(HERO_FILE.first).apply { writeText(HERO_FILE.second) }
    private val state = boxGame(dir, "*.cfg").let { EditorState(it, it.load()) }

    @AfterTest
    fun cleanUp() {
        dir.deleteRecursively()
    }

    private fun hit() = state.shapes.first { it.role.name == "Hit" }

    @Test
    fun `a moved circle keeps its radius and saving writes its center`() {
        state.editing.setShape(hit(), Bounds(3f, 4f, 2f, 2f))

        assertEquals(Bounds(3f, 4f, 2f, 2f), hit().bounds)
        assertTrue(state.editing.save())
        val text = file.readText().filterNot { it.isWhitespace() }
        assertTrue("\"hits\":[{\"x\":4.0,\"y\":5.0,\"radius\":1.0}]" in text, text)
    }

    @Test
    fun `saving without a change does not write the file`() {
        assertTrue(state.editing.save())

        assertEquals(HERO_FILE.second, file.readText())
    }

    @Test
    fun `a new shape is added to the frame and can be removed`() {
        val role = hit().role
        state.pauseAt(1)

        state.editing.addShape(role, role.fields.single { it.geometry == Geometry.CIRCLE }, Bounds(0f, 0f, 2f, 2f))
        assertEquals(Bounds(0f, 0f, 2f, 2f), state.selection.single?.bounds)

        state.editing.setShape(hit(), bounds = null)
        assertTrue(state.frames[1].shapes.isEmpty())
    }

    @Test
    fun `the shapes of a frame are copied to all frames`() {
        state.editing.copyShapesToAllFrames()

        assertEquals(listOf(1, 1), state.frames.map { it.shapes.size })
    }

    @Test
    fun `an area selects the shapes that it touches and pasting them replaces those of the frame`() {
        state.selection.selectArea(Bounds(0f, 0f, 100f, 100f), spriteHeight = 50)
        assertEquals(listOf("Hit", "Body", "Feet"), state.selection.selected.map { it.role.name })
        state.selection.copy()
        state.pauseAt(1)

        state.editing.paste()
        state.editing.paste()

        assertEquals(listOf(1, 1), state.frames.map { it.shapes.size })
        assertEquals(state.frames[0].shapes.single().bounds, state.frames[1].shapes.single().bounds)
        state.editing.undo()
        assertFalse(state.editing.hasChanges)
    }

    @Test
    fun `a copied shape is pasted into the role of the same name of another category`() {
        dir.resolve("other.cfg").writeText("""{ "clips": { "STAND": [{ "image": "a", "time": 0.1 }] } }""")
        val state = boxGame(dir, "hero.cfg", "other.cfg").let { EditorState(it, it.load()) }
        state.selection.selectArea(Bounds(0f, 0f, 100f, 100f), spriteHeight = 50)
        state.selection.copy()
        state.showCategory(state.project.categories[1])

        state.editing.paste()

        assertEquals(listOf("Body", "Feet"), state.shapes.filter { it.role.name != "Hit" }.map { it.role.name })
    }

    @Test
    fun `selected shapes move together and are deleted at once`() {
        state.selection.selectArea(Bounds(0f, 0f, 100f, 100f), spriteHeight = 50)
        val drag = requireNotNull(state.selection.startDrag(x = 20f, y = 45f, reach = 0f, spriteHeight = 50))

        state.editing.drag(drag, dx = 10f, dy = 0f)
        assertEquals(listOf(2f, 1f, 2f), state.selection.selected.map { it.bounds.x })

        state.editing.deleteSelection()
        assertTrue(state.shapes.isEmpty())
        state.editing.undo()
        state.editing.undo()
        assertFalse(state.editing.hasChanges)
    }

    @Test
    fun `a moved or repeated frame keeps its length and shapes`() {
        state.editing.moveFrame(1)
        assertEquals(listOf(200, 100), state.frames.map { it.millis })
        assertEquals(1, state.frameIdx)

        state.editing.duplicateFrame()
        assertEquals(listOf(0, 1, 1), state.frames.map { it.shapes.size })

        state.editing.removeFrame()
        assertEquals(listOf(200, 100), state.frames.map { it.millis })
    }

    @Test
    fun `a frame moved beyond an end goes to the other one`() {
        state.editing.moveFrame(-1)

        assertEquals(1, state.frameIdx)
        assertEquals(listOf(200, 100), state.frames.map { it.millis })
    }

    @Test
    fun `a new total length keeps the proportions and is exact`() {
        state.editing.setTotalMillis(100)

        assertEquals(listOf(33, 67), state.frames.map { it.millis })
    }

    @Test
    fun `a dragged handle resizes by whole pixels and keeps a pixel`() {
        val bounds = Bounds(2f, 2f, 4f, 4f)

        assertEquals(Bounds(2f, 2f, 7f, 4f), dragBounds(bounds, Geometry.RECT, Handle(1, 0), 2.6f, 9f))
        assertEquals(Bounds(5f, 2f, 1f, 4f), dragBounds(bounds, Geometry.RECT, Handle(-1, 0), 20f, 0f))
        assertEquals(Bounds(1f, 1f, 6f, 6f), dragBounds(bounds, Geometry.CIRCLE, Handle(0, -1), 0f, -1f))
    }

    @Test
    fun `a fitted shape covers the content and a circle its longer side`() {
        val content = IntRect(1, 2, 7, 4)

        assertEquals(Bounds(1f, 2f, 6f, 2f), fitBounds(Geometry.RECT, content))
        assertEquals(Bounds(1f, 0f, 6f, 6f), fitBounds(Geometry.CIRCLE, content))
    }

    @Test
    fun `typing a total length keeps the proportions and no frame gets empty`() {
        val mergeKey = Any()

        state.editing.setTotalMillis(2, mergeKey)
        assertEquals(listOf(1, 1), state.frames.map { it.millis })
        state.editing.setTotalMillis(600, mergeKey)

        assertEquals(listOf(200, 400), state.frames.map { it.millis })
    }

    @Test
    fun `undo and redo restore the object until it matches its file again`() {
        state.editing.setFrameMillis(500)
        state.editing.setAllFrameMillis(50)

        state.editing.undo()
        assertEquals(listOf(500, 200), state.frames.map { it.millis })
        state.editing.undo()
        assertFalse(state.editing.hasChanges)
        state.editing.redo()
        assertEquals(listOf(500, 200), state.frames.map { it.millis })
    }

    private fun category() = state.project.categories.single()

    @Test
    fun `a new frame is inserted after the current one and takes the image`() {
        state.editing.addFrame("c")

        assertEquals(listOf("a", "c", "b"), state.frames.map { it.sprite })
        assertEquals(1, state.frameIdx)

        state.editing.changeImage("d")
        assertEquals("d", state.frames[1].sprite)
        assertEquals(500, state.frames[1].millis)
    }

    @Test
    fun `a missing animation exists with its first frame and can be undone`() {
        file.writeText(HERO_FILE.second.replace(""""JUMP": [{ "image": "j", "time": 0.1 }],""", ""))
        val state = boxGame(dir, "*.cfg").let { EditorState(it, it.load()) }
        state.openAnimation("JUMP")
        assertTrue(state.isMissingFrames)

        state.editing.addFrame("j")
        assertEquals(listOf("j"), state.frames.map { it.sprite })

        state.editing.undo()
        assertTrue(state.isMissingFrames)
    }

    @Test
    fun `a missing animation can copy the frames of another one with their shapes`() {
        file.writeText(HERO_FILE.second.replace(""""JUMP": [{ "image": "j", "time": 0.1 }],""", ""))
        val state = boxGame(dir, "*.cfg").let { EditorState(it, it.load()) }
        state.openAnimation("JUMP")

        state.editing.copyAnimation("STAND")

        assertEquals(listOf("a", "b"), state.frames.map { it.sprite })
        assertEquals(1, state.frames[0].shapes.size)
    }

    @Test
    fun `a new animation gets the images that are named after it in the order of their numbers`() {
        listOf("jump_10", "jump_2", "jump_x", "jumpy_1").forEach { dir.resolve("$it.png").createNewFile() }
        file.writeText(HERO_FILE.second.replace(""""JUMP": [{ "image": "j", "time": 0.1 }],""", ""))
        val state = boxGame(dir, "*.cfg").let { EditorState(it, it.load()) }
        state.openAnimation("JUMP")

        state.editing.createFromImages("JUMP")

        assertEquals(listOf("jump_2", "jump_10"), state.frames.map { it.sprite })
        state.editing.undo()
        assertTrue(state.isMissingFrames)
    }

    @Test
    fun `a new object gets every animation that there are images for`() {
        dir.resolve("ghost").mkdir()
        listOf("stand_2", "stand_1", "jump_1").forEach { dir.resolve("ghost/$it.png").createNewFile() }
        val state = boxGame(dir, "*.cfg").let { EditorState(it, it.load()) }

        assertEquals(listOf("ghost/stand_1"), state.editing.newObjectSprites(category()).filter { "ghost" in it })
        assertEquals(null, state.editing.createObject(category(), "ghost", "ghost/stand_1"))

        state.openAnimation("STAND")
        assertEquals(listOf("ghost/stand_1", "ghost/stand_2"), state.frames.map { it.sprite })
        state.openAnimation("JUMP")
        assertEquals(listOf("ghost/jump_1"), state.frames.map { it.sprite })
    }

    @Test
    fun `saving an undone new object leaves nothing of it to redo`() {
        state.editing.createObject(category(), "ghost", "g")
        state.editing.setFrameMillis(300)
        state.editing.undo()
        state.editing.undo()

        assertTrue(state.editing.save())

        assertFalse(state.editing.history.canRedo)
    }

    @Test
    fun `a new object is listed with its problems and written on save`() {
        assertEquals(null, state.editing.createObject(category(), "ghost", "g"))

        assertEquals("ghost", state.selected?.name)
        assertTrue(state.objectProblems.any { [obj, problem] -> obj.name == "ghost" && problem == "It has no body" })
        assertFalse(dir.resolve("ghost.cfg").exists())
        assertTrue(state.editing.save())
        assertEquals(listOf("ghost", "hero"), state.project.load().objects.map { it.name }.sorted())
        assertFalse(state.editing.history.canUndo)
    }

    @Test
    fun `creating an object can be undone and needs a free and valid name`() {
        assertTrue(state.editing.createObject(category(), "hero", "g") != null)
        assertTrue(state.editing.createObject(category(), "no/name", "g") != null)

        state.editing.createObject(category(), "ghost", "g")
        state.editing.undo()
        assertEquals(listOf("hero"), state.loaded.objects.map { it.name })
        assertEquals("hero", state.selected?.name)
        assertFalse(state.editing.hasChanges)

        state.editing.redo()
        assertEquals(2, state.loaded.objects.size)
    }

    private fun hero() = state.loaded.objects.single()

    @Test
    fun `a deleted object keeps its file until saving and the deletion can be undone`() {
        state.editing.deleteObject(hero())

        assertTrue(state.loaded.objects.isEmpty())
        assertEquals(null, state.selected)
        assertTrue(state.editing.hasChanges)
        assertTrue(file.exists())

        state.editing.undo()
        assertEquals("hero", state.selected?.name)
        assertFalse(state.editing.hasChanges)

        state.editing.redo()
        assertTrue(state.editing.save())
        assertFalse(file.exists())
        assertFalse(state.editing.hasChanges)
    }

    @Test
    fun `undoing a saved deletion writes the object again`() {
        state.editing.deleteObject(hero())
        state.editing.save()

        state.editing.undo()
        assertTrue(state.editing.hasChanges)
        assertTrue(state.editing.save())

        assertEquals(listOf("hero"), state.project.load().objects.map { it.name })
    }

    @Test
    fun `deleting a new object leaves nothing to save`() {
        state.editing.createObject(category(), "ghost", "g")

        state.editing.deleteObject(state.selected!!)

        assertFalse(state.editing.hasChanges)
        assertEquals("hero", state.selected?.name)
        assertTrue(state.editing.save())
        assertFalse(dir.resolve("ghost.cfg").exists())
    }

    @Test
    fun `an object of a list is removed from it and the last one leaves an empty list`() {
        file.writeText("[${HERO_FILE.second}, ${HERO_FILE.second}]")
        val state = boxGame(dir, "*.cfg").let { EditorState(it, it.load()) }
        val [first, second] = state.loaded.objects

        state.editing.deleteObject(first)
        assertTrue(state.editing.save())
        assertEquals(1, state.project.load().objects.size)

        state.editing.deleteObject(second)
        assertTrue(state.editing.save())
        assertEquals("[]", file.readText())

        state.editing.undo()
        state.editing.undo()
        assertEquals(listOf(first, second), state.loaded.objects)
    }

    @Test
    fun `saving a new object creates the missing folder of its file`() {
        val project = kfgProject("Test", dir.path, dir.path, pixelsPerUnit = 1f) {
            category<HeroCfg>("Heroes", "a/b/*.cfg", newFrom = "*") {
                imagePath(HeroCfg::image)
            }
        }
        val state = EditorState(project, project.load())
        assertEquals(null, state.editing.createObject(state.category, "ghost", "g"))

        assertTrue(state.editing.save(), state.editing.error)

        assertEquals(listOf("ghost"), project.load().objects.map { it.name })
    }
}
