package com.example.ui.components

import android.content.ClipboardManager
import android.content.Context
import android.view.ViewGroup
import androidx.activity.compose.BackHandler
import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.Camera
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Snooze
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.core.SecurityHelper
import com.example.data.local.ScheduledCallEntity
import com.example.ui.OrbState
import com.example.ui.theme.HudAmber
import com.example.ui.theme.HudGreen
import com.example.ui.theme.HudRed
import com.example.ui.theme.LocalJarvisPalette
import kotlinx.coroutines.delay
import java.util.Locale

@Composable
fun BootSequenceOverlay(
    greeting: String,
    onDismiss: () -> Unit
) {
    BackHandler(onBack = onDismiss)
    val palette = LocalJarvisPalette.current
    val pulse by rememberInfiniteTransition(label = "boot").animateFloat(
        initialValue = 0.9f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(tween(700, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "boot_pulse"
    )
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.voidBg.copy(alpha = 0.96f))
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .widthIn(max = 460.dp)
                .verticalScroll(rememberScrollState())
        ) {
            Box(
                modifier = Modifier
                    .size(96.dp)
                    .scale(pulse)
                    .clip(CircleShape)
                    .background(palette.accentPrimary.copy(alpha = 0.16f))
                    .border(2.dp, palette.accentPrimary, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Text("J", style = MaterialTheme.typography.displayMedium, color = palette.accentPrimary)
            }
            Spacer(modifier = Modifier.height(20.dp))
            Text("J.A.R.V.I.S OS // INITIALIZING", style = MaterialTheme.typography.titleLarge, color = palette.accentPrimary, textAlign = TextAlign.Center)
            Spacer(modifier = Modifier.height(8.dp))
            Text("NEURAL LINK • TELEMETRY • VOICE MATRIX", style = MaterialTheme.typography.labelMedium, color = palette.textMuted, textAlign = TextAlign.Center)
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = greeting,
                style = MaterialTheme.typography.bodyLarge,
                color = palette.textPrimary,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(20.dp))
            TextButton(onClick = onDismiss) {
                Text("ENTER HUD", color = palette.accentPrimary)
            }
        }
    }
}

@Composable
fun SecurityLockOverlay(
    hasPin: Boolean,
    biometricEnabled: Boolean,
    errorText: String?,
    onUnlockPin: (String) -> Unit,
    onBiometricSuccess: () -> Unit
) {
    val palette = LocalJarvisPalette.current
    val context = LocalContext.current
    val activity = context as? FragmentActivity
    var pinInput by remember { mutableStateOf("") }
    var bioError by remember { mutableStateOf<String?>(null) }
    val bioNegativeLabel = if (hasPin) "Use PIN" else "Cancel"

    LaunchedEffect(biometricEnabled) {
        if (biometricEnabled && activity != null && SecurityHelper.canUseBiometric(activity)) {
            SecurityHelper.authenticateBiometric(
                activity = activity,
                negativeButtonText = bioNegativeLabel,
                onSuccess = onBiometricSuccess,
                onError = { bioError = it }
            )
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.voidBg.copy(alpha = 0.98f))
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .widthIn(max = 460.dp)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .clip(MaterialTheme.shapes.large)
                .background(palette.surface)
                .border(1.dp, palette.border, MaterialTheme.shapes.large)
                .padding(24.dp)
        ) {
            Icon(Icons.Rounded.Lock, contentDescription = null, tint = palette.accentPrimary, modifier = Modifier.size(44.dp))
            Spacer(modifier = Modifier.height(12.dp))
            Text("SECURITY CLEARANCE", style = MaterialTheme.typography.titleLarge, color = palette.accentPrimary)
            Spacer(modifier = Modifier.height(6.dp))
            Text("Verify identity to access JARVIS core, Sir.", style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)

            if (hasPin) {
                Spacer(modifier = Modifier.height(16.dp))
                OutlinedTextField(
                    value = pinInput,
                    onValueChange = { if (it.length <= 8) pinInput = it },
                    label = { Text("Enter Security PIN") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = palette.accentPrimary,
                        unfocusedBorderColor = palette.border,
                        focusedTextColor = palette.textPrimary,
                        unfocusedTextColor = palette.textPrimary
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("lock_pin_input")
                )
                Spacer(modifier = Modifier.height(12.dp))
                Button(
                    onClick = { onUnlockPin(pinInput) },
                    colors = ButtonDefaults.buttonColors(containerColor = palette.accentPrimary, contentColor = palette.voidBg),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("lock_unlock_button")
                ) {
                    Text("Unlock with PIN")
                }
            }

            if (biometricEnabled && activity != null) {
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedButton(
                    onClick = {
                        SecurityHelper.authenticateBiometric(
                            activity = activity,
                            negativeButtonText = bioNegativeLabel,
                            onSuccess = onBiometricSuccess,
                            onError = { bioError = it }
                        )
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("lock_biometric_button")
                ) {
                    Icon(Icons.Rounded.Fingerprint, contentDescription = null, tint = palette.accentPrimary)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Use Biometrics", color = palette.accentPrimary)
                }
            }

            val err = errorText ?: bioError
            if (!err.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(10.dp))
                Text(err, style = MaterialTheme.typography.bodySmall, color = HudRed, textAlign = TextAlign.Center)
            }
        }
    }
}

@Composable
fun IncomingCallOverlay(
    call: ScheduledCallEntity,
    onAnswer: () -> Unit,
    onDecline: () -> Unit,
    onSnooze: () -> Unit
) {
    BackHandler(onBack = onDecline)
    val palette = LocalJarvisPalette.current
    val pulse by rememberInfiniteTransition(label = "ring").animateFloat(
        initialValue = 0.92f,
        targetValue = 1.12f,
        animationSpec = infiniteRepeatable(tween(650, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "ring_pulse"
    )
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.voidBg.copy(alpha = 0.97f))
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(24.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Spacer(modifier = Modifier.height(24.dp))
                Text(
                    text = if (call.isEmergency) "URGENT PRIORITY CALL" else "INCOMING JARVIS CALL",
                    style = MaterialTheme.typography.labelLarge,
                    color = if (call.isEmergency) HudAmber else palette.accentPrimary
                )
                Spacer(modifier = Modifier.height(10.dp))
                Text(call.title, style = MaterialTheme.typography.headlineMedium, color = palette.textPrimary, textAlign = TextAlign.Center)
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = call.message,
                    style = MaterialTheme.typography.bodyLarge,
                    color = palette.textSecondary,
                    textAlign = TextAlign.Center
                )
            }

            Box(
                modifier = Modifier
                    .size(160.dp)
                    .scale(pulse)
                    .clip(CircleShape)
                    .background(palette.accentPrimary.copy(alpha = 0.16f))
                    .border(2.dp, palette.accentPrimary, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Text("JARVIS", style = MaterialTheme.typography.titleLarge, color = palette.accentPrimary)
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 24.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    IconButton(
                        onClick = onDecline,
                        modifier = Modifier
                            .size(64.dp)
                            .clip(CircleShape)
                            .background(HudRed)
                            .testTag("call_decline_button")
                    ) {
                        Icon(Icons.Rounded.CallEnd, contentDescription = "Decline call", tint = Color.White, modifier = Modifier.size(30.dp))
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text("Decline", style = MaterialTheme.typography.labelSmall, color = palette.textSecondary)
                }

                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    IconButton(
                        onClick = onSnooze,
                        modifier = Modifier
                            .size(58.dp)
                            .clip(CircleShape)
                            .background(palette.surfaceElevated)
                            .border(1.dp, HudAmber, CircleShape)
                            .testTag("call_snooze_button")
                    ) {
                        Icon(Icons.Rounded.Snooze, contentDescription = "Snooze 5 minutes", tint = HudAmber, modifier = Modifier.size(26.dp))
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text("Snooze 5m", style = MaterialTheme.typography.labelSmall, color = palette.textSecondary)
                }

                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    IconButton(
                        onClick = onAnswer,
                        modifier = Modifier
                            .size(64.dp)
                            .clip(CircleShape)
                            .background(HudGreen)
                            .testTag("call_answer_button")
                    ) {
                        Icon(Icons.Rounded.Call, contentDescription = "Answer call", tint = Color.Black, modifier = Modifier.size(30.dp))
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text("Answer", style = MaterialTheme.typography.labelSmall, color = palette.textSecondary)
                }
            }
        }
    }
}

@Composable
fun ActiveCallOverlay(
    durationSeconds: Int,
    orbState: OrbState,
    rmsLevel: Float,
    isMuted: Boolean,
    isSpeakerOn: Boolean,
    onToggleMute: () -> Unit,
    onToggleSpeaker: () -> Unit,
    onOrbTap: () -> Unit,
    onHangUp: () -> Unit
) {
    BackHandler(onBack = onHangUp)
    val palette = LocalJarvisPalette.current
    val mins = durationSeconds / 60
    val secs = durationSeconds % 60
    val timerText = String.format(Locale.US, "%02d:%02d", mins, secs)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.voidBg.copy(alpha = 0.98f))
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(24.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Spacer(modifier = Modifier.height(16.dp))
                Text("DIRECT LINE • J.A.R.V.I.S", style = MaterialTheme.typography.titleMedium, color = palette.accentPrimary)
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = timerText,
                    style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Bold),
                    color = palette.textPrimary
                )
            }

            JarvisOrb(
                state = orbState,
                rmsLevel = rmsLevel,
                isWakeActive = false,
                onClick = onOrbTap,
                maxDiameter = 220.dp
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 28.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    IconButton(
                        onClick = onToggleMute,
                        modifier = Modifier
                            .size(58.dp)
                            .clip(CircleShape)
                            .background(if (isMuted) palette.accentPrimary else palette.surfaceElevated)
                            .border(1.dp, palette.border, CircleShape)
                            .testTag("active_call_mute")
                    ) {
                        Icon(
                            imageVector = if (isMuted) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                            contentDescription = "Mute microphone",
                            tint = if (isMuted) palette.voidBg else palette.textPrimary
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(if (isMuted) "Muted" else "Mute", style = MaterialTheme.typography.labelSmall, color = palette.textSecondary)
                }

                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    IconButton(
                        onClick = onHangUp,
                        modifier = Modifier
                            .size(66.dp)
                            .clip(CircleShape)
                            .background(HudRed)
                            .testTag("active_call_hangup")
                    ) {
                        Icon(Icons.Rounded.CallEnd, contentDescription = "End call", tint = Color.White, modifier = Modifier.size(30.dp))
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text("Hang Up", style = MaterialTheme.typography.labelSmall, color = palette.textSecondary)
                }

                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    IconButton(
                        onClick = onToggleSpeaker,
                        modifier = Modifier
                            .size(58.dp)
                            .clip(CircleShape)
                            .background(if (isSpeakerOn) palette.accentPrimary else palette.surfaceElevated)
                            .border(1.dp, palette.border, CircleShape)
                            .testTag("active_call_speaker")
                    ) {
                        Icon(
                            imageVector = if (isSpeakerOn) Icons.AutoMirrored.Rounded.VolumeUp else Icons.AutoMirrored.Rounded.VolumeOff,
                            contentDescription = "Toggle speaker",
                            tint = if (isSpeakerOn) palette.voidBg else palette.textPrimary
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text("Speaker", style = MaterialTheme.typography.labelSmall, color = palette.textSecondary)
                }
            }
        }
    }
}

@Composable
fun LiveCameraOverlay(
    commentary: String,
    isAnalyzing: Boolean,
    onAnalyzeBitmap: (android.graphics.Bitmap, Boolean) -> Unit,
    onClose: () -> Unit
) {
    BackHandler(onBack = onClose)
    val palette = LocalJarvisPalette.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var previewViewRef by remember { mutableStateOf<PreviewView?>(null) }
    var cameraProvider by remember { mutableStateOf<ProcessCameraProvider?>(null) }

    LaunchedEffect(previewViewRef) {
        while (true) {
            delay(4500L)
            val bmp = previewViewRef?.bitmap
            if (bmp != null) {
                onAnalyzeBitmap(bmp, false)
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            runCatching { cameraProvider?.unbindAll() }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        AndroidView(
            factory = { ctx ->
                PreviewView(ctx).apply {
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                    scaleType = PreviewView.ScaleType.FILL_CENTER
                }.also { pv ->
                    previewViewRef = pv
                    val future = ProcessCameraProvider.getInstance(ctx)
                    future.addListener({
                        try {
                            val provider = future.get()
                            cameraProvider = provider
                            val preview = Preview.Builder().build().also {
                                it.setSurfaceProvider(pv.surfaceProvider)
                            }
                            provider.unbindAll()
                            provider.bindToLifecycle(lifecycleOwner, CameraSelector.DEFAULT_BACK_CAMERA, preview)
                        } catch (_: Exception) {
                        }
                    }, ContextCompat.getMainExecutor(ctx))
                }
            },
            modifier = Modifier.fillMaxSize()
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(palette.voidBg.copy(alpha = 0.78f))
                    .border(1.dp, palette.accentPrimary, RoundedCornerShape(50))
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Text(
                    text = if (isAnalyzing) "OPTICS • ANALYZING…" else "OPTICS • LIVE FEED",
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.accentPrimary
                )
            }
            IconButton(
                onClick = onClose,
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(palette.voidBg.copy(alpha = 0.8f))
                    .testTag("live_camera_close")
            ) {
                Icon(Icons.Rounded.Close, contentDescription = "Close live camera", tint = Color.White)
            }
        }

        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .widthIn(max = 600.dp)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(16.dp)
                .clip(MaterialTheme.shapes.large)
                .background(palette.voidBg.copy(alpha = 0.88f))
                .border(1.dp, palette.accentPrimary.copy(alpha = 0.6f), MaterialTheme.shapes.large)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(commentary, style = MaterialTheme.typography.bodyLarge, color = palette.textPrimary)
            Button(
                onClick = { previewViewRef?.bitmap?.let { onAnalyzeBitmap(it, true) } },
                colors = ButtonDefaults.buttonColors(containerColor = palette.accentPrimary, contentColor = palette.voidBg),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("live_camera_scan_now")
            ) {
                Icon(Icons.Rounded.Camera, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Analyze Scene Now")
            }
        }
    }
}

@Composable
fun ApiKeyOnboardingOverlay(
    isVerifying: Boolean,
    errorText: String?,
    onSaveAndConnect: (String) -> Unit,
    onOpenAiStudio: () -> Unit,
    onDismiss: () -> Unit
) {
    BackHandler(enabled = !isVerifying, onBack = onDismiss)
    val palette = LocalJarvisPalette.current
    val context = LocalContext.current
    var apiKeyInput by remember { mutableStateOf("") }
    var revealKey by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.voidBg.copy(alpha = 0.94f))
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(20.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .widthIn(max = 480.dp)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .clip(MaterialTheme.shapes.large)
                .background(palette.surface)
                .border(1.dp, palette.accentPrimary.copy(alpha = 0.55f), MaterialTheme.shapes.large)
                .padding(22.dp)
                .testTag("api_key_onboarding_overlay")
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(palette.accentPrimary.copy(alpha = 0.14f))
                    .border(1.5.dp, palette.accentPrimary, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Key,
                    contentDescription = null,
                    tint = palette.accentPrimary,
                    modifier = Modifier.size(28.dp)
                )
            }
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = "NEURAL UPLINK REQUIRED, SIR",
                style = MaterialTheme.typography.titleLarge,
                color = palette.accentPrimary,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "My direct Gemini relay requires your Google AI Studio API key before I can think or respond. Paste it below—I will encrypt it locally via Android Keystore and never log or share it.",
                style = MaterialTheme.typography.bodyMedium,
                color = palette.textSecondary,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(16.dp))

            OutlinedTextField(
                value = apiKeyInput,
                onValueChange = { apiKeyInput = it },
                label = { Text("Gemini API Key") },
                placeholder = { Text("Paste your API key here") },
                singleLine = true,
                enabled = !isVerifying,
                visualTransformation = if (revealKey) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = {
                    IconButton(
                        onClick = { revealKey = !revealKey },
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(
                            imageVector = if (revealKey) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                            contentDescription = if (revealKey) "Hide API key" else "Show API key",
                            tint = palette.textSecondary
                        )
                    }
                },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = palette.accentPrimary,
                    unfocusedBorderColor = palette.border,
                    focusedTextColor = palette.textPrimary,
                    unfocusedTextColor = palette.textPrimary
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("onboarding_api_key_input")
            )

            if (!errorText.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = errorText,
                    style = MaterialTheme.typography.bodySmall,
                    color = HudRed,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.testTag("onboarding_api_key_error")
                )
            }

            Spacer(modifier = Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        val pasted = cb?.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
                        if (pasted.isNotBlank()) apiKeyInput = pasted.trim()
                    },
                    enabled = !isVerifying,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("onboarding_paste_key_button")
                ) {
                    Text("Paste", color = palette.accentPrimary)
                }

                OutlinedButton(
                    onClick = onOpenAiStudio,
                    enabled = !isVerifying,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("onboarding_get_key_button")
                ) {
                    Icon(Icons.Rounded.OpenInNew, contentDescription = null, tint = palette.accentPrimary, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Get Key", color = palette.accentPrimary)
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            Button(
                onClick = { onSaveAndConnect(apiKeyInput) },
                enabled = !isVerifying && apiKeyInput.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = palette.accentPrimary, contentColor = palette.voidBg),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("onboarding_save_key_button")
            ) {
                if (isVerifying) {
                    CircularProgressIndicator(
                        color = palette.voidBg,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Verifying Uplink…")
                } else {
                    Text("Encrypt & Connect")
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
            TextButton(
                onClick = onDismiss,
                enabled = !isVerifying,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("onboarding_skip_key_button")
            ) {
                Text("Configure Later in Settings", color = palette.textSecondary)
            }
        }
    }
}

