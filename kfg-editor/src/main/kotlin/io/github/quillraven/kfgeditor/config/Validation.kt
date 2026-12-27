package io.github.quillraven.kfgeditor.config

import io.github.quillraven.kfgeditor.project.Category
import io.github.quillraven.kfgeditor.project.SpriteSize

internal fun <T : Any> Category<T>.problemsOf(
    content: ObjectContent,
    hasSprite: (String) -> Boolean,
    size: SpriteSize?,
): List<String> {
    val frames = content.animations.values.flatMap { it.values }.flatten()
    val sprites = (frames.map { it.sprite } + content.sprite).distinct().filterNot(hasSprite)
    val missing = when (sprites.size) {
        0 -> emptyList()
        1 -> listOf("The image ${sprites.single()}.png is missing")
        else -> listOf("${sprites.size} images are missing, e.g. ${sprites.first()}.png")
    }
    // the other rules would judge placeholders
    if (content.missing.isNotEmpty()) return content.missing.map { "'$it' is required" } + missing

    val value = valueOf(content)
    val derived = try {
        derive(value, size)
    } catch (e: IllegalArgumentException) {
        return missing + listOfNotNull(e.message) + checks.mapNotNull { it(value) }
    }
    return missing + checks.mapNotNull { it(derived) }
}
