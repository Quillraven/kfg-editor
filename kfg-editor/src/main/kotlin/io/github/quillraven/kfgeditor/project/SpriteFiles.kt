package io.github.quillraven.kfgeditor.project

import java.io.File

internal class SpriteFiles(dir: File) {
    private val files = dir.walkTopDown()
        .filter { it.extension.lowercase() in setOf("png", "jpg", "jpeg") }
        .associateBy { file ->
            withoutLeadingZeros(file.relativeTo(dir).invariantSeparatorsPath.substringBeforeLast('.'))
        }

    val names: List<String> = files.keys.sortedBy { name -> NUMBER.replace(name) { it.value.padStart(9, '0') } }

    operator fun get(sprite: String): File? = files[withoutLeadingZeros(sprite)]

    companion object {
        fun withoutLeadingZeros(sprite: String): String = LEADING_ZEROS.replace(sprite, "_")

        private val LEADING_ZEROS = Regex("_0+(?=\\d+$)")
        private val NUMBER = Regex("[0-9]+")
    }
}
