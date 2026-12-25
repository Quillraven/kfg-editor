package io.github.quillraven.kfgeditor.demo.slime

import io.github.quillraven.kfgeditor.demo.RectCfg
import io.github.quillraven.kfgeditor.demo.SizeCfg
import kotlinx.serialization.Serializable

// The config classes of the top-down demo. A game reads its .cfg files with exactly these classes.

enum class AnimationType { IDLE, WALK, ATTACK, CAST, HURT, DEATH }

enum class Direction { DOWN, LEFT, RIGHT, UP }

enum class Stat { HEALTH, REGENERATION, SPEED, DAMAGE }

enum class Item { GREEN_GOO, UNDEAD_GOO, HERB, BONE }

/** The image `<atlasKey>_<frameIdx>` of the sprite folder of its object, shown for [duration] seconds. */
@Serializable
data class KeyFrameCfg(
    val atlasKey: String,
    val frameIdx: Int,
    val duration: Float,
    val hurtboxes: List<RectCfg> = emptyList(),
    val hitboxes: List<RectCfg> = emptyList(),
)

/** Drops [minCount] to [maxCount] of [item] with the given [chance] from 0 to 1. */
@Serializable
data class LootDrop(val item: Item, val chance: Float, val minCount: Int, val maxCount: Int)

@Serializable
data class SlimeCfg(
    val atlasKey: String,
    val size: SizeCfg,
    val collisionBox: RectCfg? = null,
    val stats: Map<Stat, Float> = emptyMap(),
    val aggroRadius: Float = 4f,
    val loot: List<LootDrop> = emptyList(),
    val keyFrames: Map<AnimationType, Map<Direction, List<KeyFrameCfg>>> = emptyMap(),
)

/** A still image that does not move. */
@Serializable
data class PropCfg(
    val atlasKey: String,
    val size: SizeCfg,
    val collisionBox: RectCfg? = null,
    val z: Int = 0,
)
