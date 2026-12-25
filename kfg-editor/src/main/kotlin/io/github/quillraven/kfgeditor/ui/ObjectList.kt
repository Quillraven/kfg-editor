package io.github.quillraven.kfgeditor.ui

import androidx.compose.foundation.ContextMenuArea
import androidx.compose.foundation.ContextMenuItem
import androidx.compose.foundation.VerticalScrollbar
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.quillraven.kfgeditor.config.EditorObject
import io.github.quillraven.kfgeditor.config.Geometry
import io.github.quillraven.kfgeditor.project.Category

internal const val SEARCH_TAG = "search"

private val EditorObject.displayName: String
    get() = if (isChanged) "• $name" else name

/** The search and the objects of the current tab, or of every tab while searching. */
@Composable
internal fun ObjectList(state: EditorState, settings: EditorSettings, modifier: Modifier = Modifier) {
    val (isSearching) = state
    Column(modifier.background(EditorTheme.colors.panel)) {
        Row(
            modifier = Modifier.padding(10.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SearchField(state, Modifier.weight(1f))
            ViewToggle(state.category, settings, isEnabled = !isSearching)
        }
        Row(Modifier.fillMaxWidth().bottomLine(EditorTheme.colors.line)) {
            state.project.categories.forEach { category ->
                EditorTab(!isSearching && state.category == category, onClick = { state.showCategory(category) }) {
                    Text(category.name, fontSize = TextSize.label, maxLines = 1)
                    MutedText("${state.objectsOf(category).size}")
                }
            }
        }

        if (!isSearching && state.category.newObject != null) {
            EditorButton(
                onClick = { state.dialog = EditorDialog.NewObject(state.category) },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
            ) { Text("New object") }
        }

        val shown = if (isSearching) state.project.categories else listOf(state.category)
        // another category starts at the top
        val scroll = key(shown) { rememberLazyGridState() }
        Box(Modifier.weight(1f)) {
            LazyVerticalGrid(
                // as many columns as fit; a row or a header takes all of them
                columns = GridCells.Adaptive(84.dp),
                state = scroll,
                contentPadding = PaddingValues(start = 6.dp, top = 6.dp, end = 12.dp, bottom = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                shown.forEach { category ->
                    val objects = state.objectsOf(category)
                    if (isSearching && objects.isNotEmpty()) {
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            MutedText(category.name, Modifier.padding(start = 8.dp, top = 10.dp, bottom = 4.dp))
                        }
                    }
                    when {
                        settings.isGrid(category) -> items(objects) { ObjectTile(it, state) }
                        else -> items(objects, span = { GridItemSpan(maxLineSpan) }) { ObjectRow(it, state) }
                    }
                }
                if (isSearching && shown.all { state.objectsOf(it).isEmpty() }) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        MutedText("No object matches the search.", Modifier.padding(8.dp))
                    }
                }
            }
            VerticalScrollbar(rememberScrollbarAdapter(scroll), Modifier.align(Alignment.CenterEnd).fillMaxHeight())
        }
    }
}

@Composable
private fun SearchField(state: EditorState, modifier: Modifier) {
    BasicTextField(
        state = state.query,
        modifier = modifier.testTag(SEARCH_TAG).onFocusChanged { state.isTyping = it.isFocused },
        lineLimits = TextFieldLineLimits.SingleLine,
        textStyle = TextStyle(color = EditorTheme.colors.text, fontSize = TextSize.body),
        cursorBrush = SolidColor(EditorTheme.colors.accent),
        decorator = { field ->
            Box(
                Modifier
                    .background(EditorTheme.colors.background, CORNERS)
                    .border(1.dp, EditorTheme.colors.line, CORNERS)
                    .padding(horizontal = 9.dp, vertical = 7.dp),
            ) {
                if (state.query.text.isEmpty()) Text("Search all objects", color = EditorTheme.colors.muted)
                field()
            }
        },
    )
}

/** Switches the list of the [category] between rows and a grid; the icon shows the view that a click opens. */
@Composable
private fun ViewToggle(category: Category<*>, settings: EditorSettings, isEnabled: Boolean) {
    val isGrid = settings.isGrid(category)
    val icon = if (isGrid) EditorIcons.listView else EditorIcons.gridView
    val description = if (isGrid) "List view" else "Grid view"
    Tooltip(description) {
        EditorButton(onClick = { settings.toggleGrid(category) }, isEnabled = isEnabled) {
            Icon(icon, description, tint = EditorTheme.colors.text)
        }
    }
}

@Composable
private fun ObjectRow(obj: EditorObject, state: EditorState) {
    val hover = remember { MutableInteractionSource() }
    val isHovered by hover.collectIsHoveredAsState()
    val isSelected = state.selected == obj
    DeleteMenu(obj, state) {
        ListRow(isSelected, onClick = { state.open(obj) }, Modifier.fillMaxWidth().hoverable(hover)) {
            SpriteThumbnail(obj.sprite, Modifier.size(width = 36.dp, height = 28.dp))
            Text(obj.displayName, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            obj.category.badgeRole?.takeIf(obj::has)?.let { role ->
                ShapeSign(role, Geometry.RECT)
                MutedText(role.name)
            }
            // the space stays, so that the row does not change under the pointer
            Box(Modifier.size(24.dp)) {
                if (isSelected || isHovered) DeleteButton(onClick = { state.askToDelete(obj) })
            }
        }
    }
}

@Composable
private fun DeleteButton(onClick: () -> Unit) {
    Tooltip("Delete object") {
        Box(Modifier.size(24.dp).clip(CORNERS).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
            Icon(EditorIcons.delete, "Delete object", tint = EditorTheme.colors.muted)
        }
    }
}

/** Offers to delete the [obj] on a right click. */
@Composable
private fun DeleteMenu(obj: EditorObject, state: EditorState, content: @Composable () -> Unit) {
    ContextMenuArea(items = { listOf(ContextMenuItem("Delete…") { state.askToDelete(obj) }) }, content = content)
}

private fun EditorState.askToDelete(obj: EditorObject) {
    dialog = EditorDialog.DeleteObject(obj)
}

@Composable
private fun ObjectTile(obj: EditorObject, state: EditorState) {
    val hover = remember { MutableInteractionSource() }
    val isHovered by hover.collectIsHoveredAsState()
    val isSelected = state.selected == obj
    DeleteMenu(obj, state) {
        Box(Modifier.hoverable(hover)) {
            Column(
                modifier = Modifier
                    .clip(CORNERS)
                    .background(if (isSelected) EditorTheme.colors.selection else Color.Transparent)
                    .clickable { state.open(obj) }
                    .padding(5.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                SpriteThumbnail(obj.sprite, Modifier.fillMaxWidth().height(54.dp))
                Text(obj.displayName, fontSize = TextSize.caption, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (isSelected || isHovered) {
                Box(Modifier.align(Alignment.TopEnd)) { DeleteButton(onClick = { state.askToDelete(obj) }) }
            }
        }
    }
}
