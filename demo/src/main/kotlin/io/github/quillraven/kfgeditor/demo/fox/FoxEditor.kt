package io.github.quillraven.kfgeditor.demo.fox

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.WindowPlacement
import io.github.quillraven.kfgeditor.config.shape
import io.github.quillraven.kfgeditor.demo.SizeCfg
import io.github.quillraven.kfgeditor.demo.sizeOf
import io.github.quillraven.kfgeditor.project.ImageName
import io.github.quillraven.kfgeditor.project.KfgProject
import io.github.quillraven.kfgeditor.project.NewObject
import io.github.quillraven.kfgeditor.project.kfgProject
import io.github.quillraven.kfgeditor.ui.SpriteFiles
import io.github.quillraven.kfgeditor.ui.runKfgEditor
import java.io.File
import kotlin.enums.enumEntries

private const val SPRITE_DIR = "assets/fox/sprite"
private const val PIXELS_PER_UNIT = 16f
private const val FRAME_SECONDS = 1f / 12f

fun main(): Unit = runKfgEditor(
    foxProject(),
    placement = WindowPlacement.Maximized,
    size = DpSize(1440.dp, 900.dp),
    settingsPath = "io/github/quillraven/kfgeditor/demo",
    icon = "fox/idle_0",
)

fun foxProject(cfgDir: String = "assets/fox/cfg"): KfgProject {
    val sprites = SpriteFiles(File(SPRITE_DIR))

    return kfgProject("Fox demo", cfgDir, SPRITE_DIR, PIXELS_PER_UNIT) {
        val hitbox = shape("Hitbox", Color(0xffff6b6b)) { rect(FrameCfg::hitboxes) }
        val collisionColor = Color(0xffffd166)
        // one role per config class that has a collision box
        val characterBody = shape("Collision", collisionColor) { rect(CharacterCfg::collisionBox) }
        val itemBody = shape("Collision", collisionColor) { rect(ItemCfg::collisionBox) }
        val propBody = shape("Collision", collisionColor) { rect(PropCfg::collisionBox) }

        category<CharacterCfg>("Characters", "character/*.cfg") {
            shapes(hitbox, characterBody)
            animations(
                CharacterCfg::clips,
                sprite = { cfg, frame -> "${cfg.atlasKey}/${frame.image}" },
                seconds = FrameCfg::duration,
                newFrame = { cfg, sprite -> newFrame(cfg.atlasKey, sprite) },
                parseImage = ::parseImage,
            )
            group("General") { +CharacterCfg::life }
            group("Physics") {
                +CharacterCfg::maxSpeed
                +CharacterCfg::jumpImpulse
            }
            group("AI") { +CharacterCfg::proximityRange }
            group("Visual") { +CharacterCfg::atlasKey }
            hide(CharacterCfg::size)
            derive { cfg, _ -> cfg.copy(size = sprites.idleSize(cfg.atlasKey) ?: cfg.size) }
            newObject { name, sprite, _ -> newCharacter(name, sprite) }
        }

        category<ItemCfg>("Items", "items.cfg") {
            isGrid = true
            shapes(itemBody)
            objectName { it.atlasKey }
            animations(
                ItemCfg::clips,
                sprite = { cfg, frame -> "${cfg.atlasKey}/${frame.image}" },
                seconds = FrameCfg::duration,
                types = listOf(Clip.IDLE),
                newFrame = { cfg, sprite -> newFrame(cfg.atlasKey, sprite) },
                parseImage = ::parseImage,
            )
            group("Reward") {
                +ItemCfg::healing
                +ItemCfg::score
            }
            hide(ItemCfg::atlasKey, ItemCfg::size)
            derive { cfg, _ -> cfg.copy(size = sprites.idleSize(cfg.atlasKey) ?: cfg.size) }
        }

        category<PropCfg>("Props", "props.cfg") {
            isGrid = true
            shapes(propBody)
            objectName { it.atlasKey.substringAfterLast('/') }
            staticSprite { it.atlasKey }
            group("General") { +PropCfg::z }
            hide(PropCfg::atlasKey, PropCfg::size)
            derive { cfg, _ -> cfg.copy(size = sprites.sizeOf(cfg.atlasKey, PIXELS_PER_UNIT) ?: cfg.size) }
            newObject { _, sprite, _ -> newProp(sprite) }
        }
    }
}

private fun SpriteFiles.idleSize(folder: String): SizeCfg? = sizeOf("$folder/idle_0", PIXELS_PER_UNIT)

/** A frame that shows [sprite], if that is in the [folder] of the object. */
private fun newFrame(folder: String, sprite: String): FrameCfg? {
    if (sprite.substringBeforeLast('/') != folder) return null

    return FrameCfg(sprite.substringAfterLast('/'), FRAME_SECONDS)
}

/** The images are named like `run_0`, which lets the editor fill in animations on its own. */
private fun parseImage(sprite: String): ImageName<Clip, Clip>? {
    val name = sprite.substringAfterLast('/')
    val clipName = name.substringBeforeLast('_')
    val clip = enumEntries<Clip>().firstOrNull { it.name.equals(clipName, ignoreCase = true) }
    val frame = name.substringAfterLast('_').toIntOrNull()
    return if (clip == null || frame == null) null else ImageName(clip, frame)
}

/** A character that shows a sprite folder, offered by its first idle image. */
private fun newCharacter(name: String, sprite: String): NewObject<CharacterCfg>? {
    val folder = sprite.substringBeforeLast('/')
    if (sprite != "$folder/idle_0") return null

    return NewObject("character/$name.cfg", CharacterCfg(atlasKey = folder, size = SizeCfg(0f, 0f)))
}

private fun newProp(sprite: String): NewObject<PropCfg>? {
    if (!sprite.startsWith("props/")) return null

    return NewObject("props.cfg", PropCfg(atlasKey = sprite, size = SizeCfg(0f, 0f)))
}
