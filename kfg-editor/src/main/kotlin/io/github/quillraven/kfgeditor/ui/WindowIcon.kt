package io.github.quillraven.kfgeditor.ui

import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.graphics.toPainter
import java.awt.image.BufferedImage

private const val ICON_SIZE = 128

/** The visible pixels of the [sprite] as a square icon, or null if there is no such image. */
internal fun Sprites.windowIcon(sprite: String): Painter? {
    val image = this[sprite]?.image ?: return null
    val bounds = visibleBounds(listOf(sprite)) ?: return null

    // whole multiples keep the pixels of pixel art sharp
    val scale = (ICON_SIZE / maxOf(bounds.width, bounds.height)).coerceAtLeast(1)
    val width = bounds.width * scale
    val height = bounds.height * scale
    val size = maxOf(ICON_SIZE, width, height)
    val icon = BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB)
    val left = (size - width) / 2
    val top = (size - height) / 2
    val graphics = icon.createGraphics()
    graphics.drawImage(
        image.toAwtImage(),
        left, top, left + width, top + height,
        bounds.left, bounds.top, bounds.right, bounds.bottom,
        null,
    )
    graphics.dispose()
    return icon.toPainter()
}
