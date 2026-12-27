package io.github.quillraven.kfgeditor.config

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.quillraven.kfgeditor.project.Category
import io.github.quillraven.kfgeditor.project.KfgProject
import kotlinx.serialization.json.JsonObject
import java.io.File

/** An object of a [category], e.g. a character, read from its config [file]; an edit replaces its [content]. */
public class EditorObject internal constructor(
    internal val category: Category<*>,
    public val file: File,
    internal val isInList: Boolean,
    content: ObjectContent,
    isNew: Boolean = false,
) {
    internal var content by mutableStateOf(content)
    private var savedJson by mutableStateOf(content.json.takeUnless { isNew })

    public val name: String
        get() = content.name
    internal val sprite: String
        get() = content.sprite
    internal val animations: AnimationFrames<Frame>
        get() = content.animations

    /** The types that have an animation, in the order of the editor. */
    internal val animationTypes: List<String>
        get() = category.animations?.types.orEmpty().filter { it in animations }

    internal val shapes: List<Shape>
        get() = content.shapes
    internal val propertyGroups: List<PropertyGroup>
        get() = content.propertyGroups

    internal val isChanged: Boolean
        get() = content.json != savedJson

    internal val isInFile: Boolean
        get() = savedJson != null

    internal fun markRemoved() {
        savedJson = null
    }

    internal fun markSaved() {
        savedJson = content.json
    }

    internal fun has(role: ShapeRole): Boolean = role in content.roles
}

internal class ObjectContent(
    val value: Any,
    val json: JsonObject,
    val name: String,
    val sprite: String,
    val animations: AnimationFrames<Frame>,
    val shapes: List<Shape>,
    val propertyGroups: List<PropertyGroup>,
    val missing: Set<String>,
) {
    val roles: Set<ShapeRole> =
        (animations.values.flatMap { it.values }.flatten().flatMap { it.shapes } + shapes).map { it.role }.toSet()
}

internal class Frame(val sprite: String, val millis: Int, val shapes: List<Shape>)

internal data class ShapeId(val field: String, val index: Int, val isFrameShape: Boolean)

internal class Shape(
    val role: ShapeRole,
    val geometry: Geometry,
    val bounds: Bounds,
    val id: ShapeId,
)

/**
 * A rectangle on a sprite, either in config units, whose origin is the bottom left corner of the sprite, or in pixels,
 * whose origin is the top left corner, see [KfgProject.toPixels]. [x] and [y] are the corner that is closest to the
 * origin on each axis, also of a circle. A point has no size.
 */
internal data class Bounds(val x: Float, val y: Float, val width: Float = 0f, val height: Float = 0f) {
    val area: Float
        get() = width * height

    fun intersects(other: Bounds): Boolean =
        x <= other.x + other.width && other.x <= x + width && y <= other.y + other.height && other.y <= y + height

    fun contains(pointX: Float, pointY: Float, margin: Float = 0f): Boolean =
        pointX in x - margin..x + width + margin && pointY in y - margin..y + height + margin
}
