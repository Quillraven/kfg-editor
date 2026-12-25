package io.github.quillraven.kfgeditor.config

import androidx.compose.ui.graphics.Color
import io.github.quillraven.kfgeditor.project.KfgDsl
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.descriptors.StructureKind
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.float
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.serializer
import kotlin.reflect.KProperty1

/** The kinds of shapes. A [POINT] has no size. */
@PublishedApi
internal enum class Geometry { RECT, CIRCLE, ELLIPSE, POINT }

/**
 * A kind of shape with a meaning in the game, e.g. a hitbox, created with [shape].
 *
 * It is drawn per frame if its fields belong to the frame class, otherwise per object.
 */
public class ShapeRole internal constructor(
    internal val name: String,
    internal val color: Color,
    internal val fields: List<ShapeField>,
)

@PublishedApi
internal class ShapeField(val geometry: Geometry, val owner: SerialDescriptor, val name: String) {
    val isList: Boolean = owner.fieldType(name).kind == StructureKind.LIST
}

/**
 * Returns a [ShapeRole] called [name], drawn in [color], with the config fields added in [build].
 *
 * @throws IllegalArgumentException if [build] adds no field.
 */
public fun shape(name: String, color: Color, build: ShapeRoleBuilder.() -> Unit): ShapeRole {
    val fields = ShapeRoleBuilder().apply(build).fields
    require(fields.isNotEmpty()) { "Shape '$name' needs at least one config field" }
    return ShapeRole(name, color, fields)
}

/**
 * Builder of a [ShapeRole], see [shape].
 *
 * Each function adds a config field of the object or of its frame class that stores shapes, in config units with the
 * origin at the bottom left of the sprite. The field holds one object or a list of objects with the properties named at
 * the function.
 */
@KfgDsl
public class ShapeRoleBuilder internal constructor() {
    @PublishedApi
    internal val fields: MutableList<ShapeField> = mutableListOf<ShapeField>()

    /** Adds [field] as rectangles with `x`, `y` (bottom left), `width` and `height`. */
    public inline fun <reified T : Any> rect(field: KProperty1<T, *>): Unit = add(Geometry.RECT, field)

    /** Adds [field] as ellipses with `x`, `y` (bottom left), `width` and `height`. */
    public inline fun <reified T : Any> ellipse(field: KProperty1<T, *>): Unit = add(Geometry.ELLIPSE, field)

    /** Adds [field] as circles with `x`, `y` (center) and `radius`. */
    public inline fun <reified T : Any> circle(field: KProperty1<T, *>): Unit = add(Geometry.CIRCLE, field)

    /** Adds [field] as points with `x` and `y`. */
    public inline fun <reified T : Any> point(field: KProperty1<T, *>): Unit = add(Geometry.POINT, field)

    @PublishedApi
    internal inline fun <reified T : Any> add(geometry: Geometry, field: KProperty1<T, *>) {
        fields += ShapeField(geometry, serializer<T>().descriptor, field.name)
    }
}

internal fun ShapeRole.readShapes(json: JsonObject, owner: SerialDescriptor, isFrameShape: Boolean): List<Shape> =
    fields
        .filter { it.owner == owner }
        .flatMap { field ->
            val (geometry, name) = field
            items(json, name).mapIndexed { index, item ->
                Shape(this, geometry, toBounds(geometry, item), ShapeId(name, index, isFrameShape))
            }
        }

/** The shapes in the [field] of the [owner], an object or a frame. */
internal fun ShapeRole.items(owner: JsonObject, field: String): List<JsonObject> {
    val items = when (val json = owner[field]) {
        null, JsonNull -> emptyList()
        is JsonArray -> json
        else -> listOf(json)
    }
    return items.map { item ->
        requireNotNull(item as? JsonObject) { "The field '$field' of shape '$name' does not hold objects" }
    }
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
