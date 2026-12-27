package io.github.quillraven.kfgeditor.config

import io.github.quillraven.kfgeditor.project.KfgDsl
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.descriptors.SerialKind
import kotlinx.serialization.descriptors.StructureKind
import kotlinx.serialization.descriptors.elementDescriptors
import kotlinx.serialization.descriptors.elementNames
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlin.reflect.KProperty1

/** The properties of an object that a category groups under a [name]; [isOther] for the ones that it does not group. */
internal class PropertyGroup(val name: String, val isOther: Boolean, val properties: List<Property>)

/**
 * The [value] of a config field of the class [type], or of the entry [name] of a map field. If the file does not have
 * it, it is the default value and not [isSet]. A field without a default value [isRequired], unless it can be null.
 */
internal class Property(
    val name: String,
    val type: SerialDescriptor,
    val value: JsonElement?,
    val isSet: Boolean,
    val path: PropertyPath,
    val options: List<String>?,
    val isRequired: Boolean,
)

/** A config [field], or a single [key] of a map with an enum as key. */
internal data class PropertyPath(val field: String, val key: String? = null) {
    fun valueIn(json: JsonObject): JsonElement? {
        val value = json[field]
        return if (key == null) value else (value as? JsonObject)?.get(key)
    }
}

internal class PropertyLayout(
    private val owner: SerialDescriptor,
    private val groups: Map<String, List<PropertyPath>>,
    private val others: List<PropertyPath>,
    private val options: Map<String, List<String>>,
) {
    /** The groups of an object with its [fileJson], and with its [fullJson] that has the default values, too. */
    fun read(fileJson: JsonObject, fullJson: JsonObject): List<PropertyGroup> {
        val listed = groups.map { [name, paths] ->
            PropertyGroup(name, isOther = false, paths.map { it.read(fileJson, fullJson) })
        }
        val other = others.map { it.read(fileJson, fullJson) }
        return if (other.isEmpty()) listed else listed + PropertyGroup("Other", isOther = true, other)
    }

    private fun PropertyPath.read(fileJson: JsonObject, fullJson: JsonObject): Property {
        val fieldType = owner.fieldType(field)
        return Property(
            name = key ?: field,
            type = if (key == null) fieldType else fieldType.getElementDescriptor(1),
            value = valueIn(fullJson),
            isSet = valueIn(fileJson) != null,
            path = this,
            options = options[field],
            isRequired = key == null && owner.isRequired(field),
        )
    }

    /**
     * Values for the required fields that the [json] of an object does not have, so that the config class can be created
     * before the user enters them. Only fields that the user can enter get one.
     */
    fun placeholders(json: JsonObject): JsonObject = JsonObject(
        (groups.values.flatten() + others)
            .filter { it.key == null && it.field !in json && owner.isRequired(it.field) }
            .filter { owner.fieldType(it.field).isEnterable }
            .associate { it.field to owner.fieldType(it.field).placeholder() },
    )
}

/**
 * Builder of a property group of the class [T], see
 * [CategoryBuilder.group][io.github.quillraven.kfgeditor.project.CategoryBuilder.group].
 */
@KfgDsl
public class GroupBuilder<T> internal constructor(private val owner: SerialDescriptor) {
    internal val paths = mutableListOf<PropertyPath>()

    /**
     * Adds this property to the group.
     *
     * A map with enum keys and primitive or enum values adds one property per key.
     */
    public operator fun KProperty1<T, *>.unaryPlus() {
        paths += owner.pathsOf(name)
    }

    /** Adds one property to the group for each of the [keys] of the field [map], in this order. */
    public fun <K : Enum<K>> keys(map: KProperty1<T, Map<K, *>>, vararg keys: K) {
        paths += owner.pathsOf(map.name, keys.asList())
    }
}

private fun SerialDescriptor.isRequired(field: String): Boolean =
    !isElementOptional(getElementIndex(field)) && !fieldType(field).isNullable

/** Whether the user can enter a value of this type into a single field. */
internal val SerialDescriptor.isEnterable: Boolean
    get() = !isNullable && when (kind) {
        PrimitiveKind.STRING, PrimitiveKind.BOOLEAN, SerialKind.ENUM -> true
        PrimitiveKind.INT, PrimitiveKind.LONG, PrimitiveKind.FLOAT, PrimitiveKind.DOUBLE -> true
        else -> false
    }

private fun SerialDescriptor.placeholder(): JsonPrimitive = when (kind) {
    PrimitiveKind.STRING -> JsonPrimitive("")
    PrimitiveKind.BOOLEAN -> JsonPrimitive(false)
    SerialKind.ENUM -> JsonPrimitive(getElementName(0))
    else -> JsonPrimitive(1)
}

internal fun SerialDescriptor.allPaths(): List<PropertyPath> = elementNames.flatMap(::pathsOf)

internal fun SerialDescriptor.pathsOf(field: String): List<PropertyPath> {
    val type = fieldType(field)
    if (type.kind != StructureKind.MAP) return listOf(PropertyPath(field))

    val [keyType, valueType] = type.elementDescriptors.toList()
    val isSingleValue = valueType.kind is PrimitiveKind || valueType.kind == SerialKind.ENUM
    return when {
        keyType.kind == SerialKind.ENUM && isSingleValue -> keyType.elementNames.map { PropertyPath(field, it) }
        else -> listOf(PropertyPath(field))
    }
}

internal fun SerialDescriptor.pathsOf(field: String, keys: List<Enum<*>>): List<PropertyPath> {
    val keyType = fieldType(field).getElementDescriptor(0)
    return keys.map { PropertyPath(field, keyType.serialName(it)) }
}

/** The name of the [entry] in the config, which `@SerialName` can change. The receiver describes its enum. */
@PublishedApi
internal fun SerialDescriptor.serialName(entry: Enum<*>): String = getElementName(entry.ordinal)

/**
 * The type of the [field], a Kotlin property name. Fails with an [IllegalArgumentException] if the config does not have
 * it, also because of a `@SerialName`, which a property reference does not know.
 */
internal fun SerialDescriptor.fieldType(field: String): SerialDescriptor {
    val index = elementNames.indexOf(field)
    require(index >= 0) { "$serialName has no serialized field '$field'. It must not have a @SerialName" }
    return getElementDescriptor(index)
}
