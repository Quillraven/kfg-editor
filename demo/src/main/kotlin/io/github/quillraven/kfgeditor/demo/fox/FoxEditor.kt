package io.github.quillraven.kfgeditor.demo.fox

import androidx.compose.ui.graphics.Color
import io.github.quillraven.kfgeditor.config.shape
import io.github.quillraven.kfgeditor.project.KfgProject
import io.github.quillraven.kfgeditor.project.kfgProject
import io.github.quillraven.kfgeditor.ui.runKfgEditor

fun main(): Unit = runKfgEditor(project = foxProject(), icon = "fox_icon.png")

fun foxProject(): KfgProject = kfgProject(
    title = "Fox demo",
    cfgDir = "assets/fox/cfg",
    spriteDir = "assets/fox/sprite",
    pixelsPerUnit = 16f,
) {
    val hitbox = shape("Hitbox", Color(0xffff6b6b)) { rect(FrameCfg::hitboxes) }
    val collision = shape("Collision", Color(0xffffd166)) {
        rect(CharacterCfg::collisionBox)
        rect(ItemCfg::collisionBox)
        rect(PropCfg::collisionBox)
    }

    category<CharacterCfg>("Characters", "character/*.cfg", newFromFolder = "characters/*") {
        shapes(hitbox, collision)
        animations(CharacterCfg::animations) {
            folder(CharacterCfg::imageFolder)
            image(FrameCfg::image)
            duration(FrameCfg::duration)
        }
        group("General") { +CharacterCfg::life }
        group("Physics") {
            +CharacterCfg::maxSpeed
            +CharacterCfg::jumpImpulse
        }
        group("AI") { +CharacterCfg::proximityRange }
        hide(CharacterCfg::imageFolder)
        size(CharacterCfg::size)
    }

    category<ItemCfg>("Items", "items.cfg", newFromFolder = "items/*") {
        isGrid = true
        shapes(collision)
        objectName(ItemCfg::name)
        animations(ItemCfg::animations) {
            folder(ItemCfg::imageFolder)
            image(FrameCfg::image)
            duration(FrameCfg::duration)
            types(AnimationType.IDLE)
        }
        group("Reward") {
            +ItemCfg::healing
            +ItemCfg::score
        }
        hide(ItemCfg::imageFolder)
        size(ItemCfg::size)
    }

    category<PropCfg>("Props", "props.cfg", newFromImage = "props/*") {
        isGrid = true
        shapes(collision)
        objectName(PropCfg::name)
        stillImage(PropCfg::imagePath)
        hide(PropCfg::imagePath)
        size(PropCfg::size)
    }
}
