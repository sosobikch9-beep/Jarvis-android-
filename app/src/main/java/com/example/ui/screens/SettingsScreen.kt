package com.example.ui.screens

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.core.SecurityHelper
import com.example.data.prefs.GeminiPrebuiltVoice
import com.example.data.prefs.JarvisGeminiModel
import com.example.data.prefs.JarvisLanguage
import com.example.data.prefs.JarvisMode
import com.example.data.prefs.JarvisTtsEngine
import com.example.ui.JarvisViewModel
import com.example.ui.theme.HudGreen
import com.example.ui.theme.HudRed
import com.example.ui.theme.JarvisThemeVariant
import com.example.ui.theme.LocalJarvisPalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import java.util.UUID

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    viewModel: JarvisViewModel,
    modifier: Modifier = Modifier
) {
    val palette = LocalJarvisPalette.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val voices by viewModel.availableVoices.collectAsStateWithLifecycle()
    val statusHint by viewModel.statusHint.collectAsStateWithLifecycle()
    val errorBanner by viewModel.errorBanner.collectAsStateWithLifecycle()
    val appCheckStatus by viewModel.appCheckStatus.collectAsStateWithLifecycle()
    val customAppCheckToken by viewModel.customAppCheckToken.collectAsStateWithLifecycle()

    var showVoiceDropdown by remember { mutableStateOf(false) }
    var showClearDataConfirm by remember { mutableStateOf(false) }
    var localClipboardNotice by remember { mutableStateOf<String?>(null) }

    var elevenKey by remember(settings.elevenLabsApiKey) { mutableStateOf(settings.elevenLabsApiKey) }
    var elevenVoice by remember(settings.elevenLabsVoiceId) { mutableStateOf(settings.elevenLabsVoiceId) }
    var haUrl by remember(settings.haBaseUrl) { mutableStateOf(settings.haBaseUrl) }
    var haToken by remember(settings.haToken) { mutableStateOf(settings.haToken) }
    var hueIp by remember(settings.hueBridgeIp) { mutableStateOf(settings.hueBridgeIp) }
    var hueUser by remember(settings.hueUsername) { mutableStateOf(settings.hueUsername) }
    var oauthClientId by remember(settings.googleOAuthClientId) { mutableStateOf(settings.googleOAuthClientId) }
    var appCheckTokenInput by remember(customAppCheckToken) { mutableStateOf(customAppCheckToken) }
    var newPin by remember { mutableStateOf("") }

    val audioLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) viewModel.onWakePhraseToggled(true, true) {}
    }

    val multiPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { }

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) {
            scope.launch {
                val json = viewModel.exportBackupJson()
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { it.write(json.toByteArray(Charsets.UTF_8)) }
                }
            }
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
            modifier = Modifier.fillMaxWidth().widthIn(max = 680.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text("SYSTEM CALIBRATION", style = MaterialTheme.typography.headlineMedium, color = palette.accentPrimary)

            if (!errorBanner.isNullOrBlank()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.small)
                        .background(HudRed.copy(alpha = 0.14f))
                        .border(1.dp, HudRed.copy(alpha = 0.7f), MaterialTheme.shapes.small)
                        .padding(start = 12.dp, top = 8.dp, bottom = 8.dp, end = 4.dp)
                        .testTag("settings_error_banner"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = errorBanner.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textPrimary,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = { viewModel.dismissError() },
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("settings_dismiss_error")
                    ) {
                        Icon(Icons.Rounded.Close, contentDescription = "Dismiss error", tint = HudRed)
                    }
                }
            }

            val activeNotice = localClipboardNotice ?: statusHint
            if (!activeNotice.isNullOrBlank()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.small)
                        .background(HudGreen.copy(alpha = 0.14f))
                        .border(1.dp, HudGreen.copy(alpha = 0.65f), MaterialTheme.shapes.small)
                        .padding(start = 12.dp, top = 8.dp, bottom = 8.dp, end = 4.dp)
                        .testTag("settings_status_banner"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = activeNotice,
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textPrimary,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = {
                            localClipboardNotice = null
                            viewModel.dismissStatusHint()
                        },
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("settings_dismiss_status")
                    ) {
                        Icon(Icons.Rounded.Close, contentDescription = "Dismiss status", tint = HudGreen)
                    }
                }
            }

            // 1. Themes
            SettingsSectionCard(title = "HUD Visual Theme") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    JarvisThemeVariant.entries.forEach { variant ->
                        val selected = settings.themeVariant == variant
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(MaterialTheme.shapes.small)
                                .background(if (selected) palette.surfaceHighlight else palette.surfaceElevated)
                                .border(1.dp, if (selected) palette.accentPrimary else palette.border, MaterialTheme.shapes.small)
                                .clickable { viewModel.setTheme(variant) }
                                .padding(12.dp)
                                .testTag("theme_option_${variant.id}"),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(variant.displayName, style = MaterialTheme.typography.titleMedium, color = if (selected) palette.accentPrimary else palette.textPrimary)
                                Text(variant.subtitle, style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                            }
                        }
                    }
                }
            }

            // 2. Operating Protocol / Mode
            SettingsSectionCard(title = "Operating Protocol") {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    JarvisMode.entries.forEach { m ->
                        FilterChip(
                            selected = settings.mode == m,
                            onClick = { viewModel.setMode(m) },
                            label = { Text(m.label) },
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = palette.surfaceElevated,
                                selectedContainerColor = palette.accentPrimary,
                                selectedLabelColor = palette.voidBg,
                                labelColor = palette.textSecondary
                            )
                        )
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(settings.mode.directive, style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
            }

            // 3. Language
            SettingsSectionCard(title = "Language") {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    JarvisLanguage.entries.forEach { lang ->
                        FilterChip(
                            selected = settings.language == lang,
                            onClick = { viewModel.setLanguage(lang) },
                            label = { Text(lang.displayName) },
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = palette.surfaceElevated,
                                selectedContainerColor = palette.surfaceHighlight,
                                selectedLabelColor = palette.accentPrimary,
                                labelColor = palette.textSecondary
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = settings.language == lang,
                                borderColor = palette.border,
                                selectedBorderColor = palette.accentPrimary
                            ),
                            modifier = Modifier.testTag("lang_chip_${lang.code}")
                        )
                    }
                }
            }

            // 4. Voice Engine (Gemini TTS, ElevenLabs, System TTS)
            SettingsSectionCard(title = "Voice Synthesis Engine") {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    JarvisTtsEngine.entries.forEach { engine ->
                        FilterChip(
                            selected = settings.ttsEngine == engine,
                            onClick = { viewModel.setTtsEngine(engine) },
                            label = { Text(engine.label) },
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = palette.surfaceElevated,
                                selectedContainerColor = palette.accentPrimary,
                                selectedLabelColor = palette.voidBg
                            )
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                if (settings.ttsEngine == JarvisTtsEngine.GEMINI_TTS) {
                    Text("Gemini Prebuilt Voice", style = MaterialTheme.typography.labelSmall, color = palette.textSecondary)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        GeminiPrebuiltVoice.entries.forEach { gv ->
                            FilterChip(
                                selected = settings.geminiVoice == gv,
                                onClick = { viewModel.setGeminiVoice(gv) },
                                label = { Text(gv.label) },
                                colors = FilterChipDefaults.filterChipColors(
                                    containerColor = palette.surfaceElevated,
                                    selectedContainerColor = palette.surfaceHighlight,
                                    selectedLabelColor = palette.accentPrimary
                                )
                            )
                        }
                    }
                } else if (settings.ttsEngine == JarvisTtsEngine.ELEVEN_LABS) {
                    OutlinedTextField(
                        value = elevenKey, onValueChange = { elevenKey = it }, label = { Text("ElevenLabs API Key") },
                        singleLine = true, visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth(),
                        colors = fieldColors(palette)
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    OutlinedTextField(
                        value = elevenVoice, onValueChange = { elevenVoice = it }, label = { Text("ElevenLabs Voice ID") },
                        singleLine = true, modifier = Modifier.fillMaxWidth(), colors = fieldColors(palette)
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Button(
                        onClick = { viewModel.setElevenLabsConfig(elevenKey, elevenVoice) },
                        colors = ButtonDefaults.buttonColors(containerColor = palette.accentPrimary, contentColor = palette.voidBg),
                        modifier = Modifier.height(48.dp)
                    ) { Text("Save ElevenLabs Voice") }
                }

                Spacer(modifier = Modifier.height(8.dp))
                val selectedVoiceLabel = voices.firstOrNull { it.name == settings.voiceName }?.displayLabel
                    ?: "Fallback System Default (${settings.language.speechLocaleTag})"
                Box {
                    OutlinedButton(
                        onClick = { showVoiceDropdown = true },
                        modifier = Modifier.fillMaxWidth().testTag("voice_selector_button"),
                        border = androidx.compose.foundation.BorderStroke(1.dp, palette.border)
                    ) {
                        Icon(Icons.Rounded.RecordVoiceOver, contentDescription = null, tint = palette.accentPrimary)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(selectedVoiceLabel, color = palette.textPrimary, modifier = Modifier.weight(1f))
                    }
                    DropdownMenu(
                        expanded = showVoiceDropdown,
                        onDismissRequest = { showVoiceDropdown = false },
                        modifier = Modifier.background(palette.surfaceElevated)
                    ) {
                        DropdownMenuItem(text = { Text("System Default", color = palette.textPrimary) }, onClick = { viewModel.setVoiceName(""); showVoiceDropdown = false })
                        voices.forEach { option ->
                            DropdownMenuItem(text = { Text(option.displayLabel, color = palette.textPrimary) }, onClick = { viewModel.setVoiceName(option.name); showVoiceDropdown = false })
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Speech Rate", style = MaterialTheme.typography.bodyMedium, color = palette.textSecondary)
                    Text(String.format(Locale.US, "%.2fx", settings.speechRate), style = MaterialTheme.typography.labelLarge, color = palette.accentPrimary)
                }
                Slider(
                    value = settings.speechRate, onValueChange = { viewModel.setSpeechRate(it) }, valueRange = 0.6f..1.8f,
                    colors = SliderDefaults.colors(thumbColor = palette.accentPrimary, activeTrackColor = palette.accentPrimary, inactiveTrackColor = palette.border)
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Speech Pitch", style = MaterialTheme.typography.bodyMedium, color = palette.textSecondary)
                    Text(String.format(Locale.US, "%.2f", settings.speechPitch), style = MaterialTheme.typography.labelLarge, color = palette.accentPrimary)
                }
                Slider(
                    value = settings.speechPitch, onValueChange = { viewModel.setSpeechPitch(it) }, valueRange = 0.7f..1.4f,
                    colors = SliderDefaults.colors(thumbColor = palette.accentPrimary, activeTrackColor = palette.accentPrimary, inactiveTrackColor = palette.border)
                )

                TextButton(
                    onClick = {
                        val sample = when (settings.language) {
                            JarvisLanguage.ARABIC -> "جميع الأنظمة تعمل بكفاءة يا سيدي."
                            JarvisLanguage.FRENCH -> "Tous les systèmes sont opérationnels, Monsieur."
                            JarvisLanguage.SPANISH -> "Todos los sistemas están operativos, Señor."
                            else -> "Systems nominal, Sir. All protocols are standing by."
                        }
                        viewModel.voiceEngine.speak(sample, forceSpeak = true)
                    },
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) { Text("Test Voice Output", color = palette.accentPrimary) }
            }

            // 5. Feature & Telemetry Toggles
            SettingsSectionCard(title = "OS Protocols & Modules") {
                SettingToggleRow("Continuous Conversation", "Listen automatically after speaking", settings.continuousConversation) { viewModel.setContinuousConversation(it) }
                SettingToggleRow("Wake Phrase (\"Hey Jarvis\")", "Passive listening while app is open", settings.wakePhraseEnabled) { enabled ->
                    val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                    viewModel.onWakePhraseToggled(enabled, granted) { audioLauncher.launch(Manifest.permission.RECORD_AUDIO) }
                }
                SettingToggleRow("HUD Sound Effects", "Boot, listen, and confirm chimes", settings.soundEffectsEnabled) { viewModel.setSoundEffectsEnabled(it) }
                SettingToggleRow("Tactile Haptics", "Vibration cues on interaction", settings.hapticsEnabled) { viewModel.setHapticsEnabled(it) }
                SettingToggleRow("Proactive Battery Alert", "Warn Sir when battery drops <= 15%", settings.batteryWarningsEnabled) { viewModel.setBatteryWarningsEnabled(it) }
                SettingToggleRow("Smart Home Module", "Home Assistant, Hue & Webhooks", settings.smartHomeEnabled) { viewModel.setSmartHomeEnabled(it) }
                SettingToggleRow("Workspace Module", "Gmail & Google Calendar integration", settings.workspaceEnabled) { viewModel.setWorkspaceEnabled(it) }
            }

            // 6. Smart Home & Google OAuth Credentials
            SettingsSectionCard(title = "Integrations (Home Assistant • Hue • OAuth)") {
                OutlinedTextField(value = haUrl, onValueChange = { haUrl = it }, label = { Text("Home Assistant Base URL (http://...)") }, singleLine = true, modifier = Modifier.fillMaxWidth(), colors = fieldColors(palette))
                Spacer(modifier = Modifier.height(6.dp))
                OutlinedTextField(value = haToken, onValueChange = { haToken = it }, label = { Text("Home Assistant Long-Lived Token") }, singleLine = true, visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth(), colors = fieldColors(palette))
                Spacer(modifier = Modifier.height(6.dp))
                Button(
                    onClick = { viewModel.setHomeAssistantConfig(haUrl, haToken) },
                    colors = ButtonDefaults.buttonColors(containerColor = palette.accentPrimary, contentColor = palette.voidBg),
                    modifier = Modifier.height(48.dp)
                ) {
                    Text("Save Home Assistant")
                }

                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(value = hueIp, onValueChange = { hueIp = it }, label = { Text("Philips Hue Bridge IP") }, singleLine = true, modifier = Modifier.fillMaxWidth(), colors = fieldColors(palette))
                Spacer(modifier = Modifier.height(6.dp))
                OutlinedTextField(value = hueUser, onValueChange = { hueUser = it }, label = { Text("Philips Hue API Username") }, singleLine = true, modifier = Modifier.fillMaxWidth(), colors = fieldColors(palette))
                Spacer(modifier = Modifier.height(6.dp))
                Button(
                    onClick = { viewModel.setHueConfig(hueIp, hueUser) },
                    colors = ButtonDefaults.buttonColors(containerColor = palette.accentPrimary, contentColor = palette.voidBg),
                    modifier = Modifier.height(48.dp)
                ) {
                    Text("Save Philips Hue")
                }

                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(value = oauthClientId, onValueChange = { oauthClientId = it }, label = { Text("Google OAuth Client ID (Android/Installed)") }, singleLine = true, modifier = Modifier.fillMaxWidth(), colors = fieldColors(palette))
                Spacer(modifier = Modifier.height(6.dp))
                Button(
                    onClick = { viewModel.setOAuthClientId(oauthClientId) },
                    colors = ButtonDefaults.buttonColors(containerColor = palette.accentPrimary, contentColor = palette.voidBg),
                    modifier = Modifier.height(48.dp)
                ) {
                    Text("Save OAuth Client ID")
                }
            }

            // 7. Security & Privacy
            SettingsSectionCard(title = "Security & Confirmation") {
                SettingToggleRow("Voice Confirmation for Sensitive Actions", "Confirm before external emails, events, or smart home triggers", settings.voiceConfirmSensitive) {
                    viewModel.setVoiceConfirmSensitive(it)
                }
                val activity = context as? FragmentActivity
                val bioAvailable = activity != null && SecurityHelper.canUseBiometric(activity)
                if (bioAvailable) {
                    SettingToggleRow("Biometric Lock on Launch", "Require fingerprint/face unlock", settings.biometricEnabled) {
                        viewModel.setBiometricEnabled(it)
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = newPin,
                        onValueChange = { if (it.length <= 8 && it.all { ch -> ch.isDigit() }) newPin = it },
                        label = { Text(if (settings.pinHash.isBlank()) "Set Launch PIN (4–8 digits)" else "New PIN (PIN active)") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        modifier = Modifier.weight(1f),
                        colors = fieldColors(palette)
                    )
                    Button(
                        onClick = { viewModel.savePin(newPin); newPin = "" },
                        enabled = newPin.length >= 4,
                        colors = ButtonDefaults.buttonColors(containerColor = palette.accentPrimary, contentColor = palette.voidBg),
                        modifier = Modifier.height(48.dp)
                    ) { Text("Set") }
                }
                if (newPin.isNotEmpty() && newPin.length < 4) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text("Enter at least 4 digits to configure PIN.", style = MaterialTheme.typography.labelSmall, color = HudRed)
                }
                if (settings.pinHash.isNotBlank()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = { viewModel.savePin(""); newPin = "" },
                        modifier = Modifier.height(48.dp)
                    ) { Text("Remove Existing PIN", color = HudRed) }
                }
            }

            // 8. Permissions & Gemini Model
            SettingsSectionCard(title = "Permissions & Core Model") {
                val micOk = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                val camOk = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
                val locOk = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
                Text(
                    "Mic: ${if (micOk) "Granted" else "Denied"} • Camera: ${if (camOk) "Granted" else "Denied"} • Location: ${if (locOk) "Granted" else "Denied"}",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (micOk && camOk) HudGreen else palette.textSecondary
                )
                Spacer(modifier = Modifier.height(6.dp))
                OutlinedButton(
                    onClick = {
                        multiPermLauncher.launch(
                            arrayOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.CAMERA, Manifest.permission.ACCESS_COARSE_LOCATION)
                        )
                    },
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) { Text("Request Mic, Camera & Location", color = palette.accentPrimary) }

                Spacer(modifier = Modifier.height(10.dp))
                JarvisGeminiModel.entries.forEach { model ->
                    val selected = settings.model == model
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 3.dp)
                            .clip(MaterialTheme.shapes.small)
                            .background(if (selected) palette.surfaceHighlight else palette.surfaceElevated)
                            .border(1.dp, if (selected) palette.accentPrimary else palette.border, MaterialTheme.shapes.small)
                            .clickable { viewModel.setModel(model) }
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(model.displayName, style = MaterialTheme.typography.titleSmall, color = if (selected) palette.accentPrimary else palette.textPrimary)
                            Text(model.description, style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                        }
                    }
                }
            }

            // 9. App Check Attestation
            SettingsSectionCard(title = "App Check Attestation") {
                Text(
                    text = appCheckStatus,
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.accentPrimary
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Leave blank for normal Release builds. Only needed if sideloading outside Google Play shows a 403 App Check error (add this token in Firebase Console -> App Check -> Apps -> JARVIS -> Manage debug tokens).",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textSecondary
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = appCheckTokenInput,
                    onValueChange = { appCheckTokenInput = it },
                    label = { Text("Optional Firebase Console Debug Token (UUID)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("appcheck_token_input"),
                    colors = fieldColors(palette)
                )
                Spacer(modifier = Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            appCheckTokenInput = UUID.randomUUID().toString()
                            localClipboardNotice = "Generated new App Check UUID. Copy it and register it in Firebase Console -> App Check -> Manage debug tokens, then tap Apply Token."
                        },
                        modifier = Modifier.height(48.dp).testTag("generate_appcheck_uuid_button")
                    ) { Text("Generate UUID", color = palette.accentPrimary) }

                    OutlinedButton(
                        onClick = {
                            val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            cb?.setPrimaryClip(ClipData.newPlainText("App Check Debug Token", appCheckTokenInput.trim()))
                            localClipboardNotice = "Debug token copied to clipboard."
                        },
                        enabled = appCheckTokenInput.isNotBlank(),
                        modifier = Modifier.height(48.dp).testTag("copy_appcheck_token_button")
                    ) { Text("Copy", color = palette.accentPrimary) }

                    Button(
                        onClick = {
                            localClipboardNotice = null
                            viewModel.saveCustomAppCheckToken(appCheckTokenInput)
                        },
                        enabled = appCheckTokenInput.isNotBlank(),
                        colors = ButtonDefaults.buttonColors(containerColor = palette.accentPrimary, contentColor = palette.voidBg),
                        modifier = Modifier.height(48.dp).testTag("apply_appcheck_token_button")
                    ) { Text("Apply Token") }

                    if (customAppCheckToken.isNotBlank() || appCheckTokenInput.isNotBlank()) {
                        OutlinedButton(
                            onClick = {
                                appCheckTokenInput = ""
                                localClipboardNotice = null
                                viewModel.saveCustomAppCheckToken("")
                            },
                            modifier = Modifier.height(48.dp).testTag("reset_appcheck_button")
                        ) { Text("Use reCAPTCHA", color = HudRed) }
                    }
                }
            }

            // 10. Backup Export & Clear Data
            SettingsSectionCard(title = "Data Backup & Reset") {
                OutlinedButton(
                    onClick = { exportLauncher.launch("jarvis_full_backup.json") },
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) {
                    Icon(Icons.Rounded.Download, contentDescription = null, tint = palette.accentPrimary)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Export All Data as JSON", color = palette.accentPrimary)
                }
                Spacer(modifier = Modifier.height(10.dp))
                Button(
                    onClick = { showClearDataConfirm = true },
                    colors = ButtonDefaults.buttonColors(containerColor = HudRed.copy(alpha = 0.16f), contentColor = HudRed),
                    border = androidx.compose.foundation.BorderStroke(1.dp, HudRed.copy(alpha = 0.6f)),
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("clear_all_data_button")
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
            containerColor = palette.surfaceElevated,
            title = { Text(stringResource(R.string.clear_data_title), color = HudRed) },
            text = { Text(stringResource(R.string.clear_data_message), color = palette.textPrimary) },
            confirmButton = {
                Button(
                    onClick = { viewModel.clearAllData(); showClearDataConfirm = false },
                    colors = ButtonDefaults.buttonColors(containerColor = HudRed, contentColor = palette.voidBg)
                ) { Text("Purge Data") }
            },
            dismissButton = { TextButton(onClick = { showClearDataConfirm = false }) { Text("Cancel", color = palette.textSecondary) } }
        )
    }
}

@Composable
private fun fieldColors(palette: com.example.ui.theme.JarvisHudPalette) = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = palette.accentPrimary,
    unfocusedBorderColor = palette.border,
    focusedTextColor = palette.textPrimary,
    unfocusedTextColor = palette.textPrimary
)

@Composable
private fun SettingToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val palette = LocalJarvisPalette.current
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = palette.textPrimary)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(checkedThumbColor = palette.voidBg, checkedTrackColor = palette.accentPrimary)
        )
    }
}

@Composable
private fun SettingsSectionCard(
    title: String,
    content: @Composable () -> Unit
) {
    val palette = LocalJarvisPalette.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .background(palette.surface)
            .border(1.dp, palette.border, MaterialTheme.shapes.medium)
            .padding(14.dp)
    ) {
        Text(title.uppercase(), style = MaterialTheme.typography.labelMedium, color = palette.accentPrimary, modifier = Modifier.padding(bottom = 10.dp))
        content()
    }
}
