package io.github.quillraven.kfgeditor.project

import io.github.quillraven.kfgeditor.config.Animations
import io.github.quillraven.kfgeditor.config.Animations.Companion.NO_DIRECTION
import io.github.quillraven.kfgeditor.config.GroupBuilder
import io.github.quillraven.kfgeditor.config.PropertyLayout
import io.github.quillraven.kfgeditor.config.PropertyPath
import io.github.quillraven.kfgeditor.config.ShapeRole
import io.github.quillraven.kfgeditor.config.allPaths
import io.github.quillraven.kfgeditor.config.files
import io.github.quillraven.kfgeditor.config.pathsOf
import kotlinx.serialization.KSerializer
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.descriptors.elementNames
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.serializer
import java.io.File
import java.nio.file.FileSystems
import kotlin.enums.enumEntries
import kotlin.io.path.Path
import kotlin.reflect.KProperty1

/** Marks the builders of the project DSL, so that a block cannot call functions of an outer block by accident. */
@DslMarker
annotation class KfgDsl

/**
 * The meaning of a sprite file name: frame number [frame] of the animation [type], facing [direction].
 *
 * [direction] is `null` for games without directions.
 */
data class ImageName<A : Enum<A>, D : Enum<D>>(val type: A, val frame: Int, val direction: D? = null)

/**
 * Returns a [KfgProject] that describes a game to the editor, as configured by [build].
 *
 * @param title the name of the game.
 * @param cfgDir the folder of the config files.
 * @param spriteDir the folder of the images.
 * @param pixelsPerUnit the number of sprite pixels per config unit.
 * @throws IllegalArgumentException if a folder does not exist, a config file matches several categories or a category
 * has no field for one of its shapes.
 */
fun kfgProject(
    title: String,
    cfgDir: String,
    spriteDir: String,
    pixelsPerUnit: Float,
    build: KfgProjectBuilder.() -> Unit,
): KfgProject {
    val [cfgFolder, spriteFolder] = listOf(cfgDir, spriteDir).map(::File)
    listOf(cfgFolder, spriteFolder).forEach {
        require(it.isDirectory) { "The folder ${it.absolutePath} does not exist" }
    }
    val categories = KfgProjectBuilder().apply(build).categories
    val claims = categories
        .flatMap { category -> category.files(cfgFolder).map { it to category.name } }
        .groupBy { it.first }
    claims.forEach { [file, claimers] ->
        require(claimers.size == 1) { "${file.name} belongs to several categories: ${claimers.map { it.second }}" }
    }
    return KfgProject(title, cfgFolder, spriteFolder, pixelsPerUnit, categories)
}

/** Builder of a [KfgProject], see [kfgProject]. */
@KfgDsl
class KfgProjectBuilder internal constructor() {
    @PublishedApi
    internal val categories = mutableListOf<Category<*>>()

    /**
     * Adds a category, a tab of the editor, for objects of the serializable class [T].
     *
     * @param name the title of the tab.
     * @param files glob patterns of the config files, relative to the config folder, e.g. `*.cfg`. A file holds one
     * object or a list of objects.
     */
    inline fun <reified T : Any> category(name: String, vararg files: String, build: CategoryBuilder<T>.() -> Unit) {
        categories += CategoryBuilder(name, files.toList(), serializer<T>()).apply(build).build()
    }
}

/** Builder of a [Category] with config class [T], see [KfgProjectBuilder.category]. */
@KfgDsl
class CategoryBuilder<T : Any> @PublishedApi internal constructor(
    private val name: String,
    private val files: List<String>,
    private val serializer: KSerializer<T>,
) {
    private val roles = mutableListOf<ShapeRole>()
    private val groups = mutableMapOf<String, List<PropertyPath>>()
    private val hiddenPaths = mutableListOf<PropertyPath>()
    private var animations: Animations<T, *>? = null
    private var nameOf: ((T) -> String)? = null
    private var stillSpriteOf: ((T) -> String)? = null
    private var stillImageField: String? = null
    private var sizeField: String? = null
    private var folderObjectFile: String? = null
    private var imageObjects: Pair<String, String>? = null
    private val derivations = mutableListOf<(T, SpriteSize?) -> T>()
    private val checks = mutableListOf<(T) -> String?>()
    private var newObject: ((name: String, sprite: String, sprites: List<String>) -> NewObject<T>?)? = null
    private val options = mutableMapOf<String, () -> List<String>>()

    /** Whether the objects are listed as a grid of large sprites by default. `false` by default. */
    var isGrid = false

    /** The shape that is shown as a badge on the objects in the list that have it. `null` (default) for no badge. */
    var badgeRole: ShapeRole? = null

    /** Adds the [roles] that objects of this category can have, listed in this order. See [shape]. */
    fun shapes(vararg roles: ShapeRole) {
        this.roles += roles
    }

    /** Adds a property group titled [name] with the properties added in [build], in that order. */
    fun group(name: String, build: GroupBuilder<T>.() -> Unit) {
        groups[name] = GroupBuilder<T>(serializer.descriptor).apply(build).paths
    }

    /**
     * Hides the [fields] from the property panel, e.g. derived values.
     *
     * Animation and shape fields are never listed there and need no hiding.
     */
    fun hide(vararg fields: KProperty1<T, *>) {
        hiddenPaths += fields.flatMap { serializer.descriptor.pathsOf(it.name) }
    }

    /** Hides the entries of [keys] in the field [map] from the property panel. */
    fun <K : Enum<K>> hide(map: KProperty1<T, Map<K, *>>, keys: List<K>) {
        hiddenPaths += serializer.descriptor.pathsOf(map.name, keys)
    }

    /**
     * Sets the function that returns the name of an object, used in the object list, header and search.
     *
     * Without it, an object is named after its file. Set it for files with several objects.
     */
    fun objectName(name: (T) -> String) {
        nameOf = name
    }

    /**
     * The field with the image of an object without animations: its path in the sprite folder, without extension.
     *
     * Example: `stillImage(PropCfg::atlasKey)`
     */
    fun stillImage(field: KProperty1<T, String>) {
        stillSpriteOf = field
        stillImageField = field.name
    }

    /**
     * **Show:** the image of an object without animations: its path in the sprite folder, without extension.
     *
     * Example: `stillImage { it.atlasKey }`
     */
    fun stillImage(path: (obj: T) -> String) {
        stillSpriteOf = path
        stillImageField = null
    }

    /**
     * The field with the size of an object. The editor fills it in: the size of its image in config units.
     *
     * The field needs a class with `width` and `height` of type [Float]. It is hidden from the property panel and
     * written on save. The image is the still image or the first frame of the first animation.
     *
     * Example: `size(CharacterCfg::size)`
     */
    fun size(field: KProperty1<T, *>) {
        hide(field)
        sizeField = field.name
        derive { value, size -> if (size == null) value else value.with(field.name, size.toJson()) }
    }

    /**
     * The animations in [field]. Each frame of class [F] is one image with a duration.
     *
     * Say in [build] how the editor shows a frame and how it creates one:
     * ```
     * animations(CharacterCfg::clips) {
     *     // show
     *     folder { it.atlasKey }            // images of this object: fox/
     *     image { it.image }                // image of this frame: fox/run_0.png
     *     duration(FrameCfg::duration)      // also saved when you change it
     *     // edit
     *     newFrame { fileName -> FrameCfg(image = fileName, duration = 0.1f) }
     * }
     * ```
     */
    inline fun <reified A : Enum<A>, reified D : Enum<D>, reified F> animations(
        field: KProperty1<T, Map<A, Map<D, List<F>>>>,
        build: AnimationsBuilder<T, A, D, F>.() -> Unit,
    ) {
        val builder = AnimationsBuilder<T, A, D, F>(enumEntries<A>(), enumEntries<D>(), serializer<F>()) {
            defaultDirectedImageName<A, D>(it)
        }
        builder.apply(build)
        addAnimations(
            builder.build<T>(field.name) { value ->
                field.get(value).entries.associate { [type, frames] -> type.name to frames.mapKeys { it.key.name } }
            },
        )
    }

    /** The animations in [field] of a game without directions, see the other [animations]. */
    @JvmName("animationsWithoutDirections")
    inline fun <reified A : Enum<A>, reified F> animations(
        field: KProperty1<T, Map<A, List<F>>>,
        build: AnimationsBuilder<T, A, Nothing, F>.() -> Unit,
    ) {
        val builder = AnimationsBuilder<T, A, Nothing, F>(enumEntries<A>(), emptyList(), serializer<F>()) {
            defaultImageName<A>(it)
        }
        builder.apply(build)
        addAnimations(
            builder.build<T>(field.name) { value ->
                field.get(value).entries.associate { [type, frames] -> type.name to mapOf(NO_DIRECTION to frames) }
            },
        )
    }

    /**
     * Adds a [derivation] that updates values which follow from others, applied on save and when an object is created.
     *
     * [derivation] returns the updated object. `size` is the size in config units of the still image or of the
     * first frame of the first animation, or `null` if that image is missing. Throwing [IllegalArgumentException]
     * prevents saving.
     */
    fun derive(derivation: (value: T, size: SpriteSize?) -> T) {
        derivations += derivation
    }

    /** Adds a validation rule: [problem] returns why an object is invalid, or `null` if it is valid. */
    fun check(problem: (value: T) -> String?) {
        checks += problem
    }

    /**
     * Lets the user create an animated object from a folder of images. The folder name is written into the field of
     * [AnimationsBuilder.folder].
     *
     * All other fields need default values, except the one of [size].
     *
     * Example: `newObject("character/{name}.cfg")`
     *
     * @param file the config file for the new object. `{name}` is replaced by the name that the user types.
     */
    fun newObject(file: String) {
        folderObjectFile = file
        imageObjects = null
        newObject = null
    }

    /**
     * Lets the user create an object from a single image, which is written into the field of [stillImage].
     *
     * All other fields need default values, except the one of [size].
     *
     * Example: `newObject("props.cfg", images = "rock_*")`
     *
     * @param file the config file for the new object. `{name}` is replaced by the name that the user types.
     * @param images a glob pattern for the images to choose from.
     */
    fun newObject(file: String, images: String) {
        imageObjects = file to images
        folderObjectFile = null
        newObject = null
    }

    /**
     * **Edit:** lets the user create an animated object from a folder of images.
     *
     * [create] is the reverse of [AnimationsBuilder.folder]: put the `folder` into the field that `folder { }` reads.
     * The editor then adds the animations from the images of that folder.
     *
     * Example: `newObject("character/{name}.cfg") { folder -> CharacterCfg(atlasKey = folder) }`
     *
     * @param file the config file for the new object. `{name}` is replaced by the name that the user types.
     */
    fun newObject(file: String, create: (folder: String) -> T) = offerObjects { name, sprite, sprites ->
        val folder = sprite.substringBeforeLast('/', "")
        if (folder.isEmpty() || animations?.isFirstImage(sprite, sprites) != true) {
            null
        } else {
            NewObject(file.replace("{name}", name), create(folder))
        }
    }

    /**
     * **Edit:** lets the user create an object without animations from a single image.
     *
     * [create] is the reverse of [stillImage]: put the `image` into the field that `stillImage { }` reads.
     *
     * Example: `newObject("props.cfg", images = "rock_*") { image -> PropCfg(atlasKey = image) }`
     *
     * @param file the config file for the new object. `{name}` is replaced by the name that the user types.
     * @param images a glob pattern for the images to choose from.
     */
    fun newObject(file: String, images: String, create: (image: String) -> T) {
        val matcher = FileSystems.getDefault().getPathMatcher("glob:$images")
        offerObjects { name, sprite, _ ->
            if (matcher.matches(Path(sprite))) NewObject(file.replace("{name}", name), create(sprite)) else null
        }
    }

    internal fun offerObjects(create: (name: String, sprite: String, sprites: List<String>) -> NewObject<T>?) {
        newObject = create
        folderObjectFile = null
        imageObjects = null
    }

    private fun T.with(field: String, value: JsonElement): T {
        val json = Json.encodeToJsonElement(serializer, this) as JsonObject
        return Json.decodeFromJsonElement(serializer, JsonObject(json + (field to value)))
    }

    private fun SpriteSize.toJson() =
        JsonObject(mapOf("width" to JsonPrimitive(width), "height" to JsonPrimitive(height)))

    /** An object with only the [value] in its [field], and a size that is derived later. */
    private fun objectOf(field: String, value: String): T {
        val size = sizeField?.let { it to SpriteSize(0f, 0f).toJson() }
        val json = JsonObject(mapOf(field to JsonPrimitive(value)) + listOfNotNull(size))
        return Json.decodeFromJsonElement(serializer, json)
    }

    // the fields are only known once the whole category is described
    private fun resolveNewObject() {
        fun checked(field: String?, needed: String): String {
            requireNotNull(field) { "Category '$name' needs $needed for newObject" }
            val missing = serializer.descriptor.requiredFields() - setOfNotNull(field, sizeField)
            require(missing.isEmpty()) { "Category '$name' needs default values for $missing for newObject" }
            return field
        }

        folderObjectFile?.let { file ->
            val field = checked(animations?.folderField, "folder(field)")
            newObject(file) { folder -> objectOf(field, folder) }
        }
        imageObjects?.let { [file, images] ->
            val field = checked(stillImageField, "stillImage(field)")
            newObject(file, images) { image -> objectOf(field, image) }
        }
    }

    /** Restricts the text [field], or list of texts, to a selection of [choices]. */
    fun options(field: KProperty1<T, *>, choices: () -> List<String>) {
        options[field.name] = choices
    }

    @PublishedApi
    internal fun addAnimations(animations: Animations<T, *>) {
        this.animations = animations
    }

    @PublishedApi
    internal fun build(): Category<T> {
        resolveNewObject()
        val owners = listOfNotNull(serializer.descriptor, animations?.frameDescriptor)
        // a role can have fields of several config classes, of which a category only keeps its own
        val ownRoles = roles.associateWith { role ->
            val own = role.fields.filter { it.owner in owners }
            require(own.isNotEmpty()) { "Category '$name' has no field for its shape '${role.name}'" }
            if (own.size == role.fields.size) role else ShapeRole(role.name, role.color, own)
        }
        return Category(
            name = name,
            shapeRoles = ownRoles.values.toList(),
            animations = animations,
            isGrid = isGrid,
            badgeRole = badgeRole?.let { ownRoles[it] ?: it },
            filePatterns = files,
            serializer = serializer,
            properties = propertyLayout(),
            nameOf = nameOf,
            stillSpriteOf = stillSpriteOf,
            derivations = derivations,
            checks = checks,
            newObject = newObject,
        )
    }

    private fun propertyLayout(): PropertyLayout {
        val (descriptor) = serializer
        val listed = groups.values.flatten()
        val repeated = listed.groupingBy { it }.eachCount().filterValues { it > 1 }.keys
        require(repeated.isEmpty()) { "Category '$name' lists a property more than once: $repeated" }

        val shapeFields = roles.flatMap { it.fields }.filter { it.owner == descriptor }.map { it.name }
        val shownElsewhere = (shapeFields + listOfNotNull(animations?.fieldName)).toSet()
        val others = descriptor.allPaths().filter { it.field !in shownElsewhere } - listed.toSet() - hiddenPaths.toSet()
        return PropertyLayout(descriptor, groups, others, options.mapValues { it.value() })
    }
}

/** The fields without a default value. */
internal fun SerialDescriptor.requiredFields(): Set<String> =
    elementNames.filterIndexed { index, _ -> !isElementOptional(index) }.toSet()
