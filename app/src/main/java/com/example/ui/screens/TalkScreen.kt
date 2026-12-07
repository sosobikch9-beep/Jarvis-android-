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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Hearing
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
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
import com.example.ui.components.AiToolItem
import com.example.ui.components.AiToolsGridCard
import com.example.ui.components.CompactStatusDeck
import com.example.ui.components.ConnectedDevicesCard
import com.example.ui.components.CosmicGlassCard
import com.example.ui.components.CosmicInsightsCard
import com.example.ui.components.CosmicWeatherCard
import com.example.ui.components.GreetingWaveformCard
import com.example.ui.components.JarvisOrb
import com.example.ui.components.SmartShortcutsCard
import com.example.ui.components.TodayScheduleCard
import com.example.ui.theme.HudAmber
import com.example.ui.theme.HudRed
import com.example.ui.theme.LocalJarvisPalette
import java.text.SimpleDateFormat
import java.util.Calendar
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
    val smartDevices by viewModel.smartDevices.collectAsStateWithLifecycle()
    val errorBanner by viewModel.errorBanner.collectAsStateWithLifecycle()
    val triggeredAlert by viewModel.triggeredAlert.collectAsStateWithLifecycle()
    val statusHint by viewModel.statusHint.collectAsStateWithLifecycle()
    val hasApiKey by viewModel.hasApiKey.collectAsStateWithLifecycle()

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

    val openCallMode: () -> Unit = {
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        viewModel.startCallJarvisMode(granted) { audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO) }
    }

    val openVisionLive: () -> Unit = {
        val hasCam = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        if (hasCam) viewModel.openLiveCamera() else {
            pendingLiveCameraRequest = true
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    val aiToolItems = remember(settings.mode) {
        listOf(
            AiToolItem("Briefing", Icons.Rounded.AutoAwesome, "hud_briefing_chip") { viewModel.runBriefingNow() },
            AiToolItem("Call AI", Icons.Rounded.Call, "hud_call_jarvis_chip") { openCallMode() },
            AiToolItem("Vision", Icons.Rounded.Videocam, "hud_live_cam_chip") { openVisionLive() },
            AiToolItem("Scan Doc", Icons.Rounded.Description, "hud_scan_doc_chip") { showVisionSheet = true },
            AiToolItem("Weekly", Icons.Rounded.Insights, "hud_weekly_chip") { viewModel.triggerWeeklyReview() },
            AiToolItem(settings.mode.label, Icons.Rounded.Tune, "hud_mode_chip") { showModeSheet = true }
        )
    }

    val greetingLine = remember(nowMillis) {
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        when (hour) {
            in 5..11 -> "Good morning, Sir"
            in 12..16 -> "Good afternoon, Sir"
            else -> "Good evening, Sir"
        }
    }

    val openTaskCount = tasks.count { !it.isCompleted }
    val activeCallsCount = scheduledCalls.count { it.isEnabled }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp)
    ) {
        val isExpandedDesktop = maxWidth >= 840.dp

        if (isExpandedDesktop) {
            // 3-Column Holographic Command Center (mirrors cosmic desktop/tablet layout)
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Left Bento Column
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    GreetingWaveformCard(greeting = greetingLine)
                    AiToolsGridCard(
                        tools = aiToolItems,
                        onExploreAll = { showVisionSheet = true }
                    )
                    SmartShortcutsCard(onQuickPrompt = { viewModel.submitMessage(it) })
                    ConnectedDevicesCard(telemetry = telemetry, devices = smartDevices)
                }

                // Center AI Core + Chat Stream + Orb + Composer
                Column(
                    modifier = Modifier
                        .weight(1.38f)
                        .fillMaxHeight(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    TopCommandHeader(
                        greeting = "AI ASSISTANT",
                        subtitle = "${settings.mode.label.uppercase()} · ${settings.model.displayName.uppercase()}",
                        continuous = settings.continuousConversation,
                        wakeEnabled = settings.wakePhraseEnabled,
                        hasMessages = messages.isNotEmpty(),
                        onModeClick = { showModeSheet = true },
                        onToggleContinuous = { viewModel.setContinuousConversation(!settings.continuousConversation) },
                        onToggleWake = {
                            val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                            viewModel.onWakePhraseToggled(!settings.wakePhraseEnabled, granted) {
                                audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            }
                        },
                        onClearChat = { viewModel.clearChatHistory() }
                    )

                    AlertAndTimerBanners(
                        triggeredAlert = triggeredAlert,
                        errorBanner = errorBanner,
                        activeTimers = activeTimers,
                        nowMillis = nowMillis,
                        onDismissAlert = { viewModel.dismissAlert() },
                        onDismissError = { viewModel.dismissError() },
                        onCancelTimer = { viewModel.cancelTimer(it) }
                    )

                    if (!hasApiKey) {
                        MissingApiKeyBanner(onClick = { viewModel.openApiKeyPrompt() })
                    }

                    if (messages.isEmpty() && streamingReply.isEmpty()) {
                        AiGreetingSpeechCard(
                            greeting = "$greetingLine. How can I help you today?",
                            modifier = Modifier.padding(vertical = 8.dp)
                        )
                        Spacer(modifier = Modifier.weight(1f))
                    } else {
                        ChatMessageList(
                            messages = messages,
                            streamingReply = streamingReply,
                            listState = listState,
                            onQuickFollowUp = { viewModel.submitMessage(it) },
                            modifier = Modifier.weight(1f)
                        )
                    }

                    LiveCaptionPill(
                        caption = when {
                            partialTranscript.isNotBlank() -> "\"$partialTranscript\""
                            !toolStatus.isNullOrBlank() -> toolStatus
                            !statusHint.isNullOrBlank() -> statusHint
                            else -> null
                        }
                    )

                    JarvisOrb(
                        state = orbState,
                        rmsLevel = rmsLevel,
                        isWakeActive = isWakeActive,
                        maxDiameter = 128.dp,
                        onClick = {
                            val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                            viewModel.onOrbTapped(granted) { audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO) }
                        },
                        modifier = Modifier.padding(vertical = 4.dp)
                    )

                    CosmicComposerBar(
                        inputText = inputText,
                        onInputChange = { inputText = it },
                        onVisionClick = { showVisionSheet = true },
                        onSendOrMic = {
                            if (inputText.isNotBlank()) {
                                viewModel.submitMessage(inputText)
                                inputText = ""
                            } else {
                                val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                                viewModel.onOrbTapped(granted) { audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO) }
                            }
                        }
                    )
                }

                // Right Telemetry Bento Column
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CosmicWeatherCard(
                        weather = hudWeather,
                        telemetry = telemetry,
                        compact = false,
                        onClick = { viewModel.refreshHudWeather() }
                    )
                    CosmicInsightsCard(
                        telemetry = telemetry,
                        openTasksCount = openTaskCount,
                        activeCallsCount = activeCallsCount,
                        compact = false,
                        onClick = { viewModel.runBriefingNow() }
                    )
                    TodayScheduleCard(calls = scheduledCalls, tasks = tasks)
                }
            }
        } else {
            // Compact Phone Layout — Cosmic Bento Dashboard when idle, sleek focused Chat when active
            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                TopCommandHeader(
                    greeting = "J.A.R.V.I.S",
                    subtitle = "${settings.mode.label.uppercase()} · ${settings.model.displayName.uppercase()}",
                    continuous = settings.continuousConversation,
                    wakeEnabled = settings.wakePhraseEnabled,
                    hasMessages = messages.isNotEmpty(),
                    onModeClick = { showModeSheet = true },
                    onToggleContinuous = { viewModel.setContinuousConversation(!settings.continuousConversation) },
                    onToggleWake = {
                        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                        viewModel.onWakePhraseToggled(!settings.wakePhraseEnabled, granted) {
                            audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        }
                    },
                    onClearChat = { viewModel.clearChatHistory() }
                )

                AlertAndTimerBanners(
                    triggeredAlert = triggeredAlert,
                    errorBanner = errorBanner,
                    activeTimers = activeTimers,
                    nowMillis = nowMillis,
                    onDismissAlert = { viewModel.dismissAlert() },
                    onDismissError = { viewModel.dismissError() },
                    onCancelTimer = { viewModel.cancelTimer(it) }
                )

                if (!hasApiKey) {
                    MissingApiKeyBanner(onClick = { viewModel.openApiKeyPrompt() })
                }

                if (messages.isEmpty() && streamingReply.isEmpty()) {
                    // Scrollable Cosmic Bento Dashboard
                    LazyColumn(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .widthIn(max = 680.dp),
                        contentPadding = PaddingValues(top = 4.dp, bottom = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        item(key = "ai_greeting") {
                            AiGreetingSpeechCard(
                                greeting = "$greetingLine. How can I help you today?"
                            )
                        }
                        item(key = "bento_top_row") {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                CosmicWeatherCard(
                                    weather = hudWeather,
                                    telemetry = telemetry,
                                    compact = true,
                                    onClick = { viewModel.refreshHudWeather() },
                                    modifier = Modifier.weight(1f)
                                )
                                CosmicInsightsCard(
                                    telemetry = telemetry,
                                    openTasksCount = openTaskCount,
                                    activeCallsCount = activeCallsCount,
                                    compact = true,
                                    onClick = { viewModel.runBriefingNow() },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                        item(key = "ai_tools") {
                            AiToolsGridCard(
                                tools = aiToolItems,
                                onExploreAll = { showVisionSheet = true }
                            )
                        }
                        item(key = "smart_shortcuts") {
                            SmartShortcutsCard(onQuickPrompt = { viewModel.submitMessage(it) })
                        }
                        item(key = "schedule_and_devices") {
                            TodayScheduleCard(calls = scheduledCalls, tasks = tasks)
                        }
                    }
                } else {
                    CompactStatusDeck(
                        telemetry = telemetry,
                        weather = hudWeather,
                        modeLabel = settings.mode.label,
                        onBriefing = { viewModel.runBriefingNow() },
                        onCall = openCallMode,
                        onVision = openVisionLive,
                        onMode = { showModeSheet = true },
                        modifier = Modifier
                            .widthIn(max = 680.dp)
                            .padding(bottom = 4.dp)
                    )

                    ChatMessageList(
                        messages = messages,
                        streamingReply = streamingReply,
                        listState = listState,
                        onQuickFollowUp = { viewModel.submitMessage(it) },
                        modifier = Modifier
                            .weight(1f)
                            .widthIn(max = 680.dp)
                    )
                }

                LiveCaptionPill(
                    caption = when {
                        partialTranscript.isNotBlank() -> "\"$partialTranscript\""
                        !toolStatus.isNullOrBlank() -> toolStatus
                        !statusHint.isNullOrBlank() -> statusHint
                        else -> null
                    }
                )

                JarvisOrb(
                    state = orbState,
                    rmsLevel = rmsLevel,
                    isWakeActive = isWakeActive,
                    maxDiameter = if (messages.isEmpty()) 114.dp else 106.dp,
                    onClick = {
                        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                        viewModel.onOrbTapped(granted) { audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO) }
                    },
                    modifier = Modifier.padding(top = 2.dp, bottom = 4.dp)
                )

                CosmicComposerBar(
                    inputText = inputText,
                    onInputChange = { inputText = it },
                    onVisionClick = { showVisionSheet = true },
                    onSendOrMic = {
                        if (inputText.isNotBlank()) {
                            viewModel.submitMessage(inputText)
                            inputText = ""
                        } else {
                            val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                            viewModel.onOrbTapped(granted) { audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO) }
                        }
                    },
                    modifier = Modifier
                        .widthIn(max = 680.dp)
                        .padding(bottom = 4.dp)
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
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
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
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("vision_take_photo_button")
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
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("vision_pick_photo_button")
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
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("vision_pick_document_button")
                    ) {
                        Icon(Icons.Rounded.AttachFile, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("PDF / File")
                    }
                    Button(
                        onClick = { openVisionLive() },
                        colors = ButtonDefaults.buttonColors(containerColor = palette.surfaceHighlight, contentColor = palette.accentPrimary),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("vision_live_cam_button")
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
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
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
private fun MissingApiKeyBanner(onClick: () -> Unit) {
    val palette = LocalJarvisPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 680.dp)
            .padding(vertical = 4.dp)
            .clip(MaterialTheme.shapes.small)
            .background(HudAmber.copy(alpha = 0.14f))
            .border(1.dp, HudAmber.copy(alpha = 0.7f), MaterialTheme.shapes.small)
            .clickable(onClick = onClick)
            .minimumInteractiveComponentSize()
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .testTag("talk_missing_key_banner"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(Icons.Rounded.Key, contentDescription = null, tint = HudAmber, modifier = Modifier.size(20.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "Gemini API Key Needed, Sir",
                style = MaterialTheme.typography.labelLarge,
                color = HudAmber
            )
            Text(
                text = "Tap here to paste your key (or open Settings > API Key).",
                style = MaterialTheme.typography.bodySmall,
                color = palette.textPrimary
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TopCommandHeader(
    greeting: String,
    subtitle: String,
    continuous: Boolean,
    wakeEnabled: Boolean,
    hasMessages: Boolean,
    onModeClick: () -> Unit,
    onToggleContinuous: () -> Unit,
    onToggleWake: () -> Unit,
    onClearChat: () -> Unit
) {
    val palette = LocalJarvisPalette.current
    FlowRow(
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 720.dp)
            .padding(top = 4.dp, bottom = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Column(
            modifier = Modifier
                .clip(RoundedCornerShape(12.dp))
                .clickable(onClick = onModeClick)
                .padding(end = 8.dp, top = 2.dp, bottom = 2.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.linearGradient(listOf(palette.accentPrimary, palette.accentTertiary))
                        )
                )
                Text(greeting, style = MaterialTheme.typography.titleLarge, color = palette.textPrimary)
            }
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = palette.accentPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        FlowRow(
            verticalArrangement = Arrangement.spacedBy(4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            FilterChip(
                selected = continuous,
                onClick = onToggleContinuous,
                label = { Text(stringResource(R.string.continuous_mode), style = MaterialTheme.typography.labelSmall, maxLines = 1) },
                leadingIcon = { Icon(Icons.Rounded.GraphicEq, contentDescription = null, modifier = Modifier.size(15.dp)) },
                colors = FilterChipDefaults.filterChipColors(
                    containerColor = palette.surface.copy(alpha = 0.85f),
                    selectedContainerColor = palette.accentPrimary.copy(alpha = 0.20f),
                    selectedLabelColor = palette.accentPrimary,
                    selectedLeadingIconColor = palette.accentPrimary,
                    labelColor = palette.textSecondary
                ),
                border = FilterChipDefaults.filterChipBorder(
                    enabled = true,
                    selected = continuous,
                    borderColor = palette.border,
                    selectedBorderColor = palette.accentPrimary
                ),
                modifier = Modifier.testTag("continuous_toggle_chip")
            )

            FilterChip(
                selected = wakeEnabled,
                onClick = onToggleWake,
                label = { Text(stringResource(R.string.wake_phrase_mode), style = MaterialTheme.typography.labelSmall, maxLines = 1) },
                leadingIcon = { Icon(Icons.Rounded.Hearing, contentDescription = null, modifier = Modifier.size(15.dp)) },
                colors = FilterChipDefaults.filterChipColors(
                    containerColor = palette.surface.copy(alpha = 0.85f),
                    selectedContainerColor = palette.accentTertiary.copy(alpha = 0.20f),
                    selectedLabelColor = palette.accentTertiary,
                    selectedLeadingIconColor = palette.accentTertiary,
                    labelColor = palette.textSecondary
                ),
                border = FilterChipDefaults.filterChipBorder(
                    enabled = true,
                    selected = wakeEnabled,
                    borderColor = palette.border,
                    selectedBorderColor = palette.accentTertiary
                ),
                modifier = Modifier.testTag("wake_phrase_toggle_chip")
            )

            if (hasMessages) {
                IconButton(
                    onClick = onClearChat,
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(Icons.Rounded.DeleteSweep, contentDescription = "Clear chat", tint = palette.textSecondary)
                }
            }
        }
    }
}

@Composable
private fun AiGreetingSpeechCard(
    greeting: String,
    modifier: Modifier = Modifier
) {
    val palette = LocalJarvisPalette.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        AiAvatarBadge()
        CosmicGlassCard(
            modifier = Modifier.weight(1f),
            contentPadding = 12
        ) {
            Text(
                text = greeting,
                style = MaterialTheme.typography.bodyMedium,
                color = palette.textPrimary
            )
        }
    }
}

@Composable
private fun AiAvatarBadge() {
    val palette = LocalJarvisPalette.current
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(30.dp)
            .clip(CircleShape)
            .background(
                Brush.linearGradient(
                    colors = listOf(palette.surfaceHighlight, palette.surfaceElevated)
                )
            )
            .border(
                1.2.dp,
                Brush.linearGradient(colors = listOf(palette.accentPrimary, palette.accentTertiary)),
                CircleShape
            )
    ) {
        Text(
            text = "AI",
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
            color = palette.accentPrimary
        )
    }
}

@Composable
private fun ChatMessageList(
    messages: List<ChatMessageEntity>,
    streamingReply: String,
    listState: androidx.compose.foundation.lazy.LazyListState,
    onQuickFollowUp: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        state = listState,
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        itemsIndexed(messages, key = { _, msg -> msg.id }) { index, msg ->
            val isLatestJarvis = index == messages.lastIndex && msg.role != "user" && streamingReply.isEmpty()
            ChatBubble(
                message = msg,
                isStreaming = false,
                showFollowUps = isLatestJarvis,
                onQuickFollowUp = onQuickFollowUp
            )
        }
        if (streamingReply.isNotEmpty()) {
            item(key = "streaming_jarvis") {
                ChatBubble(
                    message = ChatMessageEntity(id = -1L, role = "jarvis", text = streamingReply),
                    isStreaming = true,
                    showFollowUps = false,
                    onQuickFollowUp = onQuickFollowUp
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChatBubble(
    message: ChatMessageEntity,
    isStreaming: Boolean,
    showFollowUps: Boolean,
    onQuickFollowUp: (String) -> Unit
) {
    val palette = LocalJarvisPalette.current
    val isUser = message.role == "user"
    val badges = message.toolBadges.split(",").map { it.trim() }.filter { it.isNotEmpty() }
    val shape = RoundedCornerShape(
        topStart = 18.dp,
        topEnd = 18.dp,
        bottomStart = if (isUser) 18.dp else 6.dp,
        bottomEnd = if (isUser) 6.dp else 18.dp
    )

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (isUser) Alignment.End else Alignment.Start
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start,
            verticalAlignment = Alignment.Top
        ) {
            if (!isUser) {
                AiAvatarBadge()
                Spacer(modifier = Modifier.width(8.dp))
            }

            Column(
                modifier = Modifier
                    .widthIn(max = 310.dp)
                    .clip(shape)
                    .background(
                        if (isUser) {
                            Brush.linearGradient(
                                listOf(
                                    palette.surfaceHighlight.copy(alpha = 0.94f),
                                    palette.accentSecondary.copy(alpha = 0.34f)
                                )
                            )
                        } else {
                            Brush.linearGradient(
                                listOf(
                                    palette.surfaceElevated.copy(alpha = 0.90f),
                                    palette.surface.copy(alpha = 0.94f)
                                )
                            )
                        }
                    )
                    .border(
                        1.dp,
                        if (isUser) palette.accentSecondary.copy(alpha = 0.50f) else palette.border,
                        shape
                    )
                    .padding(horizontal = 13.dp, vertical = 10.dp)
            ) {
                if (isStreaming) {
                    Text(
                        text = "J.A.R.V.I.S · STREAMING",
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.accentPrimary,
                        modifier = Modifier.padding(bottom = 3.dp)
                    )
                }
                if (!message.imageUri.isNullOrBlank()) {
                    AsyncImage(
                        model = message.imageUri,
                        contentDescription = "Photo sent to Jarvis",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(136.dp)
                            .padding(bottom = 8.dp)
                            .clip(RoundedCornerShape(12.dp))
                    )
                }
                Text(message.text, style = MaterialTheme.typography.bodyMedium, color = palette.textPrimary)
                if (badges.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(7.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        badges.forEach { badge ->
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(palette.accentPrimary.copy(alpha = 0.14f))
                                    .border(0.8.dp, palette.accentPrimary.copy(alpha = 0.42f), RoundedCornerShape(8.dp))
                                    .padding(horizontal = 7.dp, vertical = 2.dp)
                            ) {
                                Text(badge, style = MaterialTheme.typography.labelSmall, color = palette.accentPrimary)
                            }
                        }
                    }
                }
            }
        }

        if (showFollowUps) {
            Spacer(modifier = Modifier.height(6.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.padding(start = 38.dp)
            ) {
                listOf("Thanks!", "What's next?", "Explain this").forEach { prompt ->
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(50))
                            .background(palette.surface.copy(alpha = 0.88f))
                            .border(1.dp, palette.border, RoundedCornerShape(50))
                            .clickable { onQuickFollowUp(prompt) }
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Text(prompt, style = MaterialTheme.typography.labelSmall, color = palette.textSecondary)
                    }
                }
            }
        }
    }
}

@Composable
private fun LiveCaptionPill(caption: String?) {
    val palette = LocalJarvisPalette.current
    AnimatedVisibility(visible = caption != null) {
        Box(
            modifier = Modifier
                .padding(vertical = 2.dp)
                .clip(RoundedCornerShape(50))
                .background(palette.accentPrimary.copy(alpha = 0.14f))
                .border(1.dp, palette.accentPrimary.copy(alpha = 0.35f), RoundedCornerShape(50))
                .padding(horizontal = 12.dp, vertical = 4.dp)
        ) {
            Text(
                text = caption.orEmpty(),
                style = MaterialTheme.typography.labelMedium,
                color = palette.accentPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun CosmicComposerBar(
    inputText: String,
    onInputChange: (String) -> Unit,
    onVisionClick: () -> Unit,
    onSendOrMic: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalJarvisPalette.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .background(palette.surfaceElevated.copy(alpha = 0.94f))
            .border(1.dp, palette.border, RoundedCornerShape(28.dp))
            .padding(horizontal = 6.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        IconButton(
            onClick = onVisionClick,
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
            onValueChange = onInputChange,
            placeholder = {
                Text(
                    stringResource(R.string.input_placeholder),
                    color = palette.textMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            },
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
            keyboardActions = KeyboardActions(onSend = { if (inputText.isNotBlank()) onSendOrMic() }),
            modifier = Modifier
                .weight(1f)
                .testTag("chat_text_input")
        )

        IconButton(
            onClick = onSendOrMic,
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .clip(CircleShape)
                .background(
                    Brush.linearGradient(listOf(palette.accentPrimary, palette.accentSecondary))
                )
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

@Composable
private fun AlertAndTimerBanners(
    triggeredAlert: com.example.ui.TriggeredAlert?,
    errorBanner: String?,
    activeTimers: List<TimerAlarmEntity>,
    nowMillis: Long,
    onDismissAlert: () -> Unit,
    onDismissError: () -> Unit,
    onCancelTimer: (Long) -> Unit
) {
    val palette = LocalJarvisPalette.current
    AnimatedVisibility(visible = triggeredAlert != null) {
        triggeredAlert?.let { alert ->
            Surface(
                color = HudAmber.copy(alpha = 0.16f),
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 720.dp)
                    .padding(top = 4.dp)
                    .border(1.dp, HudAmber, MaterialTheme.shapes.medium)
            ) {
                Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Alarm, contentDescription = null, tint = HudAmber)
                    Spacer(modifier = Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(alert.title, style = MaterialTheme.typography.titleSmall, color = HudAmber)
                        Text(alert.message, style = MaterialTheme.typography.bodySmall, color = palette.textPrimary)
                    }
                    IconButton(onClick = onDismissAlert, modifier = Modifier.minimumInteractiveComponentSize()) {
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
                    .padding(top = 4.dp)
                    .border(1.dp, HudRed.copy(alpha = 0.65f), MaterialTheme.shapes.medium)
            ) {
                Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = HudRed)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(err, style = MaterialTheme.typography.bodySmall, color = palette.textPrimary, modifier = Modifier.weight(1f))
                    IconButton(onClick = onDismissError, modifier = Modifier.minimumInteractiveComponentSize()) {
                        Icon(Icons.Rounded.Close, contentDescription = "Dismiss", tint = HudRed)
                    }
                }
            }
        }
    }

    if (activeTimers.isNotEmpty()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 720.dp)
                .padding(vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            activeTimers.forEach { timer ->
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
                    Icon(
                        if (timer.type == "ALARM") Icons.Rounded.Alarm else Icons.Rounded.Timer,
                        contentDescription = null,
                        tint = palette.accentPrimary,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        "${timer.label} (${timer.type})",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textPrimary,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(display, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold), color = palette.accentPrimary)
                    IconButton(onClick = { onCancelTimer(timer.id) }, modifier = Modifier.minimumInteractiveComponentSize()) {
                        Icon(Icons.Rounded.Close, contentDescription = "Cancel", tint = palette.textMuted, modifier = Modifier.size(16.dp))
                    }
                }
            }
        }
    }
}
