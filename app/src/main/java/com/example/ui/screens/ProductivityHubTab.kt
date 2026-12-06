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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Timer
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
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.JarvisViewModel
import com.example.ui.theme.HudGreen
import com.example.ui.theme.HudRed
import com.example.ui.theme.LocalJarvisPalette
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProductivityHubTab(viewModel: JarvisViewModel) {
    val palette = LocalJarvisPalette.current
    val context = LocalContext.current
    val habits by viewModel.habits.collectAsStateWithLifecycle()
    val expenses by viewModel.expenses.collectAsStateWithLifecycle()
    val shopping by viewModel.shoppingItems.collectAsStateWithLifecycle()
    val goals by viewModel.goals.collectAsStateWithLifecycle()
    val journal by viewModel.journalEntries.collectAsStateWithLifecycle()
    val meetings by viewModel.meetingRecordings.collectAsStateWithLifecycle()
    val isRecordingMeeting by viewModel.isRecordingMeeting.collectAsStateWithLifecycle()

    var section by remember { mutableIntStateOf(0) } // 0=Focus&Habits, 1=Expenses&Shop, 2=Goals&Journal, 3=Meetings
    var habitInput by remember { mutableStateOf("") }
    var expenseAmt by remember { mutableStateOf("") }
    var expenseDesc by remember { mutableStateOf("") }
    var shopInput by remember { mutableStateOf("") }
    var goalInput by remember { mutableStateOf("") }
    var journalInput by remember { mutableStateOf("") }
    var meetingTitle by remember { mutableStateOf("Executive Sync") }

    val micLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) viewModel.startMeetingRecording(meetingTitle)
    }

    Column(modifier = Modifier.fillMaxSize()) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)
        ) {
            listOf("Focus & Habits", "Expenses & Shop", "Goals & Journal", "Meetings").forEachIndexed { idx, label ->
                FilterChip(
                    selected = section == idx,
                    onClick = { section = idx },
                    label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                    colors = FilterChipDefaults.filterChipColors(
                        containerColor = palette.surface,
                        selectedContainerColor = palette.accentPrimary,
                        selectedLabelColor = palette.voidBg
                    )
                )
            }
        }

        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            when (section) {
                0 -> {
                    item {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { viewModel.startPomodoro(25, "Deep Focus") },
                                colors = ButtonDefaults.buttonColors(containerColor = palette.accentPrimary, contentColor = palette.voidBg),
                                modifier = Modifier.weight(1f).height(48.dp)
                            ) {
                                Icon(Icons.Rounded.Timer, contentDescription = null)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Pomodoro 25m")
                            }
                            OutlinedButton(
                                onClick = { viewModel.triggerWeeklyReview() },
                                modifier = Modifier.weight(1f).height(48.dp)
                            ) { Text("Weekly Review", color = palette.accentPrimary) }
                        }
                    }
                    item {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = habitInput, onValueChange = { habitInput = it }, label = { Text("New Daily Habit") }, singleLine = true,
                                modifier = Modifier.weight(1f),
                                colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = palette.accentPrimary, unfocusedBorderColor = palette.border, focusedTextColor = palette.textPrimary, unfocusedTextColor = palette.textPrimary)
                            )
                            Button(
                                onClick = { if (habitInput.isNotBlank()) { viewModel.addHabit(habitInput); habitInput = "" } },
                                colors = ButtonDefaults.buttonColors(containerColor = palette.accentPrimary, contentColor = palette.voidBg),
                                modifier = Modifier.height(52.dp)
                            ) { Icon(Icons.Rounded.Add, contentDescription = "Add habit") }
                        }
                    }
                    items(habits, key = { it.id }) { h ->
                        Row(
                            modifier = Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).background(palette.surface).border(1.dp, palette.border, MaterialTheme.shapes.medium).padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(h.name, style = MaterialTheme.typography.titleSmall, color = palette.textPrimary)
                                Text("Streak: ${h.streak} days", style = MaterialTheme.typography.labelSmall, color = palette.accentPrimary)
                            }
                            OutlinedButton(
                                onClick = { viewModel.checkInHabit(h) },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) { Text("Check In", color = HudGreen) }
                            IconButton(
                                onClick = { viewModel.deleteHabit(h.id) },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) { Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete", tint = HudRed) }
                        }
                    }
                }

                1 -> {
                    val total = expenses.sumOf { it.amount }
                    item {
                        Text("EXPENSE TRACKER • Total: $${String.format(Locale.US, "%.2f", total)}", style = MaterialTheme.typography.labelMedium, color = palette.accentPrimary)
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = expenseAmt, onValueChange = { expenseAmt = it }, label = { Text("Amount") }, singleLine = true,
                                modifier = Modifier.weight(0.4f),
                                colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = palette.accentPrimary, unfocusedBorderColor = palette.border, focusedTextColor = palette.textPrimary, unfocusedTextColor = palette.textPrimary)
                            )
                            OutlinedTextField(
                                value = expenseDesc, onValueChange = { expenseDesc = it }, label = { Text("Description") }, singleLine = true,
                                modifier = Modifier.weight(0.6f),
                                colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = palette.accentPrimary, unfocusedBorderColor = palette.border, focusedTextColor = palette.textPrimary, unfocusedTextColor = palette.textPrimary)
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Button(
                            onClick = {
                                val amt = expenseAmt.toDoubleOrNull()
                                if (amt != null && amt > 0) {
                                    viewModel.addExpense(amt, "USD", "General", expenseDesc.ifBlank { "Expense" })
                                    expenseAmt = ""; expenseDesc = ""
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = palette.accentPrimary, contentColor = palette.voidBg),
                            modifier = Modifier.fillMaxWidth().height(48.dp)
                        ) { Text("Log Expense") }
                    }
                    items(expenses.take(10), key = { it.id }) { e ->
                        Row(
                            modifier = Modifier.fillMaxWidth().clip(MaterialTheme.shapes.small).background(palette.surface).padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("${e.description} (${e.category})", modifier = Modifier.weight(1f), color = palette.textPrimary)
                            Text("${e.amount} ${e.currency}", color = palette.accentPrimary)
                            IconButton(
                                onClick = { viewModel.deleteExpense(e.id) },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) { Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete", tint = HudRed) }
                        }
                    }
                    item {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text("SHOPPING LIST", style = MaterialTheme.typography.labelMedium, color = palette.accentPrimary)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(
                                value = shopInput, onValueChange = { shopInput = it }, label = { Text("Add item") }, singleLine = true,
                                modifier = Modifier.weight(1f),
                                colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = palette.accentPrimary, unfocusedBorderColor = palette.border, focusedTextColor = palette.textPrimary, unfocusedTextColor = palette.textPrimary)
                            )
                            Button(
                                onClick = { if (shopInput.isNotBlank()) { viewModel.addShoppingItem(shopInput, "1"); shopInput = "" } },
                                colors = ButtonDefaults.buttonColors(containerColor = palette.accentPrimary, contentColor = palette.voidBg),
                                modifier = Modifier.height(52.dp)
                            ) { Icon(Icons.Rounded.Add, contentDescription = "Add shopping item") }
                        }
                    }
                    items(shopping, key = { it.id }) { item ->
                        Row(
                            modifier = Modifier.fillMaxWidth().clip(MaterialTheme.shapes.small).background(palette.surface).padding(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = { viewModel.toggleShoppingItem(item) },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(if (item.isChecked) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked, contentDescription = "Toggle", tint = if (item.isChecked) HudGreen else palette.accentPrimary)
                            }
                            Text(item.name, modifier = Modifier.weight(1f), color = palette.textPrimary)
                            IconButton(
                                onClick = { viewModel.deleteShoppingItem(item.id) },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) { Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete", tint = HudRed) }
                        }
                    }
                }

                2 -> {
                    item {
                        Text("GOALS & STREAKS", style = MaterialTheme.typography.labelMedium, color = palette.accentPrimary)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(
                                value = goalInput, onValueChange = { goalInput = it }, label = { Text("New Goal") }, singleLine = true,
                                modifier = Modifier.weight(1f),
                                colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = palette.accentPrimary, unfocusedBorderColor = palette.border, focusedTextColor = palette.textPrimary, unfocusedTextColor = palette.textPrimary)
                            )
                            Button(
                                onClick = { if (goalInput.isNotBlank()) { viewModel.addGoal(goalInput, 30); goalInput = "" } },
                                colors = ButtonDefaults.buttonColors(containerColor = palette.accentPrimary, contentColor = palette.voidBg),
                                modifier = Modifier.height(52.dp)
                            ) { Icon(Icons.Rounded.Add, contentDescription = "Add goal") }
                        }
                    }
                    items(goals, key = { it.id }) { g ->
                        Row(
                            modifier = Modifier.fillMaxWidth().clip(MaterialTheme.shapes.small).background(palette.surface).padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(g.title, color = palette.textPrimary)
                                Text("${g.currentStreak}/${g.targetDays} days", style = MaterialTheme.typography.labelSmall, color = palette.accentPrimary)
                            }
                            OutlinedButton(
                                onClick = { viewModel.incrementGoal(g) },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) { Text("+1 Day", color = palette.accentPrimary) }
                            IconButton(
                                onClick = { viewModel.deleteGoal(g.id) },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) { Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete", tint = HudRed) }
                        }
                    }
                    item {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text("VOICE JOURNAL & DAILY SUMMARY", style = MaterialTheme.typography.labelMedium, color = palette.accentPrimary)
                        OutlinedTextField(
                            value = journalInput, onValueChange = { journalInput = it }, label = { Text("Write or dictate today's journal log") }, minLines = 2,
                            modifier = Modifier.fillMaxWidth(),
                            colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = palette.accentPrimary, unfocusedBorderColor = palette.border, focusedTextColor = palette.textPrimary, unfocusedTextColor = palette.textPrimary)
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { if (journalInput.isNotBlank()) { viewModel.addJournalEntry(journalInput); journalInput = "" } },
                                colors = ButtonDefaults.buttonColors(containerColor = palette.accentPrimary, contentColor = palette.voidBg),
                                modifier = Modifier.weight(1f).height(48.dp)
                            ) { Text("Save Entry") }
                            OutlinedButton(onClick = { viewModel.summarizeTodayJournal() }, modifier = Modifier.weight(1f).height(48.dp)) {
                                Text("AI Summary", color = palette.accentPrimary)
                            }
                        }
                    }
                    items(journal, key = { it.id }) { j ->
                        Column(modifier = Modifier.fillMaxWidth().clip(MaterialTheme.shapes.small).background(palette.surface).padding(12.dp)) {
                            Text(j.dateKey, style = MaterialTheme.typography.labelSmall, color = palette.accentPrimary)
                            Text(j.content, style = MaterialTheme.typography.bodySmall, color = palette.textPrimary)
                            if (j.aiSummary.isNotBlank()) {
                                Spacer(modifier = Modifier.height(4.dp))
                                Text("Summary: ${j.aiSummary}", style = MaterialTheme.typography.labelSmall, color = palette.accentTertiary)
                            }
                        }
                    }
                }

                else -> {
                    item {
                        Text("MEETING RECORDER & TRANSCRIBER", style = MaterialTheme.typography.labelMedium, color = palette.accentPrimary)
                        Spacer(modifier = Modifier.height(6.dp))
                        OutlinedTextField(
                            value = meetingTitle, onValueChange = { meetingTitle = it }, label = { Text("Meeting Title") }, singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = palette.accentPrimary, unfocusedBorderColor = palette.border, focusedTextColor = palette.textPrimary, unfocusedTextColor = palette.textPrimary)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Button(
                            onClick = {
                                if (isRecordingMeeting) {
                                    viewModel.stopAndSummarizeMeeting()
                                } else {
                                    val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                                    if (granted) viewModel.startMeetingRecording(meetingTitle)
                                    else micLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                }
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (isRecordingMeeting) HudRed else palette.accentPrimary,
                                contentColor = palette.voidBg
                            ),
                            modifier = Modifier.fillMaxWidth().height(48.dp)
                        ) {
                            Icon(if (isRecordingMeeting) Icons.Rounded.Stop else Icons.Rounded.Mic, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(if (isRecordingMeeting) "Stop & Transcribe with Gemini" else "Start Recording Meeting")
                        }
                    }
                    items(meetings, key = { it.id }) { m ->
                        Column(modifier = Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).background(palette.surface).border(1.dp, palette.border, MaterialTheme.shapes.medium).padding(12.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("${m.title} (${m.durationSeconds}s)", style = MaterialTheme.typography.titleSmall, color = palette.accentPrimary, modifier = Modifier.weight(1f))
                                IconButton(
                                    onClick = { viewModel.deleteMeetingRecording(m.id) },
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) { Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete", tint = HudRed) }
                            }
                            Text(m.summary.ifBlank { "Processing summary…" }, style = MaterialTheme.typography.bodySmall, color = palette.textPrimary)
                        }
                    }
                }
            }
        }
    }
}
