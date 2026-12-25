package io.github.quillraven.kfgeditor.ui

import androidx.compose.foundation.HorizontalScrollbar
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.dp
import io.github.quillraven.kfgeditor.config.Frame
import io.github.quillraven.kfgeditor.config.Geometry
import io.github.quillraven.kfgeditor.config.ShapeRole

private val FRAME_HEIGHT = 68.dp
private val LENGTH_HEIGHT = 20.dp
private val TRACK_HEIGHT = 16.dp

/** The frames of the animation with their length and a track per shape role that shows on which frames it is. */
@Composable
internal fun Timeline(state: EditorState) {
    val (frames) = state
    val roles = remember(frames) { frames.flatMap { it.shapes }.map { it.role }.distinct() }
    val sprites = LocalSprites.current
    val bounds = remember(frames) { sprites.visibleBounds(frames.map { it.sprite }) }

    Column(Modifier.fillMaxWidth().background(EditorTheme.colors.panel).padding(12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            when {
                state.isPlaying -> EditorIconButton(EditorIcons.pause, "Pause", state::togglePlaying)
                else -> EditorIconButton(EditorIcons.play, "Play", state::togglePlaying)
            }
            Text("Frame ${state.frameIdx + 1} of ${frames.size}")
            MutedText("${frames.sumOf { it.millis }} ms in total")
        }
        FrameTools(state)
        Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.width(84.dp)) {
                TrackLabel("Frames", FRAME_HEIGHT)
                TrackLabel("Length, ms", LENGTH_HEIGHT)
                roles.forEach { TrackLabel(it.name, TRACK_HEIGHT, it) }
            }
            val scroll = rememberScrollState()
            Column {
                Row(Modifier.horizontalScroll(scroll), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    frames.forEachIndexed { index, frame ->
                        val isCurrent = index == state.frameIdx
                        FrameColumn(index, frame, isCurrent, bounds, roles, onClick = { state.pauseAt(index) })
                    }
                }
                HorizontalScrollbar(rememberScrollbarAdapter(scroll), Modifier.fillMaxWidth().padding(top = 4.dp))
            }
        }
    }
}

/** Changes the order, number and length of the frames. */
@Composable
private fun FrameTools(state: EditorState) {
    val (frames) = state
    val frame = state.frame ?: return
    val total = frames.sumOf { it.millis }
    FlowRow(
        modifier = Modifier.padding(top = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        EditorButton(onClick = { state.editing.moveFrame(-1) }) { Text("Move left") }
        EditorButton(onClick = { state.editing.moveFrame(1) }) { Text("Move right") }
        EditorButton(onClick = state.editing::duplicateFrame) { Text("Duplicate") }
        if (state.selected?.category?.animations?.canCreateFrames == true) {
            EditorButton(onClick = { state.dialog = EditorDialog.AddFrame }) { Text("Add frame") }
            EditorButton(onClick = { state.dialog = EditorDialog.ChangeImage }) { Text("Change image") }
        }
        EditorButton(onClick = state.editing::removeFrame, isEnabled = frames.size > 1) { Text("Delete frame") }
        // another frame must not keep what was typed; the button stays, so that playing does not end its hover
        key(state.selected, state.animation, state.direction, state.frameIdx) {
            MillisField("Frame, ms", frame.millis, state.editing::setFrameMillis, onFocusChange = { isFocused ->
                state.isTyping = isFocused
                // playing would replace the field while the user types
                if (isFocused) state.pauseAt(state.frameIdx)
            })
        }
        EditorButton(onClick = { state.editing.setAllFrameMillis(frame.millis) }) { Text("Use for all") }
        key(state.selected, state.animation, state.direction) {
            MillisField("Total, ms", total, state.editing::setTotalMillis, onFocusChange = { state.isTyping = it })
        }
    }
}

@Composable
private fun MillisField(
    label: String,
    millis: Int,
    onChange: (Int, Any?) -> Unit,
    onFocusChange: (Boolean) -> Unit,
) {
    MutedText(label)
    EditorTextField(
        value = "$millis",
        description = label,
        onChange = { text, mergeKey -> text.toIntOrNull()?.takeIf { it > 0 }?.let { onChange(it, mergeKey) } },
        modifier = Modifier.width(64.dp),
        onFocusChange = onFocusChange,
        input = TextInput.WHOLE_NUMBER,
    )
}

@Composable
private fun TrackLabel(text: String, height: Dp, role: ShapeRole? = null) {
    Row(
        modifier = Modifier.height(height),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        role?.let { ShapeSign(it, Geometry.RECT) }
        MutedText(text)
    }
}

@Composable
private fun FrameColumn(
    index: Int,
    frame: Frame,
    isCurrent: Boolean,
    bounds: IntRect?,
    roles: List<ShapeRole>,
    onClick: () -> Unit,
) {
    Column(Modifier.width(64.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .height(FRAME_HEIGHT)
                .clip(CORNERS)
                .background(if (isCurrent) EditorTheme.colors.selection else EditorTheme.colors.background)
                .border(1.dp, if (isCurrent) EditorTheme.colors.accent else EditorTheme.colors.line, CORNERS)
                .clickable(onClick = onClick)
                .padding(3.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            SpriteThumbnail(frame.sprite, Modifier.fillMaxWidth().weight(1f), bounds)
            Text("${index + 1}", fontSize = TextSize.caption, color = EditorTheme.colors.muted)
        }
        Box(Modifier.height(LENGTH_HEIGHT), contentAlignment = Alignment.Center) {
            Text("${frame.millis}", fontSize = TextSize.label)
        }
        roles.forEach { role ->
            val hasRole = frame.shapes.any { it.role == role }
            Box(Modifier.height(TRACK_HEIGHT), contentAlignment = Alignment.Center) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(10.dp)
                        .background(if (hasRole) role.color else EditorTheme.colors.raised, RoundedCornerShape(3.dp)),
                )
            }
        }
    }
}
