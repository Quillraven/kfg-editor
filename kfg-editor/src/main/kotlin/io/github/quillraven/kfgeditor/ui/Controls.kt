package io.github.quillraven.kfgeditor.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.TooltipArea
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import io.github.quillraven.kfgeditor.config.Geometry
import io.github.quillraven.kfgeditor.config.ShapeRole

internal val CORNERS = RoundedCornerShape(6.dp)

internal object EditorIcons {
    val play = icon("M8 5v14l11-7z")
    val pause = icon("M6 5h4v14H6zM14 5h4v14h-4z")
    val expand = icon("M7 9l5 6 5-6z")
    val lightTheme = icon(
        "M12 8a4 4 0 1 0 0 8a4 4 0 1 0 0-8z" +
                "M11 2h2v3h-2zM11 19h2v3h-2zM2 11h3v2h-3zM19 11h3v2h-3z" +
                "M4.2 5.6L5.6 4.2L7.7 6.3L6.3 7.7zM16.3 17.7L17.7 16.3L19.8 18.4L18.4 19.8z" +
                "M4.2 18.4L6.3 16.3L7.7 17.7L5.6 19.8zM16.3 6.3L18.4 4.2L19.8 5.6L17.7 7.7z",
    )
    val darkTheme = icon("M20 14.5A8.5 8.5 0 0 1 9.5 4A8.5 8.5 0 1 0 20 14.5z")
    val listView = icon("M4 5h16v3H4zM4 10.5h16v3H4zM4 16h16v3H4z")
    val gridView = icon("M4 4h7v7H4zM13 4h7v7h-7zM4 13h7v7H4zM13 13h7v7h-7z")
    val zoomIn = icon("M11 5h2v6h6v2h-6v6h-2v-6H5v-2h6z")
    val zoomOut = icon("M5 11h14v2H5z")

    private fun icon(path: String): ImageVector = ImageVector.Builder(
        defaultWidth = 18.dp,
        defaultHeight = 18.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).addPath(PathParser().parsePathString(path).toNodes(), fill = SolidColor(Color.White)).build()
}

/** A button that does something when it is clicked. */
@Composable
internal fun EditorButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isEnabled: Boolean = true,
    content: @Composable RowScope.() -> Unit,
) {
    val click = Modifier.clickable(isEnabled, role = Role.Button, onClick = onClick)
    ButtonFrame(click, isHighlighted = false, isEnabled, modifier, content)
}

/** A button that switches something on and off; it is highlighted while it is on. */
@Composable
internal fun EditorToggle(
    isOn: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit,
) {
    val toggle = Modifier.toggleable(isOn, onValueChange = { onClick() })
    ButtonFrame(toggle, isHighlighted = isOn, isEnabled = true, modifier, content)
}

/** A button for one of several options; the selected one is highlighted. */
@Composable
internal fun EditorChoice(
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isEnabled: Boolean = true,
    content: @Composable RowScope.() -> Unit,
) {
    val select = Modifier.selectable(isSelected, isEnabled, Role.RadioButton, onClick = onClick)
    ButtonFrame(select, isHighlighted = isSelected, isEnabled, modifier, content)
}

/** The look of all buttons; [interaction] is what makes one react to clicks. */
@Composable
private fun ButtonFrame(
    interaction: Modifier,
    isHighlighted: Boolean,
    isEnabled: Boolean,
    modifier: Modifier,
    content: @Composable RowScope.() -> Unit,
) {
    val border = BorderStroke(1.dp, if (isHighlighted) EditorTheme.colors.accent else EditorTheme.colors.line)
    Row(
        modifier = modifier
            .alpha(if (isEnabled) 1f else 0.4f)
            .clip(CORNERS)
            .background(if (isHighlighted) EditorTheme.colors.selection else EditorTheme.colors.raised)
            .border(border, CORNERS)
            .then(interaction)
            .defaultMinSize(minHeight = 32.dp)
            .padding(PaddingValues(horizontal = 11.dp, vertical = 5.dp)),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

@Composable
internal fun EditorIconButton(icon: ImageVector, description: String, onClick: () -> Unit) {
    Tooltip(description) {
        EditorButton(onClick) { Icon(icon, description, tint = EditorTheme.colors.text) }
    }
}

/** Shows the [text] while the mouse rests on the [content]. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun Tooltip(text: String, content: @Composable () -> Unit) {
    TooltipArea(
        tooltip = {
            Text(
                text = text,
                modifier = Modifier
                    .background(EditorTheme.colors.raised, CORNERS)
                    .border(1.dp, EditorTheme.colors.line, CORNERS)
                    .padding(horizontal = 9.dp, vertical = 5.dp),
                fontSize = TextSize.label,
            )
        },
        content = content,
    )
}

/** A tab that fills its share of the row. */
@Composable
internal fun RowScope.EditorTab(isSelected: Boolean, onClick: () -> Unit, content: @Composable RowScope.() -> Unit) {
    Box(
        modifier = Modifier.weight(1f).selectable(isSelected, onClick = onClick),
        contentAlignment = Alignment.BottomCenter,
    ) {
        Row(
            modifier = Modifier.padding(vertical = 9.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
            content = content,
        )
        if (isSelected) Box(Modifier.matchParentSize().bottomLine(EditorTheme.colors.accent, 2.dp))
    }
}

/** The sign of a shape in the color of its [role]. The edge keeps bright colors visible in the light theme. */
@Composable
internal fun ShapeSign(role: ShapeRole, geometry: Geometry) {
    val shape = if (geometry == Geometry.RECT) RoundedCornerShape(2.dp) else CircleShape
    Box(Modifier.size(12.dp).background(role.color, shape).border(1.dp, EditorTheme.colors.muted, shape))
}

@Composable
internal fun MutedText(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier, color = EditorTheme.colors.muted, fontSize = TextSize.label)
}

/** A row of a list that is highlighted while it is [isSelected]. */
@Composable
internal fun ListRow(
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit,
) {
    Row(
        modifier = modifier
            .clip(CORNERS)
            .background(if (isSelected) EditorTheme.colors.selection else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 5.dp),
        horizontalArrangement = Arrangement.spacedBy(9.dp),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

private val CAMEL_CASE = Regex("(?<=[a-z0-9])(?=[A-Z])")

/** `SPIN_ATTACK` and `spinAttack` as `Spin attack`. */
internal fun String.toLabel(): String =
    replace(CAMEL_CASE, "_").replace('_', ' ').lowercase().replaceFirstChar(Char::uppercase)
