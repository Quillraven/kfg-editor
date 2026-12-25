package io.github.quillraven.kfgeditor.config

import androidx.compose.ui.graphics.Color
import io.github.quillraven.kfgeditor.project.KfgDsl
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.descriptors.StructureKind
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.float
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.serializer
import kotlin.reflect.KProperty1

/** The shapes that the editor can draw. A [POINT] has bounds without a size. */
enum class Geometry { RECT, CIRCLE, ELLIPSE, POINT }

/**
 * What a shape means in the game, e.g. a hitbox, and which config fields store it, see [shape]. A role is a frame shape
 * or an object shape, depending on the class that owns its fields.
 */
class ShapeRole internal constructor(val name: String, val color: Color, internal val fields: List<ShapeField>)

/** The field [name] of the config class [owner] that stores the shapes of a [geometry]. */
@PublishedApi
internal class ShapeField(
    val geometry: Geometry,
    val owner: SerialDescriptor,
    val name: String,
    val locate: ((owner: Any, animation: String, frameIdx: Int) -> List<Bounds>)? = null,
    val store: ((owner: Any, animation: String, frameIdx: Int, bounds: Bounds?) -> Any?)? = null,
) {
    /** Whether the field holds several shapes. */
    val isList: Boolean
        get() = owner.getElementDescriptor(owner.getElementIndex(name)).kind == StructureKind.LIST
}

/** Defines a shape role called [name] that the editor draws in this [color]. */
fun shape(name: String, color: Color, build: ShapeRoleBuilder.() -> Unit): ShapeRole {
    val fields = ShapeRoleBuilder().apply(build).fields
    require(fields.isNotEmpty()) { "Shape '$name' needs at least one config field" }
    return ShapeRole(name, color, fields)
}

/**
 * The config fields of a shape role. Without `locate`, the shapes are read from the JSON of the field, in the format that
 * each method describes. With `locate`, a game can store them in any format: it is called for every frame `frameIdx` of
 * every `animation` and returns the shapes on it in config units. `owner` is the frame for a field of a frame class,
 * otherwise the object. Such a shape can only be edited with `store`: it returns the owner with the shape at `bounds`,
 * without it if `bounds` is null, or null if it cannot have the shape on this frame.
 */
@KfgDsl
class ShapeRoleBuilder internal constructor() {
    @PublishedApi
    internal val fields = mutableListOf<ShapeField>()

    /** By default, [field] holds one or a list of objects with `x`, `y` (bottom left), `width` and `height`. */
    inline fun <reified T : Any> rect(
        field: KProperty1<T, *>,
        noinline store: ((owner: T, animation: String, frameIdx: Int, bounds: Bounds?) -> T?)? = null,
        noinline locate: ((owner: T, animation: String, frameIdx: Int) -> List<Bounds>)? = null,
    ) = add(Geometry.RECT, field, locate, store)

    /** By default, [field] holds one or a list of objects with `x`, `y` (bottom left), `width` and `height`. */
    inline fun <reified T : Any> ellipse(
        field: KProperty1<T, *>,
        noinline store: ((owner: T, animation: String, frameIdx: Int, bounds: Bounds?) -> T?)? = null,
        noinline locate: ((owner: T, animation: String, frameIdx: Int) -> List<Bounds>)? = null,
    ) = add(Geometry.ELLIPSE, field, locate, store)

    /** By default, [field] holds one or a list of objects with `x`, `y` (center) and `radius`. */
    inline fun <reified T : Any> circle(
        field: KProperty1<T, *>,
        noinline store: ((owner: T, animation: String, frameIdx: Int, bounds: Bounds?) -> T?)? = null,
        noinline locate: ((owner: T, animation: String, frameIdx: Int) -> List<Bounds>)? = null,
    ) = add(Geometry.CIRCLE, field, locate, store)

    /** By default, [field] holds one or a list of objects with `x` and `y`. */
    inline fun <reified T : Any> point(
        field: KProperty1<T, *>,
        noinline store: ((owner: T, animation: String, frameIdx: Int, bounds: Bounds?) -> T?)? = null,
        noinline locate: ((owner: T, animation: String, frameIdx: Int) -> List<Bounds>)? = null,
    ) = add(Geometry.POINT, field, locate, store)

    @PublishedApi
    internal inline fun <reified T : Any> add(
        geometry: Geometry,
        field: KProperty1<T, *>,
        noinline locate: ((owner: T, animation: String, frameIdx: Int) -> List<Bounds>)?,
        noinline store: ((owner: T, animation: String, frameIdx: Int, bounds: Bounds?) -> T?)?,
    ) {
        val anyLocate = locate?.let {
            { owner: Any, animation: String, frameIdx: Int -> it(owner as T, animation, frameIdx) }
        }
        val anyStore = store?.let {
            { owner: Any, animation: String, frameIdx: Int, bounds: Bounds? ->
                it(owner as T, animation, frameIdx, bounds)
            }
        }
        fields += ShapeField(geometry, serializer<T>().descriptor, field.name, anyLocate, anyStore)
    }
}

/** The shapes of this role that the config object [json] of the class [owner] stores. */
internal fun ShapeRole.readShapes(json: JsonObject, owner: SerialDescriptor, isFrameShape: Boolean): List<Shape> =
    fields
        .filter { it.owner == owner && it.locate == null }
        .flatMap { field ->
            val (geometry, name) = field
            json[name].items().mapIndexed { index, item ->
                Shape(this, geometry, toBounds(geometry, item), ShapeId(name, index, isFrameShape))
            }
        }

private fun JsonElement?.items(): List<JsonObject> = when (this) {
    null, JsonNull -> emptyList()
    is JsonArray -> map { it as JsonObject }
    else -> listOf(this as JsonObject)
}

private fun ShapeRole.toBounds(geometry: Geometry, json: JsonObject): Bounds {
    fun value(key: String): Float =
        requireNotNull(json[key]) { "A $geometry of '$name' has no '$key'" }.jsonPrimitive.float

    val x = value("x")
    val y = value("y")
    return when (geometry) {
        Geometry.POINT -> Bounds(x, y)
        Geometry.CIRCLE -> value("radius").let { Bounds(x - it, y - it, it * 2f, it * 2f) }
        Geometry.RECT, Geometry.ELLIPSE -> Bounds(x, y, value("width"), value("height"))
    }
}
