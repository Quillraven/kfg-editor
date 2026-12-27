package io.github.quillraven.kfgeditor.ui

import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import io.github.quillraven.kfgeditor.config.load
import io.github.quillraven.kfgeditor.project.kfgProject
import kotlinx.serialization.Serializable
import java.io.File
import java.nio.file.Files
import java.util.UUID
import java.util.prefs.Preferences
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@Serializable
private data class ThingCfg(val image: String)

@OptIn(ExperimentalTestApi::class)
class ObjectListTabsTest {
    private val dir: File = Files.createTempDirectory("kfg-editor").toFile()
    private val node = Preferences.userRoot().node("kfgeditor-test-${UUID.randomUUID()}")
    private var width by mutableStateOf(280.dp)
    private var scale by mutableStateOf(1f)

    @AfterTest
    fun cleanUp() {
        dir.deleteRecursively()
        node.removeNode()
    }

    /** Checks the number of tab rows for [categories] with 22 objects each in a list of each of the [widths]. */
    private fun assertRows(categories: List<String>, vararg widths: Pair<Int, Int>) =
        runDesktopComposeUiTest(width = 1400, height = 600) {
            categories.indices.forEach { index ->
                repeat(22) { dir.resolve("$index-$it.cfg").writeText("""{ "image": "a" }""") }
            }
            val project = kfgProject("Test", dir.path, dir.path, pixelsPerUnit = 1f) {
                categories.forEachIndexed { index, name ->
                    category<ThingCfg>(name, "$index-*.cfg") { imagePath(ThingCfg::image) }
                }
            }
            val state = EditorState(project, project.load())
            val settings = EditorSettings(global = node, project = node.node("test"))
            setContent {
                CompositionLocalProvider(
                    LocalSprites provides Sprites(project.spriteFiles),
                    LocalDensity provides Density(scale),
                ) {
                    EditorTheme(isDark = true) { ObjectList(state, settings, Modifier.width(width).fillMaxHeight()) }
                }
            }

            listOf(1f, 1.5f, 2f).forEach { newScale ->
                widths.forEach { [size, rows] ->
                    scale = newScale
                    width = size.dp
                    waitForIdle()

                    val case = "at $size with scale $newScale"
                    val tabs = onAllNodes(isSelectable(), useUnmergedTree = true).fetchSemanticsNodes()
                    assertEquals(categories, tabs.map { it.texts().first().text() }, case)
                    assertEquals(rows, tabs.distinctBy { it.boundsInRoot.top }.size, case)
                    assertTrue(tabs.all { it.boundsInRoot.right <= size * newScale }, case)
                    tabs.flatMap { it.texts() }.forEach {
                        assertTrue(it.lineCount == 1 && !it.isLineEllipsized(0), "'${it.text()}' is cut off $case")
                    }
                }
            }
        }

    private fun TextLayoutResult.text() = layoutInput.text.text

    private fun SemanticsNode.texts(): List<TextLayoutResult> = children.flatMap { child ->
        val results = mutableListOf<TextLayoutResult>()
        val _ = child.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(results)
        results + child.texts()
    }

    @Test
    fun `tabs that do not fit into one row wrap and return when the list is wider`() = assertRows(
        listOf("Characters", "Props", "Effects", "Projectiles"),
        280 to 2,
        260 to 2,
        600 to 1,
        260 to 2,
    )

    @Test
    fun `a long name does not keep the other tabs from sharing a row`() =
        assertRows(listOf("Trees and bushes", "Player characters", "Items"), 260 to 2)

    @Test
    fun `short tabs share one row`() = assertRows(listOf("Slimes", "Props"), 260 to 1)
}
