package io.github.quillraven.kfgeditor.config

import io.github.quillraven.kfgeditor.project.Category
import io.github.quillraven.kfgeditor.project.SpriteSize

internal fun <T : Any> Category<T>.problemsOf(
    content: ObjectContent,
    hasSprite: (String) -> Boolean,
    canRead: (String) -> Boolean,
    size: SpriteSize?,
): List<String> {
    val frames = content.animations.values.flatMap { it.values }.flatten()
    val [present, absent] = (frames.map { it.sprite } + content.sprite).distinct().partition(hasSprite)
    val images = listOfNotNull(
        imageProblem(absent, "missing"),
        imageProblem(present.filterNot(canRead), "unreadable"),
    )
    // the other rules would judge placeholders
    if (content.missing.isNotEmpty()) return content.missing.map { "'$it' is required" } + images

    val value = valueOf(content)
    val derived = try {
        derive(value, size)
    } catch (e: IllegalArgumentException) {
        return images + listOfNotNull(e.message) + failedChecks(value)
    }
    return images + failedChecks(derived)
}

private fun <T : Any> Category<T>.failedChecks(value: T): List<String> =
    buildList { checks.forEach { check -> check(value, this) } }

private fun imageProblem(sprites: List<String>, problem: String): String? = when (sprites.size) {
    0 -> null
    1 -> "The image ${sprites.single()}.png is $problem"
    else -> "${sprites.size} images are $problem, e.g. ${sprites.first()}.png"
}
