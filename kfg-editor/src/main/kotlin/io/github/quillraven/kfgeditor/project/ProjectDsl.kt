package io.github.quillraven.kfgeditor.project

import io.github.quillraven.kfgeditor.config.Animations
import io.github.quillraven.kfgeditor.config.Animations.Companion.NO_DIRECTION
import io.github.quillraven.kfgeditor.config.GroupBuilder
import io.github.quillraven.kfgeditor.config.PropertyLayout
import io.github.quillraven.kfgeditor.config.PropertyPath
import io.github.quillraven.kfgeditor.config.ShapeRole
import io.github.quillraven.kfgeditor.config.allPaths
import io.github.quillraven.kfgeditor.config.fieldType
import io.github.quillraven.kfgeditor.config.files
import io.github.quillraven.kfgeditor.config.isEnterable
import io.github.quillraven.kfgeditor.config.pathsOf
import io.github.quillraven.kfgeditor.config.serialName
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
import java.nio.file.PathMatcher
import kotlin.enums.enumEntries
import kotlin.io.path.Path
import kotlin.reflect.KProperty1

/** Marks the builders of the project DSL, so that a block cannot call functions of an outer block by accident. */
@DslMarker
public annotation class KfgDsl

/**
 * The meaning of a sprite file name: frame number [frame] of the animation [type], facing [direction].
 *
 * [direction] is `null` for games without directions.
 */
public data class ImageName<A : Enum<A>, D : Enum<D>>(val type: A, val frame: Int, val direction: D? = null)

/**
 * Returns a [KfgProject] that describes a game to the editor, as configured by [build].
 *
 * @param title the name of the game.
 * @param cfgDir the folder of the config files.
 * @param spriteDir the folder of the images.
 * @param pixelsPerUnit the number of sprite pixels per config unit, more than 0.
 * @throws IllegalArgumentException if the description is wrong, e.g. a folder does not exist, there is no category or a
 * config file matches several of them.
 */
public fun kfgProject(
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
    require(pixelsPerUnit > 0f) { "pixelsPerUnit must be more than 0 but is $pixelsPerUnit" }
    val categories = KfgProjectBuilder().apply(build).categories
    require(categories.isNotEmpty()) { "The project '$title' needs at least one category" }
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
public class KfgProjectBuilder internal constructor() {
    @PublishedApi
    internal val categories: MutableList<Category<*>> = mutableListOf<Category<*>>()

    /**
     * Adds a category, a tab of the editor, for objects of the serializable class [T].
     *
     * @param name the title of the tab.
     * @param files glob patterns of the config files, relative to the config folder, e.g. `*.cfg`. A file holds one
     * object or a list of objects.
     */
    public inline fun <reified T : Any> category(
        name: String,
        vararg files: String,
        build: CategoryBuilder<T>.() -> Unit,
    ) {
        categories += CategoryBuilder(name, files.toList(), serializer<T>()).apply(build).build()
    }
}

private typealias ObjectRule = (name: String, sprite: String, sprites: List<String>) -> NewObject?

/** Builder of a [Category] with config class [T], see [KfgProjectBuilder.category]. */
@KfgDsl
public class CategoryBuilder<T : Any> @PublishedApi internal constructor(
    private val name: String,
    private val files: List<String>,
    private val serializer: KSerializer<T>,
) {
    private val roles = mutableListOf<ShapeRole>()
    private val groups = mutableMapOf<String, List<PropertyPath>>()
    private val hiddenPaths = mutableListOf<PropertyPath>()
    private var animations: Animations<T, *>? = null
    private var nameOf: ((T) -> String)? = null
    private var nameField: String? = null
    private var stillSpriteOf: ((T) -> String)? = null
    private var stillImageField: String? = null
    private var sizeField: String? = null
    private val derivations = mutableListOf<(T, SpriteSize?) -> T>()
    private val checks = mutableListOf<(T) -> String?>()
    // built at the end, because some need fields of the whole category
    private val rules = mutableListOf<() -> ObjectRule>()
    private val options = mutableMapOf<String, List<String>>()

    /** Whether the objects are listed as a grid of large sprites by default. `false` by default. */
    public var isGrid: Boolean = false

    /**
     * The shape, one of [shapes], that is shown as a badge on the objects in the list that have it. `null` (default)
     * for no badge.
     */
    public var badgeRole: ShapeRole? = null

    /** Adds the [roles] that objects of this category can have, listed in this order. See [shape]. */
    public fun shapes(vararg roles: ShapeRole) {
        this.roles += roles
    }

    /** Adds a property group with the unique title [name] and the properties added in [build], in that order. */
    public fun group(name: String, build: GroupBuilder<T>.() -> Unit) {
        require(name !in groups) { "Category '${this.name}' has several groups called '$name'" }
        groups[name] = GroupBuilder<T>(serializer.descriptor).apply(build).paths
    }

    /**
     * Hides the [fields] from the property panel, e.g. derived values.
     *
     * Animation and shape fields are never listed there and need no hiding.
     */
    public fun hide(vararg fields: KProperty1<T, *>) {
        hiddenPaths += fields.flatMap { serializer.descriptor.pathsOf(it.name) }
    }

    /** Hides the entries of [keys] in the field [map] from the property panel. */
    public fun <K : Enum<K>> hide(map: KProperty1<T, Map<K, *>>, keys: List<K>) {
        hiddenPaths += serializer.descriptor.pathsOf(map.name, keys)
    }

    /**
     * Restricts the text [field], or list of texts, to a selection of [choices].
     *
     * Example: `options(ItemCfg::sound, listOf("coin", "heal"))`
     */
    public fun options(field: KProperty1<T, *>, choices: List<String>) {
        options[field.name] = choices
    }

    /**
     * The field with the name of an object, its key in the config. Set it for files with several objects.
     *
     * The user types the name of a new object, which must not be taken in this category. Several objects can then use
     * the same images.
     *
     * Example: `objectName(ItemCfg::name)`
     */
    public fun objectName(field: KProperty1<T, String>) {
        nameOf = field
        nameField = field.name
    }

    /**
     * The name of an object, if it follows from other values. Without any `objectName`, an object is named after
     * its file.
     *
     * The user cannot type such a name, so in a file with several objects, images whose object name is taken are not
     * offered for a new one. Use `objectName(field)` if names are independent of the images.
     *
     * Example: `objectName { it.atlasKey.substringAfterLast('/') }`
     */
    public fun objectName(name: (T) -> String) {
        nameOf = name
        nameField = null
    }

    /**
     * The field with the image of an object without animations: its path in the sprite folder, without extension.
     *
     * Example: `stillImage(PropCfg::atlasKey)`
     */
    public fun stillImage(field: KProperty1<T, String>) {
        stillSpriteOf = field
        stillImageField = field.name
    }

    /**
     * The image of an object without animations, if it is not simply a field.
     *
     * Example: `stillImage { "props/${it.name}" }`
     */
    public fun stillImage(path: (obj: T) -> String) {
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
    public fun size(field: KProperty1<T, *>) {
        hide(field)
        sizeField = field.name
        derive { value, size -> if (size == null) value else value.with(field.name, size.toJson()) }
    }

    /**
     * The animations in [field]. Each frame of class [F] is one image with a duration, as described in [build]:
     * ```
     * animations(CharacterCfg::animations) {
     *     folder(CharacterCfg::atlasKey)  // the images of a character, e.g. fox/
     *     image(FrameCfg::image)          // the image of a frame, e.g. fox/run_0.png
     *     duration(FrameCfg::duration)    // in seconds
     * }
     * ```
     */
    public inline fun <reified A : Enum<A>, reified D : Enum<D>, reified F> animations(
        field: KProperty1<T, Map<A, Map<D, List<F>>>>,
        build: AnimationsBuilder<T, A, D, F>.() -> Unit,
    ) {
        val types = serializer<A>().descriptor
        val directions = serializer<D>().descriptor
        val builder = AnimationsBuilder<T, A, D, F>(
            enumEntries<A>(), enumEntries<D>(), types, directions, serializer<F>(),
        ) { defaultDirectedImageName<A, D>(it) }
        builder.apply(build)
        addAnimations(
            builder.build(field.name) { value ->
                field.get(value).entries.associate { [type, frames] ->
                    types.serialName(type) to frames.mapKeys { directions.serialName(it.key) }
                }
            },
        )
    }

    /** The animations in [field] of a game without directions, see the other [animations]. */
    @JvmName("animationsWithoutDirections")
    public inline fun <reified A : Enum<A>, reified F> animations(
        field: KProperty1<T, Map<A, List<F>>>,
        build: AnimationsBuilder<T, A, Nothing, F>.() -> Unit,
    ) {
        val types = serializer<A>().descriptor
        val builder = AnimationsBuilder<T, A, Nothing, F>(
            enumEntries<A>(), emptyList(), types, null, serializer<F>(),
        ) { defaultImageName<A>(it) }
        builder.apply(build)
        addAnimations(
            builder.build(field.name) { value ->
                field.get(value).entries.associate { [type, frames] ->
                    types.serialName(type) to mapOf(NO_DIRECTION to frames)
                }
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
    public fun derive(derivation: (value: T, size: SpriteSize?) -> T) {
        derivations += derivation
    }

    /** Adds a validation rule: [problem] returns why an object is invalid, or `null` if it is valid. */
    public fun check(problem: (value: T) -> String?) {
        checks += problem
    }

    /**
     * Adds a rule to create an object from images: from a folder of them for an animated object, or from a single image
     * if [images] is set. The folder is written into the field of [AnimationsBuilder.folder], the image into the one of
     * [stillImage]. The editor also fills in the fields of [size] and [objectName].
     *
     * Any other field without a default value is empty at first and marked in the property panel. Saving waits until the
     * user entered it. That works for texts, numbers, booleans and enums that are not hidden; other fields need a
     * default value.
     *
     * A rule for folders accepts the first image of a folder: of the first animation type, by direction and then by
     * frame number. Images directly in the sprite folder are left to other rules.
     *
     * A category can have several rules, one per `newObject` call. For the image that the user picks, they are asked in
     * the order in which they are written, and the first one that can make an object from it is used. An image that no
     * rule accepts is not offered.
     *
     * Examples:
     * ```
     * newObject("character/{name}.cfg")            // any folder of images
     * newObject("items.cfg", folders = "item_*")   // a folder with a matching path
     * newObject("props.cfg", images = "prop_*")    // a single image
     * ```
     *
     * @param file the config file for the new object. `{name}` is replaced by the name that the user types.
     * @param images a glob pattern for the path of a single image in the sprite folder, without extension. `*` does not
     * cross a `/`, but `**` does.
     * @param folders a glob pattern for the path of a folder in the sprite folder. By default, every folder is accepted.
     * It cannot be combined with [images].
     */
    public fun newObject(file: String, images: String? = null, folders: String? = null) {
        require(images == null || folders == null) { "newObject of category '$name' cannot have both images and folders" }
        rules += {
            if (images != null) {
                val field = checked(stillImageField, "stillImage(field)")
                imageRule(file, images) { image -> objectOf(field, image) }
            } else {
                val field = checked(animations?.folderField, "folder(field)")
                val matcher = folders?.let(::globMatcher)
                folderRule(file) { folder ->
                    if (matcher == null || matcher.matches(Path(folder))) objectOf(field, folder) else null
                }
            }
        }
    }

    /**
     * Like `newObject(file)`, but [create] makes the object from the folder, or returns `null` to leave it to other
     * rules. The editor then adds the animations from the images of the folder.
     *
     * Example: `newObject("effect.cfg") { folder -> if (folder.startsWith("effect/")) EffectCfg(folder) else null }`
     */
    public fun newObject(file: String, create: (folder: String) -> T?) {
        rules += { folderRule(file) { folder -> create(folder)?.toJson() } }
    }

    /**
     * Like `newObject(file, images)`, but [create] makes the object from the path of the image, or returns `null` to
     * leave it to other rules.
     *
     * Example: `newObject("props.cfg", images = "prop_*") { image -> PropCfg(atlasKey = image) }`
     */
    public fun newObject(file: String, images: String, create: (image: String) -> T?) {
        rules += { imageRule(file, images) { image -> create(image)?.toJson() } }
    }

    private fun folderRule(file: String, create: (folder: String) -> JsonObject?): ObjectRule = { name, sprite, sprites ->
        val folder = sprite.substringBeforeLast('/', "")
        val isOffered = folder.isNotEmpty() && animations?.isFirstImage(sprite, sprites) == true
        val json = if (isOffered) create(folder) else null
        json?.let { NewObject(file.replace("{name}", name), it) }
    }

    private fun imageRule(file: String, images: String, create: (image: String) -> JsonObject?): ObjectRule {
        val matcher = globMatcher(images)
        return { name, sprite, _ ->
            val json = if (matcher.matches(Path(sprite))) create(sprite) else null
            json?.let { NewObject(file.replace("{name}", name), it) }
        }
    }

    private fun globMatcher(pattern: String): PathMatcher = FileSystems.getDefault().getPathMatcher("glob:$pattern")

    private fun T.toJson(): JsonObject = Json.encodeToJsonElement(serializer, this) as JsonObject

    private fun T.with(field: String, value: JsonElement): T =
        Json.decodeFromJsonElement(serializer, JsonObject(toJson() + (field to value)))

    private fun SpriteSize.toJson() =
        JsonObject(mapOf("width" to JsonPrimitive(width), "height" to JsonPrimitive(height)))

    /** The json of an object with only the [value] in its [field], and a name and size that are filled in later. */
    private fun objectOf(field: String, value: String): JsonObject {
        val size = sizeField?.let { it to SpriteSize(0f, 0f).toJson() }
        val name = nameField?.let { it to JsonPrimitive("") }
        return JsonObject(listOfNotNull(name, size).toMap() + (field to JsonPrimitive(value)))
    }

    private fun checked(field: String?, needed: String): String {
        requireNotNull(field) { "Category '$name' needs $needed for newObject" }
        val (descriptor) = serializer
        val missing = (descriptor.requiredFields() - setOfNotNull(field, sizeField, nameField))
            .filterNot { descriptor.fieldType(it).isEnterable && PropertyPath(it) !in hiddenPaths }
        require(missing.isEmpty()) { "Category '$name' needs default values for $missing for newObject" }
        return field
    }

    @PublishedApi
    internal fun addAnimations(animations: Animations<T, *>) {
        this.animations = animations
    }

    @PublishedApi
    internal fun build(): Category<T> {
        // fails for a field that the config does not have; the other fields are checked where they are added
        val fields = listOfNotNull(nameField, stillImageField, animations?.fieldName, animations?.folderField)
        (fields + options.keys).forEach(serializer.descriptor::fieldType)
        val objectRules = rules.map { it() }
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
            badgeRole = badgeRole?.let { badge ->
                requireNotNull(ownRoles[badge]) { "Category '$name' needs its badge '${badge.name}' in shapes()" }
            },
            filePatterns = files,
            serializer = serializer,
            properties = propertyLayout(),
            nameOf = nameOf,
            nameField = nameField,
            stillSpriteOf = stillSpriteOf,
            derivations = derivations,
            checks = checks,
            newObject = objectRules.takeIf { it.isNotEmpty() }?.let {
                { name, sprite, sprites -> objectRules.firstNotNullOfOrNull { it(name, sprite, sprites) } }
            },
        )
    }

    private fun propertyLayout(): PropertyLayout {
        val (descriptor) = serializer
        val listed = groups.values.flatten()
        val repeated = listed.groupingBy { it }.eachCount().filterValues { it > 1 }.keys
        require(repeated.isEmpty()) { "Category '$name' lists a property more than once: $repeated" }

        val shapeFields = roles.flatMap { it.fields }.filter { it.owner == descriptor }.map { it.name }
        val shownElsewhere = (shapeFields + listOfNotNull(animations?.fieldName)).toSet()
        val others = descriptor.allPaths().filter { it.field !in shownElsewhere && it.field != nameField } - listed.toSet() - hiddenPaths.toSet()
        return PropertyLayout(descriptor, groups, others, options)
    }
}

/** The fields without a default value. */
internal fun SerialDescriptor.requiredFields(): Set<String> =
    elementNames.filterIndexed { index, _ -> !isElementOptional(index) }.toSet()
