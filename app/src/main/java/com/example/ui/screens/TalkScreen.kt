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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Hearing
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Timer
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
import androidx.compose.material3.TextButton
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
import com.example.ui.JarvisViewModel
import com.example.ui.OrbState
import com.example.ui.components.JarvisOrb
import com.example.ui.theme.HudAmber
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
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TalkScreen(
    viewModel: JarvisViewModel,
    modifier: Modifier = Modifier
) {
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
    val errorBanner by viewModel.errorBanner.collectAsStateWithLifecycle()
    val triggeredAlert by viewModel.triggeredAlert.collectAsStateWithLifecycle()
    val statusHint by viewModel.statusHint.collectAsStateWithLifecycle()

    var inputText by rememberSaveable { mutableStateOf("") }
    var showVisionSheet by remember { mutableStateOf(false) }
    var visionPrompt by remember { mutableStateOf("What am I looking at, Jarvis?") }
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }

    val listState = rememberLazyListState()

    val hasAudioPermission = remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
        )
    }

    val audioPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasAudioPermission.value = granted
        viewModel.onAudioPermissionResult(granted)
    }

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
            val uri = viewModel.createCameraCaptureUri()
            pendingCameraUri = uri
            takePictureLauncher.launch(uri)
        } else {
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

    LaunchedEffect(messages.size, streamingReply) {
        val total = messages.size + if (streamingReply.isNotEmpty()) 1 else 0
        if (total > 0) {
            listState.animateScrollToItem(total - 1)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // 1. Top HUD Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text(
                    text = "J.A.R.V.I.S",
                    style = MaterialTheme.typography.titleLarge,
                    color = HudCyan
                )
                Text(
                    text = settings.model.displayName.uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    color = HudTextMuted
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FilterChip(
                    selected = settings.continuousConversation,
                    onClick = { viewModel.setContinuousConversation(!settings.continuousConversation) },
                    label = {
                        Text(
                            text = stringResource(R.string.continuous_mode),
                            style = MaterialTheme.typography.labelSmall
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.GraphicEq,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        containerColor = HudSurface,
                        selectedContainerColor = HudSurfaceHighlight,
                        selectedLabelColor = HudCyan,
                        selectedLeadingIconColor = HudCyan,
                        labelColor = HudTextSecondary
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = settings.continuousConversation,
                        borderColor = HudBorder,
                        selectedBorderColor = HudCyan
                    ),
                    modifier = Modifier.testTag("continuous_toggle_chip")
                )

                FilterChip(
                    selected = settings.wakePhraseEnabled,
                    onClick = {
                        val granted = ContextCompat.checkSelfPermission(
                            context,
                            Manifest.permission.RECORD_AUDIO
                        ) == PackageManager.PERMISSION_GRANTED
                        hasAudioPermission.value = granted
                        viewModel.onWakePhraseToggled(
                            enabled = !settings.wakePhraseEnabled,
                            hasAudioPermission = granted,
                            requestAudioPermission = { audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO) }
                        )
                    },
                    label = {
                        Text(
                            text = stringResource(R.string.wake_phrase_mode),
                            style = MaterialTheme.typography.labelSmall
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.Hearing,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        containerColor = HudSurface,
                        selectedContainerColor = HudSurfaceHighlight,
                        selectedLabelColor = HudTeal,
                        selectedLeadingIconColor = HudTeal,
                        labelColor = HudTextSecondary
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = settings.wakePhraseEnabled,
                        borderColor = HudBorder,
                        selectedBorderColor = HudTeal
                    ),
                    modifier = Modifier.testTag("wake_phrase_toggle_chip")
                )

                if (messages.isNotEmpty()) {
                    IconButton(
                        onClick = { viewModel.clearChatHistory() },
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteSweep,
                            contentDescription = "Clear conversation history",
                            tint = HudTextMuted
                        )
                    }
                }
            }
        }

        // 2. Alert / Error / Active Timer HUD Banners
        AnimatedVisibility(visible = triggeredAlert != null) {
            triggeredAlert?.let { alert ->
                Surface(
                    color = HudAmber.copy(alpha = 0.16f),
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                        .border(1.dp, HudAmber, MaterialTheme.shapes.medium)
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.Alarm, contentDescription = null, tint = HudAmber)
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(alert.title, style = MaterialTheme.typography.titleMedium, color = HudAmber)
                            Text(alert.message, style = MaterialTheme.typography.bodySmall, color = HudTextPrimary)
                        }
                        IconButton(onClick = { viewModel.dismissAlert() }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Dismiss alert", tint = HudAmber)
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
                        .padding(vertical = 4.dp)
                        .border(1.dp, HudRed.copy(alpha = 0.65f), MaterialTheme.shapes.medium)
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = HudRed)
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = err,
                            style = MaterialTheme.typography.bodySmall,
                            color = HudTextPrimary,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = { viewModel.dismissError() }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Dismiss error", tint = HudRed)
                        }
                    }
                }
            }
        }

        if (activeTimers.isNotEmpty()) {
            ActiveTimersBar(
                timers = activeTimers,
                nowMillis = nowMillis,
                onCancel = { viewModel.cancelTimer(it) }
            )
        }

        // 3. Centerpiece Animated Glowing Orb
        JarvisOrb(
            state = orbState,
            rmsLevel = rmsLevel,
            isWakeActive = isWakeActive,
            maxDiameter = if (messages.isEmpty()) 210.dp else 160.dp,
            onClick = {
                val granted = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.RECORD_AUDIO
                ) == PackageManager.PERMISSION_GRANTED
                hasAudioPermission.value = granted
                viewModel.onOrbTapped(
                    hasAudioPermission = granted,
                    requestAudioPermission = { audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO) }
                )
            },
            modifier = Modifier.padding(top = 4.dp, bottom = 4.dp)
        )

        // Live partial transcript or active tool status
        val liveCaption = when {
            partialTranscript.isNotBlank() -> "\"$partialTranscript\""
            !toolStatus.isNullOrBlank() -> toolStatus!!
            !statusHint.isNullOrBlank() && orbState == OrbState.LISTENING -> statusHint!!
            else -> null
        }
        AnimatedVisibility(visible = liveCaption != null) {
            Text(
                text = liveCaption.orEmpty(),
                style = MaterialTheme.typography.labelMedium,
                color = HudCyan,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(bottom = 6.dp)
            )
        }

        // 4. Scrollable Chat History under the Orb
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .widthIn(max = 680.dp)
        ) {
            if (messages.isEmpty() && streamingReply.isEmpty()) {
                EmptyChatBriefing(
                    onQuickPrompt = { viewModel.submitMessage(it) }
                )
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(messages, key = { it.id }) { msg ->
                        ChatBubble(message = msg)
                    }
                    if (streamingReply.isNotEmpty()) {
                        item(key = "streaming_jarvis") {
                            ChatBubble(
                                message = ChatMessageEntity(
                                    id = -1L,
                                    role = "jarvis",
                                    text = streamingReply
                                ),
                                isStreaming = true
                            )
                        }
                    }
                }
            }
        }

        // 5. Fallback Text Input + Vision Camera Button
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 680.dp)
                .padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            IconButton(
                onClick = { showVisionSheet = true },
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clip(CircleShape)
                    .background(HudSurfaceElevated)
                    .border(1.dp, HudBorder, CircleShape)
                    .testTag("vision_camera_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.CameraAlt,
                    contentDescription = "Visual scan with camera or photo",
                    tint = HudCyan
                )
            }

            OutlinedTextField(
                value = inputText,
                onValueChange = { inputText = it },
                placeholder = {
                    Text(
                        text = stringResource(R.string.input_placeholder),
                        style = MaterialTheme.typography.bodyMedium,
                        color = HudTextMuted
                    )
                },
                singleLine = true,
                shape = RoundedCornerShape(24.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = HudSurface,
                    unfocusedContainerColor = HudSurface,
                    focusedBorderColor = HudCyan,
                    unfocusedBorderColor = HudBorder,
                    focusedTextColor = HudTextPrimary,
                    unfocusedTextColor = HudTextPrimary,
                    cursorColor = HudCyan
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
                modifier = Modifier
                    .weight(1f)
                    .testTag("chat_text_input")
            )

            IconButton(
                onClick = {
                    if (inputText.isNotBlank()) {
                        viewModel.submitMessage(inputText)
                        inputText = ""
                    } else {
                        val granted = ContextCompat.checkSelfPermission(
                            context,
                            Manifest.permission.RECORD_AUDIO
                        ) == PackageManager.PERMISSION_GRANTED
                        hasAudioPermission.value = granted
                        viewModel.onOrbTapped(
                            hasAudioPermission = granted,
                            requestAudioPermission = {
                                audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            }
                        )
                    }
                },
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clip(CircleShape)
                    .background(HudCyan)
                    .testTag("send_message_button")
            ) {
                Icon(
                    imageVector = if (inputText.isNotBlank()) Icons.AutoMirrored.Rounded.Send else Icons.Rounded.Mic,
                    contentDescription = if (inputText.isNotBlank()) "Send message" else "Speak to Jarvis",
                    tint = HudVoid
                )
            }
        }
    }

    if (showVisionSheet) {
        ModalBottomSheet(
            onDismissRequest = { showVisionSheet = false },
            containerColor = HudSurfaceElevated,
            contentColor = HudTextPrimary
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "JARVIS Visual Optics",
                    style = MaterialTheme.typography.titleLarge,
                    color = HudCyan
                )
                Text(
                    text = "Capture or select an image for immediate analysis, Sir.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = HudTextSecondary
                )
                OutlinedTextField(
                    value = visionPrompt,
                    onValueChange = { visionPrompt = it },
                    label = { Text("Query for Jarvis") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = HudCyan,
                        unfocusedBorderColor = HudBorder,
                        focusedTextColor = HudTextPrimary,
                        unfocusedTextColor = HudTextPrimary
                    )
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Button(
                        onClick = {
                            val hasCam = ContextCompat.checkSelfPermission(
                                context,
                                Manifest.permission.CAMERA
                            ) == PackageManager.PERMISSION_GRANTED
                            if (hasCam) {
                                val uri = viewModel.createCameraCaptureUri()
                                pendingCameraUri = uri
                                takePictureLauncher.launch(uri)
                            } else {
                                cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                            }
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = HudCyan,
                            contentColor = HudVoid
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("vision_take_photo_button")
                    ) {
                        Icon(Icons.Rounded.CameraAlt, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Camera")
                    }
                    Button(
                        onClick = {
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = HudSurfaceHighlight,
                            contentColor = HudCyan
                        ),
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
                TextButton(
                    onClick = { showVisionSheet = false },
                    modifier = Modifier.align(Alignment.End)
                ) {
                    Text("Dismiss", color = HudTextSecondary)
                }
                Spacer(modifier = Modifier.height(12.dp))
            }
        }
    }
}

@Composable
private fun ActiveTimersBar(
    timers: List<TimerAlarmEntity>,
    nowMillis: Long,
    onCancel: (Long) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        timers.forEach { timer ->
            val remainingSec = ((timer.triggerAtMillis - nowMillis) / 1000L).coerceAtLeast(0L)
            val display = if (timer.type == "TIMER") {
                val h = remainingSec / 3600
                val m = (remainingSec % 3600) / 60
                val s = remainingSec % 60
                if (h > 0) String.format(Locale.US, "%02d:%02d:%02d", h, m, s)
                else String.format(Locale.US, "%02d:%02d", m, s)
            } else {
                SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(timer.triggerAtMillis))
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(MaterialTheme.shapes.small)
                    .background(HudSurfaceElevated)
                    .border(1.dp, HudCyan.copy(alpha = 0.45f), MaterialTheme.shapes.small)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = if (timer.type == "ALARM") Icons.Rounded.Alarm else Icons.Rounded.Timer,
                    contentDescription = null,
                    tint = HudCyan,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = timer.label,
                    style = MaterialTheme.typography.bodySmall,
                    color = HudTextPrimary,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = display,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = HudCyan
                )
                IconButton(
                    onClick = { onCancel(timer.id) },
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Cancel ${timer.label}",
                        tint = HudTextMuted,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EmptyChatBriefing(
    onQuickPrompt: (String) -> Unit
) {
    val suggestions = listOf(
        "What's the weather in London?",
        "Set a 3-minute tea timer",
        "Remember that I prefer espresso",
        "What time is it right now?"
    )
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(top = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = Icons.Rounded.AutoAwesome,
            contentDescription = null,
            tint = HudCyan.copy(alpha = 0.7f),
            modifier = Modifier.size(26.dp)
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "At your service, Sir.",
            style = MaterialTheme.typography.titleMedium,
            color = HudTextPrimary
        )
        Text(
            text = "Tap the orb to speak, or try a command below.",
            style = MaterialTheme.typography.bodySmall,
            color = HudTextSecondary
        )
        Spacer(modifier = Modifier.height(12.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            suggestions.forEach { prompt ->
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(HudSurfaceElevated)
                        .border(1.dp, HudBorder, RoundedCornerShape(50))
                        .clickable { onQuickPrompt(prompt) }
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = prompt,
                        style = MaterialTheme.typography.bodySmall,
                        color = HudCyan
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChatBubble(
    message: ChatMessageEntity,
    isStreaming: Boolean = false
) {
    val isUser = message.role == "user"
    val badges = message.toolBadges.split(",").map { it.trim() }.filter { it.isNotEmpty() }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 310.dp)
                .clip(
                    RoundedCornerShape(
                        topStart = 16.dp,
                        topEnd = 16.dp,
                        bottomStart = if (isUser) 16.dp else 4.dp,
                        bottomEnd = if (isUser) 4.dp else 16.dp
                    )
                )
                .background(if (isUser) HudSurfaceHighlight else HudSurface)
                .border(
                    width = 1.dp,
                    color = if (isUser) HudCyan.copy(alpha = 0.35f) else HudBorder,
                    shape = RoundedCornerShape(
                        topStart = 16.dp,
                        topEnd = 16.dp,
                        bottomStart = if (isUser) 16.dp else 4.dp,
                        bottomEnd = if (isUser) 4.dp else 16.dp
                    )
                )
                .padding(12.dp)
        ) {
            if (!isUser) {
                Text(
                    text = if (isStreaming) "JARVIS • STREAMING" else "JARVIS",
                    style = MaterialTheme.typography.labelSmall,
                    color = HudCyan,
                    modifier = Modifier.padding(bottom = 4.dp)
                )
            }
            if (!message.imageUri.isNullOrBlank()) {
                AsyncImage(
                    model = message.imageUri,
                    contentDescription = "Captured photo sent to Jarvis",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(140.dp)
                        .clip(MaterialTheme.shapes.small)
                        .padding(bottom = 8.dp)
                )
            }
            Text(
                text = message.text,
                style = MaterialTheme.typography.bodyMedium,
                color = HudTextPrimary
            )
            if (badges.isNotEmpty()) {
                Spacer(modifier = Modifier.height(6.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    badges.forEach { badge ->
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(HudCyan.copy(alpha = 0.14f))
                                .border(0.5.dp, HudCyan.copy(alpha = 0.4f), RoundedCornerShape(6.dp))
                                .padding(horizontal = 7.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = badge,
                                style = MaterialTheme.typography.labelSmall,
                                color = HudCyan
                            )
                        }
                    }
                }
            }
        }
    }
}
