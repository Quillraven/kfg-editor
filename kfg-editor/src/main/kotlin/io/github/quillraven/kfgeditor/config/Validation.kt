package io.github.quillraven.kfgeditor.config

import io.github.quillraven.kfgeditor.project.Category

/**
 * Why the game cannot use the object: images without a file, values that cannot be derived and broken rules of the
 * category. [find] returns another object of the category by its name.
 */
internal fun <T : Any> Category<T>.problemsOf(
    content: ObjectContent,
    find: (String) -> ObjectContent?,
    hasSprite: (String) -> Boolean,
): List<String> {
    val frames = content.animations.values.flatMap { it.values }.flatten()
    val missing = (frames.map { it.sprite } + content.sprite).distinct().filterNot(hasSprite)
        .map { "The image $it.png is missing" }
    val value = valueOf(content)
    val findValue = { name: String -> find(name)?.let(::valueOf) }
    val underivable = try {
        derive(value, findValue)
        null
    } catch (e: IllegalArgumentException) {
        e.message
    }
    return missing + listOfNotNull(underivable) + checks.mapNotNull { it(value, findValue) }
}
