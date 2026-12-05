package com.example.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.R
import com.example.ui.components.ActiveCallOverlay
import com.example.ui.components.BootSequenceOverlay
import com.example.ui.components.HudBackground
import com.example.ui.components.IncomingCallOverlay
import com.example.ui.components.LiveCameraOverlay
import com.example.ui.components.SecurityLockOverlay
import com.example.ui.screens.HubScreen
import com.example.ui.screens.MemoryScreen
import com.example.ui.screens.OrganizerScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.TalkScreen
import com.example.ui.theme.LocalJarvisPalette

enum class JarvisTab(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
) {
    TALK("talk", R.string.tab_talk, Icons.Rounded.GraphicEq, Icons.Outlined.GraphicEq, "nav_talk"),
    HUB("hub", R.string.tab_hub, Icons.Rounded.Dashboard, Icons.Outlined.Dashboard, "nav_hub"),
    NOTES("notes", R.string.tab_notes, Icons.Rounded.Description, Icons.Outlined.Description, "nav_notes"),
    MEMORY("memory", R.string.tab_memory, Icons.Rounded.Psychology, Icons.Outlined.Psychology, "nav_memory"),
    SETTINGS("settings", R.string.tab_settings, Icons.Rounded.Settings, Icons.Outlined.Settings, "nav_settings")
}

@Composable
fun JarvisApp(
    viewModel: JarvisViewModel
) {
    val palette = LocalJarvisPalette.current
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination

    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val activeTimers by viewModel.activeTimers.collectAsStateWithLifecycle()
    val isLocked by viewModel.isLocked.collectAsStateWithLifecycle()
    val pinError by viewModel.pinError.collectAsStateWithLifecycle()
    val showBootOverlay by viewModel.showBootOverlay.collectAsStateWithLifecycle()
    val bootGreeting by viewModel.bootGreeting.collectAsStateWithLifecycle()
    val incomingCall by viewModel.incomingCall.collectAsStateWithLifecycle()
    val isInActiveCall by viewModel.isInActiveCall.collectAsStateWithLifecycle()
    val callDurationSeconds by viewModel.callDurationSeconds.collectAsStateWithLifecycle()
    val orbState by viewModel.orbState.collectAsStateWithLifecycle()
    val rmsLevel by viewModel.rmsLevel.collectAsStateWithLifecycle()
    val isCallMuted by viewModel.isCallMuted.collectAsStateWithLifecycle()
    val isCallSpeakerOn by viewModel.isCallSpeakerOn.collectAsStateWithLifecycle()
    val isLiveCameraOpen by viewModel.isLiveCameraOpen.collectAsStateWithLifecycle()
    val liveCommentary by viewModel.liveCommentary.collectAsStateWithLifecycle()
    val isAnalyzingFrame by viewModel.isAnalyzingFrame.collectAsStateWithLifecycle()

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> viewModel.voiceEngine.setWakePhraseMode(false)
                Lifecycle.Event.ON_RESUME -> viewModel.voiceEngine.setWakePhraseMode(viewModel.settings.value.wakePhraseEnabled)
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { }

    val audioLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted -> viewModel.onAudioPermissionResult(granted) }

    LaunchedEffect(activeTimers.size) {
        if (activeTimers.isNotEmpty() && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
            if (!granted) notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        HudBackground {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val useRail = maxWidth >= 840.dp
                Scaffold(
                    containerColor = Color.Transparent,
                    contentWindowInsets = WindowInsets.safeDrawing,
                    bottomBar = {
                        if (!useRail) {
                            Column {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(1.dp)
                                        .background(
                                            androidx.compose.ui.graphics.Brush.horizontalGradient(
                                                colors = listOf(
                                                    Color.Transparent,
                                                    palette.accentPrimary.copy(alpha = 0.55f),
                                                    Color.Transparent
                                                )
                                            )
                                        )
                                )
                                NavigationBar(
                                    containerColor = palette.abyssBg.copy(alpha = 0.97f),
                                    windowInsets = WindowInsets.navigationBars,
                                    tonalElevation = 0.dp
                                ) {
                                    JarvisTab.entries.forEach { tab ->
                                        val selected = currentDestination?.hierarchy?.any { it.route == tab.route } == true
                                        val label = stringResource(tab.labelRes)
                                        NavigationBarItem(
                                            selected = selected,
                                            onClick = {
                                                navController.navigate(tab.route) {
                                                    popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                                    launchSingleTop = true
                                                    restoreState = true
                                                }
                                            },
                                            icon = { Icon(if (selected) tab.selectedIcon else tab.unselectedIcon, contentDescription = label) },
                                            label = { Text(label, style = MaterialTheme.typography.labelSmall, maxLines = 1) },
                                            colors = NavigationBarItemDefaults.colors(
                                                selectedIconColor = palette.accentPrimary,
                                                selectedTextColor = palette.accentPrimary,
                                                indicatorColor = palette.accentPrimary.copy(alpha = 0.16f),
                                                unselectedIconColor = palette.textMuted,
                                                unselectedTextColor = palette.textMuted
                                            ),
                                            modifier = Modifier.testTag(tab.testTag)
                                        )
                                    }
                                }
                            }
                        }
                    }
                ) { innerPadding ->
                    Row(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
                        if (useRail) {
                            NavigationRail(
                                containerColor = palette.abyssBg.copy(alpha = 0.95f),
                                contentColor = palette.textPrimary,
                                modifier = Modifier.fillMaxHeight().windowInsetsPadding(WindowInsets.statusBars)
                            ) {
                                JarvisTab.entries.forEach { tab ->
                                    val selected = currentDestination?.hierarchy?.any { it.route == tab.route } == true
                                    val label = stringResource(tab.labelRes)
                                    NavigationRailItem(
                                        selected = selected,
                                        onClick = {
                                            navController.navigate(tab.route) {
                                                popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                                launchSingleTop = true
                                                restoreState = true
                                            }
                                        },
                                        icon = { Icon(if (selected) tab.selectedIcon else tab.unselectedIcon, contentDescription = label) },
                                        label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                                        colors = NavigationRailItemDefaults.colors(
                                            selectedIconColor = palette.accentPrimary,
                                            selectedTextColor = palette.accentPrimary,
                                            indicatorColor = palette.surfaceHighlight,
                                            unselectedIconColor = palette.textMuted,
                                            unselectedTextColor = palette.textMuted
                                        ),
                                        modifier = Modifier.testTag(tab.testTag)
                                    )
                                }
                            }
                        }

                        NavHost(
                            navController = navController,
                            startDestination = JarvisTab.TALK.route,
                            modifier = Modifier.weight(1f).fillMaxSize()
                        ) {
                            composable(JarvisTab.TALK.route) { TalkScreen(viewModel = viewModel) }
                            composable(JarvisTab.HUB.route) { HubScreen(viewModel = viewModel) }
                            composable(JarvisTab.NOTES.route) { OrganizerScreen(viewModel = viewModel) }
                            composable(JarvisTab.MEMORY.route) { MemoryScreen(viewModel = viewModel) }
                            composable(JarvisTab.SETTINGS.route) { SettingsScreen(viewModel = viewModel) }
                        }
                    }
                }
            }
        }

        // Full-Screen Overlays (Ordered by priority)
        if (isLiveCameraOpen) {
            LiveCameraOverlay(
                commentary = liveCommentary,
                isAnalyzing = isAnalyzingFrame,
                onAnalyzeBitmap = { bmp, force -> viewModel.analyzeCameraFrame(bmp, force) },
                onClose = { viewModel.closeLiveCamera() }
            )
        }

        if (isInActiveCall) {
            ActiveCallOverlay(
                durationSeconds = callDurationSeconds,
                orbState = orbState,
                rmsLevel = rmsLevel,
                isMuted = isCallMuted,
                isSpeakerOn = isCallSpeakerOn,
                onToggleMute = { viewModel.voiceEngine.toggleMute() },
                onToggleSpeaker = { viewModel.voiceEngine.toggleSpeaker() },
                onOrbTap = {
                    val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                    viewModel.onOrbTapped(granted) { audioLauncher.launch(Manifest.permission.RECORD_AUDIO) }
                },
                onHangUp = { viewModel.endActiveCall() }
            )
        }

        incomingCall?.let { call ->
            IncomingCallOverlay(
                call = call,
                onAnswer = { viewModel.answerIncomingCall() },
                onDecline = { viewModel.declineIncomingCall() },
                onSnooze = { viewModel.snoozeIncomingCall(5) }
            )
        }

        if (showBootOverlay && !isLocked) {
            BootSequenceOverlay(greeting = bootGreeting, onDismiss = { viewModel.dismissBootOverlay() })
        }

        if (isLocked) {
            SecurityLockOverlay(
                hasPin = settings.pinHash.isNotBlank(),
                biometricEnabled = settings.biometricEnabled,
                errorText = pinError,
                onUnlockPin = { viewModel.unlockWithPin(it) },
                onBiometricSuccess = { viewModel.onBiometricAuthenticated() }
            )
        }
    }
}
