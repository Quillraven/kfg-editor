package io.github.quillraven.kfgeditor.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.quillraven.kfgeditor.config.Bounds
import io.github.quillraven.kfgeditor.config.EditorObject
import io.github.quillraven.kfgeditor.config.FrameList
import io.github.quillraven.kfgeditor.config.ObjectContent
import io.github.quillraven.kfgeditor.config.Property
import io.github.quillraven.kfgeditor.config.Shape
import io.github.quillraven.kfgeditor.config.ShapeField
import io.github.quillraven.kfgeditor.config.ShapeId
import io.github.quillraven.kfgeditor.config.ShapeRole
import io.github.quillraven.kfgeditor.config.decode
import io.github.quillraven.kfgeditor.config.derive
import io.github.quillraven.kfgeditor.config.framesByDirection
import io.github.quillraven.kfgeditor.config.placeholder
import io.github.quillraven.kfgeditor.config.read
import io.github.quillraven.kfgeditor.config.save
import io.github.quillraven.kfgeditor.config.valueOf
import io.github.quillraven.kfgeditor.config.withAnimation
import io.github.quillraven.kfgeditor.config.withDuplicatedFrame
import io.github.quillraven.kfgeditor.config.withFrameMillis
import io.github.quillraven.kfgeditor.config.withImage
import io.github.quillraven.kfgeditor.config.withInsertedFrame
import io.github.quillraven.kfgeditor.config.withMovedFrame
import io.github.quillraven.kfgeditor.config.withPastedShapes
import io.github.quillraven.kfgeditor.config.withProperty
import io.github.quillraven.kfgeditor.config.withShape
import io.github.quillraven.kfgeditor.config.withShapesOnAllFrames
import io.github.quillraven.kfgeditor.config.withTotalMillis
import io.github.quillraven.kfgeditor.config.withoutFrame
import io.github.quillraven.kfgeditor.project.Category
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.io.File
import java.io.IOException

private const val NEW_NAME = "new"

private val FILE_NAME = Regex("[A-Za-z0-9_-]+")

internal class ObjectEditing(private val state: EditorState) {
    private val selection: ShapeSelection
        get() = state.selection
    val history = EditHistory()
    val hasChanges: Boolean
        get() = state.loaded.objects.any { it.isChanged } || state.loaded.removed.isNotEmpty()

    val canSave: Boolean
        get() = hasChanges && state.loaded.objects.all { it.content.missing.isEmpty() }

    var error by mutableStateOf<String?>(null)
        private set

    private val list: FrameList?
        get() = state.animation?.takeIf { state.frames.isNotEmpty() }?.let { FrameList(it, state.direction) }

    private fun edit(mergeKey: Any? = null, change: (Category<*>, JsonObject) -> JsonObject?) {
        val obj = state.selected ?: return
        val before = obj.content
        val after = try {
            val json = change(obj.category, before.json) ?: return
            obj.category.read(obj.file, json)
        } catch (e: IllegalArgumentException) {
            error = e.message
            return
        }
        error = null
        if (after.json == before.json) return

        obj.content = after
        history.add(Change(obj, before, after, mergeKey))
        state.keepFrameInRange()
    }

    fun deleteObject(obj: EditorObject) {
        val index = state.loaded.objects.indexOf(obj)
        if (index < 0) return

        history.add(Change(obj, before = obj.content, after = null, mergeKey = null, index = index))
        remove(obj)
    }

    fun undo() {
        val change = history.undo() ?: return
        val before = change.before
        if (before == null) {
            remove(change.obj)
            return
        }
        if (change.after == null) state.loaded.add(change.obj, change.index)
        restore(change.obj, before)
    }

    fun redo() {
        val change = history.redo() ?: return
        val after = change.after
        if (after == null) {
            remove(change.obj)
            return
        }
        if (change.before == null) state.loaded.add(change.obj)
        restore(change.obj, after)
    }

    private fun remove(obj: EditorObject) {
        val index = state.objectsOfAll(obj.category).indexOf(obj)
        state.loaded.remove(obj)
        error = null
        if (state.selected != obj) return

        val others = state.objectsOfAll(obj.category)
        others.getOrNull(index.coerceAtMost(others.lastIndex))?.let(state::open) ?: state.close()
    }

    private fun restore(obj: EditorObject, content: ObjectContent) {
        if (state.selected != obj) state.open(obj)
        obj.content = content
        selection.clear()
        if (state.animation == null) {
            state.openAnimation(obj.animationTypes.firstOrNull())
        }
        state.pause()
        error = null
        state.keepFrameInRange()
    }

    fun save(): Boolean {
        try {
            state.loaded.save()
        } catch (e: IllegalArgumentException) {
            error = "Not saved: ${e.message}"
            return false
        } catch (e: IOException) {
            error = "Not saved: ${e.message}"
            return false
        }
        history.forgetCreations()
        error = null
        return true
    }

    fun setShape(shape: Shape, bounds: Bounds?, mergeKey: Any? = null) {
        val list = list
        val index = state.frameIdx
        edit(mergeKey) { category, json ->
            category.withShape(json, shape.role, shape.geometry, shape.id, bounds, list, index)
        }
        if (bounds == null) selection.clear()
    }

    fun drag(drag: ShapeDrag, dx: Float, dy: Float) {
        val (shapes, handle, spriteHeight) = drag
        shapes.forEach { [shape, bounds] ->
            val moved = dragBounds(bounds, shape.geometry, handle, dx, dy)
            setShape(shape, state.project.toUnits(moved, spriteHeight), mergeKey = drag)
        }
    }

    fun deleteSelection() {
        // the shapes behind a removed one of a list move up, so the last one goes first
        val mergeKey = Any()
        selection.selected.sortedByDescending { it.id.index }.forEach { setShape(it, bounds = null, mergeKey) }
        selection.clear()
    }

    fun addShape(role: ShapeRole, field: ShapeField, bounds: Bounds) {
        val obj = state.selected ?: return
        val isFrameShape = field.owner == obj.category.animations?.frameDescriptor
        if (isFrameShape && state.frame == null) return

        val used = state.shapes.count { it.id.field == field.name && it.id.isFrameShape == isFrameShape }
        val id = ShapeId(field.name, if (field.isList) used else 0, isFrameShape)
        val list = list
        val index = state.frameIdx
        state.pause()
        edit { category, json -> category.withShape(json, role, field.geometry, id, bounds, list, index) }
        selection.select(setOf(id))
    }

    fun paste() {
        val obj = state.selected ?: return
        val roles = obj.category.shapeRoles.associateBy { it.name }
        val pasted = selection.copied.mapNotNull { copy ->
            val role = roles[copy.role.name] ?: return@mapNotNull null
            if (copy.id.isFrameShape && state.frame == null) return@mapNotNull null
            Shape(role, copy.geometry, copy.bounds, copy.id)
        }
        if (pasted.isEmpty()) return

        val list = list
        val index = state.frameIdx
        val present = state.shapes
        var ids = emptySet<ShapeId>()
        state.pause()
        edit { category, json ->
            val [changed, pastedIds] = category.withPastedShapes(json, pasted, present, list, index)
            ids = pastedIds
            changed
        }
        selection.select(ids)
    }

    fun copyShapesToAllFrames() {
        val list = list ?: return
        val index = state.frameIdx
        edit { category, json -> category.withShapesOnAllFrames(json, list, index) }
    }

    fun moveFrame(offset: Int) {
        val list = list ?: return
        val from = state.frameIdx
        val to = (from + offset).mod(state.frames.size)

        state.pauseAt(from)
        edit { category, json -> category.withMovedFrame(json, list, from, to) }
        state.showFrame(to)
    }

    fun frameSprites(): List<String> {
        val obj = state.selected ?: return emptyList()
        return state.spriteNames.filter { newFrame(obj, it) != null }
    }

    fun newFrame(obj: EditorObject, sprite: String): JsonObject? = obj.category.newFrame(obj.content, sprite)

    private fun <T : Any> Category<T>.newFrame(content: ObjectContent, sprite: String): JsonObject? =
        animations?.newFrame(valueOf(content), sprite)

    fun changeImage(sprite: String) {
        val list = list ?: return
        val index = state.frameIdx
        val frame = state.selected?.let { newFrame(it, sprite) } ?: return
        state.pauseAt(index)
        edit { category, json -> category.withImage(json, list, index, frame) }
    }

    fun addFrame(sprite: String) {
        val obj = state.selected ?: return
        val type = state.animation ?: return
        val frame = newFrame(obj, sprite) ?: return
        val list = list
        if (list == null) {
            createFrames(obj, type, framesOf(obj, type) + (state.direction to listOf(frame)))
            return
        }

        val index = state.frameIdx
        state.pauseAt(index)
        edit { category, json -> category.withInsertedFrame(json, list, index, frame) }
        state.showFrame(index + 1)
    }

    fun createFromImages(type: String) {
        val obj = state.selected ?: return
        val frames = obj.category.framesFromImages(obj.content, type)
        if (frames.isEmpty()) return

        createFrames(obj, type, frames)
        state.openAnimation(type)
    }

    fun currentImages(): Set<String> {
        val animations = state.selected?.category?.animations ?: return emptySet()
        return frameSprites().filterTo(mutableSetOf()) { sprite ->
            val image = animations.parseImage(sprite)
            image?.type == state.animation && image?.direction == state.direction
        }
    }

    private fun <T : Any> Category<T>.framesFromImages(content: ObjectContent, type: String) =
        framesFromImages(valueOf(content), type)

    private fun <T : Any> Category<T>.framesFromImages(value: T, type: String): Map<String, List<JsonObject>> {
        val animations = animations ?: return emptyMap()
        return state.spriteNames
            .mapNotNull { sprite -> animations.parseImage(sprite)?.let { sprite to it } }
            .filter { [_, image] -> image.type == type && image.direction in animations.directions }
            .sortedBy { [_, image] -> image.frame }
            .mapNotNull { [sprite, image] -> animations.newFrame(value, sprite)?.let { image.direction to it } }
            .groupBy({ it.first }, { it.second })
    }

    fun copyAnimation(source: String) {
        val obj = state.selected ?: return
        val type = state.animation ?: return
        createFrames(obj, type, framesOf(obj, source) + framesOf(obj, type))
    }

    private fun framesOf(obj: EditorObject, type: String): Map<String, List<JsonObject>> =
        obj.category.framesByDirection(obj.content.json, type, obj.animations[type]?.keys.orEmpty())

    private fun createFrames(obj: EditorObject, type: String, frames: Map<String, List<JsonObject>>) {
        state.pause()
        edit { category, json -> category.withAnimation(json, type, frames) }
        if (state.direction !in obj.animations[type]?.keys.orEmpty()) return

        state.showFrame(0)
    }

    fun newObjectSprites(category: Category<*>): List<String> {
        val names = state.objectsOfAll(category).map { it.name }.toSet()
        return state.spriteNames.filter { sprite ->
            if (category.needsName) {
                return@filter category.newObject?.invoke(NEW_NAME, sprite, state.spriteNames) != null
            }

            val content = category.tryNewObject(NEW_NAME, sprite) ?: return@filter false
            content.second.name !in names
        }
    }

    /** The folder of the images or, for a single image, its path. */
    fun newObjectImagePath(category: Category<*>, sprite: String): String =
        category.newObject?.invoke(NEW_NAME, sprite, state.spriteNames)?.imagePath ?: sprite

    fun createObject(category: Category<*>, name: String, sprite: String): String? {
        if (category.needsName && !FILE_NAME.matches(name)) return "A name needs letters, digits, - or _"
        if (category.nameField != null && state.objectsOfAll(category).any { it.name == name }) {
            return "There is already an object called $name"
        }

        val created = try {
            category.tryNewObject(name, sprite)
        } catch (e: IllegalArgumentException) {
            return e.message
        }
        val [file, content] = created ?: return "No object can be made of $sprite"

        val inFile = (state.loaded.objects + state.loaded.removed).firstOrNull { it.file == file }
        if (inFile != null && !inFile.isInList) return "${file.name} already exists"
        if (inFile == null && file.exists() && !file.holdsEmptyList()) return "${file.name} already exists"

        val isInList = inFile != null || !category.isNamedByFile
        val obj = EditorObject(category, file, isInList, content, isNew = true)
        state.loaded.add(obj)
        history.add(Change(obj, before = null, after = content, mergeKey = null))
        state.open(obj)
        return null
    }

    private fun File.holdsEmptyList(): Boolean = canRead() && readText().filterNot(Char::isWhitespace) == "[]"

    private fun <T : Any> Category<T>.tryNewObject(name: String, sprite: String): Pair<File, ObjectContent>? {
        val created = newObject?.invoke(name, sprite, state.spriteNames) ?: return null
        val file = state.project.cfgDir.resolve(created.file)
        var json = created.json
        nameField?.let { json = JsonObject(json + (it to JsonPrimitive(name))) }
        val value = decode(json)
        animations?.types.orEmpty().forEach { type ->
            val frames = framesFromImages(value, type)
            if (frames.isNotEmpty()) json = withAnimation(json, type, frames)
        }

        val content = read(file, json)
        val derived = try {
            derive(valueOf(content), state.project.spriteSize(content.sprite))
        } catch (_: IllegalArgumentException) {
            return file to content
        }
        val derivedJson = Json.encodeToJsonElement(serializer, derived) as JsonObject
        // what is derived from placeholders is no real value
        val unknown = if (content.missing.isEmpty()) emptySet() else content.missing + properties.derivedFields
        return file to read(file, JsonObject(derivedJson - unknown))
    }

    /** The images that the object can switch to: those of a new object, unless their name is taken. */
    fun switchableSprites(obj: EditorObject): List<String> {
        val names = state.objectsOfAll(obj.category).filter { it != obj }.map { it.name }.toSet()
        return state.spriteNames.filter { sprite ->
            val switch = planImageSwitch(obj, sprite) ?: return@filter false
            switch.content.name !in names
        }
    }

    /** What switching [obj] to the images of [sprite] results in, or `null` if no object can be made of them. */
    fun planImageSwitch(obj: EditorObject, sprite: String): ImageSwitch? = try {
        obj.category.imageSwitch(obj, sprite)
    } catch (_: IllegalArgumentException) {
        null
    }

    /** The image folder of the object or, for a single image, its path. */
    fun imagePathOf(obj: EditorObject): String = obj.category.imagePath(obj.content)

    private fun <T : Any> Category<T>.imagePath(content: ObjectContent): String =
        imagePathOf?.invoke(valueOf(content)).orEmpty()

    private fun <T : Any> Category<T>.imageSwitch(obj: EditorObject, sprite: String): ImageSwitch? {
        val created = newObject?.invoke(NEW_NAME, sprite, state.spriteNames) ?: return null
        val field = requireNotNull(imagePathField)
        val before = obj.content
        var json = JsonObject(before.json + (field to created.json.getValue(field)))
        // without a way to create frames, they keep their file names and are looked up at the new path
        val rebuilds = animations?.canCreateFrames == true && before.animations.isNotEmpty()
        if (animations?.canCreateFrames == true) json = rebuildAnimations(before, json)

        val after = read(obj.file, json)
        val changes = if (rebuilds) animationChanges(before, after) else emptyList()
        return ImageSwitch(obj, after, changes, rebuilds)
    }

    /** The animations of the images of [json]. A frame keeps all but its image from the one at its position. */
    private fun <T : Any> Category<T>.rebuildAnimations(before: ObjectContent, json: JsonObject): JsonObject {
        val animations = requireNotNull(animations)
        val value = decode(json)
        var result = JsonObject(json - animations.fieldName)
        animations.types.forEach { type ->
            val old = framesByDirection(before.json, type, before.animations[type]?.keys.orEmpty())
            val frames = framesFromImages(value, type).mapValues { [direction, new] ->
                new.mapIndexed { index, frame ->
                    val kept = old[direction]?.getOrNull(index) ?: return@mapIndexed frame
                    JsonObject(kept + (frame - animations.secondsName))
                }
            }
            if (frames.isNotEmpty()) result = withAnimation(result, type, frames)
        }
        if (animations.fieldName in result || animations.fieldName !in before.json) return result

        return JsonObject(result + (animations.fieldName to JsonObject(emptyMap())))
    }

    fun switchImage(switch: ImageSwitch) {
        val obj = switch.obj
        if (switch.content.json == obj.content.json) return

        history.add(Change(obj, obj.content, switch.content, mergeKey = null))
        obj.content = switch.content
        error = null
        selection.clear()
        val types = obj.animationTypes
        state.openAnimation(state.animation?.takeIf { it in types } ?: types.firstOrNull())
    }

    fun duplicateFrame() {
        val list = list ?: return
        val index = state.frameIdx
        state.pauseAt(index)
        edit { category, json -> category.withDuplicatedFrame(json, list, index) }
        state.showFrame(index + 1)
    }

    fun removeFrame() {
        val list = list ?: return
        if (state.frames.size < 2) return

        val index = state.frameIdx
        state.pauseAt(index)
        edit { category, json -> category.withoutFrame(json, list, index) }
        selection.clear()
    }

    fun setFrameMillis(millis: Int, mergeKey: Any? = null) {
        val list = list ?: return
        val index = state.frameIdx
        edit(mergeKey) { category, json -> category.withFrameMillis(json, list, index, millis) }
    }

    fun setAllFrameMillis(millis: Int) {
        val list = list ?: return
        edit { category, json -> category.withFrameMillis(json, list, null, millis) }
    }

    fun setTotalMillis(millis: Int, mergeKey: Any? = null) {
        val list = list ?: return
        if (millis < state.frames.size) return

        // scaling what a previous key press scaled would lose the proportions, e.g. of "15" on the way to "1500"
        val original = history.beforeMerge(mergeKey)?.json
        edit(mergeKey) { category, json -> category.withTotalMillis(original ?: json, list, millis) }
    }

    fun setProperty(property: Property, value: JsonElement?, mergeKey: Any? = null) {
        edit(mergeKey) { category, json -> category.withProperty(json, property.path, value) }
    }

    fun addItem(property: Property) {
        val items = property.value as? JsonArray ?: JsonArray(emptyList())
        val option = property.options?.firstOrNull()?.let(::JsonPrimitive)
        edit { category, json ->
            val item = option ?: property.type.getElementDescriptor(0).placeholder()
            category.withProperty(json, property.path, JsonArray(items + item))
        }
    }
}
