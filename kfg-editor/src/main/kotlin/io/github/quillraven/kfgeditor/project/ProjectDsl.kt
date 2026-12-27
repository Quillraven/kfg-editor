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
     * With [newFromFolder] or [newFromImage], the user can create objects. Their images are written into the field of
     * [AnimationsBuilder.folder] or [CategoryBuilder.stillImage]. In the patterns, `*` stands for one level of folders
     * and `**` for any number of them.
     *
     * @param name the title of the tab.
     * @param files a glob pattern of the config files, relative to the config folder. `*.cfg` has a file per object,
     * `items.cfg` is a single file with a list of objects.
     * @param newFromFolder a glob pattern for folders in the sprite folder. Each has the images of one animated object.
     * @param newFromImage a glob pattern for single images in the sprite folder, without extension.
     */
    public inline fun <reified T : Any> category(
        name: String,
        files: String,
        newFromFolder: String? = null,
        newFromImage: String? = null,
        build: CategoryBuilder<T>.() -> Unit,
    ) {
        categories += CategoryBuilder(name, files, newFromFolder, newFromImage, serializer<T>()).apply(build).build()
    }
}

private typealias NewObjectRule = (sprite: String, sprites: List<String>) -> JsonObject?

/** Builder of a [Category] with config class [T], see [KfgProjectBuilder.category]. */
@KfgDsl
public class CategoryBuilder<T : Any> @PublishedApi internal constructor(
    private val name: String,
    private val files: String,
    private val newFromFolder: String?,
    private val newFromImage: String?,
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
     * Example: `objectName { it.imagePath.substringAfterLast('/') }`
     */
    public fun objectName(name: (T) -> String) {
        nameOf = name
        nameField = null
    }

    /**
     * The field with the image of an object without animations: its path in the sprite folder, without extension.
     *
     * Example: `stillImage(PropCfg::imagePath)`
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
     *     folder(CharacterCfg::imageFolder)  // the images of a character, e.g. characters/fox/
     *     image(FrameCfg::image)             // the image of a frame, e.g. characters/fox/run_0.png
     *     duration(FrameCfg::duration)       // in seconds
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

    private fun newObject(): ((name: String, sprite: String, sprites: List<String>) -> NewObject?)? {
        val rules = listOfNotNull(newFromImage?.let(::imageRule), newFromFolder?.let(::folderRule))
        if (rules.isEmpty()) return null

        requireNewFile()
        return { name, sprite, sprites ->
            rules.firstNotNullOfOrNull { it(sprite, sprites) }?.let { NewObject(files.replace("*", name), it) }
        }
    }

    private fun requireNewFile() {
        val isNameTyped = nameOf == null || nameField != null
        val isSingleFile = '*' !in files
        val isFilePerName = isNameTyped && files.count { it == '*' } == 1 && '*' in files.substringAfterLast('/')
        require(files.none { it in "?[]{}\\" } && (isSingleFile || isFilePerName)) {
            "Category '$name' cannot create objects, because their file does not follow from '$files'"
        }
    }

    private fun imageRule(pattern: String): NewObjectRule {
        val field = checkedField(stillImageField, "stillImage(field)")
        val matcher = globMatcher(pattern)
        return { sprite, _ -> if (matcher.matches(Path(sprite))) objectOf(field, sprite) else null }
    }

    private fun folderRule(pattern: String): NewObjectRule {
        val field = checkedField(animations?.folderField, "folder(field)")
        val matcher = globMatcher(pattern)
        return { sprite, sprites ->
            val folder = sprite.substringBeforeLast('/', "")
            val isMatch = folder.isNotEmpty() && matcher.matches(Path(folder))
            if (isMatch && animations?.isFirstImage(sprite, sprites) == true) objectOf(field, folder) else null
        }
    }

    private fun globMatcher(pattern: String): PathMatcher = FileSystems.getDefault().getPathMatcher("glob:$pattern")

    private fun T.toJson(): JsonObject = Json.encodeToJsonElement(serializer, this) as JsonObject

    private fun T.with(field: String, value: JsonElement): T =
        Json.decodeFromJsonElement(serializer, JsonObject(toJson() + (field to value)))

    private fun SpriteSize.toJson() =
        JsonObject(mapOf("width" to JsonPrimitive(width), "height" to JsonPrimitive(height)))

    private fun objectOf(field: String, value: String): JsonObject {
        val size = sizeField?.let { it to SpriteSize(0f, 0f).toJson() }
        val name = nameField?.let { it to JsonPrimitive("") }
        return JsonObject(listOfNotNull(name, size).toMap() + (field to JsonPrimitive(value)))
    }

    private fun checkedField(field: String?, needed: String): String {
        requireNotNull(field) { "Category '$name' needs $needed for new objects" }
        val (descriptor) = serializer
        val missing = (descriptor.requiredFields() - setOfNotNull(field, sizeField, nameField))
            .filterNot { descriptor.fieldType(it).isEnterable && PropertyPath(it) !in hiddenPaths }
        require(missing.isEmpty()) { "Category '$name' needs default values for $missing for new objects" }
        return field
    }

    @PublishedApi
    internal fun addAnimations(animations: Animations<T, *>) {
        this.animations = animations
    }

    @PublishedApi
    internal fun build(): Category<T> {
        val fields = listOfNotNull(nameField, stillImageField, animations?.fieldName, animations?.folderField)
        (fields + options.keys).forEach(serializer.descriptor::fieldType)
        val owners = listOfNotNull(serializer.descriptor, animations?.frameDescriptor)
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
            filePattern = files,
            serializer = serializer,
            properties = propertyLayout(),
            nameOf = nameOf,
            nameField = nameField,
            stillSpriteOf = stillSpriteOf,
            derivations = derivations,
            checks = checks,
            newObject = newObject(),
        )
    }

    private fun propertyLayout(): PropertyLayout {
        val (descriptor) = serializer
        val listed = groups.values.flatten()
        val repeated = listed.groupingBy { it }.eachCount().filterValues { it > 1 }.keys
        require(repeated.isEmpty()) { "Category '$name' lists a property more than once: $repeated" }

        val shapeFields = roles.flatMap { it.fields }.filter { it.owner == descriptor }.map { it.name }
        val shownElsewhere = (shapeFields + listOfNotNull(animations?.fieldName, nameField)).toSet()
        val others = descriptor.allPaths().filter { it.field !in shownElsewhere } - listed.toSet() - hiddenPaths.toSet()
        return PropertyLayout(descriptor, groups, others, options)
    }
}

internal fun SerialDescriptor.requiredFields(): Set<String> =
    elementNames.filterIndexed { index, _ -> !isElementOptional(index) }.toSet()
