package io.github.quillraven.kfgeditor.config

import io.github.quillraven.kfgeditor.project.CategoryBuilder
import io.github.quillraven.kfgeditor.project.kfgProject
import io.github.quillraven.kfgeditor.ui.toText
import kotlinx.serialization.Serializable
import java.io.File
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

@Serializable
private enum class Trait { POWER, WIT }

@Serializable
private data class Drop(val item: Trait, val chance: Float)

@Serializable
private data class MonsterCfg(
    val image: String,
    val traits: Map<Trait, Float> = emptyMap(),
    val isBoss: Boolean = false,
    val lives: Int = 3,
    val title: String? = null,
    val drops: List<Drop> = emptyList(),
    val secret: Int = 0,
)

class PropertiesTest {
    private val dir: File = Files.createTempDirectory("object-editor").toFile()

    @AfterTest
    fun cleanUp() {
        dir.deleteRecursively()
    }

    private fun groupsOf(json: String, define: CategoryBuilder<MonsterCfg>.() -> Unit): Map<String, List<String>> {
        dir.resolve("monster.cfg").writeText(json)
        val project = kfgProject("Test", dir.path, dir.path, pixelsPerUnit = 1f) {
            category<MonsterCfg>("Monsters", "*.cfg") {
                stillImage { it.image }
                define()
            }
        }
        return project.load().objects.single().propertyGroups.associate { group ->
            group.name to group.properties.map { (name, type, value, isSet) ->
                "$name=${value.toText(type)}" + if (isSet) "" else " (default)"
            }
        }
    }

    private val json = """{ "image": "m", "traits": { "WIT": 2.5 }, "drops": [{ "item": "POWER", "chance": 1 }] }"""

    @Test
    fun `properties are in the order of their group and the rest is in the other group`() {
        val groups = groupsOf(json) {
            group("Main") {
                +MonsterCfg::isBoss
                keys(MonsterCfg::traits, Trait.WIT, Trait.POWER)
            }
            hide(MonsterCfg::image, MonsterCfg::secret)
        }

        assertEquals(listOf("isBoss=No (default)", "WIT=2.5", "POWER=– (default)"), groups["Main"])
        val others = listOf("lives=3 (default)", "title=– (default)", "drops=Item Power, Chance 1")
        assertEquals(others, groups["Other"])
    }

    @Test
    fun `hidden fields and map keys are not shown`() {
        val groups = groupsOf(json) {
            group("Main") { +MonsterCfg::lives }
            hide(MonsterCfg::image)
            hide(MonsterCfg::traits, listOf(Trait.WIT))
        }

        assertEquals(listOf("lives=3 (default)"), groups["Main"])
        val others = listOf("POWER=– (default)", "isBoss=No (default)", "title=– (default)")
        assertEquals(others + listOf("drops=Item Power, Chance 1", "secret=0 (default)"), groups["Other"])
    }

    @Test
    fun `a text field with options offers only these`() {
        dir.resolve("monster.cfg").writeText(json)
        val project = kfgProject("Test", dir.path, dir.path, pixelsPerUnit = 1f) {
            category<MonsterCfg>("Monsters", "*.cfg") {
                stillImage(MonsterCfg::image)
                options(MonsterCfg::title, listOf("King", "Queen"))
            }
        }

        val properties = project.load().objects.single().propertyGroups.flatMap { it.properties }
        assertEquals(listOf("King", "Queen"), properties.single { it.name == "title" }.options)
        assertEquals(null, properties.single { it.name == "image" }.options)
    }

    @Test
    fun `a property cannot be in two groups`() {
        assertFailsWith<IllegalArgumentException> {
            groupsOf(json) {
                group("A") { +MonsterCfg::traits }
                group("B") { keys(MonsterCfg::traits, Trait.WIT) }
            }
        }
    }
}
