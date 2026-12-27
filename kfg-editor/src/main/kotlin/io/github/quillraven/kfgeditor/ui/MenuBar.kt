package io.github.quillraven.kfgeditor.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp

internal const val DOCUMENTATION_URL = "https://github.com/Quillraven/kfg-editor/wiki"

@Composable
internal fun MenuBar(state: EditorState, settings: EditorSettings, toggleFullscreen: () -> Unit, quit: () -> Unit) {
    Row {
        FileMenu(state, quit)
        EditMenu(state)
        ViewMenu(state, settings, toggleFullscreen)
        HelpMenu(state)
    }
}

@Composable
private fun FileMenu(state: EditorState, quit: () -> Unit) {
    Menu("File") {
        Item("New object…", isEnabled = state.category.newObject != null) {
            state.dialog = EditorDialog.NewObject(state.category)
        }
        Item("Save", "Ctrl+S", isEnabled = state.editing.canSave) { state.editing.save() }
        HorizontalDivider(color = EditorTheme.colors.line)
        Item("Quit") { state.askToQuit(quit) }
    }
}

@Composable
private fun EditMenu(state: EditorState) {
    val (editing, selection) = state
    val hasSelection = selection.selected.isNotEmpty()
    Menu("Edit") {
        Item("Undo", "Ctrl+Z", isEnabled = editing.history.canUndo, onClick = editing::undo)
        Item("Redo", "Ctrl+Y", isEnabled = editing.history.canRedo, onClick = editing::redo)
        HorizontalDivider(color = EditorTheme.colors.line)
        Item("Copy shapes", "Ctrl+C", isEnabled = hasSelection, onClick = selection::copy)
        Item("Paste shapes", "Ctrl+V", isEnabled = selection.copied.isNotEmpty(), onClick = editing::paste)
        Item("Delete shapes", "Delete", isEnabled = hasSelection, onClick = editing::deleteSelection)
    }
}

@Composable
private fun ViewMenu(state: EditorState, settings: EditorSettings, toggleFullscreen: () -> Unit) {
    val (view) = state
    val sprites = LocalSprites.current
    val sprite = state.frame?.sprite ?: state.selected?.sprite
    val spriteSize = sprite?.let { sprites[it]?.image }?.let { IntSize(it.width, it.height) }

    Menu("View") {
        Item("Zoom in", isEnabled = spriteSize != null) { spriteSize?.let { view.zoomBy(1, it) } }
        Item("Zoom out", isEnabled = spriteSize != null) { spriteSize?.let { view.zoomBy(-1, it) } }
        Item("Reset view", "Ctrl+0", isEnabled = view.isChanged, onClick = view::reset)
        HorizontalDivider(color = EditorTheme.colors.line)
        Item("Pixel grid", isChecked = settings.hasPixelGrid, onClick = settings::togglePixelGrid)
        Item("Onion skin", isChecked = state.isOnionSkin) { state.isOnionSkin = !state.isOnionSkin }
        HorizontalDivider(color = EditorTheme.colors.line)
        StageBackground.entries.forEach { background ->
            Item("${background.name.toLabel()} background", isChecked = background == settings.stageBackground) {
                settings.showBackground(background)
            }
        }
        HorizontalDivider(color = EditorTheme.colors.line)
        Item("Dark theme", isChecked = settings.isDarkTheme, onClick = settings::toggleTheme)
        Item("Fullscreen", "F11", onClick = toggleFullscreen)
    }
}

@Composable
private fun HelpMenu(state: EditorState) {
    val uriHandler = LocalUriHandler.current
    Menu("Help") {
        Item("Keyboard shortcuts") { state.dialog = EditorDialog.Shortcuts }
        Item("Documentation") { uriHandler.openUri(DOCUMENTATION_URL) }
        HorizontalDivider(color = EditorTheme.colors.line)
        Item("About") { state.dialog = EditorDialog.About }
    }
}

private class MenuScope(val close: () -> Unit)

@Composable
private fun Menu(name: String, content: @Composable MenuScope.() -> Unit) {
    var isOpen by remember { mutableStateOf(false) }
    Box {
        Text(
            text = name,
            modifier = Modifier
                .clip(CORNERS)
                .clickable(role = Role.Button) { isOpen = true }
                .padding(horizontal = 9.dp, vertical = 6.dp),
        )
        DropdownMenu(isOpen, onDismissRequest = { isOpen = false }) {
            MenuScope(close = { isOpen = false }).content()
        }
    }
}

/** An entry of a menu. With [isChecked], it is an option that is on or off. */
@Composable
private fun MenuScope.Item(
    text: String,
    shortcut: String? = null,
    isEnabled: Boolean = true,
    isChecked: Boolean? = null,
    onClick: () -> Unit,
) {
    val toggle = when (isChecked) {
        null -> Modifier
        else -> Modifier.semantics { toggleableState = ToggleableState(isChecked) }
    }
    DropdownMenuItem(
        text = { Text(text) },
        onClick = {
            close()
            onClick()
        },
        modifier = toggle.height(34.dp),
        leadingIcon = {
            if (isChecked == true) {
                Icon(EditorIcons.check, contentDescription = null, Modifier.size(18.dp), EditorTheme.colors.accent)
            }
        },
        trailingIcon = shortcut?.let { { MutedText(it) } },
        enabled = isEnabled,
    )
}
