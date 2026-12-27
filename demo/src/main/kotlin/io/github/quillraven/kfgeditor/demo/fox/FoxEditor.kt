package io.github.quillraven.kfgeditor.demo.fox

import androidx.compose.ui.graphics.Color
import io.github.quillraven.kfgeditor.config.shape
import io.github.quillraven.kfgeditor.project.KfgProject
import io.github.quillraven.kfgeditor.project.kfgProject
import io.github.quillraven.kfgeditor.ui.runKfgEditor

fun main(): Unit = runKfgEditor(project = foxProject(), icon = "fox_icon.png")

/**
 * The editor of a small platformer. It shows
 * - characters: one file per object, animations without directions and hitboxes per frame
 * - items: several animated objects in one file, listed by name
 * - props: several objects in one file, each with a still image
 */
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

    category<CharacterCfg>("Characters", "character/*.cfg") {
        shapes(hitbox, collision)
        // Which fields the timeline reads and writes. A frame shows the file sprite/<atlasKey>/<image>.png.
        animations(CharacterCfg::animations) {
            folder(CharacterCfg::atlasKey)
            image(FrameCfg::image)
            duration(FrameCfg::duration)
        }
        // Creates a character from a folder of images: atlasKey is the folder, size comes from the image, and files like
        // run_0.png, run_1.png become the animation RUN. Fields without a default value (life) are red until they are entered.
        // only top-level folders like fox/, so that the ones in items/ are not offered as characters
        newObject("character/{name}.cfg", folders = "*")
        group("General") { +CharacterCfg::life }
        group("Physics") {
            +CharacterCfg::maxSpeed
            +CharacterCfg::jumpImpulse
        }
        group("AI") { +CharacterCfg::proximityRange }
        hide(CharacterCfg::atlasKey) // set by newObject and not meant to be edited; hiding only affects the panel
        size(CharacterCfg::size)
    }

    category<ItemCfg>("Items", "items.cfg") {
        isGrid = true
        shapes(collision)
        objectName(ItemCfg::name)
        animations(ItemCfg::animations) {
            folder(ItemCfg::atlasKey)
            image(FrameCfg::image)
            duration(FrameCfg::duration)
            types(AnimationType.IDLE) // items only idle, so the other animations are not offered
        }
        newObject("items.cfg", folders = "items/*")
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
        objectName(PropCfg::name)
        stillImage(PropCfg::atlasKey)
        hide(PropCfg::atlasKey)
        size(PropCfg::size)
        newObject("props.cfg", images = "props/*")
    }
}
