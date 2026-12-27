package io.github.quillraven.kfgeditor.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlin.time.Duration.Companion.milliseconds

@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun EditorApp(
    state: EditorState,
    settings: EditorSettings,
    sprites: Sprites,
    toggleFullscreen: () -> Unit,
    quit: () -> Unit,
) {
    Playback(state)
    EditorTheme(settings.isDarkTheme) {
        CompositionLocalProvider(LocalSprites provides sprites) {
            val focusManager = LocalFocusManager.current
            Column(
                Modifier
                    .fillMaxSize()
                    .background(EditorTheme.colors.background)
                    .onPointerEvent(PointerEventType.Press, PointerEventPass.Initial) { focusManager.clearFocus() },
            ) {
                Header(state) { MenuBar(state, settings, toggleFullscreen, quit) }
                EditorDialogs(state, quit)
                val (selected) = state
                ResizablePanes(
                    leftPane = { ObjectList(state, settings, it) },
                    center = { modifier ->
                        Column(modifier) {
                            if (selected != null) {
                                AnimationBar(state, selected)
                                val stage = Modifier.fillMaxWidth().weight(1f)
                                when {
                                    state.isMissingFrames -> EmptyAnimation(state, selected, stage)
                                    else -> Stage(state, settings, selected, stage)
                                }
                                if (state.frames.isNotEmpty()) Timeline(state)
                            }
                        }
                    },
                    rightPane = { modifier -> selected?.let { Inspector(state, it, modifier) } },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun Playback(state: EditorState) {
    val (frame, isPlaying) = state
    LaunchedEffect(frame, isPlaying) {
        if (frame == null || !isPlaying) return@LaunchedEffect

        delay(frame.millis.toLong().milliseconds)
        // a click can change the frame or pause before the recomposition cancels this wait
        if (state.frame == frame && state.isPlaying) state.showNextFrame()
    }
}

@Composable
private fun Header(state: EditorState, menuBar: @Composable () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(EditorTheme.colors.panel)
            .bottomLine(EditorTheme.colors.line)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // the same weight on both sides keeps the title in the center
        Box(Modifier.weight(1f)) { menuBar() }
        Text(state.project.title, fontWeight = FontWeight.SemiBold)
        state.selected?.let { (category, name) -> MutedText("${category.name} / $name") }
        Row(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            state.editing.error?.let {
                val modifier = Modifier.weight(1f, fill = false)
                Text(it, modifier, color = EditorTheme.colors.warning, maxLines = 2, fontSize = TextSize.label)
            }
            Problems(state)
            EditorButton(onClick = state.editing::undo, isEnabled = state.editing.history.canUndo) { Text("Undo") }
            EditorButton(onClick = state.editing::redo, isEnabled = state.editing.history.canRedo) { Text("Redo") }
            EditorButton(onClick = { state.editing.save() }, isEnabled = state.editing.canSave) { Text("Save") }
        }
    }
}

@Composable
private fun Problems(state: EditorState) {
    val count = state.problems.size + state.objectProblems.size
    if (count == 0) return

    var isOpen by remember { mutableStateOf(false) }
    Box {
        EditorButton(onClick = { isOpen = true }) {
            Text("Problems: $count", color = EditorTheme.colors.warning)
        }
        DropdownMenu(isOpen, onDismissRequest = { isOpen = false }) {
            val modifier = Modifier.width(480.dp)
            state.problems.forEach { Text(it, modifier.padding(12.dp)) }
            state.objectProblems.forEach { [obj, problem] ->
                DropdownMenuItem(
                    text = { Text("${obj.name}: $problem") },
                    modifier = modifier,
                    onClick = {
                        state.open(obj)
                        isOpen = false
                    },
                )
            }
        }
    }
}

internal fun Modifier.bottomLine(color: Color, thickness: Dp = 1.dp): Modifier = drawBehind {
    val y = size.height - thickness.toPx() / 2
    drawLine(color, Offset(0f, y), Offset(size.width, y), thickness.toPx())
}
