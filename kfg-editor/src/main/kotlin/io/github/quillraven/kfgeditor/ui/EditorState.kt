package io.github.quillraven.kfgeditor.ui

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.quillraven.kfgeditor.config.Animations.Companion.NO_DIRECTION
import io.github.quillraven.kfgeditor.config.EditorObject
import io.github.quillraven.kfgeditor.config.Frame
import io.github.quillraven.kfgeditor.config.LoadedProject
import io.github.quillraven.kfgeditor.config.PropertyGroup
import io.github.quillraven.kfgeditor.config.Shape
import io.github.quillraven.kfgeditor.config.derivedJson
import io.github.quillraven.kfgeditor.config.problemsOf
import io.github.quillraven.kfgeditor.project.Category
import io.github.quillraven.kfgeditor.project.KfgProject
import kotlinx.serialization.json.JsonObject

internal class EditorState(val project: KfgProject, val loaded: LoadedProject) {
    val problems: List<String>
        get() = loaded.problems

    var category by mutableStateOf(project.categories.first())
        private set
    val query = TextFieldState()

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

    val spriteNames: List<String>
        get() = project.spriteFiles.names

    var dialog by mutableStateOf<EditorDialog?>(null)

    // one state per object, so that an edit only checks that object again
    private val checks by derivedStateOf {
        loaded.objects.associateWith { obj ->
            derivedStateOf {
                obj.category.problemsOf(
                    content = obj.content,
                    hasSprite = { project.spriteFiles[it] != null },
                    canRead = { project.spriteSize(it) != null },
                    size = project.spriteSize(obj.content.sprite),
                )
            }
        }
    }

    val objectProblems: List<Pair<EditorObject, String>> by derivedStateOf {
        checks.flatMap { [obj, problems] -> problems.value.map { obj to it } }
    }

    val derivedJson: JsonObject? by derivedStateOf {
        selected?.let { it.category.derivedJson(it.content, project.spriteSize(it.sprite)) }
    }

    val selection = ShapeSelection(this)
    val editing = ObjectEditing(this)

    var isClosing by mutableStateOf(false)

    private var toggledGroups by mutableStateOf(emptySet<String>())

    val frames: List<Frame> by derivedStateOf { framesOf(animation, direction) }
    val frame: Frame?
        get() = frames.getOrNull(frameIdx)

    val isMissingFrames: Boolean
        get() = animation != null && frames.isEmpty()

    val shapes: List<Shape> by derivedStateOf { frame?.shapes.orEmpty() + selected?.shapes.orEmpty() }

    init {
        objectsOf(category).firstOrNull()?.let(::open)
        if (problems.isNotEmpty() || objectProblems.isNotEmpty()) dialog = EditorDialog.StartupProblems
    }

    fun objectsOf(category: Category<*>): List<EditorObject> = matches[category].orEmpty()

    fun objectsOfAll(category: Category<*>): List<EditorObject> = loaded.objects.filter { it.category == category }

    fun showCategory(category: Category<*>) {
        this.category = category
        query.clearText()
    }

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
        openAnimation(obj.animationTypes.firstOrNull())
    }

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

    fun pauseAt(index: Int) {
        if (frames.isEmpty()) return

        isPlaying = false
        showFrame(index.mod(frames.size))
    }

    fun showNextFrame() {
        if (frames.size < 2) return

        showFrame((frameIdx + 1) % frames.size)
    }

    fun isOpen(group: PropertyGroup): Boolean {
        val isToggled = group.name in toggledGroups
        return if (group.isOther) isToggled else !isToggled
    }

    fun toggleGroup(group: PropertyGroup) {
        val (name) = group
        toggledGroups = if (name in toggledGroups) toggledGroups - name else toggledGroups + name
    }

    fun showFrame(index: Int) {
        val previous = frame
        frameIdx = index
        if (frame !== previous) selection.dropFrameShapes()
        selection.hovered = null
    }

    fun keepFrameInRange() {
        frameIdx = frameIdx.coerceIn(0, (frames.size - 1).coerceAtLeast(0))
        selection.hovered = null
    }
}
