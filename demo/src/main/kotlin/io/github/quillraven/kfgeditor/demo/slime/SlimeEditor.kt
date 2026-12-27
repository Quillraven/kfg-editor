package io.github.quillraven.kfgeditor.demo.slime

import androidx.compose.ui.graphics.Color
import io.github.quillraven.kfgeditor.config.shape
import io.github.quillraven.kfgeditor.project.KfgProject
import io.github.quillraven.kfgeditor.project.SpriteSize
import io.github.quillraven.kfgeditor.project.kfgProject
import io.github.quillraven.kfgeditor.ui.runKfgEditor
import kotlin.math.max
import kotlin.math.roundToInt

fun main(): Unit = runKfgEditor(project = slimeProject(), icon = "slime_icon.png")

fun slimeProject(): KfgProject = kfgProject(
    title = "Slime demo",
    cfgDir = "assets/slime/cfg",
    spriteDir = "assets/slime/sprite",
    pixelsPerUnit = 32f,
) {
    val hurtbox = shape("Hurtbox", Color(0xff5fb4ff)) { rect(KeyFrameCfg::hurtboxes) }
    val hitbox = shape("Hitbox", Color(0xffff6b6b)) { rect(KeyFrameCfg::hitboxes) }
    val collision = shape("Collision", Color(0xffffd166)) {
        rect(SlimeCfg::collisionBox)
        rect(PropCfg::collisionBox)
    }

    category<SlimeCfg>(name = "Slimes", cfgFiles = "slime/*.cfg", newFrom = "slimes/*") {
        imagePath(SlimeCfg::imagePath)
        size(SlimeCfg::size)
        animations(SlimeCfg::keyFrames) {
            image { "${it.imageName}_${it.frameIdx}" }
            duration(KeyFrameCfg::duration)
            newFrame { fileName -> newFrame(fileName) }
        }

        shapes(hurtbox, hitbox, collision)

        group("Combat") {
            keys(SlimeCfg::stats, Stat.HEALTH, Stat.REGENERATION, Stat.SPEED, Stat.DAMAGE)
            +SlimeCfg::aggroRadius
        }
        group("Loot") {
            +SlimeCfg::experience
            +SlimeCfg::loot
        }
        group("Visual") { +SlimeCfg::imagePath }

        derive(SlimeCfg::attackReach, hide = true) { cfg, size -> attackReach(cfg, size) }
        derive(SlimeCfg::experience) { cfg, _ -> experience(cfg) }

        check { cfg ->
            val isWrong = cfg.loot.any { it.minCount > it.maxCount }
            if (isWrong) "A loot has a larger minimum than maximum count" else null
        }
    }

    category<PropCfg>(name = "Props", cfgFiles = "props.cfg", newFrom = "props/*") {
        isGrid = true
        objectName { it.imagePath.substringAfterLast('/') }

        imagePath(PropCfg::imagePath)
        size(PropCfg::size)

        shapes(collision)

        group("General") { +PropCfg::z }
        hide(PropCfg::imagePath)
    }
}

/** The largest horizontal distance between the center of the sprite and the edge of a hitbox of the attack. */
private fun attackReach(cfg: SlimeCfg, size: SpriteSize?): Float {
    val centerX = (size?.width ?: cfg.size.width) / 2f
    return cfg.attackFrames.flatten()
        .flatMap { it.hitboxes }
        .maxOfOrNull { max(centerX - it.x, it.x + it.width - centerX) }
        ?: 0f
}

/** Rewards slimes that survive long, hit hard and fast, and reach far. */
private fun experience(cfg: SlimeCfg): Int {
    val stats = cfg.stats
    val toughness = (stats[Stat.HEALTH] ?: 0f) + 10f * (stats[Stat.REGENERATION] ?: 0f)
    if (cfg.attackFrames.isEmpty()) return toughness.roundToInt()

    val attackSeconds = cfg.attackFrames.map { frames -> frames.sumOf { it.duration.toDouble() } }.average()
    val damagePerSecond = (stats[Stat.DAMAGE] ?: 0f) / attackSeconds
    return (toughness + damagePerSecond * (1f + cfg.attackReach) * 5f).roundToInt()
}

private val SlimeCfg.attackFrames: Collection<List<KeyFrameCfg>>
    get() = keyFrames[AnimationType.ATTACK].orEmpty().values

private fun newFrame(fileName: String): KeyFrameCfg? {
    val index = fileName.substringAfterLast('_').toIntOrNull() ?: return null
    return KeyFrameCfg(fileName.substringBeforeLast('_'), index, duration = 0.1f)
}
