package io.github.quillraven.kfgeditor.project

import io.github.quillraven.kfgeditor.config.Animations
import io.github.quillraven.kfgeditor.config.Bounds
import io.github.quillraven.kfgeditor.config.PropertyLayout
import io.github.quillraven.kfgeditor.config.ShapeRole
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.JsonObject
import java.io.File
import java.io.IOException
import java.util.Optional
import java.util.concurrent.ConcurrentHashMap
import javax.imageio.ImageIO
import kotlin.jvm.optionals.getOrNull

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
    internal val spriteFiles by lazy { SpriteFiles(spriteDir) }

    private val spriteSizes = ConcurrentHashMap<File, Optional<SpriteSize>>()

    /** The size of the [sprite], or `null` if its image is missing or unreadable. */
    internal fun spriteSize(sprite: String): SpriteSize? {
        val file = spriteFiles[sprite] ?: return null
        return spriteSizes.computeIfAbsent(file) { Optional.ofNullable(readSize(it)) }.getOrNull()
    }

    private fun readSize(file: File): SpriteSize? {
        val image = try {
            ImageIO.read(file)
        } catch (_: IOException) {
            null
        }
        return image?.let { SpriteSize(it.width / pixelsPerUnit, it.height / pixelsPerUnit) }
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

@PublishedApi
internal class Category<T : Any>(
    val name: String,
    val shapeRoles: List<ShapeRole>,
    val animations: Animations<T, *>?,
    val isGrid: Boolean,
    val badgeRole: ShapeRole?,
    val filePattern: String,
    val serializer: KSerializer<T>,
    val properties: PropertyLayout,
    val nameOf: ((T) -> String)?,
    val nameField: String?,
    val imagePathOf: ((T) -> String)?,
    val imagePathField: String?,
    val derivations: List<(T, SpriteSize?) -> T>,
    val checks: List<(T, MutableList<String>) -> Unit>,
    val newObject: ((name: String, sprite: String, sprites: List<String>) -> NewObject?)?,
) {
    val isNamedByFile: Boolean
        get() = nameOf == null

    val needsName: Boolean
        get() = isNamedByFile || nameField != null
}

internal class NewObject(val file: String, val imagePath: String, val json: JsonObject)
