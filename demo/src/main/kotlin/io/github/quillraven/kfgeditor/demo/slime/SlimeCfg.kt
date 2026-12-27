package io.github.quillraven.kfgeditor.demo.slime

import io.github.quillraven.kfgeditor.demo.RectCfg
import io.github.quillraven.kfgeditor.demo.SizeCfg
import kotlinx.serialization.Serializable

enum class AnimationType { IDLE, WALK, ATTACK, CAST, HURT, DEATH }

enum class Direction { DOWN, LEFT, RIGHT, UP }

enum class Stat { HEALTH, REGENERATION, SPEED, DAMAGE }

enum class Item { GREEN_GOO, UNDEAD_GOO, HERB, BONE }

@Serializable
data class KeyFrameCfg(
    val imageName: String,
    val frameIdx: Int,
    val duration: Float,
    val hurtboxes: List<RectCfg> = emptyList(),
    val hitboxes: List<RectCfg> = emptyList(),
)

@Serializable
data class LootDrop(val item: Item, val chance: Float, val minCount: Int, val maxCount: Int)

@Serializable
data class SlimeCfg(
    val imagePath: String,
    val size: SizeCfg,
    val collisionBox: RectCfg? = null,
    val stats: Map<Stat, Float> = emptyMap(),
    val aggroRadius: Float = 4f,
    val loot: List<LootDrop> = emptyList(),
    val attackReach: Float,
    val experience: Int,
    val keyFrames: Map<AnimationType, Map<Direction, List<KeyFrameCfg>>> = emptyMap(),
)

@Serializable
data class PropCfg(
    val imagePath: String,
    val size: SizeCfg,
    val collisionBox: RectCfg? = null,
    val z: Int = 0,
)
