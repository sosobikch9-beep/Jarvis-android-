package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import com.example.data.prefs.JarvisMode
import com.example.ui.JarvisViewModel
import com.example.ui.theme.HudRed
import com.example.ui.theme.LocalJarvisPalette

@Composable
fun SmartHomeHubTab(viewModel: JarvisViewModel) {
    val palette = LocalJarvisPalette.current
    val devices by viewModel.smartDevices.collectAsStateWithLifecycle()
    val routines by viewModel.routines.collectAsStateWithLifecycle()
    var showAddDevice by remember { mutableStateOf(false) }
    var showAddRoutine by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = { showAddDevice = true },
                    colors = ButtonDefaults.buttonColors(containerColor = palette.accentPrimary, contentColor = palette.voidBg),
                    modifier = Modifier.weight(1f).height(48.dp).testTag("add_smart_device_btn")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Add Device")
                }
                OutlinedButton(
                    onClick = { showAddRoutine = true },
                    modifier = Modifier.weight(1f).height(48.dp).testTag("add_routine_btn")
                ) {
                    Icon(Icons.Rounded.Bolt, contentDescription = null, tint = palette.accentPrimary)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Add Routine", color = palette.accentPrimary)
                }
            }
        }

        item {
            Text("SMART DEVICES & WEBHOOKS", style = MaterialTheme.typography.labelMedium, color = palette.accentPrimary)
        }

        if (devices.isEmpty()) {
            item {
                Text(
                    "Add Home Assistant entities, Philips Hue lights, or IFTTT/Make webhooks here. Configure URLs and tokens in Settings.",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textSecondary
                )
            }
        } else {
            items(devices, key = { it.id }) { dev ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.medium)
                        .background(palette.surface)
                        .border(1.dp, palette.border, MaterialTheme.shapes.medium)
                        .padding(12.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(dev.name, style = MaterialTheme.typography.titleMedium, color = palette.accentPrimary)
                            Text("${dev.provider} • ${dev.commandType} • ${dev.entityIdOrUrl}", style = MaterialTheme.typography.labelSmall, color = palette.textSecondary)
                            Text("Status: ${dev.lastState}", style = MaterialTheme.typography.bodySmall, color = palette.textMuted)
                        }
                        IconButton(onClick = { viewModel.deleteSmartDevice(dev.id) }, modifier = Modifier.minimumInteractiveComponentSize()) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete device", tint = HudRed)
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (dev.provider == "WEBHOOK" || dev.commandType == "SCENE") {
                            Button(
                                onClick = { viewModel.triggerSmartDevice(dev, "trigger") },
                                colors = ButtonDefaults.buttonColors(containerColor = palette.accentPrimary, contentColor = palette.voidBg),
                                modifier = Modifier.height(48.dp)
                            ) { Text("Trigger") }
                        } else {
                            Button(
                                onClick = { viewModel.triggerSmartDevice(dev, "on") },
                                colors = ButtonDefaults.buttonColors(containerColor = palette.accentPrimary, contentColor = palette.voidBg),
                                modifier = Modifier.height(48.dp)
                            ) { Text("On") }
                            OutlinedButton(onClick = { viewModel.triggerSmartDevice(dev, "off") }, modifier = Modifier.height(48.dp)) {
                                Text("Off", color = palette.accentPrimary)
                            }
                        }
                    }
                }
            }
        }

        item {
            Spacer(modifier = Modifier.height(6.dp))
            Text("CUSTOM VOICE ROUTINES", style = MaterialTheme.typography.labelMedium, color = palette.accentPrimary)
        }

        if (routines.isEmpty()) {
            item {
                Text("No routines yet. Try: \"When I say Goodnight -> dim lights & Sleep mode\".", style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
            }
        } else {
            items(routines, key = { it.id }) { r ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.medium)
                        .background(palette.surface)
                        .border(1.dp, palette.border, MaterialTheme.shapes.medium)
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(r.name, style = MaterialTheme.typography.titleMedium, color = palette.accentPrimary)
                        Text("Trigger: \"${r.triggerPhrase}\"", style = MaterialTheme.typography.labelSmall, color = palette.textSecondary)
                        Text(r.actionsSummary, style = MaterialTheme.typography.bodySmall, color = palette.textPrimary)
                    }
                    IconButton(onClick = { viewModel.runRoutine(r) }, modifier = Modifier.minimumInteractiveComponentSize()) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = "Run routine", tint = palette.accentPrimary)
                    }
                    IconButton(onClick = { viewModel.deleteRoutine(r.id) }, modifier = Modifier.minimumInteractiveComponentSize()) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete routine", tint = HudRed)
                    }
                }
            }
        }
    }

    if (showAddDevice) {
        AddDeviceDialog(onDismiss = { showAddDevice = false }) { name, provider, target, cmdType ->
            viewModel.addSmartDevice(name, provider, target, cmdType)
            showAddDevice = false
        }
    }

    if (showAddRoutine) {
        AddRoutineDialog(onDismiss = { showAddRoutine = false }) { name, phrase, actions, modeId ->
            viewModel.addRoutine(name, phrase, actions, modeId)
            showAddRoutine = false
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AddDeviceDialog(onDismiss: () -> Unit, onSave: (String, String, String, String) -> Unit) {
    val palette = LocalJarvisPalette.current
    var name by remember { mutableStateOf("") }
    var provider by remember { mutableStateOf("HOME_ASSISTANT") }
    var target by remember { mutableStateOf("") }
    var cmdType by remember { mutableStateOf("LIGHT") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.surfaceElevated,
        title = { Text("Add Device or Webhook", color = palette.accentPrimary) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = name, onValueChange = { name = it }, label = { Text("Command Name (e.g. Movie Mode)") }, singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = palette.accentPrimary, unfocusedBorderColor = palette.border, focusedTextColor = palette.textPrimary, unfocusedTextColor = palette.textPrimary)
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("HOME_ASSISTANT", "PHILIPS_HUE", "WEBHOOK").forEach { p ->
                        FilterChip(
                            selected = provider == p,
                            onClick = { provider = p },
                            label = { Text(p.replace("_", " ")) },
                            colors = FilterChipDefaults.filterChipColors(containerColor = palette.surface, selectedContainerColor = palette.accentPrimary, selectedLabelColor = palette.voidBg)
                        )
                    }
                }
                OutlinedTextField(
                    value = target,
                    onValueChange = { target = it },
                    label = { Text(if (provider == "WEBHOOK") "Webhook HTTPS URL" else if (provider == "PHILIPS_HUE") "Hue Light ID (e.g. 1)" else "HA Entity ID (e.g. light.office)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = palette.accentPrimary, unfocusedBorderColor = palette.border, focusedTextColor = palette.textPrimary, unfocusedTextColor = palette.textPrimary)
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("LIGHT", "SWITCH", "FAN", "CLIMATE", "SCENE", "WEBHOOK").forEach { t ->
                        FilterChip(
                            selected = cmdType == t,
                            onClick = { cmdType = t },
                            label = { Text(t) },
                            colors = FilterChipDefaults.filterChipColors(containerColor = palette.surface, selectedContainerColor = palette.accentPrimary, selectedLabelColor = palette.voidBg)
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { if (name.isNotBlank() && target.isNotBlank()) onSave(name, provider, target, cmdType) },
                colors = ButtonDefaults.buttonColors(containerColor = palette.accentPrimary, contentColor = palette.voidBg)
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = palette.textSecondary) } }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AddRoutineDialog(onDismiss: () -> Unit, onSave: (String, String, String, String) -> Unit) {
    val palette = LocalJarvisPalette.current
    var name by remember { mutableStateOf("") }
    var phrase by remember { mutableStateOf("") }
    var actions by remember { mutableStateOf("") }
    var selectedMode by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.surfaceElevated,
        title = { Text("Create Voice Routine", color = palette.accentPrimary) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = name, onValueChange = { name = it }, label = { Text("Routine Name (e.g. Goodnight)") }, singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = palette.accentPrimary, unfocusedBorderColor = palette.border, focusedTextColor = palette.textPrimary, unfocusedTextColor = palette.textPrimary)
                )
                OutlinedTextField(
                    value = phrase, onValueChange = { phrase = it }, label = { Text("Trigger Phrase") }, singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = palette.accentPrimary, unfocusedBorderColor = palette.border, focusedTextColor = palette.textPrimary, unfocusedTextColor = palette.textPrimary)
                )
                OutlinedTextField(
                    value = actions, onValueChange = { actions = it }, label = { Text("Actions to Execute") }, minLines = 2,
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = palette.accentPrimary, unfocusedBorderColor = palette.border, focusedTextColor = palette.textPrimary, unfocusedTextColor = palette.textPrimary)
                )
                Text("Optional Protocol Switch", style = MaterialTheme.typography.labelSmall, color = palette.textSecondary)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("", JarvisMode.FOCUS.id, JarvisMode.WORK.id, JarvisMode.SLEEP.id, JarvisMode.GAMING.id).forEach { m ->
                        FilterChip(
                            selected = selectedMode == m,
                            onClick = { selectedMode = m },
                            label = { Text(if (m.isEmpty()) "None" else m.uppercase()) },
                            colors = FilterChipDefaults.filterChipColors(containerColor = palette.surface, selectedContainerColor = palette.accentPrimary, selectedLabelColor = palette.voidBg)
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { if (name.isNotBlank() && actions.isNotBlank()) onSave(name, phrase.ifBlank { name }, actions, selectedMode) },
                colors = ButtonDefaults.buttonColors(containerColor = palette.accentPrimary, contentColor = palette.voidBg)
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = palette.textSecondary) } }
    )
}
