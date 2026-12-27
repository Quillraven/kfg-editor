package io.github.quillraven.kfgeditor.demo

import kotlinx.serialization.Serializable

@Serializable
data class RectCfg(val x: Float, val y: Float, val width: Float, val height: Float)

@Serializable
data class SizeCfg(val width: Float, val height: Float)
