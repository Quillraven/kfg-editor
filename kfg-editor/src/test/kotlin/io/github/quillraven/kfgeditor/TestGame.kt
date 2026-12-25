package io.github.quillraven.kfgeditor

import androidx.compose.ui.graphics.Color
import io.github.quillraven.kfgeditor.config.shape
import io.github.quillraven.kfgeditor.project.KfgProject
import io.github.quillraven.kfgeditor.project.ImageName
import io.github.quillraven.kfgeditor.project.NewObject
import io.github.quillraven.kfgeditor.project.kfgProject
import kotlinx.serialization.Serializable
import java.io.File

// a side-view game without directions and with names of its own
@Serializable
internal data class BoxCfg(val x: Float, val y: Float, val width: Float, val height: Float)

@Serializable
internal data class BallCfg(val x: Float, val y: Float, val radius: Float)

@Serializable
internal data class ClipFrame(val image: String, val time: Float, val hits: List<BallCfg> = emptyList())

@Serializable
internal enum class Clip { STAND, JUMP }

@Serializable
internal data class HeroCfg(val body: BoxCfg? = null, val feet: BoxCfg? = null, val clips: Map<Clip, List<ClipFrame>>)

internal val HERO_FILE = "hero.cfg" to """{
    "body": { "x": 0, "y": 0, "width": 4, "height": 4 },
    "feet": { "x": 1, "y": 0, "width": 2, "height": 1 },
    "clips": {
        "JUMP": [{ "image": "j", "time": 0.1 }],
        "STAND": [
            { "image": "a", "time": 0.1, "hits": [{ "x": 2, "y": 3, "radius": 1 }] },
            { "image": "b", "time": 0.2 }
        ]
    }
}"""

/** A category of heroes per pattern, with a config unit of 10 pixels. */
internal fun boxGame(dir: File, vararg patterns: String): KfgProject =
    kfgProject("Test", dir.path, dir.path, pixelsPerUnit = 10f) {
        val hit = shape("Hit", color = Color.Red) { circle(ClipFrame::hits) }
        val feet = shape("Feet", color = Color.Blue) { rect(HeroCfg::feet) }
        patterns.forEach { pattern ->
            // a role per category, as for categories with different config classes
            val body = shape("Body", color = Color.Green) { rect(HeroCfg::body) }
            category<HeroCfg>("Heroes $pattern", pattern) {
                shapes(hit, body, feet)
                animations(
                    HeroCfg::clips,
                    sprite = { _, (image) -> image },
                    seconds = ClipFrame::time,
                    newFrame = { _, sprite -> ClipFrame(sprite, 0.5f) },
                    parseImage = { sprite ->
                        val name = sprite.substringBeforeLast('_')
                        val frame = sprite.substringAfterLast('_').toIntOrNull()
                        val clip = Clip.entries.firstOrNull { it.name.lowercase() == name }
                        if (clip == null || frame == null) null else ImageName<Clip, Clip>(clip, frame)
                    },
                )
                check { hero, _ -> if (hero.body == null) "It has no body" else null }
                newObject { name, sprite, _ ->
                    // a numbered image leaves the animations to the editor
                    val stand = mapOf(Clip.STAND to listOf(ClipFrame(sprite, 0.1f)))
                    val clips = if ('_' in sprite) emptyMap() else stand
                    NewObject("$name.cfg", HeroCfg(clips = clips))
                }
            }
        }
    }
