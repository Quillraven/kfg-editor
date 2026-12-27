package io.github.quillraven.kfgeditor.config

import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlin.math.roundToInt

internal typealias AnimationFrames<F> = Map<String, Map<String, List<F>>>

@PublishedApi
internal class ParsedImage @PublishedApi internal constructor(val type: String, val direction: String, val frame: Int)

@PublishedApi
internal class Animations<T, F>(
    val types: List<String>,
    val directions: List<String>,
    val frameDescriptor: SerialDescriptor,
    val fieldName: String,
    val secondsName: String,
    val folderField: String?,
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

    val canCreateFrames: Boolean
        get() = frameOf != null

    fun newFrame(value: T, sprite: String): JsonObject? = frameOf?.invoke(value, sprite)

    fun parseImage(sprite: String): ParsedImage? = parser?.invoke(sprite)

    fun isFirstImage(sprite: String, sprites: List<String>): Boolean {
        fun ParsedImage.isFirstType() = type == types.firstOrNull() && direction in directions
        if (parseImage(sprite)?.isFirstType() != true) return false

        val folder = sprite.substringBeforeLast('/')
        val first = sprites
            .filter { it.substringBeforeLast('/') == folder }
            .mapNotNull { file -> parseImage(file)?.takeIf { it.isFirstType() }?.let { file to it } }
            .minWithOrNull(compareBy({ directions.indexOf(it.second.direction) }, { it.second.frame }))
        return first?.first == sprite
    }

    fun read(value: T, json: JsonObject, roles: List<ShapeRole>): AnimationFrames<Frame> =
        framesOf(value).mapValues { [type, directions] ->
            directions.mapValues { [direction, frames] ->
                val frameJsons = frameJsons(json, FrameList(type, direction))
                frames.mapIndexed { index, frame ->
                    val shapes = roles.flatMap { role ->
                        role.readShapes(frameJsons[index], frameDescriptor, isFrameShape = true)
                    }
                    Frame(sprite(value, frame), (seconds(frame) * 1000f).roundToInt(), shapes)
                }
            }
        }

    fun frameJsons(json: JsonObject, list: FrameList): List<JsonObject> {
        val types = json.child(fieldName)
        val frames = when (list.direction) {
            NO_DIRECTION -> types.getValue(list.type)
            else -> types.child(list.type).getValue(list.direction)
        }
        return (frames as JsonArray).map { it as JsonObject }
    }
}
