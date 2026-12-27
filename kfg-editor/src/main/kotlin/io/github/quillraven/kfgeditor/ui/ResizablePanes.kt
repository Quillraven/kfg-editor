package io.github.quillraven.kfgeditor.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.coerceIn
import androidx.compose.ui.unit.constrain
import androidx.compose.ui.unit.dp
import java.awt.Cursor

private val RESIZE_CURSOR = PointerIcon(Cursor(Cursor.E_RESIZE_CURSOR))

@Composable
internal fun ResizablePanes(
    leftPane: @Composable (Modifier) -> Unit,
    center: @Composable (Modifier) -> Unit,
    rightPane: @Composable (Modifier) -> Unit,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(modifier) {
        var left by remember { mutableStateOf(280.dp) }
        var right by remember { mutableStateOf(340.dp) }
        val minPane = 260.dp
        val minCenter = 510.dp
        fun limit(width: Dp, other: Dp): Dp =
            width.coerceIn(minPane, (maxWidth - other - minCenter).coerceAtLeast(minPane))

        fun leftWidth() = limit(left, right)
        fun rightWidth() = limit(right, left)
        Row {
            leftPane(Modifier.layoutWidth(::leftWidth).fillMaxHeight())
            Divider(onDrag = { left = limit(left + it, rightWidth()) })
            center(Modifier.weight(1f).fillMaxHeight())
            Divider(onDrag = { right = limit(right - it, leftWidth()) })
            rightPane(Modifier.layoutWidth(::rightWidth).fillMaxHeight())
        }
    }
}

/** Reads the [width] during the layout, so that a new one does not recompose the content. */
private fun Modifier.layoutWidth(width: () -> Dp): Modifier = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints.constrain(Constraints.fixedWidth(width().roundToPx())))
    layout(placeable.width, placeable.height) { placeable.place(0, 0) }
}

@Composable
private fun Divider(onDrag: (Dp) -> Unit) {
    val density = LocalDensity.current
    val interactions = remember { MutableInteractionSource() }
    val isHovered by interactions.collectIsHoveredAsState()
    val isDragged by interactions.collectIsDraggedAsState()
    Box(
        Modifier
            .width(5.dp)
            .fillMaxHeight()
            .background(if (isHovered || isDragged) EditorTheme.colors.accent else EditorTheme.colors.line)
            .pointerHoverIcon(RESIZE_CURSOR)
            .hoverable(interactions)
            .draggable(
                state = rememberDraggableState { pixels -> onDrag(with(density) { pixels.toDp() }) },
                orientation = Orientation.Horizontal,
                interactionSource = interactions,
            ),
    )
}
