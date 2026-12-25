package io.github.quillraven.kfgeditor.config

import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlin.math.roundToInt

/** The frames by animation type and then by direction. */
typealias AnimationFrames<F> = Map<String, Map<String, List<F>>>

@PublishedApi
internal class ParsedImage @PublishedApi internal constructor(val type: String, val direction: String, val frame: Int)

/**
 * How the config class [T] stores its animations with frames of the class [F]. [types] and [directions] are the ones
 * that the editor offers; [directions] is only [NO_DIRECTION] if the animations have none.
 */
class Animations<T, F> @PublishedApi internal constructor(
    val types: List<String>,
    val directions: List<String>,
    internal val frameDescriptor: SerialDescriptor,
    internal val fieldName: String,
    internal val secondsName: String,
    internal val folderField: String?,
    private val framesOf: (T) -> AnimationFrames<F>,
    private val sprite: (T, F) -> String,
    private val seconds: (F) -> Float,
    private val frameOf: ((T, String) -> JsonObject?)?,
    private val parser: ((sprite: String) -> ParsedImage?)?,
) {
    @PublishedApi
    internal companion object {
        @PublishedApi
        internal const val NO_DIRECTION = ""
    }

    internal val canCreateFrames: Boolean
        get() = frameOf != null

    /** The json of a frame of [value] without shapes that shows the [sprite], or null if it cannot show it. */
    internal fun newFrame(value: T, sprite: String): JsonObject? = frameOf?.invoke(value, sprite)

    /** What the file of the [sprite] is named after, or null if the game has no naming rule for it. */
    internal fun parseImage(sprite: String): ParsedImage? = parser?.invoke(sprite)

    /**
     * Whether [sprite] is the first image of the first type in its folder, by direction and then by frame number. The
     * folder is that of [sprite], and [sprites] are all files.
     */
    internal fun isFirstImage(sprite: String, sprites: List<String>): Boolean {
        fun ParsedImage.isFirstType() = type == types.firstOrNull() && direction in directions
        if (parseImage(sprite)?.isFirstType() != true) return false

        val folder = sprite.substringBeforeLast('/')
        val first = sprites
            .filter { it.substringBeforeLast('/') == folder }
            .mapNotNull { file -> parseImage(file)?.takeIf { it.isFirstType() }?.let { file to it } }
            .minWithOrNull(compareBy({ directions.indexOf(it.second.direction) }, { it.second.frame }))
        return first?.first == sprite
    }

    internal fun read(value: T, json: JsonObject, roles: List<ShapeRole>): AnimationFrames<Frame> =
        framesOf(value).mapValues { [type, directions] ->
            directions.mapValues { [direction, frames] ->
                val frameJsons = frameJsons(json, type, direction)
                frames.mapIndexed { index, frame ->
                    val shapes = roles.flatMap { role ->
                        role.readShapes(frameJsons[index] as JsonObject, frameDescriptor, isFrameShape = true) +
                                role.locateShapes(value as Any, frame as Any, type, index)
                    }
                    Frame(sprite(value, frame), (seconds(frame) * 1000f).roundToInt(), shapes)
                }
            }
        }

    private fun frameJsons(json: JsonObject, type: String, direction: String): JsonArray {
        val typeJson = json.child(fieldName).child(type)
        return (if (direction == NO_DIRECTION) typeJson else typeJson.child(direction)) as JsonArray
    }

    private fun JsonElement.child(key: String): JsonElement = (this as JsonObject).getValue(key)

    private fun ShapeRole.locateShapes(config: Any, frame: Any, animation: String, frameIdx: Int): List<Shape> =
        fields.flatMap { (geometry, owner, name, locate) ->
            if (locate == null) return@flatMap emptyList()

            val target = if (owner == frameDescriptor) frame else config
            locate(target, animation, frameIdx).mapIndexed { index, bounds ->
                Shape(this, geometry, bounds, ShapeId(name, index, isFrameShape = owner == frameDescriptor))
            }
        }
}
