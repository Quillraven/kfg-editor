package io.github.quillraven.kfgeditor.ui

import io.github.quillraven.kfgeditor.config.Animations.Companion.NO_DIRECTION
import io.github.quillraven.kfgeditor.config.EditorObject
import io.github.quillraven.kfgeditor.config.Frame
import io.github.quillraven.kfgeditor.config.ObjectContent

/** The content of [obj] with other images, and in [changes] what that does to its animations. */
internal class ImageSwitch(
    val obj: EditorObject,
    val content: ObjectContent,
    val changes: List<String>,
    val rebuildsAnimations: Boolean,
)

/** One line for each animation whose frames differ, or for each of its directions if they differ from each other. */
internal fun animationChanges(before: ObjectContent, after: ObjectContent): List<String> {
    val types = before.animations.keys + after.animations.keys
    return types.flatMap { type ->
        val old = before.animations[type].orEmpty()
        val new = after.animations[type].orEmpty()
        val changes = (old.keys + new.keys).associateWith { frameChange(old[it].orEmpty(), new[it].orEmpty()) }
        val distinct = changes.values.distinct()
        if (distinct.size == 1) {
            listOfNotNull(distinct.single()?.let { "${type.toLabel()}: $it" })
        } else {
            changes.mapNotNull { [direction, change] ->
                val name = listOf(type, direction).filter { it != NO_DIRECTION }.joinToString(" ")
                change?.let { "${name.toLabel()}: $it" }
            }
        }
    }
}

private fun frameChange(old: List<Frame>, new: List<Frame>): String? {
    if (old.size == new.size) return null
    if (old.isEmpty()) return "new, ${frameCount(new.size)}"

    val withShapes = old.drop(new.size).count { it.shapes.isNotEmpty() }
    val lost = if (withShapes == 0) "" else ", removes the shapes of ${frameCount(withShapes)}"
    return if (new.isEmpty()) "removed$lost" else "${old.size} → ${frameCount(new.size)}$lost"
}

internal fun frameCount(count: Int) = if (count == 1) "1 frame" else "$count frames"
