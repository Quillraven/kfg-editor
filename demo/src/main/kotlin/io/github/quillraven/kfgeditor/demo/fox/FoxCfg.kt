package io.github.quillraven.kfgeditor.demo.fox

import io.github.quillraven.kfgeditor.demo.RectCfg
import io.github.quillraven.kfgeditor.demo.SizeCfg
import kotlinx.serialization.Serializable

enum class AnimationType { IDLE, RUN, JUMP, FALL, HURT }

@Serializable
data class FrameCfg(
    val image: String,
    val duration: Float,
    val hitboxes: List<RectCfg> = emptyList(),
)

@Serializable
data class CharacterCfg(
    val imageFolder: String,
    val size: SizeCfg,
    val collisionBox: RectCfg? = null,
    val life: Int,
    val maxSpeed: Float = 0f,
    val jumpImpulse: Float = 0f,
    val proximityRange: Float = 0f,
    val animations: Map<AnimationType, List<FrameCfg>> = emptyMap(),
)

@Serializable
data class ItemCfg(
    val name: String,
    val imageFolder: String,
    val size: SizeCfg,
    val collisionBox: RectCfg? = null,
    val healing: Int = 0,
    val score: Int = 0,
    val animations: Map<AnimationType, List<FrameCfg>> = emptyMap(),
)

@Serializable
data class PropCfg(
    val name: String,
    val imagePath: String,
    val size: SizeCfg,
    val collisionBox: RectCfg? = null,
)
