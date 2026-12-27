package io.github.quillraven.kfgeditor.demo.fox

import io.github.quillraven.kfgeditor.demo.RectCfg
import io.github.quillraven.kfgeditor.demo.SizeCfg
import kotlinx.serialization.Serializable

// The config classes of the platformer demo: a side view without directions. A game reads its .cfg files with exactly
// these classes. All sizes and distances are in units, see pixelsPerUnit in FoxEditor.kt.

enum class AnimationType { IDLE, RUN, JUMP, FALL, HURT }

/** One image of an animation: the file `<atlasKey>/<image>.png` of its object, shown for [duration] seconds. */
@Serializable
data class FrameCfg(
    val image: String,
    val duration: Float,
    val hitboxes: List<RectCfg> = emptyList(),
)

/**
 * The player or an enemy with its images in the folder [atlasKey].
 *
 * [life] has no default value, so the editor marks it in a new character until it is entered.
 * [maxSpeed] and [jumpImpulse] are in units per second. An enemy notices the player within [proximityRange] units.
 */
@Serializable
data class CharacterCfg(
    val atlasKey: String,
    val size: SizeCfg,
    val collisionBox: RectCfg? = null,
    val life: Int,
    val maxSpeed: Float = 0f,
    val jumpImpulse: Float = 0f,
    val proximityRange: Float = 0f,
    val animations: Map<AnimationType, List<FrameCfg>> = emptyMap(),
)

/** Something to collect, with its images in the folder [atlasKey]. It heals by [healing] life and adds [score] points. */
@Serializable
data class ItemCfg(
    val name: String,
    val atlasKey: String,
    val size: SizeCfg,
    val collisionBox: RectCfg? = null,
    val healing: Int = 0,
    val score: Int = 0,
    val animations: Map<AnimationType, List<FrameCfg>> = emptyMap(),
)

/** A decoration without animations. Here, [atlasKey] is a single image and not a folder. */
@Serializable
data class PropCfg(
    val name: String,
    val atlasKey: String,
    val size: SizeCfg,
    val collisionBox: RectCfg? = null,
)
