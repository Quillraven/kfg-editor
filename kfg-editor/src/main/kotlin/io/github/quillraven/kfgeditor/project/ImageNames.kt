package io.github.quillraven.kfgeditor.project

import io.github.quillraven.kfgeditor.ui.SpriteFiles
import kotlin.enums.enumEntries

/** The default naming rule of a game without directions: `{type}_{frame}`, e.g. `walk_2`. */
@PublishedApi
internal inline fun <reified A : Enum<A>> defaultImageName(sprite: String): ImageName<A, Nothing>? {
    val name = sprite.substringAfterLast('/')
    val frame = name.substringAfterLast('_').toIntOrNull() ?: return null
    val type = enumEntries<A>().byName(name.substringBeforeLast('_')) ?: return null
    return ImageName(type, frame)
}

/** The default naming rule of a game with directions: `{type}_{direction}_{frame}`, e.g. `walk_left_2`. */
@PublishedApi
internal inline fun <reified A : Enum<A>, reified D : Enum<D>> defaultDirectedImageName(sprite: String): ImageName<A, D>? {
    val name = sprite.substringAfterLast('/')
    val frame = name.substringAfterLast('_').toIntOrNull() ?: return null
    val rest = name.substringBeforeLast('_')
    // both can contain an underscore, so every direction is tried
    return enumEntries<D>().firstNotNullOfOrNull { direction ->
        val suffix = "_${direction.name}"
        if (!rest.endsWith(suffix, ignoreCase = true)) return@firstNotNullOfOrNull null

        enumEntries<A>().byName(rest.dropLast(suffix.length))?.let { ImageName(it, frame, direction) }
    }
}

@PublishedApi
internal fun <E : Enum<E>> List<E>.byName(name: String): E? = firstOrNull { it.name.equals(name, ignoreCase = true) }

/** Whether both names stand for the same file, see [SpriteFiles]. */
@PublishedApi
internal fun isSameSprite(first: String, second: String): Boolean =
    SpriteFiles.withoutLeadingZeros(first) == SpriteFiles.withoutLeadingZeros(second)
