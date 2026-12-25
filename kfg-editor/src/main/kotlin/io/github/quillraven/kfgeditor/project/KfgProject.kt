package io.github.quillraven.kfgeditor.project

import io.github.quillraven.kfgeditor.config.Animations
import io.github.quillraven.kfgeditor.config.Bounds
import io.github.quillraven.kfgeditor.config.PropertyLayout
import io.github.quillraven.kfgeditor.config.ShapeRole
import kotlinx.serialization.KSerializer
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import javax.imageio.ImageIO

/**
 * What the editor knows about a game, see [kfgProject]. The config files of the [categories] are in [cfgDir], the
 * .png files of the sprites in [spriteDir].
 */
class KfgProject internal constructor(
    val title: String,
    val cfgDir: File,
    val spriteDir: File,
    val pixelsPerUnit: Float,
    val categories: List<Category<*>>,
) {
    /** The images, read at the first use and shared by the whole editor. */
    internal val spriteFiles by lazy { SpriteFiles(spriteDir) }

    // sizes are derived again after every edit, which must not read the image each time
    private val spriteSizes = ConcurrentHashMap<File, SpriteSize>()

    internal fun spriteSize(sprite: String): SpriteSize? {
        val file = spriteFiles[sprite] ?: return null
        return spriteSizes[file] ?: ImageIO.read(file)
            ?.let { SpriteSize(it.width / pixelsPerUnit, it.height / pixelsPerUnit) }
            ?.also { spriteSizes[file] = it }
    }

    internal fun toUnits(bounds: Bounds, spriteHeight: Int): Bounds {
        val (x, y, width, height) = bounds
        return Bounds(
            x = x / pixelsPerUnit,
            y = (spriteHeight - y - height) / pixelsPerUnit,
            width = width / pixelsPerUnit,
            height = height / pixelsPerUnit,
        )
    }

    internal fun toPixels(bounds: Bounds, spriteHeight: Int): Bounds {
        val (x, y, width, height) = bounds
        return Bounds(
            x = x * pixelsPerUnit,
            y = spriteHeight - (y + height) * pixelsPerUnit,
            width = width * pixelsPerUnit,
            height = height * pixelsPerUnit,
        )
    }
}

/** The size of a sprite in config units. */
data class SpriteSize(val width: Float, val height: Float)

/** Objects of one kind, e.g. props, that share the config class [T], their shapes and their animation types. */
class Category<T : Any> internal constructor(
    val name: String,
    val shapeRoles: List<ShapeRole>,
    val animations: Animations<T, *>?,
    val isGrid: Boolean,
    val badgeRole: ShapeRole?,
    internal val filePatterns: List<String>,
    internal val serializer: KSerializer<T>,
    internal val properties: PropertyLayout,
    internal val nameOf: ((T) -> String)?,
    internal val nameField: String?,
    internal val stillSpriteOf: ((T) -> String)?,
    internal val derivations: List<(T, SpriteSize?) -> T>,
    internal val checks: List<(T) -> String?>,
    internal val newObject: ((name: String, sprite: String, sprites: List<String>) -> NewObject<T>?)?,
) {
    /** Whether the object name is the one of its file, so that a new object needs one. */
    internal val isNamedByFile: Boolean
        get() = nameOf == null

    /** Whether the user types the name of a new object. */
    internal val needsName: Boolean
        get() = isNamedByFile || nameField != null
}

internal class NewObject<T>(val file: String, val value: T)
