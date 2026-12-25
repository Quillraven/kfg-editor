package io.github.quillraven.kfgeditor.demo.slime

import androidx.compose.ui.graphics.Color
import io.github.quillraven.kfgeditor.config.shape
import io.github.quillraven.kfgeditor.demo.SizeCfg
import io.github.quillraven.kfgeditor.demo.toCfg
import io.github.quillraven.kfgeditor.project.KfgProject
import io.github.quillraven.kfgeditor.project.kfgProject
import io.github.quillraven.kfgeditor.ui.runKfgEditor

fun main(): Unit = runKfgEditor(project = slimeProject(), icon = "slime_icon.png")

fun slimeProject(cfgDir: String = "assets/slime/cfg"): KfgProject =
    kfgProject("Slime demo", cfgDir, spriteDir = "assets/slime/sprite", pixelsPerUnit = 32f) {
        val hurtbox = shape("Hurtbox", Color(0xff5fb4ff)) { rect(KeyFrameCfg::hurtboxes) }
        val hitbox = shape("Hitbox", Color(0xffff6b6b)) { rect(KeyFrameCfg::hitboxes) }
        val collision = shape("Collision", Color(0xffffd166)) {
            rect(SlimeCfg::collisionBox)
            rect(PropCfg::collisionBox)
        }

        category<SlimeCfg>("Slimes", "slime/*.cfg") {
            shapes(hurtbox, hitbox, collision)
            animations(
                SlimeCfg::keyFrames,
                sprite = { cfg, frame -> "${cfg.atlasKey}/${frame.atlasKey}_${frame.frameIdx}" },
                seconds = KeyFrameCfg::duration,
                newFrame = { _, sprite -> newFrame(sprite) },
            )
            group("Combat") {
                keys(SlimeCfg::stats, Stat.HEALTH, Stat.REGENERATION, Stat.SPEED, Stat.DAMAGE)
                +SlimeCfg::aggroRadius
            }
            group("Loot") { +SlimeCfg::loot }
            group("Visual") { +SlimeCfg::atlasKey }
            hide(SlimeCfg::size)
            derive { cfg, size -> cfg.copy(size = size?.toCfg() ?: cfg.size) }
            check { cfg ->
                val isWrong = cfg.loot.any { it.minCount > it.maxCount }
                if (isWrong) "A loot has a larger minimum than maximum count" else null
            }
            newObject("slime/{name}.cfg") { folder -> SlimeCfg(atlasKey = folder, size = SizeCfg(0f, 0f)) }
        }

        category<PropCfg>("Props", "props.cfg") {
            isGrid = true
            shapes(collision)
            objectName { it.atlasKey.substringAfterLast('/') }
            staticSprite { it.atlasKey }
            group("General") { +PropCfg::z }
            hide(PropCfg::atlasKey, PropCfg::size)
            derive { cfg, size -> cfg.copy(size = size?.toCfg() ?: cfg.size) }
            newObject("props.cfg", sprites = "props/*") { PropCfg(atlasKey = it, size = SizeCfg(0f, 0f)) }
        }
    }

private fun newFrame(sprite: String): KeyFrameCfg? {
    val file = sprite.substringAfterLast('/')
    val index = file.substringAfterLast('_').toIntOrNull() ?: return null
    return KeyFrameCfg(file.substringBeforeLast('_'), index, duration = 0.1f)
}
