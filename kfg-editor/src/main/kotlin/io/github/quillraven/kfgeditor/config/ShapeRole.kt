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

/** The kinds of shapes. A [POINT] has no size. */
enum class Geometry { RECT, CIRCLE, ELLIPSE, POINT }

/**
 * A kind of shape with a meaning in the game, e.g. a hitbox, created with [shape].
 *
 * It is drawn per frame if its fields belong to the frame class, otherwise per object.
 */
class ShapeRole internal constructor(val name: String, val color: Color, internal val fields: List<ShapeField>)

@PublishedApi
internal class ShapeField(
    val geometry: Geometry,
    val owner: SerialDescriptor,
    val name: String,
    val locate: ((owner: Any, animation: String, frameIdx: Int) -> List<Bounds>)? = null,
    val store: ((owner: Any, animation: String, frameIdx: Int, bounds: Bounds?) -> Any?)? = null,
) {
    val isList: Boolean
        get() = owner.getElementDescriptor(owner.getElementIndex(name)).kind == StructureKind.LIST
}

/**
 * Returns a [ShapeRole] called [name], drawn in [color], with the config fields added in [build].
 *
 * @throws IllegalArgumentException if [build] adds no field.
 */
fun shape(name: String, color: Color, build: ShapeRoleBuilder.() -> Unit): ShapeRole {
    val fields = ShapeRoleBuilder().apply(build).fields
    require(fields.isNotEmpty()) { "Shape '$name' needs at least one config field" }
    return ShapeRole(name, color, fields)
}

/**
 * Builder of a [ShapeRole], see [shape].
 *
 * Each function adds a config field that stores shapes, in config units with the
 * origin at the bottom left of the sprite.
 * By default, the field holds one object or a list of objects with the properties named at the function.
 *
 * For any other format, pass `locate` and, to allow editing, `store`:
 * - `locate` returns the shapes on frame `frameIdx` of `animation`.
 * - `store` returns a copy of `owner` with the shape set to `bounds`, or removed if `bounds` is `null`. It returns
 * `null` if the frame cannot have the shape.
 *
 * `owner` is the frame for fields of the frame class, otherwise the object. Shapes of a frame class field with a custom
 * format cannot be edited.
 */
@KfgDsl
class ShapeRoleBuilder internal constructor() {
    @PublishedApi
    internal val fields = mutableListOf<ShapeField>()

    /** Adds [field] as rectangles with `x`, `y` (bottom left), `width` and `height`. */
    inline fun <reified T : Any> rect(
        field: KProperty1<T, *>,
        noinline store: ((owner: T, animation: String, frameIdx: Int, bounds: Bounds?) -> T?)? = null,
        noinline locate: ((owner: T, animation: String, frameIdx: Int) -> List<Bounds>)? = null,
    ) = add(Geometry.RECT, field, locate, store)

    /** Adds [field] as ellipses with `x`, `y` (bottom left), `width` and `height`. */
    inline fun <reified T : Any> ellipse(
        field: KProperty1<T, *>,
        noinline store: ((owner: T, animation: String, frameIdx: Int, bounds: Bounds?) -> T?)? = null,
        noinline locate: ((owner: T, animation: String, frameIdx: Int) -> List<Bounds>)? = null,
    ) = add(Geometry.ELLIPSE, field, locate, store)

    /** Adds [field] as circles with `x`, `y` (center) and `radius`. */
    inline fun <reified T : Any> circle(
        field: KProperty1<T, *>,
        noinline store: ((owner: T, animation: String, frameIdx: Int, bounds: Bounds?) -> T?)? = null,
        noinline locate: ((owner: T, animation: String, frameIdx: Int) -> List<Bounds>)? = null,
    ) = add(Geometry.CIRCLE, field, locate, store)

    /** Adds [field] as points with `x` and `y`. */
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
