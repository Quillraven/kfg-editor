package io.github.quillraven.kfgeditor.project

import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class SpriteFilesTest {
    private val dir = Files.createTempDirectory("sprites").toFile()

    @AfterTest
    fun cleanUp() {
        dir.deleteRecursively()
    }

    @Test
    fun `finds png and jpg files by their name without extension`() {
        val files = listOf("tree.png", "house.jpg", "rock.JPEG").map { dir.resolve(it).apply { createNewFile() } }
        dir.resolve("notes.txt").createNewFile()
        val sprites = SpriteFiles(dir)

        assertEquals(files, listOf("tree", "house", "rock").map { sprites[it] })
        assertNull(sprites["notes"])
    }

    @Test
    fun `ignores leading zeros of a frame number`() {
        val file = dir.resolve("walk_01.png").apply { createNewFile() }
        val sprites = SpriteFiles(dir)

        assertEquals(file, sprites["walk_1"])
        assertEquals(file, sprites["walk_01"])
    }
}
