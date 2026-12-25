package io.github.quillraven.kfgeditor.ui

import androidx.compose.foundation.VerticalScrollbar
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.quillraven.kfgeditor.config.Bounds
import io.github.quillraven.kfgeditor.config.EditorObject
import io.github.quillraven.kfgeditor.config.Geometry
import io.github.quillraven.kfgeditor.config.Shape
import io.github.quillraven.kfgeditor.config.ShapeField
import io.github.quillraven.kfgeditor.config.ShapeRole
import java.util.Locale

private val ROW_HEIGHT = 30.dp
private val BUTTON_GAPS = Arrangement.spacedBy(6.dp)

/** The shapes and properties of the object. */
@Composable
internal fun Inspector(state: EditorState, obj: EditorObject, modifier: Modifier = Modifier) {
    // another object starts at the top
    val scroll = key(obj) { rememberScrollState() }
    Box(modifier.background(EditorTheme.colors.panel)) {
        Column(Modifier.verticalScroll(scroll).padding(end = 8.dp)) {
            ShapePanel(state, obj)
            PropertyPanel(state, obj)
        }
        VerticalScrollbar(rememberScrollbarAdapter(scroll), Modifier.align(Alignment.CenterEnd).fillMaxHeight())
    }
}

/** Lists the shapes of the current frame and of the object, and edits the selected one. */
@Composable
private fun ShapePanel(state: EditorState, obj: EditorObject) {
    val sprite = LocalSprites.current[state.frame?.sprite ?: obj.sprite] ?: return
    val [spriteWidth, spriteHeight] = sprite.image.width to sprite.image.height
    val boundsOf = { shape: Shape -> state.project.toPixels(shape.bounds, spriteHeight) }
    // a new shape covers the middle of the sprite
    val add = { role: ShapeRole, field: ShapeField ->
        val width = (spriteWidth / 2).toFloat()
        val height = if (field.geometry == Geometry.CIRCLE) width else (spriteHeight / 2).toFloat()
        val bounds = when (field.geometry) {
            Geometry.POINT -> Bounds((spriteWidth / 2).toFloat(), (spriteHeight / 2).toFloat())
            else -> Bounds((spriteWidth / 4).toFloat(), (spriteHeight / 4).toFloat(), width, height)
        }
        state.editing.addShape(role, field, state.project.toUnits(bounds, spriteHeight))
    }
    val frameDescriptor = obj.category.animations?.frameDescriptor
    val [frameFields, objectFields] = obj.category.shapeRoles
        .flatMap { role -> role.fields.filter { it.locate == null || it.store != null }.map { role to it } }
        .partition { [_, field] -> field.owner == frameDescriptor || field.locate != null }

    Column {
        state.frame?.let { (shapes, sprite) ->
            PanelGroup("Frame ${state.frameIdx + 1}", sprite.substringAfterLast('/')) {
                shapes.forEach { ShapeRow(state, it, boundsOf(it)) }
                // the panel keeps its height while the animation plays
                val rows = state.frames.maxOf { it.shapes.size }.coerceAtLeast(1)
                repeat(rows - shapes.size) { index ->
                    Box(Modifier.height(ROW_HEIGHT), contentAlignment = Alignment.CenterStart) {
                        if (index == 0 && shapes.isEmpty()) MutedText("No shapes on this frame.")
                    }
                }
                val addable = remember(obj.content, state.animation) {
                    frameFields.filter { [role, field] -> state.editing.canAdd(role, field) }
                }
                AddButtons(addable, add)
                if (frameFields.isNotEmpty()) {
                    FlowRow(horizontalArrangement = BUTTON_GAPS, verticalArrangement = BUTTON_GAPS) {
                        if (state.frames.size > 1) {
                            EditorButton(onClick = state.editing::copyShapesToAllFrames) { Text("Copy to all frames") }
                        }
                    }
                }
            }
        }
        PanelGroup("Whole object") {
            obj.shapes.forEach { ShapeRow(state, it, boundsOf(it)) }
            if (obj.shapes.isEmpty()) MutedText("No shapes.")
            // a single field with a shape has no room for another one
            AddButtons(objectFields.filter { [_, field] -> obj.shapes.none { it.id.field == field.name } }, add)
        }
        SelectionPanel(state, obj, sprite)
    }
}

/** Edits the selected shapes. It keeps its size without a selection, so that selecting moves nothing below it. */
@Composable
private fun SelectionPanel(state: EditorState, obj: EditorObject, sprite: Sprite) {
    val spriteHeight = sprite.image.height
    val selection = state.selection.selected
    val shape = state.selection.single
    val title = when {
        shape != null -> shape.role.name
        selection.isEmpty() -> "Selection"
        else -> "${selection.size} shapes selected"
    }
    PanelGroup(title, shape?.geometry?.name?.lowercase().orEmpty()) {
        key(obj, state.animation, state.direction, state.frameIdx, shape?.id) {
            val bounds = shape?.let { state.project.toPixels(it.bounds, spriteHeight) }
            BoundsFields(state, shape, bounds, spriteHeight)
        }
        Row(horizontalArrangement = BUTTON_GAPS) {
            // a point has no size to fit
            val sized = shape?.takeIf { it.geometry != Geometry.POINT }
            EditorButton(
                onClick = {
                    sized?.let {
                        val bounds = fitBounds(it.geometry, sprite.visibleBounds)
                        state.editing.setShape(it, state.project.toUnits(bounds, spriteHeight))
                    }
                },
                isEnabled = sized != null,
            ) { Text("Fit to sprite") }
            EditorButton(onClick = state.editing::deleteSelection, isEnabled = selection.isNotEmpty()) {
                Text(if (selection.size > 1) "Delete shapes" else "Delete shape")
            }
        }
    }
}

/** A button per field that a new shape can be stored in. */
@Composable
private fun AddButtons(fields: List<Pair<ShapeRole, ShapeField>>, add: (ShapeRole, ShapeField) -> Unit) {
    FlowRow(horizontalArrangement = BUTTON_GAPS, verticalArrangement = BUTTON_GAPS) {
        fields.forEach { [role, field] ->
            // the geometry tells the fields of a role apart
            val kind = if (role.fields.size > 1) " ${field.geometry.name.lowercase()}" else ""
            EditorButton(onClick = { add(role, field) }) { Text("+ ${role.name}$kind") }
        }
    }
}

/** The position and size of the [shape] with [bounds] in pixels; empty and disabled without a shape. */
@Composable
private fun BoundsFields(state: EditorState, shape: Shape?, bounds: Bounds?, spriteHeight: Int) {
    val sized = bounds?.takeIf { shape?.geometry != Geometry.POINT }
    // a circle stays round
    val isCircle = shape?.geometry == Geometry.CIRCLE
    val change = { newBounds: Bounds, mergeKey: Any ->
        if (shape != null) state.editing.setShape(shape, state.project.toUnits(newBounds, spriteHeight), mergeKey)
    }

    val onFocusChange = { isFocused: Boolean -> state.isTyping = isFocused }

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        val modifier = Modifier.weight(1f)
        BoundsField("X", bounds?.x, onFocusChange, modifier) { x, key -> bounds?.let { change(it.copy(x = x), key) } }
        BoundsField("Y", bounds?.y, onFocusChange, modifier) { y, key -> bounds?.let { change(it.copy(y = y), key) } }
        BoundsField("Width", sized?.width, onFocusChange, modifier) { width, key ->
            if (sized != null && width > 0f) {
                change(sized.copy(width = width, height = if (isCircle) width else sized.height), key)
            }
        }
        BoundsField("Height", sized?.height, onFocusChange, modifier) { height, key ->
            if (sized != null && height > 0f) {
                change(sized.copy(width = if (isCircle) height else sized.width, height = height), key)
            }
        }
    }
}

/** A number of pixels; disabled without a [value]. */
@Composable
private fun BoundsField(
    label: String,
    value: Float?,
    onFocusChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    onChange: (value: Float, mergeKey: Any) -> Unit,
) {
    Column(modifier) {
        MutedText(label)
        EditorTextField(
            value = value?.toPixelText().orEmpty(),
            description = label,
            onChange = { text, mergeKey ->
                text.toFloatOrNull()?.takeIf { it.isFinite() }?.let { onChange(it, mergeKey) }
            },
            onFocusChange = onFocusChange,
            modifier = Modifier.fillMaxWidth(),
            input = TextInput.NUMBER,
            isEnabled = value != null,
        )
    }
}

@Composable
private fun PanelGroup(title: String, detail: String = "", content: @Composable () -> Unit) {
    Column(
        modifier = Modifier.fillMaxWidth().bottomLine(EditorTheme.colors.line).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            modifier = Modifier.padding(bottom = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(title, fontWeight = FontWeight.SemiBold)
            MutedText(detail)
        }
        content()
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun ShapeRow(state: EditorState, shape: Shape, bounds: Bounds) {
    val (role, geometry) = shape
    ListRow(
        isSelected = shape in state.selection.selected,
        onClick = { state.selection.select(shape) },
        modifier = Modifier
            .fillMaxWidth()
            .height(ROW_HEIGHT)
            .onPointerEvent(PointerEventType.Enter) { state.selection.hovered = shape }
            .onPointerEvent(PointerEventType.Exit) { state.selection.hovered = null },
    ) {
        ShapeSign(role, geometry)
        Text(role.name, Modifier.weight(1f))
        if (geometry != Geometry.POINT) MutedText("${bounds.width.toPixelText()} × ${bounds.height.toPixelText()}")
    }
}

@Composable
private fun BoundsField(label: String, value: Float, modifier: Modifier) {
    Column(modifier) {
        MutedText(label)
        Text(
            text = value.toPixelText(),
            modifier = Modifier.fillMaxWidth().border(1.dp, EditorTheme.colors.line, CORNERS).padding(7.dp),
        )
    }
}

/** This number of pixels with up to two decimals, e.g. `12` or `7.5`. */
internal fun Float.toPixelText(): String = "%.2f".format(Locale.ROOT, this).trimEnd('0').trimEnd('.')
