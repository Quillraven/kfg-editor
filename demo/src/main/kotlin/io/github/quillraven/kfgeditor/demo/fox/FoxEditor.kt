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

    category<CharacterCfg>(name = "Characters", cfgFiles = "character/*.cfg", newFrom = "characters/*") {
        imagePath(CharacterCfg::imagePath)
        size(CharacterCfg::size)
        animations(CharacterCfg::animations) {
            image(FrameCfg::image)
            duration(FrameCfg::duration)
        }

        shapes(hitbox, collision)

        group("General") { +CharacterCfg::life }
        group("Physics") {
            +CharacterCfg::maxSpeed
            +CharacterCfg::jumpImpulse
        }
        group("AI") { +CharacterCfg::proximityRange }
        hide(CharacterCfg::imagePath)
    }

    category<ItemCfg>(name = "Items", cfgFiles = "items.cfg", newFrom = "items/*") {
        isGrid = true
        objectName(ItemCfg::name)

        imagePath(ItemCfg::imagePath)
        size(ItemCfg::size)
        animations(ItemCfg::animations) {
            image(FrameCfg::image)
            duration(FrameCfg::duration)
            types(AnimationType.IDLE)
        }

        shapes(collision)

        group("Reward") {
            +ItemCfg::healing
            +ItemCfg::score
        }
        hide(ItemCfg::imagePath)
    }

    category<PropCfg>(name = "Props", cfgFiles = "props.cfg", newFrom = "props/*") {
        isGrid = true
        objectName(PropCfg::name)

        imagePath(PropCfg::imagePath)
        size(PropCfg::size)

        shapes(collision)

        hide(PropCfg::imagePath)
    }
}
