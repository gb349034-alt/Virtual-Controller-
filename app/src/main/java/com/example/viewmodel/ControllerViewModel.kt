package com.example.viewmodel

import android.app.Application
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings
import androidx.lifecycle.AndroidViewModel
import com.example.model.ButtonId
import com.example.model.ControlActionType
import com.example.model.ControllerProfile
import com.example.model.ControllerSettings
import com.example.model.ControllerSettingsStore
import com.example.model.ControllerType
import com.example.model.CustomControlItem
import com.example.model.GamepadLayoutAdjustment
import com.example.ai.GeminiAgentController
import com.example.ai.GeminiAgentUiState
import com.example.model.DpadMode
import com.example.model.MacroRecorder
import com.example.model.MacroUiState
import com.example.model.RecordedMacro
import com.example.model.SavedCustomLayout
import com.example.service.OverlayControllerService
import com.example.shizuku.ShizukuHelper
import com.example.shizuku.ShizukuUiState
import kotlinx.coroutines.flow.StateFlow

class ControllerViewModel(application: Application) : AndroidViewModel(application) {

    val shizukuState: StateFlow<ShizukuUiState> = ShizukuHelper.state
    val settings: StateFlow<ControllerSettings> = ControllerSettingsStore.settings
    val macroState: StateFlow<MacroUiState> = MacroRecorder.state
    val geminiState: StateFlow<GeminiAgentUiState> = GeminiAgentController.state
    val pcControls: StateFlow<List<CustomControlItem>> = ControllerSettingsStore.pcControls
    val kbmControls: StateFlow<List<CustomControlItem>> = ControllerSettingsStore.kbmControls
    val gamepadLayouts: StateFlow<Map<ControllerType, Map<ButtonId, GamepadLayoutAdjustment>>> =
        ControllerSettingsStore.gamepadLayouts
    val savedLayouts: StateFlow<List<SavedCustomLayout>> = ControllerSettingsStore.savedLayouts

    init {
        ShizukuHelper.init(application)
    }

    fun currentProfile(): ControllerProfile =
        ControllerProfile.forType(settings.value.type)

    fun refreshShizukuStatus() {
        ShizukuHelper.refreshState()
    }

    fun requestShizukuPermission(): Boolean {
        return ShizukuHelper.requestPermission()
    }

    fun connectVirtualController() {
        ShizukuHelper.connectVirtualController(settings.value.type)
    }

    fun disconnectVirtualController() {
        ShizukuHelper.disconnectVirtualController()
    }

    fun openShizukuApp(context: Context): Boolean {
        return ShizukuHelper.openShizukuApp(context)
    }

    fun selectControllerType(type: ControllerType) {
        ControllerSettingsStore.setType(type)
        if (shizukuState.value.isAuthorized) {
            ShizukuHelper.connectVirtualController(type)
        }
    }

    fun setOpacity(opacity: Float) {
        ControllerSettingsStore.setOpacity(opacity)
    }

    fun setScale(scale: Float) {
        ControllerSettingsStore.setScale(scale)
    }

    fun setHapticFeedback(enabled: Boolean) {
        ControllerSettingsStore.setHapticFeedback(enabled)
    }

    // === Special buttons (Settings-gated) & Mouse ===

    fun setEnableTurboButton(enabled: Boolean) {
        ControllerSettingsStore.setEnableTurboButton(enabled)
    }

    fun setEnableHoldButton(enabled: Boolean) {
        ControllerSettingsStore.setEnableHoldButton(enabled)
    }

    fun setEnableAfkButton(enabled: Boolean) {
        if (!enabled) {
            ShizukuHelper.stopAfkLoop()
        }
        ControllerSettingsStore.setEnableAfkButton(enabled)
    }

    fun setTurboIntervalMs(ms: Int) {
        ControllerSettingsStore.setTurboIntervalMs(ms)
    }

    fun setAfkTarget(label: String, keyCode: Int, actionType: ControlActionType) {
        ControllerSettingsStore.setAfkTarget(label, keyCode, actionType)
    }

    fun setAfkCooldownMs(ms: Int) {
        ControllerSettingsStore.setAfkCooldownMs(ms)
    }

    fun setMouseSensitivity(sensitivity: Float) {
        ControllerSettingsStore.setMouseSensitivity(sensitivity)
    }

    fun setEnableTouchOffButton(enabled: Boolean) {
        ControllerSettingsStore.setEnableTouchOffButton(enabled)
    }

    fun setVolumeButtonRestoresTouch(enabled: Boolean) {
        ControllerSettingsStore.setVolumeButtonRestoresTouch(enabled)
    }

    fun setTouchScreenOffActive(active: Boolean) {
        ControllerSettingsStore.setTouchScreenOffActive(active)
    }

    fun toggleTouchScreenOff() {
        if (settings.value.hapticFeedback) triggerHaptic()
        ControllerSettingsStore.toggleTouchScreenOff()
    }

    fun toggleTurboArmed() {
        if (settings.value.hapticFeedback) triggerHaptic()
        ControllerSettingsStore.toggleTurboArmed()
    }

    fun toggleHoldArmed() {
        if (settings.value.hapticFeedback) triggerHaptic()
        ControllerSettingsStore.toggleHoldArmed()
    }

    fun toggleAfkLoop() {
        if (settings.value.hapticFeedback) triggerHaptic()
        ShizukuHelper.toggleAfkLoop()
    }

    fun stopAllAutomation() {
        ShizukuHelper.stopAllAutomation()
    }

    // === Unified input dispatching ===

    fun handleActionPress(actionType: ControlActionType, keyCode: Int, label: String) {
        if (settings.value.hapticFeedback && actionType != ControlActionType.NONE) {
            triggerHaptic()
        }
        ShizukuHelper.handleActionPress(actionType, keyCode, label)
    }

    fun handleActionRelease(actionType: ControlActionType, keyCode: Int, label: String) {
        ShizukuHelper.handleActionRelease(actionType, keyCode, label)
    }

    fun setButtonPressed(keyCode: Int, pressed: Boolean, label: String) {
        if (pressed && settings.value.hapticFeedback) {
            triggerHaptic()
        }
        if (pressed) {
            ShizukuHelper.handleActionPress(ControlActionType.GAMEPAD_BUTTON, keyCode, label)
        } else {
            ShizukuHelper.handleActionRelease(ControlActionType.GAMEPAD_BUTTON, keyCode, label)
        }
    }

    fun injectButtonPress(keyCode: Int, label: String) {
        if (settings.value.hapticFeedback) {
            triggerHaptic()
        }
        ShizukuHelper.injectKeyEvent(keyCode, label)
    }

    fun updateAnalogStick(isLeft: Boolean, x: Float, y: Float) {
        ShizukuHelper.updateAnalogStick(isLeft, x, y)
    }

    fun releaseAnalogStick(isLeft: Boolean) {
        ShizukuHelper.releaseAnalogStick(isLeft)
    }

    fun sendMouseMove(dx: Float, dy: Float, maxW: Float, maxH: Float) {
        ShizukuHelper.sendMouseMove(dx, dy, maxW, maxH)
    }

    fun sendMouseButton(button: Int, pressed: Boolean) {
        val label = when (button) {
            1 -> "LMB"
            2 -> "RMB"
            else -> "MMB"
        }
        if (pressed && settings.value.hapticFeedback) {
            triggerHaptic()
        }
        ShizukuHelper.sendMouseButton(button, pressed, label)
    }

    fun sendMouseScroll(vScroll: Float) {
        ShizukuHelper.sendMouseScroll(vScroll)
    }

    fun resetControllerState() {
        ShizukuHelper.stopAllAutomation()
    }

    // === Custom Controls CRUD (PC & Keyboard/Mouse modes) ===

    fun addControl(isPcMode: Boolean, item: CustomControlItem) {
        ControllerSettingsStore.addControl(isPcMode, item)
    }

    fun updateControl(isPcMode: Boolean, item: CustomControlItem) {
        ControllerSettingsStore.updateControl(isPcMode, item)
    }

    fun deleteControl(isPcMode: Boolean, id: String) {
        ControllerSettingsStore.deleteControl(isPcMode, id)
    }

    fun resetControls(isPcMode: Boolean) {
        ControllerSettingsStore.resetControls(isPcMode)
    }

    fun loadPcPresetIntoKbm() {
        ControllerSettingsStore.loadPcPresetIntoKbm()
    }

    fun updateGamepadAdjustment(
        type: ControllerType,
        buttonId: ButtonId,
        adjustment: GamepadLayoutAdjustment
    ) {
        ControllerSettingsStore.updateGamepadAdjustment(type, buttonId, adjustment)
    }

    fun resetGamepadButton(type: ControllerType, buttonId: ButtonId) {
        ControllerSettingsStore.resetGamepadButton(type, buttonId)
    }

    fun resetGamepadLayout(type: ControllerType) {
        ControllerSettingsStore.resetGamepadLayout(type)
    }

    fun setRightSideAsRightStick(enabled: Boolean) {
        ControllerSettingsStore.setRightSideAsRightStick(enabled)
    }

    fun setUiStyle(style: com.example.model.ControllerUiStyle) {
        ControllerSettingsStore.setUiStyle(style)
    }

    fun setEnableSettingsButton(enabled: Boolean) {
        ControllerSettingsStore.setEnableSettingsButton(enabled)
    }

    fun setSettingsButtonPosition(x: Float, y: Float) {
        ControllerSettingsStore.setSettingsButtonPosition(x, y)
    }

    fun toggleButtonHidden(buttonId: com.example.model.ButtonId) {
        ControllerSettingsStore.toggleButtonHidden(buttonId)
    }

    fun selectAllButtons() {
        ControllerSettingsStore.selectAllButtons()
    }

    fun deselectAllButtons() {
        ControllerSettingsStore.deselectAllButtons()
    }

    // === D-Pad Mode, TAB Focus, Desktop Site Mode ===

    fun setDpadMode(mode: DpadMode) {
        ControllerSettingsStore.setDpadMode(mode)
    }

    fun setEnableTabButton(enabled: Boolean) {
        ControllerSettingsStore.setEnableTabButton(enabled)
    }

    fun setDesktopSiteMode(enabled: Boolean) {
        ControllerSettingsStore.setDesktopSiteMode(enabled)
    }

    fun setBrowserHomeUrl(url: String) {
        ControllerSettingsStore.setBrowserHomeUrl(url)
    }

    fun sendTabFocusKey(shiftHeld: Boolean = false) {
        if (settings.value.hapticFeedback) triggerHaptic()
        if (shiftHeld) {
            ShizukuHelper.sendKeyboardKey(android.view.KeyEvent.KEYCODE_SHIFT_LEFT, true, "SHIFT")
            ShizukuHelper.sendKeyboardKey(android.view.KeyEvent.KEYCODE_TAB, true, "TAB")
            ShizukuHelper.sendKeyboardKey(android.view.KeyEvent.KEYCODE_TAB, false, "TAB")
            ShizukuHelper.sendKeyboardKey(android.view.KeyEvent.KEYCODE_SHIFT_LEFT, false, "SHIFT")
        } else {
            ShizukuHelper.sendKeyboardKey(android.view.KeyEvent.KEYCODE_TAB, true, "TAB")
            ShizukuHelper.sendKeyboardKey(android.view.KeyEvent.KEYCODE_TAB, false, "TAB")
        }
    }

    // === Macro / Gesture Loop Recorder ===

    fun setEnableMacroButton(enabled: Boolean) {
        ControllerSettingsStore.setEnableMacroButton(enabled)
    }

    fun toggleMacroRecording(): RecordedMacro? {
        if (settings.value.hapticFeedback) triggerHaptic()
        return MacroRecorder.toggleRecording()
    }

    fun stopMacroRecording(name: String? = null): RecordedMacro? {
        return MacroRecorder.stopRecording(name)
    }

    fun playSelectedMacro(loop: Boolean? = null) {
        if (settings.value.hapticFeedback) triggerHaptic()
        MacroRecorder.playSelectedMacro(loop)
    }

    fun playMacro(macro: RecordedMacro, loop: Boolean = macro.loopEnabled) {
        if (settings.value.hapticFeedback) triggerHaptic()
        MacroRecorder.playMacro(macro, loop)
    }

    fun stopMacroPlayback() {
        MacroRecorder.stopPlayback()
    }

    fun toggleMacroLoopFlag(macroId: String) {
        MacroRecorder.toggleLoopFlag(macroId)
    }

    fun selectMacro(macroId: String) {
        MacroRecorder.selectMacro(macroId)
    }

    fun deleteMacro(macroId: String) {
        MacroRecorder.deleteMacro(macroId)
    }

    // === Gemini AI Mode (Bring Your Own API Key - API not included) ===

    fun setEnableGeminiMode(enabled: Boolean) {
        if (!enabled) GeminiAgentController.stop()
        ControllerSettingsStore.setEnableGeminiMode(enabled)
    }

    fun setGeminiApiKey(key: String) {
        ControllerSettingsStore.setGeminiApiKey(key)
    }

    fun setGeminiModel(model: String) {
        ControllerSettingsStore.setGeminiModel(model)
    }

    fun setGeminiPrompt(prompt: String) {
        ControllerSettingsStore.setGeminiPrompt(prompt)
    }

    fun setGeminiIntervalMs(ms: Int) {
        ControllerSettingsStore.setGeminiIntervalMs(ms)
    }

    fun geminiTakeControl() {
        if (settings.value.hapticFeedback) triggerHaptic()
        GeminiAgentController.takeControl(getApplication())
    }

    fun geminiStopControl() {
        if (settings.value.hapticFeedback) triggerHaptic()
        GeminiAgentController.stop()
    }

    fun geminiToggleControl() {
        if (settings.value.hapticFeedback) triggerHaptic()
        GeminiAgentController.toggle(getApplication())
    }

    fun geminiAskWhatToDo(question: String? = null) {
        if (settings.value.hapticFeedback) triggerHaptic()
        GeminiAgentController.askWhatToDo(getApplication(), question)
    }

    fun geminiStopAsk() {
        if (settings.value.hapticFeedback) triggerHaptic()
        GeminiAgentController.stopAsk()
    }

    fun geminiToggleAsk(question: String? = null) {
        if (settings.value.hapticFeedback) triggerHaptic()
        GeminiAgentController.toggleAsk(getApplication(), question)
    }

    fun fetchGeminiModels() {
        GeminiAgentController.fetchAvailableModels()
    }

    fun clearGeminiMemory() {
        GeminiAgentController.clearMemory(getApplication())
    }

    fun saveCurrentLayoutAs(name: String): SavedCustomLayout {
        return ControllerSettingsStore.saveCurrentLayoutAs(name)
    }

    fun loadSavedLayout(layoutId: String): SavedCustomLayout? {
        val loaded = ControllerSettingsStore.loadSavedLayout(layoutId)
        if (loaded != null && shizukuState.value.isAuthorized) {
            ShizukuHelper.connectVirtualController(loaded.type)
        }
        return loaded
    }

    fun deleteSavedLayout(layoutId: String) {
        ControllerSettingsStore.deleteSavedLayout(layoutId)
    }

    fun triggerHaptic() {
        try {
            val app = getApplication<Application>()
            val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                (app.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                app.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
            if (vibrator?.hasVibrator() == true) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    vibrator.vibrate(VibrationEffect.createOneShot(20, VibrationEffect.DEFAULT_AMPLITUDE))
                } else {
                    @Suppress("DEPRECATION")
                    vibrator.vibrate(20)
                }
            }
        } catch (_: Throwable) {
        }
    }

    fun canDrawOverlays(): Boolean = Settings.canDrawOverlays(getApplication())

    fun startOverlayService(): Boolean {
        val context = getApplication<Application>()
        if (!Settings.canDrawOverlays(context)) {
            return false
        }
        val intent = Intent(context, OverlayControllerService::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.startForegroundService(intent)
        } else {
            context.startService(intent)
        }
        return true
    }

    fun stopOverlayService() {
        val context = getApplication<Application>()
        val intent = Intent(context, OverlayControllerService::class.java)
        context.stopService(intent)
    }
}
