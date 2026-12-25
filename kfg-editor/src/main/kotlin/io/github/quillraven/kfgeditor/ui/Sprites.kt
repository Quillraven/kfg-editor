package io.github.quillraven.kfgeditor.ui

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import org.jetbrains.skia.Image
import kotlin.math.min
import kotlin.math.roundToInt

internal val LocalSprites = staticCompositionLocalOf<Sprites> { error("No sprites") }

/** A sprite and the part of it that has [visibleBounds] pixels. */
internal class Sprite(val image: ImageBitmap) {
    val visibleBounds: IntRect by lazy {
        val pixels = image.toPixelMap()
        val isVisible = { x: Int, y: Int -> pixels[x, y].alpha >= 0.15f }
        val columns = (0 until image.width).filter { x -> (0 until image.height).any { y -> isVisible(x, y) } }
        val rows = (0 until image.height).filter { y -> (0 until image.width).any { x -> isVisible(x, y) } }
        when {
            columns.isEmpty() -> IntRect(0, 0, image.width, image.height)
            else -> IntRect(columns.first(), rows.first(), columns.last() + 1, rows.last() + 1)
        }
    }
}

/** Loads each sprite of the [files] once. */
internal class Sprites(private val files: SpriteFiles) {
    private val sprites = mutableMapOf<String, Sprite?>()

    /** The sprite called [name], or null if it has no file. */
    operator fun get(name: String): Sprite? = sprites.getOrPut(name) {
        files[name]?.let { Sprite(Image.makeFromEncoded(it.readBytes()).toComposeImageBitmap()) }
    }

    /** The smallest rectangle with the visible pixels of all sprites called [names]. */
    fun visibleBounds(names: List<String>): IntRect? = names.mapNotNull { get(it)?.visibleBounds }
        .reduceOrNull { all, bounds -> all.union(bounds) }
}

private fun IntRect.union(other: IntRect) = IntRect(
    minOf(left, other.left),
    minOf(top, other.top),
    maxOf(right, other.right),
    maxOf(bottom, other.bottom),
)

/** The part [bounds] of the sprite [name], by default its visible one, as large as it fits. */
@Composable
internal fun SpriteThumbnail(name: String, modifier: Modifier = Modifier, bounds: IntRect? = null) {
    val sprite = LocalSprites.current[name] ?: return Canvas(modifier) {}
    val source = bounds ?: sprite.visibleBounds
    Canvas(modifier) { drawFitted(sprite.image, source) }
}

private fun DrawScope.drawFitted(image: ImageBitmap, source: IntRect) {
    // small sprites stay recognizable as such next to large ones
    val maxScale = 3f * density
    val scale = min(min(size.width / source.width, size.height / source.height), maxScale)
    val target = IntSize((source.width * scale).roundToInt(), (source.height * scale).roundToInt())
    drawImage(
        image = image,
        srcOffset = source.topLeft,
        srcSize = source.size,
        dstOffset = IntOffset(
            x = ((size.width - target.width) / 2).roundToInt(),
            y = ((size.height - target.height) / 2).roundToInt(),
        ),
        dstSize = target,
        filterQuality = FilterQuality.None,
    )
}
