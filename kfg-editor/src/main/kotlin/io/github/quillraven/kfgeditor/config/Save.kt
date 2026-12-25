package io.github.quillraven.kfgeditor.config

import io.github.quillraven.kfgeditor.project.Category
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption

private val fileJson = Json { prettyPrint = true }

/**
 * Derives the values that follow from others and writes every file with a changed object. Fails with an
 * [IllegalArgumentException] before anything is written if a value cannot be derived.
 */
fun LoadedProject.save() {
    val derived = objects.groupBy { it.category }.flatMap { [category, objects] -> category.derive(objects) }
    derived.forEach { [obj, content] -> obj.content = content }

    objects.groupBy { it.file }.forEach { [file, inFile] ->
        if (inFile.none { it.isChanged }) return@forEach

        inFile.first().category.write(file, inFile)
        inFile.forEach { it.markSaved() }
    }
}

/** The new content of each of the [objects] of this category whose derived values are outdated. */
private fun <T : Any> Category<T>.derive(objects: List<EditorObject>): List<Pair<EditorObject, ObjectContent>> {
    val byName = objects.associate { it.name to valueOf(it.content) }
    return objects.mapNotNull { obj ->
        val value = valueOf(obj.content)
        val derived = try {
            derive(value, byName::get)
        } catch (e: IllegalArgumentException) {
            throw IllegalArgumentException("${obj.name}: ${e.message}", e)
        }
        when (derived) {
            value -> null
            else -> obj to read(obj.file, Json.encodeToJsonElement(serializer, derived))
        }
    }
}

/** The decoded object of a [content] of this category. */
@Suppress("UNCHECKED_CAST")
internal fun <T : Any> Category<T>.valueOf(content: ObjectContent): T = content.value as T

/** [value] with the values that follow from others, see [Category.derivations]. */
internal fun <T : Any> Category<T>.derive(value: T, find: (String) -> T?): T =
    derivations.fold(value) { current, derivation -> derivation(current, find) }

/** Writes the [objects] of the [file], as a list if the file holds one. */
private fun <T : Any> Category<T>.write(file: File, objects: List<EditorObject>) {
    val values = objects.map { valueOf(it.content) }
    val text = when {
        objects.first().isInList -> fileJson.encodeToString(ListSerializer(serializer), values)
        else -> fileJson.encodeToString(serializer, values.single())
    }
    if (!file.exists()) {
        file.writeText(text)
        return
    }

    // replacing the file at once keeps the old one if writing fails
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
