package com.example.ui

import android.Manifest
import android.content.Context
import android.os.Build
import android.speech.SpeechRecognizer
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.DrawableRes
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.HandsFreeLog
import com.example.data.VoiceTrigger
import com.example.ui.theme.*
import com.example.voice.VoiceController
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.*

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HandsFreeDashboard(
    viewModel: HandsFreeViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    // Permissions logic
    var cameraPermissionGranted by remember { mutableStateOf(false) }
    var audioPermissionGranted by remember { mutableStateOf(false) }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        cameraPermissionGranted = isGranted
    }

    val audioPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        audioPermissionGranted = isGranted
    }

    // Run permission check on startup
    LaunchedEffect(Unit) {
        cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
    }

    // Voice recognition controller setup
    var voiceController by remember { mutableStateOf<VoiceController?>(null) }
    val isHandsFreeEnabled by viewModel.isHandsFreeActive.collectAsStateWithLifecycle()
    val voiceState by viewModel.voiceState.collectAsStateWithLifecycle()

    // Initialize or release voice listener depending on permissions and settings
    LaunchedEffect(isHandsFreeEnabled, audioPermissionGranted) {
        if (isHandsFreeEnabled && audioPermissionGranted) {
            // Setup voice recognizer
            voiceController = VoiceController(
                context = context,
                onSpeechRecognized = { transcript ->
                    viewModel.processSpeechText(transcript)
                },
                onListeningStateChanged = { listening ->
                    viewModel.setSpeechState(
                        if (listening) VoiceEngineState.Listening else VoiceEngineState.Idle
                    )
                },
                onErrorOccurred = { error ->
                    viewModel.setSpeechState(VoiceEngineState.Error(error))
                },
                onVolumeChanged = { dbVal ->
                    viewModel.setMicDb(dbVal)
                }
            )
            // Speech system loops in background periodically or starts upon request.
            // Since on results it stops automatically, we can make an auto-restart loop
            // to enable continuous "Hey Mobile" hot-listening!
            while (isHandsFreeEnabled) {
                if (viewModel.voiceState.value is VoiceEngineState.Idle || 
                    viewModel.voiceState.value is VoiceEngineState.Error) {
                    voiceController?.startListening()
                }
                delay(1200) // retry/re-listen cycle
            }
        } else {
            voiceController?.stopListening()
            voiceController?.destroy()
            voiceController = null
            viewModel.setSpeechState(VoiceEngineState.Idle)
        }
    }

    // Dispose recognizer on clean up
    DisposableEffect(Unit) {
        onDispose {
            voiceController?.stopListening()
            voiceController?.destroy()
        }
    }

    // UI Structure
    var selectedTab by remember { mutableIntStateOf(0) }
    val sensitivity by viewModel.gestureSensitivity.collectAsStateWithLifecycle()
    val isTorchActive by viewModel.isFlashlightOn.collectAsStateWithLifecycle()

    // Slide/Scroll programmatic listeners triggered by ViewModel Flow
    val listState = rememberLazyListState()
    val activeSimPage by viewModel.activeSimulatedPage.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) {
        viewModel.uiEvents.collect { action ->
            when (action) {
                is HandsFreeAction.ScrollDown -> {
                    Toast.makeText(context, "➔ Gesture/Command: Scrolling Down Feed", Toast.LENGTH_SHORT).show()
                    scope.launch {
                        val firstVisible = listState.firstVisibleItemIndex
                        listState.animateScrollToItem((firstVisible + 1).coerceAtMost(9))
                    }
                }
                is HandsFreeAction.ScrollUp -> {
                    Toast.makeText(context, "➔ Gesture/Command: Scrolling Up Feed", Toast.LENGTH_SHORT).show()
                    scope.launch {
                        val firstVisible = listState.firstVisibleItemIndex
                        listState.animateScrollToItem((firstVisible - 1).coerceAtLeast(0))
                    }
                }
                is HandsFreeAction.PagerNext -> {
                    Toast.makeText(context, "➔ Command: Action Pager Next", Toast.LENGTH_SHORT).show()
                }
                is HandsFreeAction.Back -> {
                    Toast.makeText(context, "➔ Command: Navigating Back", Toast.LENGTH_SHORT).show()
                }
                is HandsFreeAction.OpenDetails -> {
                    Toast.makeText(context, "➔ Command: Detail Card Triggered!", Toast.LENGTH_LONG).show()
                }
                is HandsFreeAction.GoHome -> {
                    Toast.makeText(context, "➔ Command: Return to Launcher Deck", Toast.LENGTH_SHORT).show()
                    scope.launch { listState.animateScrollToItem(0) }
                }
                is HandsFreeAction.MessageToast -> {
                    Toast.makeText(context, action.text, Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .background(CyberBlack),
        bottomBar = {
            NavigationBar(
                containerColor = CyberGrayDeep,
                tonalElevation = 8.dp,
                modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars)
            ) {
                NavigationBarItem(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    icon = { Icon(if (selectedTab == 0) Icons.Filled.Dashboard else Icons.Outlined.Dashboard, contentDescription = "Dashboard") },
                    label = { Text("HUD Monitor") },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = CyberTeal,
                        selectedTextColor = CyberTeal,
                        unselectedIconColor = Color.Gray,
                        unselectedTextColor = Color.Gray,
                        indicatorColor = CyberGrayCard
                    ),
                    modifier = Modifier.testTag("tab_hud")
                )
                NavigationBarItem(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    icon = { Icon(if (selectedTab == 1) Icons.Filled.PhoneAndroid else Icons.Outlined.PhoneAndroid, contentDescription = "Playground") },
                    label = { Text("Playground") },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = CyberTeal,
                        selectedTextColor = CyberTeal,
                        unselectedIconColor = Color.Gray,
                        unselectedTextColor = Color.Gray,
                        indicatorColor = CyberGrayCard
                    ),
                    modifier = Modifier.testTag("tab_playground")
                )
                NavigationBarItem(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    icon = { Icon(if (selectedTab == 2) Icons.Filled.Tune else Icons.Outlined.Tune, contentDescription = "Calibration") },
                    label = { Text("Shortcuts") },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = CyberTeal,
                        selectedTextColor = CyberTeal,
                        unselectedIconColor = Color.Gray,
                        unselectedTextColor = Color.Gray,
                        indicatorColor = CyberGrayCard
                    ),
                    modifier = Modifier.testTag("tab_shortcuts")
                )
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(CyberBlack, CyberGrayDeep)
                    )
                )
        ) {
            // Main Content router
            Crossfade(
                targetState = selectedTab,
                animationSpec = tween(300),
                label = "TabSwitcher"
            ) { tabIndex ->
                when (tabIndex) {
                    0 -> ControlCenterTab(
                        viewModel = viewModel,
                        cameraPermission = cameraPermissionGranted,
                        audioPermission = audioPermissionGranted,
                        onGrantCamera = { cameraPermissionLauncher.launch(Manifest.permission.CAMERA) },
                        onGrantAudio = { audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO) }
                    )
                    1 -> PlaygroundTab(
                        viewModel = viewModel,
                        listState = listState,
                        activePage = activeSimPage,
                        isTorchActive = isTorchActive
                    )
                    2 -> ShortcutsCalibrationTab(
                        viewModel = viewModel
                    )
                }
            }
        }
    }
}

// ==========================================
// Tab 0: CONTROL CENTER HUD
// ==========================================
@Composable
fun ControlCenterTab(
    viewModel: HandsFreeViewModel,
    cameraPermission: Boolean,
    audioPermission: Boolean,
    onGrantCamera: () -> Unit,
    onGrantAudio: () -> Unit
) {
    val isHandsFreeActive by viewModel.isHandsFreeActive.collectAsStateWithLifecycle()
    val sensitivity by viewModel.gestureSensitivity.collectAsStateWithLifecycle()
    val motionAmp by viewModel.motionAmplitude.collectAsStateWithLifecycle()
    val voiceState by viewModel.voiceState.collectAsStateWithLifecycle()
    val transcript by viewModel.lastTranscription.collectAsStateWithLifecycle()
    val micDb by viewModel.micDbLevel.collectAsStateWithLifecycle()
    val logHistory by viewModel.activityLogs.collectAsStateWithLifecycle()

    var showQuickManualSimulator by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Futuristic Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "NEO-LINK HANDS-FREE",
                    color = CyberTeal,
                    style = MaterialTheme.typography.titleMedium,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.5.sp
                )
                Text(
                    text = "No-Touch Gestual & Speech Interface Active",
                    color = Color.LightGray.copy(alpha = 0.8f),
                    style = MaterialTheme.typography.bodySmall
                )
            }

            // Power button with visual aura glow
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = if (isHandsFreeActive) "HUD ON" else "HUD OFF",
                    color = if (isHandsFreeActive) CyberTeal else Color.Gray,
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(end = 8.dp)
                )
                Switch(
                    checked = isHandsFreeActive,
                    onCheckedChange = { viewModel.toggleHandsFreeMode() },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = CyberBlack,
                        checkedTrackColor = CyberTeal,
                        uncheckedThumbColor = Color.DarkGray,
                        uncheckedTrackColor = Color.Black
                    ),
                    modifier = Modifier.testTag("handsfree_toggle")
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Split view grids
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // LEFT PANEL: Holographic Viewfinder (Camera Preview)
            Box(
                modifier = Modifier
                    .weight(1.1f)
                    .height(200.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .border(2.dp, if (isHandsFreeActive) CyberTeal else CardBorder, RoundedCornerShape(16.dp))
                    .background(CyberBlack),
                contentAlignment = Alignment.Center
            ) {
                if (cameraPermission) {
                    CameraPreview(
                        modifier = Modifier.fillMaxSize(),
                        sensitivity = sensitivity,
                        onSwipeLeft = { viewModel.registerSwipeLeft() },
                        onSwipeRight = { viewModel.registerSwipeRight() },
                        onMotionUpdated = { amp -> viewModel.updateMotion(amp) },
                        isActive = isHandsFreeActive
                    )

                    // Futuristic Lens overlay HUD
                    HUDOverlay(isScanning = isHandsFreeActive)
                } else {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.VideocamOff,
                            contentDescription = "No Camera",
                            tint = CyberLaserCoral,
                            modifier = Modifier.size(32.dp)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Camera Core Offline",
                            color = Color.White,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Required for wave translation",
                            color = Color.Gray,
                            style = MaterialTheme.typography.bodySmall,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                        )
                        Button(
                            onClick = onGrantCamera,
                            colors = ButtonDefaults.buttonColors(containerColor = CyberTeal),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                            modifier = Modifier
                                .padding(top = 8.dp)
                                .height(32.dp)
                        ) {
                            Text("Unlock", color = CyberBlack, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }

            // RIGHT PANEL: Real-time Wave Analytics Graph
            Box(
                modifier = Modifier
                    .weight(0.9f)
                    .height(200.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .border(1.dp, CardBorder, RoundedCornerShape(16.dp))
                    .background(CyberGrayCard)
                    .padding(12.dp)
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    Text(
                        text = "WAVE VECTOR",
                        color = Color.Gray,
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = FontFamily.Monospace,
                        letterSpacing = 1.sp
                    )

                    Spacer(modifier = Modifier.height(4.dp))

                    Text(
                        text = "Sensitivity Thresh: ${100 - sensitivity.toInt()}",
                        color = CyberTeal.copy(alpha = 0.8f),
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Monospace
                    )

                    Spacer(modifier = Modifier.weight(1f))

                    // Draw the custom wave chart
                    GestureWaveChart(
                        motionAmp = motionAmp,
                        threshold = 50f - (sensitivity / 100f * 46f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(100.dp)
                    )

                    Spacer(modifier = Modifier.height(4.dp))

                    Text(
                        text = "Live Amplitude: ${(motionAmp * 10).toInt() / 10f}",
                        color = if (motionAmp > (50f - (sensitivity / 100f * 46f))) CyberLaserCoral else Color.Gray,
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // VOICE HUB PANEL
        Card(
            colors = CardDefaults.cardColors(containerColor = CyberGrayCard),
            border = BorderStroke(1.dp, CardBorder),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(
                                    if (voiceState is VoiceEngineState.Listening) CyberTeal.copy(alpha = 0.2f)
                                    else Color.DarkGray
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (audioPermission) Icons.Filled.Mic else Icons.Filled.MicOff,
                                contentDescription = "Mic Node",
                                tint = if (voiceState is VoiceEngineState.Listening) CyberTeal else Color.Gray,
                                modifier = Modifier
                                    .size(18.dp)
                                    .scale(if (voiceState is VoiceEngineState.Listening) 1.2f else 1f)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                "VOICE TRANSLATOR CORE",
                                color = CyberWhite,
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = FontFamily.Monospace,
                                letterSpacing = 1.sp
                            )
                            Text(
                                text = when (voiceState) {
                                    is VoiceEngineState.Listening -> "Listening... Speak now"
                                    is VoiceEngineState.Error -> "Speech Status: Sleeping"
                                    else -> "Engine: Sleep Cycle"
                                },
                                color = if (voiceState is VoiceEngineState.Listening) CyberTeal else Color.Gray,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }

                    if (!audioPermission) {
                        Button(
                            onClick = onGrantAudio,
                            colors = ButtonDefaults.buttonColors(containerColor = CyberLaserCoral),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                            modifier = Modifier.height(28.dp)
                        ) {
                            Text("Grant Mic", color = CyberWhite, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Microphone volume meter bar
                VolumeMeter(normVolume = micDb, isListening = voiceState is VoiceEngineState.Listening)

                Spacer(modifier = Modifier.height(12.dp))

                // Speech transcript box
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(CyberBlack)
                        .padding(12.dp)
                ) {
                    Column {
                        Text(
                            text = "DECODED STRING SIGNAL:",
                            color = Color.Gray,
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = if (transcript.isEmpty()) "\"Speak command from the shortcuts list (e.g. 'scroll down', 'flashlight').\"" else "\"$transcript\"",
                            color = if (transcript.isEmpty()) Color.DarkGray else CyberWhite,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = if (transcript.isEmpty()) FontWeight.Normal else FontWeight.Bold,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // COMMAND DEBUGGER OVERRIDE (for silence / testing in virtual environments!)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Button(
                        onClick = { showQuickManualSimulator = !showQuickManualSimulator },
                        colors = ButtonDefaults.buttonColors(containerColor = Color.Transparent),
                        border = BorderStroke(1.dp, GrayBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(
                            imageVector = if (showQuickManualSimulator) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                            contentDescription = "Simulate",
                            tint = CyberTeal,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            "Trigger Sim Node Dashboard (Touch-Override)",
                            color = CyberTeal,
                            style = MaterialTheme.typography.labelMedium,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }

                AnimatedVisibility(
                    visible = showQuickManualSimulator,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut()
                ) {
                    Column(modifier = Modifier.padding(top = 12.dp)) {
                        Text(
                            "Simulate spoken triggers in a click (Perfect for silent emulator testing):",
                            color = Color.LightGray,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(bottom = 8.dp)
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            SuggestionChip(
                                onClick = { viewModel.processSpeechText("scroll down") },
                                label = { Text("scroll down") },
                                colors = SuggestionChipDefaults.suggestionChipColors(labelColor = CyberTeal)
                            )
                            SuggestionChip(
                                onClick = { viewModel.processSpeechText("scroll up") },
                                label = { Text("scroll up") },
                                colors = SuggestionChipDefaults.suggestionChipColors(labelColor = CyberTeal)
                            )
                            SuggestionChip(
                                onClick = { viewModel.processSpeechText("flashlight") },
                                label = { Text("flashlight") },
                                colors = SuggestionChipDefaults.suggestionChipColors(labelColor = CyberLaserCoral)
                            )
                            SuggestionChip(
                                onClick = { viewModel.processSpeechText("home") },
                                label = { Text("home") },
                                colors = SuggestionChipDefaults.suggestionChipColors(labelColor = CyberPurple)
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // TIMELINE LOG ACTIVITY WINDOW
        Card(
            colors = CardDefaults.cardColors(containerColor = CyberGrayCard),
            border = BorderStroke(1.dp, CardBorder),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "CHRONO-LOG TIMELINE",
                        color = CyberWhite,
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = FontFamily.Monospace,
                        letterSpacing = 1.sp
                    )
                    IconButton(
                        onClick = { viewModel.clearHistory() },
                        modifier = Modifier.size(24.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.DeleteSweep,
                            contentDescription = "Clear Log",
                            tint = Color.Gray,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                if (logHistory.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(80.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            "No activity logs recorded. Wave or speak to trigger.",
                            color = Color.Gray,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(180.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        logHistory.forEach { log ->
                            LogItemRow(log = log)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun LogItemRow(log: HandsFreeLog) {
    val formatter = remember { SimpleDateFormat("HH:mm:ss", Locale.getDefault()) }
    val timeString = formatter.format(Date(log.timestamp))

    val (badgeColor, badgeLabel) = when (log.type.uppercase()) {
        "VOICE" -> CyberTeal to "VOICE"
        "GESTURE" -> CyberLaserCoral to "WAVE"
        "SYSTEM" -> CyberPurple to "SYS"
        else -> Color.Gray to log.type
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(6.dp))
            .background(CyberBlack.copy(alpha = 0.5f))
            .padding(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = timeString,
            color = Color.DarkGray,
            style = MaterialTheme.typography.labelSmall,
            fontFamily = FontFamily.Monospace,
            modifier = Modifier.padding(end = 6.dp)
        )

        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(4.dp))
                .background(badgeColor.copy(alpha = 0.15f))
                .border(0.5.dp, badgeColor, RoundedCornerShape(4.dp))
                .padding(horizontal = 4.dp, vertical = 2.dp)
        ) {
            Text(
                text = badgeLabel,
                color = badgeColor,
                style = MaterialTheme.typography.labelSmall,
                fontFamily = FontFamily.Monospace,
                fontSize = 8.sp,
                fontWeight = FontWeight.Bold
            )
        }

        Spacer(modifier = Modifier.width(8.dp))

        Text(
            text = log.message,
            color = Color.LightGray,
            style = MaterialTheme.typography.bodySmall,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

// Custom Draw Wave Chart
@Composable
fun GestureWaveChart(
    motionAmp: Float,
    threshold: Float,
    modifier: Modifier = Modifier
) {
    // Keep a running buffer of samples using recomposition keying
    val samples = remember { mutableStateListOf<Float>() }

    // Add new amplitude sample, pruning old
    LaunchedEffect(motionAmp) {
        samples.add(motionAmp)
        if (samples.size > 40) {
            samples.removeAt(0)
        }
    }

    Canvas(modifier = modifier) {
        val width = size.width
        val height = size.height

        // Draw guideline threshold
        val threshY = height - (threshold / 50f * height)
        drawLine(
            color = CyberLaserCoral.copy(alpha = 0.6f),
            start = Offset(0f, threshY),
            end = Offset(width, threshY),
            strokeWidth = 2f,
            pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(10f, 10f), 0f)
        )

        // Draw grid
        val lines = 4
        for (i in 1..lines) {
            val y = height * (i.toFloat() / (lines + 1))
            drawLine(
                color = Color.DarkGray.copy(alpha = 0.2f),
                start = Offset(0f, y),
                end = Offset(width, y),
                strokeWidth = 1f
            )
        }

        if (samples.size > 1) {
            val path = Path()
            val dx = width / 40f
            
            samples.forEachIndexed { index, sample ->
                val x = index * dx
                val normVal = (sample / 50f).coerceIn(0f, 1f)
                val y = height - (normVal * height)

                if (index == 0) {
                    path.moveTo(x, y)
                } else {
                    path.lineTo(x, y)
                }
            }

            drawPath(
                path = path,
                color = CyberTeal,
                style = Stroke(width = 4f, cap = StrokeCap.Round)
            )

            // Draw shadow under the wave line
            val shadowPath = Path().apply {
                addPath(path)
                lineTo((samples.size - 1) * dx, height)
                lineTo(0f, height)
                close()
            }
            drawPath(
                path = shadowPath,
                brush = Brush.verticalGradient(
                    colors = listOf(CyberTeal.copy(alpha = 0.25f), Color.Transparent)
                )
            )
        }
    }
}

@Composable
fun VolumeMeter(normVolume: Float, isListening: Boolean) {
    val barScale by animateFloatAsState(
        targetValue = if (isListening) normVolume else 0.05f,
        animationSpec = spring(stiffness = Spring.StiffnessLow),
        label = "MicrophoneVolumeMeterScale"
    )

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Mic Gain Monitor", color = Color.Gray, style = MaterialTheme.typography.labelSmall)
            Text(
                "${(barScale * 100).toInt()}%",
                color = if (barScale > 0.7f) CyberLaserCoral else CyberTeal,
                style = MaterialTheme.typography.labelSmall,
                fontFamily = FontFamily.Monospace
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(CircleShape)
                .background(Color.Gray.copy(alpha = 0.2f))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(barScale)
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(CyberTeal, CyberLaserCoral)
                        )
                    )
            )
        }
    }
}

@Composable
fun HUDOverlay(isScanning: Boolean) {
    val rotation = rememberInfiniteTransition(label = "RadarScannerRotation")
    val angle by rotation.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(4000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "angle"
    )

    Box(modifier = Modifier.fillMaxSize()) {
        // Futuristic corner brackets
        Canvas(modifier = Modifier.fillMaxSize()) {
            val d = 16.dp.toPx()
            val w = size.width
            val h = size.height

            // Top Left Bracket
            val tlPath = Path().apply {
                moveTo(d, 0f)
                lineTo(0f, 0f)
                lineTo(0f, d)
            }
            drawPath(tlPath, color = CyberTeal, style = Stroke(width = 4f))

            // Bottom Right Bracket
            val brPath = Path().apply {
                moveTo(w - d, h)
                lineTo(w, h)
                lineTo(w, h - d)
            }
            drawPath(brPath, color = CyberTeal, style = Stroke(width = 4f))
        }

        if (isScanning) {
            // Spinning HUD element
            Box(
                modifier = Modifier
                    .size(90.dp)
                    .align(Alignment.Center)
                    .rotate(angle)
                    .border(1.5.dp, CyberTeal.copy(alpha = 0.4f), CircleShape)
            ) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(CyberTeal)
                        .align(Alignment.TopCenter)
                )
            }

            // Radar laser pulsing dots
            val pulse = rememberInfiniteTransition(label = "BeamLensPulse")
            val pScale by pulse.animateFloat(
                initialValue = 0.8f,
                targetValue = 1.3f,
                animationSpec = infiniteRepeatable(
                    animation = tween(1500, easing = FastOutSlowInEasing),
                    repeatMode = RepeatMode.Reverse
                ),
                label = "pulse"
            )

            Box(
                modifier = Modifier
                    .size(16.dp)
                    .scale(pScale)
                    .clip(CircleShape)
                    .background(CyberLaserCoral.copy(alpha = 0.4f))
                    .align(Alignment.Center)
            )
            Box(
                modifier = Modifier
                    .size(4.dp)
                    .clip(CircleShape)
                    .background(CyberLaserCoral)
                    .align(Alignment.Center)
            )
        }
    }
}

// ==========================================
// Tab 1: THE VIRTUAL MOBILE PLAYGROUND
// ==========================================
@Composable
fun PlaygroundTab(
    viewModel: HandsFreeViewModel,
    listState: androidx.compose.foundation.lazy.LazyListState,
    activePage: Int,
    isTorchActive: Boolean
) {
    // Simulated chat speech messages
    val transcript by viewModel.lastTranscription.collectAsStateWithLifecycle()
    val chatMessages = remember {
        mutableStateListOf(
            Pair("Neolink Assistant", "Greetings from Hands-Free link! How can I assist you without touch today? Try saying 'scroll down' to browse, or 'flashlight' to activate the lens."),
            Pair("Neolink Assistant", "You can wave left or right in front of the camera to toggle list items programmatically! Try it.")
        )
    }

    // Capture "type hello" voice texting
    LaunchedEffect(transcript) {
        if (transcript.isNotEmpty()) {
            val cleanStr = transcript.lowercase()
            if (cleanStr.contains("chat") || cleanStr.contains("send") || cleanStr.contains("type")) {
                chatMessages.add(Pair("User", transcript))
                delay(800)
                chatMessages.add(Pair("Neolink Assistant", "Acknowledged hands-free transmission: \"$transcript\". Executing background task process..."))
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Hands Free Playground Deck Board
        Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text(
                    text = "VIRTUAL MOBILE INTERFACE",
                    color = CyberWhite,
                    style = MaterialTheme.typography.titleMedium,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Scroll down/up by waving front of HUD Lens",
                    color = CyberWhite.copy(alpha = 0.7f),
                    style = MaterialTheme.typography.bodySmall
                )
            }

            // Virtual Simulated Phone indicators
            Card(
                colors = CardDefaults.cardColors(containerColor = if (isTorchActive) CyberLaserCoral.copy(alpha = 0.15f) else Color.DarkGray.copy(alpha = 0.2f)),
                border = BorderStroke(1.dp, if (isTorchActive) CyberLaserCoral else GrayBorder),
                shape = RoundedCornerShape(8.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = if (isTorchActive) Icons.Filled.Lightbulb else Icons.Filled.LightbulbCircle,
                        contentDescription = "Simulated Light",
                        tint = if (isTorchActive) CyberTeal else Color.Gray,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = if (isTorchActive) "LED: ON" else "LED: OFF",
                        color = if (isTorchActive) CyberTeal else Color.Gray,
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        // Virtual Simulated Phone Shell Canvas container!
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(24.dp))
                .border(2.dp, CardBorder, RoundedCornerShape(24.dp))
                .background(CyberBlack)
        ) {
            // LazyColumn scrolling playground list representing simulated phone scrollables
            val dummyNewsFeed = remember {
                listOf(
                    FeedItem("Holographic News Deck", "SpaceX launches hands-free spacecraft guidance system", Icons.Filled.RocketLaunch, CyberPurple),
                    FeedItem("Cyber Security Weekly", "On-device camera gestures bypass traditional biometric targets", Icons.Filled.Security, CyberTeal),
                    FeedItem("Neo-Medical Digest", "Surgeons use no-touch camera navigation to browse MRI frames", Icons.Filled.Medication, CyberLaserCoral),
                    FeedItem("Automotive Hub", "New electric vehicles support gestures to dismiss calls", Icons.Filled.DirectionsCar, CyberTeal),
                    FeedItem("Smart Home Hub", "Voice shortcut triggers dim lights perfectly at night", Icons.Filled.Home, CyberPurple),
                    FeedItem("Scientific Review", "Luminance-difference algorithms allow 100% offline edge tracking", Icons.Filled.LightMode, CyberTeal),
                    FeedItem("Tech Journal", "Waving gestures: why accessibility is leading UI breakthroughs", Icons.Filled.AccessibilityNew, CyberLaserCoral),
                    FeedItem("Meteorology Satellite", "Severe storms spotted. Control climate hubs by hands-free panels", Icons.Filled.Cloud, CyberPurple),
                    FeedItem("Infinite Horizon", "Virtual environment controls with real-time audio volume trackers", Icons.Filled.VolumeUp, CyberTeal),
                    FeedItem("Final Terminal Pulse", "System calibration and setup completed without manual touch", Icons.Filled.CheckCircle, CyberLaserCoral)
                )
            }

            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(12.dp)
                    .testTag("playground_feed"),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item {
                    // Quick simulated app bar inside phone
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(CyberGrayDeep)
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            "NEOCHAT PORTABLE",
                            color = CyberTeal,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace
                        )
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(CyberTeal)
                        )
                    }
                }

                item {
                    // Chat thread section inside virtual screen
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(CyberGrayDeep)
                            .padding(12.dp)
                    ) {
                        Text(
                            text = "SMART MESSAGING MODULE",
                            color = Color.Gray,
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace,
                            modifier = Modifier.padding(bottom = 8.dp)
                        )
                        Column(
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.heightIn(max = 130.dp).verticalScroll(rememberScrollState())
                        ) {
                            chatMessages.forEach { msg ->
                                val isMe = msg.first == "User"
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = if (isMe) 24.dp else 0.dp, end = if (isMe) 0.dp else 24.dp),
                                    contentAlignment = if (isMe) Alignment.CenterEnd else Alignment.CenterStart
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .clip(
                                                RoundedCornerShape(
                                                    topStart = 12.dp,
                                                    topEnd = 12.dp,
                                                    bottomStart = if (isMe) 12.dp else 0.dp,
                                                    bottomEnd = if (isMe) 0.dp else 12.dp
                                                )
                                            )
                                            .background(if (isMe) CyberTeal.copy(alpha = 0.25f) else Color.DarkGray.copy(alpha = 0.4f))
                                            .border(
                                                width = 0.5.dp,
                                                color = if (isMe) CyberTeal else CardBorder,
                                                shape = RoundedCornerShape(
                                                    topStart = 12.dp,
                                                    topEnd = 12.dp,
                                                    bottomStart = if (isMe) 12.dp else 0.dp,
                                                    bottomEnd = if (isMe) 0.dp else 12.dp
                                                )
                                            )
                                            .padding(8.dp)
                                    ) {
                                        Column {
                                            Text(
                                                text = msg.first,
                                                color = if (isMe) CyberTeal else Color.LightGray,
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 8.sp,
                                                fontFamily = FontFamily.Monospace
                                            )
                                            Text(
                                                text = msg.second,
                                                color = Color.White,
                                                style = MaterialTheme.typography.bodySmall,
                                                fontSize = 11.sp
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                item {
                    Text(
                        "BROWSER NEWS FEED",
                        color = Color.Gray,
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = FontFamily.Monospace,
                        modifier = Modifier.padding(top = 10.dp, bottom = 4.dp)
                    )
                }

                items(dummyNewsFeed) { feed ->
                    FeedCard(feed = feed)
                }
            }

            // Downward glowing scroll indicators overlaid on top!
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(60.dp)
                    .align(Alignment.BottomCenter)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Transparent, CyberBlack.copy(alpha = 0.9f))
                        )
                    ),
                contentAlignment = Alignment.BottomCenter
            ) {
                Row(
                    modifier = Modifier.padding(bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Filled.KeyboardArrowDown,
                        contentDescription = "Scroll arrow",
                        tint = CyberTeal,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        "Wave Left/Right to slide",
                        color = CyberTeal,
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

data class FeedItem(
    val category: String,
    val title: String,
    val icon: androidx.compose.ui.graphics.vector.ImageVector,
    val tint: Color
)

@Composable
fun FeedCard(feed: FeedItem) {
    Card(
        colors = CardDefaults.cardColors(containerColor = CyberGrayDeep),
        border = BorderStroke(1.dp, CardBorder),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(feed.tint.copy(alpha = 0.15f))
                    .border(1.dp, feed.tint.copy(alpha = 0.5f), RoundedCornerShape(8.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = feed.icon,
                    contentDescription = null,
                    tint = feed.tint,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column {
                Text(
                    text = feed.category.uppercase(),
                    color = feed.tint,
                    style = MaterialTheme.typography.labelSmall,
                    fontSize = 9.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = feed.title,
                    color = Color.White,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

// ==========================================
// Tab 2: SHORTCUTS & CALIBRATION ENGINE
// ==========================================
@Composable
fun ShortcutsCalibrationTab(
    viewModel: HandsFreeViewModel
) {
    val sensitivity by viewModel.gestureSensitivity.collectAsStateWithLifecycle()
    val triggersList by viewModel.voiceTriggers.collectAsStateWithLifecycle()

    var inputPhrase by remember { mutableStateOf("") }
    var inputAction by remember { mutableStateOf("SCROLL_DOWN") }

    val availableActions = listOf(
        "SCROLL_DOWN" to "Scroll Interface Down (Wave Left)",
        "SCROLL_UP" to "Scroll Interface Up (Wave Right)",
        "NAV_NEXT" to "Go to Next Deck",
        "BACK" to "Navigate Back",
        "TOGGLE_FLASHLIGHT" to "Simulate Camera Torch",
        "GO_HOME" to "Reset Viewport to Top"
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Column {
            Text(
                text = "CALIBRATION & KEY-MAPS",
                color = CyberTeal,
                style = MaterialTheme.typography.titleMedium,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp
            )
            Text(
                text = "Tune the camera detection levels and add speech keywords.",
                color = Color.LightGray.copy(alpha = 0.7f),
                style = MaterialTheme.typography.bodySmall
            )
        }

        // CALIBRATION CARD (SENSITIVITY SLIDER)
        Card(
            colors = CardDefaults.cardColors(containerColor = CyberGrayCard),
            border = BorderStroke(1.dp, CardBorder),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "CAMERA GESTURE ACCURACY TUNE",
                        color = CyberWhite,
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = FontFamily.Monospace,
                        letterSpacing = 0.5.sp
                    )

                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(CyberTeal.copy(alpha = 0.2f))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = "${sensitivity.toInt()}%",
                            color = CyberTeal,
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                Slider(
                    value = sensitivity,
                    onValueChange = { viewModel.updateGestureSensitivity(it) },
                    valueRange = 10f..95f,
                    colors = SliderDefaults.colors(
                        thumbColor = CyberTeal,
                        activeTrackColor = CyberTeal,
                        inactiveTrackColor = Color.DarkGray
                    ),
                    modifier = Modifier.testTag("sensitivity_slider")
                )

                Spacer(modifier = Modifier.height(4.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Strict Threshold (Muted)", color = Color.Gray, style = MaterialTheme.typography.labelSmall)
                    Text("Light Waves (Hyper)", color = Color.Gray, style = MaterialTheme.typography.labelSmall)
                }

                Spacer(modifier = Modifier.height(8.dp))

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(CyberBlack)
                        .padding(8.dp)
                ) {
                    Text(
                        text = if (sensitivity > 75) {
                            "★ High Sensitivity: Fits calm rooms. Extremely light waving or small hand motion triggers navigations instantly."
                        } else if (sensitivity < 40) {
                            "★ Low Sensitivity: Fits bright, busy rooms. Requires full, rapid hands swipes directly across the lens to register."
                        } else {
                            "★ Standard Sensitivity: Standard balanced capture. Responds gracefully to deliberate palm sweeps at 30cm distance."
                        },
                        color = Color.LightGray.copy(alpha = 0.9f),
                        style = MaterialTheme.typography.bodySmall,
                        fontSize = 11.sp
                    )
                }
            }
        }

        // TRIGGER FORMULARY
        Card(
            colors = CardDefaults.cardColors(containerColor = CyberGrayCard),
            border = BorderStroke(1.dp, CardBorder),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    "CREATE CUSTOM VOICE TRIGGERS",
                    color = CyberWhite,
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = FontFamily.Monospace,
                    modifier = Modifier.padding(bottom = 12.dp)
                )

                OutlinedTextField(
                    value = inputPhrase,
                    onValueChange = { inputPhrase = it },
                    label = { Text("Spoken Word or Command Phrase") },
                    placeholder = { Text("e.g. 'go down', 'make bright'") },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = CyberTeal,
                        unfocusedBorderColor = GrayBorder,
                        focusedLabelColor = CyberTeal,
                        focusedTextColor = CyberWhite,
                        unfocusedTextColor = CyberWhite
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("phrase_input"),
                    shape = RoundedCornerShape(12.dp),
                    maxLines = 1
                )

                Spacer(modifier = Modifier.height(12.dp))

                Text(
                    "Assign Action Target Signal:",
                    color = Color.LightGray,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(bottom = 6.dp)
                )

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(CyberBlack)
                        .padding(4.dp)
                ) {
                    availableActions.forEach { action ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { inputAction = action.first }
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = inputAction == action.first,
                                onClick = { inputAction = action.first },
                                colors = RadioButtonDefaults.colors(
                                    selectedColor = CyberTeal,
                                    unselectedColor = Color.Gray
                                )
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text(
                                    action.first,
                                    color = CyberWhite,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontFamily = FontFamily.Monospace
                                )
                                Text(
                                    action.second,
                                    color = Color.Gray,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontSize = 11.sp
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                Button(
                    onClick = {
                        if (inputPhrase.isNotBlank()) {
                            viewModel.addCustomVoiceTrigger(inputPhrase, inputAction)
                            inputPhrase = ""
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("save_trigger_btn"),
                    colors = ButtonDefaults.buttonColors(containerColor = CyberTeal)
                ) {
                    Icon(imageVector = Icons.Filled.Add, contentDescription = "Add", tint = CyberBlack)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Bind Custom Trigger Word", color = CyberBlack, fontWeight = FontWeight.Bold)
                }
            }
        }

        // TRIGGER SHORTCUTS CORPUS
        Card(
            colors = CardDefaults.cardColors(containerColor = CyberGrayCard),
            border = BorderStroke(1.dp, CardBorder),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    "TRIGGERS DICTIONARY LIBRARY",
                    color = Color.White,
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = FontFamily.Monospace,
                    modifier = Modifier.padding(bottom = 12.dp)
                )

                if (triggersList.isEmpty()) {
                    Text(
                        "Updating dictionaries...",
                        color = Color.Gray,
                        style = MaterialTheme.typography.bodyMedium
                    )
                } else {
                    triggersList.forEach { trigger ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(CyberBlack.copy(alpha = 0.4f))
                                .padding(horizontal = 10.dp, vertical = 8.dp)
                                .padding(bottom = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = trigger.phrase,
                                        color = CyberTeal,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.Bold
                                    )
                                    if (!trigger.isCustom) {
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(4.dp))
                                                .background(Color.DarkGray.copy(alpha = 0.5f))
                                                .padding(horizontal = 4.dp, vertical = 1.dp)
                                        ) {
                                            Text(
                                                "SYSTEM",
                                                color = Color.Gray,
                                                fontSize = 8.sp,
                                                fontFamily = FontFamily.Monospace
                                            )
                                        }
                                    }
                                }
                                Text(
                                    text = "➔ Executes ${trigger.mappedAction}",
                                    color = Color.LightGray,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontSize = 11.sp
                                )
                            }

                            if (trigger.isCustom) {
                                IconButton(
                                    onClick = { viewModel.removeVoiceTrigger(trigger.id) },
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Delete,
                                        contentDescription = "Delete Trigger",
                                        tint = CyberLaserCoral.copy(alpha = 0.8f),
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
