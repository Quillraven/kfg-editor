package io.github.quillraven.kfgeditor.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.quillraven.kfgeditor.config.Animations
import io.github.quillraven.kfgeditor.config.EditorObject

private val MENU_WIDTH = 440.dp

/** Chooses the animation type and the direction; a category with a single one of them has no choice. */
@Composable
internal fun AnimationBar(state: EditorState, obj: EditorObject) {
    Row(
        modifier = Modifier.fillMaxWidth().bottomLine(EditorTheme.colors.line).padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // takes the width that the button leaves and wraps the direction picker if the two do not fit next to each other
        FlowRow(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            val animations = obj.category.animations?.takeIf { obj.animations.isNotEmpty() }
            if (animations == null) {
                Text("Still image", fontWeight = FontWeight.SemiBold)
            } else {
                when {
                    animations.types.size > 1 -> TypeMenu(state, obj, animations)
                    else -> Text("Animation", fontWeight = FontWeight.SemiBold)
                }
                if (animations.directions.size > 1) DirectionPicker(state, obj, animations.directions)
            }
        }
        if (state.frames.size > 1) {
            EditorToggle(isOn = state.isOnionSkin, onClick = { state.isOnionSkin = !state.isOnionSkin }) {
                Text("Onion skin")
            }
        }
    }
}

@Composable
private fun TypeMenu(state: EditorState, obj: EditorObject, animations: Animations<*, *>) {
    var isOpen by remember { mutableStateOf(false) }
    val [existing, missing] = animations.types.partition { it in obj.animations }
    Box {
        EditorButton(onClick = { isOpen = true }, Modifier.widthIn(min = 230.dp)) {
            Text(state.animation.orEmpty().toLabel(), fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
            Spacer(Modifier.width(24.dp))
            Coverage(obj, state.animation, animations.directions)
            Icon(EditorIcons.expand, contentDescription = null)
        }
        DropdownMenu(isOpen, onDismissRequest = { isOpen = false }, Modifier.widthIn(max = 480.dp)) {
            existing.forEach { type ->
                val directions = obj.animations.getValue(type)
                val frames = directions[state.direction] ?: directions.values.first()
                DropdownMenuItem(
                    text = {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            SpriteThumbnail(frames[frames.size / 2].sprite, Modifier.size(44.dp, 28.dp))
                            Text(type.toLabel(), Modifier.width(120.dp), fontWeight = FontWeight.SemiBold)
                            MutedText("${frames.size} frames, ${frames.sumOf { it.millis }} ms", Modifier.weight(1f))
                            Coverage(obj, type, animations.directions)
                        }
                    },
                    onClick = {
                        state.openAnimation(type)
                        isOpen = false
                    },
                    // on the item, which otherwise limits the width of its content
                    modifier = Modifier.width(MENU_WIDTH).background(
                        if (type == state.animation) EditorTheme.colors.selection else EditorTheme.colors.raised,
                    ),
                )
            }
            if (animations.canCreateFrames) {
                missing.forEach { type ->
                    DropdownMenuItem(
                        text = { MutedText("Create ${type.toLabel().lowercase()}…") },
                        modifier = Modifier.width(MENU_WIDTH),
                        onClick = {
                            state.openAnimation(type)
                            state.editing.createFromImages(type)
                            isOpen = false
                        },
                    )
                }
            }
        }
    }
}

/** Takes the place of the preview for an animation or a direction without frames. */
@Composable
internal fun EmptyAnimation(state: EditorState, obj: EditorObject, modifier: Modifier = Modifier) {
    val sources = obj.animations.keys.filter { it != state.animation }
    Column(
        modifier = modifier.padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        MutedText("No frames yet")
        EditorButton(onClick = { state.dialog = EditorDialog.AddFrame }) { Text("Add frame") }
        if (sources.isNotEmpty()) {
            MutedText("or copy the frames and shapes of")
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                sources.forEach { source ->
                    EditorButton(onClick = { state.editing.copyAnimation(source) }) {
                        Text(source.toLabel())
                    }
                }
            }
        }
    }
}

/** A letter for every direction, highlighted if the animation [type] has it. */
@Composable
private fun Coverage(obj: EditorObject, type: String?, directions: List<String>) {
    if (directions.size < 2) return

    val existing = obj.animations[type]?.keys.orEmpty()
    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        directions.forEach { direction ->
            val shape = RoundedCornerShape(3.dp)
            val look = when (direction) {
                in existing -> Modifier.background(EditorTheme.colors.selection, shape)
                else -> Modifier.border(1.dp, EditorTheme.colors.line, shape)
            }
            Text(
                text = direction.initials(),
                modifier = look.widthIn(min = 18.dp),
                fontSize = TextSize.caption,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun DirectionPicker(state: EditorState, obj: EditorObject, directions: List<String>) {
    // a direction without frames can be chosen if frames can be created for it
    val existing = when (obj.category.animations?.canCreateFrames) {
        true -> directions.toSet()
        else -> obj.animations[state.animation]?.keys.orEmpty()
    }
    val sides = directions.associateBy { Side.of(it) }
    val isCompass = directions.size == Side.entries.size && sides.keys.containsAll(Side.entries)
    when {
        isCompass -> CompassRose(state, sides, existing)
        else -> Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            directions.forEach { DirectionButton(state, it, it.toLabel(), isEnabled = it in existing) }
        }
    }
}

/** A button per side, placed where the side is, with the direction of [sides] that stands for it. */
@Composable
private fun CompassRose(state: EditorState, sides: Map<Side?, String>, existing: Set<String>) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        repeat(3) { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                repeat(3) { column ->
                    val side = Side.entries.firstOrNull { it.column == column && it.row == row }
                    val width = Modifier.width(48.dp)
                    val direction = sides[side]
                    when {
                        side == null || direction == null -> Spacer(width)
                        else -> DirectionButton(state, direction, side.name.initials(), direction in existing, width)
                    }
                }
            }
        }
    }
}

@Composable
private fun DirectionButton(
    state: EditorState,
    direction: String,
    label: String,
    isEnabled: Boolean,
    modifier: Modifier = Modifier,
) {
    EditorChoice(
        isSelected = direction == state.direction,
        onClick = { state.openDirection(direction) },
        modifier = modifier,
        isEnabled = isEnabled,
    ) { Text(label) }
}

/** `UP_LEFT` as `UL`. */
private fun String.initials(): String = split('_').joinToString("") { it.take(1) }
