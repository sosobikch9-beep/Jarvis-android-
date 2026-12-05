package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.MemoryEntryEntity
import com.example.ui.JarvisViewModel
import com.example.ui.theme.HudAzure
import com.example.ui.theme.HudBorder
import com.example.ui.theme.HudCyan
import com.example.ui.theme.HudRed
import com.example.ui.theme.HudSurface
import com.example.ui.theme.HudSurfaceElevated
import com.example.ui.theme.HudSurfaceHighlight
import com.example.ui.theme.HudTeal
import com.example.ui.theme.HudTextMuted
import com.example.ui.theme.HudTextPrimary
import com.example.ui.theme.HudTextSecondary
import com.example.ui.theme.HudVoid

@Composable
fun MemoryScreen(
    viewModel: JarvisViewModel,
    modifier: Modifier = Modifier
) {
    val memories by viewModel.memories.collectAsStateWithLifecycle()
    var searchQuery by remember { mutableStateOf("") }
    var editingMemory by remember { mutableStateOf<MemoryEntryEntity?>(null) }
    var showCreateDialog by remember { mutableStateOf(false) }

    val filtered = remember(memories, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) memories
        else memories.filter {
            it.fact.lowercase().contains(q) || it.category.lowercase().contains(q)
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 680.dp)
                    .padding(top = 12.dp, bottom = 10.dp)
            ) {
                Text("CORE MEMORY", style = MaterialTheme.typography.headlineMedium, color = HudCyan)
                Text(
                    "Stored locally and injected into every JARVIS turn (${memories.size} facts)",
                    style = MaterialTheme.typography.labelMedium,
                    color = HudTextSecondary
                )
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search stored facts…", color = HudTextMuted) },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = HudCyan) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = HudSurface,
                        unfocusedContainerColor = HudSurface,
                        focusedBorderColor = HudCyan,
                        unfocusedBorderColor = HudBorder,
                        focusedTextColor = HudTextPrimary,
                        unfocusedTextColor = HudTextPrimary
                    )
                )
            }

            if (filtered.isEmpty()) {
                Box(
                    modifier = Modifier.weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = Icons.Rounded.Psychology,
                            contentDescription = null,
                            tint = HudCyan.copy(alpha = 0.5f),
                            modifier = Modifier.size(48.dp)
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Text("No memories stored yet, Sir.", style = MaterialTheme.typography.titleMedium, color = HudTextPrimary)
                        Text(
                            "Say \"Remember that my name is...\" or tap + below.",
                            style = MaterialTheme.typography.bodySmall,
                            color = HudTextSecondary
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .widthIn(max = 680.dp),
                    contentPadding = PaddingValues(bottom = 88.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(filtered, key = { it.id }) { entry ->
                        MemoryCard(
                            entry = entry,
                            onClick = { editingMemory = entry },
                            onDelete = { viewModel.deleteMemory(entry.id) }
                        )
                    }
                }
            }
        }

        FloatingActionButton(
            onClick = { showCreateDialog = true },
            containerColor = HudCyan,
            contentColor = HudVoid,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(20.dp)
                .testTag("add_memory_fab")
        ) {
            Icon(Icons.Rounded.Add, contentDescription = "Add memory entry")
        }
    }

    if (showCreateDialog) {
        MemoryEditorDialog(
            initialFact = "",
            initialCategory = "Personal",
            dialogTitle = "Store Memory",
            onDismiss = { showCreateDialog = false },
            onSave = { fact, category ->
                viewModel.addMemory(fact, category)
                showCreateDialog = false
            }
        )
    }

    editingMemory?.let { entry ->
        MemoryEditorDialog(
            initialFact = entry.fact,
            initialCategory = entry.category,
            dialogTitle = "Edit Memory",
            onDismiss = { editingMemory = null },
            onSave = { fact, category ->
                viewModel.updateMemory(entry.copy(fact = fact, category = category))
                editingMemory = null
            }
        )
    }
}

@Composable
private fun MemoryCard(
    entry: MemoryEntryEntity,
    onClick: () -> Unit,
    onDelete: () -> Unit
) {
    val badgeColor = when (entry.category) {
        "Personal" -> HudCyan
        "Preference" -> HudTeal
        "Routine" -> HudAzure
        else -> HudTextSecondary
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .background(HudSurface)
            .border(1.dp, HudBorder, MaterialTheme.shapes.medium)
            .clickable(onClick = onClick)
            .padding(14.dp)
            .testTag("memory_card_${entry.id}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(badgeColor.copy(alpha = 0.14f))
                    .padding(horizontal = 8.dp, vertical = 2.dp)
            ) {
                Text(
                    text = entry.category.uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    color = badgeColor
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = entry.fact,
                style = MaterialTheme.typography.bodyLarge,
                color = HudTextPrimary
            )
        }
        IconButton(
            onClick = onDelete,
            modifier = Modifier.minimumInteractiveComponentSize()
        ) {
            Icon(
                imageVector = Icons.Rounded.DeleteOutline,
                contentDescription = "Forget ${entry.fact}",
                tint = HudRed.copy(alpha = 0.85f)
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MemoryEditorDialog(
    initialFact: String,
    initialCategory: String,
    dialogTitle: String,
    onDismiss: () -> Unit,
    onSave: (String, String) -> Unit
) {
    var fact by remember { mutableStateOf(initialFact) }
    var category by remember { mutableStateOf(initialCategory) }
    val categories = listOf("Personal", "Preference", "Routine", "General")

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = HudSurfaceElevated,
        title = { Text(dialogTitle, color = HudCyan) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = fact,
                    onValueChange = { fact = it },
                    label = { Text("Fact about Sir") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = HudCyan,
                        unfocusedBorderColor = HudBorder,
                        focusedTextColor = HudTextPrimary,
                        unfocusedTextColor = HudTextPrimary
                    )
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    categories.forEach { cat ->
                        FilterChip(
                            selected = category == cat,
                            onClick = { category = cat },
                            label = { Text(cat) },
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = HudSurface,
                                selectedContainerColor = HudSurfaceHighlight,
                                selectedLabelColor = HudCyan
                            )
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (fact.isNotBlank()) onSave(fact.trim(), category)
                },
                colors = ButtonDefaults.buttonColors(containerColor = HudCyan, contentColor = HudVoid)
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = HudTextSecondary)
            }
        }
    )
}
