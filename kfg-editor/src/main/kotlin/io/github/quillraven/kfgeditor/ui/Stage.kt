package io.github.quillraven.kfgeditor.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitTouchSlopOrCancellation
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isCtrlPressed
import androidx.compose.ui.input.pointer.isPrimaryPressed
import androidx.compose.ui.input.pointer.isTertiaryPressed
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.center
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toOffset
import io.github.quillraven.kfgeditor.config.Bounds
import io.github.quillraven.kfgeditor.config.EditorObject
import io.github.quillraven.kfgeditor.config.Geometry

/** How far from a handle a drag still resizes the shape. */
private val HANDLE_REACH = 6.dp

/** Identifies the canvas with the sprite, which has no text, in tests. */
internal const val STAGE_TAG = "stage"

/**
 * The current frame with its shapes. A click selects a shape, dragging moves or resizes one, the mouse wheel zooms,
 * faster with Ctrl, and dragging with the middle button moves the view.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun Stage(state: EditorState, settings: EditorSettings, obj: EditorObject, modifier: Modifier = Modifier) {
    val sprites = LocalSprites.current
    val name = state.frame?.sprite ?: obj.sprite
    val sprite = sprites[name]?.image
    val spriteSize = sprite?.let { IntSize(it.width, it.height) }
    val (view) = state
    val margin = with(LocalDensity.current) { 60.dp.roundToPx() }
    val textMeasurer = rememberTextMeasurer()
    val (colors) = EditorTheme
    // the area of a drag that selects shapes, in screen pixels of the stage
    var area by remember { mutableStateOf<Rect?>(null) }

    Box(modifier.background(EditorTheme.colors.stage).clipToBounds().onSizeChanged { view.resize(it, margin) }) {
        if (sprite == null || spriteSize == null) {
            Text("The sprite $name.png is missing", Modifier.align(Alignment.Center), colors.warning)
        } else {
            val onionSprite = when {
                state.isOnionSkin && state.frames.size > 1 ->
                    sprites[state.frames[(state.frameIdx - 1).mod(state.frames.size)].sprite]?.image

                else -> null
            }
            Canvas(
                Modifier
                    .fillMaxSize()
                    .testTag(STAGE_TAG)
                    .onPointerEvent(PointerEventType.Scroll) { event ->
                        val speed = if (event.keyboardModifiers.isCtrlPressed) 4 else 1
                        val (position, scrollDelta) = event.changes.first()
                        view.zoomBy(-scrollDelta.y.toInt() * speed, spriteSize, position - size.center.toOffset())
                    }
                    .onPointerEvent(PointerEventType.Move) { event ->
                        val movement = event.changes.first().positionChange()
                        if (event.buttons.isTertiaryPressed) view.moveBy(movement, spriteSize)
                    }
                    .pointerInput(state, spriteSize) {
                        awaitEachGesture {
                            val down = awaitFirstDown()
                            if (!currentEvent.buttons.isPrimaryPressed) return@awaitEachGesture

                            val (origin, scale) = view.placement(spriteSize)
                            val x = (down.position.x - origin.x) / scale
                            val y = (down.position.y - origin.y) / scale
                            val dragStart = awaitTouchSlopOrCancellation(down.id) { change, _ -> change.consume() }
                            if (dragStart == null) {
                                // released without moving, unless another gesture took over
                                val isReleased = currentEvent.changes.none { it.pressed || it.isConsumed }
                                if (isReleased) state.selection.pick(x, y, sprite.height)
                                return@awaitEachGesture
                            }

                            val reach = HANDLE_REACH.toPx() / scale
                            val shapeDrag = state.selection.startDrag(x, y, reach, sprite.height)
                            // next to all shapes, the drag spans an area that selects the ones in it
                            fun move(position: Offset) {
                                val delta = (position - down.position) / scale.toFloat()
                                if (shapeDrag != null) {
                                    state.editing.drag(shapeDrag, delta.x, delta.y)
                                    return
                                }

                                area = Rect(down.position, position).normalized()
                                val (left, top, right, bottom) = area ?: return
                                val pixels = Bounds(
                                    x = (left - origin.x) / scale,
                                    y = (top - origin.y) / scale,
                                    width = (right - left) / scale,
                                    height = (bottom - top) / scale,
                                )
                                state.selection.selectArea(pixels, sprite.height)
                            }
                            move(dragStart.position)
                            drag(down.id) {
                                move(it.position)
                                it.consume()
                            }
                            area = null
                        }
                    },
            ) {
                val placement = view.placement(spriteSize)
                drawBackground(settings.stageBackground, sprite, placement)
                if (settings.hasPixelGrid) drawPixelGrid(settings.stageBackground.grid, sprite, placement)
                onionSprite?.let { drawSprite(it, placement, alpha = 0.3f) }
                drawSprite(sprite, placement, alpha = 1f)
                val selection = state.selection.selected
                val single = state.selection.single
                // the selected shapes are on top
                state.selection.visible.sortedBy { it in selection }.forEach { shape ->
                    val isHighlighted = shape in selection || shape == state.selection.hovered
                    drawShape(
                        shape = shape,
                        bounds = state.project.toPixels(shape.bounds, sprite.height),
                        placement = placement,
                        isSelected = shape == single,
                        isHighlighted = isHighlighted,
                        isDimmed = selection.isNotEmpty() && !isHighlighted,
                        isObjectShape = shape in obj.shapes,
                        textMeasurer = textMeasurer,
                        colors = colors,
                    )
                }
                single?.takeIf { it in state.selection.visible }?.let {
                    drawHandles(it.geometry, state.project.toPixels(it.bounds, sprite.height), placement)
                }
                area?.let {
                    drawRect(colors.accent.copy(alpha = 0.15f), it.topLeft, it.size)
                    drawRect(colors.accent, it.topLeft, it.size, style = Stroke(1.dp.toPx()))
                }
            }
        }
        ShapeToggles(state, obj, Modifier.align(Alignment.TopEnd).padding(12.dp))
        BackgroundPicker(settings, Modifier.align(Alignment.BottomStart).padding(12.dp))
        spriteSize?.let { ZoomControls(view, it, Modifier.align(Alignment.BottomEnd).padding(12.dp)) }
    }
}

/** This rectangle between two corners, whichever they are. */
private fun Rect.normalized() = Rect(minOf(left, right), minOf(top, bottom), maxOf(left, right), maxOf(top, bottom))

/** Shows and hides the shapes of each role. */
@Composable
private fun ShapeToggles(state: EditorState, obj: EditorObject, modifier: Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        obj.category.shapeRoles.forEach { role ->
            EditorToggle(isOn = role !in state.selection.hiddenRoles, onClick = { state.selection.toggleRole(role) }) {
                ShapeSign(role, Geometry.RECT)
                Text(role.name)
            }
        }
    }
}

@Composable
private fun ZoomControls(view: StageViewState, spriteSize: IntSize, modifier: Modifier) {
    Row(modifier, Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
        EditorIconButton(EditorIcons.zoomOut, "Zoom out") { view.zoomBy(-1, spriteSize) }
        // 100 % is one screen pixel per sprite pixel
        Text("${view.scale(spriteSize) * 100} %", Modifier.width(64.dp), textAlign = TextAlign.Center)
        EditorIconButton(EditorIcons.zoomIn, "Zoom in") { view.zoomBy(1, spriteSize) }
        EditorButton(onClick = view::reset, isEnabled = view.isChanged) { Text("Reset") }
    }
}

/** Chooses what is behind the sprite: a bright background for dark pixels and the other way round. */
@Composable
private fun BackgroundPicker(settings: EditorSettings, modifier: Modifier) {
    Row(modifier, Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
        StageBackground.entries.forEach { background ->
            val isSelected = background == settings.stageBackground
            val description = "${background.name.toLabel()} background"
            Tooltip(description) {
                Canvas(
                    Modifier
                        .size(32.dp)
                        .clip(CORNERS)
                        .selectable(isSelected) { settings.showBackground(background) }
                        .semantics { contentDescription = description }
                        .border(
                            width = if (isSelected) 3.dp else 1.dp,
                            color = if (isSelected) EditorTheme.colors.accent else EditorTheme.colors.scrollbar,
                            shape = CORNERS,
                        ),
                ) { drawBackground(background, Rect(Offset.Zero, size), square = 8.dp.toPx()) }
            }
        }
        EditorToggle(isOn = settings.hasPixelGrid, onClick = settings::togglePixelGrid) { Text("Pixel grid") }
    }
}
