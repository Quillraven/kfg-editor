package io.github.quillraven.kfgeditor.ui

import androidx.compose.runtime.mutableStateListOf
import io.github.quillraven.kfgeditor.config.EditorObject
import io.github.quillraven.kfgeditor.config.ObjectContent

internal class Change(
    val obj: EditorObject,
    val before: ObjectContent?,
    val after: ObjectContent?,
    val mergeKey: Any?,
    val index: Int = 0,
)

internal class EditHistory {
    private val undoStack = mutableStateListOf<Change>()
    private val redoStack = mutableStateListOf<Change>()
    val canUndo: Boolean
        get() = undoStack.isNotEmpty()
    val canRedo: Boolean
        get() = redoStack.isNotEmpty()

    fun beforeMerge(mergeKey: Any?): ObjectContent? =
        undoStack.lastOrNull()?.takeIf { mergeKey != null && it.mergeKey == mergeKey }?.before

    fun add(change: Change) {
        redoStack.clear()
        val last = undoStack.lastOrNull()
        if (change.mergeKey == null || last?.mergeKey != change.mergeKey || last.obj != change.obj) {
            undoStack.add(change)
            return
        }

        undoStack.removeLast()
        if (last.before?.json != change.after?.json) {
            undoStack.add(Change(change.obj, last.before, change.after, change.mergeKey))
        }
    }

    fun forgetCreations() {
        val removed = redoStack.filter { it.before == null }.map { it.obj }
        redoStack.removeAll { it.obj in removed }
        undoStack.removeAll { it.before == null }
    }

    fun undo(): Change? = undoStack.removeLastOrNull()?.also(redoStack::add)

    fun redo(): Change? = redoStack.removeLastOrNull()?.also {
        undoStack.add(Change(it.obj, it.before, it.after, mergeKey = null, it.index))
    }
}
