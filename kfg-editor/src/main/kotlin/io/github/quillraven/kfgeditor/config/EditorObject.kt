package io.github.quillraven.kfgeditor.config

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.quillraven.kfgeditor.project.Category
import io.github.quillraven.kfgeditor.project.KfgProject
import kotlinx.serialization.json.JsonObject
import java.io.File

/** An object of a [category], e.g. a character, read from its config [file]; an edit replaces its [content]. */
class EditorObject internal constructor(
    val category: Category<*>,
    val file: File,
    /** Whether the file holds a list of objects. */
    internal val isInList: Boolean,
    content: ObjectContent,
    isNew: Boolean = false,
) {
    internal var content by mutableStateOf(content)
    private var savedJson by mutableStateOf(content.json.takeUnless { isNew })

    val name: String
        get() = content.name
    val sprite: String
        get() = content.sprite
    val animations: AnimationFrames<Frame>
        get() = content.animations

    /** The shapes of the whole object; the ones of a single frame are in [Frame.shapes]. */
    val shapes: List<Shape>
        get() = content.shapes
    val propertyGroups: List<PropertyGroup>
        get() = content.propertyGroups

    /** Whether the object differs from the one in its file. */
    internal val isChanged: Boolean
        get() = content.json != savedJson

    internal fun markSaved() {
        savedJson = content.json
    }

    /** Whether the object or one of its frames has a shape of the [role]. */
    internal fun has(role: ShapeRole): Boolean = role in content.roles
}

/** Everything that is read from the config [json] of an object. */
internal class ObjectContent(
    /** The decoded [json], an instance of the config class of the category. */
    val value: Any,
    val json: JsonObject,
    val name: String,
    /** The sprite that stands for the object: its still image or a frame of its first animation. */
    val sprite: String,
    val animations: AnimationFrames<Frame>,
    val shapes: List<Shape>,
    val propertyGroups: List<PropertyGroup>,
) {
    val roles: Set<ShapeRole> =
        (animations.values.flatMap { it.values }.flatten().flatMap { it.shapes } + shapes).map { it.role }.toSet()
}

/** A frame that shows [sprite], a file of the sprite folder without its extension, for [millis]. */
class Frame internal constructor(val sprite: String, val millis: Int, val shapes: List<Shape>)

/**
 * Where the config stores a shape: the item [index] of the [field] of the object or, for a [isFrameShape], of its
 * frame. It stays the same when the shape is edited.
 */
internal data class ShapeId(val field: String, val index: Int, val isFrameShape: Boolean)

/** A shape on a sprite, with its [bounds] in config units. */
class Shape internal constructor(
    val role: ShapeRole,
    val geometry: Geometry,
    val bounds: Bounds,
    internal val id: ShapeId,
)

/**
 * A rectangle on a sprite, either in config units, whose origin is the bottom left corner of the sprite, or in pixels,
 * whose origin is the top left corner, see [KfgProject.toPixels]. [x] and [y] are the corner that is closest to the
 * origin on each axis, also of a circle. A point has no size.
 */
data class Bounds(val x: Float, val y: Float, val width: Float = 0f, val height: Float = 0f) {
    val area: Float
        get() = width * height

    /** Whether the two have a common point. */
    fun intersects(other: Bounds): Boolean =
        x <= other.x + other.width && other.x <= x + width && y <= other.y + other.height && other.y <= y + height

    /** Whether the position is in the bounds or at most [margin] away from them on each axis. */
    fun contains(pointX: Float, pointY: Float, margin: Float = 0f): Boolean =
        pointX in x - margin..x + width + margin && pointY in y - margin..y + height + margin
}
