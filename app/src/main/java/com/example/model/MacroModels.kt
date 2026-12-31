package com.example.model

import android.content.Context
import android.os.SystemClock
import android.util.Log
import com.example.shizuku.ShizukuHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean

enum class MacroEventType {
    ACTION_DOWN,
    ACTION_UP,
    STICK_MOVE,
    MOUSE_MOVE,
    MOUSE_BUTTON,
    MOUSE_SCROLL
}

data class MacroEvent(
    val timeOffsetMs: Long,
    val type: MacroEventType,
    val actionType: ControlActionType = ControlActionType.NONE,
    val keyCode: Int = 0,
    val label: String = "",
    val isLeftStick: Boolean = true,
    val x: Float = 0f,
    val y: Float = 0f,
    val maxW: Float = 1280f,
    val maxH: Float = 720f,
    val mouseButton: Int = 1,
    val pressed: Boolean = false
)

data class RecordedMacro(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val events: List<MacroEvent>,
    val durationMs: Long,
    val loopEnabled: Boolean = true
)

data class MacroUiState(
    val isRecording: Boolean = false,
    val isPlaying: Boolean = false,
    val isLooping: Boolean = false,
    val playingMacroId: String? = null,
    val recordedEventCount: Int = 0,
    val macros: List<RecordedMacro> = emptyList(),
    val selectedMacroId: String? = null,
    val statusText: String = "Ready to record gestures & button loops"
)

/**
 * Real-time input & gesture loop recorder backed by SharedPreferences.
 * Hooks into ShizukuHelper dispatchers so button presses, D-Pad swipes,
 * analog stick motions, and trackpad mouse movements are all captured
 * with accurate millisecond timestamps and replayed once or in a loop.
 */
object MacroRecorder {
    private const val TAG = "MacroRecorder"
    private const val PREFS_NAME = "virtcontroller_macros"
    private const val KEY_MACROS = "saved_macros_json"
    private const val MAX_EVENTS_PER_MACRO = 4000

    private val initialized = AtomicBoolean(false)
    private var appContext: Context? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val recordLock = Any()
    private var recordStartMs: Long = 0L
    private var recordingBuffer: MutableList<MacroEvent> = mutableListOf()
    private var lastStickRecordMs: Long = 0L
    private var lastMouseRecordMs: Long = 0L

    private var playbackJob: Job? = null

    private val _state = MutableStateFlow(MacroUiState())
    val state: StateFlow<MacroUiState> = _state.asStateFlow()

    fun init(context: Context) {
        val ctx = context.applicationContext
        appContext = ctx
        if (initialized.compareAndSet(false, true)) {
            val loaded = loadMacros(ctx)
            _state.update {
                it.copy(
                    macros = loaded,
                    selectedMacroId = loaded.firstOrNull()?.id
                )
            }
        }
    }

    fun startRecording() {
        stopPlayback()
        synchronized(recordLock) {
            recordingBuffer = mutableListOf()
            recordStartMs = SystemClock.elapsedRealtime()
            lastStickRecordMs = 0L
            lastMouseRecordMs = 0L
        }
        _state.update {
            it.copy(
                isRecording = true,
                recordedEventCount = 0,
                statusText = "Recording inputs & gestures..."
            )
        }
    }

    fun stopRecording(customName: String? = null): RecordedMacro? {
        val events: List<MacroEvent>
        val durationMs: Long
        synchronized(recordLock) {
            if (!_state.value.isRecording) return null
            events = recordingBuffer.toList()
            durationMs = (SystemClock.elapsedRealtime() - recordStartMs).coerceAtLeast(
                events.lastOrNull()?.timeOffsetMs ?: 0L
            )
            recordingBuffer.clear()
        }

        if (events.isEmpty()) {
            _state.update {
                it.copy(
                    isRecording = false,
                    recordedEventCount = 0,
                    statusText = "Nothing recorded — press buttons or move sticks while recording."
                )
            }
            return null
        }

        val index = _state.value.macros.size + 1
        val name = customName?.trim().takeIf { !it.isNullOrEmpty() } ?: "Loop #$index"
        val macro = RecordedMacro(
            name = name,
            events = events,
            durationMs = durationMs.coerceAtLeast(150L),
            loopEnabled = true
        )
        val updatedList = listOf(macro) + _state.value.macros
        appContext?.let { saveMacros(it, updatedList) }

        _state.update {
            it.copy(
                isRecording = false,
                recordedEventCount = 0,
                macros = updatedList,
                selectedMacroId = macro.id,
                statusText = "Saved \"$name\" (${events.size} events, ${"%.1f".format(durationMs / 1000f)}s)"
            )
        }
        return macro
    }

    fun toggleRecording(): RecordedMacro? {
        return if (_state.value.isRecording) {
            stopRecording()
        } else {
            startRecording()
            null
        }
    }

    fun selectMacro(macroId: String) {
        _state.update { it.copy(selectedMacroId = macroId) }
    }

    fun toggleLoopFlag(macroId: String) {
        val updated = _state.value.macros.map { macro ->
            if (macro.id == macroId) macro.copy(loopEnabled = !macro.loopEnabled) else macro
        }
        appContext?.let { saveMacros(it, updated) }
        _state.update { it.copy(macros = updated) }
    }

    fun deleteMacro(macroId: String) {
        if (_state.value.playingMacroId == macroId) {
            stopPlayback()
        }
        val updated = _state.value.macros.filterNot { it.id == macroId }
        appContext?.let { saveMacros(it, updated) }
        _state.update {
            it.copy(
                macros = updated,
                selectedMacroId = if (it.selectedMacroId == macroId) updated.firstOrNull()?.id else it.selectedMacroId,
                statusText = "Deleted saved macro"
            )
        }
    }

    fun recordAction(actionType: ControlActionType, keyCode: Int, pressed: Boolean, label: String) {
        if (!_state.value.isRecording) return
        val count = synchronized(recordLock) {
            if (recordingBuffer.size >= MAX_EVENTS_PER_MACRO) return
            val offset = (SystemClock.elapsedRealtime() - recordStartMs).coerceAtLeast(0L)
            recordingBuffer.add(
                MacroEvent(
                    timeOffsetMs = offset,
                    type = if (pressed) MacroEventType.ACTION_DOWN else MacroEventType.ACTION_UP,
                    actionType = actionType,
                    keyCode = keyCode,
                    label = label,
                    pressed = pressed
                )
            )
            recordingBuffer.size
        }
        _state.update { it.copy(recordedEventCount = count) }
    }

    fun recordStick(isLeft: Boolean, x: Float, y: Float) {
        if (!_state.value.isRecording) return
        val now = SystemClock.elapsedRealtime()
        val isRelease = (x == 0f && y == 0f)
        val count = synchronized(recordLock) {
            if (!isRelease && now - lastStickRecordMs < 35L) return
            if (recordingBuffer.size >= MAX_EVENTS_PER_MACRO) return
            lastStickRecordMs = now
            recordingBuffer.add(
                MacroEvent(
                    timeOffsetMs = (now - recordStartMs).coerceAtLeast(0L),
                    type = MacroEventType.STICK_MOVE,
                    isLeftStick = isLeft,
                    x = x,
                    y = y
                )
            )
            recordingBuffer.size
        }
        _state.update { it.copy(recordedEventCount = count) }
    }

    fun recordMouseMove(dx: Float, dy: Float, maxW: Float, maxH: Float) {
        if (!_state.value.isRecording) return
        val now = SystemClock.elapsedRealtime()
        val count = synchronized(recordLock) {
            if (now - lastMouseRecordMs < 30L) return
            if (recordingBuffer.size >= MAX_EVENTS_PER_MACRO) return
            lastMouseRecordMs = now
            recordingBuffer.add(
                MacroEvent(
                    timeOffsetMs = (now - recordStartMs).coerceAtLeast(0L),
                    type = MacroEventType.MOUSE_MOVE,
                    x = dx,
                    y = dy,
                    maxW = maxW,
                    maxH = maxH
                )
            )
            recordingBuffer.size
        }
        _state.update { it.copy(recordedEventCount = count) }
    }

    fun recordMouseButton(button: Int, pressed: Boolean, label: String) {
        if (!_state.value.isRecording) return
        val count = synchronized(recordLock) {
            if (recordingBuffer.size >= MAX_EVENTS_PER_MACRO) return
            recordingBuffer.add(
                MacroEvent(
                    timeOffsetMs = (SystemClock.elapsedRealtime() - recordStartMs).coerceAtLeast(0L),
                    type = MacroEventType.MOUSE_BUTTON,
                    mouseButton = button,
                    pressed = pressed,
                    label = label
                )
            )
            recordingBuffer.size
        }
        _state.update { it.copy(recordedEventCount = count) }
    }

    fun recordMouseScroll(vScroll: Float) {
        if (!_state.value.isRecording) return
        val count = synchronized(recordLock) {
            if (recordingBuffer.size >= MAX_EVENTS_PER_MACRO) return
            recordingBuffer.add(
                MacroEvent(
                    timeOffsetMs = (SystemClock.elapsedRealtime() - recordStartMs).coerceAtLeast(0L),
                    type = MacroEventType.MOUSE_SCROLL,
                    y = vScroll
                )
            )
            recordingBuffer.size
        }
        _state.update { it.copy(recordedEventCount = count) }
    }

    fun playSelectedMacro(loop: Boolean? = null) {
        val st = _state.value
        if (st.isPlaying) {
            stopPlayback()
            return
        }
        val target = st.macros.firstOrNull { it.id == st.selectedMacroId } ?: st.macros.firstOrNull()
        if (target == null) {
            _state.update { it.copy(statusText = "No saved macro yet. Tap REC first!") }
            return
        }
        playMacro(target, loop ?: target.loopEnabled)
    }

    fun playMacro(macro: RecordedMacro, loop: Boolean = macro.loopEnabled) {
        stopPlayback()
        if (_state.value.isRecording) {
            stopRecording()
        }
        _state.update {
            it.copy(
                isPlaying = true,
                isLooping = loop,
                playingMacroId = macro.id,
                selectedMacroId = macro.id,
                statusText = if (loop) "Looping \"${macro.name}\"..." else "Playing \"${macro.name}\"..."
            )
        }
        playbackJob = scope.launch {
            try {
                var iteration = 0
                do {
                    iteration++
                    var prevOffset = 0L
                    for (ev in macro.events) {
                        if (!isActive) return@launch
                        val waitMs = (ev.timeOffsetMs - prevOffset).coerceIn(0L, 5000L)
                        if (waitMs > 0L) delay(waitMs)
                        prevOffset = ev.timeOffsetMs
                        when (ev.type) {
                            MacroEventType.ACTION_DOWN ->
                                ShizukuHelper.dispatchMacroAction(ev.actionType, ev.keyCode, true, ev.label)
                            MacroEventType.ACTION_UP ->
                                ShizukuHelper.dispatchMacroAction(ev.actionType, ev.keyCode, false, ev.label)
                            MacroEventType.STICK_MOVE ->
                                ShizukuHelper.updateAnalogStick(ev.isLeftStick, ev.x, ev.y, record = false)
                            MacroEventType.MOUSE_MOVE ->
                                ShizukuHelper.sendMouseMove(ev.x, ev.y, ev.maxW, ev.maxH, record = false)
                            MacroEventType.MOUSE_BUTTON ->
                                ShizukuHelper.sendMouseButton(ev.mouseButton, ev.pressed, ev.label, record = false)
                            MacroEventType.MOUSE_SCROLL ->
                                ShizukuHelper.sendMouseScroll(ev.y, record = false)
                        }
                    }
                    if (loop && isActive) {
                        val tailDelay = (macro.durationMs - prevOffset).coerceIn(120L, 2000L)
                        delay(tailDelay)
                        _state.update {
                            it.copy(statusText = "Looping \"${macro.name}\" (pass #$iteration)...")
                        }
                    }
                } while (loop && isActive)
            } catch (t: Throwable) {
                Log.w(TAG, "Macro playback stopped: ${t.message}")
            } finally {
                ShizukuHelper.resetControllerState()
                _state.update {
                    it.copy(
                        isPlaying = false,
                        isLooping = false,
                        playingMacroId = null,
                        statusText = "Stopped \"${macro.name}\""
                    )
                }
            }
        }
    }

    fun stopPlayback() {
        playbackJob?.cancel()
        playbackJob = null
        if (_state.value.isPlaying) {
            ShizukuHelper.resetControllerState()
            _state.update {
                it.copy(
                    isPlaying = false,
                    isLooping = false,
                    playingMacroId = null,
                    statusText = "Playback stopped"
                )
            }
        }
    }

    private fun saveMacros(context: Context, list: List<RecordedMacro>) {
        val arr = JSONArray()
        list.forEach { macro ->
            val evArr = JSONArray()
            macro.events.forEach { e ->
                evArr.put(
                    JSONObject().apply {
                        put("t", e.timeOffsetMs)
                        put("type", e.type.name)
                        put("act", e.actionType.name)
                        put("k", e.keyCode)
                        put("l", e.label)
                        put("ls", e.isLeftStick)
                        put("x", e.x.toDouble())
                        put("y", e.y.toDouble())
                        put("mw", e.maxW.toDouble())
                        put("mh", e.maxH.toDouble())
                        put("mb", e.mouseButton)
                        put("p", e.pressed)
                    }
                )
            }
            arr.put(
                JSONObject().apply {
                    put("id", macro.id)
                    put("name", macro.name)
                    put("durationMs", macro.durationMs)
                    put("loop", macro.loopEnabled)
                    put("events", evArr)
                }
            )
        }
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_MACROS, arr.toString())
            .apply()
    }

    private fun loadMacros(context: Context): List<RecordedMacro> {
        val raw = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_MACROS, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val evArr = o.optJSONArray("events") ?: continue
                    val events = buildList {
                        for (j in 0 until evArr.length()) {
                            val eo = evArr.getJSONObject(j)
                            val type = runCatching { MacroEventType.valueOf(eo.optString("type")) }
                                .getOrNull() ?: continue
                            add(
                                MacroEvent(
                                    timeOffsetMs = eo.optLong("t", 0L),
                                    type = type,
                                    actionType = runCatching {
                                        ControlActionType.valueOf(eo.optString("act"))
                                    }.getOrDefault(ControlActionType.NONE),
                                    keyCode = eo.optInt("k", 0),
                                    label = eo.optString("l", ""),
                                    isLeftStick = eo.optBoolean("ls", true),
                                    x = eo.optDouble("x", 0.0).toFloat(),
                                    y = eo.optDouble("y", 0.0).toFloat(),
                                    maxW = eo.optDouble("mw", 1280.0).toFloat(),
                                    maxH = eo.optDouble("mh", 720.0).toFloat(),
                                    mouseButton = eo.optInt("mb", 1),
                                    pressed = eo.optBoolean("p", false)
                                )
                            )
                        }
                    }
                    if (events.isNotEmpty()) {
                        add(
                            RecordedMacro(
                                id = o.optString("id", UUID.randomUUID().toString()),
                                name = o.optString("name", "Loop #${i + 1}"),
                                events = events,
                                durationMs = o.optLong("durationMs", events.last().timeOffsetMs).coerceAtLeast(150L),
                                loopEnabled = o.optBoolean("loop", true)
                            )
                        )
                    }
                }
            }
        } catch (_: Throwable) {
            emptyList()
        }
    }
}
