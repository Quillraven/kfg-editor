package io.github.quillraven.kfgeditor.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.drop

/** What can be typed into a number field, including the start of a number such as `-` or `1.`. */
internal enum class TextInput(private val pattern: Regex?) {
    ANY(null),
    WHOLE_NUMBER(Regex("-?\\d*")),
    NUMBER(Regex("-?\\d*(\\.\\d*)?")),
    ;

    fun allows(text: CharSequence): Boolean = pattern?.matches(text) ?: true
}

/** Stands in an empty field that needs a value. */
internal const val REQUIRED = "Required"

/**
 * A text field for the [value]. Every change of the text calls [onChange] with a key that stays the same until the
 * field loses the focus, so that typing is undone at once. A text that [onChange] cannot use is dropped with the focus.
 * Typing that [input] does not allow has no effect. A field that [isRequired] is marked as an error while it is empty.
 */
@Composable
internal fun EditorTextField(
    value: String,
    description: String,
    onChange: (text: String, mergeKey: Any) -> Unit,
    onFocusChange: (isFocused: Boolean) -> Unit,
    modifier: Modifier = Modifier,
    isMuted: Boolean = false,
    input: TextInput = TextInput.ANY,
    isEnabled: Boolean = true,
    isRequired: Boolean = false,
) {
    val field = remember { TextFieldState(value) }
    var isFocused by remember { mutableStateOf(false) }
    val currentOnChange by rememberUpdatedState(onChange)
    LaunchedEffect(value, isFocused) {
        if (!isFocused) field.setTextAndPlaceCursorAtEnd(value)
    }
    LaunchedEffect(isFocused) {
        if (!isFocused) return@LaunchedEffect

        val mergeKey = Any()
        // the first text is the one that the field had before the user typed
        snapshotFlow { field.text.toString() }.drop(1).collect { currentOnChange(it, mergeKey) }
    }
    val (colors) = EditorTheme
    BasicTextField(
        state = field,
        modifier = modifier
            .alpha(if (isEnabled) 1f else 0.4f)
            .semantics { contentDescription = description }
            .onFocusChanged {
                if (it.isFocused == isFocused) return@onFocusChanged

                isFocused = it.isFocused
                onFocusChange(it.isFocused)
            },
        enabled = isEnabled,
        inputTransformation = InputTransformation {
            if (!input.allows(asCharSequence())) revertAllChanges()
        },
        lineLimits = TextFieldLineLimits.SingleLine,
        textStyle = TextStyle(color = if (isMuted) colors.muted else colors.text, fontSize = TextSize.body),
        cursorBrush = SolidColor(colors.accent),
        decorator = { content ->
            val isMissing = isRequired && field.text.isEmpty()
            Box(
                Modifier
                    .background(EditorTheme.colors.background, CORNERS)
                    .border(1.dp, if (isMissing) colors.error else colors.line, CORNERS)
                    .padding(horizontal = 7.dp, vertical = 5.dp),
            ) {
                if (isMissing) Text(REQUIRED, color = colors.error, maxLines = 1)
                content()
            }
        },
    )
}

@Composable
internal fun <T> EditorDropdown(
    text: String,
    choices: List<T>,
    label: (T) -> String,
    onChoose: (T) -> Unit,
    modifier: Modifier = Modifier,
    isMuted: Boolean = false,
    isMissing: Boolean = false,
) {
    var isOpen by remember { mutableStateOf(false) }
    val (colors) = EditorTheme
    val textColor = if (isMissing) colors.error else if (isMuted) colors.muted else colors.text
    Box(modifier) {
        EditorButton(onClick = { isOpen = true }, Modifier.fillMaxWidth()) {
            Text(text, color = textColor, maxLines = 1)
            Icon(EditorIcons.expand, contentDescription = null, tint = EditorTheme.colors.muted)
        }
        DropdownMenu(isOpen, onDismissRequest = { isOpen = false }) {
            choices.forEach { choice ->
                DropdownMenuItem(
                    text = { Text(label(choice)) },
                    onClick = {
                        isOpen = false
                        onChoose(choice)
                    },
                )
            }
        }
    }
}
