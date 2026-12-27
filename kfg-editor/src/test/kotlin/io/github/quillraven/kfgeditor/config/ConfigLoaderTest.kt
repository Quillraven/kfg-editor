package io.github.quillraven.kfgeditor.config

import androidx.compose.ui.graphics.Color
import io.github.quillraven.kfgeditor.Clip
import io.github.quillraven.kfgeditor.ClipFrame
import io.github.quillraven.kfgeditor.HERO_FILE
import io.github.quillraven.kfgeditor.HeroCfg
import io.github.quillraven.kfgeditor.boxGame
import io.github.quillraven.kfgeditor.config.Animations.Companion.NO_DIRECTION
import io.github.quillraven.kfgeditor.project.kfgProject
import io.github.quillraven.kfgeditor.ui.EditorState
import java.io.File
import java.nio.file.Files
import org.junit.jupiter.api.Assumptions.assumeFalse
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class ConfigLoaderTest {
    private val dir: File = Files.createTempDirectory("object-editor").toFile()

    @AfterTest
    fun cleanUp() {
        dir.deleteRecursively()
    }

    private fun load(vararg files: Pair<String, String>): LoadedProject {
        files.forEach { [name, text] -> dir.resolve(name).writeText(text) }
        return boxGame(dir, "*.cfg").load()
    }

    private fun LoadedProject.singleObject(): EditorObject = objects.single()

    private fun EditorObject.frameShapes(): List<Shape> =
        animations.getValue("STAND").getValue(NO_DIRECTION).first().shapes

    @Test
    fun `shapes are in pixels from the top left corner`() {
        val obj = load(HERO_FILE).singleObject()
        val project = boxGame(dir, "*.cfg")
        val pixels = (obj.frameShapes() + obj.shapes).map { project.toPixels(it.bounds, spriteHeight = 50) }

        val hit = Bounds(x = 10f, y = 10f, width = 20f, height = 20f)
        assertEquals(listOf(hit, Bounds(x = 0f, y = 10f, width = 40f, height = 40f)), pixels.take(2))
    }

    @Test
    fun `each geometry is read from its config field`() {
        dir.resolve("hero.cfg").writeText(
            """{
                "body": { "x": 1, "y": 2, "width": 3, "height": 4 },
                "clips": { "STAND": [{ "image": "a", "time": 1, "hits": [{ "x": 5, "y": 6, "radius": 2 }] }] }
            }""",
        )
        val project = kfgProject("Test", dir.path, dir.path, pixelsPerUnit = 10f) {
            val mark = shape("Mark", color = Color.Red) {
                rect(HeroCfg::body)
                ellipse(HeroCfg::body)
                point(HeroCfg::body)
                circle(ClipFrame::hits)
            }
            category<HeroCfg>("Heroes", "*.cfg") {
                shapes(mark)
                animations(HeroCfg::clips) {
                    image { it.image }
                    duration(ClipFrame::time)
                }
            }
        }

        val shapes = project.load().singleObject().let { it.frameShapes() + it.shapes }

        val box = Bounds(x = 1f, y = 2f, width = 3f, height = 4f)
        assertEquals(
            listOf(Geometry.CIRCLE, Geometry.RECT, Geometry.ELLIPSE, Geometry.POINT),
            shapes.map { it.geometry })
        assertEquals(listOf(Bounds(3f, 4f, 4f, 4f), box, box, Bounds(1f, 2f)), shapes.map { it.bounds })
    }

    @Test
    fun `animations without directions have all clips of the enum`() {
        val obj = load(HERO_FILE).singleObject()
        val animations = obj.category.animations

        assertEquals(listOf("STAND", "JUMP"), animations?.types)
        assertEquals(listOf(NO_DIRECTION), animations?.directions)
        assertEquals(listOf("j"), obj.animations.getValue("JUMP").getValue(NO_DIRECTION).map { it.sprite })
        assertEquals(listOf("Hit"), obj.frameShapes().map { it.role.name })
        assertEquals(listOf(100, 200), obj.animations.getValue("STAND").getValue(NO_DIRECTION).map { it.millis })
    }

    @Test
    fun `animations without directions can offer some clips only`() {
        dir.resolve("hero.cfg").writeText(HERO_FILE.second)
        val project = kfgProject("Test", dir.path, dir.path, pixelsPerUnit = 10f) {
            category<HeroCfg>("Heroes", "*.cfg") {
                animations(HeroCfg::clips) {
                    image { it.image }
                    duration(ClipFrame::time)
                    types(Clip.JUMP)
                }
            }
        }
        val obj = project.load().singleObject()

        assertEquals(listOf("JUMP"), obj.category.animations?.types)
        assertEquals("j", obj.sprite)
    }

    @Test
    fun `an unreadable file is a problem and the others load`() {
        val loaded = load(HERO_FILE, "broken.cfg" to """{ "clips": 3 }""")

        assertEquals(listOf("hero"), loaded.objects.map { it.name })
        assertTrue(loaded.problems.single().startsWith("broken.cfg"))
    }

    @Test
    fun `a file with a list has several objects, which the category can name`() {
        val clips = """"clips": { "STAND": [{ "image": "a", "time": 1 }] }"""
        dir.resolve("heroes.cfg").writeText("""[{ $clips }, { "body": null, $clips }]""")
        var number = 0
        val project = kfgProject("Test", dir.path, dir.path, pixelsPerUnit = 10f) {
            category<HeroCfg>("Heroes", "*.cfg") {
                objectName { "hero ${++number}" }
                animations(HeroCfg::clips) {
                    image { it.image }
                    duration(ClipFrame::time)
                }
            }
        }

        assertEquals(listOf("hero 1", "hero 2"), project.load().objects.map { it.name })
    }

    @Test
    fun `an object without frames and image path is a problem`() {
        dir.resolve("empty.cfg").writeText("""{ "clips": {} }""")
        val loaded = kfgProject("Test", dir.path, dir.path, pixelsPerUnit = 10f) {
            category<HeroCfg>("Heroes", "*.cfg") {
                animations(HeroCfg::clips) {
                    image(ClipFrame::image)
                    duration(ClipFrame::time)
                }
            }
        }.load()

        assertEquals(emptyList(), loaded.objects)
        assertTrue(loaded.problems.single().startsWith("empty.cfg"))
    }

    @Test
    fun `an object without frames is loaded and its image is missing`() {
        val loaded = load("empty.cfg" to """{ "image": "ghost" }""")

        assertEquals(emptyList(), loaded.problems)
        val problems = EditorState(loaded.project, loaded).objectProblems.map { it.second }
        assertTrue("The image ghost.png is missing" in problems)
    }

    @Test
    fun `a file cannot belong to two categories`() {
        dir.resolve("hero.cfg").writeText("{}")

        assertFailsWith<IllegalArgumentException> { boxGame(dir, "*.cfg", "hero.*") }
    }

    @Test
    fun `a file without read permission is a problem and the others load`() {
        dir.resolve("locked.cfg").apply { writeText(HERO_FILE.second) }.setReadable(false)
        assumeFalse(dir.resolve("locked.cfg").canRead(), "the user can read every file")

        val loaded = load(HERO_FILE)

        assertEquals(listOf("hero"), loaded.objects.map { it.name })
        assertTrue(loaded.problems.single().startsWith("locked.cfg"))
        val state = EditorState(loaded.project, loaded)
        assertEquals("locked.cfg already exists", state.editing.createObject(state.category, "locked", "g"))
    }

    @Test
    fun `a shape field that holds no object is a problem`() {
        dir.resolve("hero.cfg").writeText(HERO_FILE.second)
        val project = kfgProject("Test", dir.path, dir.path, pixelsPerUnit = 10f) {
            val time = shape("Time", color = Color.Red) { point(ClipFrame::time) }
            category<HeroCfg>("Heroes", "*.cfg") {
                shapes(time)
                animations(HeroCfg::clips) {
                    image { it.image }
                    duration(ClipFrame::time)
                }
            }
        }

        val problem = project.load().problems.single()

        assertTrue("'Time'" in problem && "'time'" in problem, problem)
    }

    @Test
    fun `an object shows its first frame if an animation before it is empty`() {
        val loaded = load("hero.cfg" to """{ "clips": { "JUMP": [], "STAND": [{ "image": "a", "time": 1 }] } }""")

        assertEquals(emptyList(), loaded.problems)
        assertEquals("a", loaded.singleObject().sprite)
    }
}
