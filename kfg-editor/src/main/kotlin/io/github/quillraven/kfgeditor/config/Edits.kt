package io.github.quillraven.kfgeditor.config

import io.github.quillraven.kfgeditor.project.Category
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.descriptors.elementNames
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.float
import kotlinx.serialization.json.jsonPrimitive
import kotlin.math.roundToInt

/** The frames of the animation [type] in one [direction]. */
internal data class FrameList(val type: String, val direction: String)

/** This object with the [value] of the [key]; null removes it. */
private fun JsonObject.with(key: String, value: JsonElement?): JsonObject =
    JsonObject(if (value == null) this - key else this + (key to value))

private fun JsonObject.child(key: String): JsonObject = getValue(key) as JsonObject

private fun Category<*>.frames(json: JsonObject, list: FrameList): List<JsonObject> {
    val typeJson = json.child(requireNotNull(animations).fieldName).getValue(list.type)
    // without directions, the type has the frames itself
    val frames = if (list.direction == NO_DIRECTION) typeJson else (typeJson as JsonObject).getValue(list.direction)
    return (frames as JsonArray).map { it as JsonObject }
}

private fun Category<*>.withFrames(json: JsonObject, list: FrameList, frames: List<JsonObject>): JsonObject {
    val field = requireNotNull(animations).fieldName
    val types = json.child(field)
    val value = when (list.direction) {
        NO_DIRECTION -> JsonArray(frames)
        else -> types.child(list.type).with(list.direction, JsonArray(frames))
    }
    return json.with(field, types.with(list.type, value))
}

private fun Category<*>.withFrame(
    json: JsonObject,
    list: FrameList,
    index: Int,
    change: (JsonObject) -> JsonObject,
): JsonObject = withFrames(json, list, frames(json, list).mapIndexed { i, frame ->
    if (i == index) change(frame) else frame
})

/** The field of the [role] that stores shapes of the [geometry] in [field]. */
private fun ShapeRole.fieldOf(geometry: Geometry, field: String): ShapeField =
    fields.first { it.geometry == geometry && it.name == field }

private fun shapeJson(geometry: Geometry, bounds: Bounds, old: JsonObject?): JsonObject {
    val (x, y, width, height) = bounds
    val values = when (geometry) {
        Geometry.POINT -> mapOf("x" to x, "y" to y)
        Geometry.CIRCLE -> mapOf("x" to x + width / 2f, "y" to y + width / 2f, "radius" to width / 2f)
        Geometry.RECT, Geometry.ELLIPSE -> mapOf("x" to x, "y" to y, "width" to width, "height" to height)
    }
    return JsonObject(old.orEmpty() + values.mapValues { JsonPrimitive(it.value) })
}

/** The shape items that the [owner] json stores in the [field], which holds one or a list of them. */
private fun shapeItems(owner: JsonObject, field: String): List<JsonElement> = when (val json = owner[field]) {
    null, JsonNull -> emptyList()
    is JsonArray -> json
    else -> listOf(json)
}

/**
 * The [json] of an object with a shape of the [role] changed: it gets [bounds] in config units, or is removed for
 * null bounds. An [id] without an existing shape adds one. Returns null if the shape cannot be edited.
 */
internal fun <T : Any> Category<T>.withShape(
    json: JsonObject,
    role: ShapeRole,
    geometry: Geometry,
    id: ShapeId,
    bounds: Bounds?,
    list: FrameList?,
    frameIdx: Int,
): JsonObject? {
    val field = role.fieldOf(geometry, id.field)
    if (field.locate != null) return withLocatedShape(json, field, id, bounds, list, frameIdx)

    fun change(owner: JsonObject): JsonObject {
        val items = shapeItems(owner, id.field).toMutableList()
        val old = items.getOrNull(id.index) as JsonObject?
        val item = bounds?.let { shapeJson(geometry, it, old) }
        when {
            item == null -> items.removeAt(id.index)
            old == null -> items.add(item)
            else -> items[id.index] = item
        }
        return owner.with(id.field, if (field.isList) JsonArray(items) else items.firstOrNull())
    }
    return if (id.isFrameShape) withFrame(json, requireNotNull(list), frameIdx, ::change) else change(json)
}

/** Changes a shape that the game stores itself, see [ShapeRoleBuilder]. */
private fun <T : Any> Category<T>.withLocatedShape(
    json: JsonObject,
    field: ShapeField,
    id: ShapeId,
    bounds: Bounds?,
    list: FrameList?,
    frameIdx: Int,
): JsonObject? {
    val store = field.store ?: return null
    val animation = list?.type ?: return null
    // a located field of the frame class would need the frame's serializer
    if (id.isFrameShape && field.owner != serializer.descriptor) return null

    val value = Json.decodeFromJsonElement(serializer, json)

    @Suppress("UNCHECKED_CAST")
    val changed = store(value, animation, frameIdx, bounds) as T? ?: return null
    return Json.encodeToJsonElement(serializer, changed) as JsonObject
}

/**
 * The [json] with the [copies] in the fields that they come from, and the ids of the pasted ones. They replace the
 * [present] shapes of these fields. Copies that cannot be here are left out.
 */
internal fun <T : Any> Category<T>.withPastedShapes(
    json: JsonObject,
    copies: List<Shape>,
    present: List<Shape>,
    list: FrameList?,
    frameIdx: Int,
): Pair<JsonObject, Set<ShapeId>> {
    var result = json
    val ids = mutableSetOf<ShapeId>()

    fun change(shape: Shape, id: ShapeId, bounds: Bounds?): Boolean {
        val changed = withShape(result, shape.role, shape.geometry, id, bounds, list, frameIdx) ?: return false
        result = changed
        return true
    }

    copies.groupBy { it.id.field to it.id.isFrameShape }.values.forEach { sameField ->
        val (field, isFrameShape) = sameField.first().id
        // a shape that the game stores itself is replaced by setting it
        val isLocated = sameField.first().role.fields.any { it.name == field && it.locate != null }
        if (!isLocated) {
            present.filter { it.id.field == field && it.id.isFrameShape == isFrameShape }
                .sortedByDescending { it.id.index }
                .forEach { change(it, it.id, bounds = null) }
        }
        sameField.forEachIndexed { index, copy ->
            val id = copy.id.copy(index = index)
            if (change(copy, id, copy.bounds)) ids += id
        }
    }
    return result to ids
}

/** Gives every frame of the [list] the frame shapes of the frame [source]. */
internal fun Category<*>.withShapesOnAllFrames(json: JsonObject, list: FrameList, source: Int): JsonObject {
    val fields = frameShapeFields()
    val frames = frames(json, list)
    return withFrames(json, list, frames.map { frame ->
        fields.fold(frame) { result, (name) -> result.with(name, frames[source][name]) }
    })
}

private fun Category<*>.frameShapeFields(): List<ShapeField> {
    val descriptor = requireNotNull(animations).frameDescriptor
    return shapeRoles.flatMap { it.fields }.filter { it.owner == descriptor && it.locate == null }
}

/** Moves the frame at [from] to the index [to]. */
internal fun Category<*>.withMovedFrame(json: JsonObject, list: FrameList, from: Int, to: Int): JsonObject {
    val frames = frames(json, list).toMutableList()
    frames.add(to, frames.removeAt(from))
    return withFrames(json, list, frames)
}

/** Repeats the frame at [index], with its shapes, right after it. */
internal fun Category<*>.withDuplicatedFrame(json: JsonObject, list: FrameList, index: Int): JsonObject {
    val frames = frames(json, list).toMutableList()
    frames.add(index + 1, frames[index])
    return withFrames(json, list, frames)
}

internal fun Category<*>.withoutFrame(json: JsonObject, list: FrameList, index: Int): JsonObject =
    withFrames(json, list, frames(json, list).filterIndexed { i, _ -> i != index })

/** Shows the image of [newFrame] on the frame at [index], which keeps its length and shapes. */
internal fun Category<*>.withImage(json: JsonObject, list: FrameList, index: Int, newFrame: JsonObject): JsonObject {
    val seconds = requireNotNull(animations).secondsName
    return withFrame(json, list, index) { frame -> JsonObject(frame + (newFrame - seconds)) }
}

/** Inserts the [frame] right after the one at [index]. */
internal fun Category<*>.withInsertedFrame(
    json: JsonObject,
    list: FrameList,
    index: Int,
    frame: JsonObject,
): JsonObject {
    val frames = frames(json, list).toMutableList()
    frames.add(index + 1, frame)
    return withFrames(json, list, frames)
}

/** Adds the animation [type] with these frames by direction; types and directions stay in the order of their enums. */
internal fun Category<*>.withAnimation(
    json: JsonObject,
    type: String,
    frames: Map<String, List<JsonObject>>,
): JsonObject {
    val field = requireNotNull(animations).fieldName
    val descriptor = serializer.descriptor
    val map = descriptor.getElementDescriptor(descriptor.getElementIndex(field))
    val value = if (NO_DIRECTION in frames) {
        JsonArray(frames.getValue(NO_DIRECTION))
    } else {
        inEnumOrder(frames.mapValues { JsonArray(it.value) }, map.getElementDescriptor(1).getElementDescriptor(0))
    }
    val types = (json[field] as JsonObject? ?: JsonObject(emptyMap())).with(type, value)
    return json.with(field, inEnumOrder(types, map.getElementDescriptor(0)))
}

/** The frames of the animation [type] by direction. */
internal fun Category<*>.framesByDirection(
    json: JsonObject,
    type: String,
    directions: Set<String>,
): Map<String, List<JsonObject>> = directions.associateWith { frames(json, FrameList(type, it)) }

private fun inEnumOrder(values: Map<String, JsonElement>, keys: SerialDescriptor): JsonObject =
    JsonObject(keys.elementNames.mapNotNull { name -> values[name]?.let { name to it } }.toMap())

/** Sets the length of the frame at [index], or of all frames for a null index. */
internal fun Category<*>.withFrameMillis(json: JsonObject, list: FrameList, index: Int?, millis: Int): JsonObject {
    val name = requireNotNull(animations).secondsName
    return withFrames(json, list, frames(json, list).mapIndexed { i, frame ->
        if (index == null || i == index) frame.with(name, JsonPrimitive(millis / 1000f)) else frame
    })
}

/**
 * Changes the length of all frames to [total] milliseconds, keeping their proportions as far as every frame gets at
 * least one. [total] must not be less than the number of frames.
 */
internal fun Category<*>.withTotalMillis(json: JsonObject, list: FrameList, total: Int): JsonObject {
    val name = requireNotNull(animations).secondsName
    val frames = frames(json, list)
    val old = frames.map { (it.getValue(name).jsonPrimitive.float * 1000f).roundToInt() }
    val sum = old.sum().coerceAtLeast(1)
    var before = 0
    var scaledBefore = 0
    return withFrames(json, list, frames.mapIndexed { index, frame ->
        before += old[index]
        // rounding the running total keeps the sum exact
        val scaled = (before.toLong() * total / sum).toInt()
            .coerceIn(scaledBefore + 1, total - (frames.lastIndex - index))
        val millis = scaled - scaledBefore
        scaledBefore = scaled
        frame.with(name, JsonPrimitive(millis / 1000f))
    })
}

/**
 * The [json] with the [value] of the property at [path]; null removes it, so that it has its default. The keys of a map
 * stay in the order of their enum.
 */
internal fun Category<*>.withProperty(json: JsonObject, path: PropertyPath, value: JsonElement?): JsonObject {
    val (field, key) = path
    if (key == null) return json.with(field, value)

    val descriptor = serializer.descriptor
    val map = (json[field] as JsonObject? ?: JsonObject(emptyMap())).with(key, value)
    val keys = descriptor.getElementDescriptor(descriptor.getElementIndex(field)).getElementDescriptor(0)
    return json.with(field, inEnumOrder(map, keys))
}
