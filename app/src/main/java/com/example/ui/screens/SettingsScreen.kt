package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.prefs.JarvisGeminiModel
import com.example.data.prefs.JarvisLanguage
import com.example.ui.JarvisViewModel
import com.example.ui.theme.HudBorder
import com.example.ui.theme.HudCyan
import com.example.ui.theme.HudRed
import com.example.ui.theme.HudSurface
import com.example.ui.theme.HudSurfaceElevated
import com.example.ui.theme.HudSurfaceHighlight
import com.example.ui.theme.HudTextMuted
import com.example.ui.theme.HudTextPrimary
import com.example.ui.theme.HudTextSecondary
import com.example.ui.theme.HudVoid
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    viewModel: JarvisViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val voices by viewModel.availableVoices.collectAsStateWithLifecycle()

    var showVoiceDropdown by remember { mutableStateOf(false) }
    var showClearDataConfirm by remember { mutableStateOf(false) }

    val audioPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            viewModel.onWakePhraseToggled(
                enabled = true,
                hasAudioPermission = true,
                requestAudioPermission = {}
            )
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 680.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text("SYSTEM CALIBRATION", style = MaterialTheme.typography.headlineMedium, color = HudCyan)

            // 1. Language
            SettingsSectionCard(title = "Language") {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    JarvisLanguage.entries.forEach { lang ->
                        FilterChip(
                            selected = settings.language == lang,
                            onClick = { viewModel.setLanguage(lang) },
                            label = { Text(lang.displayName) },
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = HudSurfaceElevated,
                                selectedContainerColor = HudSurfaceHighlight,
                                selectedLabelColor = HudCyan,
                                labelColor = HudTextSecondary
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = settings.language == lang,
                                borderColor = HudBorder,
                                selectedBorderColor = HudCyan
                            ),
                            modifier = Modifier.testTag("lang_chip_${lang.code}")
                        )
                    }
                }
            }

            // 2. Voice & Speech Rate
            SettingsSectionCard(title = "Voice Synthesis") {
                val selectedVoiceLabel = voices.firstOrNull { it.name == settings.voiceName }?.displayLabel
                    ?: "System Default (${settings.language.speechLocaleTag})"

                Box {
                    OutlinedButton(
                        onClick = { showVoiceDropdown = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("voice_selector_button"),
                        border = androidx.compose.foundation.BorderStroke(1.dp, HudBorder)
                    ) {
                        Icon(Icons.Rounded.RecordVoiceOver, contentDescription = null, tint = HudCyan)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(selectedVoiceLabel, color = HudTextPrimary, modifier = Modifier.weight(1f))
                    }

                    DropdownMenu(
                        expanded = showVoiceDropdown,
                        onDismissRequest = { showVoiceDropdown = false },
                        modifier = Modifier.background(HudSurfaceElevated)
                    ) {
                        DropdownMenuItem(
                            text = { Text("System Default", color = HudTextPrimary) },
                            onClick = {
                                viewModel.setVoiceName("")
                                showVoiceDropdown = false
                            }
                        )
                        voices.forEach { option ->
                            DropdownMenuItem(
                                text = { Text(option.displayLabel, color = HudTextPrimary) },
                                onClick = {
                                    viewModel.setVoiceName(option.name)
                                    showVoiceDropdown = false
                                }
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Speech Rate", style = MaterialTheme.typography.bodyMedium, color = HudTextSecondary)
                    Text(
                        String.format(Locale.US, "%.2fx", settings.speechRate),
                        style = MaterialTheme.typography.labelLarge,
                        color = HudCyan
                    )
                }

                Slider(
                    value = settings.speechRate,
                    onValueChange = { viewModel.setSpeechRate(it) },
                    valueRange = 0.6f..1.8f,
                    colors = SliderDefaults.colors(
                        thumbColor = HudCyan,
                        activeTrackColor = HudCyan,
                        inactiveTrackColor = HudBorder
                    ),
                    modifier = Modifier.testTag("speech_rate_slider")
                )

                TextButton(
                    onClick = {
                        val sample = when (settings.language) {
                            JarvisLanguage.ENGLISH -> "Systems nominal, Sir. All protocols are standing by."
                            JarvisLanguage.ARABIC -> "جميع الأنظمة تعمل بكفاءة يا سيدي."
                            JarvisLanguage.FRENCH -> "Tous les systèmes sont opérationnels, Monsieur."
                        }
                        viewModel.voiceEngine.speak(sample)
                    }
                ) {
                    Text("Test Voice Output", color = HudCyan)
                }
            }

            // 3. Voice Interaction Toggles
            SettingsSectionCard(title = "Voice Protocols") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Continuous Conversation", style = MaterialTheme.typography.bodyLarge, color = HudTextPrimary)
                        Text(
                            "Automatically listen again after JARVIS finishes speaking",
                            style = MaterialTheme.typography.bodySmall,
                            color = HudTextSecondary
                        )
                    }
                    Switch(
                        checked = settings.continuousConversation,
                        onCheckedChange = { viewModel.setContinuousConversation(it) },
                        colors = SwitchDefaults.colors(checkedThumbColor = HudVoid, checkedTrackColor = HudCyan)
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Wake Phrase (\"Hey Jarvis\")", style = MaterialTheme.typography.bodyLarge, color = HudTextPrimary)
                        Text(
                            "Listen passively while the app is open",
                            style = MaterialTheme.typography.bodySmall,
                            color = HudTextSecondary
                        )
                    }
                    Switch(
                        checked = settings.wakePhraseEnabled,
                        onCheckedChange = { enabled ->
                            val granted = ContextCompat.checkSelfPermission(
                                context,
                                Manifest.permission.RECORD_AUDIO
                            ) == PackageManager.PERMISSION_GRANTED
                            viewModel.onWakePhraseToggled(
                                enabled = enabled,
                                hasAudioPermission = granted,
                                requestAudioPermission = {
                                    audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                }
                            )
                        },
                        colors = SwitchDefaults.colors(checkedThumbColor = HudVoid, checkedTrackColor = HudCyan)
                    )
                }
            }

            // 4. Gemini Model Selection
            SettingsSectionCard(title = "Gemini Core Model") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    JarvisGeminiModel.entries.forEach { model ->
                        val selected = settings.model == model
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(MaterialTheme.shapes.small)
                                .background(if (selected) HudSurfaceHighlight else HudSurfaceElevated)
                                .border(
                                    width = 1.dp,
                                    color = if (selected) HudCyan else HudBorder,
                                    shape = MaterialTheme.shapes.small
                                )
                                .clickable { viewModel.setModel(model) }
                                .padding(12.dp)
                                .testTag("model_option_${model.modelId}"),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = model.displayName,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = if (selected) HudCyan else HudTextPrimary
                                )
                                Text(
                                    text = model.description,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = HudTextSecondary
                                )
                                Text(
                                    text = model.modelId,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = HudTextMuted
                                )
                            }
                        }
                    }
                }
            }

            // 5. Clear Local Data
            SettingsSectionCard(title = "Local Storage") {
                Button(
                    onClick = { showClearDataConfirm = true },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = HudRed.copy(alpha = 0.16f),
                        contentColor = HudRed
                    ),
                    border = androidx.compose.foundation.BorderStroke(1.dp, HudRed.copy(alpha = 0.6f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("clear_all_data_button")
                ) {
                    Icon(Icons.Rounded.DeleteForever, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Clear All Local Data")
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }

    if (showClearDataConfirm) {
        AlertDialog(
            onDismissRequest = { showClearDataConfirm = false },
            containerColor = HudSurfaceElevated,
            title = { Text(stringResource(R.string.clear_data_title), color = HudRed) },
            text = {
                Text(
                    stringResource(R.string.clear_data_message),
                    color = HudTextPrimary
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.clearAllData()
                        showClearDataConfirm = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = HudRed, contentColor = HudVoid)
                ) {
                    Text("Purge Data")
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearDataConfirm = false }) {
                    Text("Cancel", color = HudTextSecondary)
                }
            }
        )
    }
}

@Composable
private fun SettingsSectionCard(
    title: String,
    content: @Composable () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .background(HudSurface)
            .border(1.dp, HudBorder, MaterialTheme.shapes.medium)
            .padding(14.dp)
    ) {
        Text(
            text = title.uppercase(),
            style = MaterialTheme.typography.labelMedium,
            color = HudCyan,
            modifier = Modifier.padding(bottom = 10.dp)
        )
        content()
    }
}
