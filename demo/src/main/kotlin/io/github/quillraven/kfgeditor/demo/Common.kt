package io.github.quillraven.kfgeditor.demo

import io.github.quillraven.kfgeditor.ui.SpriteFiles
import kotlinx.serialization.Serializable
import javax.imageio.ImageIO

/** A rectangle in units, relative to the bottom left corner of the sprite. */
@Serializable
data class RectCfg(val x: Float, val y: Float, val width: Float, val height: Float)

@Serializable
data class SizeCfg(val width: Float, val height: Float)

/** The size of [sprite] in units, or null without such an image. */
fun SpriteFiles.sizeOf(sprite: String, pixelsPerUnit: Float): SizeCfg? {
    val file = get(sprite) ?: return null
    val image = ImageIO.read(file)
    return SizeCfg(image.width / pixelsPerUnit, image.height / pixelsPerUnit)
}
