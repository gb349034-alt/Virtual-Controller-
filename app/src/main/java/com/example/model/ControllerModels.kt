package com.example.model

import android.content.Context
import android.view.KeyEvent
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean

enum class ControllerType(val displayName: String, val shortName: String) {
    XBOX("Xbox Series / One", "Xbox"),
    PLAYSTATION("PlayStation DualSense", "PS"),
    SWITCH("Nintendo Switch Pro", "Switch"),
    PC("PC Mode", "PC"),
    KEYBOARD_MOUSE("Keyboard & Mouse", "KB/M"),
    ROKU_REMOTE("Roku TV Remote", "Roku Remote"),
    RETRO_PHONE("Retro Phone (Nokia)", "Retro Phone")
}

enum class ControllerUiStyle(val displayName: String, val shortName: String, val description: String) {
    GEFORCE_NOW(
        displayName = "GeForce NOW Style",
        shortName = "GeForce NOW",
        description = "Minimalist outlined circles, dotted thumbsticks, top Select/Start pills"
    ),
    GAMEHUB_EMULATOR(
        displayName = "Gamehub Emulator Style",
        shortName = "Gamehub",
        description = "Slanted wing triggers, frosted radial glow buttons, pointed D-Pad tiles, bottom View/Menu pills"
    )
}

enum class DpadMode(val displayName: String, val shortName: String, val description: String) {
    BUTTONS(
        displayName = "Button D-Pad",
        shortName = "Buttons",
        description = "4 separate directional buttons you tap individually"
    ),
    CONNECTED_SWIPE(
        displayName = "Connected Swipe D-Pad",
        shortName = "Swipe Cross",
        description = "1 connected cross D-Pad you can smoothly swipe across with diagonals"
    )
}

enum class ButtonId {
    DPAD_UP, DPAD_DOWN, DPAD_LEFT, DPAD_RIGHT,
    BTN_A, BTN_B, BTN_X, BTN_Y,
    BTN_L1, BTN_R1, BTN_L2, BTN_R2,
    BTN_L3, BTN_R3,
    BTN_SELECT, BTN_START, BTN_HOME,
    LEFT_STICK, RIGHT_STICK
}

enum class FaceGlyph {
    TEXT,
    PS_TRIANGLE,
    PS_CIRCLE,
    PS_CROSS,
    PS_SQUARE
}

data class ButtonSpec(
    val id: ButtonId,
    val label: String,
    val keyCode: Int,
    val glyph: FaceGlyph = FaceGlyph.TEXT
)

/**
 * Saved position offset (fraction of screen width/height), size multiplier, width ratio,
 * icon shape, and optional custom label for each button or analog stick in
 * Xbox / PlayStation / Switch modes.
 */
data class GamepadLayoutAdjustment(
    val offsetXFrac: Float = 0f,
    val offsetYFrac: Float = 0f,
    val sizeScale: Float = 1.0f,
    val widthRatio: Float = 1.0f,
    val shape: ControlShape? = null,
    val customLabel: String? = null
)

/**
 * User-named preset saving a complete controller layout (either Xbox/PS/Switch
 * button/stick customizations or PC/KB&M custom controls list).
 */
data class SavedCustomLayout(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val type: ControllerType,
    val gamepadAdjustments: Map<ButtonId, GamepadLayoutAdjustment> = emptyMap(),
    val customItems: List<CustomControlItem> = emptyList()
)

data class ControllerProfile(
    val name: String,
    val type: ControllerType,
    val lt: ButtonSpec,
    val lb: ButtonSpec,
    val rb: ButtonSpec,
    val rt: ButtonSpec,
    val l3: ButtonSpec,
    val r3: ButtonSpec,
    val select: ButtonSpec,
    val start: ButtonSpec,
    val home: ButtonSpec,
    val dpadUp: ButtonSpec,
    val dpadDown: ButtonSpec,
    val dpadLeft: ButtonSpec,
    val dpadRight: ButtonSpec,
    val faceTop: ButtonSpec,
    val faceRight: ButtonSpec,
    val faceBottom: ButtonSpec,
    val faceLeft: ButtonSpec
) {
    companion object DefaultProfiles {
        private val sharedDpadUp = ButtonSpec(ButtonId.DPAD_UP, "Up", KeyEvent.KEYCODE_DPAD_UP)
        private val sharedDpadDown = ButtonSpec(ButtonId.DPAD_DOWN, "Down", KeyEvent.KEYCODE_DPAD_DOWN)
        private val sharedDpadLeft = ButtonSpec(ButtonId.DPAD_LEFT, "Left", KeyEvent.KEYCODE_DPAD_LEFT)
        private val sharedDpadRight = ButtonSpec(ButtonId.DPAD_RIGHT, "Right", KeyEvent.KEYCODE_DPAD_RIGHT)
        private val sharedSelect = ButtonSpec(ButtonId.BTN_SELECT, "Select", KeyEvent.KEYCODE_BUTTON_SELECT)
        private val sharedStart = ButtonSpec(ButtonId.BTN_START, "Start", KeyEvent.KEYCODE_BUTTON_START)
        private val sharedHome = ButtonSpec(ButtonId.BTN_HOME, "Home", KeyEvent.KEYCODE_BUTTON_MODE)

        val xboxDefault = ControllerProfile(
            name = "Xbox Layout",
            type = ControllerType.XBOX,
            lt = ButtonSpec(ButtonId.BTN_L2, "LT", KeyEvent.KEYCODE_BUTTON_L2),
            lb = ButtonSpec(ButtonId.BTN_L1, "LB", KeyEvent.KEYCODE_BUTTON_L1),
            rb = ButtonSpec(ButtonId.BTN_R1, "RB", KeyEvent.KEYCODE_BUTTON_R1),
            rt = ButtonSpec(ButtonId.BTN_R2, "RT", KeyEvent.KEYCODE_BUTTON_R2),
            l3 = ButtonSpec(ButtonId.BTN_L3, "L3", KeyEvent.KEYCODE_BUTTON_THUMBL),
            r3 = ButtonSpec(ButtonId.BTN_R3, "R3", KeyEvent.KEYCODE_BUTTON_THUMBR),
            select = sharedSelect,
            start = sharedStart,
            home = sharedHome,
            dpadUp = sharedDpadUp,
            dpadDown = sharedDpadDown,
            dpadLeft = sharedDpadLeft,
            dpadRight = sharedDpadRight,
            faceTop = ButtonSpec(ButtonId.BTN_Y, "Y", KeyEvent.KEYCODE_BUTTON_Y),
            faceRight = ButtonSpec(ButtonId.BTN_B, "B", KeyEvent.KEYCODE_BUTTON_B),
            faceBottom = ButtonSpec(ButtonId.BTN_A, "A", KeyEvent.KEYCODE_BUTTON_A),
            faceLeft = ButtonSpec(ButtonId.BTN_X, "X", KeyEvent.KEYCODE_BUTTON_X)
        )

        val playstationDefault = ControllerProfile(
            name = "PlayStation Layout",
            type = ControllerType.PLAYSTATION,
            lt = ButtonSpec(ButtonId.BTN_L2, "L2", KeyEvent.KEYCODE_BUTTON_L2),
            lb = ButtonSpec(ButtonId.BTN_L1, "L1", KeyEvent.KEYCODE_BUTTON_L1),
            rb = ButtonSpec(ButtonId.BTN_R1, "R1", KeyEvent.KEYCODE_BUTTON_R1),
            rt = ButtonSpec(ButtonId.BTN_R2, "R2", KeyEvent.KEYCODE_BUTTON_R2),
            l3 = ButtonSpec(ButtonId.BTN_L3, "L3", KeyEvent.KEYCODE_BUTTON_THUMBL),
            r3 = ButtonSpec(ButtonId.BTN_R3, "R3", KeyEvent.KEYCODE_BUTTON_THUMBR),
            select = sharedSelect,
            start = sharedStart,
            home = sharedHome,
            dpadUp = sharedDpadUp,
            dpadDown = sharedDpadDown,
            dpadLeft = sharedDpadLeft,
            dpadRight = sharedDpadRight,
            faceTop = ButtonSpec(ButtonId.BTN_Y, "△", KeyEvent.KEYCODE_BUTTON_Y, FaceGlyph.PS_TRIANGLE),
            faceRight = ButtonSpec(ButtonId.BTN_B, "○", KeyEvent.KEYCODE_BUTTON_B, FaceGlyph.PS_CIRCLE),
            faceBottom = ButtonSpec(ButtonId.BTN_A, "✕", KeyEvent.KEYCODE_BUTTON_A, FaceGlyph.PS_CROSS),
            faceLeft = ButtonSpec(ButtonId.BTN_X, "□", KeyEvent.KEYCODE_BUTTON_X, FaceGlyph.PS_SQUARE)
        )

        val switchDefault = ControllerProfile(
            name = "Switch Layout",
            type = ControllerType.SWITCH,
            lt = ButtonSpec(ButtonId.BTN_L2, "ZL", KeyEvent.KEYCODE_BUTTON_L2),
            lb = ButtonSpec(ButtonId.BTN_L1, "L", KeyEvent.KEYCODE_BUTTON_L1),
            rb = ButtonSpec(ButtonId.BTN_R1, "R", KeyEvent.KEYCODE_BUTTON_R1),
            rt = ButtonSpec(ButtonId.BTN_R2, "ZR", KeyEvent.KEYCODE_BUTTON_R2),
            l3 = ButtonSpec(ButtonId.BTN_L3, "LS", KeyEvent.KEYCODE_BUTTON_THUMBL),
            r3 = ButtonSpec(ButtonId.BTN_R3, "RS", KeyEvent.KEYCODE_BUTTON_THUMBR),
            select = sharedSelect,
            start = sharedStart,
            home = sharedHome,
            dpadUp = sharedDpadUp,
            dpadDown = sharedDpadDown,
            dpadLeft = sharedDpadLeft,
            dpadRight = sharedDpadRight,
            faceTop = ButtonSpec(ButtonId.BTN_Y, "X", KeyEvent.KEYCODE_BUTTON_X),
            faceRight = ButtonSpec(ButtonId.BTN_B, "A", KeyEvent.KEYCODE_BUTTON_A),
            faceBottom = ButtonSpec(ButtonId.BTN_A, "B", KeyEvent.KEYCODE_BUTTON_B),
            faceLeft = ButtonSpec(ButtonId.BTN_X, "Y", KeyEvent.KEYCODE_BUTTON_Y)
        )

        fun forType(type: ControllerType): ControllerProfile = when (type) {
            ControllerType.PLAYSTATION -> playstationDefault
            ControllerType.SWITCH -> switchDefault
            else -> xboxDefault
        }
    }
}

data class ControllerSettings(
    val type: ControllerType = ControllerType.XBOX,
    val opacity: Float = 0.9f,
    val scale: Float = 1.0f,
    val hapticFeedback: Boolean = true,
    val overlayRunning: Boolean = false,
    // Settings-gated special buttons
    val enableTurboButton: Boolean = false,
    val enableHoldButton: Boolean = false,
    val enableAfkButton: Boolean = false,
    val turboIntervalMs: Int = 80,
    val afkTargetLabel: String = "A",
    val afkTargetKeyCode: Int = KeyEvent.KEYCODE_BUTTON_A,
    val afkTargetActionType: ControlActionType = ControlActionType.GAMEPAD_BUTTON,
    val afkCooldownMs: Int = 500,
    val mouseSensitivity: Float = 1.4f,
    // Touch Screen Off mode (blocks direct screen taps from underlying apps)
    val enableTouchOffButton: Boolean = true,
    val volumeButtonRestoresTouch: Boolean = true,
    // Touch-aim option: empty right side of screen acts as Right Analog Stick
    val rightSideAsRightStick: Boolean = false,
    // Controller visual theme/layout style (GeForce NOW vs Gamehub Emulator)
    val uiStyle: ControllerUiStyle = ControllerUiStyle.GEFORCE_NOW,
    // Floating settings menu button visibility & draggable position
    val enableSettingsButton: Boolean = true,
    val settingsButtonXFrac: Float = 0.03f,
    val settingsButtonYFrac: Float = 0.88f,
    // Hidden gamepad buttons (toggled on/off in settings)
    val hiddenButtonIds: Set<ButtonId> = emptySet(),
    // D-Pad style (separate buttons vs connected swipeable cross)
    val dpadMode: DpadMode = DpadMode.BUTTONS,
    // Quick TAB focus button on controller/overlay
    val enableTabButton: Boolean = true,
    // Desktop site browser settings
    val desktopSiteMode: Boolean = true,
    val browserHomeUrl: String = "https://www.google.com",
    // Macro / Gesture loop recorder chip toggle
    val enableMacroButton: Boolean = true,
    // Gemini AI Vision Agent (Bring Your Own API Key - API not included)
    val enableGeminiMode: Boolean = true,
    val geminiApiKey: String = "",
    val geminiModel: String = "gemini-2.5-flash",
    val geminiPrompt: String = "Observe the screen and play/interact intelligently toward the goal.",
    val geminiIntervalMs: Int = 1800,
    // Live runtime toggles (not persisted)
    val turboArmed: Boolean = false,
    val holdArmed: Boolean = false,
    val afkActive: Boolean = false,
    val touchScreenOffActive: Boolean = false
)

/**
 * Shared reactive state between the main app and the live OverlayControllerService,
 * backed by SharedPreferences for persistence across restarts.
 */
object ControllerSettingsStore {
    private val initialized = AtomicBoolean(false)
    private var appContext: Context? = null

    private val _settings = MutableStateFlow(ControllerSettings())
    val settings: StateFlow<ControllerSettings> = _settings.asStateFlow()

    private val _pcControls = MutableStateFlow(KeyboardCatalog.defaultPcLayout())
    val pcControls: StateFlow<List<CustomControlItem>> = _pcControls.asStateFlow()

    // Keyboard & Mouse Mode starts BLANK (mouse touchpad only + Keyboard icon to add buttons)
    private val _kbmControls = MutableStateFlow<List<CustomControlItem>>(emptyList())
    val kbmControls: StateFlow<List<CustomControlItem>> = _kbmControls.asStateFlow()

    // Per-mode customizable button/stick offsets, sizes, shapes, and labels for Xbox / PS / Switch
    private val _gamepadLayouts = MutableStateFlow<Map<ControllerType, Map<ButtonId, GamepadLayoutAdjustment>>>(emptyMap())
    val gamepadLayouts: StateFlow<Map<ControllerType, Map<ButtonId, GamepadLayoutAdjustment>>> = _gamepadLayouts.asStateFlow()

    // Named user-saved custom layouts across all 5 modes
    private val _savedLayouts = MutableStateFlow<List<SavedCustomLayout>>(emptyList())
    val savedLayouts: StateFlow<List<SavedCustomLayout>> = _savedLayouts.asStateFlow()

    fun init(context: Context) {
        val ctx = context.applicationContext
        appContext = ctx
        if (initialized.compareAndSet(false, true)) {
            _settings.value = CustomLayoutStorage.loadSettings(ctx)
            _pcControls.value = CustomLayoutStorage.loadControls(ctx, isPcMode = true)
            _kbmControls.value = CustomLayoutStorage.loadControls(ctx, isPcMode = false)
            _gamepadLayouts.value = CustomLayoutStorage.loadGamepadLayouts(ctx)
            _savedLayouts.value = CustomLayoutStorage.loadSavedLayouts(ctx)
        }
    }

    private fun persistSettings() {
        appContext?.let { CustomLayoutStorage.saveSettings(it, _settings.value) }
    }

    fun setType(type: ControllerType) {
        _settings.update { it.copy(type = type) }
        persistSettings()
    }

    fun setOpacity(opacity: Float) {
        _settings.update { it.copy(opacity = opacity.coerceIn(0.2f, 1.0f)) }
        persistSettings()
    }

    fun setScale(scale: Float) {
        _settings.update { it.copy(scale = scale.coerceIn(0.75f, 1.25f)) }
        persistSettings()
    }

    fun setHapticFeedback(enabled: Boolean) {
        _settings.update { it.copy(hapticFeedback = enabled) }
        persistSettings()
    }

    fun setOverlayRunning(running: Boolean) {
        _settings.update { it.copy(overlayRunning = running) }
    }

    fun setEnableTurboButton(enabled: Boolean) {
        _settings.update {
            it.copy(enableTurboButton = enabled, turboArmed = if (enabled) it.turboArmed else false)
        }
        persistSettings()
    }

    fun setEnableHoldButton(enabled: Boolean) {
        _settings.update {
            it.copy(enableHoldButton = enabled, holdArmed = if (enabled) it.holdArmed else false)
        }
        persistSettings()
    }

    fun setEnableAfkButton(enabled: Boolean) {
        _settings.update {
            it.copy(enableAfkButton = enabled, afkActive = if (enabled) it.afkActive else false)
        }
        persistSettings()
    }

    fun setTurboIntervalMs(ms: Int) {
        _settings.update { it.copy(turboIntervalMs = ms.coerceIn(30, 1000)) }
        persistSettings()
    }

    fun setAfkTarget(label: String, keyCode: Int, actionType: ControlActionType) {
        _settings.update {
            it.copy(
                afkTargetLabel = label,
                afkTargetKeyCode = keyCode,
                afkTargetActionType = actionType
            )
        }
        persistSettings()
    }

    fun setAfkCooldownMs(ms: Int) {
        _settings.update { it.copy(afkCooldownMs = ms.coerceIn(50, 10000)) }
        persistSettings()
    }

    fun setMouseSensitivity(sensitivity: Float) {
        _settings.update { it.copy(mouseSensitivity = sensitivity.coerceIn(0.3f, 4.0f)) }
        persistSettings()
    }

    fun toggleTurboArmed() {
        _settings.update { it.copy(turboArmed = !it.turboArmed) }
    }

    fun toggleHoldArmed() {
        _settings.update { it.copy(holdArmed = !it.holdArmed) }
    }

    fun setAfkActive(active: Boolean) {
        _settings.update { it.copy(afkActive = active) }
    }

    fun setEnableTouchOffButton(enabled: Boolean) {
        _settings.update {
            it.copy(
                enableTouchOffButton = enabled,
                touchScreenOffActive = if (enabled) it.touchScreenOffActive else false
            )
        }
        persistSettings()
    }

    fun setVolumeButtonRestoresTouch(enabled: Boolean) {
        _settings.update { it.copy(volumeButtonRestoresTouch = enabled) }
        persistSettings()
    }

    fun setRightSideAsRightStick(enabled: Boolean) {
        _settings.update { it.copy(rightSideAsRightStick = enabled) }
        persistSettings()
    }

    fun setUiStyle(style: ControllerUiStyle) {
        _settings.update { it.copy(uiStyle = style) }
        persistSettings()
    }

    fun setEnableSettingsButton(enabled: Boolean) {
        _settings.update { it.copy(enableSettingsButton = enabled) }
        persistSettings()
    }

    fun setSettingsButtonPosition(x: Float, y: Float) {
        _settings.update { it.copy(settingsButtonXFrac = x, settingsButtonYFrac = y) }
        persistSettings()
    }

    fun toggleButtonHidden(buttonId: ButtonId) {
        _settings.update { s ->
            val next = if (s.hiddenButtonIds.contains(buttonId)) {
                s.hiddenButtonIds - buttonId
            } else {
                s.hiddenButtonIds + buttonId
            }
            s.copy(hiddenButtonIds = next)
        }
        persistSettings()
    }

    fun selectAllButtons() {
        _settings.update { it.copy(hiddenButtonIds = emptySet()) }
        persistSettings()
    }

    fun deselectAllButtons() {
        _settings.update { it.copy(hiddenButtonIds = ButtonId.entries.toSet()) }
        persistSettings()
    }

    fun setDpadMode(mode: DpadMode) {
        _settings.update { it.copy(dpadMode = mode) }
        persistSettings()
    }

    fun setEnableTabButton(enabled: Boolean) {
        _settings.update { it.copy(enableTabButton = enabled) }
        persistSettings()
    }

    fun setDesktopSiteMode(enabled: Boolean) {
        _settings.update { it.copy(desktopSiteMode = enabled) }
        persistSettings()
    }

    fun setBrowserHomeUrl(url: String) {
        _settings.update { it.copy(browserHomeUrl = url.trim().ifBlank { "https://www.google.com" }) }
        persistSettings()
    }

    fun setEnableMacroButton(enabled: Boolean) {
        _settings.update { it.copy(enableMacroButton = enabled) }
        persistSettings()
    }

    fun setEnableGeminiMode(enabled: Boolean) {
        _settings.update { it.copy(enableGeminiMode = enabled) }
        persistSettings()
    }

    fun setGeminiApiKey(key: String) {
        _settings.update { it.copy(geminiApiKey = key.trim()) }
        persistSettings()
    }

    fun setGeminiModel(model: String) {
        _settings.update { it.copy(geminiModel = model.trim().ifBlank { "gemini-2.5-flash" }) }
        persistSettings()
    }

    fun setGeminiPrompt(prompt: String) {
        _settings.update { it.copy(geminiPrompt = prompt) }
        persistSettings()
    }

    fun setGeminiIntervalMs(ms: Int) {
        _settings.update { it.copy(geminiIntervalMs = ms.coerceIn(700, 10000)) }
        persistSettings()
    }

    fun setTouchScreenOffActive(active: Boolean) {
        _settings.update { it.copy(touchScreenOffActive = active) }
    }

    fun toggleTouchScreenOff() {
        _settings.update { it.copy(touchScreenOffActive = !it.touchScreenOffActive) }
    }

    // === Custom Controls CRUD (PC & Keyboard/Mouse modes) ===

    fun controlsFlowFor(type: ControllerType): StateFlow<List<CustomControlItem>> =
        if (type == ControllerType.PC) _pcControls else _kbmControls

    private fun updateControls(isPcMode: Boolean, list: List<CustomControlItem>) {
        if (isPcMode) _pcControls.value = list else _kbmControls.value = list
        appContext?.let { CustomLayoutStorage.saveControls(it, isPcMode, list) }
    }

    fun addControl(isPcMode: Boolean, item: CustomControlItem) {
        val current = if (isPcMode) _pcControls.value else _kbmControls.value
        updateControls(isPcMode, current + item)
    }

    fun updateControl(isPcMode: Boolean, updated: CustomControlItem) {
        val current = if (isPcMode) _pcControls.value else _kbmControls.value
        updateControls(isPcMode, current.map { if (it.id == updated.id) updated else it })
    }

    fun deleteControl(isPcMode: Boolean, id: String) {
        val current = if (isPcMode) _pcControls.value else _kbmControls.value
        updateControls(isPcMode, current.filterNot { it.id == id })
    }

    fun resetControls(isPcMode: Boolean) {
        updateControls(isPcMode, if (isPcMode) KeyboardCatalog.defaultPcLayout() else emptyList())
    }

    fun loadPcPresetIntoKbm() {
        updateControls(isPcMode = false, KeyboardCatalog.defaultPcLayout().map {
            it.copy(id = "kbm_${it.id}")
        })
    }

    // === Standard Gamepad (Xbox / PS / Switch) Layout Customization ===

    fun updateGamepadAdjustment(
        type: ControllerType,
        buttonId: ButtonId,
        adjustment: GamepadLayoutAdjustment
    ) {
        val clamped = adjustment.copy(
            offsetXFrac = adjustment.offsetXFrac.coerceIn(-0.6f, 0.6f),
            offsetYFrac = adjustment.offsetYFrac.coerceIn(-0.6f, 0.6f),
            sizeScale = adjustment.sizeScale.coerceIn(0.6f, 1.8f),
            widthRatio = adjustment.widthRatio.coerceIn(0.8f, 2.5f)
        )
        _gamepadLayouts.update { current ->
            val typeMap = current[type].orEmpty().toMutableMap()
            typeMap[buttonId] = clamped
            val updated = current + (type to typeMap)
            appContext?.let { CustomLayoutStorage.saveGamepadLayouts(it, updated) }
            updated
        }
    }

    fun resetGamepadButton(type: ControllerType, buttonId: ButtonId) {
        _gamepadLayouts.update { current ->
            val typeMap = current[type].orEmpty().toMutableMap()
            typeMap.remove(buttonId)
            val updated = current + (type to typeMap)
            appContext?.let { CustomLayoutStorage.saveGamepadLayouts(it, updated) }
            updated
        }
    }

    fun resetGamepadLayout(type: ControllerType) {
        _gamepadLayouts.update { current ->
            val updated = current - type
            appContext?.let { CustomLayoutStorage.saveGamepadLayouts(it, updated) }
            updated
        }
    }

    // === User-Saved Named Custom Layouts (all 5 modes) ===

    fun saveCurrentLayoutAs(rawName: String): SavedCustomLayout {
        val type = _settings.value.type
        val name = rawName.trim().ifEmpty { "${type.shortName} Layout ${_savedLayouts.value.size + 1}" }
        val isCustomMode = type == ControllerType.PC || type == ControllerType.KEYBOARD_MOUSE
        val preset = SavedCustomLayout(
            id = UUID.randomUUID().toString(),
            name = name,
            type = type,
            gamepadAdjustments = if (isCustomMode) emptyMap() else _gamepadLayouts.value[type].orEmpty().toMap(),
            customItems = if (isCustomMode) {
                (if (type == ControllerType.PC) _pcControls.value else _kbmControls.value).toList()
            } else {
                emptyList()
            }
        )
        _savedLayouts.update { current ->
            val updated = listOf(preset) + current
            appContext?.let { CustomLayoutStorage.saveSavedLayouts(it, updated) }
            updated
        }
        return preset
    }

    fun loadSavedLayout(layoutId: String): SavedCustomLayout? {
        val preset = _savedLayouts.value.firstOrNull { it.id == layoutId } ?: return null
        setType(preset.type)
        val isCustomMode = preset.type == ControllerType.PC || preset.type == ControllerType.KEYBOARD_MOUSE
        if (isCustomMode) {
            updateControls(preset.type == ControllerType.PC, preset.customItems)
        } else {
            _gamepadLayouts.update { current ->
                val updated = current + (preset.type to preset.gamepadAdjustments)
                appContext?.let { CustomLayoutStorage.saveGamepadLayouts(it, updated) }
                updated
            }
        }
        return preset
    }

    fun deleteSavedLayout(layoutId: String) {
        _savedLayouts.update { current ->
            val updated = current.filterNot { it.id == layoutId }
            appContext?.let { CustomLayoutStorage.saveSavedLayouts(it, updated) }
            updated
        }
    }
}
