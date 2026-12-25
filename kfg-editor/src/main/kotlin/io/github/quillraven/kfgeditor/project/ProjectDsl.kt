package io.github.quillraven.kfgeditor.project

import io.github.quillraven.kfgeditor.config.Animations
import io.github.quillraven.kfgeditor.config.Animations.Companion.NO_DIRECTION
import io.github.quillraven.kfgeditor.config.GroupBuilder
import io.github.quillraven.kfgeditor.config.ParsedImage
import io.github.quillraven.kfgeditor.config.PropertyLayout
import io.github.quillraven.kfgeditor.config.PropertyPath
import io.github.quillraven.kfgeditor.config.ShapeRole
import io.github.quillraven.kfgeditor.config.allPaths
import io.github.quillraven.kfgeditor.config.files
import io.github.quillraven.kfgeditor.config.pathsOf
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.serializer
import java.io.File
import java.nio.file.FileSystems
import kotlin.enums.enumEntries
import kotlin.io.path.Path
import kotlin.reflect.KProperty1

@DslMarker
annotation class KfgDsl

/** What a sprite file shows: the [frame] number of the animation [type], facing [direction] if the game has them. */
data class ImageName<A : Enum<A>, D : Enum<D>>(val type: A, val frame: Int, val direction: D? = null)

/** Describes a game to the editor. A config unit is [pixelsPerUnit] pixels of a sprite. */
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

@KfgDsl
class KfgProjectBuilder internal constructor() {
    @PublishedApi
    internal val categories = mutableListOf<Category<*>>()

    /** A tab with the objects of the [files], glob patterns in the config folder, e.g. `*-slime.cfg`. */
    inline fun <reified T : Any> category(name: String, vararg files: String, build: CategoryBuilder<T>.() -> Unit) {
        categories += CategoryBuilder(name, files.toList(), serializer<T>()).apply(build).build()
    }
}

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
    private val derivations = mutableListOf<(T, SpriteSize?) -> T>()
    private val checks = mutableListOf<(T) -> String?>()
    private var newObject: ((name: String, sprite: String, sprites: List<String>) -> NewObject<T>?)? = null
    private val options = mutableMapOf<String, () -> List<String>>()

    /** Lists the objects as a grid of large sprites by default, for objects that are known by their look. */
    var isGrid = false

    /** Marks the objects in the list that have this shape, if it sets them apart from the others. */
    var badgeRole: ShapeRole? = null

    /** The shapes that an object can have, in the order in which the editor lists them. */
    fun shapes(vararg roles: ShapeRole) {
        this.roles += roles
    }

    /** The properties that the editor lists under [name], in the order in which they are added. */
    fun group(name: String, build: GroupBuilder<T>.() -> Unit) {
        groups[name] = GroupBuilder<T>(serializer.descriptor).apply(build).paths
    }

    /** Never shows these [fields], e.g. because they are derived from others. Shapes and animations need no hiding. */
    fun hide(vararg fields: KProperty1<T, *>) {
        hiddenPaths += fields.flatMap { serializer.descriptor.pathsOf(it.name) }
    }

    /** Never shows these [keys] of the field [map]. */
    fun <K : Enum<K>> hide(map: KProperty1<T, Map<K, *>>, keys: List<K>) {
        hiddenPaths += serializer.descriptor.pathsOf(map.name, keys)
    }

    /**
     * The name of an object, which the editor shows in the title of its header and in the object list, and which the
     * search matches. Without it, an object has the name of its file, so set it for files with several objects.
     */
    fun objectName(name: (T) -> String) {
        nameOf = name
    }

    /** The file in the sprite folder, without its extension, of an object without animations. */
    fun staticSprite(path: (T) -> String) {
        stillSpriteOf = path
    }

    /**
     * The animations of [field], by default with all values of its enums. [sprite] returns the file of a frame in the
     * sprite folder, without its extension, and [seconds] is the field with the time that a frame is shown.
     * [newFrame] is the opposite of [sprite]: a new frame for the file, or null if no frame can be made of it. An object
     * is only offered the files that [sprite] returns for that frame. Without it, the editor cannot choose images.
     * [parseImage] is the naming rule of the game: it returns what the file of a sprite shows, or null. By default a
     * file is named `{type}_{frame}` or, with directions, `{type}_{direction}_{frame}` after the enum values. New
     * animations and objects get the images of their animations that [newFrame] accepts, in the order of their frame
     * numbers.
     */
    inline fun <reified A : Enum<A>, reified D : Enum<D>, reified F> animations(
        field: KProperty1<T, Map<A, Map<D, List<F>>>>,
        noinline sprite: (T, F) -> String,
        seconds: KProperty1<F, Float>,
        types: List<A> = enumEntries<A>(),
        directions: List<D> = enumEntries<D>(),
        noinline newFrame: ((T, sprite: String) -> F?)? = null,
        noinline parseImage: ((sprite: String) -> ImageName<A, D>?)? = { defaultDirectedImageName(it) },
    ) = addAnimations(
        Animations(
            types = types.map { it.name },
            directions = directions.map { it.name },
            frameDescriptor = serializer<F>().descriptor,
            fieldName = field.name,
            framesOf = { value ->
                field.get(value).entries.associate { [type, frames] -> type.name to frames.mapKeys { it.key.name } }
            },
            sprite = sprite,
            secondsName = seconds.name,
            seconds = seconds,
            frameOf = newFrame?.let { create ->
                { value, path ->
                    create(value, path)
                        ?.takeIf { isSameSprite(sprite(value, it), path) }
                        ?.let { Json.encodeToJsonElement(serializer<F>(), it) as JsonObject }
                }
            },
            parser = parseImage?.let { parse ->
                { sprite ->
                    parse(sprite)?.let { [type, frame, direction] ->
                        ParsedImage(type.name, direction?.name ?: NO_DIRECTION, frame)
                    }
                }
            },
        ),
    )

    /** The animations of [field] of a game without directions, see the other [animations]. */
    @JvmName("animationsWithoutDirections")
    inline fun <reified A : Enum<A>, reified F> animations(
        field: KProperty1<T, Map<A, List<F>>>,
        noinline sprite: (T, F) -> String,
        seconds: KProperty1<F, Float>,
        types: List<A> = enumEntries<A>(),
        noinline newFrame: ((T, sprite: String) -> F?)? = null,
        noinline parseImage: ((sprite: String) -> ImageName<A, *>?)? = { defaultImageName<A>(it) },
    ) = addAnimations(
        Animations(
            types = types.map { it.name },
            directions = listOf(NO_DIRECTION),
            frameDescriptor = serializer<F>().descriptor,
            fieldName = field.name,
            framesOf = { value ->
                field.get(value).entries.associate { [type, frames] -> type.name to mapOf(NO_DIRECTION to frames) }
            },
            sprite = sprite,
            secondsName = seconds.name,
            seconds = seconds,
            frameOf = newFrame?.let { create ->
                { value, path ->
                    create(value, path)
                        ?.takeIf { isSameSprite(sprite(value, it), path) }
                        ?.let { Json.encodeToJsonElement(serializer<F>(), it) as JsonObject }
                }
            },
            parser = parseImage?.let { parse ->
                { sprite -> parse(sprite)?.let { [type, frame] -> ParsedImage(type.name, NO_DIRECTION, frame) } }
            },
        ),
    )

    /**
     * Sets the values that follow from others whenever the project is saved. [derivation] returns the object with them;
     * `size` is the size of the sprite that stands for the object, its still image or the first frame of its first
     * animation, or null without that image. An [IllegalArgumentException] prevents saving.
     */
    fun derive(derivation: (value: T, size: SpriteSize?) -> T) {
        derivations += derivation
    }

    /** A rule of the game: [problem] returns why the object breaks it, or null. */
    fun check(problem: (value: T) -> String?) {
        checks += problem
    }

    /**
     * Offers to create objects. [create] returns a new object that shows the file `sprite` of `sprites`, or null if no
     * object can be made of it. `name` is what the user typed for a category without [objectName].
     */
    fun newObject(create: (name: String, sprite: String, sprites: List<String>) -> NewObject<T>?) {
        newObject = create
    }

    /**
     * Offers an object for every sprite folder with an image of the first animation type, by the first such image.
     * [create] returns the object that shows the `folder`, which is added to [file]; `{name}` in it stands for what the
     * user typed.
     */
    fun newObject(file: String, create: (folder: String) -> T) = newObject { name, sprite, sprites ->
        val folder = sprite.substringBeforeLast('/', "")
        if (folder.isEmpty() || animations?.isFirstImage(sprite, sprites) != true) {
            null
        } else {
            NewObject(file.replace("{name}", name), create(folder))
        }
    }

    /**
     * Offers an object for every sprite that matches the glob pattern [sprites], e.g. all files of a folder. [create] returns the
     * object that shows it, which is added to [file], see the other [newObject].
     */
    fun newObject(file: String, sprites: String, create: (sprite: String) -> T) {
        val matcher = FileSystems.getDefault().getPathMatcher("glob:$sprites")
        newObject { name, sprite, _ ->
            if (matcher.matches(Path(sprite))) NewObject(file.replace("{name}", name), create(sprite)) else null
        }
    }

    /** The [choices] of a text [field] or a list of texts. */
    fun options(field: KProperty1<T, *>, choices: () -> List<String>) {
        options[field.name] = choices
    }

    @PublishedApi
    internal fun addAnimations(animations: Animations<T, *>) {
        this.animations = animations
    }

    @PublishedApi
    internal fun build(): Category<T> {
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
