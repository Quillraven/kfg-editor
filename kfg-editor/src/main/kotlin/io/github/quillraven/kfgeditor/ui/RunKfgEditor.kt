package io.github.quillraven.kfgeditor.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.size
import androidx.compose.ui.window.FrameWindowScope
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.application
import androidx.compose.ui.window.v2.Window
import androidx.compose.ui.window.v2.WindowBoundsProvider
import androidx.compose.ui.window.v2.WindowSizeProvider
import androidx.compose.ui.window.v2.WindowState
import androidx.compose.ui.window.v2.rememberWindowState
import io.github.quillraven.kfgeditor.config.load
import io.github.quillraven.kfgeditor.project.KfgProject
import kotlinx.coroutines.flow.filterNotNull
import java.awt.Frame
import java.awt.event.WindowAdapter
import java.awt.event.WindowEvent
import java.util.prefs.Preferences

/**
 * Opens the window of the editor for the [project]. Closing it ends the program; with unsaved changes, it first asks
 * whether to save or discard them. If config files or images have problems, a dialog lists them at the start, to
 * continue or quit.
 *
 * The window, the theme and the stage background are the same for every project of the user. The pixel grid and the
 * list views are kept per project title.
 *
 * @param project the description of your game, see [io.github.quillraven.kfgeditor.project.kfgProject]. Its title is
 * part of the title of the window.
 * @param placement how the window is shown at the first start, e.g. maximized or floating. Later starts restore what
 * the user had.
 * @param size the size of the floating window at the first start, e.g. after it is no longer maximized. Later starts
 * restore what the user had.
 * @param icon the name of a custom image in your resources that the window shows as its icon, e.g. `my_icon.png` for
 * `src/main/resources/my_icon.png`. Use a square PNG of at least 128x128 pixels; it is shown as it is. With `null`, the
 * window has the icon of the editor.
 * @throws IllegalArgumentException if [icon] matches no resource or the resource is not an image
 */
@OptIn(ExperimentalComposeUiApi::class) // the v2 window API, as the one of v1 shrinks the window on Linux
public fun runKfgEditor(
    project: KfgProject,
    placement: WindowPlacement = WindowPlacement.Maximized,
    size: DpSize = DpSize(1920.dp, 1080.dp),
    icon: String? = null,
) {
    val state = EditorState(project, project.load())
    val sprites = Sprites(project.spriteFiles)
    val windowIcon = windowIcon(icon)
    val preferences = Preferences.userRoot().node("io/github/quillraven/kfgeditor")
    val projectNode = project.title.replace('/', '_').take(Preferences.MAX_NAME_LENGTH)
    val settings = EditorSettings(global = preferences, project = preferences.node("projects").node(projectNode))

    application {
        val startPlacement = remember { settings.windowPlacement(placement) }
        val window = rememberWindowState(
            initialBoundsProvider = WindowBoundsProvider(
                sizeProvider = WindowSizeProvider.Fixed(settings.windowSize(size)),
            ),
        )
        LaunchedEffect(window) {
            snapshotFlow { if (window.isInitialized) window.placement to window.bounds.size else null }
                .filterNotNull()
                .collect { [placement, size] -> settings.saveWindow(placement, size) }
        }
        var frame by remember { mutableStateOf<Frame?>(null) }
        val exit = { frame?.minimizeAndThen(::exitApplication) ?: exitApplication() }
        Window(
            onCloseRequest = { state.askToQuit(exit) },
            state = window,
            title = "${project.title}: kfg-editor",
            icon = windowIcon,
            onPreviewKeyEvent = { window.handleKey(it) || state.handleShortcut(it) },
        ) {
            SideEffect { frame = this@Window.window }
            PlaceWhenOpened(startPlacement)
            EditorApp(state, settings, sprites, window::toggleFullscreen, quit = exit)
            if (state.isClosing) UnsavedDialog(state, settings, exit)
        }
    }
}

/**
 * Minimizes the window before it runs [action]. On Linux, a maximized window that is closed while it is visible
 * shrinks to its floating size for a moment.
 */
private fun Frame.minimizeAndThen(action: () -> Unit) {
    if (extendedState and Frame.MAXIMIZED_BOTH == 0) return action()

    addWindowListener(object : WindowAdapter() {
        override fun windowIconified(e: WindowEvent) = action()
    })
    extendedState = extendedState or Frame.ICONIFIED
}

/**
 * Gives the window its [placement] once it is open. A window that is maximized or fullscreen before that is too small
 * on Linux once it floats again.
 */
@Composable
private fun FrameWindowScope.PlaceWhenOpened(placement: WindowPlacement) {
    DisposableEffect(window) {
        val listener = object : WindowAdapter() {
            override fun windowOpened(e: WindowEvent) {
                window.placement = placement
            }
        }
        window.addWindowListener(listener)
        onDispose { window.removeWindowListener(listener) }
    }
}

/** Runs [quit], or first asks what to do with unsaved changes. */
internal fun EditorState.askToQuit(quit: () -> Unit) {
    if (editing.hasChanges) isClosing = true else quit()
}

@OptIn(ExperimentalComposeUiApi::class)
private fun WindowState.toggleFullscreen() {
    val isFullscreen = placement == WindowPlacement.Fullscreen
    requestPlacement(if (isFullscreen) WindowPlacement.Maximized else WindowPlacement.Fullscreen)
}

@OptIn(ExperimentalComposeUiApi::class)
private fun WindowState.handleKey(event: KeyEvent): Boolean {
    if (event.type != KeyEventType.KeyDown || event.key != Key.F11) return false

    toggleFullscreen()
    return true
}

@Composable
private fun UnsavedDialog(state: EditorState, settings: EditorSettings, exit: () -> Unit) {
    EditorTheme(settings.isDarkTheme) {
        AlertDialog(
            onDismissRequest = { state.isClosing = false },
            title = { Text("Unsaved changes") },
            text = { Text("Save the changes before closing?") },
            confirmButton = {
                EditorButton(onClick = {
                    state.isClosing = false
                    if (state.editing.save()) exit()
                }) { Text("Save") }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    EditorButton(onClick = exit) { Text("Discard") }
                    EditorButton(onClick = { state.isClosing = false }) { Text("Cancel") }
                }
            },
        )
    }
}

internal fun EditorState.handleShortcut(event: KeyEvent): Boolean {
    if (event.type != KeyEventType.KeyDown || dialog != null || isClosing) return false

    if (event.isCtrlPressed && event.key == Key.S) {
        editing.save()
        return true
    }
    if (isTyping) return false

    when (event.key) {
        Key.Zero if event.isCtrlPressed -> view.reset()
        Key.NumPad0 if event.isCtrlPressed -> view.reset()
        Key.Z if event.isCtrlPressed && event.isShiftPressed -> editing.redo()
        Key.Z if event.isCtrlPressed -> editing.undo()
        Key.Y if event.isCtrlPressed -> editing.redo()
        Key.C if event.isCtrlPressed -> selection.copy()
        Key.V if event.isCtrlPressed -> editing.paste()
        Key.Delete -> editing.deleteSelection()
        Key.Spacebar -> togglePlaying()
        Key.DirectionLeft, Key.Comma -> pauseAt(frameIdx - 1)
        Key.DirectionRight, Key.Period -> pauseAt(frameIdx + 1)
        Key.Escape -> {
            selection.select(null)
            // not consumed, because it also closes an open menu
            return false
        }

        else -> return false
    }
    return true
}
