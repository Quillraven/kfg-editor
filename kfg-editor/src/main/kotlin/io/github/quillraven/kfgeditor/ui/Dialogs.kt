package io.github.quillraven.kfgeditor.ui

import androidx.compose.foundation.VerticalScrollbar
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.quillraven.kfgeditor.config.Animations.Companion.NO_DIRECTION
import io.github.quillraven.kfgeditor.config.EditorObject
import io.github.quillraven.kfgeditor.project.Category
import java.io.File

internal sealed interface EditorDialog {
    data object StartupProblems : EditorDialog

    data object Shortcuts : EditorDialog

    data object About : EditorDialog

    data object AddFrame : EditorDialog

    data object ChangeImage : EditorDialog

    class NewObject(val category: Category<*>) : EditorDialog

    class DeleteObject(val obj: EditorObject) : EditorDialog

    class SwitchImage(val obj: EditorObject) : EditorDialog

    class ConfirmImageSwitch(val switch: ImageSwitch) : EditorDialog
}

private val DIALOG_WIDTH = 560.dp
private val GRID_HEIGHT = 320.dp

@Composable
internal fun EditorDialogs(state: EditorState, quit: () -> Unit) {
    val close = { state.dialog = null }
    when (val dialog = state.dialog) {
        null -> Unit
        EditorDialog.StartupProblems -> StartupProblemsDialog(state, close, quit)
        EditorDialog.Shortcuts -> ShortcutsDialog(close)
        EditorDialog.About -> AboutDialog(close)
        EditorDialog.AddFrame -> ImageDialog(state, "Add a frame", close, state.editing::addFrame)
        EditorDialog.ChangeImage -> ImageDialog(state, "Change the image", close, state.editing::changeImage)
        is EditorDialog.NewObject -> NewObjectDialog(state, dialog.category, close)
        is EditorDialog.DeleteObject -> DeleteObjectDialog(state, dialog.obj, close)
        is EditorDialog.SwitchImage -> SwitchImageDialog(state, dialog.obj, close)
        is EditorDialog.ConfirmImageSwitch -> ConfirmImageSwitchDialog(state, dialog.switch, close)
    }
}

private val SHORTCUTS = listOf(
    "Ctrl+S" to "Save",
    "Ctrl+Z" to "Undo",
    "Ctrl+Y, Ctrl+Shift+Z" to "Redo",
    "Ctrl+C" to "Copy the selected shapes",
    "Ctrl+V" to "Paste shapes",
    "Delete" to "Delete the selected shapes",
    "Escape" to "End the selection, close a menu or dialog",
    "Space" to "Play or pause",
    "Left, Comma" to "Previous frame",
    "Right, Period" to "Next frame",
    "Ctrl+0" to "Reset the view",
    "F11" to "Fullscreen",
    "Mouse wheel" to "Zoom, faster with Ctrl",
    "Middle mouse button" to "Move the view",
)

@Composable
private fun ShortcutsDialog(close: () -> Unit) {
    AlertDialog(
        onDismissRequest = close,
        title = { Text("Keyboard shortcuts") },
        text = {
            Column(Modifier.width(DIALOG_WIDTH), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SHORTCUTS.forEach { [keys, action] ->
                    Row {
                        Text(keys, Modifier.width(200.dp))
                        MutedText(action)
                    }
                }
            }
        },
        confirmButton = { EditorButton(onClick = close) { Text("Close") } },
    )
}

@Composable
private fun AboutDialog(close: () -> Unit) {
    // only the jar of the library has a version
    val version = remember { EditorState::class.java.`package`?.implementationVersion ?: "development version" }
    AlertDialog(
        onDismissRequest = close,
        title = { Text("kfg-editor") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Version: $version")
                MutedText("A configuration editor for 2D pixel-art games, under the MIT license.")
            }
        },
        confirmButton = { EditorButton(onClick = close) { Text("Close") } },
    )
}

@Composable
private fun StartupProblemsDialog(state: EditorState, close: () -> Unit, quit: () -> Unit) {
    fun pathOf(file: File) = file.relativeTo(state.project.cfgDir).invariantSeparatorsPath
    val problems = state.problems + state.objectProblems.map { [obj, problem] ->
        "${pathOf(obj.file)}, ${obj.name}: $problem"
    }

    AlertDialog(
        onDismissRequest = close,
        title = { Text("Errors found in configuration", color = EditorTheme.colors.error) },
        text = {
            Column(Modifier.width(DIALOG_WIDTH), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                MutedText("Config folder: ${state.project.cfgDir.absolutePath}")
                MutedText("Image folder: ${state.project.spriteDir.absolutePath}")
                LazyColumn(Modifier.heightIn(max = GRID_HEIGHT), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(problems) { Text(it) }
                }
            }
        },
        confirmButton = { EditorButton(onClick = close) { Text("Continue") } },
        dismissButton = { EditorButton(onClick = quit) { Text("Quit") } },
    )
}

@Composable
private fun DeleteObjectDialog(state: EditorState, obj: EditorObject, close: () -> Unit) {
    val file = obj.file.relativeTo(state.project.cfgDir).invariantSeparatorsPath
    val effect = if (obj.isInList) "It is removed from $file" else "The file $file is deleted"

    AlertDialog(
        onDismissRequest = close,
        title = { Text("Delete ${obj.name}?") },
        text = { Text("$effect when you save. Images are kept. You can undo this.") },
        confirmButton = {
            EditorButton(
                onClick = {
                    state.editing.deleteObject(obj)
                    close()
                },
            ) { Text("Delete", color = EditorTheme.colors.error) }
        },
        dismissButton = { EditorButton(onClick = close) { Text("Cancel") } },
    )
}

private fun fileName(sprite: String) = sprite.substringAfterLast('/')

@Composable
private fun ImageDialog(state: EditorState, title: String, close: () -> Unit, choose: (String) -> Unit) {
    val sprites = remember { state.editing.frameSprites() }
    val current = remember { state.editing.currentImages() }
    var isOnlyCurrent by remember { mutableStateOf(current.isNotEmpty()) }
    val filter = rememberTextFieldState()
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }

    AlertDialog(
        onDismissRequest = close,
        title = { Text(title) },
        text = {
            Column(Modifier.width(DIALOG_WIDTH), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    state = filter,
                    modifier = Modifier.fillMaxWidth().focusRequester(focus),
                    label = { Text("Filter") },
                    lineLimits = TextFieldLineLimits.SingleLine,
                )
                if (current.isNotEmpty()) {
                    val animation = listOfNotNull(state.animation, state.direction.takeIf { it != NO_DIRECTION })
                    EditorToggle(isOn = isOnlyCurrent, onClick = { isOnlyCurrent = !isOnlyCurrent }) {
                        Text("Only ${animation.joinToString(" ") { it.toLabel().lowercase() }}")
                    }
                }
                val query = filter.text.toString().trim()
                key(query, isOnlyCurrent) {
                    val matches = sprites.filter {
                        (!isOnlyCurrent || it in current) && fileName(it).contains(query, ignoreCase = true)
                    }
                    val index = matches.indexOf(state.frame?.sprite).coerceAtLeast(0)
                    ImageGrid(matches, state.frame?.sprite, label = ::fileName, firstVisible = index) {
                        choose(it)
                        close()
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { EditorButton(onClick = close) { Text("Cancel") } },
    )
}

@Composable
private fun NewObjectDialog(state: EditorState, category: Category<*>, close: () -> Unit) {
    val sprites = remember { state.editing.newObjectSprites(category) }
    val name = rememberTextFieldState()
    var sprite by remember { mutableStateOf<String?>(null) }
    var problem by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = close,
        title = { Text("New object in ${category.name}") },
        text = {
            Column(Modifier.width(DIALOG_WIDTH), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (category.needsName) {
                    OutlinedTextField(name, label = { Text("Name") }, lineLimits = TextFieldLineLimits.SingleLine)
                }
                MutedText("Choose the images to start with. Nothing is copied from existing objects.")
                if (sprites.isEmpty()) {
                    MutedText("There is no image that a new object can be made of.")
                } else {
                    val label = { image: String -> state.editing.newObjectImagePath(category, image) }
                    ImageGrid(sprites, selected = sprite, label) { sprite = it }
                }
                problem?.let { Text(it, color = EditorTheme.colors.warning) }
            }
        },
        confirmButton = {
            EditorButton(
                onClick = {
                    sprite?.let {
                        problem = state.editing.createObject(category, name.text.toString().trim(), it)
                        if (problem == null) close()
                    }
                },
                isEnabled = sprite != null,
            ) { Text("Create") }
        },
        dismissButton = { EditorButton(onClick = close) { Text("Cancel") } },
    )
}

@Composable
private fun SwitchImageDialog(state: EditorState, obj: EditorObject, close: () -> Unit) {
    val sprites = remember { state.editing.switchableSprites(obj) }
    val current = remember { state.editing.imagePathOf(obj) }
    val label = { sprite: String -> state.editing.newObjectImagePath(obj.category, sprite) }

    AlertDialog(
        onDismissRequest = close,
        title = { Text("Switch the image of ${obj.name}") },
        text = {
            Column(Modifier.width(DIALOG_WIDTH), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (sprites.isEmpty()) MutedText("There is no image to switch to.")
                ImageGrid(sprites, selected = sprites.firstOrNull { label(it) == current }, label) { sprite ->
                    val switch = state.editing.planImageSwitch(obj, sprite)?.takeIf { label(sprite) != current }
                    if (switch?.rebuildsAnimations == true) {
                        state.dialog = EditorDialog.ConfirmImageSwitch(switch)
                    } else {
                        switch?.let(state.editing::switchImage)
                        close()
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { EditorButton(onClick = close) { Text("Cancel") } },
    )
}

@Composable
private fun ConfirmImageSwitchDialog(state: EditorState, switch: ImageSwitch, close: () -> Unit) {
    AlertDialog(
        onDismissRequest = close,
        title = { Text("Rebuild the animations of ${switch.obj.name}?") },
        text = {
            Column(Modifier.width(DIALOG_WIDTH), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "They are rebuilt from the new images. Frames keep their data by position, " +
                        "so check your shapes and timings. You can undo this.",
                )
                LazyColumn(Modifier.heightIn(max = GRID_HEIGHT), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    items(switch.changes) { Text(it, color = EditorTheme.colors.warning) }
                }
            }
        },
        confirmButton = {
            EditorButton(
                onClick = {
                    state.editing.switchImage(switch)
                    close()
                },
            ) { Text("Continue") }
        },
        dismissButton = { EditorButton(onClick = close) { Text("Cancel") } },
    )
}

@Composable
private fun ImageGrid(
    sprites: List<String>,
    selected: String?,
    label: (String) -> String,
    firstVisible: Int = 0,
    onClick: (String) -> Unit,
) {
    val scroll = rememberLazyGridState(initialFirstVisibleItemIndex = firstVisible)
    Box(Modifier.width(DIALOG_WIDTH).height(GRID_HEIGHT)) {
        LazyVerticalGrid(
            columns = GridCells.Adaptive(104.dp),
            state = scroll,
            modifier = Modifier.fillMaxSize().padding(end = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            items(sprites) { sprite ->
                val line = if (sprite == selected) EditorTheme.colors.accent else EditorTheme.colors.line
                Column(
                    modifier = Modifier
                        .clip(CORNERS)
                        .border(1.dp, line, CORNERS)
                        .clickable { onClick(sprite) }
                        .padding(5.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    SpriteThumbnail(sprite, Modifier.size(80.dp, 56.dp))
                    Text(
                        label(sprite),
                        fontSize = TextSize.caption,
                        maxLines = 1,
                        overflow = TextOverflow.StartEllipsis
                    )
                }
            }
        }
        VerticalScrollbar(rememberScrollbarAdapter(scroll), Modifier.align(Alignment.CenterEnd).fillMaxHeight())
    }
}
