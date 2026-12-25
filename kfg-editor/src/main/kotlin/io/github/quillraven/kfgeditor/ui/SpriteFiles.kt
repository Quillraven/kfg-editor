package io.github.quillraven.kfgeditor.ui

import java.io.File

/**
 * The .png, .jpg and .jpeg files of the sprite folder [dir] by their path in it, without the extension. Like the
 * texture packer of libGDX, it ignores leading zeros of a frame number: `candle_00.png` is `candle_0`.
 */
private val NUMBER = Regex("[0-9]+")

class SpriteFiles(dir: File) {
    private val files = dir.walkTopDown()
        .filter { it.extension.lowercase() in setOf("png", "jpg", "jpeg") }
        .associateBy { file ->
            normalize(file.relativeTo(dir).invariantSeparatorsPath.substringBeforeLast('.'))
        }

    /** All sprites, sorted with numbers by their value, so that `walk_2` comes before `walk_10`. */
    val names: List<String> = files.keys.sortedBy { name -> NUMBER.replace(name) { it.value.padStart(9, '0') } }

    operator fun get(sprite: String): File? = files[normalize(sprite)]

    private fun normalize(sprite: String): String = LEADING_ZEROS.replace(sprite, "_")

    private companion object {
        val LEADING_ZEROS = Regex("_0+(?=\\d+$)")
    }
}
