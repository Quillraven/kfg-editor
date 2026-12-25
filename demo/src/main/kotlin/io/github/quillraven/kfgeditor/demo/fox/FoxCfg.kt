package io.github.quillraven.kfgeditor.demo.fox

import io.github.quillraven.kfgeditor.demo.RectCfg
import io.github.quillraven.kfgeditor.demo.SizeCfg
import kotlinx.serialization.Serializable

// The config classes of the platformer demo: a side view without directions.

enum class Clip { IDLE, RUN, JUMP, FALL, HURT }

/** The image [image] of the sprite folder of its object, shown for [duration] seconds. */
@Serializable
data class FrameCfg(
    val image: String,
    val duration: Float,
    val hitboxes: List<RectCfg> = emptyList(),
)

@Serializable
data class CharacterCfg(
    val atlasKey: String,
    val size: SizeCfg,
    val collisionBox: RectCfg? = null,
    val life: Int = 1,
    val maxSpeed: Float = 0f,
    val jumpImpulse: Float = 0f,
    val proximityRange: Float = 0f,
    val clips: Map<Clip, List<FrameCfg>> = emptyMap(),
)

@Serializable
data class ItemCfg(
    val name: String,
    val atlasKey: String,
    val size: SizeCfg,
    val collisionBox: RectCfg? = null,
    val healing: Int = 0,
    val score: Int = 0,
    val clips: Map<Clip, List<FrameCfg>> = emptyMap(),
)

@Serializable
data class PropCfg(
    val name: String,
    val atlasKey: String,
    val size: SizeCfg,
    val collisionBox: RectCfg? = null,
)
