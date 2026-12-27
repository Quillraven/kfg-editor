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

@Serializable
private data class ChestCfg(val image: String, val worth: Int, val best: Drop, val drops: List<Drop>)

@Serializable
private data class StepCfg(val image: String, val time: Float)

@Serializable
private data class StepsCfg(val lives: Int, val steps: Map<Trait, List<StepCfg>>)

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
                imagePath { it.image }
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
                imagePath(MonsterCfg::image)
                options(MonsterCfg::title, listOf("King", "Queen"))
            }
        }

        val properties = project.load().objects.single().propertyGroups.flatMap { it.properties }
        assertEquals(listOf("King", "Queen"), properties.single { it.name == "title" }.options)
        assertEquals(null, properties.single { it.name == "image" }.options)
    }

    private fun loadDerived(define: CategoryBuilder<MonsterCfg>.() -> Unit): LoadedProject {
        dir.resolve("monster.cfg").writeText("""{ "image": "m", "lives": 4 }""")
        return kfgProject("Test", dir.path, dir.path, pixelsPerUnit = 1f) {
            category<MonsterCfg>("Monsters", "*.cfg") {
                imagePath(MonsterCfg::image)
                define()
            }
        }.load()
    }

    @Test
    fun `derived values build on each other, are current without an edit and are written on save`() {
        val loaded = loadDerived {
            derive(MonsterCfg::secret, hide = true) { value, _ -> value.lives * 50 }
            derive(MonsterCfg::title) { value, _ -> "Worth ${value.secret}" }
            check { value, problems -> if (value.secret == 200) problems += "checked" }
        }
        val obj = loaded.objects.single()
        val properties = obj.propertyGroups.flatMap { it.properties }

        assertEquals(listOf("title"), properties.filter { it.isDerived }.map { it.name })
        assertEquals(false, properties.any { it.name == "secret" })
        val derived = obj.category.derivedJson(obj.content, size = null)
        assertEquals("\"Worth 200\"", derived?.get("title").toString())
        assertEquals(listOf("checked"), obj.category.problemsOf(obj.content, hasSprite = { true }, canRead = { true }, size = null))
        assertEquals(false, obj.isChanged)

        loaded.save()
        assertEquals(true, "Worth 200" in dir.resolve("monster.cfg").readText())
    }

    @Test
    fun `required values come before the missing images, which are one problem`() {
        val project = kfgProject("Test", dir.path, dir.path, pixelsPerUnit = 1f) {
            category<StepsCfg>("Heroes", "*.cfg") {
                animations(StepsCfg::steps) {
                    image { it.image }
                    duration(StepCfg::time)
                }
            }
        }
        dir.resolve("hero.cfg").writeText(
            """{ "steps": { "WIT": [{ "image": "a", "time": 1 }, { "image": "b", "time": 1 }] } }""",
        )
        val obj = project.load().objects.single()

        val problems = obj.category.problemsOf(obj.content, hasSprite = { false }, canRead = { false }, size = null)
        assertEquals(listOf("'lives' is required", "2 images are missing, e.g. a.png"), problems)
    }

    @Test
    fun `a value that cannot be derived is a problem`() {
        val obj = loadDerived {
            derive(MonsterCfg::secret) { _, _ -> throw IllegalArgumentException("no secret") }
        }.objects.single()

        assertEquals(null, obj.category.derivedJson(obj.content, size = null))
        assertEquals(listOf("no secret"), obj.category.problemsOf(obj.content, hasSprite = { true }, canRead = { true }, size = null))
    }

    @Test
    fun `a check can report several problems`() {
        val obj = loadDerived {
            derive(MonsterCfg::drops) { _, _ -> listOf(Drop(Trait.POWER, 2f), Drop(Trait.WIT, 1f), Drop(Trait.WIT, 3f)) }
            check { value, problems ->
                value.drops.filter { it.chance > 1f }.forEach { problems += "${it.item} has chance ${it.chance}" }
            }
        }.objects.single()

        val problems = obj.category.problemsOf(obj.content, hasSprite = { true }, canRead = { true }, size = null)
        assertEquals(listOf("POWER has chance 2.0", "WIT has chance 3.0"), problems)
    }

    @Test
    fun `derived fields without a default value are written, also if they are equal to their placeholder`() {
        dir.resolve("chest.cfg").writeText("""{ "image": "c" }""")
        val loaded = kfgProject("Test", dir.path, dir.path, pixelsPerUnit = 1f) {
            category<ChestCfg>("Chests", "*.cfg", newFrom = "*") {
                imagePath(ChestCfg::image)
                derive(ChestCfg::worth) { _, _ -> 1 }
                derive(ChestCfg::best) { _, _ -> Drop(Trait.WIT, 0.5f) }
                derive(ChestCfg::drops, hide = true) { chest, _ -> listOf(chest.best) }
            }
        }.load()
        assertEquals(emptyList(), loaded.problems)
        assertEquals(false, loaded.objects.single().isChanged)

        loaded.save()

        val best = """{"item":"WIT","chance":0.5}"""
        val text = dir.resolve("chest.cfg").readText().filterNot(Char::isWhitespace)
        assertEquals("""{"image":"c","worth":1,"best":$best,"drops":[$best]}""", text)
    }

    @Test
    fun `a derived value needs the type of its field`() {
        assertFailsWith<IllegalArgumentException> { loadDerived { derive(MonsterCfg::lives) { _, _ -> null } } }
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
