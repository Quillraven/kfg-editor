package io.github.quillraven.kfgeditor.demo.fox

import androidx.compose.ui.graphics.Color
import io.github.quillraven.kfgeditor.config.shape
import io.github.quillraven.kfgeditor.demo.SizeCfg
import io.github.quillraven.kfgeditor.demo.toCfg
import io.github.quillraven.kfgeditor.project.KfgProject
import io.github.quillraven.kfgeditor.project.kfgProject
import io.github.quillraven.kfgeditor.ui.runKfgEditor

fun main(): Unit = runKfgEditor(project = foxProject(), icon = "fox_icon.png")

fun foxProject(cfgDir: String = "assets/fox/cfg"): KfgProject =
    kfgProject("Fox demo", cfgDir, spriteDir = "assets/fox/sprite", pixelsPerUnit = 16f) {
        val hitbox = shape("Hitbox", Color(0xffff6b6b)) { rect(FrameCfg::hitboxes) }
        val collision = shape("Collision", Color(0xffffd166)) {
            rect(CharacterCfg::collisionBox)
            rect(ItemCfg::collisionBox)
            rect(PropCfg::collisionBox)
        }

        category<CharacterCfg>("Characters", "character/*.cfg") {
            shapes(hitbox, collision)
            animations(
                CharacterCfg::clips,
                sprite = { cfg, frame -> "${cfg.atlasKey}/${frame.image}" },
                seconds = FrameCfg::duration,
                newFrame = { _, sprite -> newFrame(sprite) },
            )
            group("General") { +CharacterCfg::life }
            group("Physics") {
                +CharacterCfg::maxSpeed
                +CharacterCfg::jumpImpulse
            }
            group("AI") { +CharacterCfg::proximityRange }
            hide(CharacterCfg::atlasKey, CharacterCfg::size)
            derive { cfg, size -> cfg.copy(size = size?.toCfg() ?: cfg.size) }
            newObject("character/{name}.cfg") { folder -> CharacterCfg(atlasKey = folder, size = SizeCfg(0f, 0f)) }
        }

        category<ItemCfg>("Items", "items.cfg") {
            isGrid = true
            shapes(collision)
            objectName { it.atlasKey }
            animations(
                ItemCfg::clips,
                sprite = { cfg, frame -> "${cfg.atlasKey}/${frame.image}" },
                seconds = FrameCfg::duration,
                types = listOf(Clip.IDLE),
                newFrame = { _, sprite -> newFrame(sprite) },
            )
            group("Reward") {
                +ItemCfg::healing
                +ItemCfg::score
            }
            hide(ItemCfg::atlasKey, ItemCfg::size)
            derive { cfg, size -> cfg.copy(size = size?.toCfg() ?: cfg.size) }
        }

        category<PropCfg>("Props", "props.cfg") {
            isGrid = true
            shapes(collision)
            objectName { it.atlasKey.substringAfterLast('/') }
            staticSprite { it.atlasKey }
            hide(PropCfg::atlasKey, PropCfg::size)
            derive { cfg, size -> cfg.copy(size = size?.toCfg() ?: cfg.size) }
            newObject("props.cfg", sprites = "props/*") { PropCfg(atlasKey = it, size = SizeCfg(0f, 0f)) }
        }
    }

private fun newFrame(sprite: String) = FrameCfg(sprite.substringAfterLast('/'), duration = 1f / 12f)
