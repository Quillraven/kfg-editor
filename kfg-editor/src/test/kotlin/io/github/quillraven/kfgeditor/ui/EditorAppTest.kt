package io.github.quillraven.kfgeditor.ui

import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.test.DesktopComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.MouseButton
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isPopup
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.rightClick
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.round
import androidx.compose.ui.unit.toOffset
import io.github.quillraven.kfgeditor.config.Bounds
import io.github.quillraven.kfgeditor.config.load
import io.github.quillraven.kfgeditor.config.shape
import io.github.quillraven.kfgeditor.project.KfgProject
import io.github.quillraven.kfgeditor.project.kfgProject
import java.awt.image.BufferedImage
import java.io.File
import java.nio.file.Files
import java.util.Locale
import java.util.UUID
import java.util.prefs.Preferences
import javax.imageio.ImageIO
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.serialization.Serializable

@Serializable
private data class Box2(val x: Float, val y: Float, val width: Float, val height: Float)

@Serializable
private data class Still(val image: String, val time: Float)

@Serializable
private enum class Move { IDLE }

@Serializable
private enum class Face { UP, DOWN }

@Serializable
private data class SlimeCfg(
    val box: Box2,
    val level: Int,
    val clips: Map<Move, Map<Face, List<Still>>>,
    val worth: Int,
)

@Serializable
private data class ItemCfg(val image: String)

@Serializable
private data class GemCfg(val image: String, val life: Int, val isRare: Boolean, val price: Int)

@OptIn(ExperimentalTestApi::class)
class EditorAppTest {
    private val dir: File = Files.createTempDirectory("kfg-editor").toFile()
    private val node = Preferences.userRoot().node("kfgeditor-test-${UUID.randomUUID()}")

    @BeforeTest
    fun writeGame() {
        val image = BufferedImage(8, 8, BufferedImage.TYPE_INT_ARGB)
        repeat(8) { x ->
            repeat(8) { y -> image.setRGB(x, y, if (x < 4) 0xffff0000.toInt() else 0xff0000ff.toInt()) }
        }
        ImageIO.write(image, "png", dir.resolve("slime.png"))
        dir.resolve("slime.cfg").writeText(
            """{
                "box": { "x": 0, "y": 0, "width": 8, "height": 8 },
                "level": 7,
                "clips": { "IDLE": { "DOWN": [{ "image": "slime", "time": 0.1 }, { "image": "slime", "time": 0.2 }] } }
            }""",
        )
        listOf("item", "tool").forEach { kind ->
            repeat(40) { index ->
                val name = "$kind-%02d".format(Locale.ROOT, index)
                dir.resolve("$name.cfg").writeText("""{ "image": "slime" }""")
            }
        }
    }

    @AfterTest
    fun cleanUp() {
        dir.deleteRecursively()
        node.removeNode()
    }

    private fun game(): KfgProject = kfgProject("Test", dir.path, dir.path, pixelsPerUnit = 1f) {
        val box = shape("Box", color = Color.Green) { rect(SlimeCfg::box) }
        category<SlimeCfg>("Slimes", "slime.cfg") {
            shapes(box)
            group("General") {
                +SlimeCfg::level
                +SlimeCfg::worth
            }
            derive(SlimeCfg::worth) { slime, _ -> slime.level * 50 }
            animations(SlimeCfg::clips) {
                image { it.image }
                duration(Still::time)
            }
        }
        category<ItemCfg>("Items", "item-*.cfg") {
            imagePath { it.image }
        }
        category<ItemCfg>("Tools", "tool-*.cfg") {
            imagePath { it.image }
        }
        category<GemCfg>("Gems", "*.new", newFrom = "*") {
            imagePath(GemCfg::image)
            derive(GemCfg::price) { gem, _ -> gem.life * 10 }
        }
    }

    private fun editorTest(
        isPlaying: Boolean = false,
        quit: () -> Unit = {},
        test: DesktopComposeUiTest.(EditorState) -> Unit,
    ) =
        runDesktopComposeUiTest(width = 1400, height = 900) {
            val project = game()
            val state = EditorState(project, project.load())
            if (!isPlaying) state.togglePlaying()
            val settings = EditorSettings(global = node, project = node.node("test"))
            val sprites = Sprites(project.spriteFiles)
            val focus = FocusRequester()
            mainClock.autoAdvance = !isPlaying
            setContent {
                Box(Modifier.fillMaxSize().onPreviewKeyEvent(state::handleShortcut).focusRequester(focus).focusable()) {
                    EditorApp(state, settings, sprites, toggleFullscreen = {}, quit)
                }
            }
            runOnUiThread { focus.requestFocus() }
            test(state)
        }

    private fun DesktopComposeUiTest.stage() = onNodeWithTag(STAGE_TAG)

    private fun DesktopComposeUiTest.press(key: Key) = onRoot().performKeyInput { pressKey(key) }

    private fun DesktopComposeUiTest.search(text: String) {
        onNodeWithTag(SEARCH_TAG).performClick()
        onNodeWithTag(SEARCH_TAG).performTextInput(text)
    }

    private fun DesktopComposeUiTest.tab(name: String) = onNode(hasText(name) and isSelectable())

    @Test
    fun `a project without problems starts without a dialog`() = editorTest { state ->
        assertNull(state.dialog)
    }

    @Test
    fun `problems are listed at the start and Continue opens the editor`() {
        dir.resolve("item-00.cfg").writeText("""{ "image": "gone" }""")
        editorTest { state ->
            onNodeWithText("item-00.cfg, item-00: The image gone.png is missing").assertIsDisplayed()

            onNodeWithText("Continue").performClick()

            assertNull(state.dialog)
        }
    }

    @Test
    fun `broken images are listed at the start and do not stop the editor`() {
        val image = dir.resolve("slime.png").readBytes()
        dir.resolve("empty.png").writeBytes(ByteArray(0))
        dir.resolve("header.png").writeBytes(image.copyOf(20))
        dir.resolve("half.png").writeBytes(image.copyOf(image.size / 2))
        val images = listOf("empty", "header", "half")
        images.forEachIndexed { index, name ->
            dir.resolve("item-0$index.cfg").writeText("""{ "image": "$name" }""")
        }
        editorTest { state ->
            images.forEachIndexed { index, name ->
                onNodeWithText("item-0$index.cfg, item-0$index: The image $name.png is unreadable").assertIsDisplayed()
            }
            onNodeWithText("Continue").performClick()

            images.forEachIndexed { index, name ->
                state.open(state.loaded.objects.first { it.name == "item-0$index" })
                onNodeWithText("The sprite $name.png is unreadable").assertIsDisplayed()
            }
        }
    }

    @Test
    fun `Quit in the problem dialog ends the editor`() {
        dir.resolve("item-00.cfg").writeText("""{ "image": "gone" }""")
        var hasQuit = false
        editorTest(quit = { hasQuit = true }) {
            onNodeWithText("Quit").performClick()

            assertTrue(hasQuit)
        }
    }

    @Test
    fun `the first object is shown with its animation, shapes and properties`() = editorTest {
        onNodeWithText("Slimes / slime").assertIsDisplayed()
        onNodeWithText("Frame 1 of 2").assertIsDisplayed()
        onNodeWithText("300 ms in total").assertIsDisplayed()
        onNodeWithText("Whole object").assertIsDisplayed()
        onNodeWithText("Level *").assertIsDisplayed()
        onNodeWithText("7").assertIsDisplayed()
    }

    @Test
    fun `the animation shows every frame for its length until it is paused`() = editorTest(isPlaying = true) { state ->
        fun assertFrameAt(millis: Long, frame: Int) {
            mainClock.advanceTimeBy(millis - mainClock.currentTime)
            onNodeWithText("Frame $frame of 2").assertExists()
        }
        assertFrameAt(millis = 64, frame = 1)
        assertFrameAt(millis = 176, frame = 2)
        assertFrameAt(millis = 272, frame = 2)
        assertFrameAt(millis = 384, frame = 1)

        onNodeWithContentDescription("Pause").performClick()
        val pausedAt = state.frameIdx
        mainClock.advanceTimeBy(1000)

        assertFalse(state.isPlaying)
        assertEquals(pausedAt, state.frameIdx)
    }

    @Test
    fun `the shortcuts play, step through the frames and end the selection`() = editorTest { state ->
        press(Key.DirectionRight)
        assertEquals(1, state.frameIdx)
        press(Key.DirectionLeft)
        assertEquals(0, state.frameIdx)

        state.selection.select(state.shapes.single())
        press(Key.Escape)
        assertNull(state.selection.single)

        mainClock.autoAdvance = false
        press(Key.Spacebar)
        assertTrue(state.isPlaying)
    }

    @Test
    fun `the keys belong to the search until a click outside of it`() = editorTest { state ->
        search("sli")
        press(Key.Spacebar)
        assertFalse(state.isPlaying)

        stage().performMouseInput { click(Offset(5f, 5f)) }
        assertFalse(state.isTyping)
    }

    @Test
    fun `a click on a shape selects it and one next to it ends the selection`() = editorTest { state ->
        stage().performMouseInput { click(center) }
        assertEquals("Box", state.selection.single?.role?.name)
        onNodeWithText("Width").assertIsDisplayed()

        mainClock.advanceTimeBy(1000)
        stage().performMouseInput { click(Offset(5f, 5f)) }
        assertNull(state.selection.single)
    }

    @Test
    fun `the wheel zooms, the middle button drags the view and Reset fits it again`() = editorTest { state ->
        stage().performMouseInput {
            moveTo(center)
            scroll(-1f)
        }
        assertNotNull(state.view.zoom)
        // zooming at the center of a stage with an odd size moves the view by a fraction of a pixel
        val zoomedPan = state.view.pan

        stage().performMouseInput {
            press(MouseButton.Tertiary)
            moveBy(Offset(40f, 20f))
            release(MouseButton.Tertiary)
        }
        assertEquals(Offset(40f, 20f), (state.view.pan - zoomedPan).round().toOffset())

        onNodeWithText("Reset").performClick()
        assertFalse(state.view.isChanged)
    }

    @Test
    fun `the sprite is drawn with sharp pixels in the center of the stage`() = editorTest { state ->
        state.selection.toggleRole(state.shapes.single().role)
        waitForIdle()

        val pixels = stage().captureToImage().toPixelMap()
        val [x, y] = pixels.width / 2 to pixels.height / 2

        assertEquals(Color.Red, pixels[x - 2, y + 2])
        assertEquals(Color.Blue, pixels[x + 2, y + 2])
    }

    @Test
    fun `the toggles and the direction buttons show their state`() = editorTest { state ->
        val boxToggle = onNode(hasText("Box") and isToggleable())
        boxToggle.assertIsOn().performClick().assertIsOff()
        assertEquals(emptyList(), state.selection.visible)

        onNode(hasText("Onion skin") and isToggleable()).assertIsOff().performClick().assertIsOn()
        onNode(hasText("Pixel grid") and isToggleable()).assertIsOn().performClick().assertIsOff()
        onNodeWithText("Down").assertIsSelected()
        onNodeWithText("Up").assertIsNotEnabled()
    }

    private fun DesktopComposeUiTest.menuItem(menu: String, item: String): SemanticsNodeInteraction {
        onNodeWithText(menu).performClick()
        return onNode(hasText(item) and hasClickAction() and hasAnyAncestor(isPopup()))
    }

    @Test
    fun `the Edit menu is disabled without a selection`() = editorTest {
        menuItem("Edit", "Copy shapes").assertIsNotEnabled()
        onNodeWithText("Paste shapes").assertIsNotEnabled()
        onNodeWithText("Delete shapes").assertIsNotEnabled()
    }

    @Test
    fun `the Edit menu copies, pastes and undoes`() = editorTest { state ->
        fun bounds() = state.shapes.single().bounds
        val copied = bounds()

        state.selection.select(state.shapes.single())
        menuItem("Edit", "Copy shapes").performClick()
        state.editing.setShape(state.shapes.single(), Bounds(1f, 1f, 2f, 2f))
        menuItem("Edit", "Paste shapes").performClick()
        assertEquals(copied, bounds())

        menuItem("Edit", "Undo").performClick()
        assertEquals(Bounds(1f, 1f, 2f, 2f), bounds())
    }

    @Test
    fun `the View menu shows and changes the options`() = editorTest { state ->
        menuItem("View", "Onion skin").assertIsOff().performClick()
        assertTrue(state.isOnionSkin)
        menuItem("View", "Onion skin").assertIsOn().performClick()
        assertFalse(state.isOnionSkin)

        menuItem("View", "Zoom in").performClick()
        assertNotNull(state.view.zoom)
    }

    @Test
    fun `Quit in the File menu asks first if there are unsaved changes`() {
        var quits = 0
        editorTest(quit = { quits++ }) { state ->
            menuItem("File", "Quit").performClick()
            assertEquals(1, quits)

            state.editing.setShape(state.shapes.single(), Bounds(1f, 1f, 2f, 2f))
            menuItem("File", "Quit").performClick()
            assertEquals(1, quits)
            assertTrue(state.isClosing)
        }
    }

    @Test
    fun `no shortcut works while the editor asks about unsaved changes`() = editorTest { state ->
        state.selection.select(state.shapes.single())
        state.isClosing = true

        press(Key.Delete)
        press(Key.DirectionRight)

        assertEquals(1, state.shapes.size)
        assertEquals(0, state.frameIdx)
    }

    @Test
    fun `the Help menu lists the shortcuts`() = editorTest { state ->
        menuItem("Help", "Keyboard shortcuts").performClick()
        onNodeWithText("Escape").assertIsDisplayed()
        onNodeWithText("Close").performClick()
        assertNull(state.dialog)
    }

    @Test
    fun `the search finds objects of every tab and a click opens one`() = editorTest { state ->
        search("item-07")
        onNode(hasText("item-07") and !hasTestTag(SEARCH_TAG)).performClick()
        assertEquals("item-07", state.selected?.name)
        onNodeWithText("Items / item-07").assertIsDisplayed()

        onNodeWithTag(SEARCH_TAG).performTextInput("zzz")
        onNodeWithText("No object matches the search.").assertIsDisplayed()
    }

    @Test
    fun `a tab starts at the top of its list`() = editorTest {
        tab("Items").performClick()
        onNode(hasScrollToIndexAction()).performScrollToIndex(39)
        onNodeWithText("item-00").assertDoesNotExist()

        tab("Tools").performClick()

        onNodeWithText("tool-00").assertIsDisplayed()
    }

    @Test
    fun `the list can be shown as a grid, which is kept`() = editorTest {
        onNodeWithContentDescription("Grid view").performClick()

        onNodeWithContentDescription("List view").assertExists()
        assertTrue(node.node("test").getBoolean("gridView.Slimes", false))
    }

    @Test
    fun `dragging a shape moves it by whole pixels and is undone at once`() = editorTest { state ->
        fun bounds() = state.shapes.single().bounds
        val scale = state.view.scale(IntSize(8, 8))

        stage().performMouseInput {
            moveTo(center)
            press()
            moveBy(Offset(scale.toFloat(), 0f))
            moveBy(Offset(scale.toFloat(), 0f))
            release()
        }
        assertEquals(Bounds(2f, 0f, 8f, 8f), bounds())

        onNodeWithText("Undo").performClick()
        assertEquals(Bounds(0f, 0f, 8f, 8f), bounds())
        assertFalse(state.editing.history.canUndo)
        onNodeWithText("Redo").performClick()
        assertEquals(Bounds(2f, 0f, 8f, 8f), bounds())
    }

    @Test
    fun `typing in a property field changes the object, which saving writes`() = editorTest { state ->
        onNodeWithContentDescription("Level").performTextReplacement("12")
        waitForIdle()
        assertTrue(state.editing.hasChanges)

        onNodeWithText("Save").performClick()

        assertFalse(state.editing.hasChanges)
        assertTrue("\"level\": 12" in dir.resolve("slime.cfg").readText())
    }

    @Test
    fun `a derived value is shown without an edit, follows every edit and is saved`() = editorTest { state ->
        onNodeWithText("350").assertIsDisplayed()
        assertFalse(state.editing.hasChanges)

        onNodeWithContentDescription("Level").performTextReplacement("12")
        onNodeWithText("600").assertIsDisplayed()

        onNodeWithText("Undo").performClick()
        onNodeWithText("350").assertIsDisplayed()

        onNodeWithContentDescription("Level").performTextReplacement("12")
        onNodeWithText("Save").performClick()
        assertTrue("\"worth\": 600" in dir.resolve("slime.cfg").readText())
    }

    @Test
    fun `an emptied required property is marked and prevents saving`() = editorTest { state ->
        onNodeWithContentDescription("Level").performTextReplacement("")
        waitForIdle()

        // the level and the worth that is derived from it
        onAllNodesWithText("Required", useUnmergedTree = true).assertCountEquals(2)
        onNodeWithText("1 required").assertIsDisplayed()
        onNodeWithText("Save").assertIsNotEnabled()
        assertFalse(state.editing.save())
        assertTrue("\"level\": 7" in dir.resolve("slime.cfg").readText())

        onNodeWithText("Undo").performClick()
        onNodeWithContentDescription("Level").assertTextEquals("7")
    }

    @Test
    fun `a new object is saved once its required values are entered`() = editorTest { state ->
        val file = dir.resolve("gem.new")
        assertNull(state.editing.createObject(state.project.categories.last(), "gem", "slime"))
        state.toggleGroup(assertNotNull(state.selected).propertyGroups.single())
        waitForIdle()
        assertEquals("""{"image":"slime"}""", state.selected?.content?.json.toString())
        assertEquals(listOf("'life' is required", "'isRare' is required"), state.objectProblems.map { it.second })

        onNodeWithContentDescription("Life").performTextInput("3")
        waitForIdle()
        onNodeWithText("Save").assertIsNotEnabled()
        onNodeWithContentDescription("Is rare").performClick()
        waitForIdle()
        onNodeWithText("Save").assertIsEnabled().performClick()

        assertEquals(emptyList(), state.objectProblems)
        assertEquals("""{"image":"slime","life":3,"isRare":true,"price":30}""", file.readText().filterNot(Char::isWhitespace))
    }

    @Test
    fun `a file without a required value is loaded and listed as a problem`() {
        dir.resolve("gem.new").writeText("""{ "image": "slime", "isRare": false }""")
        editorTest { state ->
            assertEquals(listOf("'life' is required"), state.objectProblems.map { it.second })
            assertFalse(state.editing.hasChanges)
        }
    }

    @Test
    fun `another frame keeps the button for all frames and typing a length pauses`() = editorTest { state ->
        fun buttonId() = onNodeWithText("Use for all").fetchSemanticsNode().id
        val id = buttonId()
        state.pauseAt(1)
        waitForIdle()
        assertEquals(id, buttonId())

        state.togglePlaying()
        mainClock.autoAdvance = false
        onNodeWithContentDescription("Frame, ms").performClick()
        mainClock.advanceTimeByFrame()
        assertFalse(state.isPlaying)
    }

    @Test
    fun `a number field takes no letters`() = editorTest { state ->
        onNodeWithContentDescription("Level").performTextReplacement("1a")
        waitForIdle()

        onNodeWithContentDescription("Level").assertTextEquals("7")
        assertFalse(state.editing.hasChanges)
    }

    @Test
    fun `selecting a shape does not move the properties`() = editorTest { state ->
        fun propertiesTop() = onNodeWithText("General").fetchSemanticsNode().positionInRoot
        val top = propertiesTop()
        onNodeWithContentDescription("Width").assertIsNotEnabled()

        state.selection.select(state.shapes.single())
        waitForIdle()

        onNodeWithContentDescription("Width").assertIsEnabled()
        assertEquals(top, propertiesTop())
    }

    @Test
    fun `a missing sprite is named on the stage`() {
        dir.resolve("slime.png").delete()

        editorTest { onNodeWithText("The sprite slime.png is missing").assertIsDisplayed() }
    }

    @Test
    fun `the button of the open object deletes it after a confirmation`() = editorTest { state ->
        tab("Items").performClick()
        onNode(hasText("item-00") and hasClickAction()).performClick()
        onNodeWithContentDescription("Delete object").performClick()
        onNodeWithText("Cancel").performClick()
        assertEquals("item-00", state.selected?.name)

        onNodeWithContentDescription("Delete object").performClick()
        onNodeWithText("Delete").performClick()

        assertEquals("item-01", state.selected?.name)
        onNodeWithText("item-00").assertDoesNotExist()
        onNodeWithText("Undo").performClick()
        assertEquals("item-00", state.selected?.name)
    }

    @Test
    fun `a right click offers to delete an object, also in the grid`() = editorTest {
        onNodeWithContentDescription("Grid view").performClick()

        onNode(hasText("slime") and hasClickAction()).performMouseInput { rightClick() }
        onNodeWithText("Delete…").performClick()

        onNodeWithText("Delete slime?").assertIsDisplayed()
    }

    @Test
    fun `a tile of the grid has a button to delete the open object`() = editorTest {
        onNodeWithContentDescription("Grid view").performClick()

        onNodeWithContentDescription("Delete object").performClick()

        onNodeWithText("Delete slime?").assertIsDisplayed()
    }
}
