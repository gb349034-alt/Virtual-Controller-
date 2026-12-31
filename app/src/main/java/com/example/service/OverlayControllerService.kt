package com.example.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings
import android.util.Log
import android.view.Gravity
import android.view.InputDevice
import android.view.MotionEvent
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.Mouse
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Save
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
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.example.MainActivity
import com.example.ai.GeminiAgentController
import com.example.model.ControlActionType
import com.example.model.ControllerProfile
import com.example.model.ControllerSettingsStore
import com.example.model.ControllerType
import com.example.model.CustomControlItem
import com.example.model.MacroRecorder
import com.example.shizuku.ShizukuHelper
import com.example.ui.components.ButtonEditorPanel
import com.example.ui.components.CustomInputSurface
import com.example.ui.components.HomeGamepadButton
import com.example.ui.components.KeyboardBuilderPanel
import com.example.ui.components.RetroPhoneSurface
import com.example.ui.components.RokuRemoteSurface
import com.example.ui.components.SpecialActionRow
import com.example.ui.components.VirtualControllerSurface
import kotlin.math.roundToInt

class OverlayControllerService : Service() {

    companion object {
        private const val TAG = "OverlayService"
        const val ACTION_STOP = "com.example.action.STOP_OVERLAY"
        const val ACTION_RESTORE_TOUCH = "com.example.action.RESTORE_TOUCH"
        private const val ACTION_VOLUME_CHANGED = "android.media.VOLUME_CHANGED_ACTION"
        private const val CHANNEL_ID = "virtcontroller_overlay"
        private const val NOTIFICATION_ID = 4201
    }

    private var windowManager: WindowManager? = null
    private var overlayView: TouchShieldFrameLayout? = null
    private var layoutParams: WindowManager.LayoutParams? = null
    private var lifecycleOwner: ServiceLifecycleOwner? = null
    private var isCollapsed = false
    private var lastVolumeRestoreMs = 0L

    private val hardwareButtonReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val s = ControllerSettingsStore.settings.value
            if (!s.touchScreenOffActive) return
            when (intent?.action) {
                Intent.ACTION_SCREEN_OFF -> {
                    ControllerSettingsStore.setTouchScreenOffActive(false)
                    ShizukuHelper.setTouchScreenOff(false)
                    vibrateClick()
                    setCollapsedMode(false)
                }
                ACTION_VOLUME_CHANGED -> {
                    if (!s.volumeButtonRestoresTouch) return
                    val now = System.currentTimeMillis()
                    if (now - lastVolumeRestoreMs > 300L) {
                        lastVolumeRestoreMs = now
                        ControllerSettingsStore.setTouchScreenOffActive(false)
                        ShizukuHelper.setTouchScreenOff(false)
                        vibrateClick()
                        setCollapsedMode(false)
                    }
                }
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ShizukuHelper.init(this)
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        try {
            val filter = IntentFilter().apply {
                addAction(ACTION_VOLUME_CHANGED)
                addAction(Intent.ACTION_SCREEN_OFF)
            }
            ContextCompat.registerReceiver(
                this,
                hardwareButtonReceiver,
                filter,
                ContextCompat.RECEIVER_EXPORTED
            )
        } catch (t: Throwable) {
            Log.w(TAG, "Failed registering hardware button receiver: ${t.message}")
        }
        startForegroundSafe()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (intent?.action == ACTION_RESTORE_TOUCH) {
            ControllerSettingsStore.setTouchScreenOffActive(false)
            ShizukuHelper.setTouchScreenOff(false)
            vibrateClick()
            setCollapsedMode(false)
            return START_STICKY
        }

        if (!Settings.canDrawOverlays(this)) {
            Log.w(TAG, "SYSTEM_ALERT_WINDOW not granted; stopping overlay service")
            stopSelf()
            return START_NOT_STICKY
        }

        if (overlayView == null) {
            showOverlay()
        }
        ShizukuHelper.connectVirtualController(ControllerSettingsStore.settings.value.type)
        ControllerSettingsStore.setOverlayRunning(true)
        return START_STICKY
    }

    private fun startForegroundSafe() {
        val manager = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Virtual Controller Overlay",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Keeps the virtual gamepad active over games"
                setShowBadge(false)
            }
            manager.createNotificationChannel(channel)
        }

        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, OverlayControllerService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val restoreTouchIntent = PendingIntent.getService(
            this,
            2,
            Intent(this, OverlayControllerService::class.java).apply { action = ACTION_RESTORE_TOUCH },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val notification: Notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_data_bluetooth)
            .setContentTitle("VirtController Active")
            .setContentText("Center icon hides/shows • Volume key exits Touch Off")
            .setContentIntent(openIntent)
            .addAction(android.R.drawable.ic_lock_idle_lock, "Restore Touch", restoreTouchIntent)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Stop", stopIntent)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun buildExpandedParams(): WindowManager.LayoutParams {
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }
        return WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                WindowManager.LayoutParams.FLAG_SPLIT_TOUCH,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.CENTER
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                // Cover 100% edge-to-edge including status bar, navigation bar, and display cutouts
                fitInsetsTypes = 0
                fitInsetsSides = 0
                isFitInsetsIgnoringVisibility = true
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
    }

    private fun setCollapsedMode(collapsed: Boolean) {
        val view = overlayView ?: return
        val params = layoutParams ?: return
        isCollapsed = collapsed
        val density = resources.displayMetrics.density
        if (collapsed) {
            // Shrink overlay window down to ONLY the middle top-center controller icon
            // so touches everywhere else pass straight through to the game below.
            params.width = WindowManager.LayoutParams.WRAP_CONTENT
            params.height = WindowManager.LayoutParams.WRAP_CONTENT
            params.gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            params.x = 0
            params.y = (22f * density).roundToInt()
        } else {
            params.width = WindowManager.LayoutParams.MATCH_PARENT
            params.height = WindowManager.LayoutParams.MATCH_PARENT
            params.gravity = Gravity.CENTER
            params.x = 0
            params.y = 0
        }
        try {
            windowManager?.updateViewLayout(view, params)
        } catch (t: Throwable) {
            Log.e(TAG, "Failed updating overlay window layout", t)
        }
    }

    private fun moveBubbleBy(dx: Float, dy: Float) {
        if (!isCollapsed) return
        val view = overlayView ?: return
        val params = layoutParams ?: return
        params.x += dx.roundToInt()
        params.y = (params.y + dy.roundToInt()).coerceAtLeast(0)
        try {
            windowManager?.updateViewLayout(view, params)
        } catch (_: Throwable) {
        }
    }

    private fun vibrateClick() {
        if (!ControllerSettingsStore.settings.value.hapticFeedback) return
        try {
            val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                (getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
            if (vibrator?.hasVibrator() == true) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    vibrator.vibrate(VibrationEffect.createOneShot(18, VibrationEffect.DEFAULT_AMPLITUDE))
                } else {
                    @Suppress("DEPRECATION")
                    vibrator.vibrate(18)
                }
            }
        } catch (_: Throwable) {
        }
    }

    private fun showOverlay() {
        val owner = ServiceLifecycleOwner().also {
            it.onStart()
            lifecycleOwner = it
        }
        val params = buildExpandedParams().also { layoutParams = it }

        val composeView = ComposeView(this).apply {
            setViewTreeLifecycleOwner(owner)
            setViewTreeViewModelStoreOwner(owner)
            setViewTreeSavedStateRegistryOwner(owner)

            setContent {
                MaterialTheme(
                    colorScheme = darkColorScheme(
                        primary = Color(0xFFFF8F00),
                        secondary = Color(0xFFE0E4EC),
                        background = Color.Transparent,
                        surface = Color(0xE614151A)
                    )
                ) {
                    OverlayRootContent(
                        onToggleCollapse = { collapsed -> setCollapsedMode(collapsed) },
                        onDragBubble = { dx, dy -> moveBubbleBy(dx, dy) },
                        onVibrate = { vibrateClick() },
                        onClose = { stopSelf() }
                    )
                }
            }
        }

        val shieldContainer = TouchShieldFrameLayout(this).apply {
            setViewTreeLifecycleOwner(owner)
            setViewTreeViewModelStoreOwner(owner)
            setViewTreeSavedStateRegistryOwner(owner)
            addView(
                composeView,
                FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT
                )
            )
        }

        overlayView = shieldContainer
        try {
            windowManager?.addView(shieldContainer, params)
        } catch (t: Throwable) {
            Log.e(TAG, "Failed to add overlay view", t)
            stopSelf()
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        try {
            unregisterReceiver(hardwareButtonReceiver)
        } catch (_: Throwable) {
        }
        ControllerSettingsStore.setTouchScreenOffActive(false)
        ShizukuHelper.setTouchScreenOff(false)
        ShizukuHelper.stopAllAutomation()
        ControllerSettingsStore.setOverlayRunning(false)
        overlayView?.let {
            try {
                windowManager?.removeView(it)
            } catch (_: Throwable) {
            }
            overlayView = null
        }
        lifecycleOwner?.onDestroy()
        lifecycleOwner = null
    }
}

/**
 * Native FrameLayout wrapper that unconditionally consumes every touchscreen/finger/stylus
 * MotionEvent at `dispatchTouchEvent` while Touch Screen Off Mode is enabled.
 * Virtual controller UI inside `ComposeView` still receives its normal events first,
 * while 0% of direct finger touches can ever leak through to underlying apps.
 */
private class TouchShieldFrameLayout(context: Context) : FrameLayout(context) {
    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        val touchOff = ControllerSettingsStore.settings.value.touchScreenOffActive
        val handled = super.dispatchTouchEvent(ev)
        if (!touchOff) return handled
        return if (isDirectTouchEvent(ev)) true else handled
    }

    private fun isDirectTouchEvent(ev: MotionEvent): Boolean {
        if ((ev.source and InputDevice.SOURCE_TOUCHSCREEN) == InputDevice.SOURCE_TOUCHSCREEN) {
            return true
        }
        for (i in 0 until ev.pointerCount) {
            when (ev.getToolType(i)) {
                MotionEvent.TOOL_TYPE_FINGER,
                MotionEvent.TOOL_TYPE_STYLUS,
                MotionEvent.TOOL_TYPE_ERASER -> return true
            }
        }
        return false
    }
}

@Composable
private fun OverlayRootContent(
    onToggleCollapse: (Boolean) -> Unit,
    onDragBubble: (Float, Float) -> Unit,
    onVibrate: () -> Unit,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val settings by ControllerSettingsStore.settings.collectAsState()
    val shizukuState by ShizukuHelper.state.collectAsState()
    val macroState by MacroRecorder.state.collectAsState()
    val geminiState by GeminiAgentController.state.collectAsState()
    val pcControls by ControllerSettingsStore.pcControls.collectAsState()
    val kbmControls by ControllerSettingsStore.kbmControls.collectAsState()
    val gamepadLayouts by ControllerSettingsStore.gamepadLayouts.collectAsState()
    val profile = remember(settings.type) { ControllerProfile.forType(settings.type) }

    val isCustomMode = settings.type == ControllerType.PC ||
        settings.type == ControllerType.KEYBOARD_MOUSE
    val isPcMode = settings.type == ControllerType.PC
    val activeCustomItems = if (isPcMode) pcControls else kbmControls
    val activeGamepadAdjustments = gamepadLayouts[settings.type].orEmpty()

    var controlsVisible by remember { mutableStateOf(true) }
    var showMenu by remember { mutableStateOf(false) }
    var editMode by remember { mutableStateOf(false) }
    var fullScreenMouseOnly by remember { mutableStateOf(false) }
    var showKeyboardBuilder by remember { mutableStateOf(false) }
    var editingItem by remember { mutableStateOf<CustomControlItem?>(null) }

    LaunchedEffect(settings.touchScreenOffActive, controlsVisible) {
        ShizukuHelper.setTouchScreenOff(settings.touchScreenOffActive)
        if (!controlsVisible) {
            onToggleCollapse(!settings.touchScreenOffActive)
        }
    }

    fun collapseOverlay() {
        onVibrate()
        showMenu = false
        editMode = false
        fullScreenMouseOnly = false
        showKeyboardBuilder = false
        editingItem = null
        ShizukuHelper.stopAllAutomation()
        controlsVisible = false
        // In Touch Screen Off Mode, KEEP the full-screen native TouchShieldFrameLayout active
        // so direct finger taps cannot reach underlying apps. Press Volume key to restore!
        onToggleCollapse(!settings.touchScreenOffActive)
    }

    fun toggleCustomizeMode() {
        onVibrate()
        fullScreenMouseOnly = false
        showMenu = false
        showKeyboardBuilder = false
        editingItem = null
        controlsVisible = true
        onToggleCollapse(false)
        editMode = !editMode
    }

    fun triggerXboxButton() {
        onVibrate()
        ShizukuHelper.injectKeyEvent(profile.home.keyCode, profile.home.label)
    }

    fun triggerAndroidHome() {
        onVibrate()
        ShizukuHelper.goToAndroidHome(context)
    }

    if (!controlsVisible) {
        if (settings.touchScreenOffActive) {
            Box(modifier = Modifier.fillMaxSize()) {
                HomeGamepadButton(
                    spec = profile.home,
                    size = 48.dp,
                    isOverlayHidden = true,
                    onPress = {
                        onVibrate()
                        controlsVisible = true
                        onToggleCollapse(false)
                    },
                    onLongPress = ::toggleCustomizeMode,
                    onDoubleTap = ::triggerXboxButton,
                    onTripleTap = ::triggerAndroidHome,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 22.dp)
                )
            }
            return
        }
        // ONLY the middle top-center controller icon stays visible;
        // the rest of the screen passes touches straight through to the game below.
        HomeGamepadButton(
            spec = profile.home,
            size = 48.dp,
            isOverlayHidden = true,
            onPress = {
                onVibrate()
                controlsVisible = true
                onToggleCollapse(false)
            },
            onLongPress = ::toggleCustomizeMode,
            onDoubleTap = ::triggerXboxButton,
            onTripleTap = ::triggerAndroidHome,
            onDrag = { delta -> onDragBubble(delta.x, delta.y) }
        )
        return
    }

    Box(modifier = Modifier.fillMaxSize()) {
        when (settings.type) {
            ControllerType.ROKU_REMOTE -> {
                RokuRemoteSurface(
                    opacity = settings.opacity,
                    scale = settings.scale,
                    backgroundColor = Color.Transparent,
                    controlsVisible = true,
                    onActionPress = { actionType, keyCode, label ->
                        onVibrate()
                        ShizukuHelper.handleActionPress(actionType, keyCode, label)
                    },
                    onActionRelease = { actionType, keyCode, label ->
                        ShizukuHelper.handleActionRelease(actionType, keyCode, label)
                    }
                )
            }
            ControllerType.RETRO_PHONE -> {
                RetroPhoneSurface(
                    opacity = settings.opacity,
                    scale = settings.scale,
                    backgroundColor = Color.Transparent,
                    controlsVisible = true,
                    onActionPress = { actionType, keyCode, label ->
                        onVibrate()
                        ShizukuHelper.handleActionPress(actionType, keyCode, label)
                    },
                    onActionRelease = { actionType, keyCode, label ->
                        ShizukuHelper.handleActionRelease(actionType, keyCode, label)
                    }
                )
            }
            ControllerType.PC, ControllerType.KEYBOARD_MOUSE -> {
                CustomInputSurface(
                    items = activeCustomItems,
                    opacity = settings.opacity,
                    scale = settings.scale,
                    mouseSensitivity = settings.mouseSensitivity,
                    backgroundColor = Color.Transparent,
                    controlsVisible = true,
                    editMode = editMode,
                    fullScreenMouseOnly = fullScreenMouseOnly,
                    showEmptyMouseHint = settings.type == ControllerType.KEYBOARD_MOUSE,
                    uiStyle = settings.uiStyle,
                    onToggleControlsVisibility = ::collapseOverlay,
                    onHomeLongPress = ::toggleCustomizeMode,
                    onHomeDoubleTap = ::triggerXboxButton,
                    onHomeTripleTap = ::triggerAndroidHome,
                    onActionPress = { type, keyCode, label ->
                        if (type != ControlActionType.NONE) onVibrate()
                        ShizukuHelper.handleActionPress(type, keyCode, label)
                    },
                    onActionRelease = { type, keyCode, label ->
                        ShizukuHelper.handleActionRelease(type, keyCode, label)
                    },
                    onMouseMove = { dx, dy, maxW, maxH ->
                        ShizukuHelper.sendMouseMove(dx, dy, maxW, maxH)
                    },
                    onMouseClick = { btn, pressed ->
                        if (pressed) onVibrate()
                        val label = when (btn) {
                            1 -> "LMB"
                            2 -> "RMB"
                            else -> "MMB"
                        }
                        ShizukuHelper.sendMouseButton(btn, pressed, label)
                    },
                    onMouseScroll = { scroll ->
                        ShizukuHelper.sendMouseScroll(scroll)
                    },
                    onUpdateItem = { updated ->
                        ControllerSettingsStore.updateControl(isPcMode, updated)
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
                    backgroundColor = Color.Transparent,
                    controlsVisible = true,
                    editMode = editMode,
                    rightSideAsRightStick = settings.rightSideAsRightStick,
                    allowTextEditing = false,
                    uiStyle = settings.uiStyle,
                    dpadMode = settings.dpadMode,
                    hiddenButtonIds = settings.hiddenButtonIds,
                    layoutAdjustments = activeGamepadAdjustments,
                    onUpdateAdjustment = { btnId, adj ->
                        ControllerSettingsStore.updateGamepadAdjustment(settings.type, btnId, adj)
                    },
                    onResetButton = { btnId ->
                        ControllerSettingsStore.resetGamepadButton(settings.type, btnId)
                    },
                    onResetAll = {
                        ControllerSettingsStore.resetGamepadLayout(settings.type)
                    },
                    onQuickSave = {
                        ControllerSettingsStore.saveCurrentLayoutAs("${settings.type.shortName} Overlay")
                        onVibrate()
                        Toast.makeText(
                            context,
                            "Saved ${settings.type.shortName} layout",
                            Toast.LENGTH_SHORT
                        ).show()
                    },
                    onDoneEditing = { editMode = false },
                    onToggleControlsVisibility = ::collapseOverlay,
                    onHomeLongPress = ::toggleCustomizeMode,
                    onHomeDoubleTap = ::triggerXboxButton,
                    onHomeTripleTap = ::triggerAndroidHome,
                    onButtonPress = { spec ->
                        onVibrate()
                        ShizukuHelper.handleActionPress(ControlActionType.GAMEPAD_BUTTON, spec.keyCode, spec.label)
                    },
                    onButtonRelease = { spec ->
                        ShizukuHelper.handleActionRelease(ControlActionType.GAMEPAD_BUTTON, spec.keyCode, spec.label)
                    },
                    onStickMove = { isLeft, x, y ->
                        ShizukuHelper.updateAnalogStick(isLeft, x, y)
                    },
                    onStickRelease = { isLeft ->
                        ShizukuHelper.releaseAnalogStick(isLeft)
                    }
                )
            }
        }

        // Settings-gated T (Turbo), HOLD, AFK, NO TOUCH, TAB, REC/LOOP, AI PLAY, and ASK AI chips
        SpecialActionRow(
            settings = settings,
            onToggleTurbo = {
                onVibrate()
                ControllerSettingsStore.toggleTurboArmed()
            },
            onToggleHold = {
                onVibrate()
                ControllerSettingsStore.toggleHoldArmed()
            },
            onToggleAfk = {
                onVibrate()
                ShizukuHelper.toggleAfkLoop()
            },
            onToggleTouchOff = {
                onVibrate()
                ControllerSettingsStore.toggleTouchScreenOff()
            },
            onTapTab = {
                onVibrate()
                ShizukuHelper.sendKeyboardKey(android.view.KeyEvent.KEYCODE_TAB, true, "TAB")
                ShizukuHelper.sendKeyboardKey(android.view.KeyEvent.KEYCODE_TAB, false, "TAB")
            },
            isMacroRecording = macroState.isRecording,
            isMacroPlaying = macroState.isPlaying,
            macroEventCount = macroState.recordedEventCount,
            onToggleMacroRecord = {
                onVibrate()
                MacroRecorder.toggleRecording()
            },
            onToggleMacroPlay = {
                onVibrate()
                if (macroState.isPlaying) MacroRecorder.stopPlayback()
                else MacroRecorder.playSelectedMacro(loop = true)
            },
            isGeminiRunning = geminiState.isRunning,
            onToggleGemini = {
                onVibrate()
                GeminiAgentController.toggle(context)
            },
            isGeminiAsking = geminiState.isAsking,
            onToggleGeminiAsk = {
                onVibrate()
                GeminiAgentController.toggleAsk(context)
            },
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 74.dp)
        )

        // Prominent Keyboard icon & Edit button in PC / Keyboard & Mouse modes
        if (isCustomMode) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier
                    .align(Alignment.TopCenter)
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
                        .clickable {
                            fullScreenMouseOnly = false
                            editMode = !editMode
                        }
                ) {
                    Icon(
                        imageVector = if (editMode) Icons.Default.Check else Icons.Default.Edit,
                        contentDescription = if (editMode) "Done editing" else "Customize buttons",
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

        // Subtle floating orange menu bubble (hideable & movable)
        if (settings.enableSettingsButton) {
            BoxWithConstraints(
                modifier = Modifier.fillMaxSize()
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
                                ControllerSettingsStore.setSettingsButtonPosition(newX, newY)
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
                                .background(
                                    if (shizukuState.isAuthorized) Color(0xD9FF8F00) else Color(0xD9D84315)
                                )
                                .border(1.5.dp, Color.White.copy(alpha = 0.85f), CircleShape)
                                .clickable { showMenu = !showMenu }
                        ) {
                            Icon(
                                imageVector = Icons.Default.Tune,
                                contentDescription = "Overlay controls menu",
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                        }

                        AnimatedVisibility(visible = showMenu) {
                            Surface(
                                shape = RoundedCornerShape(24.dp),
                                color = Color(0xEB15171D),
                                border = BorderStroke(
                                    1.dp,
                                    Color.White.copy(alpha = 0.25f)
                                ),
                                modifier = Modifier.padding(start = 6.dp, end = 12.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier
                                        .horizontalScroll(rememberScrollState())
                                        .padding(horizontal = 10.dp, vertical = 4.dp)
                                ) {
                                    ControllerType.entries.forEach { type ->
                                        FilterChip(
                                            selected = settings.type == type,
                                            onClick = {
                                                editMode = false
                                                fullScreenMouseOnly = false
                                                ControllerSettingsStore.setType(type)
                                                if (shizukuState.isAuthorized) {
                                                    ShizukuHelper.connectVirtualController(type)
                                                }
                                            },
                                            label = { Text(type.shortName, fontSize = 11.sp) },
                                            colors = FilterChipDefaults.filterChipColors(
                                                selectedContainerColor = Color(0xFFFF8F00),
                                                selectedLabelColor = Color.Black
                                            )
                                        )
                                    }
                                    if (isCustomMode) {
                                        IconButton(onClick = { ControllerSettingsStore.resetControls(isPcMode) }) {
                                            Icon(
                                                imageVector = Icons.Default.Refresh,
                                                contentDescription = if (isPcMode) "Reset PC layout" else "Clear to mouse only",
                                                tint = Color.White
                                            )
                                        }
                                    }
                                    IconButton(onClick = {
                                        ControllerSettingsStore.saveCurrentLayoutAs("${settings.type.shortName} Overlay")
                                        onVibrate()
                                        Toast.makeText(
                                            context,
                                            "Saved ${settings.type.shortName} layout",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }) {
                                        Icon(
                                            imageVector = Icons.Default.Save,
                                            contentDescription = "Save current layout",
                                            tint = Color(0xFFFFD180)
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Slider(
                                        value = settings.opacity,
                                        onValueChange = { ControllerSettingsStore.setOpacity(it) },
                                        valueRange = 0.25f..1f,
                                        modifier = Modifier.width(82.dp)
                                    )
                                    IconButton(onClick = ::collapseOverlay) {
                                        Icon(
                                            imageVector = Icons.Default.VisibilityOff,
                                            contentDescription = "Hide all overlays except center controller icon",
                                            tint = Color.White
                                        )
                                    }
                                    IconButton(onClick = {
                                        showMenu = false
                                        ControllerSettingsStore.setEnableSettingsButton(false)
                                        Toast.makeText(context, "Settings bubble hidden. Re-enable in VirtController app.", Toast.LENGTH_SHORT).show()
                                    }) {
                                        Icon(
                                            imageVector = Icons.Default.VisibilityOff,
                                            contentDescription = "Hide orange settings bubble",
                                            tint = Color(0xFFFFB74D)
                                        )
                                    }
                                    IconButton(onClick = onClose) {
                                        Icon(
                                            imageVector = Icons.Default.Close,
                                            contentDescription = "Close overlay",
                                            tint = Color(0xFFFF5252)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // In-overlay modal panels (avoids Dialog BadTokenException inside a Service!)
        if (showKeyboardBuilder) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0x99000000))
                    .clickable(onClick = { showKeyboardBuilder = false })
                    .padding(16.dp)
            ) {
                KeyboardBuilderPanel(
                    onAddControl = { item -> ControllerSettingsStore.addControl(isPcMode, item) },
                    onLoadPcPreset = {
                        if (isPcMode) {
                            ControllerSettingsStore.resetControls(isPcMode = true)
                        } else {
                            ControllerSettingsStore.loadPcPresetIntoKbm()
                        }
                    },
                    onClearAll = { ControllerSettingsStore.resetControls(isPcMode = false) },
                    onDismiss = { showKeyboardBuilder = false },
                    modifier = Modifier
                        .widthIn(max = 560.dp)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {}
                        )
                )
            }
        }

        editingItem?.let { current ->
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0x99000000))
                    .clickable(onClick = { editingItem = null })
                    .padding(16.dp)
            ) {
                ButtonEditorPanel(
                    item = current,
                    onSave = { updated -> ControllerSettingsStore.updateControl(isPcMode, updated) },
                    onDuplicate = { copy -> ControllerSettingsStore.addControl(isPcMode, copy) },
                    onDelete = { id -> ControllerSettingsStore.deleteControl(isPcMode, id) },
                    onDismiss = { editingItem = null },
                    allowTextEditing = false,
                    modifier = Modifier
                        .widthIn(max = 480.dp)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {}
                        )
                )
            }
        }
    }
}

/**
 * Single lifecycle, ViewModelStore, and SavedStateRegistry owner so Compose renders
 * reliably inside a WindowManager Service overlay without leaking or crashing.
 */
class ServiceLifecycleOwner :
    LifecycleOwner,
    ViewModelStoreOwner,
    SavedStateRegistryOwner {

    private val lifecycleRegistry = LifecycleRegistry(this)
    private val savedStateRegistryController = SavedStateRegistryController.create(this)
    override val viewModelStore: ViewModelStore = ViewModelStore()

    override val lifecycle: Lifecycle
        get() = lifecycleRegistry

    override val savedStateRegistry: SavedStateRegistry
        get() = savedStateRegistryController.savedStateRegistry

    fun onStart() {
        savedStateRegistryController.performRestore(null)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_START)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
    }

    fun onDestroy() {
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
        viewModelStore.clear()
    }
}
