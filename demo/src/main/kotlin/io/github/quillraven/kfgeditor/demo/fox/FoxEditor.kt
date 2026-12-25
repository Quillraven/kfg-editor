package io.github.quillraven.kfgeditor.demo.fox

import androidx.compose.ui.graphics.Color
import io.github.quillraven.kfgeditor.config.shape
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
            animations(CharacterCfg::clips) {
                folder(CharacterCfg::atlasKey)
                image(FrameCfg::image)
                duration(FrameCfg::duration, default = 1f / 12f)
            }
            newObject("character/{name}.cfg")
            group("General") { +CharacterCfg::life }
            group("Physics") {
                +CharacterCfg::maxSpeed
                +CharacterCfg::jumpImpulse
            }
            group("AI") { +CharacterCfg::proximityRange }
            hide(CharacterCfg::atlasKey)
            size(CharacterCfg::size)
        }

        category<ItemCfg>("Items", "items.cfg") {
            isGrid = true
            shapes(collision)
            objectName { it.atlasKey }
            animations(ItemCfg::clips) {
                folder(ItemCfg::atlasKey)
                image(FrameCfg::image)
                duration(FrameCfg::duration, default = 1f / 12f)
                types(Clip.IDLE)
            }
            group("Reward") {
                +ItemCfg::healing
                +ItemCfg::score
            }
            hide(ItemCfg::atlasKey)
            size(ItemCfg::size)
        }

        category<PropCfg>("Props", "props.cfg") {
            isGrid = true
            shapes(collision)
            objectName { it.atlasKey.substringAfterLast('/') }
            stillImage(PropCfg::atlasKey)
            hide(PropCfg::atlasKey)
            size(PropCfg::size)
            newObject("props.cfg", images = "props/*")
        }
    }
