package io.github.quillraven.kfgeditor.config

import androidx.compose.runtime.mutableStateListOf
import io.github.quillraven.kfgeditor.project.Category
import io.github.quillraven.kfgeditor.project.KfgProject
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import java.io.File
import java.io.IOException
import java.nio.file.FileSystems

/** The [objects] of a project and the [problems] found while reading them, see [load]. */
public class LoadedProject internal constructor(
    internal val project: KfgProject,
    objects: List<EditorObject>,
    public val problems: List<String>,
) {
    private val all = mutableStateListOf<EditorObject>().apply { addAll(objects) }
    public val objects: List<EditorObject>
        get() = all

    private val gone = mutableStateListOf<EditorObject>()

    /** The removed objects that are still in their files. */
    internal val removed: List<EditorObject>
        get() = gone.filter { it.isInFile }

    internal fun add(obj: EditorObject, index: Int = all.size) {
        gone.remove(obj)
        all.add(index.coerceAtMost(all.size), obj)
    }

    internal fun remove(obj: EditorObject) {
        if (all.remove(obj)) gone.add(obj)
    }
}

/**
 * Reads the objects of all categories.
 *
 * A file that cannot be read is reported in [LoadedProject.problems] instead.
 */
public fun KfgProject.load(): LoadedProject {
    val problems = mutableListOf<String>()
    fun skip(file: File, reason: Exception): List<EditorObject> {
        problems += "${file.name}: ${reason.message}"
        return emptyList()
    }

    val objects = categories.flatMap { category ->
        category.files(cfgDir).flatMap { file ->
            try {
                category.readFile(file)
            } catch (e: IllegalArgumentException) {
                skip(file, e)
            } catch (e: IOException) {
                skip(file, e)
            }
        }
    }
    // a typed name is the key of its object, so the game cannot tell two of the same name apart
    objects.filter { it.category.nameField != null }
        .groupBy { it.category to it.name }
        .filterValues { it.size > 1 }
        .keys
        .forEach { [category, name] -> problems += "${category.name}: several objects are called $name" }
    return LoadedProject(this, objects, problems)
}

/** Returns the files in [cfgDir] that match the patterns of this category, sorted by name. */
internal fun Category<*>.files(cfgDir: File): List<File> {
    val matchers = filePatterns.map { FileSystems.getDefault().getPathMatcher("glob:$it") }
    return cfgDir.walkTopDown()
        .filter { file -> file.isFile && matchers.any { it.matches(file.relativeTo(cfgDir).toPath()) } }
        .sortedBy { it.name }
        .toList()
}

/** The objects of the [file], which holds one object or a list of them. */
private fun <T : Any> Category<T>.readFile(file: File): List<EditorObject> {
    val json = Json.parseToJsonElement(file.readText())
    val items = json as? JsonArray ?: listOf(json)
    return items.map { EditorObject(this, file, isInList = json is JsonArray, read(file, it)) }
}

/**
 * The content of an object of the [file] with this [source] json. Its [ObjectContent.json] is the one that saving
 * writes, without default values. Required values that the user can enter may be [missing][ObjectContent.missing].
 * Otherwise, it fails with an [IllegalArgumentException] if the config class cannot have it.
 */
internal fun <T : Any> Category<T>.read(file: File, source: JsonElement): ObjectContent {
    val missing = (source as? JsonObject)?.let(properties::placeholders)?.keys.orEmpty()
    val value = decode(source)
    val json = JsonObject(Json.encodeToJsonElement(serializer, value) as JsonObject - missing)
    val fullJson = JsonObject(jsonWithDefaults.encodeToJsonElement(serializer, value) as JsonObject - missing)
    val frames = animations?.read(value, json, shapeRoles).orEmpty()
    val sprite = frames.values.flatMap { it.values }.flatten().firstOrNull()?.sprite
        ?: requireNotNull(stillSpriteOf?.invoke(value)) { "An object has neither an animation nor a still sprite" }
    return ObjectContent(
        value = value,
        json = json,
        name = nameOf?.invoke(value) ?: file.nameWithoutExtension,
        sprite = sprite,
        animations = frames,
        shapes = shapeRoles.flatMap { it.readShapes(json, serializer.descriptor, isFrameShape = false) },
        propertyGroups = properties.read(json, fullJson),
        missing = missing,
    )
}

/** The value of this [json], with placeholders for required values that the user still has to enter. */
internal fun <T : Any> Category<T>.decode(json: JsonElement): T {
    val complete = if (json is JsonObject) JsonObject(properties.placeholders(json) + json) else json
    return Json.decodeFromJsonElement(serializer, complete)
}

private val jsonWithDefaults = Json { encodeDefaults = true }
