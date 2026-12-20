package com.aj.apps.journal

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun JournalTagPicker(selected: List<String>, known: List<String>, content: String, enabled: Boolean,
    onChange: (List<String>) -> Unit, onCreate: suspend (String) -> String) {
    var query by rememberSaveable { mutableStateOf("") }
    var expanded by remember { mutableStateOf(false) }
    var creating by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val name = cleanJournalTag(query)
    val exists = (known + selected).any { journalTagKey(it) == journalTagKey(name) }
    val suggestions = remember(known, selected, query, content) { journalTagSuggestions(known, selected, query, content).take(30) }
    fun add(tag: String) { onChange(uniqueJournalTags(selected + tag)); query = ""; expanded = false }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (selected.isNotEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            selected.forEach { tag -> InputChip(selected = true, enabled = enabled && !creating,
                onClick = { onChange(selected.filter { journalTagKey(it) != journalTagKey(tag) }) },
                label = { Text(tag) }, trailingIcon = { Icon(Icons.Outlined.Close, "Remove tag $tag", Modifier.size(18.dp)) }) }
        }
        ExposedDropdownMenuBox(expanded = expanded && enabled && !creating && selected.size < 30, onExpandedChange = { expanded = it }) {
            OutlinedTextField(query, { query = it.take(60); expanded = true; error = null }, singleLine = true,
                enabled = enabled && !creating && selected.size < 30,
                label = { Text("Tags") }, placeholder = { Text(if (selected.size >= 30) "30 tags selected" else "Search or create a tag") },
                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded) },
                modifier = Modifier.fillMaxWidth().menuAnchor(MenuAnchorType.PrimaryEditable))
            ExposedDropdownMenu(expanded = expanded && enabled && !creating && selected.size < 30, onDismissRequest = { expanded = false }) {
                DropdownMenuItem(text = { Text("+ New tag" + if (name.isNotEmpty() && !exists) " “$name”" else if (exists) " (already exists)" else "") },
                    enabled = !exists && name.length <= 60,
                    onClick = {
                        if (name.isNotEmpty()) {
                            creating = true
                            scope.launch {
                                try { add(onCreate(name)) } catch (e: Exception) { error = e.message }
                                finally { creating = false }
                            }
                        }
                    })
                suggestions.forEach { tag -> DropdownMenuItem(text = { Text(tag) }, onClick = { add(tag) }) }
            }
        }
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
    }
}
