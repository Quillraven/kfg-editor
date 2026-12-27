package io.github.quillraven.kfgeditor.project

import androidx.compose.ui.graphics.Color
import io.github.quillraven.kfgeditor.config.shape
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.io.path.createTempDirectory
import kotlin.io.path.createTempDirectory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull

@Serializable
private enum class Move { IDLE, WALK_ATTACK }

@Serializable
private enum class Facing { DOWN, LEFT, UP_LEFT }

@Serializable
private data class Area(val x: Float, val y: Float, val width: Float, val height: Float)

@Serializable
private data class Step(val image: String, val time: Float)

@Serializable
private data class Unit1(val folder: String, val body: Area? = null, val steps: Map<Move, List<Step>> = emptyMap())

@Serializable
private data class Thing(val image: String, val body: Area? = null)

@Serializable
private data class Extent(val width: Float, val height: Float)

@Serializable
private data class Auto(val folder: String, val size: Extent, val steps: Map<Move, List<Step>> = emptyMap())

class ProjectDslTest {
    private val dir = createTempDirectory("kfg-dsl").toFile().apply { deleteOnExit() }

    private val project = kfgProject("Test", dir.path, dir.path, pixelsPerUnit = 1f) {
        val body = shape("Body", Color.Red) {
            rect(Unit1::body)
            rect(Thing::body)
        }
        category<Unit1>("Units", "unit/*.cfg", newFrom = "**") {
            shapes(body)
            imagePath(Unit1::folder)
            animations(Unit1::steps) {
                image { it.image }
                duration(Step::time)
                newFrame { Step(it, 0.1f) }
            }
        }
        category<Thing>("Things", "thing.cfg", newFrom = "things/*") {
            shapes(body)
            imagePath(Thing::image)
            objectName { it.image }
        }
    }

    @Suppress("UNCHECKED_CAST")
    private val units = project.categories[0] as Category<Unit1>

    @Suppress("UNCHECKED_CAST")
    private val things = project.categories[1] as Category<Thing>

    @Test
    fun `a shape role of several config classes has the fields of its category`() {
        project.categories.forEach { assertEquals(1, it.shapeRoles.single().fields.size) }
    }

    @Test
    fun `images are named after their type, direction and frame by default`() {
        assertEquals(ImageName<Move, Nothing>(Move.WALK_ATTACK, 2), defaultImageName<Move>("hero/walk_attack_2"))
        assertEquals(
            ImageName(Move.WALK_ATTACK, 3, Facing.UP_LEFT),
            defaultDirectedImageName<Move, Facing>("hero/walk_attack_up_left_3"),
        )
        assertNull(defaultImageName<Move>("hero/idle"))
        assertNull(defaultDirectedImageName<Move, Facing>("hero/idle_1"))
    }

    @Test
    fun `a new frame must show the file of its object`() {
        val animations = assertNotNull(units.animations)

        assertNotNull(animations.newFrame(Unit1("hero"), "hero/idle_00"))
        assertNull(animations.newFrame(Unit1("hero"), "villain/idle_0"))
    }

    @Test
    fun `an animated object is offered by the first image of its folder`() {
        val sprites = listOf("hero/idle_1", "hero/idle_2", "hero/walk_attack_0", "idle_0")
        fun create(sprite: String) = assertNotNull(units.newObject).invoke("bob", sprite, sprites)

        assertEquals("unit/bob.cfg", create("hero/idle_1")?.file)
        assertEquals("""{"folder":"hero"}""", create("hero/idle_1")?.json.toString())
        assertNull(create("hero/idle_2"))
        assertNull(create("hero/walk_attack_0"))
    }

    @Test
    fun `a still object is offered by the images of its pattern`() {
        fun create(sprite: String) = assertNotNull(things.newObject).invoke("", sprite, emptyList())

        assertEquals("""{"image":"things/rock"}""", create("things/rock")?.json.toString())
        assertNull(create("things/big/rock"))
        assertNull(create("hero/idle_1"))
    }

    @Test
    fun `fields are enough to create frames and objects and to fill in the size`() {
        val dir = createTempDirectory().toFile()
        val auto = kfgProject("Auto", dir.path, dir.path, pixelsPerUnit = 1f) {
            category<Auto>("Autos", "*.cfg", newFrom = "*") {
                imagePath(Auto::folder)
                animations(Auto::steps) {
                    image(Step::image)
                    duration(Step::time, default = 0.5f)
                }
                size(Auto::size)
            }
        }

        @Suppress("UNCHECKED_CAST")
        val category = auto.categories.single() as Category<Auto>
        val created = assertNotNull(category.newObject).invoke("bob", "hero/idle_0", listOf("hero/idle_0"))
        val value = Json.decodeFromJsonElement(category.serializer, assertNotNull(created).json)
        val frame = assertNotNull(category.animations).newFrame(value, "hero/idle_1")

        assertEquals("hero", value.folder)
        assertEquals("""{"image":"idle_1","time":0.5}""", frame.toString())
        assertEquals(Extent(2f, 3f), category.derivations.single()(value, SpriteSize(2f, 3f)).size)
    }

    @Test
    fun `new objects can start from single images and from folders`() {
        val project = kfgProject("Test", dir.path, dir.path, pixelsPerUnit = 1f) {
            category<Unit1>("Units", "units.cfg", newFrom = "props/*") {
                imagePath(Unit1::folder)
                animations(Unit1::steps) {
                    image(Step::image)
                    duration(Step::time)
                }
            }
        }
        val newObject = assertNotNull(project.categories.single().newObject)
        fun jsonOf(sprite: String) = newObject("", sprite, listOf(sprite))?.json?.toString()

        assertEquals("""{"folder":"props/rock"}""", jsonOf("props/rock"))
        assertEquals("""{"folder":"props/fire"}""", jsonOf("props/fire/idle_0"))
        assertNull(jsonOf("hero/idle_0"))
        assertNull(jsonOf("props/big/fire/idle_0"))
    }

    @Test
    fun `a category without images for new objects cannot create any`() {
        assertNull(thingProject().categories.single().newObject)
    }

    @Test
    fun `the image path can follow the animations`() {
        val project = kfgProject("Test", dir.path, dir.path, pixelsPerUnit = 1f) {
            category<Unit1>("Units", "*.cfg") {
                animations(Unit1::steps) {
                    image(Step::image)
                    duration(Step::time)
                }
                imagePath(Unit1::folder)
            }
        }

        @Suppress("UNCHECKED_CAST")
        val animations = assertNotNull((project.categories.single() as Category<Unit1>).animations)
        assertNotNull(animations.newFrame(Unit1("hero"), "hero/idle_0"))
    }

    @Test
    fun `the images of new objects need a field`() {
        assertFailsWith<IllegalArgumentException> {
            kfgProject("Test", dir.path, dir.path, pixelsPerUnit = 1f) {
                category<Thing>("Things", "*.cfg", newFrom = "*") { imagePath { it.image } }
            }
        }
    }

    @Test
    fun `the file of a new object follows from the pattern of the category`() {
        fun fileOf(pattern: String, more: CategoryBuilder<Thing>.() -> Unit = {}): String? {
            val project = kfgProject("Test", dir.path, dir.path, pixelsPerUnit = 1f) {
                category<Thing>("Things", pattern, newFrom = "*") {
                    imagePath(Thing::image)
                    more()
                }
            }
            return assertNotNull(project.categories.single().newObject)("bob", "rock", emptyList())?.file
        }

        assertEquals("thing/bob.cfg", fileOf("thing/*.cfg"))
        assertEquals("things.cfg", fileOf("things.cfg"))
        assertFailsWith<IllegalArgumentException> { fileOf("**.cfg") }
        assertFailsWith<IllegalArgumentException> { fileOf("*.cfg") { objectName { it.image } } }
    }

    private fun thingProject(pixelsPerUnit: Float = 1f, build: CategoryBuilder<Thing>.() -> Unit = {}) =
        kfgProject("Test", dir.path, dir.path, pixelsPerUnit) { category<Thing>("Things", "*.cfg", build = build) }

    @Test
    fun `a group name cannot be used twice`() {
        assertFailsWith<IllegalArgumentException> {
            thingProject {
                group("Main") { +Thing::image }
                group("Main") { +Thing::body }
            }
        }
    }

    @Test
    fun `a project needs a category`() {
        assertFailsWith<IllegalArgumentException> { kfgProject("Test", dir.path, dir.path, pixelsPerUnit = 1f) {} }
    }

    @Test
    fun `the pixels per unit must be positive`() {
        listOf(0f, -1f, Float.NaN).forEach { pixels ->
            assertFailsWith<IllegalArgumentException>("$pixels") { thingProject(pixels) }
        }
    }

    @Test
    fun `the badge must be a shape of the category`() {
        val body = shape("Body", Color.Red) { rect(Thing::body) }

        assertFailsWith<IllegalArgumentException> { thingProject { badgeRole = body } }
        val category = thingProject {
            shapes(body)
            badgeRole = body
        }.categories.single()
        assertEquals(body, category.badgeRole)
    }
}
