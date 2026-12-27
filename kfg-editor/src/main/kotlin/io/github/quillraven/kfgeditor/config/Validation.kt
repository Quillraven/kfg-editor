package io.github.quillraven.kfgeditor.config

import io.github.quillraven.kfgeditor.project.Category
import io.github.quillraven.kfgeditor.project.SpriteSize

internal fun <T : Any> Category<T>.problemsOf(
    content: ObjectContent,
    hasSprite: (String) -> Boolean,
    size: SpriteSize?,
): List<String> {
    val frames = content.animations.values.flatMap { it.values }.flatten()
    val missing = (frames.map { it.sprite } + content.sprite).distinct().filterNot(hasSprite)
        .map { "The image $it.png is missing" }
    // the other rules would judge placeholders
    if (content.missing.isNotEmpty()) return missing + content.missing.map { "'$it' is required" }

    val value = valueOf(content)
    val derived = try {
        derive(value, size)
    } catch (e: IllegalArgumentException) {
        return missing + listOfNotNull(e.message) + checks.mapNotNull { it(value) }
    }
    return missing + checks.mapNotNull { it(derived) }
}
