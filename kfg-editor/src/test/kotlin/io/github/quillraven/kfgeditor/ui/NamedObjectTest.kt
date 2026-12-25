package io.github.quillraven.kfgeditor.ui

import io.github.quillraven.kfgeditor.config.load
import io.github.quillraven.kfgeditor.project.kfgProject
import kotlinx.serialization.Serializable
import kotlin.io.path.createTempDirectory
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

@Serializable
private data class Pickup(val name: String, val image: String)

class NamedObjectTest {
    private val dir = createTempDirectory("kfg-names").toFile()
    private val file = dir.resolve("pickups.cfg")

    @AfterTest
    fun cleanUp() {
        dir.deleteRecursively()
    }

    private fun project(content: String) = kfgProject("Test", dir.path, dir.path, pixelsPerUnit = 1f) {
        category<Pickup>("Pickups", "pickups.cfg") {
            stillImage(Pickup::image)
            objectName(Pickup::name)
            newObject("pickups.cfg", images = "*")
        }
    }.also {
        dir.resolve("gem.png").createNewFile()
        file.writeText(content)
    }

    @Test
    fun `objects with typed names can share an image but not a name`() {
        val project = project("""[{ "name": "gem", "image": "gem" }]""")
        val state = EditorState(project, project.load())
        val category = project.categories.single()

        assertEquals(listOf("gem"), state.editing.newObjectSprites(category))
        assertNotNull(state.editing.createObject(category, "gem", "gem"))
        assertNull(state.editing.createObject(category, "big-gem", "gem"))

        assertEquals(listOf("gem", "big-gem"), state.loaded.objects.map { it.name })
        val properties = state.selected?.propertyGroups.orEmpty().flatMap { it.properties }
        assertEquals(listOf("image"), properties.map { it.name })
    }

    @Test
    fun `a name that a file has twice is a problem`() {
        val loaded = project("""[{ "name": "gem", "image": "gem" }, { "name": "gem", "image": "gem" }]""").load()

        assertEquals(listOf("Pickups: several objects are called gem"), loaded.problems)
    }
}
