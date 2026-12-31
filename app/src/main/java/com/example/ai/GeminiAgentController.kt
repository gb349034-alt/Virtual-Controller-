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

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var agentJob: Job? = null
    private var askJob: Job? = null
    private var modelsJob: Job? = null
    @Volatile
    private var activeAskConnection: HttpURLConnection? = null
    @Volatile
    private var activeAgentConnection: HttpURLConnection? = null
    @Volatile
    private var activeModelsConnection: HttpURLConnection? = null

    private val _state = MutableStateFlow(GeminiAgentUiState())
    val state: StateFlow<GeminiAgentUiState> = _state.asStateFlow()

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
        val displayMetrics = appCtx.resources.displayMetrics
        val screenW = displayMetrics.widthPixels.coerceAtLeast(1)
        val screenH = displayMetrics.heightPixels.coerceAtLeast(1)

        _state.update {
            it.copy(
                isRunning = true,
                stepCount = 0,
                lastError = null,
                status = "Taking control — capturing screen..."
            )
        }

        agentJob = scope.launch {
            var steps = 0
            try {
                while (isActive) {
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

                    _state.update { it.copy(status = "Capturing screen (step ${steps + 1})...") }
                    val jpegBase64 = captureScreenBase64Jpeg()
                    if (jpegBase64 == null) {
                        _state.update {
                            it.copy(
                                status = "Screen capture failed — retrying...",
                                lastError = "Could not run screencap via Shizuku. Ensure Shizuku is running."
                            )
                        }
                        delay(1500L)
                        continue
                    }

                    _state.update { it.copy(status = "Gemini (${s.geminiModel}) analyzing screen...") }
                    val responseJson = callGeminiVisionApi(
                        apiKey = key,
                        model = s.geminiModel,
                        goalPrompt = s.geminiPrompt,
                        imageBase64Jpeg = jpegBase64
                    )

                    if (!isActive) return@launch
                    if (responseJson == null) {
                        delay(s.geminiIntervalMs.toLong().coerceAtLeast(1000L))
                        continue
                    }

                    val actionDesc = executeAction(responseJson, screenW, screenH)
                    steps++
                    val reason = responseJson.optString("reason", "")
                    _state.update {
                        it.copy(
                            stepCount = steps,
                            lastAction = actionDesc,
                            lastReasoning = reason,
                            lastError = null,
                            status = "AI active • Step $steps: $actionDesc"
                        )
                    }

                    delay(s.geminiIntervalMs.toLong().coerceAtLeast(700L))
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

    private fun captureScreenBase64Jpeg(): String? {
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

            val opts = BitmapFactory.Options().apply { inSampleSize = 2 }
            val bmp = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, opts) ?: return null
            val out = ByteArrayOutputStream()
            bmp.compress(Bitmap.CompressFormat.JPEG, 65, out)
            bmp.recycle()
            Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
        } catch (t: Throwable) {
            Log.e(TAG, "captureScreen failed: ${t.message}")
            null
        }
    }

    private fun callGeminiVisionApi(
        apiKey: String,
        model: String,
        goalPrompt: String,
        imageBase64Jpeg: String
    ): JSONObject? {
        val safeModel = model.trim().removePrefix("models/").trim().ifBlank { "gemini-2.5-flash" }
        val endpoint = "https://generativelanguage.googleapis.com/v1beta/models/$safeModel:generateContent?key=$apiKey"
        val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 15000
            readTimeout = 25000
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=UTF-8")
        }
        activeAgentConnection = conn

        val systemInstruction = """
            You are controlling an Android device/game via a virtual controller overlay.
            Look at the screenshot and achieve this goal: $goalPrompt
            Respond ONLY with ONE raw JSON object (no markdown fences) matching one of these actions:
            - {"action":"press_button","button":"A|B|X|Y|L1|R1|L2|R2|START|SELECT|DPAD_UP|DPAD_DOWN|DPAD_LEFT|DPAD_RIGHT","duration_ms":120,"reason":"..."}
            - {"action":"hold_stick","stick":"LEFT|RIGHT","x":-1.0 to 1.0,"y":-1.0 to 1.0,"duration_ms":450,"reason":"..."}
            - {"action":"tap","x_frac":0.0 to 1.0,"y_frac":0.0 to 1.0,"reason":"..."}
            - {"action":"swipe","x1_frac":0.0,"y1_frac":0.0,"x2_frac":0.0,"y2_frac":0.0,"duration_ms":300,"reason":"..."}
            - {"action":"press_key","key":"TAB|ENTER|SPACE|BACK|ESC|HOME","reason":"..."}
            - {"action":"wait","duration_ms":700,"reason":"..."}
        """.trimIndent()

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
            put(
                "generationConfig",
                JSONObject()
                    .put("temperature", 0.25)
                    .put("responseMimeType", "application/json")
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
        val duration = obj.optLong("duration_ms", 160L).coerceIn(40L, 1800L)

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
