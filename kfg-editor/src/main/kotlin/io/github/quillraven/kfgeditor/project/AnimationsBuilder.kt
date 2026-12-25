package io.github.quillraven.kfgeditor.project

import io.github.quillraven.kfgeditor.config.AnimationFrames
import io.github.quillraven.kfgeditor.config.Animations
import io.github.quillraven.kfgeditor.config.Animations.Companion.NO_DIRECTION
import io.github.quillraven.kfgeditor.config.ParsedImage
import io.github.quillraven.kfgeditor.config.fieldType
import io.github.quillraven.kfgeditor.config.serialName
import kotlinx.serialization.KSerializer
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlin.reflect.KProperty1

/**
 * Describes the frames of an animation, see [CategoryBuilder.animations].
 *
 * The editor needs [image] and [duration]. If [image] names a field, e.g. `image(FrameCfg::image)`, it can also add
 * frames. Otherwise, it needs [newFrame] for that.
 * The image of a frame is the file `{folder}/{image}.png` in the sprite folder.
 */
@KfgDsl
class AnimationsBuilder<T, A : Enum<A>, D : Enum<D>, F> @PublishedApi internal constructor(
    private var types: List<A>,
    private var directions: List<D>,
    private val typeDescriptor: SerialDescriptor,
    private val directionDescriptor: SerialDescriptor?,
    private val frameSerializer: KSerializer<F>,
    private var parser: (path: String) -> ImageName<A, D>?,
) {
    private var folderOf: (T) -> String = { "" }
    private var folderField: String? = null
    private var imageOf: ((F) -> String)? = null
    private var imageField: String? = null
    private var defaultSeconds = 0.1f
    private var durationField: KProperty1<F, Float>? = null
    private var createFrame: ((String) -> F?)? = null

    /**
     * The field with the folder of an object's images. By default, the images are in the sprite folder itself.
     *
     * Example: `folder(CharacterCfg::atlasKey)`
     */
    fun folder(field: KProperty1<T, String>) {
        folderOf = field
        folderField = field.name
    }

    /**
     * **Show:** the folder with the images of an object, if it is not simply a field.
     *
     * Example: `folder { it.atlasKey }`
     */
    fun folder(folder: (obj: T) -> String) {
        folderOf = folder
        folderField = null
    }

    /**
     * **Required:** the field with the image of a frame: its file name in the [folder], without extension.
     *
     * The editor writes this field when you add a frame or change its image. Adding frames requires that all other
     * fields, except the duration, have default values.
     *
     * Example: `image(FrameCfg::image)`
     */
    fun image(field: KProperty1<F, String>) {
        imageOf = field
        imageField = field.name
    }

    /**
     * **Show (required):** the image of a frame, if it is not simply a field. Adding frames then needs [newFrame].
     *
     * Example: `image { "${it.name}_${it.index}" }`
     */
    fun image(image: (frame: F) -> String) {
        imageOf = image
        imageField = null
    }

    /**
     * **Show and edit (required):** the field with the duration of a frame, in seconds.
     *
     * Example: `duration(FrameCfg::duration)`
     *
     * @param default the duration of a frame that the editor creates from [image].
     */
    fun duration(field: KProperty1<F, Float>, default: Float = 0.1f) {
        durationField = field
        defaultSeconds = default
    }

    /**
     * **Edit:** creates the frame for an image. It is the reverse of [image]. Only needed if [image] does not name a
     * field.
     *
     * The frame is saved in the config. Return `null` if the file name does not fit. Changing the image of a frame
     * keeps its duration and every field that the new frame leaves at its default.
     *
     * Example: `newFrame { fileName -> FrameCfg(image = fileName, duration = 0.1f) }`
     */
    fun newFrame(create: (fileName: String) -> F?) {
        createFrame = create
    }

    /** The animation types that the editor offers. By default, all of them. */
    fun types(vararg types: A) {
        this.types = types.toList()
    }

    /** The directions that the editor offers. By default, all of them. */
    fun directions(vararg directions: D) {
        this.directions = directions.toList()
    }

    /**
     * Tells what an image shows, so that the editor can create whole animations from images. Only needed if your files
     * are not named `{type}_{frame}` or `{type}_{direction}_{frame}`.
     *
     * [parse] receives the path in the sprite folder and returns `null` for images that are not part of an animation.
     */
    fun parseImage(parse: (path: String) -> ImageName<A, D>?) {
        parser = parse
    }

    @PublishedApi
    internal fun build(fieldName: String, framesOf: (T) -> AnimationFrames<F>): Animations<T, F> {
        val image = requireNotNull(imageOf) { "animations of '$fieldName' needs image { }" }
        val duration = requireNotNull(durationField) { "animations of '$fieldName' needs duration()" }
        // fails for a field that the config does not have
        listOfNotNull(imageField, duration.name).forEach(frameSerializer.descriptor::fieldType)
        val folder = folderOf
        val parse = parser

        fun pathOf(obj: T, frame: F): String =
            folder(obj).let { if (it.isEmpty()) image(frame) else "$it/${image(frame)}" }

        return Animations(
            types = types.map(typeDescriptor::serialName),
            directions = directions.map(::nameOf).ifEmpty { listOf(NO_DIRECTION) },
            frameDescriptor = frameSerializer.descriptor,
            fieldName = fieldName,
            framesOf = framesOf,
            sprite = ::pathOf,
            secondsName = duration.name,
            seconds = duration,
            folderField = folderField,
            frameOf = (createFrame ?: imageField?.let { frameFromField(it, duration.name) })?.let { create ->
                { obj, path ->
                    val prefix = folder(obj).let { if (it.isEmpty()) "" else "$it/" }
                    path.takeIf { it.startsWith(prefix) }
                        ?.let { create(it.removePrefix(prefix)) }
                        // the frame must show the image again, e.g. not one of a subfolder
                        ?.takeIf { isSameSprite(pathOf(obj, it), path) }
                        ?.let { Json.encodeToJsonElement(frameSerializer, it) as JsonObject }
                }
            },
            parser = { path ->
                parse(path)?.let { [type, frame, direction] ->
                    ParsedImage(typeDescriptor.serialName(type), nameOf(direction), frame)
                }
            },
        )
    }

    private fun nameOf(direction: D?): String =
        if (direction == null) NO_DIRECTION else requireNotNull(directionDescriptor).serialName(direction)

    /** Creates frames by setting the image and duration fields, or null if the frame class requires more. */
    private fun frameFromField(image: String, duration: String): ((String) -> F?)? {
        if (frameSerializer.descriptor.requiredFields().any { it != image && it != duration }) return null

        return { fileName ->
            val json = JsonObject(mapOf(image to JsonPrimitive(fileName), duration to JsonPrimitive(defaultSeconds)))
            Json.decodeFromJsonElement(frameSerializer, json)
        }
    }
}
