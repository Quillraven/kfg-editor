package io.github.quillraven.kfgeditor.demo.slime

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

private const val SPRITE_DIR = "assets/slime/sprite"
private const val PIXELS_PER_UNIT = 32f
private const val FRAME_SECONDS = 0.1f

fun main(): Unit = runKfgEditor(
    slimeProject(),
    placement = WindowPlacement.Maximized,
    size = DpSize(1440.dp, 900.dp),
    settingsPath = "io/github/quillraven/kfgeditor/demo",
    icon = "green-slime/idle_down_1",
)

fun slimeProject(cfgDir: String = "assets/slime/cfg"): KfgProject {
    val sprites = SpriteFiles(File(SPRITE_DIR))

    return kfgProject("Slime demo", cfgDir, SPRITE_DIR, PIXELS_PER_UNIT) {
        val hurtbox = shape("Hurtbox", Color(0xff5fb4ff)) { rect(KeyFrameCfg::hurtboxes) }
        val hitbox = shape("Hitbox", Color(0xffff6b6b)) { rect(KeyFrameCfg::hitboxes) }
        // one role per config class that has a collision box
        val collision = shape("Collision", Color(0xffffd166)) { rect(SlimeCfg::collisionBox) }
        val propCollision = shape("Collision", Color(0xffffd166)) { rect(PropCfg::collisionBox) }

        category<SlimeCfg>("Slimes", "slime/*.cfg") {
            shapes(hurtbox, hitbox, collision)
            animations(
                SlimeCfg::keyFrames,
                sprite = { cfg, frame -> "${cfg.atlasKey}/${frame.atlasKey}_${frame.frameIdx}" },
                seconds = KeyFrameCfg::duration,
                newFrame = ::newFrame,
                parseImage = ::parseImage,
            )
            group("Combat") {
                keys(SlimeCfg::stats, Stat.HEALTH, Stat.REGENERATION, Stat.SPEED, Stat.DAMAGE)
                +SlimeCfg::aggroRadius
            }
            group("Loot") { +SlimeCfg::loot }
            group("Visual") { +SlimeCfg::atlasKey }
            // follows from the sprite
            hide(SlimeCfg::size)
            derive { cfg, _ ->
                cfg.copy(size = sprites.sizeOf("${cfg.atlasKey}/idle_down_1", PIXELS_PER_UNIT) ?: cfg.size)
            }
            check { cfg, _ ->
                val isWrong = cfg.loot.any { it.minCount > it.maxCount }
                if (isWrong) "A loot has a larger minimum than maximum count" else null
            }
            newObject { name, sprite, _ -> newSlime(name, sprite) }
        }

        category<PropCfg>("Props", "props.cfg") {
            isGrid = true
            shapes(propCollision)
            objectName { it.atlasKey.substringAfterLast('/') }
            staticSprite { it.atlasKey }
            group("General") { +PropCfg::z }
            hide(PropCfg::atlasKey, PropCfg::size)
            derive { cfg, _ -> cfg.copy(size = sprites.sizeOf(cfg.atlasKey, PIXELS_PER_UNIT) ?: cfg.size) }
            newObject { _, sprite, _ -> newProp(sprite) }
        }
    }
}

/** A frame that shows [sprite], if that is in the folder of [cfg]. */
private fun newFrame(cfg: SlimeCfg, sprite: String): KeyFrameCfg? {
    if (sprite.substringBeforeLast('/') != cfg.atlasKey) return null

    val file = sprite.substringAfterLast('/')
    val index = file.substringAfterLast('_').toIntOrNull() ?: return null
    return KeyFrameCfg(file.substringBeforeLast('_'), index, FRAME_SECONDS)
}

/** The images are named like `attack_down_1`, which lets the editor fill in animations on its own. */
private fun parseImage(sprite: String): ImageName<AnimationType, Direction>? {
    val parts = sprite.substringAfterLast('/').split('_')
    if (parts.size != 3) return null

    val [typeName, directionName, frameName] = parts
    val type = enumEntries<AnimationType>().firstOrNull { it.name.equals(typeName, ignoreCase = true) }
    val direction = enumEntries<Direction>().firstOrNull { it.name.equals(directionName, ignoreCase = true) }
    val frame = frameName.toIntOrNull()
    return if (type == null || direction == null || frame == null) null else ImageName(type, frame, direction)
}

/** A slime that shows a sprite folder, offered by its first idle image. */
private fun newSlime(name: String, sprite: String): NewObject<SlimeCfg>? {
    val folder = sprite.substringBeforeLast('/')
    if (sprite != "$folder/idle_down_1") return null

    return NewObject("slime/$name.cfg", SlimeCfg(atlasKey = folder, size = SizeCfg(0f, 0f)))
}

private fun newProp(sprite: String): NewObject<PropCfg>? {
    if (!sprite.startsWith("props/")) return null

    return NewObject("props.cfg", PropCfg(atlasKey = sprite, size = SizeCfg(0f, 0f)))
}
