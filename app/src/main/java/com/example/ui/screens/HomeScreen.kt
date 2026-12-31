package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DoNotTouch
import androidx.compose.material.icons.filled.Gamepad
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Style
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Badge
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Loop
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import com.example.model.ButtonId
import com.example.model.ControllerProfile
import com.example.model.ControllerType
import com.example.model.ControllerUiStyle
import com.example.model.DpadMode
import com.example.ui.components.AfkKeyPickerDialog
import com.example.ui.components.CustomInputSurface
import com.example.ui.components.RetroPhoneSurface
import com.example.ui.components.RokuRemoteSurface
import com.example.ui.components.SaveLayoutDialog
import com.example.ui.components.VirtualControllerSurface
import com.example.viewmodel.ControllerViewModel

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun HomeScreen(
    viewModel: ControllerViewModel,
    onNavigateStudio: () -> Unit,
    onNavigateSettings: () -> Unit = {},
    onNavigateBrowser: () -> Unit = {}
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val shizukuState by viewModel.shizukuState.collectAsState()
    val settings by viewModel.settings.collectAsState()
    val macroState by viewModel.macroState.collectAsState()
    val geminiState by viewModel.geminiState.collectAsState()
    val pcControls by viewModel.pcControls.collectAsState()
    val kbmControls by viewModel.kbmControls.collectAsState()
    val gamepadLayouts by viewModel.gamepadLayouts.collectAsState()
    val savedLayouts by viewModel.savedLayouts.collectAsState()
    val activeProfile = remember(settings.type) { ControllerProfile.forType(settings.type) }

    var hasOverlayPermission by remember { mutableStateOf(Settings.canDrawOverlays(context)) }
    var launchAfterGrant by remember { mutableStateOf(false) }
    var showAfkKeyPicker by remember { mutableStateOf(false) }
    var showSaveLayoutDialog by remember { mutableStateOf(false) }

    // Refresh Shizuku & overlay state automatically when returning from Shizuku app or Settings
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshShizukuStatus()
                hasOverlayPermission = Settings.canDrawOverlays(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        viewModel.startOverlayService()
    }

    val overlayPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        hasOverlayPermission = Settings.canDrawOverlays(context)
        if (hasOverlayPermission && launchAfterGrant) {
            launchAfterGrant = false
            viewModel.startOverlayService()
        }
    }

    fun startOverlayWithChecks() {
        hasOverlayPermission = Settings.canDrawOverlays(context)
        if (!hasOverlayPermission) {
            launchAfterGrant = true
            val intent = Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:${context.packageName}")
            )
            overlayPermissionLauncher.launch(intent)
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            viewModel.startOverlayService()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.Gamepad,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = "VirtController",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    titleContentColor = MaterialTheme.colorScheme.onSurface
                ),
                actions = {
                    IconButton(
                        onClick = {
                            viewModel.refreshShizukuStatus()
                            hasOverlayPermission = Settings.canDrawOverlays(context)
                        },
                        modifier = Modifier.testTag("refresh_status_button")
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = "Refresh status")
                    }
                    IconButton(
                        onClick = onNavigateSettings,
                        modifier = Modifier.testTag("open_settings_button")
                    ) {
                        Icon(Icons.Default.Settings, contentDescription = "Open settings")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // === QUICK ACTIONS BAR (Settings, Desktop Site, Macro REC, Gemini AI) ===
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onNavigateSettings,
                    modifier = Modifier.testTag("quick_settings_button")
                ) {
                    Icon(Icons.Default.Settings, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Settings")
                }
                OutlinedButton(
                    onClick = onNavigateBrowser,
                    modifier = Modifier.testTag("quick_browser_button")
                ) {
                    Icon(Icons.Default.Language, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Desktop Site")
                }
                OutlinedButton(
                    onClick = { viewModel.toggleMacroRecording() },
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = if (macroState.isRecording) Color(0xFFFF5252) else MaterialTheme.colorScheme.primary
                    ),
                    modifier = Modifier.testTag("quick_macro_rec_button")
                ) {
                    Icon(
                        if (macroState.isRecording) Icons.Default.Stop else Icons.Default.FiberManualRecord,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (macroState.isRecording) "Stop Rec (${macroState.recordedEventCount})" else "Rec Loop")
                }
                OutlinedButton(
                    onClick = { viewModel.geminiToggleControl() },
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = if (geminiState.isRunning) Color(0xFFFF5252) else MaterialTheme.colorScheme.primary
                    ),
                    modifier = Modifier.testTag("quick_gemini_toggle_button")
                ) {
                    Icon(
                        if (geminiState.isRunning) Icons.Default.Stop else Icons.Default.SmartToy,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (geminiState.isRunning) "Stop AI" else "AI Play")
                }
                OutlinedButton(
                    onClick = { viewModel.geminiToggleAsk() },
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = if (geminiState.isAsking) Color(0xFFFF5252) else MaterialTheme.colorScheme.primary
                    ),
                    modifier = Modifier.testTag("quick_gemini_ask_button")
                ) {
                    Icon(
                        if (geminiState.isAsking) Icons.Default.Stop else Icons.Default.SmartToy,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (geminiState.isAsking) "Stop Ask" else "Ask Gemini")
                }
            }

            // === NEW FEATURES QUICK ACCESS CARD (visible right on Home) ===
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                shape = RoundedCornerShape(20.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "D-Pad, Browser, Macros & Gemini",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        IconButton(
                            onClick = onNavigateSettings,
                            modifier = Modifier.testTag("card_open_settings_gear")
                        ) {
                            Icon(Icons.Default.Settings, contentDescription = "Open all settings")
                        }
                    }

                    // D-Pad Mode quick switch
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = settings.dpadMode == DpadMode.BUTTONS,
                            onClick = { viewModel.setDpadMode(DpadMode.BUTTONS) },
                            label = { Text("Button D-Pad", fontSize = 12.sp) },
                            modifier = Modifier.testTag("home_dpad_buttons_chip")
                        )
                        FilterChip(
                            selected = settings.dpadMode == DpadMode.CONNECTED_SWIPE,
                            onClick = { viewModel.setDpadMode(DpadMode.CONNECTED_SWIPE) },
                            label = { Text("Swipe D-Pad", fontSize = 12.sp) },
                            modifier = Modifier.testTag("home_dpad_swipe_chip")
                        )
                    }

                    // Desktop Browser + TAB Focus + Macro Loop
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = onNavigateBrowser,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("home_open_browser_button")
                        ) {
                            Icon(Icons.Default.Language, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Desktop Site", fontSize = 12.sp)
                        }
                        OutlinedButton(
                            onClick = { viewModel.sendTabFocusKey() },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("home_tab_focus_button")
                        ) {
                            Text("TAB Focus", fontSize = 12.sp)
                        }
                    }

                    // Macro recorder quick status & controls
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { viewModel.toggleMacroRecording() },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (macroState.isRecording) Color(0xFFD32F2F) else MaterialTheme.colorScheme.primary
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("home_macro_rec_button")
                        ) {
                            Icon(
                                if (macroState.isRecording) Icons.Default.Stop else Icons.Default.FiberManualRecord,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (macroState.isRecording) "Stop (${macroState.recordedEventCount})" else "Rec Macro", fontSize = 12.sp)
                        }
                        OutlinedButton(
                            onClick = {
                                if (macroState.isPlaying) viewModel.stopMacroPlayback()
                                else viewModel.playSelectedMacro(loop = true)
                            },
                            enabled = macroState.isPlaying || macroState.macros.isNotEmpty(),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("home_macro_loop_button")
                        ) {
                            Icon(
                                if (macroState.isPlaying) Icons.Default.Stop else Icons.Default.Loop,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (macroState.isPlaying) "Stop Loop" else "Play Loop", fontSize = 12.sp)
                        }
                    }

                    // Gemini AI quick Take Control, Ask Gemini & Stop
                    Text(
                        text = if (settings.geminiApiKey.isBlank()) {
                            "Gemini AI: Add your own API key in Settings (API not included)"
                        } else {
                            "Gemini AI: ${geminiState.status}"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { viewModel.geminiTakeControl() },
                            enabled = !geminiState.isRunning,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("home_gemini_take_control_button")
                        ) {
                            Text("Take Control", fontSize = 12.sp)
                        }
                        OutlinedButton(
                            onClick = { viewModel.geminiAskWhatToDo() },
                            enabled = !geminiState.isAsking,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("home_gemini_ask_button")
                        ) {
                            Text("Ask Gemini", fontSize = 12.sp)
                        }
                        OutlinedButton(
                            onClick = { viewModel.geminiStopControl() },
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFFF5252)),
                            modifier = Modifier.testTag("home_gemini_stop_button")
                        ) {
                            Text("Stop", fontSize = 12.sp)
                        }
                    }
                    if (geminiState.lastAdvice.isNotEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.7f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "Gemini says: ${geminiState.lastAdvice}",
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }
                }
            }

            // === SHIZUKU STATUS & PERMISSION CARD ===
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                shape = RoundedCornerShape(20.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = when {
                                    shizukuState.isAuthorized -> Icons.Default.CheckCircle
                                    shizukuState.isBinderAlive -> Icons.Default.Security
                                    else -> Icons.Default.Warning
                                },
                                contentDescription = "Shizuku status",
                                tint = when {
                                    shizukuState.isAuthorized -> Color(0xFF00E676)
                                    shizukuState.isBinderAlive -> Color(0xFFFFB74D)
                                    else -> Color(0xFFFF5252)
                                }
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Shizuku Bridge",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Badge(
                            containerColor = when {
                                shizukuState.isAuthorized -> Color(0xFF00E676).copy(alpha = 0.2f)
                                shizukuState.isBinderAlive -> Color(0xFFFFB74D).copy(alpha = 0.2f)
                                else -> Color(0xFFFF5252).copy(alpha = 0.2f)
                            }
                        ) {
                            Text(
                                text = when {
                                    shizukuState.isAuthorized -> "Authorized v${shizukuState.version}"
                                    shizukuState.isBinderAlive -> "Running v${shizukuState.version}"
                                    shizukuState.isInstalled -> "Not Running"
                                    else -> "Not Installed"
                                },
                                color = when {
                                    shizukuState.isAuthorized -> Color(0xFF00E676)
                                    shizukuState.isBinderAlive -> Color(0xFFFFB74D)
                                    else -> Color(0xFFFF5252)
                                },
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = shizukuState.statusMessage,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        when {
                            !shizukuState.isBinderAlive && shizukuState.isInstalled -> {
                                Button(
                                    onClick = { viewModel.openShizukuApp(context) },
                                    modifier = Modifier.testTag("open_shizuku_button")
                                ) {
                                    Icon(
                                        Icons.AutoMirrored.Filled.OpenInNew,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Open Shizuku")
                                }
                            }
                            !shizukuState.isAuthorized -> {
                                Button(
                                    onClick = { viewModel.requestShizukuPermission() },
                                    modifier = Modifier.testTag("request_shizuku_button")
                                ) {
                                    Icon(
                                        Icons.Default.Security,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Grant Shizuku")
                                }
                            }
                        }
                        OutlinedButton(
                            onClick = { viewModel.refreshShizukuStatus() },
                            modifier = Modifier.testTag("check_shizuku_button")
                        ) {
                            Text("Refresh")
                        }
                    }

                    if (shizukuState.isAuthorized) {
                        Spacer(modifier = Modifier.height(12.dp))
                        val isUhid = shizukuState.backend == com.example.shizuku.GamepadBackend.UHID_HARDWARE
                        val isConnected = shizukuState.backend != com.example.shizuku.GamepadBackend.DISCONNECTED
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Virtual Device: ${shizukuState.backend.label}",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (isUhid) Color(0xFF00E676) else Color(0xFFFFD180)
                                )
                                val deviceText = if (shizukuState.detectedGamepads.isEmpty()) {
                                    "No hardware/virtual gamepad, keyboard, or mouse currently listed by Android."
                                } else {
                                    "Detected: " + shizukuState.detectedGamepads.joinToString { "${it.kind}: ${it.name} (#${it.id})" }
                                }
                                Text(
                                    text = deviceText,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            if (isConnected) {
                                OutlinedButton(
                                    onClick = { viewModel.disconnectVirtualController() },
                                    modifier = Modifier.testTag("disconnect_controller_button")
                                ) {
                                    Text("Disconnect")
                                }
                            } else {
                                Button(
                                    onClick = { viewModel.connectVirtualController() },
                                    modifier = Modifier.testTag("connect_controller_button")
                                ) {
                                    Text("Connect")
                                }
                            }
                        }
                    }
                }
            }

            // === LIVE LAYOUT PREVIEW (XBOX / PS / SWITCH / PC / KB&M) ===
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Controller Layout",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ControllerType.entries.forEach { type ->
                        FilterChip(
                            selected = settings.type == type,
                            onClick = { viewModel.selectControllerType(type) },
                            label = { Text(type.shortName, maxLines = 1) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primary,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            modifier = Modifier.testTag("layout_chip_${type.name.lowercase()}")
                        )
                    }
                }

                // Miniature live interactive preview
                val isVerticalMode = settings.type == ControllerType.ROKU_REMOTE ||
                    settings.type == ControllerType.RETRO_PHONE
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(if (isVerticalMode) 1.25f else 2.15f)
                        .clip(RoundedCornerShape(18.dp))
                        .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(18.dp))
                ) {
                    when (settings.type) {
                        ControllerType.ROKU_REMOTE -> {
                            RokuRemoteSurface(
                                opacity = settings.opacity,
                                scale = 0.85f,
                                backgroundColor = Color.Black,
                                onActionPress = { t, k, l -> viewModel.handleActionPress(t, k, l) },
                                onActionRelease = { t, k, l -> viewModel.handleActionRelease(t, k, l) }
                            )
                        }
                        ControllerType.RETRO_PHONE -> {
                            RetroPhoneSurface(
                                opacity = settings.opacity,
                                scale = 0.85f,
                                backgroundColor = Color.Black,
                                onActionPress = { t, k, l -> viewModel.handleActionPress(t, k, l) },
                                onActionRelease = { t, k, l -> viewModel.handleActionRelease(t, k, l) }
                            )
                        }
                        ControllerType.PC, ControllerType.KEYBOARD_MOUSE -> {
                            val isPc = settings.type == ControllerType.PC
                            CustomInputSurface(
                                items = if (isPc) pcControls else kbmControls,
                                opacity = settings.opacity,
                                scale = 0.72f,
                                mouseSensitivity = settings.mouseSensitivity,
                                backgroundColor = Color.Black,
                                showEmptyMouseHint = !isPc,
                                uiStyle = settings.uiStyle,
                                onActionPress = { t, k, l -> viewModel.handleActionPress(t, k, l) },
                                onActionRelease = { t, k, l -> viewModel.handleActionRelease(t, k, l) },
                                onMouseMove = { dx, dy, mw, mh -> viewModel.sendMouseMove(dx, dy, mw, mh) },
                                onMouseClick = { b, p -> viewModel.sendMouseButton(b, p) },
                                onMouseScroll = { s -> viewModel.sendMouseScroll(s) },
                                onUpdateItem = { item -> viewModel.updateControl(isPc, item) },
                                onEditItem = {}
                            )
                        }
                        else -> {
                            VirtualControllerSurface(
                                profile = activeProfile,
                                opacity = settings.opacity,
                                scale = 0.85f,
                                backgroundColor = Color.Black,
                                uiStyle = settings.uiStyle,
                                dpadMode = settings.dpadMode,
                                hiddenButtonIds = settings.hiddenButtonIds,
                                layoutAdjustments = gamepadLayouts[settings.type].orEmpty(),
                                onButtonPress = { spec ->
                                    viewModel.setButtonPressed(spec.keyCode, true, spec.label)
                                },
                                onButtonRelease = { spec ->
                                    viewModel.setButtonPressed(spec.keyCode, false, spec.label)
                                },
                                onStickMove = { isLeft, x, y ->
                                    viewModel.updateAnalogStick(isLeft, x, y)
                                },
                                onStickRelease = { isLeft ->
                                    viewModel.releaseAnalogStick(isLeft)
                                }
                            )
                        }
                    }
                }

                val studioButtonLabel = when (settings.type) {
                    ControllerType.ROKU_REMOTE -> "Open Full-Screen Roku TV Remote"
                    ControllerType.RETRO_PHONE -> "Open Retro Phone Mode"
                    else -> "Open Full-Screen Controller (Landscape)"
                }

                Button(
                    onClick = onNavigateStudio,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("open_studio_button"),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Icon(Icons.Default.Gamepad, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(studioButtonLabel)
                }
            }

            // === SAVED CUSTOM LAYOUTS ===
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                shape = RoundedCornerShape(20.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Default.Bookmark,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Saved Custom Layouts",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Badge(
                            containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)
                        ) {
                            Text(
                                text = "${savedLayouts.size}",
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }

                    Text(
                        text = "Save your button positions, shapes, sizes, and labels for Xbox, PlayStation, Switch, PC, or Keyboard & Mouse and reload them anytime.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    OutlinedButton(
                        onClick = { showSaveLayoutDialog = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("save_current_layout_button")
                    ) {
                        Icon(
                            Icons.Default.Save,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Save Current Layout (${settings.type.shortName})")
                    }

                    if (savedLayouts.isEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.5f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    Icons.Default.Gamepad,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = "No saved layouts yet. Hold the center controller icon in full-screen or overlay mode to customize buttons, then save your setup here.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            savedLayouts.forEach { preset ->
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(start = 12.dp, top = 6.dp, bottom = 6.dp, end = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = preset.name,
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1
                                            )
                                            Spacer(modifier = Modifier.height(2.dp))
                                            Badge(
                                                containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                                            ) {
                                                Text(
                                                    text = preset.type.shortName,
                                                    fontSize = 10.sp,
                                                    color = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                                )
                                            }
                                        }
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Button(
                                                onClick = { viewModel.loadSavedLayout(preset.id) },
                                                modifier = Modifier.testTag("load_layout_${preset.id}")
                                            ) {
                                                Text("Load", fontSize = 12.sp)
                                            }
                                            IconButton(
                                                onClick = { viewModel.deleteSavedLayout(preset.id) },
                                                modifier = Modifier.testTag("delete_layout_${preset.id}")
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.Delete,
                                                    contentDescription = "Delete saved layout ${preset.name}",
                                                    tint = MaterialTheme.colorScheme.error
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

            // === FLOATING OVERLAY OVER GAMES ===
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                shape = RoundedCornerShape(20.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Default.Layers,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Overlay Over Other Apps",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        if (settings.overlayRunning) {
                            Badge(containerColor = Color(0xFF00E676).copy(alpha = 0.2f)) {
                                Text(
                                    "Active",
                                    color = Color(0xFF00E676),
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = if (hasOverlayPermission) {
                            "Draw your Gamepad, PC Mode, or customizable Keyboard & Mouse over any game."
                        } else {
                            "Grant 'Display over other apps' permission to show the virtual controller on top of games."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { startOverlayWithChecks() },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary
                            ),
                            modifier = Modifier.testTag("launch_overlay_button")
                        ) {
                            Icon(
                                Icons.Default.PlayArrow,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(if (hasOverlayPermission) "Launch Overlay" else "Allow & Launch")
                        }
                        if (settings.overlayRunning) {
                            OutlinedButton(
                                onClick = { viewModel.stopOverlayService() },
                                modifier = Modifier.testTag("stop_overlay_button")
                            ) {
                                Icon(
                                    Icons.Default.Stop,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Stop")
                            }
                        }
                    }
                }
            }

            // === SETTINGS: SPECIAL BUTTONS (TURBO, HOLD, AFK) & MOUSE ===
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                shape = RoundedCornerShape(20.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Default.Bolt,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Special Buttons & Mouse",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Text(
                        text = "Turn on optional T (Turbo), HOLD, and AFK auto-spam buttons on the controller.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Turbo (T) Button", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                            Text("Rapid-fires any held button", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(
                            checked = settings.enableTurboButton,
                            onCheckedChange = { viewModel.setEnableTurboButton(it) },
                            modifier = Modifier.testTag("switch_turbo_button")
                        )
                    }
                    if (settings.enableTurboButton) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Turbo Interval", style = MaterialTheme.typography.bodySmall)
                            Text("${settings.turboIntervalMs} ms", style = MaterialTheme.typography.bodySmall)
                        }
                        Slider(
                            value = settings.turboIntervalMs.toFloat(),
                            onValueChange = { viewModel.setTurboIntervalMs(it.toInt()) },
                            valueRange = 30f..500f
                        )
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Hold Button", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                            Text("Tap a button to lock it down until tapped again", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(
                            checked = settings.enableHoldButton,
                            onCheckedChange = { viewModel.setEnableHoldButton(it) },
                            modifier = Modifier.testTag("switch_hold_button")
                        )
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("AFK Auto-Spam Button", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                            Text("Repeatedly presses a chosen button with cooldown", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(
                            checked = settings.enableAfkButton,
                            onCheckedChange = { viewModel.setEnableAfkButton(it) },
                            modifier = Modifier.testTag("switch_afk_button")
                        )
                    }
                    if (settings.enableAfkButton) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Target Button: ${settings.afkTargetLabel}",
                                style = MaterialTheme.typography.bodyMedium
                            )
                            OutlinedButton(
                                onClick = { showAfkKeyPicker = true },
                                modifier = Modifier.testTag("pick_afk_target_button")
                            ) {
                                Text("Choose Key")
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("AFK Cooldown", style = MaterialTheme.typography.bodySmall)
                            Text(
                                text = if (settings.afkCooldownMs >= 1000) {
                                    "${String.format("%.1f", settings.afkCooldownMs / 1000f)} s"
                                } else {
                                    "${settings.afkCooldownMs} ms"
                                },
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        Slider(
                            value = settings.afkCooldownMs.toFloat(),
                            onValueChange = { viewModel.setAfkCooldownMs(it.toInt()) },
                            valueRange = 50f..10000f
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            listOf(
                                100 to "100ms",
                                250 to "250ms",
                                500 to "500ms",
                                1000 to "1s",
                                3000 to "3s",
                                5000 to "5s"
                            ).forEach { (ms, label) ->
                                FilterChip(
                                    selected = settings.afkCooldownMs == ms,
                                    onClick = { viewModel.setAfkCooldownMs(ms) },
                                    label = { Text(label, fontSize = 11.sp) }
                                )
                            }
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Mouse Sensitivity", style = MaterialTheme.typography.bodyMedium)
                        Text("${String.format("%.1f", settings.mouseSensitivity)}x", style = MaterialTheme.typography.bodyMedium)
                    }
                    Slider(
                        value = settings.mouseSensitivity,
                        onValueChange = { viewModel.setMouseSensitivity(it) },
                        valueRange = 0.3f..4.0f
                    )
                }
            }

            // === SETTINGS: TOUCH SCREEN OFF MODE ===
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                shape = RoundedCornerShape(20.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Default.DoNotTouch,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Touch Screen Off Mode",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Text(
                        text = "Swallows 100% of direct finger/stylus touches across the full screen (including status bar, nav bar, and multi-touch) and switches Android out of touch mode via Shizuku so apps only receive your virtual controller, keyboard, and trackpad mouse input. Tap NO TOUCH again, press a Volume or Power button, or tap Restore Touch in the notification to return to normal touch.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    val hasTouchscreenFeature = remember(context) {
                        context.packageManager.hasSystemFeature(PackageManager.FEATURE_TOUCHSCREEN)
                    }
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.65f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "Direct touch to apps",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = if (settings.touchScreenOffActive) "Blocked (0 events)" else "Normal",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (settings.touchScreenOffActive) Color(0xFF00E676) else MaterialTheme.colorScheme.onSurface
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "android.hardware.touchscreen",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = if (hasTouchscreenFeature) "Visible (OS read-only)" else "Hidden",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (hasTouchscreenFeature) Color(0xFFFFB74D) else Color(0xFF00E676)
                                )
                            }
                            Text(
                                text = "Android stores android.hardware.touchscreen in read-only system XML loaded at boot. Neither normal apps nor non-root Shizuku (shell) can hide that flag from other apps—only a root LSPosed/Magisk module can spoof it.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "Show NO TOUCH Button",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                "Displays the Touch Screen Off toggle below the center icon",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = settings.enableTouchOffButton,
                            onCheckedChange = { viewModel.setEnableTouchOffButton(it) },
                            modifier = Modifier.testTag("switch_touch_off_button")
                        )
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "Volume Button Restores Normal Touch",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                "Press Volume Up or Down anytime to exit Touch Off Mode",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = settings.volumeButtonRestoresTouch,
                            onCheckedChange = { viewModel.setVolumeButtonRestoresTouch(it) },
                            modifier = Modifier.testTag("switch_volume_restore_touch")
                        )
                    }
                }
            }

            // === TUNING CONTROLS ===
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                shape = RoundedCornerShape(20.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Opacity", style = MaterialTheme.typography.bodyMedium)
                        Text("${(settings.opacity * 100).toInt()}%", style = MaterialTheme.typography.bodyMedium)
                    }
                    Slider(
                        value = settings.opacity,
                        onValueChange = { viewModel.setOpacity(it) },
                        valueRange = 0.25f..1f
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Control Size", style = MaterialTheme.typography.bodyMedium)
                        Text("${(settings.scale * 100).toInt()}%", style = MaterialTheme.typography.bodyMedium)
                    }
                    Slider(
                        value = settings.scale,
                        onValueChange = { viewModel.setScale(it) },
                        valueRange = 0.75f..1.25f
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Haptic Feedback", style = MaterialTheme.typography.bodyMedium)
                        Switch(
                            checked = settings.hapticFeedback,
                            onCheckedChange = { viewModel.setHapticFeedback(it) }
                        )
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "Right Side of Screen as Right Stick",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                "Swipe anywhere on the open right half of the screen to aim the right stick",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = settings.rightSideAsRightStick,
                            onCheckedChange = { viewModel.setRightSideAsRightStick(it) },
                            modifier = Modifier.testTag("switch_right_side_stick")
                        )
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Default.Style,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Style",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Text(
                        text = settings.uiStyle.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        ControllerUiStyle.entries.forEach { style ->
                            FilterChip(
                                selected = settings.uiStyle == style,
                                onClick = { viewModel.setUiStyle(style) },
                                label = { Text(style.displayName, maxLines = 1) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primary,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                                ),
                                modifier = Modifier.testTag("style_chip_${style.name.lowercase()}")
                            )
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "Show Orange Settings Bubble",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                "Displays the floating orange settings button on the controller. You can drag it anywhere or hide it.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = settings.enableSettingsButton,
                            onCheckedChange = { viewModel.setEnableSettingsButton(it) },
                            modifier = Modifier.testTag("switch_settings_bubble")
                        )
                    }
                }
            }

            // === CONTROLLER BUTTON VISIBILITY (TOGGLE ON/OFF & SELECT ALL) ===
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                shape = RoundedCornerShape(20.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Default.Checklist,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Controller Button Visibility",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Badge(
                            containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)
                        ) {
                            val activeCount = ButtonId.entries.size - settings.hiddenButtonIds.size
                            Text(
                                text = "$activeCount / ${ButtonId.entries.size} Active",
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }

                    Text(
                        text = "Toggle buttons you want and don't want on your layout (e.g. turn off R Stick and A). Turn them back on anytime, or use Select All / Deselect All.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { viewModel.selectAllButtons() },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("select_all_buttons")
                        ) {
                            Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Select All")
                        }
                        OutlinedButton(
                            onClick = { viewModel.deselectAllButtons() },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("deselect_all_buttons")
                        ) {
                            Icon(Icons.Default.VisibilityOff, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Deselect All")
                        }
                    }

                    val buttonGroups = listOf(
                        "Sticks & Clicks" to listOf(
                            ButtonId.LEFT_STICK to "Left Stick",
                            ButtonId.RIGHT_STICK to "Right Stick (R Stick)",
                            ButtonId.BTN_L3 to "L3 (Click)",
                            ButtonId.BTN_R3 to "R3 (Click)"
                        ),
                        "Face Buttons" to listOf(
                            ButtonId.BTN_A to "A Button",
                            ButtonId.BTN_B to "B Button",
                            ButtonId.BTN_X to "X Button",
                            ButtonId.BTN_Y to "Y Button"
                        ),
                        "Bumpers & Triggers" to listOf(
                            ButtonId.BTN_L1 to "LB (L1)",
                            ButtonId.BTN_R1 to "RB (R1)",
                            ButtonId.BTN_L2 to "LT (L2)",
                            ButtonId.BTN_R2 to "RT (R2)"
                        ),
                        "D-Pad" to listOf(
                            ButtonId.DPAD_UP to "D-Pad Up",
                            ButtonId.DPAD_DOWN to "D-Pad Down",
                            ButtonId.DPAD_LEFT to "D-Pad Left",
                            ButtonId.DPAD_RIGHT to "D-Pad Right"
                        ),
                        "System & Menu" to listOf(
                            ButtonId.BTN_SELECT to "Select / View",
                            ButtonId.BTN_START to "Start / Menu",
                            ButtonId.BTN_HOME to "Home / Xbox"
                        )
                    )

                    buttonGroups.forEach { (groupTitle, buttons) ->
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = groupTitle,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.SemiBold
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                buttons.forEach { (btnId, label) ->
                                    val isVisible = !settings.hiddenButtonIds.contains(btnId)
                                    FilterChip(
                                        selected = isVisible,
                                        onClick = { viewModel.toggleButtonHidden(btnId) },
                                        label = { Text(label, fontSize = 11.sp) },
                                        leadingIcon = {
                                            if (isVisible) {
                                                Icon(
                                                    imageVector = Icons.Default.CheckCircle,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(14.dp)
                                                )
                                            }
                                        },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                                            selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                                        ),
                                        modifier = Modifier.testTag("toggle_btn_${btnId.name.lowercase()}")
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // === LIVE INPUT LOG ===
            if (shizukuState.lastActionLog.isNotEmpty()) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            text = "Last Controller Input",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Text(
                            text = shizukuState.lastActionLog,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
            }
        }
    }

    if (showAfkKeyPicker) {
        AfkKeyPickerDialog(
            onSelect = { opt ->
                viewModel.setAfkTarget(opt.label, opt.keyCode, opt.actionType)
            },
            onDismiss = { showAfkKeyPicker = false }
        )
    }

    if (showSaveLayoutDialog) {
        SaveLayoutDialog(
            defaultName = "${settings.type.shortName} Custom",
            onSave = { name -> viewModel.saveCurrentLayoutAs(name) },
            onDismiss = { showSaveLayoutDialog = false }
        )
    }
}
