package io.github.quillraven.kfgeditor.project

import io.github.quillraven.kfgeditor.config.Animations
import io.github.quillraven.kfgeditor.config.Bounds
import io.github.quillraven.kfgeditor.config.PropertyLayout
import io.github.quillraven.kfgeditor.config.ShapeRole
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.JsonObject
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import javax.imageio.ImageIO

/**
 * What the editor knows about a game, see [kfgProject]. The config files of the [categories] are in [cfgDir], the
 * .png files of the sprites in [spriteDir].
 */
public class KfgProject internal constructor(
    public val title: String,
    public val cfgDir: File,
    public val spriteDir: File,
    public val pixelsPerUnit: Float,
    internal val categories: List<Category<*>>,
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
public data class SpriteSize(val width: Float, val height: Float)

/** Objects of one kind, e.g. props, that share the config class [T], their shapes and their animation types. */
@PublishedApi
internal class Category<T : Any>(
    val name: String,
    val shapeRoles: List<ShapeRole>,
    val animations: Animations<T, *>?,
    val isGrid: Boolean,
    val badgeRole: ShapeRole?,
    val filePatterns: List<String>,
    val serializer: KSerializer<T>,
    val properties: PropertyLayout,
    val nameOf: ((T) -> String)?,
    val nameField: String?,
    val stillSpriteOf: ((T) -> String)?,
    val derivations: List<(T, SpriteSize?) -> T>,
    val checks: List<(T) -> String?>,
    val newObject: ((name: String, sprite: String, sprites: List<String>) -> NewObject?)?,
) {
    /** Whether the object name is the one of its file, so that a new object needs one. */
    val isNamedByFile: Boolean
        get() = nameOf == null

    /** Whether the user types the name of a new object. */
    val needsName: Boolean
        get() = isNamedByFile || nameField != null
}

/** The [json] of a new object for the [file]. It can lack required values, which the user enters. */
internal class NewObject(val file: String, val json: JsonObject)
