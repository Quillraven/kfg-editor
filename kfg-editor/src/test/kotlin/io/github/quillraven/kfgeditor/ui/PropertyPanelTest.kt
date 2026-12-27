package io.github.quillraven.kfgeditor.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.ui.test.DesktopComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import io.github.quillraven.kfgeditor.config.load
import io.github.quillraven.kfgeditor.project.kfgProject
import kotlinx.serialization.Serializable
import java.io.File
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

@Serializable
private data class Loot(
    val item: String,
    val tags: List<String>,
    val prices: Map<String, Int>,
    val note: String?,
    val count: Int = 7,
)

@Serializable
private sealed interface Effect

@Serializable
private data class ChestCfg(
    val image: String,
    val loot: List<Loot> = emptyList(),
    val keys: List<String> = emptyList(),
    val effects: List<Effect> = emptyList(),
    val weight: Double = 0.0,
)

@OptIn(ExperimentalTestApi::class)
class PropertyPanelTest {
    private val dir: File = Files.createTempDirectory("kfg-editor").toFile()

    @AfterTest
    fun cleanUp() {
        dir.deleteRecursively()
    }

    private fun panelTest(test: DesktopComposeUiTest.(EditorState, chest: () -> ChestCfg) -> Unit) =
        runDesktopComposeUiTest(width = 400, height = 900) {
            dir.resolve("chest.cfg").writeText("""{ "image": "chest" }""")
            val project = kfgProject("Test", dir.path, dir.path, pixelsPerUnit = 1f) {
                category<ChestCfg>("Chests", "*.cfg") {
                    imagePath(ChestCfg::image)
                    options(ChestCfg::keys, listOf("gold", "iron"))
                    group("Content") {
                        +ChestCfg::loot
                        +ChestCfg::keys
                        +ChestCfg::effects
                        +ChestCfg::weight
                    }
                }
            }
            val state = EditorState(project, project.load())
            val chest = assertNotNull(state.selected)
            setContent { EditorTheme(isDark = true) { Column { PropertyPanel(state, chest) } } }
            test(state) { chest.content.value as ChestCfg }
        }

    @Test
    fun `a list item gets a value for each field without a default`() = panelTest { state, chest ->
        onNodeWithText("Add to Loot").performClick()

        assertNull(state.editing.error)
        assertEquals(listOf(Loot("", emptyList(), emptyMap(), note = null, count = 7)), chest().loot)
    }

    @Test
    fun `a new text of a list is the first option`() = panelTest { _, chest ->
        onNodeWithText("Add to Keys").performClick()

        assertEquals(listOf("gold"), chest().keys)
    }

    @Test
    fun `an item that the editor cannot create is reported`() = panelTest { state, chest ->
        onNodeWithText("Add to Effects").performClick()

        assertNotNull(state.editing.error)
        assertEquals(emptyList(), chest().effects)
    }

    @Test
    fun `a double keeps all its digits`() = panelTest { _, chest ->
        onNodeWithContentDescription("Weight").performClick()
        onNodeWithContentDescription("Weight").performTextReplacement("3.14159265358979")

        waitForIdle()
        assertEquals(3.14159265358979, chest().weight)
    }
}
