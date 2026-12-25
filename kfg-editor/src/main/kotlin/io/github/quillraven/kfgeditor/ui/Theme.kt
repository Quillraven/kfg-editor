package io.github.quillraven.kfgeditor.ui

import androidx.compose.foundation.DefaultContextMenuRepresentation
import androidx.compose.foundation.LocalContextMenuRepresentation
import androidx.compose.foundation.LocalScrollbarStyle
import androidx.compose.foundation.defaultScrollbarStyle
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.sp

internal class EditorColors(
    val stage: Color,
    val background: Color,
    val panel: Color,
    val raised: Color,
    val line: Color,
    val scrollbar: Color,
    val text: Color,
    val muted: Color,
    val accent: Color,
    val selection: Color,
    val warning: Color,
    val error: Color,
)

private val darkColors = EditorColors(
    stage = Color(0xff131114),
    background = Color(0xff19171a),
    panel = Color(0xff221f24),
    raised = Color(0xff2c2930),
    line = Color(0xff3a363f),
    scrollbar = Color(0xff6b6473),
    text = Color(0xffefebf0),
    muted = Color(0xffaaa3b0),
    accent = Color(0xffa5cf5a),
    selection = Color(0xff3b4a22),
    warning = Color(0xffffd166),
    error = Color(0xffff6b6b),
)

private val lightColors = EditorColors(
    stage = Color(0xffd3d0d6),
    background = Color(0xffebe9ed),
    panel = Color(0xfff8f7f9),
    raised = Color(0xffffffff),
    line = Color(0xffcfcbd3),
    scrollbar = Color(0xffa09aa7),
    text = Color(0xff221f24),
    muted = Color(0xff655f6b),
    accent = Color(0xff5a7f1c),
    selection = Color(0xffdcebbd),
    warning = Color(0xff8a5a00),
    error = Color(0xffb3261e),
)

private val LocalEditorColors = staticCompositionLocalOf { darkColors }

/** The recurring text sizes. A size alone keeps the rest of the surrounding style, e.g. the one of a menu item. */
internal object TextSize {
    val caption = 12.sp
    val label = 13.sp
    val body = 14.sp
}

internal object EditorTheme {
    val colors: EditorColors
        @Composable
        @ReadOnlyComposable
        get() = LocalEditorColors.current
}

@Composable
internal fun EditorTheme(isDark: Boolean, content: @Composable () -> Unit) {
    val colors = if (isDark) darkColors else lightColors
    val (accent, background, panel, raised, text, line, muted, scrollbar) = colors
    val scheme = if (isDark) darkColorScheme() else lightColorScheme()
    MaterialTheme(
        scheme.copy(
            primary = accent,
            background = background,
            surface = panel,
            surfaceContainer = raised,
            onSurface = text,
            onBackground = text,
            outline = line,
        ),
    ) {
        CompositionLocalProvider(
            LocalEditorColors provides colors,
            LocalContentColor provides text,
            LocalTextStyle provides TextStyle(fontSize = TextSize.body),
            LocalContextMenuRepresentation provides DefaultContextMenuRepresentation(
                backgroundColor = raised,
                textColor = text,
                itemHoverColor = line,
            ),
            LocalScrollbarStyle provides defaultScrollbarStyle().copy(unhoverColor = scrollbar, hoverColor = muted),
            content = content,
        )
    }
}
