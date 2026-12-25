package io.github.quillraven.kfgeditor.ui

import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.WindowPlacement
import java.util.UUID
import java.util.prefs.Preferences
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals

class EditorSettingsTest {
    private val node = Preferences.userRoot().node("kfgeditor-test-${UUID.randomUUID()}")
    private val defaultSize = DpSize(800.dp, 600.dp)

    @AfterTest
    fun cleanUp() {
        node.removeNode()
    }

    private fun settings(project: String = "a") = EditorSettings(global = node, project = node.node(project))

    @Test
    fun `the window has the default values at the first start`() {
        assertEquals(WindowPlacement.Maximized, settings().windowPlacement(WindowPlacement.Maximized))
        assertEquals(defaultSize, settings().windowSize(defaultSize))
    }

    @Test
    fun `the window is restored as it was`() {
        val floatingSize = DpSize(1000.dp, 700.dp)
        settings().saveWindow(WindowPlacement.Floating, floatingSize)
        settings().saveWindow(WindowPlacement.Maximized, DpSize(1920.dp, 1080.dp))

        assertEquals(WindowPlacement.Maximized, settings().windowPlacement(WindowPlacement.Floating))
        assertEquals(floatingSize, settings().windowSize(defaultSize))
    }

    @Test
    fun `the pixel grid belongs to a project and the theme to all of them`() {
        settings("a").togglePixelGrid()
        settings("a").toggleTheme()

        assertEquals(false, settings("a").hasPixelGrid)
        assertEquals(true, settings("b").hasPixelGrid)
        assertEquals(false, settings("b").isDarkTheme)
    }

    @Test
    fun `the stage background is restored and an unknown one falls back to the dark one`() {
        settings().showBackground(StageBackground.LIGHT)
        assertEquals(StageBackground.LIGHT, settings().stageBackground)

        node.put("stageBackground", "PURPLE")
        assertEquals(StageBackground.DARK, settings().stageBackground)
    }
}
