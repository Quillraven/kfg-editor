package io.github.quillraven.kfgeditor.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.WindowPlacement
import io.github.quillraven.kfgeditor.project.Category
import java.util.prefs.Preferences
import kotlin.enums.enumEntries

/**
 * What the stage draws behind a sprite: the [color], in a checkerboard with [secondColor] if they differ. The pixel
 * grid has the color [grid].
 */
internal enum class StageBackground(val color: Color, val grid: Color, val secondColor: Color = color) {
    DARK(Color(0xff1e1b20), grid = Color(0xff29252c)),
    GRAY(Color(0xff808080), grid = Color(0xff8e8e8e)),
    LIGHT(Color(0xfff5f5f5), grid = Color(0xffe2e2e2)),
    CHECKERBOARD(Color.White, grid = Color(0x1f000000), secondColor = Color(0xffd9d9d9)),
}

/** The value stored under the [key], or [default] if there is none with that name. */
private inline fun <reified E : Enum<E>> Preferences.getEnum(key: String, default: E): E {
    val name = get(key, null)
    return enumEntries<E>().firstOrNull { it.name == name } ?: default
}

/**
 * The look of the editor, which is kept between two starts: in [global] what applies to every project, in [project]
 * what only applies to the current one.
 */
internal class EditorSettings(private val global: Preferences, private val project: Preferences) {
    var isDarkTheme by mutableStateOf(global.getBoolean(DARK_THEME, true))
        private set
    var hasPixelGrid by mutableStateOf(project.getBoolean(PIXEL_GRID, true))
        private set
    var stageBackground by mutableStateOf(global.getEnum(STAGE_BACKGROUND, StageBackground.DARK))
        private set
    private val gridViews = mutableStateMapOf<String, Boolean>()

    /** Whether the [category] is listed as a grid, which is its own default until the user chooses. */
    fun isGrid(category: Category<*>): Boolean =
        gridViews[category.name] ?: project.getBoolean(GRID_VIEW + category.name, category.isGrid)

    fun toggleGrid(category: Category<*>) {
        val isGrid = !isGrid(category)
        gridViews[category.name] = isGrid
        project.putBoolean(GRID_VIEW + category.name, isGrid)
    }

    /** How the window was shown the last time, or [default] at the first start. */
    fun windowPlacement(default: WindowPlacement): WindowPlacement = global.getEnum(WINDOW_PLACEMENT, default)

    /** The size that the window had the last time that it was floating, or [default] if it never was. */
    fun windowSize(default: DpSize): DpSize = DpSize(
        global.getFloat(WINDOW_WIDTH, default.width.value).dp,
        global.getFloat(WINDOW_HEIGHT, default.height.value).dp,
    )

    fun saveWindow(placement: WindowPlacement, size: DpSize) {
        global.put(WINDOW_PLACEMENT, placement.name)
        // a maximized or fullscreen window has the size of the screen, which must not replace the floating one
        if (placement != WindowPlacement.Floating) return

        global.putFloat(WINDOW_WIDTH, size.width.value)
        global.putFloat(WINDOW_HEIGHT, size.height.value)
    }

    fun toggleTheme() {
        isDarkTheme = !isDarkTheme
        global.putBoolean(DARK_THEME, isDarkTheme)
    }

    fun togglePixelGrid() {
        hasPixelGrid = !hasPixelGrid
        project.putBoolean(PIXEL_GRID, hasPixelGrid)
    }

    fun showBackground(background: StageBackground) {
        stageBackground = background
        global.put(STAGE_BACKGROUND, background.name)
    }

    private companion object {
        const val GRID_VIEW = "gridView."
        const val DARK_THEME = "darkTheme"
        const val PIXEL_GRID = "pixelGrid"
        const val STAGE_BACKGROUND = "stageBackground"
        const val WINDOW_PLACEMENT = "windowPlacement"
        const val WINDOW_WIDTH = "windowWidth"
        const val WINDOW_HEIGHT = "windowHeight"
    }
}
