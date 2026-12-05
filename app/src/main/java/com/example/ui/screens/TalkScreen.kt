package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.BatteryStd
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Hearing
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.R
import com.example.data.local.ChatMessageEntity
import com.example.data.local.TimerAlarmEntity
import com.example.data.prefs.JarvisMode
import com.example.ui.JarvisViewModel
import com.example.ui.OrbState
import com.example.ui.components.JarvisOrb
import com.example.ui.theme.HudAmber
import com.example.ui.theme.HudGreen
import com.example.ui.theme.HudRed
import com.example.ui.theme.LocalJarvisPalette
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TalkScreen(
    viewModel: JarvisViewModel,
    modifier: Modifier = Modifier
) {
    val palette = LocalJarvisPalette.current
    val context = LocalContext.current
    val orbState by viewModel.orbState.collectAsStateWithLifecycle()
    val rmsLevel by viewModel.rmsLevel.collectAsStateWithLifecycle()
    val isWakeActive by viewModel.isWakeActive.collectAsStateWithLifecycle()
    val partialTranscript by viewModel.partialTranscript.collectAsStateWithLifecycle()
    val streamingReply by viewModel.streamingReply.collectAsStateWithLifecycle()
    val toolStatus by viewModel.toolStatus.collectAsStateWithLifecycle()
    val messages by viewModel.chatMessages.collectAsStateWithLifecycle()
    val activeTimers by viewModel.activeTimers.collectAsStateWithLifecycle()
    val nowMillis by viewModel.nowMillis.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val telemetry by viewModel.telemetry.collectAsStateWithLifecycle()
    val hudWeather by viewModel.hudWeather.collectAsStateWithLifecycle()
    val scheduledCalls by viewModel.scheduledCalls.collectAsStateWithLifecycle()
    val tasks by viewModel.tasks.collectAsStateWithLifecycle()
    val errorBanner by viewModel.errorBanner.collectAsStateWithLifecycle()
    val triggeredAlert by viewModel.triggeredAlert.collectAsStateWithLifecycle()
    val statusHint by viewModel.statusHint.collectAsStateWithLifecycle()

    var inputText by rememberSaveable { mutableStateOf("") }
    var showVisionSheet by remember { mutableStateOf(false) }
    var showModeSheet by remember { mutableStateOf(false) }
    var visionPrompt by remember { mutableStateOf("What am I looking at, Jarvis?") }
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }
    var pendingLiveCameraRequest by remember { mutableStateOf(false) }

    val listState = rememberLazyListState()

    val audioPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted -> viewModel.onAudioPermissionResult(granted) }

    val takePictureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val uri = pendingCameraUri
        if (success && uri != null) {
            showVisionSheet = false
            viewModel.submitVisionImage(uri, visionPrompt.ifBlank { "What am I looking at, Jarvis?" })
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            if (pendingLiveCameraRequest) {
                pendingLiveCameraRequest = false
                showVisionSheet = false
                viewModel.openLiveCamera()
            } else {
                val uri = viewModel.createCameraCaptureUri()
                pendingCameraUri = uri
                takePictureLauncher.launch(uri)
            }
        } else {
            pendingLiveCameraRequest = false
            showVisionSheet = false
            viewModel.onCameraPermissionDenied()
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            showVisionSheet = false
            viewModel.submitVisionImage(uri, visionPrompt.ifBlank { "What am I looking at, Jarvis?" })
        }
    }

    val documentPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            showVisionSheet = false
            viewModel.submitDocument(uri, visionPrompt.ifBlank { "Summarize and answer questions on this file, Sir." })
        }
    }

    LaunchedEffect(messages.size, streamingReply) {
        val total = messages.size + if (streamingReply.isNotEmpty()) 1 else 0
        if (total > 0) listState.animateScrollToItem(total - 1)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // 1. Top Command Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 720.dp)
                .padding(top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                modifier = Modifier
                    .clip(MaterialTheme.shapes.small)
                    .clickable { showModeSheet = true }
                    .padding(end = 8.dp, top = 2.dp, bottom = 2.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(palette.accentPrimary)
                    )
                    Text("J.A.R.V.I.S", style = MaterialTheme.typography.titleLarge, color = palette.textPrimary)
                }
                Text(
                    text = "${settings.mode.label.uppercase()} • ${settings.model.displayName.uppercase()}",
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.accentPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FilterChip(
                    selected = settings.continuousConversation,
                    onClick = { viewModel.setContinuousConversation(!settings.continuousConversation) },
                    label = { Text(stringResource(R.string.continuous_mode), style = MaterialTheme.typography.labelSmall) },
                    leadingIcon = { Icon(Icons.Rounded.GraphicEq, contentDescription = null, modifier = Modifier.size(15.dp)) },
                    colors = FilterChipDefaults.filterChipColors(
                        containerColor = palette.surface.copy(alpha = 0.85f),
                        selectedContainerColor = palette.accentPrimary.copy(alpha = 0.18f),
                        selectedLabelColor = palette.accentPrimary,
                        selectedLeadingIconColor = palette.accentPrimary,
                        labelColor = palette.textSecondary
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = settings.continuousConversation,
                        borderColor = palette.border,
                        selectedBorderColor = palette.accentPrimary
                    ),
                    modifier = Modifier.testTag("continuous_toggle_chip")
                )

                FilterChip(
                    selected = settings.wakePhraseEnabled,
                    onClick = {
                        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                        viewModel.onWakePhraseToggled(!settings.wakePhraseEnabled, granted) {
                            audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        }
                    },
                    label = { Text(stringResource(R.string.wake_phrase_mode), style = MaterialTheme.typography.labelSmall) },
                    leadingIcon = { Icon(Icons.Rounded.Hearing, contentDescription = null, modifier = Modifier.size(15.dp)) },
                    colors = FilterChipDefaults.filterChipColors(
                        containerColor = palette.surface.copy(alpha = 0.85f),
                        selectedContainerColor = palette.accentTertiary.copy(alpha = 0.18f),
                        selectedLabelColor = palette.accentTertiary,
                        selectedLeadingIconColor = palette.accentTertiary,
                        labelColor = palette.textSecondary
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = settings.wakePhraseEnabled,
                        borderColor = palette.border,
                        selectedBorderColor = palette.accentTertiary
                    ),
                    modifier = Modifier.testTag("wake_phrase_toggle_chip")
                )

                if (messages.isNotEmpty()) {
                    IconButton(
                        onClick = { viewModel.clearChatHistory() },
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(Icons.Rounded.DeleteSweep, contentDescription = "Clear chat", tint = palette.textSecondary)
                    }
                }
            }
        }

        // 2. Unified Holographic Telemetry & Tactical Deck
        val openTaskCount = tasks.count { !it.isCompleted }
        val activeCallsCount = scheduledCalls.count { it.isEnabled }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 720.dp)
                .clip(MaterialTheme.shapes.medium)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            palette.surfaceElevated.copy(alpha = 0.90f),
                            palette.surface.copy(alpha = 0.86f)
                        )
                    )
                )
                .border(1.dp, palette.border, MaterialTheme.shapes.medium)
                .padding(horizontal = 12.dp, vertical = 9.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${telemetry.formattedTime}  |  ${telemetry.formattedDate}",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = palette.accentPrimary
                )
                hudWeather?.let { w ->
                    TelemetryBadge(
                        icon = Icons.Rounded.WbSunny,
                        text = "${w.temperatureCelsius.toInt()}°C",
                        tint = HudAmber
                    )
                }
                TelemetryBadge(
                    icon = if (telemetry.isCharging) Icons.Rounded.BatteryChargingFull else Icons.Rounded.BatteryStd,
                    text = "${telemetry.batteryPercent}%",
                    tint = if (telemetry.batteryPercent <= 15) HudRed else HudGreen
                )
                TelemetryBadge(
                    icon = Icons.Rounded.Wifi,
                    text = telemetry.networkType,
                    tint = palette.accentPrimary
                )
                Text(
                    text = "$activeCallsCount Calls • $openTaskCount Tasks",
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.textSecondary
                )
            }

            HorizontalDivider(color = palette.border.copy(alpha = 0.55f), thickness = 1.dp)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                HudActionTile(
                    label = "Briefing",
                    icon = Icons.Rounded.AutoAwesome,
                    tag = "hud_briefing_chip",
                    modifier = Modifier.weight(1f)
                ) { viewModel.runBriefingNow() }

                HudActionTile(
                    label = "Call",
                    icon = Icons.Rounded.Call,
                    tag = "hud_call_jarvis_chip",
                    modifier = Modifier.weight(1f)
                ) {
                    val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                    viewModel.startCallJarvisMode(granted) { audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO) }
                }

                HudActionTile(
                    label = "Vision",
                    icon = Icons.Rounded.Videocam,
                    tag = "hud_live_cam_chip",
                    modifier = Modifier.weight(1f)
                ) {
                    val hasCam = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
                    if (hasCam) viewModel.openLiveCamera() else {
                        pendingLiveCameraRequest = true
                        cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                    }
                }

                HudActionTile(
                    label = settings.mode.label,
                    icon = Icons.Rounded.Tune,
                    tag = "hud_mode_chip",
                    modifier = Modifier.weight(1f)
                ) { showModeSheet = true }
            }
        }

        // 3. Alerts & Timers
        AnimatedVisibility(visible = triggeredAlert != null) {
            triggeredAlert?.let { alert ->
                Surface(
                    color = HudAmber.copy(alpha = 0.16f),
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 720.dp)
                        .padding(top = 6.dp)
                        .border(1.dp, HudAmber, MaterialTheme.shapes.medium)
                ) {
                    Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Alarm, contentDescription = null, tint = HudAmber)
                        Spacer(modifier = Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(alert.title, style = MaterialTheme.typography.titleSmall, color = HudAmber)
                            Text(alert.message, style = MaterialTheme.typography.bodySmall, color = palette.textPrimary)
                        }
                        IconButton(onClick = { viewModel.dismissAlert() }, modifier = Modifier.minimumInteractiveComponentSize()) {
                            Icon(Icons.Rounded.Close, contentDescription = "Dismiss", tint = HudAmber)
                        }
                    }
                }
            }
        }

        AnimatedVisibility(visible = errorBanner != null) {
            errorBanner?.let { err ->
                Surface(
                    color = HudRed.copy(alpha = 0.14f),
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 720.dp)
                        .padding(top = 6.dp)
                        .border(1.dp, HudRed.copy(alpha = 0.65f), MaterialTheme.shapes.medium)
                ) {
                    Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = HudRed)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(err, style = MaterialTheme.typography.bodySmall, color = palette.textPrimary, modifier = Modifier.weight(1f))
                        IconButton(onClick = { viewModel.dismissError() }, modifier = Modifier.minimumInteractiveComponentSize()) {
                            Icon(Icons.Rounded.Close, contentDescription = "Dismiss", tint = HudRed)
                        }
                    }
                }
            }
        }

        if (activeTimers.isNotEmpty()) {
            ActiveTimersBar(timers = activeTimers, nowMillis = nowMillis, onCancel = { viewModel.cancelTimer(it) })
        }

        // 4. Centerpiece Arc-Reactor Orb
        JarvisOrb(
            state = orbState,
            rmsLevel = rmsLevel,
            isWakeActive = isWakeActive,
            maxDiameter = if (messages.isEmpty()) 182.dp else 142.dp,
            onClick = {
                val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                viewModel.onOrbTapped(granted) { audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO) }
            },
            modifier = Modifier.padding(top = 4.dp, bottom = 2.dp)
        )

        val liveCaption = when {
            partialTranscript.isNotBlank() -> "\"$partialTranscript\""
            !toolStatus.isNullOrBlank() -> toolStatus!!
            !statusHint.isNullOrBlank() -> statusHint!!
            else -> null
        }
        AnimatedVisibility(visible = liveCaption != null) {
            Box(
                modifier = Modifier
                    .padding(vertical = 3.dp)
                    .clip(RoundedCornerShape(50))
                    .background(palette.accentPrimary.copy(alpha = 0.12f))
                    .border(1.dp, palette.accentPrimary.copy(alpha = 0.35f), RoundedCornerShape(50))
                    .padding(horizontal = 12.dp, vertical = 4.dp)
            ) {
                Text(
                    text = liveCaption.orEmpty(),
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.accentPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        // 5. Chat Stream / Briefing Deck
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .widthIn(max = 720.dp)
        ) {
            if (messages.isEmpty() && streamingReply.isEmpty()) {
                EmptyChatBriefing(onQuickPrompt = { viewModel.submitMessage(it) })
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(messages, key = { it.id }) { msg -> ChatBubble(message = msg) }
                    if (streamingReply.isNotEmpty()) {
                        item(key = "streaming_jarvis") {
                            ChatBubble(ChatMessageEntity(id = -1L, role = "jarvis", text = streamingReply), isStreaming = true)
                        }
                    }
                }
            }
        }

        // 6. Elevated Glassmorphic Composer Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 720.dp)
                .padding(top = 4.dp, bottom = 8.dp)
                .clip(RoundedCornerShape(28.dp))
                .background(palette.surfaceElevated.copy(alpha = 0.94f))
                .border(1.dp, palette.border, RoundedCornerShape(28.dp))
                .padding(horizontal = 6.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            IconButton(
                onClick = { showVisionSheet = true },
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clip(CircleShape)
                    .background(palette.surfaceHighlight)
                    .testTag("vision_camera_button")
            ) {
                Icon(Icons.Rounded.CameraAlt, contentDescription = "Vision and document scan", tint = palette.accentPrimary)
            }

            OutlinedTextField(
                value = inputText,
                onValueChange = { inputText = it },
                placeholder = { Text(stringResource(R.string.input_placeholder), color = palette.textMuted, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                singleLine = true,
                shape = RoundedCornerShape(22.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = Color.Transparent,
                    unfocusedContainerColor = Color.Transparent,
                    focusedBorderColor = Color.Transparent,
                    unfocusedBorderColor = Color.Transparent,
                    focusedTextColor = palette.textPrimary,
                    unfocusedTextColor = palette.textPrimary,
                    cursorColor = palette.accentPrimary
                ),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(
                    onSend = {
                        if (inputText.isNotBlank()) {
                            viewModel.submitMessage(inputText)
                            inputText = ""
                        }
                    }
                ),
                modifier = Modifier.weight(1f).testTag("chat_text_input")
            )

            IconButton(
                onClick = {
                    if (inputText.isNotBlank()) {
                        viewModel.submitMessage(inputText)
                        inputText = ""
                    } else {
                        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                        viewModel.onOrbTapped(granted) { audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO) }
                    }
                },
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clip(CircleShape)
                    .background(palette.accentPrimary)
                    .testTag("send_message_button")
            ) {
                Icon(
                    imageVector = if (inputText.isNotBlank()) Icons.AutoMirrored.Rounded.Send else Icons.Rounded.Mic,
                    contentDescription = if (inputText.isNotBlank()) "Send" else "Speak",
                    tint = palette.voidBg
                )
            }
        }
    }

    if (showVisionSheet) {
        ModalBottomSheet(
            onDismissRequest = { showVisionSheet = false },
            containerColor = palette.surfaceElevated,
            contentColor = palette.textPrimary
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("OPTICS & DOCUMENT SCANNER", style = MaterialTheme.typography.titleLarge, color = palette.accentPrimary)
                OutlinedTextField(
                    value = visionPrompt,
                    onValueChange = { visionPrompt = it },
                    label = { Text("Instruction for JARVIS") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = palette.accentPrimary,
                        unfocusedBorderColor = palette.border,
                        focusedTextColor = palette.textPrimary,
                        unfocusedTextColor = palette.textPrimary
                    )
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = {
                            val hasCam = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
                            if (hasCam) {
                                val uri = viewModel.createCameraCaptureUri()
                                pendingCameraUri = uri
                                takePictureLauncher.launch(uri)
                            } else {
                                pendingLiveCameraRequest = false
                                cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = palette.accentPrimary, contentColor = palette.voidBg),
                        modifier = Modifier.weight(1f).height(48.dp).testTag("vision_take_photo_button")
                    ) {
                        Icon(Icons.Rounded.CameraAlt, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Photo")
                    }
                    Button(
                        onClick = {
                            photoPickerLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = palette.surfaceHighlight, contentColor = palette.accentPrimary),
                        modifier = Modifier.weight(1f).height(48.dp).testTag("vision_pick_photo_button")
                    ) {
                        Icon(Icons.Rounded.PhotoLibrary, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Gallery")
                    }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = {
                            documentPickerLauncher.launch(arrayOf("application/pdf", "text/*", "image/*"))
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = palette.surfaceHighlight, contentColor = palette.accentPrimary),
                        modifier = Modifier.weight(1f).height(48.dp).testTag("vision_pick_document_button")
                    ) {
                        Icon(Icons.Rounded.AttachFile, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("PDF / File")
                    }
                    Button(
                        onClick = {
                            val hasCam = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
                            if (hasCam) {
                                showVisionSheet = false
                                viewModel.openLiveCamera()
                            } else {
                                pendingLiveCameraRequest = true
                                cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = palette.surfaceHighlight, contentColor = palette.accentPrimary),
                        modifier = Modifier.weight(1f).height(48.dp).testTag("vision_live_cam_button")
                    ) {
                        Icon(Icons.Rounded.Videocam, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Live Cam")
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
            }
        }
    }

    if (showModeSheet) {
        ModalBottomSheet(
            onDismissRequest = { showModeSheet = false },
            containerColor = palette.surfaceElevated,
            contentColor = palette.textPrimary
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("OPERATING PROTOCOLS", style = MaterialTheme.typography.titleLarge, color = palette.accentPrimary)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    JarvisMode.entries.forEach { mode ->
                        FilterChip(
                            selected = settings.mode == mode,
                            onClick = {
                                viewModel.setMode(mode)
                                showModeSheet = false
                            },
                            label = { Text(mode.label) },
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = palette.surface,
                                selectedContainerColor = palette.accentPrimary,
                                selectedLabelColor = palette.voidBg,
                                labelColor = palette.textPrimary
                            )
                        )
                    }
                }
                Text(settings.mode.directive, style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun TelemetryBadge(
    icon: ImageVector,
    text: String,
    tint: Color
) {
    val palette = LocalJarvisPalette.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(palette.surface.copy(alpha = 0.85f))
            .padding(horizontal = 6.dp, vertical = 2.dp)
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(13.dp))
        Spacer(modifier = Modifier.width(4.dp))
        Text(text, style = MaterialTheme.typography.labelSmall, color = palette.textPrimary)
    }
}

@Composable
private fun HudActionTile(
    label: String,
    icon: ImageVector,
    tag: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val palette = LocalJarvisPalette.current
    Row(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(MaterialTheme.shapes.small)
            .background(palette.surfaceHighlight.copy(alpha = 0.72f))
            .border(1.dp, palette.accentPrimary.copy(alpha = 0.28f), MaterialTheme.shapes.small)
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 7.dp)
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Icon(icon, contentDescription = null, tint = palette.accentPrimary, modifier = Modifier.size(15.dp))
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            color = palette.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun ActiveTimersBar(
    timers: List<TimerAlarmEntity>,
    nowMillis: Long,
    onCancel: (Long) -> Unit
) {
    val palette = LocalJarvisPalette.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 720.dp)
            .padding(vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        timers.forEach { timer ->
            val remainingSec = ((timer.triggerAtMillis - nowMillis) / 1000L).coerceAtLeast(0L)
            val display = if (timer.type == "ALARM") {
                SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(timer.triggerAtMillis))
            } else {
                val h = remainingSec / 3600
                val m = (remainingSec % 3600) / 60
                val s = remainingSec % 60
                if (h > 0) String.format(Locale.US, "%02d:%02d:%02d", h, m, s)
                else String.format(Locale.US, "%02d:%02d", m, s)
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(MaterialTheme.shapes.small)
                    .background(palette.surfaceElevated)
                    .border(1.dp, palette.accentPrimary.copy(alpha = 0.45f), MaterialTheme.shapes.small)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(if (timer.type == "ALARM") Icons.Rounded.Alarm else Icons.Rounded.Timer, contentDescription = null, tint = palette.accentPrimary, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("${timer.label} (${timer.type})", style = MaterialTheme.typography.bodySmall, color = palette.textPrimary, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(display, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold), color = palette.accentPrimary)
                IconButton(onClick = { onCancel(timer.id) }, modifier = Modifier.minimumInteractiveComponentSize()) {
                    Icon(Icons.Rounded.Close, contentDescription = "Cancel", tint = palette.textMuted, modifier = Modifier.size(16.dp))
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EmptyChatBriefing(onQuickPrompt: (String) -> Unit) {
    val palette = LocalJarvisPalette.current
    val suggestions = listOf(
        "Call me in 5 minutes",
        "Give me my morning briefing",
        "Play focus playlist on Spotify",
        "Let's play 20 questions"
    )
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(MaterialTheme.shapes.large)
                .background(palette.surface.copy(alpha = 0.72f))
                .border(1.dp, palette.border.copy(alpha = 0.85f), MaterialTheme.shapes.large)
                .padding(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Rounded.Bolt, contentDescription = null, tint = palette.accentPrimary, modifier = Modifier.size(18.dp))
                Text("At your service, Sir.", style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                suggestions.forEach { prompt ->
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(palette.surfaceElevated)
                            .border(1.dp, palette.accentPrimary.copy(alpha = 0.35f), RoundedCornerShape(50))
                            .clickable { onQuickPrompt(prompt) }
                            .padding(horizontal = 13.dp, vertical = 8.dp)
                    ) {
                        Text(prompt, style = MaterialTheme.typography.bodySmall, color = palette.accentPrimary)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChatBubble(message: ChatMessageEntity, isStreaming: Boolean = false) {
    val palette = LocalJarvisPalette.current
    val isUser = message.role == "user"
    val badges = message.toolBadges.split(",").map { it.trim() }.filter { it.isNotEmpty() }
    val shape = RoundedCornerShape(
        topStart = 18.dp,
        topEnd = 18.dp,
        bottomStart = if (isUser) 18.dp else 4.dp,
        bottomEnd = if (isUser) 4.dp else 18.dp
    )

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 320.dp)
                .clip(shape)
                .background(
                    if (isUser) {
                        Brush.linearGradient(listOf(palette.surfaceHighlight, palette.surfaceElevated))
                    } else {
                        Brush.linearGradient(listOf(palette.surfaceElevated.copy(alpha = 0.92f), palette.surface.copy(alpha = 0.96f)))
                    }
                )
                .border(
                    1.dp,
                    if (isUser) palette.accentPrimary.copy(alpha = 0.42f) else palette.border,
                    shape
                )
                .padding(horizontal = 14.dp, vertical = 11.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.padding(bottom = 4.dp)
            ) {
                if (!isUser) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(palette.accentPrimary)
                    )
                }
                Text(
                    text = when {
                        isUser -> "SIR"
                        isStreaming -> "J.A.R.V.I.S • STREAMING"
                        else -> "J.A.R.V.I.S"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isUser) palette.textSecondary else palette.accentPrimary
                )
            }
            if (!message.imageUri.isNullOrBlank()) {
                AsyncImage(
                    model = message.imageUri,
                    contentDescription = "Photo sent to Jarvis",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(142.dp)
                        .padding(bottom = 8.dp)
                        .clip(MaterialTheme.shapes.small)
                )
            }
            Text(message.text, style = MaterialTheme.typography.bodyMedium, color = palette.textPrimary)
            if (badges.isNotEmpty()) {
                Spacer(modifier = Modifier.height(7.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    badges.forEach { badge ->
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(palette.accentPrimary.copy(alpha = 0.14f))
                                .border(0.75.dp, palette.accentPrimary.copy(alpha = 0.42f), RoundedCornerShape(6.dp))
                                .padding(horizontal = 7.dp, vertical = 2.dp)
                        ) {
                            Text(badge, style = MaterialTheme.typography.labelSmall, color = palette.accentPrimary)
                        }
                    }
                }
            }
        }
    }
}
