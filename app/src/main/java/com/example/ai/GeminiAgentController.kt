package com.example.ai

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import android.util.Log
import android.view.KeyEvent
import com.example.model.ControlActionType
import com.example.model.ControllerSettingsStore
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
import rikka.shizuku.Shizuku
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL

data class GeminiModelOption(
    val id: String,
    val displayName: String,
    val isFromApi: Boolean = false
)

data class GeminiAgentUiState(
    val isRunning: Boolean = false,
    val isAsking: Boolean = false,
    val isLoadingModels: Boolean = false,
    val availableModels: List<GeminiModelOption> = GeminiAgentController.DEFAULT_MODELS,
    val modelsStatus: String = "Showing built-in models — add API key and tap Load All Models to sync every model from Google",
    val status: String = "Idle — add your Gemini API key (not included) and tap Take Control or Ask Gemini",
    val lastAction: String = "",
    val lastReasoning: String = "",
    val lastAdvice: String = "",
    val lastQuestion: String = "",
    val stepCount: Int = 0,
    val lastLatencyMs: Long = 0L,
    val lastScreenDeltaPct: Int = 0,
    val isStuck: Boolean = false,
    val learnedNotes: List<String> = emptyList(),
    val lastError: String? = null
)

/**
 * Bring-Your-Own-API-Key Gemini AI Vision Agent.
 * - API key is NOT included or hardcoded — user provides their own in Settings / Home.
 * - Captures the current device screen via Shizuku `screencap -p`.
 * - Supports TWO modes, each with an immediate Stop button:
 *   1) Take Control: sends screen + goal prompt, parses JSON actions, executes via ShizukuHelper.
 *   2) Ask Gemini What to Do: sends screen + question, returns plain-language advice without touching controls.
 * - Also supports fetching EVERY generateContent-capable Gemini model from the user's API key.
 */
object GeminiAgentController {
    private const val TAG = "GeminiAgent"

    val DEFAULT_MODELS: List<GeminiModelOption> = listOf(
        GeminiModelOption("gemini-3.8-flash", "Gemini 3.8 Flash"),
        GeminiModelOption("gemini-3.6-flash", "Gemini 3.6 Flash"),
        GeminiModelOption("gemini-3.5-flash", "Gemini 3.5 Flash"),
        GeminiModelOption("gemini-3.5-flash-lite", "Gemini 3.5 Flash-Lite"),
        GeminiModelOption("gemini-3.1-pro-preview", "Gemini 3.1 Pro Preview"),
        GeminiModelOption("gemini-3.0-flash", "Gemini 3.0 Flash"),
        GeminiModelOption("gemini-3.0-pro", "Gemini 3.0 Pro"),
        GeminiModelOption("gemini-2.5-flash", "Gemini 2.5 Flash"),
        GeminiModelOption("gemini-2.5-flash-lite", "Gemini 2.5 Flash-Lite"),
        GeminiModelOption("gemini-2.5-pro", "Gemini 2.5 Pro"),
        GeminiModelOption("gemini-flash-latest", "Gemini Flash (Latest)"),
        GeminiModelOption("gemini-flash-lite-latest", "Gemini Flash-Lite (Latest)"),
        GeminiModelOption("gemini-pro-latest", "Gemini Pro (Latest)")
    )

    private const val PREFS_MEMORY = "virtcontroller_ai_memory"
    private const val KEY_LEARNED_NOTES = "learned_notes_json"
    private const val MAX_LEARNED_NOTES = 20
    private const val MAX_RECENT_HISTORY = 10

    private data class CapturedFrame(
        val base64Jpeg: String,
        val signature: ByteArray
    )

    private data class ActionOutcome(
        val action: String,
        val screenDeltaPct: Int,
        val worked: Boolean
    )

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var agentJob: Job? = null
    private var askJob: Job? = null
    private var modelsJob: Job? = null
    private var memoryAppContext: Context? = null
    private val learnedNotesLock = Any()
    private val learnedNotes = mutableListOf<String>()
    private val recentOutcomes = ArrayDeque<ActionOutcome>()
    private val modelsWithoutThinkingBudget = java.util.Collections.synchronizedSet(mutableSetOf<String>())
    @Volatile
    private var activeAskConnection: HttpURLConnection? = null
    @Volatile
    private var activeAgentConnection: HttpURLConnection? = null
    @Volatile
    private var activeModelsConnection: HttpURLConnection? = null

    private val _state = MutableStateFlow(GeminiAgentUiState())
    val state: StateFlow<GeminiAgentUiState> = _state.asStateFlow()

    fun initMemory(context: Context) {
        val ctx = context.applicationContext
        memoryAppContext = ctx
        try {
            val prefs = ctx.getSharedPreferences(PREFS_MEMORY, Context.MODE_PRIVATE)
            val raw = prefs.getString(KEY_LEARNED_NOTES, null) ?: return
            val arr = JSONArray(raw)
            synchronized(learnedNotesLock) {
                learnedNotes.clear()
                for (i in 0 until arr.length()) {
                    val s = arr.optString(i, "").trim()
                    if (s.isNotEmpty()) learnedNotes.add(s)
                }
            }
            _state.update { it.copy(learnedNotes = snapshotNotes()) }
        } catch (t: Throwable) {
            Log.w(TAG, "Failed loading AI memory: ${t.message}")
        }
    }

    fun clearMemory(context: Context) {
        val ctx = context.applicationContext
        memoryAppContext = ctx
        synchronized(learnedNotesLock) {
            learnedNotes.clear()
            recentOutcomes.clear()
        }
        runCatching {
            ctx.getSharedPreferences(PREFS_MEMORY, Context.MODE_PRIVATE)
                .edit()
                .remove(KEY_LEARNED_NOTES)
                .apply()
        }
        _state.update {
            it.copy(
                learnedNotes = emptyList(),
                isStuck = false,
                status = "AI learning memory cleared"
            )
        }
    }

    private fun snapshotNotes(): List<String> = synchronized(learnedNotesLock) { learnedNotes.toList() }

    private fun recordLearnedNote(note: String) {
        val clean = note.trim().take(140)
        if (clean.length < 4) return
        val updated = synchronized(learnedNotesLock) {
            if (learnedNotes.any { it.equals(clean, ignoreCase = true) }) {
                return
            }
            learnedNotes.add(clean)
            while (learnedNotes.size > MAX_LEARNED_NOTES) {
                learnedNotes.removeAt(0)
            }
            learnedNotes.toList()
        }
        memoryAppContext?.let { ctx ->
            runCatching {
                val arr = JSONArray()
                updated.forEach { arr.put(it) }
                ctx.getSharedPreferences(PREFS_MEMORY, Context.MODE_PRIVATE)
                    .edit()
                    .putString(KEY_LEARNED_NOTES, arr.toString())
                    .apply()
            }
        }
        _state.update { it.copy(learnedNotes = updated) }
    }

    private fun recordOutcome(action: String, deltaPct: Int) {
        synchronized(learnedNotesLock) {
            recentOutcomes.addLast(ActionOutcome(action, deltaPct, deltaPct >= 2))
            while (recentOutcomes.size > MAX_RECENT_HISTORY) {
                recentOutcomes.removeFirst()
            }
        }
    }

    private fun buildMemoryContext(): String {
        val notes: List<String>
        val history: List<ActionOutcome>
        synchronized(learnedNotesLock) {
            notes = learnedNotes.takeLast(12)
            history = recentOutcomes.toList()
        }
        val sb = StringBuilder()
        if (notes.isNotEmpty()) {
            sb.append("\nLEARNED RULES (from earlier play):\n")
            notes.forEach { sb.append("- ").append(it).append('\n') }
        }
        if (history.isNotEmpty()) {
            sb.append("\nRECENT MOVES & RESULT:\n")
            history.takeLast(6).forEach {
                val tag = if (it.worked) "CHANGED ${it.screenDeltaPct}%" else "NO EFFECT (${it.screenDeltaPct}% - try something different!)"
                sb.append("- ").append(it.action).append(" -> ").append(tag).append('\n')
            }
        }
        return sb.toString()
    }

    fun takeControl(context: Context) {
        val settings = ControllerSettingsStore.settings.value
        val apiKey = settings.geminiApiKey.trim()
        if (apiKey.isEmpty()) {
            _state.update {
                it.copy(
                    isRunning = false,
                    status = "Missing Gemini API key",
                    lastError = "Paste your own Gemini API key in Settings first (API key is not included)."
                )
            }
            return
        }
        if (!ShizukuHelper.hasPermission()) {
            _state.update {
                it.copy(
                    isRunning = false,
                    status = "Shizuku permission required",
                    lastError = "Grant Shizuku so Gemini can see the screen (screencap) and send inputs."
                )
            }
            return
        }

        stop()
        val appCtx = context.applicationContext
        initMemory(appCtx)
        val displayMetrics = appCtx.resources.displayMetrics
        val screenW = displayMetrics.widthPixels.coerceAtLeast(1)
        val screenH = displayMetrics.heightPixels.coerceAtLeast(1)

        synchronized(learnedNotesLock) { recentOutcomes.clear() }

        _state.update {
            it.copy(
                isRunning = true,
                stepCount = 0,
                isStuck = false,
                lastError = null,
                status = "Fast AI active — capturing screen..."
            )
        }

        agentJob = scope.launch {
            var steps = 0
            var prevSignature: ByteArray? = null
            var lastActionLabel = ""
            var stuckStreak = 0
            try {
                while (isActive) {
                    val stepStartMs = android.os.SystemClock.elapsedRealtime()
                    val s = ControllerSettingsStore.settings.value
                    val key = s.geminiApiKey.trim()
                    if (key.isEmpty()) {
                        _state.update {
                            it.copy(
                                isRunning = false,
                                status = "Stopped — API key removed",
                                lastError = "Enter your Gemini API key in Settings."
                            )
                        }
                        return@launch
                    }

                    val frame = captureScreenFast()
                    if (frame == null) {
                        _state.update {
                            it.copy(
                                status = "Screen capture failed — retrying...",
                                lastError = "Could not run screencap via Shizuku. Ensure Shizuku is running."
                            )
                        }
                        delay(400L)
                        continue
                    }

                    val deltaPct = prevSignature?.let { computeFrameDiffPercent(it, frame.signature) } ?: 100
                    prevSignature = frame.signature

                    if (steps > 0 && lastActionLabel.isNotEmpty()) {
                        recordOutcome(lastActionLabel, deltaPct)
                        stuckStreak = if (deltaPct < 2) stuckStreak + 1 else 0
                    }

                    val isStuckNow = stuckStreak >= 2
                    _state.update {
                        it.copy(
                            lastScreenDeltaPct = deltaPct,
                            isStuck = isStuckNow,
                            status = if (isStuckNow) "Stuck ($deltaPct% change) — trying new move..." else "Fast AI (${s.geminiModel}) thinking..."
                        )
                    }

                    val responseJson = callGeminiVisionApi(
                        apiKey = key,
                        model = s.geminiModel,
                        goalPrompt = s.geminiPrompt,
                        imageBase64Jpeg = frame.base64Jpeg,
                        screenDeltaPct = deltaPct,
                        isStuck = isStuckNow
                    )

                    if (!isActive) return@launch
                    if (responseJson == null) {
                        delay(s.geminiIntervalMs.toLong().coerceAtLeast(250L))
                        continue
                    }

                    val learnedTip = responseJson.optString("learn", "").trim()
                    if (learnedTip.isNotEmpty()) {
                        recordLearnedNote(learnedTip)
                    }

                    val actionDesc = executeActionBatch(responseJson, screenW, screenH)
                    lastActionLabel = actionDesc
                    steps++
                    val elapsedMs = (android.os.SystemClock.elapsedRealtime() - stepStartMs).coerceAtLeast(1L)
                    val reason = responseJson.optString("reason", "")
                    _state.update {
                        it.copy(
                            stepCount = steps,
                            lastAction = actionDesc,
                            lastReasoning = reason,
                            lastLatencyMs = elapsedMs,
                            lastError = null,
                            status = "AI #$steps (${elapsedMs}ms): $actionDesc"
                        )
                    }

                    val waitMs = s.geminiIntervalMs.toLong().coerceAtLeast(0L)
                    if (waitMs > 0L) delay(waitMs)
                }
            } catch (t: Throwable) {
                if (t is kotlinx.coroutines.CancellationException) throw t
                Log.w(TAG, "Gemini agent loop error: ${t.message}")
                _state.update {
                    it.copy(
                        isRunning = false,
                        status = "Stopped due to error",
                        lastError = t.localizedMessage ?: "Unknown error"
                    )
                }
            } finally {
                activeAgentConnection = null
                ShizukuHelper.resetControllerState()
            }
        }
    }

    /**
     * Captures the screen and asks Gemini what the user should do next, without executing inputs.
     * Can be immediately cancelled with [stopAsk] or [stop].
     */
    fun askWhatToDo(context: Context, customQuestion: String? = null) {
        val settings = ControllerSettingsStore.settings.value
        val apiKey = settings.geminiApiKey.trim()
        if (apiKey.isEmpty()) {
            _state.update {
                it.copy(
                    isAsking = false,
                    status = "Missing Gemini API key",
                    lastError = "Paste your own Gemini API key in Settings first (API key is not included)."
                )
            }
            return
        }
        val question = customQuestion?.trim().orEmpty()
            .ifBlank { settings.geminiPrompt.trim() }
            .ifBlank { "What should I do next on this screen?" }

        stopAsk()

        _state.update {
            it.copy(
                isAsking = true,
                lastQuestion = question,
                lastError = null,
                status = "Asking Gemini what to do..."
            )
        }

        askJob = scope.launch {
            try {
                val hasShizuku = ShizukuHelper.hasPermission()
                val jpegBase64 = if (hasShizuku) {
                    _state.update { it.copy(status = "Capturing screen for Gemini advice...") }
                    captureScreenBase64Jpeg()
                } else {
                    null
                }
                if (!isActive) return@launch

                _state.update {
                    it.copy(
                        status = if (jpegBase64 != null) {
                            "Gemini (${settings.geminiModel}) thinking about your screen..."
                        } else {
                            "Gemini (${settings.geminiModel}) answering your question..."
                        }
                    )
                }

                val advice = callGeminiAdviceApi(
                    apiKey = apiKey,
                    model = settings.geminiModel,
                    question = question,
                    imageBase64Jpeg = jpegBase64
                )
                if (!isActive) return@launch

                if (advice != null) {
                    _state.update {
                        it.copy(
                            isAsking = false,
                            lastAdvice = advice,
                            lastError = null,
                            status = if (jpegBase64 != null) {
                                "Gemini advice ready (from screen)"
                            } else {
                                "Gemini advice ready (no screen — grant Shizuku for screen vision)"
                            }
                        )
                    }
                } else {
                    _state.update { it.copy(isAsking = false) }
                }
            } catch (t: Throwable) {
                if (t is kotlinx.coroutines.CancellationException) throw t
                _state.update {
                    it.copy(
                        isAsking = false,
                        status = "Ask Gemini failed",
                        lastError = t.localizedMessage ?: "Unknown error"
                    )
                }
            } finally {
                activeAskConnection = null
            }
        }
    }

    fun stopAsk() {
        val wasAsking = _state.value.isAsking || askJob?.isActive == true
        askJob?.cancel()
        askJob = null
        runCatching { activeAskConnection?.disconnect() }
        activeAskConnection = null
        if (wasAsking) {
            _state.update {
                it.copy(isAsking = false, status = "Stopped asking Gemini")
            }
        }
    }

    fun stop() {
        val wasRunning = _state.value.isRunning || agentJob?.isActive == true
        agentJob?.cancel()
        agentJob = null
        runCatching { activeAgentConnection?.disconnect() }
        activeAgentConnection = null
        stopAsk()
        ShizukuHelper.resetControllerState()
        _state.update {
            if (wasRunning) {
                it.copy(isRunning = false, status = "Stopped — you have control again")
            } else {
                it
            }
        }
    }

    fun toggle(context: Context) {
        if (_state.value.isRunning) stop() else takeControl(context)
    }

    fun toggleAsk(context: Context, customQuestion: String? = null) {
        if (_state.value.isAsking) stopAsk() else askWhatToDo(context, customQuestion)
    }

    /**
     * Fetches every Gemini model available for the user's API key via the live
     * `GET /v1beta/models` endpoint (with pagination) so newer releases like 3.5/3.6/3.8 Flash
     * or previews are never missing.
     */
    fun fetchAvailableModels() {
        val apiKey = ControllerSettingsStore.settings.value.geminiApiKey.trim()
        if (apiKey.isEmpty()) {
            _state.update {
                it.copy(
                    isLoadingModels = false,
                    modelsStatus = "Paste your Gemini API key first, then tap Load All Models."
                )
            }
            return
        }

        modelsJob?.cancel()
        runCatching { activeModelsConnection?.disconnect() }
        _state.update {
            it.copy(
                isLoadingModels = true,
                modelsStatus = "Fetching all Gemini models from Google..."
            )
        }

        modelsJob = scope.launch {
            val fetched = linkedMapOf<String, GeminiModelOption>()
            try {
                var pageToken: String? = null
                var pages = 0
                do {
                    val encodedToken = if (!pageToken.isNullOrBlank()) {
                        "&pageToken=" + java.net.URLEncoder.encode(pageToken, "UTF-8")
                    } else {
                        ""
                    }
                    val endpoint = "https://generativelanguage.googleapis.com/v1beta/models?pageSize=1000&key=$apiKey$encodedToken"
                    val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                        requestMethod = "GET"
                        connectTimeout = 15000
                        readTimeout = 20000
                    }
                    activeModelsConnection = conn
                    try {
                        val code = conn.responseCode
                        val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                        val body = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
                        if (code !in 200..299) {
                            val errMsg = runCatching {
                                JSONObject(body).optJSONObject("error")?.optString("message")
                            }.getOrNull() ?: "HTTP $code"
                            _state.update {
                                it.copy(
                                    isLoadingModels = false,
                                    modelsStatus = "Could not load models ($code): $errMsg"
                                )
                            }
                            return@launch
                        }

                        val root = JSONObject(body)
                        val arr = root.optJSONArray("models") ?: JSONArray()
                        for (i in 0 until arr.length()) {
                            val m = arr.optJSONObject(i) ?: continue
                            val rawName = m.optString("name", "")
                            val cleanId = rawName.removePrefix("models/").trim()
                            if (cleanId.isEmpty()) continue

                            val methods = m.optJSONArray("supportedGenerationMethods")
                            var supportsGenerate = false
                            if (methods != null) {
                                for (j in 0 until methods.length()) {
                                    if (methods.optString(j) == "generateContent") {
                                        supportsGenerate = true
                                        break
                                    }
                                }
                            }
                            if (!supportsGenerate) continue

                            val display = m.optString("displayName", cleanId).ifBlank { cleanId }
                            if (cleanId.contains("gemini", ignoreCase = true) ||
                                display.contains("gemini", ignoreCase = true)
                            ) {
                                fetched[cleanId] = GeminiModelOption(
                                    id = cleanId,
                                    displayName = display,
                                    isFromApi = true
                                )
                            }
                        }

                        pageToken = root.optString("nextPageToken", "").takeIf { it.isNotBlank() }
                        pages++
                    } finally {
                        if (activeModelsConnection === conn) activeModelsConnection = null
                        conn.disconnect()
                    }
                } while (pageToken != null && pages < 5 && isActive)

                if (fetched.isEmpty()) {
                    _state.update {
                        it.copy(
                            isLoadingModels = false,
                            modelsStatus = "API returned no generateContent Gemini models. Keeping built-in list."
                        )
                    }
                    return@launch
                }

                // Put live API models first (sorted newest-first by ID), then any missing built-in entries
                val merged = linkedMapOf<String, GeminiModelOption>()
                fetched.values
                    .sortedByDescending { it.id }
                    .forEach { merged[it.id] = it }
                DEFAULT_MODELS.forEach { merged.putIfAbsent(it.id, it) }

                _state.update {
                    it.copy(
                        isLoadingModels = false,
                        availableModels = merged.values.toList(),
                        modelsStatus = "Loaded ${fetched.size} live Gemini models from your API key (${merged.size} total shown)."
                    )
                }
            } catch (t: Throwable) {
                if (t is kotlinx.coroutines.CancellationException) throw t
                _state.update {
                    it.copy(
                        isLoadingModels = false,
                        modelsStatus = "Failed loading models: ${t.localizedMessage ?: "Network error"}"
                    )
                }
            }
        }
    }

    private fun captureScreenFast(): CapturedFrame? {
        return try {
            val method = Shizuku::class.java.getDeclaredMethod(
                "newProcess",
                Array<String>::class.java,
                Array<String>::class.java,
                String::class.java
            )
            method.isAccessible = true
            val proc = method.invoke(null, arrayOf("sh", "-c", "screencap -p"), null, null) as Process
            val rawBytes = proc.inputStream.readBytes()
            proc.waitFor()
            if (rawBytes.isEmpty()) return null

            // Decode fast at 1/4 resolution first, then cap longest edge to 512px for rapid upload & tokenization
            val opts = BitmapFactory.Options().apply { inSampleSize = 4 }
            val decoded = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, opts) ?: return null
            val maxDim = maxOf(decoded.width, decoded.height).coerceAtLeast(1)
            val scaled = if (maxDim > 512) {
                val ratio = 512f / maxDim
                val w = (decoded.width * ratio).toInt().coerceAtLeast(1)
                val h = (decoded.height * ratio).toInt().coerceAtLeast(1)
                Bitmap.createScaledBitmap(decoded, w, h, true).also {
                    if (it !== decoded) decoded.recycle()
                }
            } else {
                decoded
            }

            // Tiny 16x9 grayscale frame signature for instant screen-change % detection
            val sigBmp = Bitmap.createScaledBitmap(scaled, 16, 9, true)
            val sigPixels = IntArray(16 * 9)
            sigBmp.getPixels(sigPixels, 0, 16, 0, 0, 16, 9)
            sigBmp.recycle()
            val signature = ByteArray(sigPixels.size) { i ->
                val c = sigPixels[i]
                val lum = (((c shr 16) and 0xFF) * 30 + ((c shr 8) and 0xFF) * 59 + (c and 0xFF) * 11) / 100
                lum.toByte()
            }

            val out = ByteArrayOutputStream(16384)
            scaled.compress(Bitmap.CompressFormat.JPEG, 45, out)
            scaled.recycle()
            CapturedFrame(
                base64Jpeg = Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP),
                signature = signature
            )
        } catch (t: Throwable) {
            Log.e(TAG, "captureScreenFast failed: ${t.message}")
            null
        }
    }

    private fun captureScreenBase64Jpeg(): String? = captureScreenFast()?.base64Jpeg

    private fun computeFrameDiffPercent(a: ByteArray, b: ByteArray): Int {
        val len = minOf(a.size, b.size)
        if (len == 0) return 100
        var total = 0L
        for (i in 0 until len) {
            total += kotlin.math.abs((a[i].toInt() and 0xFF) - (b[i].toInt() and 0xFF))
        }
        return ((total * 100L) / (len * 255L)).toInt().coerceIn(0, 100)
    }

    private fun callGeminiVisionApi(
        apiKey: String,
        model: String,
        goalPrompt: String,
        imageBase64Jpeg: String,
        screenDeltaPct: Int = 100,
        isStuck: Boolean = false
    ): JSONObject? {
        val safeModel = model.trim().removePrefix("models/").trim().ifBlank { "gemini-2.5-flash" }
        val useZeroThinking = safeModel.contains("flash", ignoreCase = true) &&
            !modelsWithoutThinkingBudget.contains(safeModel)

        val memoryBlock = buildMemoryContext()
        val stuckNote = if (isStuck) {
            "\nWARNING: Screen barely changed ($screenDeltaPct%) after recent moves — you are STUCK. Try a completely different action, direction, or tap location!\n"
        } else {
            "\nLast screen change: $screenDeltaPct%.\n"
        }

        val systemInstruction = """
            You are a FAST real-time Android game/app AI controlling via overlay.
            Goal: $goalPrompt$stuckNote$memoryBlock
            Reply ONLY with ONE raw JSON object (keep reason tiny for speed). You can chain 1 to 4 rapid moves in "actions":
            {"actions":[...],"learn":"optional short rule you discovered about how this game responds (empty if none)","reason":"2-5 words"}
            Each item in "actions" is one of:
            - {"action":"press_button","button":"A|B|X|Y|L1|R1|L2|R2|START|SELECT|DPAD_UP|DPAD_DOWN|DPAD_LEFT|DPAD_RIGHT","duration_ms":90}
            - {"action":"hold_stick","stick":"LEFT|RIGHT","x":-1.0 to 1.0,"y":-1.0 to 1.0,"duration_ms":220}
            - {"action":"tap","x_frac":0.0 to 1.0,"y_frac":0.0 to 1.0}
            - {"action":"swipe","x1_frac":0.0,"y1_frac":0.0,"x2_frac":0.0,"y2_frac":0.0,"duration_ms":140}
            - {"action":"press_key","key":"TAB|ENTER|SPACE|BACK|ESC|HOME"}
            - {"action":"wait","duration_ms":200}
        """.trimIndent()

        val genConfig = JSONObject()
            .put("temperature", 0.25)
            .put("maxOutputTokens", 260)
            .put("responseMimeType", "application/json")
        if (useZeroThinking) {
            genConfig.put("thinkingConfig", JSONObject().put("thinkingBudget", 0))
        }

        val payload = JSONObject().apply {
            put(
                "contents",
                JSONArray().put(
                    JSONObject().apply {
                        put(
                            "parts",
                            JSONArray()
                                .put(JSONObject().put("text", systemInstruction))
                                .put(
                                    JSONObject().put(
                                        "inlineData",
                                        JSONObject()
                                            .put("mimeType", "image/jpeg")
                                            .put("data", imageBase64Jpeg)
                                    )
                                )
                        )
                    }
                )
            )
            put("generationConfig", genConfig)
        }

        val endpoint = "https://generativelanguage.googleapis.com/v1beta/models/$safeModel:generateContent?key=$apiKey"
        val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 8000
            readTimeout = 12000
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=UTF-8")
        }
        activeAgentConnection = conn

        return try {
            conn.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (code !in 200..299) {
                // If this specific model rejects thinkingConfig, remember it and immediately retry without it
                if (useZeroThinking && code == 400 && body.contains("thinking", ignoreCase = true)) {
                    modelsWithoutThinkingBudget.add(safeModel)
                    return callGeminiVisionApi(apiKey, model, goalPrompt, imageBase64Jpeg, screenDeltaPct, isStuck)
                }
                val errMsg = runCatching {
                    JSONObject(body).optJSONObject("error")?.optString("message")
                }.getOrNull() ?: "HTTP $code"
                _state.update {
                    it.copy(
                        status = "Gemini API error ($code)",
                        lastError = errMsg
                    )
                }
                return null
            }

            val root = JSONObject(body)
            val text = root.optJSONArray("candidates")
                ?.optJSONObject(0)
                ?.optJSONObject("content")
                ?.optJSONArray("parts")
                ?.optJSONObject(0)
                ?.optString("text")
                .orEmpty()
                .trim()
                .removePrefix("```json")
                .removePrefix("```")
                .removeSuffix("```")
                .trim()

            if (text.isEmpty()) return null
            JSONObject(text)
        } catch (t: Throwable) {
            if (agentJob?.isActive == true) {
                _state.update {
                    it.copy(
                        status = "Network/parse error",
                        lastError = t.localizedMessage ?: "Failed parsing Gemini response"
                    )
                }
            }
            null
        } finally {
            if (activeAgentConnection === conn) activeAgentConnection = null
            conn.disconnect()
        }
    }

    private suspend fun executeActionBatch(obj: JSONObject, screenW: Int, screenH: Int): String {
        val arr = obj.optJSONArray("actions")
        if (arr != null && arr.length() > 0) {
            val count = minOf(arr.length(), 4)
            val descs = ArrayList<String>(count)
            for (i in 0 until count) {
                val item = arr.optJSONObject(i) ?: continue
                descs.add(executeAction(item, screenW, screenH))
                if (i < count - 1) delay(25L)
            }
            return if (descs.isEmpty()) "Wait" else descs.joinToString(" → ")
        }
        return executeAction(obj, screenW, screenH)
    }

    private fun callGeminiAdviceApi(
        apiKey: String,
        model: String,
        question: String,
        imageBase64Jpeg: String?
    ): String? {
        val safeModel = model.trim().removePrefix("models/").trim().ifBlank { "gemini-2.5-flash" }
        val endpoint = "https://generativelanguage.googleapis.com/v1beta/models/$safeModel:generateContent?key=$apiKey"
        val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 15000
            readTimeout = 25000
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=UTF-8")
        }
        activeAskConnection = conn

        val promptText = if (imageBase64Jpeg != null) {
            "Look at this Android screenshot and tell the user clearly and concisely what to do next.\nUser request: $question"
        } else {
            "Help the user decide what to do next in their game or app.\nUser request: $question"
        }

        val parts = JSONArray().put(JSONObject().put("text", promptText))
        if (imageBase64Jpeg != null) {
            parts.put(
                JSONObject().put(
                    "inlineData",
                    JSONObject()
                        .put("mimeType", "image/jpeg")
                        .put("data", imageBase64Jpeg)
                )
            )
        }

        val payload = JSONObject().apply {
            put(
                "contents",
                JSONArray().put(JSONObject().put("parts", parts))
            )
            put(
                "generationConfig",
                JSONObject().put("temperature", 0.4)
            )
        }

        return try {
            conn.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (code !in 200..299) {
                val errMsg = runCatching {
                    JSONObject(body).optJSONObject("error")?.optString("message")
                }.getOrNull() ?: "HTTP $code"
                _state.update {
                    it.copy(
                        status = "Gemini API error ($code)",
                        lastError = errMsg
                    )
                }
                return null
            }

            val root = JSONObject(body)
            val text = root.optJSONArray("candidates")
                ?.optJSONObject(0)
                ?.optJSONObject("content")
                ?.optJSONArray("parts")
                ?.optJSONObject(0)
                ?.optString("text")
                .orEmpty()
                .trim()
            if (text.isEmpty()) {
                _state.update {
                    it.copy(
                        status = "Empty Gemini response",
                        lastError = "Gemini returned no text advice."
                    )
                }
                null
            } else {
                text
            }
        } catch (t: Throwable) {
            if (askJob?.isActive == true) {
                _state.update {
                    it.copy(
                        status = "Network error asking Gemini",
                        lastError = t.localizedMessage ?: "Failed reaching Gemini API"
                    )
                }
            }
            null
        } finally {
            if (activeAskConnection === conn) activeAskConnection = null
            conn.disconnect()
        }
    }

    private suspend fun executeAction(obj: JSONObject, screenW: Int, screenH: Int): String {
        val action = obj.optString("action", "wait").lowercase()
        val duration = obj.optLong("duration_ms", 90L).coerceIn(30L, 900L)

        return when (action) {
            "press_button" -> {
                val btn = obj.optString("button", "A").uppercase()
                val code = when (btn) {
                    "A" -> KeyEvent.KEYCODE_BUTTON_A
                    "B" -> KeyEvent.KEYCODE_BUTTON_B
                    "X" -> KeyEvent.KEYCODE_BUTTON_X
                    "Y" -> KeyEvent.KEYCODE_BUTTON_Y
                    "L1", "LB" -> KeyEvent.KEYCODE_BUTTON_L1
                    "R1", "RB" -> KeyEvent.KEYCODE_BUTTON_R1
                    "L2", "LT" -> KeyEvent.KEYCODE_BUTTON_L2
                    "R2", "RT" -> KeyEvent.KEYCODE_BUTTON_R2
                    "START", "MENU" -> KeyEvent.KEYCODE_BUTTON_START
                    "SELECT", "VIEW" -> KeyEvent.KEYCODE_BUTTON_SELECT
                    "DPAD_UP", "UP" -> KeyEvent.KEYCODE_DPAD_UP
                    "DPAD_DOWN", "DOWN" -> KeyEvent.KEYCODE_DPAD_DOWN
                    "DPAD_LEFT", "LEFT" -> KeyEvent.KEYCODE_DPAD_LEFT
                    "DPAD_RIGHT", "RIGHT" -> KeyEvent.KEYCODE_DPAD_RIGHT
                    else -> KeyEvent.KEYCODE_BUTTON_A
                }
                ShizukuHelper.dispatchMacroAction(ControlActionType.GAMEPAD_BUTTON, code, true, btn)
                delay(duration)
                ShizukuHelper.dispatchMacroAction(ControlActionType.GAMEPAD_BUTTON, code, false, btn)
                "Button $btn"
            }
            "hold_stick" -> {
                val isLeft = obj.optString("stick", "LEFT").uppercase() != "RIGHT"
                val x = obj.optDouble("x", 0.0).toFloat().coerceIn(-1f, 1f)
                val y = obj.optDouble("y", 0.0).toFloat().coerceIn(-1f, 1f)
                ShizukuHelper.updateAnalogStick(isLeft, x, y, record = false)
                delay(duration)
                ShizukuHelper.releaseAnalogStick(isLeft)
                "${if (isLeft) "L" else "R"}-Stick (${"%.1f".format(x)}, ${"%.1f".format(y)})"
            }
            "tap" -> {
                val xf = obj.optDouble("x_frac", 0.5).toFloat().coerceIn(0f, 1f)
                val yf = obj.optDouble("y_frac", 0.5).toFloat().coerceIn(0f, 1f)
                val px = (xf * screenW).toInt()
                val py = (yf * screenH).toInt()
                ShizukuHelper.sendShellCommandAsync("input tap $px $py", "AI Tap ($px,$py)")
                "Tap ($px, $py)"
            }
            "swipe" -> {
                val x1 = (obj.optDouble("x1_frac", 0.5).toFloat().coerceIn(0f, 1f) * screenW).toInt()
                val y1 = (obj.optDouble("y1_frac", 0.5).toFloat().coerceIn(0f, 1f) * screenH).toInt()
                val x2 = (obj.optDouble("x2_frac", 0.5).toFloat().coerceIn(0f, 1f) * screenW).toInt()
                val y2 = (obj.optDouble("y2_frac", 0.5).toFloat().coerceIn(0f, 1f) * screenH).toInt()
                ShizukuHelper.sendShellCommandAsync(
                    "input swipe $x1 $y1 $x2 $y2 $duration",
                    "AI Swipe"
                )
                "Swipe ($x1,$y1→$x2,$y2)"
            }
            "press_key" -> {
                val key = obj.optString("key", "ENTER").uppercase()
                val code = when (key) {
                    "TAB" -> KeyEvent.KEYCODE_TAB
                    "ENTER" -> KeyEvent.KEYCODE_ENTER
                    "SPACE" -> KeyEvent.KEYCODE_SPACE
                    "BACK" -> KeyEvent.KEYCODE_BACK
                    "ESC", "ESCAPE" -> KeyEvent.KEYCODE_ESCAPE
                    "HOME" -> KeyEvent.KEYCODE_HOME
                    else -> KeyEvent.KEYCODE_ENTER
                }
                ShizukuHelper.sendKeyboardKey(code, true, key)
                delay(60L)
                ShizukuHelper.sendKeyboardKey(code, false, key)
                "Key $key"
            }
            else -> {
                delay(duration)
                "Wait ${duration}ms"
            }
        }
    }
}
