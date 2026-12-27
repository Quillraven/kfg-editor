package io.github.quillraven.kfgeditor.config

import io.github.quillraven.kfgeditor.project.Category
import io.github.quillraven.kfgeditor.project.KfgProject
import io.github.quillraven.kfgeditor.project.SpriteSize
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption

private val fileJson = Json { prettyPrint = true }

/**
 * Applies all derivations and writes the files with changed or removed objects.
 *
 * A file without objects is deleted, unless it holds a list, which is kept empty.
 *
 * @throws IllegalArgumentException if a required value is missing or a value cannot be derived. Nothing is
 * written then.
 */
public fun LoadedProject.save() {
    objects.forEach { obj ->
        val (missing) = obj.content
        require(missing.isEmpty()) { "${obj.name}: ${missing.joinToString { "'$it'" }} is required" }
    }
    val derived = objects.groupBy { it.category }.flatMap { [category, objects] -> category.derive(objects, project) }
    derived.forEach { [obj, content] -> obj.content = content }

    val gone = removed.groupBy { it.file }
    val byFile = objects.groupBy { it.file }
    (byFile.keys + gone.keys).forEach { file ->
        val inFile = byFile[file].orEmpty()
        if (file !in gone && inFile.none { it.isChanged }) return@forEach

        when {
            inFile.isNotEmpty() -> inFile.first().category.write(file, inFile)
            gone.getValue(file).first().isInList -> file.writeText("[]")
            else -> Files.deleteIfExists(file.toPath())
        }
        inFile.forEach { it.markSaved() }
        gone[file]?.forEach { it.markRemoved() }
    }
}

private fun <T : Any> Category<T>.derive(
    objects: List<EditorObject>,
    project: KfgProject,
): List<Pair<EditorObject, ObjectContent>> {
    return objects.mapNotNull { obj ->
        val value = valueOf(obj.content)
        val derived = try {
            derive(value, project.spriteSize(obj.sprite))
        } catch (e: IllegalArgumentException) {
            throw IllegalArgumentException("${obj.name}: ${e.message}", e)
        }
        // compared as JSON, because the value has placeholders for derived fields that the file lacks
        when (val json = Json.encodeToJsonElement(serializer, derived)) {
            obj.content.json -> null
            else -> obj to read(obj.file, json)
        }
    }
}

@Suppress("UNCHECKED_CAST")
internal fun <T : Any> Category<T>.valueOf(content: ObjectContent): T = content.value as T

internal fun <T : Any> Category<T>.derive(value: T, size: SpriteSize?): T =
    derivations.fold(value) { current, derivation -> derivation(current, size) }

/** The up-to-date values for the property panel, or `null` if it shows no derived ones or they cannot be derived. */
internal fun <T : Any> Category<T>.derivedJson(content: ObjectContent, size: SpriteSize?): JsonObject? {
    if (!properties.hasDerived || content.missing.isNotEmpty()) return null

    return try {
        jsonWithDefaults.encodeToJsonElement(serializer, derive(valueOf(content), size)) as JsonObject
    } catch (_: IllegalArgumentException) {
        null
    }
}

private fun <T : Any> Category<T>.write(file: File, objects: List<EditorObject>) {
    val values = objects.map { valueOf(it.content) }
    val text = when {
        objects.first().isInList -> fileJson.encodeToString(ListSerializer(serializer), values)
        else -> fileJson.encodeToString(serializer, values.single())
    }
    if (!file.exists()) {
        Files.createDirectories(file.absoluteFile.parentFile.toPath())
        file.writeText(text)
        return
    }

    val temporary = File.createTempFile(file.name, null, file.absoluteFile.parentFile)
    try {
        // keeps the permissions of the file, a new temporary one is private
        val options = arrayOf(StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.COPY_ATTRIBUTES)
        Files.copy(file.toPath(), temporary.toPath(), *options)
        temporary.writeText(text)
        Files.move(temporary.toPath(), file.toPath(), StandardCopyOption.ATOMIC_MOVE)
    } finally {
        temporary.delete()
    }
}
