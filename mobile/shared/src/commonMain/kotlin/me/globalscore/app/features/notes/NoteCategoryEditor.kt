package me.globalscore.app.features.notes

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import globalscore.shared.generated.resources.*
import me.globalscore.app.LocalDarkTheme
import org.jetbrains.compose.resources.painterResource

@Composable
internal fun NoteCategoryEditor(categories: List<String>, enabled: Boolean, onChange: (List<String>) -> Unit) {
    val palette = notesChromePalette(LocalDarkTheme.current)
    var adding by remember { mutableStateOf(false) }
    var value by remember { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    fun addCategory() {
        val added = normalizedNoteCategories(value)
        if (added.isEmpty()) return
        onChange((categories + added).distinctBy(String::lowercase))
        value = ""
        adding = false
    }
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
        FlowRow(
            modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            categories.forEach { category ->
                InputChip(
                    selected = false, enabled = enabled,
                    onClick = { onChange(categories.filterNot { it == category }) },
                    shape = CircleShape,
                    label = { Text(category, color = palette.ink) },
                    trailingIcon = { Icon(painterResource(Res.drawable.note_cancel), "Quitar $category", Modifier.size(13.dp), tint = palette.muted) },
                    border = BorderStroke(1.dp, palette.accent.copy(alpha = 0.12f)),
                    colors = InputChipDefaults.inputChipColors(containerColor = palette.accent.copy(alpha = 0.045f)),
                )
            }
            if (!adding) {
                SuggestionChip(
                    enabled = enabled, onClick = { adding = true }, shape = CircleShape,
                    label = { Text("+ Categoría", color = palette.accent) },
                    border = BorderStroke(1.dp, palette.accent.copy(alpha = 0.2f)),
                )
            }
        }
        if (adding) {
            Surface(
                modifier = Modifier.padding(top = 10.dp).widthIn(max = 300.dp).fillMaxWidth(),
                shape = CircleShape, color = palette.accent.copy(alpha = 0.05f),
                border = BorderStroke(1.dp, palette.accent.copy(alpha = 0.2f)),
            ) {
                Row(Modifier.padding(start = 16.dp, end = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                    BasicTextField(
                        value = value, onValueChange = { value = it }, enabled = enabled, singleLine = true,
                        modifier = Modifier.weight(1f).focusRequester(focus).semantics { contentDescription = "Nombre de categoría" },
                        textStyle = MaterialTheme.typography.bodyMedium.copy(color = palette.ink), cursorBrush = SolidColor(palette.accent),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done), keyboardActions = KeyboardActions(onDone = { addCategory() }),
                        decorationBox = { inner -> Box { if (value.isEmpty()) Text("Nueva categoría", color = palette.muted, style = MaterialTheme.typography.bodyMedium); inner() } },
                    )
                    IconButton(onClick = { adding = false; value = "" }, enabled = enabled) {
                        Icon(painterResource(Res.drawable.note_cancel), "Cancelar categoría", Modifier.size(16.dp), tint = palette.muted)
                    }
                    IconButton(onClick = { addCategory() }, enabled = enabled && value.isNotBlank()) {
                        Icon(painterResource(Res.drawable.note_check), "Añadir categoría", Modifier.size(18.dp), tint = palette.accent)
                    }
                }
            }
            LaunchedEffect(Unit) { focus.requestFocus() }
        }
    }
}
