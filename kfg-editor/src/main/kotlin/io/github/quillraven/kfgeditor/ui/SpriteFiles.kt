package io.github.quillraven.kfgeditor.ui

import java.io.File

/**
 * The .png, .jpg and .jpeg files of the sprite folder [dir] by their path in it, without the extension.
 * When [ignoreLeadingZeros] is set then it ignores leading zeros of a frame number: `frame_00.png` is `frame_0`.
 */
class SpriteFiles(
    dir: File,
    private val ignoreLeadingZeros: Boolean = true,
) {
    private val files = dir.walkTopDown()
        .filter { it.extension.lowercase() in setOf("png", "jpg", "jpeg") }
        .associateBy { file ->
            normalize(file.relativeTo(dir).invariantSeparatorsPath.substringBeforeLast('.'))
        }

    /** All sprites, sorted with numbers by their value, so that e.g. `walk_2` comes before `walk_10`. */
    val names: List<String> = files.keys.sortedBy { name -> NUMBER.replace(name) { it.value.padStart(9, '0') } }

    /** Returns the file of the [sprite], or `null` if there is none. */
    operator fun get(sprite: String): File? = files[normalize(sprite)]

    private fun normalize(sprite: String): String = when (ignoreLeadingZeros) {
        true -> withoutLeadingZeros(sprite)
        else -> sprite
    }

    internal companion object {
        fun withoutLeadingZeros(sprite: String): String = LEADING_ZEROS.replace(sprite, "_")

        private val LEADING_ZEROS = Regex("_0+(?=\\d+$)")
        private val NUMBER = Regex("[0-9]+")
    }
}
