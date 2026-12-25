package io.github.quillraven.kfgeditor.ui

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.quillraven.kfgeditor.config.EditorObject
import io.github.quillraven.kfgeditor.config.Frame
import io.github.quillraven.kfgeditor.config.LoadedProject
import io.github.quillraven.kfgeditor.config.NO_DIRECTION
import io.github.quillraven.kfgeditor.config.PropertyGroup
import io.github.quillraven.kfgeditor.config.Shape
import io.github.quillraven.kfgeditor.config.problemsOf
import io.github.quillraven.kfgeditor.project.Category
import io.github.quillraven.kfgeditor.project.KfgProject

/**
 * What the editor shows of the [loaded] objects of the [project]: the object, its animation and playback. [selection]
 * has the selected shapes and [editing] changes the objects.
 */
internal class EditorState(val project: KfgProject, val loaded: LoadedProject) {
    val problems: List<String>
        get() = loaded.problems

    var category by mutableStateOf(project.categories.first())
        private set
    val query = TextFieldState()

    /** Whether a text field has the focus, so that the keys belong to it. */
    var isTyping by mutableStateOf(false)
    val isSearching: Boolean
        get() = query.text.isNotBlank()
    private val matches: Map<Category<*>, List<EditorObject>> by derivedStateOf {
        val text = query.text.trim()
        loaded.objects.filter { it.name.contains(text, ignoreCase = true) }.groupBy { it.category }
    }

    var selected by mutableStateOf<EditorObject?>(null)
        private set
    var animation by mutableStateOf<String?>(null)
        private set
    var direction by mutableStateOf(NO_DIRECTION)
        private set
    var frameIdx by mutableIntStateOf(0)
        private set
    var isPlaying by mutableStateOf(true)
        private set

    var isOnionSkin by mutableStateOf(false)

    internal val view = StageViewState()

    private val spriteFiles by lazy { SpriteFiles(project.spriteDir) }
    val spriteNames: List<String>
        get() = spriteFiles.names

    /** The dialog that is open; the shortcuts do nothing meanwhile. */
    var dialog by mutableStateOf<EditorDialog?>(null)

    private val objectsByName by derivedStateOf {
        loaded.objects.groupBy { it.category }.mapValues { [_, objects] -> objects.associateBy { it.name } }
    }

    // one state per object, so that an edit only checks the objects again that depend on it
    private val checks by derivedStateOf {
        loaded.objects.associateWith { obj ->
            derivedStateOf {
                obj.category.problemsOf(
                    content = obj.content,
                    find = { name -> objectsByName[obj.category]?.get(name)?.content },
                    hasSprite = { spriteFiles[it] != null },
                )
            }
        }
    }

    /** What is wrong with which object. */
    val objectProblems: List<Pair<EditorObject, String>> by derivedStateOf {
        checks.flatMap { [obj, problems] -> problems.value.map { obj to it } }
    }

    val selection = ShapeSelection(this)
    val editing = ObjectEditing(this)

    /** Whether the window waits for the user to decide what happens to the unsaved changes. */
    var isClosing by mutableStateOf(false)

    private var toggledGroups by mutableStateOf(emptySet<String>())

    /** The frames of the selected animation and direction; empty for an object with a still sprite. */
    val frames: List<Frame> by derivedStateOf { framesOf(animation, direction) }
    val frame: Frame?
        get() = frames.getOrNull(frameIdx)

    /** Whether the selected animation or direction is not created yet. */
    val isMissingFrames: Boolean
        get() = animation != null && frames.isEmpty()

    /** The shapes of the current frame, followed by the ones of the whole object. */
    val shapes: List<Shape> by derivedStateOf { frame?.shapes.orEmpty() + selected?.shapes.orEmpty() }

    init {
        objectsOf(category).firstOrNull()?.let(::open)
    }

    /** The objects of the [category] whose name contains the [query]. */
    fun objectsOf(category: Category<*>): List<EditorObject> = matches[category].orEmpty()

    /** All objects of the [category], also the ones that the search hides. */
    fun objectsOfAll(category: Category<*>): List<EditorObject> = loaded.objects.filter { it.category == category }

    /** Shows the tab of the [category], which ends a search. */
    fun showCategory(category: Category<*>) {
        this.category = category
        query.clearText()
    }

    /** Shows no object, e.g. after the only one of a category was removed. */
    fun close() {
        selected = null
        animation = null
        selection.clear()
    }

    fun open(obj: EditorObject) {
        category = obj.category
        selected = obj
        selection.clear()
        view.reset()
        openAnimation(obj.category.animations?.types.orEmpty().firstOrNull { it in obj.animations })
    }

    /**
     * Shows the animation of the [type] in the current direction if it has it, otherwise in the front view. The object
     * does not need to have the animation yet.
     */
    fun openAnimation(type: String?) {
        animation = type
        val directions = selected?.animations?.get(type)?.keys
            ?: selected?.category?.animations?.directions.orEmpty()
        if (direction !in directions) {
            direction = directions.firstOrNull { Side.of(it) == Side.SOUTH } ?: directions.firstOrNull() ?: NO_DIRECTION
        }
        isPlaying = true
        showFrame(0)
    }

    fun openDirection(direction: String) {
        this.direction = direction
        showFrame(0)
    }

    fun framesOf(animation: String?, direction: String): List<Frame> =
        selected?.animations?.get(animation)?.get(direction).orEmpty()

    fun togglePlaying() {
        isPlaying = !isPlaying
    }

    fun pause() {
        isPlaying = false
    }

    /** Pauses at the frame [index], counted beyond both ends of the animation. */
    fun pauseAt(index: Int) {
        if (frames.isEmpty()) return

        isPlaying = false
        showFrame(index.mod(frames.size))
    }

    /** Shows the frame after the current one, after the last one the first one. */
    fun showNextFrame() {
        if (frames.size < 2) return

        showFrame((frameIdx + 1) % frames.size)
    }

    /** Groups are open at first, except for the one with the other properties. */
    fun isOpen(group: PropertyGroup): Boolean {
        val isToggled = group.name in toggledGroups
        return if (group.isOther) isToggled else !isToggled
    }

    /** Opens or closes the [group] for all objects. */
    fun toggleGroup(group: PropertyGroup) {
        val (name) = group
        toggledGroups = if (name in toggledGroups) toggledGroups - name else toggledGroups + name
    }

    /** Shows the frame [index], which must exist unless there are no frames. */
    fun showFrame(index: Int) {
        val previous = frame
        frameIdx = index
        if (frame !== previous) selection.dropFrameShapes()
        selection.hovered = null
    }

    /** Moves to the last frame if the current one no longer exists. */
    fun keepFrameInRange() {
        frameIdx = frameIdx.coerceIn(0, (frames.size - 1).coerceAtLeast(0))
        selection.hovered = null
    }
}
