package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.NotificationsActive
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
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.ScheduledCallEntity
import com.example.ui.JarvisViewModel
import com.example.ui.theme.HudAmber
import com.example.ui.theme.HudRed
import com.example.ui.theme.LocalJarvisPalette
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun CallsHubTab(viewModel: JarvisViewModel) {
    val palette = LocalJarvisPalette.current
    val context = LocalContext.current
    val calls by viewModel.scheduledCalls.collectAsStateWithLifecycle()
    var showAddDialog by remember { mutableStateOf(false) }

    val audioLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) viewModel.startCallJarvisMode(true) {}
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = {
                        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                        viewModel.startCallJarvisMode(granted) { audioLauncher.launch(Manifest.permission.RECORD_AUDIO) }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = palette.accentPrimary, contentColor = palette.voidBg),
                    modifier = Modifier.weight(1f).height(48.dp).testTag("hub_call_jarvis_btn")
                ) {
                    Icon(Icons.Rounded.Call, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Call Jarvis")
                }
                OutlinedButton(
                    onClick = { showAddDialog = true },
                    modifier = Modifier.weight(1f).height(48.dp).testTag("hub_schedule_call_btn")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, tint = palette.accentPrimary)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Schedule Call", color = palette.accentPrimary)
                }
            }
        }

        if (calls.isEmpty()) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.medium)
                        .background(palette.surface)
                        .border(1.dp, palette.border, MaterialTheme.shapes.medium)
                        .padding(18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text("No scheduled calls yet, Sir.", style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text("Say \"Call me in 10 minutes\" or schedule a wake-up/briefing call above.", style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                }
            }
        } else {
            items(calls, key = { it.id }) { call ->
                CallCard(
                    call = call,
                    onToggle = { viewModel.toggleScheduledCall(call) },
                    onRingNow = { viewModel.testIncomingCallNow(call) },
                    onDelete = { viewModel.deleteScheduledCall(call.id) }
                )
            }
        }
    }

    if (showAddDialog) {
        ScheduleCallDialog(
            onDismiss = { showAddDialog = false },
            onSave = { title, msg, delayMins, recurrence, emergency ->
                viewModel.addScheduledCall(title, msg, delayMins, recurrence, emergency)
                showAddDialog = false
            }
        )
    }
}

@Composable
private fun CallCard(
    call: ScheduledCallEntity,
    onToggle: () -> Unit,
    onRingNow: () -> Unit,
    onDelete: () -> Unit
) {
    val palette = LocalJarvisPalette.current
    val timeText = SimpleDateFormat("EEE, MMM d • HH:mm", Locale.getDefault()).format(Date(call.triggerAtMillis))
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .background(palette.surface)
            .border(1.dp, if (call.isEmergency) HudAmber else palette.border, MaterialTheme.shapes.medium)
            .padding(14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.weight(1f)) {
                Text(call.title, style = MaterialTheme.typography.titleMedium, color = palette.accentPrimary)
                Text("$timeText • ${call.recurrence}${if (call.isEmergency) " • EMERGENCY 3x" else ""}", style = MaterialTheme.typography.labelSmall, color = palette.textSecondary)
            }
            Switch(
                checked = call.isEnabled,
                onCheckedChange = { onToggle() },
                colors = SwitchDefaults.colors(checkedThumbColor = palette.voidBg, checkedTrackColor = palette.accentPrimary)
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(call.message, style = MaterialTheme.typography.bodySmall, color = palette.textPrimary)
        Spacer(modifier = Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onRingNow, modifier = Modifier.height(48.dp)) {
                Icon(Icons.Rounded.NotificationsActive, contentDescription = null, tint = palette.accentPrimary)
                Spacer(modifier = Modifier.width(6.dp))
                Text("Ring Now", color = palette.accentPrimary)
            }
            IconButton(onClick = onDelete, modifier = Modifier.minimumInteractiveComponentSize()) {
                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete call", tint = HudRed)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ScheduleCallDialog(
    onDismiss: () -> Unit,
    onSave: (String, String, Int, String, Boolean) -> Unit
) {
    val palette = LocalJarvisPalette.current
    var title by remember { mutableStateOf("Briefing Reminder") }
    var message by remember { mutableStateOf("Sir, you requested a follow-up call.") }
    var delayMins by remember { mutableIntStateOf(10) }
    var recurrence by remember { mutableStateOf("ONCE") }
    var isEmergency by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.surfaceElevated,
        title = { Text("Schedule JARVIS Call", color = palette.accentPrimary) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = title, onValueChange = { title = it }, label = { Text("Call Title") }, singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = palette.accentPrimary, unfocusedBorderColor = palette.border, focusedTextColor = palette.textPrimary, unfocusedTextColor = palette.textPrimary)
                )
                OutlinedTextField(
                    value = message, onValueChange = { message = it }, label = { Text("Spoken Message") }, minLines = 2,
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = palette.accentPrimary, unfocusedBorderColor = palette.border, focusedTextColor = palette.textPrimary, unfocusedTextColor = palette.textPrimary)
                )
                Text("Delay from now (minutes)", style = MaterialTheme.typography.labelSmall, color = palette.textSecondary)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf(1, 5, 10, 30, 60).forEach { m ->
                        FilterChip(
                            selected = delayMins == m,
                            onClick = { delayMins = m },
                            label = { Text("${m}m") },
                            colors = FilterChipDefaults.filterChipColors(containerColor = palette.surface, selectedContainerColor = palette.accentPrimary, selectedLabelColor = palette.voidBg)
                        )
                    }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf("ONCE", "DAILY", "WEEKDAYS").forEach { rec ->
                        FilterChip(
                            selected = recurrence == rec,
                            onClick = { recurrence = rec },
                            label = { Text(rec) },
                            colors = FilterChipDefaults.filterChipColors(containerColor = palette.surface, selectedContainerColor = palette.accentPrimary, selectedLabelColor = palette.voidBg)
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    Text("Emergency retry (up to 3x)", style = MaterialTheme.typography.bodySmall, color = palette.textPrimary)
                    Switch(checked = isEmergency, onCheckedChange = { isEmergency = it })
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(title, message, delayMins, recurrence, isEmergency) },
                colors = ButtonDefaults.buttonColors(containerColor = palette.accentPrimary, contentColor = palette.voidBg)
            ) { Text("Schedule") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = palette.textSecondary) } }
    )
}
