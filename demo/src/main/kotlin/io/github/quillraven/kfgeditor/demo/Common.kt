package io.github.quillraven.kfgeditor.demo

import io.github.quillraven.kfgeditor.project.SpriteSize
import kotlinx.serialization.Serializable

/** A rectangle in units, relative to the bottom left corner of the sprite. */
@Serializable
data class RectCfg(val x: Float, val y: Float, val width: Float, val height: Float)

@Serializable
data class SizeCfg(val width: Float, val height: Float)

fun SpriteSize.toCfg(): SizeCfg = SizeCfg(width, height)
