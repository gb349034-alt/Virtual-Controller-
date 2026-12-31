package com.example.ui.screens

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ActivityInfo
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Mouse
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.example.model.ControlActionType
import com.example.model.ControllerProfile
import com.example.model.ControllerType
import com.example.model.CustomControlItem
import com.example.model.DpadMode
import com.example.shizuku.ShizukuHelper
import com.example.ui.components.ButtonEditorDialog
import com.example.ui.components.CustomInputSurface
import com.example.ui.components.KeyboardBuilderDialog
import com.example.ui.components.RetroPhoneSurface
import com.example.ui.components.RokuRemoteSurface
import com.example.ui.components.SaveLayoutDialog
import com.example.ui.components.SpecialActionRow
import com.example.ui.components.VirtualControllerSurface
import com.example.viewmodel.ControllerViewModel

@Composable
fun StudioScreen(
    viewModel: ControllerViewModel,
    onBack: () -> Unit,
    onOpenSettings: () -> Unit = {}
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val settings by viewModel.settings.collectAsState()
    val shizukuState by viewModel.shizukuState.collectAsState()
    val macroState by viewModel.macroState.collectAsState()
    val geminiState by viewModel.geminiState.collectAsState()
    val pcControls by viewModel.pcControls.collectAsState()
    val kbmControls by viewModel.kbmControls.collectAsState()
    val gamepadLayouts by viewModel.gamepadLayouts.collectAsState()
    val profile = remember(settings.type) { ControllerProfile.forType(settings.type) }

    val isCustomMode = settings.type == ControllerType.PC ||
        settings.type == ControllerType.KEYBOARD_MOUSE
    val isPcMode = settings.type == ControllerType.PC
    val isVerticalMode = settings.type == ControllerType.ROKU_REMOTE ||
        settings.type == ControllerType.RETRO_PHONE
    val activeCustomItems = if (isPcMode) pcControls else kbmControls
    val activeGamepadAdjustments = gamepadLayouts[settings.type].orEmpty()

    var showToolbar by remember { mutableStateOf(false) }
    var controlsVisible by remember { mutableStateOf(true) }
    var editMode by remember { mutableStateOf(false) }
    var fullScreenMouseOnly by remember { mutableStateOf(false) }
    var showKeyboardBuilder by remember { mutableStateOf(false) }
    var showSaveLayoutDialog by remember { mutableStateOf(false) }
    var editingItem by remember { mutableStateOf<CustomControlItem?>(null) }
    val latestSettings by rememberUpdatedState(settings)

    LaunchedEffect(settings.touchScreenOffActive) {
        ShizukuHelper.setTouchScreenOff(settings.touchScreenOffActive)
    }

    // Restore normal touch when a hardware Volume button or Power/Screen-off is pressed
    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                val action = intent?.action ?: return
                val isPowerOff = action == Intent.ACTION_SCREEN_OFF
                val isVolume = action == "android.media.VOLUME_CHANGED_ACTION"
                if (latestSettings.touchScreenOffActive &&
                    (isPowerOff || (isVolume && latestSettings.volumeButtonRestoresTouch))
                ) {
                    viewModel.setTouchScreenOffActive(false)
                    ShizukuHelper.setTouchScreenOff(false)
                    controlsVisible = true
                }
            }
        }
        val filter = IntentFilter().apply {
            addAction("android.media.VOLUME_CHANGED_ACTION")
            addAction(Intent.ACTION_SCREEN_OFF)
        }
        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_EXPORTED)
        onDispose {
            runCatching { context.unregisterReceiver(receiver) }
            viewModel.setTouchScreenOffActive(false)
            ShizukuHelper.setTouchScreenOff(false)
        }
    }

    BackHandler {
        when {
            showSaveLayoutDialog -> showSaveLayoutDialog = false
            editingItem != null -> editingItem = null
            showKeyboardBuilder -> showKeyboardBuilder = false
            editMode -> editMode = false
            fullScreenMouseOnly -> fullScreenMouseOnly = false
            else -> {
                viewModel.stopAllAutomation()
                onBack()
            }
        }
    }

    // Adapt orientation: Sensor/portrait for TV remote & Retro Phone, landscape for Gamepads & PC
    DisposableEffect(activity, isVerticalMode) {
        val prevOrientation = activity?.requestedOrientation ?: ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        activity?.requestedOrientation = if (isVerticalMode) {
            ActivityInfo.SCREEN_ORIENTATION_SENSOR
        } else {
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        }
        val controller = activity?.window?.let { WindowCompat.getInsetsController(it, it.decorView) }
        controller?.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller?.hide(WindowInsetsCompat.Type.systemBars())

        onDispose {
            viewModel.stopAllAutomation()
            controller?.show(WindowInsetsCompat.Type.systemBars())
            activity?.requestedOrientation = prevOrientation
        }
    }

    fun toggleControlsVisibility() {
        viewModel.triggerHaptic()
        if (controlsVisible) {
            showToolbar = false
            editMode = false
            fullScreenMouseOnly = false
            showKeyboardBuilder = false
            editingItem = null
            viewModel.stopAllAutomation()
        }
        controlsVisible = !controlsVisible
    }

    fun toggleCustomizeMode() {
        viewModel.triggerHaptic()
        fullScreenMouseOnly = false
        showToolbar = false
        showKeyboardBuilder = false
        editingItem = null
        controlsVisible = true
        editMode = !editMode
    }

    fun triggerXboxButton() {
        viewModel.injectButtonPress(profile.home.keyCode, profile.home.label)
    }

    fun triggerAndroidHome() {
        viewModel.triggerHaptic()
        ShizukuHelper.goToAndroidHome(context)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        // When Touch Screen Off Mode is active on non-custom gamepad modes, consume ALL direct
        // finger/stylus touches outside the virtual controller (even multi-touch alongside mouse).
        if (settings.touchScreenOffActive && !isCustomMode) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        awaitPointerEventScope {
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                event.changes.forEach { ch ->
                                    if (ch.type != PointerType.Mouse) ch.consume()
                                }
                            }
                        }
                    }
            )
        }

        when (settings.type) {
            ControllerType.ROKU_REMOTE -> {
                RokuRemoteSurface(
                    opacity = settings.opacity,
                    scale = settings.scale,
                    backgroundColor = Color.Black,
                    controlsVisible = controlsVisible,
                    onActionPress = { actionType, keyCode, label ->
                        viewModel.handleActionPress(actionType, keyCode, label)
                    },
                    onActionRelease = { actionType, keyCode, label ->
                        viewModel.handleActionRelease(actionType, keyCode, label)
                    }
                )
            }
            ControllerType.RETRO_PHONE -> {
                RetroPhoneSurface(
                    opacity = settings.opacity,
                    scale = settings.scale,
                    backgroundColor = Color.Black,
                    controlsVisible = controlsVisible,
                    onActionPress = { actionType, keyCode, label ->
                        viewModel.handleActionPress(actionType, keyCode, label)
                    },
                    onActionRelease = { actionType, keyCode, label ->
                        viewModel.handleActionRelease(actionType, keyCode, label)
                    }
                )
            }
            ControllerType.PC, ControllerType.KEYBOARD_MOUSE -> {
                CustomInputSurface(
                    items = activeCustomItems,
                    opacity = settings.opacity,
                    scale = settings.scale,
                    mouseSensitivity = settings.mouseSensitivity,
                    backgroundColor = Color.Black,
                    controlsVisible = controlsVisible,
                    editMode = editMode,
                    fullScreenMouseOnly = fullScreenMouseOnly,
                    showEmptyMouseHint = settings.type == ControllerType.KEYBOARD_MOUSE,
                    uiStyle = settings.uiStyle,
                    onToggleControlsVisibility = ::toggleControlsVisibility,
                    onHomeLongPress = ::toggleCustomizeMode,
                    onHomeDoubleTap = ::triggerXboxButton,
                    onHomeTripleTap = ::triggerAndroidHome,
                    onActionPress = { type, keyCode, label ->
                        viewModel.handleActionPress(type, keyCode, label)
                    },
                    onActionRelease = { type, keyCode, label ->
                        viewModel.handleActionRelease(type, keyCode, label)
                    },
                    onMouseMove = { dx, dy, maxW, maxH ->
                        viewModel.sendMouseMove(dx, dy, maxW, maxH)
                    },
                    onMouseClick = { btn, pressed ->
                        viewModel.sendMouseButton(btn, pressed)
                    },
                    onMouseScroll = { scroll ->
                        viewModel.sendMouseScroll(scroll)
                    },
                    onUpdateItem = { updated ->
                        viewModel.updateControl(isPcMode, updated)
                    },
                    onEditItem = { item ->
                        editingItem = item
                    }
                )
            }
            else -> {
                VirtualControllerSurface(
                    profile = profile,
                    opacity = settings.opacity,
                    scale = settings.scale,
                    backgroundColor = Color.Black,
                    controlsVisible = controlsVisible,
                    editMode = editMode,
                    rightSideAsRightStick = settings.rightSideAsRightStick,
                    allowTextEditing = true,
                    uiStyle = settings.uiStyle,
                    dpadMode = settings.dpadMode,
                    hiddenButtonIds = settings.hiddenButtonIds,
                    layoutAdjustments = activeGamepadAdjustments,
                    onUpdateAdjustment = { btnId, adj ->
                        viewModel.updateGamepadAdjustment(settings.type, btnId, adj)
                    },
                    onResetButton = { btnId ->
                        viewModel.resetGamepadButton(settings.type, btnId)
                    },
                    onResetAll = {
                        viewModel.resetGamepadLayout(settings.type)
                    },
                    onQuickSave = { showSaveLayoutDialog = true },
                    onDoneEditing = { editMode = false },
                    onToggleControlsVisibility = ::toggleControlsVisibility,
                    onHomeLongPress = ::toggleCustomizeMode,
                    onHomeDoubleTap = ::triggerXboxButton,
                    onHomeTripleTap = ::triggerAndroidHome,
                    onButtonPress = { spec ->
                        viewModel.handleActionPress(ControlActionType.GAMEPAD_BUTTON, spec.keyCode, spec.label)
                    },
                    onButtonRelease = { spec ->
                        viewModel.handleActionRelease(ControlActionType.GAMEPAD_BUTTON, spec.keyCode, spec.label)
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

        if (!controlsVisible) {
            return@Box
        }

        // Settings-gated T (Turbo), HOLD, AFK, NO TOUCH, TAB, REC/LOOP, AI PLAY, and ASK AI chips
        SpecialActionRow(
            settings = settings,
            onToggleTurbo = { viewModel.toggleTurboArmed() },
            onToggleHold = { viewModel.toggleHoldArmed() },
            onToggleAfk = { viewModel.toggleAfkLoop() },
            onToggleTouchOff = {
                viewModel.triggerHaptic()
                if (!settings.touchScreenOffActive) {
                    editMode = false
                    showToolbar = false
                }
                viewModel.toggleTouchScreenOff()
            },
            onTapTab = { viewModel.sendTabFocusKey() },
            isMacroRecording = macroState.isRecording,
            isMacroPlaying = macroState.isPlaying,
            macroEventCount = macroState.recordedEventCount,
            onToggleMacroRecord = { viewModel.toggleMacroRecording() },
            onToggleMacroPlay = {
                if (macroState.isPlaying) viewModel.stopMacroPlayback()
                else viewModel.playSelectedMacro(loop = true)
            },
            isGeminiRunning = geminiState.isRunning,
            onToggleGemini = { viewModel.geminiToggleControl() },
            isGeminiAsking = geminiState.isAsking,
            onToggleGeminiAsk = { viewModel.geminiToggleAsk() },
            modifier = Modifier
                .align(Alignment.TopCenter)
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(top = 74.dp)
        )

        // Prominent Keyboard icon & Edit toggle in PC / Keyboard & Mouse modes
        if (isCustomMode) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(top = 18.dp, end = 216.dp)
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(48.dp)
                        .padding(5.dp)
                        .clip(CircleShape)
                        .background(Color(0xD91A1F2B))
                        .border(1.5.dp, Color(0xFFFFB74D), CircleShape)
                        .testTag("studio_keyboard_builder_button")
                        .clickable { showKeyboardBuilder = true }
                ) {
                    Icon(
                        imageVector = Icons.Default.Keyboard,
                        contentDescription = "Add keyboard and mouse controls",
                        tint = Color(0xFFFFD180),
                        modifier = Modifier.size(20.dp)
                    )
                }

                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(48.dp)
                        .padding(5.dp)
                        .clip(CircleShape)
                        .background(if (editMode) Color(0xE6FF8F00) else Color(0xD91A1F2B))
                        .border(1.5.dp, Color.White.copy(alpha = 0.8f), CircleShape)
                        .testTag("studio_edit_mode_button")
                        .clickable {
                            fullScreenMouseOnly = false
                            editMode = !editMode
                        }
                ) {
                    Icon(
                        imageVector = if (editMode) Icons.Default.Check else Icons.Default.Edit,
                        contentDescription = if (editMode) "Finish editing layout" else "Customize buttons",
                        tint = if (editMode) Color.Black else Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                }

                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(48.dp)
                        .padding(5.dp)
                        .clip(CircleShape)
                        .background(if (fullScreenMouseOnly) Color(0xE600E676) else Color(0xD91A1F2B))
                        .border(1.5.dp, Color.White.copy(alpha = 0.8f), CircleShape)
                        .testTag("studio_fullscreen_mouse_button")
                        .clickable {
                            editMode = false
                            fullScreenMouseOnly = !fullScreenMouseOnly
                        }
                ) {
                    Icon(
                        imageVector = Icons.Default.Mouse,
                        contentDescription = if (fullScreenMouseOnly) "Show buttons again" else "Turn full screen into mouse",
                        tint = if (fullScreenMouseOnly) Color.Black else Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        if (editMode && isCustomMode) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = Color(0xCCFF8F00),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(bottom = 12.dp)
            ) {
                Text(
                    text = "EDIT MODE: Drag to move • Tap any button to change shape, size, or key",
                    color = Color.Black,
                    fontSize = 11.sp,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }
        }

        // Minimal corner floating control bubble + expandable layout/overlay toolbar (hideable & movable)
        if (settings.enableSettingsButton) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing)
            ) {
                val density = LocalDensity.current
                val maxWPx = with(density) { maxWidth.toPx() }.coerceAtLeast(100f)
                val maxHPx = with(density) { maxHeight.toPx() }.coerceAtLeast(100f)
                val xDp = maxWidth * settings.settingsButtonXFrac
                val yDp = maxHeight * settings.settingsButtonYFrac

                Box(
                    modifier = Modifier
                        .offset(x = xDp, y = yDp)
                        .pointerInput(Unit) {
                            detectDragGestures { change, dragAmount ->
                                change.consume()
                                val newX = (settings.settingsButtonXFrac + dragAmount.x / maxWPx).coerceIn(0f, 0.95f)
                                val newY = (settings.settingsButtonYFrac + dragAmount.y / maxHPx).coerceIn(0f, 0.95f)
                                viewModel.setSettingsButtonPosition(newX, newY)
                            }
                        }
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(48.dp)
                                .padding(6.dp)
                                .clip(CircleShape)
                                .background(Color(0xE6FF8F00))
                                .border(1.5.dp, Color.White, CircleShape)
                                .testTag("studio_menu_bubble")
                                .clickable { showToolbar = !showToolbar }
                        ) {
                            Icon(
                                imageVector = Icons.Default.Tune,
                                contentDescription = "Controller options",
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                        }

                        AnimatedVisibility(visible = showToolbar) {
                            Surface(
                                shape = RoundedCornerShape(24.dp),
                                color = Color(0xEB15171D),
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.25f)),
                                modifier = Modifier
                                    .padding(start = 6.dp, end = 12.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier
                                        .horizontalScroll(rememberScrollState())
                                        .padding(horizontal = 8.dp, vertical = 2.dp)
                                ) {
                                    IconButton(onClick = {
                                        viewModel.stopAllAutomation()
                                        onBack()
                                    }) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                            contentDescription = "Back to home",
                                            tint = Color.White
                                        )
                                    }
                                    ControllerType.entries.forEach { type ->
                                        FilterChip(
                                            selected = settings.type == type,
                                            onClick = {
                                                editMode = false
                                                fullScreenMouseOnly = false
                                                viewModel.selectControllerType(type)
                                            },
                                            label = { Text(type.shortName, fontSize = 11.sp) },
                                            colors = FilterChipDefaults.filterChipColors(
                                                selectedContainerColor = MaterialTheme.colorScheme.primary,
                                                selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                                            )
                                        )
                                    }
                                    if (isCustomMode) {
                                        IconButton(onClick = { viewModel.resetControls(isPcMode) }) {
                                            Icon(
                                                imageVector = Icons.Default.Refresh,
                                                contentDescription = if (isPcMode) "Reset PC layout" else "Clear to mouse only",
                                                tint = Color.White
                                            )
                                        }
                                    }
                                    FilterChip(
                                        selected = settings.dpadMode == DpadMode.CONNECTED_SWIPE,
                                        onClick = {
                                            val next = if (settings.dpadMode == DpadMode.BUTTONS) {
                                                DpadMode.CONNECTED_SWIPE
                                            } else {
                                                DpadMode.BUTTONS
                                            }
                                            viewModel.setDpadMode(next)
                                        },
                                        label = {
                                            Text(
                                                if (settings.dpadMode == DpadMode.CONNECTED_SWIPE) "Swipe D-Pad" else "Btn D-Pad",
                                                fontSize = 11.sp
                                            )
                                        },
                                        modifier = Modifier.testTag("studio_dpad_mode_chip")
                                    )
                                    IconButton(
                                        onClick = {
                                            showToolbar = false
                                            onOpenSettings()
                                        },
                                        modifier = Modifier.testTag("studio_open_settings_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Settings,
                                            contentDescription = "Open Settings",
                                            tint = Color.White
                                        )
                                    }
                                    IconButton(
                                        onClick = { showSaveLayoutDialog = true },
                                        modifier = Modifier.testTag("studio_save_layout_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Save,
                                            contentDescription = "Save current layout",
                                            tint = Color(0xFFFFD180)
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(2.dp))
                                    Text(
                                        text = "${(settings.opacity * 100).toInt()}%",
                                        color = Color.White,
                                        fontSize = 11.sp
                                    )
                                    Slider(
                                        value = settings.opacity,
                                        onValueChange = { viewModel.setOpacity(it) },
                                        valueRange = 0.25f..1f,
                                        modifier = Modifier.width(76.dp)
                                    )
                                    IconButton(
                                        onClick = {
                                            if (!viewModel.startOverlayService()) {
                                                val intent = Intent(
                                                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                                    Uri.parse("package:${context.packageName}")
                                                )
                                                context.startActivity(intent)
                                            }
                                        }
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Layers,
                                            contentDescription = "Launch as overlay",
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                    IconButton(
                                        onClick = {
                                            showToolbar = false
                                            viewModel.setEnableSettingsButton(false)
                                        }
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.VisibilityOff,
                                            contentDescription = "Hide settings bubble",
                                            tint = Color(0xFFFFB74D)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Subtle top-end HUD action badge when menu is open
        if (shizukuState.lastActionLog.isNotEmpty() && showToolbar) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = Color(0x99121318),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(top = 8.dp, end = 12.dp)
            ) {
                Text(
                    text = shizukuState.lastActionLog,
                    color = if (shizukuState.isAuthorized) Color(0xFF00E676) else Color(0xFFFFD180),
                    fontSize = 10.sp,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }
    }

    if (showKeyboardBuilder) {
        KeyboardBuilderDialog(
            onAddControl = { item ->
                viewModel.addControl(isPcMode, item)
            },
            onLoadPcPreset = {
                if (isPcMode) {
                    viewModel.resetControls(isPcMode = true)
                } else {
                    viewModel.loadPcPresetIntoKbm()
                }
            },
            onClearAll = {
                viewModel.resetControls(isPcMode = false)
            },
            onDismiss = { showKeyboardBuilder = false }
        )
    }

    editingItem?.let { current ->
        ButtonEditorDialog(
            item = current,
            onSave = { updated -> viewModel.updateControl(isPcMode, updated) },
            onDuplicate = { copy -> viewModel.addControl(isPcMode, copy) },
            onDelete = { id -> viewModel.deleteControl(isPcMode, id) },
            onDismiss = { editingItem = null }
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
