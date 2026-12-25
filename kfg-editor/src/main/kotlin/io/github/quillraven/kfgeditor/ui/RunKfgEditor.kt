package io.github.quillraven.kfgeditor.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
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
import java.awt.event.WindowAdapter
import java.awt.event.WindowEvent
import java.util.prefs.Preferences

/**
 * Opens the window of the editor for the [project] and returns when it is closed. At the first start, the window has
 * this [placement]; [size] is the one of a floating window, e.g. after it is no longer maximized. Later starts restore
 * what the user had.
 *
 * [settingsPath] is the node of the user's [Preferences] that keeps the settings, e.g. `com/example/editor`. Projects
 * with the same path share the window, the theme and the stage background; the other settings are kept per project title.
 *
 * [icon] is the image in the sprite folder, without its extension, that the window shows as its icon.
 */
@OptIn(ExperimentalComposeUiApi::class) // the v2 window API, as the one of v1 shrinks the window on Linux
fun runKfgEditor(
    project: KfgProject,
    placement: WindowPlacement,
    size: DpSize,
    settingsPath: String,
    icon: String? = null,
) {
    val state = EditorState(project, project.load())
    val sprites = Sprites(SpriteFiles(project.spriteDir))
    val windowIcon = icon?.let(sprites::windowIcon)
    val preferences = Preferences.userRoot().node(settingsPath)
    // a node name must not contain a slash and has a maximum length
    val projectNode = project.title.replace('/', '_').take(Preferences.MAX_NAME_LENGTH)
    val settings = EditorSettings(global = preferences, project = preferences.node(projectNode))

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
        Window(
            onCloseRequest = { if (state.editing.hasChanges) state.isClosing = true else exitApplication() },
            state = window,
            title = "${project.title}: kfg-editor",
            icon = windowIcon,
            onPreviewKeyEvent = { window.handleKey(it) || state.handleShortcut(it) },
        ) {
            PlaceWhenOpened(startPlacement)
            EditorApp(state, settings, sprites)
            if (state.isClosing) UnsavedDialog(state, settings, ::exitApplication)
        }
    }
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

@OptIn(ExperimentalComposeUiApi::class)
private fun WindowState.handleKey(event: KeyEvent): Boolean {
    if (event.type != KeyEventType.KeyDown || event.key != Key.F11) return false

    val isFullscreen = placement == WindowPlacement.Fullscreen
    requestPlacement(if (isFullscreen) WindowPlacement.Maximized else WindowPlacement.Fullscreen)
    return true
}

/** Asks what happens to the unsaved changes before the window closes. */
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
                    // a failed save keeps the window open, which shows the reason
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

/**
 * Runs the shortcut of the [event], if it is one. While a text field has the focus, the keys belong to it, except for
 * saving.
 */
internal fun EditorState.handleShortcut(event: KeyEvent): Boolean {
    if (event.type != KeyEventType.KeyDown || dialog != null) return false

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
        Key.Escape -> selection.select(null)
        else -> return false
    }
    return true
}
