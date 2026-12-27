package io.github.quillraven.kfgeditor.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TriStateCheckbox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.quillraven.kfgeditor.config.EditorObject
import io.github.quillraven.kfgeditor.config.Property
import io.github.quillraven.kfgeditor.config.PropertyGroup
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.descriptors.SerialKind
import kotlinx.serialization.descriptors.StructureKind
import kotlinx.serialization.descriptors.elementNames
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** The properties of the object in the groups of its category. Values that the file does not have are muted. */
@Composable
internal fun PropertyPanel(state: EditorState, obj: EditorObject) {
    obj.propertyGroups.forEach { group ->
        val isOpen = state.isOpen(group)
        Column(Modifier.fillMaxWidth().bottomLine(EditorTheme.colors.line)) {
            GroupHeader(group, isOpen, onClick = { state.toggleGroup(group) })
            if (isOpen) {
                Column(
                    modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                    // the fields of another object must not keep what was typed
                    group.properties.forEach { key(obj, it.name) { PropertyRow(state, it) } }
                }
            }
        }
    }
}

@Composable
private fun GroupHeader(group: PropertyGroup, isOpen: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(group.name, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.weight(1f))
        // also shown while the group is closed, so that nobody has to search for it
        val missing = group.properties.count { it.isRequired && !it.isSet }
        if (missing > 0) Text("$missing required", color = EditorTheme.colors.error)
        MutedText("${group.properties.count { it.isSet }} of ${group.properties.size} set")
        Icon(
            imageVector = EditorIcons.expand,
            contentDescription = if (isOpen) "Collapse" else "Expand",
            modifier = Modifier.rotate(if (isOpen) 180f else 0f),
            tint = EditorTheme.colors.muted,
        )
    }
}

@Composable
private fun PropertyRow(state: EditorState, property: Property) {
    val (name, type) = property
    if (type.kind == StructureKind.LIST) {
        ListProperty(state, property)
        return
    }
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        MutedText(property.label, Modifier.weight(1f))
        ValueEditor(
            onFocusChange = { state.isTyping = it },
            description = name.toLabel(),
            type = type,
            value = property.value,
            options = property.options,
            onChange = { value, mergeKey -> state.editing.setProperty(property, value, mergeKey) },
            modifier = Modifier.weight(1f),
            isMuted = !property.isSet,
            isRequired = property.isRequired,
        )
    }
}

/** The name of the property for a reader, with a star if it is required. */
private val Property.label: String
    get() = if (isRequired) "${name.toLabel()} *" else name.toLabel()

/**
 * The editor for a single [value] of the config class [type]: a checkbox, a menu for enums and [options], or a text
 * field. [onChange] gets null to unset the value. Other types are only shown. A field that [isRequired] is marked while
 * it is empty.
 */
@Composable
private fun ValueEditor(
    description: String,
    type: SerialDescriptor,
    value: JsonElement?,
    options: List<String>?,
    onChange: (value: JsonElement?, mergeKey: Any?) -> Unit,
    onFocusChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    isMuted: Boolean = false,
    isRequired: Boolean = false,
) {
    val content = (value as? JsonPrimitive)?.takeIf { it !is JsonNull }?.content
    val choices = if (type.kind == SerialKind.ENUM) type.elementNames.toList() else options
    when {
        // an empty checkbox would look like a "no"
        type.kind == PrimitiveKind.BOOLEAN && isRequired && content == null -> Row(
            modifier = modifier,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TriStateCheckbox(
                state = ToggleableState.Indeterminate,
                onClick = { onChange(JsonPrimitive(true), null) },
                modifier = Modifier.size(24.dp).semantics { contentDescription = description },
                colors = CheckboxDefaults.colors(checkedColor = EditorTheme.colors.error),
            )
            Text(REQUIRED, color = EditorTheme.colors.error)
        }

        type.kind == PrimitiveKind.BOOLEAN -> Box(modifier) {
            Checkbox(
                checked = content == "true",
                onCheckedChange = { onChange(JsonPrimitive(it), null) },
                modifier = Modifier.size(24.dp).semantics { contentDescription = description },
            )
        }

        choices != null -> EditorDropdown(
            text = if (isRequired && content == null) REQUIRED else value.toText(type),
            choices = if (isRequired) choices else listOf(null) + choices,
            label = { choice -> if (choice == null) "–" else JsonPrimitive(choice).toText(type) },
            onChoose = { choice -> onChange(choice?.let(::JsonPrimitive), null) },
            modifier = modifier,
            isMuted = isMuted,
            isMissing = isRequired && content == null,
        )

        type.kind is PrimitiveKind -> EditorTextField(
            value = content?.removeSuffix(".0").orEmpty(),
            description = description,
            onFocusChange = onFocusChange,
            onChange = { text, mergeKey ->
                if (text.isEmpty()) {
                    onChange(null, mergeKey)
                } else {
                    type.parse(text)?.let { onChange(it, mergeKey) }
                }
            },
            modifier = modifier,
            isMuted = isMuted,
            input = type.textInput,
            isRequired = isRequired,
        )

        else -> Text(value.toText(type), modifier, color = EditorTheme.colors.muted)
    }
}

private val SerialDescriptor.textInput: TextInput
    get() = when (kind) {
        PrimitiveKind.INT, PrimitiveKind.LONG -> TextInput.WHOLE_NUMBER
        PrimitiveKind.FLOAT, PrimitiveKind.DOUBLE -> TextInput.NUMBER
        else -> TextInput.ANY
    }

private fun SerialDescriptor.parse(text: String): JsonPrimitive? = when (kind) {
    PrimitiveKind.STRING -> JsonPrimitive(text)
    PrimitiveKind.INT, PrimitiveKind.LONG -> text.toLongOrNull()?.let(::JsonPrimitive)
    PrimitiveKind.FLOAT, PrimitiveKind.DOUBLE -> text.toFloatOrNull()?.takeIf { it.isFinite() }?.let(::JsonPrimitive)
    else -> null
}

/** The items of a list with a button to add and one per item to remove it. Items of a class have a row per field. */
@Composable
private fun ListProperty(state: EditorState, property: Property) {
    val (name, type, value) = property
    val itemType = type.getElementDescriptor(0)
    val items = value as? JsonArray ?: JsonArray(emptyList())

    fun update(items: List<JsonElement>, mergeKey: Any? = null) =
        state.editing.setProperty(property, JsonArray(items), mergeKey)

    fun replace(index: Int, item: JsonElement, mergeKey: Any?) =
        update(items.mapIndexed { i, old -> if (i == index) item else old }, mergeKey)

    MutedText(name.toLabel())
    items.forEachIndexed { index, item ->
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (itemType.kind == StructureKind.CLASS) {
                    val fields = item as JsonObject
                    itemType.elementNames.forEachIndexed { fieldIdx, field ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            MutedText(field.toLabel(), Modifier.weight(1f))
                            ValueEditor(
                                onFocusChange = { state.isTyping = it },
                                description = "${name.toLabel()} ${index + 1} ${field.toLabel()}",
                                type = itemType.getElementDescriptor(fieldIdx),
                                value = fields[field],
                                options = null,
                                onChange = { newValue, mergeKey ->
                                    newValue?.let { replace(index, JsonObject(fields + (field to it)), mergeKey) }
                                },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                } else {
                    ValueEditor(
                        onFocusChange = { state.isTyping = it },
                        description = "${name.toLabel()} ${index + 1}",
                        type = itemType,
                        value = item,
                        options = property.options,
                        onChange = { newValue, mergeKey -> newValue?.let { replace(index, it, mergeKey) } },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
            EditorButton(onClick = { update(items.filterIndexed { i, _ -> i != index }) }) { Text("Remove") }
        }
    }
    EditorButton(onClick = { update(items + itemType.newItem(property.options)) }) { Text("Add to ${name.toLabel()}") }
}

private fun SerialDescriptor.newItem(options: List<String>?): JsonElement = when (kind) {
    SerialKind.ENUM -> JsonPrimitive(getElementName(0))
    PrimitiveKind.STRING -> JsonPrimitive(options?.firstOrNull().orEmpty())
    PrimitiveKind.BOOLEAN -> JsonPrimitive(false)
    StructureKind.CLASS -> JsonObject(
        elementNames.withIndex().associate { [index, field] -> field to getElementDescriptor(index).newItem(null) },
    )

    else -> JsonPrimitive(1)
}

/** This value of the config class [type] for a reader: `Yes`, `2.5`, `Fire damage`, or `–` for no value. */
internal fun JsonElement?.toText(type: SerialDescriptor): String = when (this) {
    null, JsonNull -> "–"
    is JsonArray -> if (isEmpty()) "–" else joinToString { it.toText(type.getElementDescriptor(0)) }
    is JsonObject -> when (type.kind) {
        StructureKind.CLASS -> type.elementNames.withIndex().joinToString { [index, field] ->
            "${field.toLabel()} ${get(field).toText(type.getElementDescriptor(index))}"
        }

        else -> if (isEmpty()) "–" else entries.joinToString { [key, value] ->
            "${key.toLabel()} ${value.toText(type.getElementDescriptor(1))}"
        }
    }

    is JsonPrimitive -> when {
        type.kind == SerialKind.ENUM -> content.toLabel()
        isString -> content.ifEmpty { "–" }
        content == "true" -> "Yes"
        content == "false" -> "No"
        else -> content.removeSuffix(".0")
    }
}
