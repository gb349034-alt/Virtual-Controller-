package com.example.model

import android.content.Context
import android.content.SharedPreferences
import android.view.KeyEvent
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

enum class ControlShape(val displayName: String) {
    CIRCLE("Circle"),
    PILL("Pill"),
    ROUNDED_RECT("Rounded"),
    SQUARE("Square"),
    HEXAGON("Hexagon"),
    WING_LT("LT Wing"),
    WING_LB("LB Wing"),
    WING_RT("RT Wing"),
    WING_RB("RB Wing"),
    DPAD_TILE("Arrow Tile")
}

enum class DirectionalStyle(val displayName: String) {
    STICK("Stick"),
    DPAD_CROSS("D-Pad"),
    BUTTONS("Buttons")
}

enum class ControlActionType {
    GAMEPAD_BUTTON,
    KEYBOARD_KEY,
    MOUSE_LEFT,
    MOUSE_RIGHT,
    MOUSE_MIDDLE,
    MOUSE_SCROLL_UP,
    MOUSE_SCROLL_DOWN,
    NONE,
    WASD_GROUP,
    ARROW_GROUP,
    LOOK_STICK
}

data class CustomControlItem(
    val id: String = UUID.randomUUID().toString(),
    val label: String,
    val actionType: ControlActionType,
    val keyCode: Int = KeyEvent.KEYCODE_UNKNOWN,
    val xFrac: Float, // 0f..1f horizontal center fraction
    val yFrac: Float, // 0f..1f vertical center fraction
    val sizeDp: Float = 52f,
    val widthRatio: Float = 1f, // e.g., 1.4f..1.8f for wide pills
    val shape: ControlShape = ControlShape.CIRCLE,
    val directionalStyle: DirectionalStyle = DirectionalStyle.DPAD_CROSS
)

data class KeyOption(
    val label: String,
    val keyCode: Int,
    val actionType: ControlActionType = ControlActionType.KEYBOARD_KEY,
    val category: String
)

object KeyboardCatalog {
    val allKeys: List<KeyOption> = buildList {
        // Letters A-Z
        val letters = ('A'..'Z').map { ch ->
            val code = KeyEvent.KEYCODE_A + (ch - 'A')
            KeyOption(ch.toString(), code, ControlActionType.KEYBOARD_KEY, "Letters")
        }
        addAll(letters)

        // Numbers 0-9
        val numbers = listOf(
            "1" to KeyEvent.KEYCODE_1,
            "2" to KeyEvent.KEYCODE_2,
            "3" to KeyEvent.KEYCODE_3,
            "4" to KeyEvent.KEYCODE_4,
            "5" to KeyEvent.KEYCODE_5,
            "6" to KeyEvent.KEYCODE_6,
            "7" to KeyEvent.KEYCODE_7,
            "8" to KeyEvent.KEYCODE_8,
            "9" to KeyEvent.KEYCODE_9,
            "0" to KeyEvent.KEYCODE_0
        )
        numbers.forEach { (label, code) ->
            add(KeyOption(label, code, ControlActionType.KEYBOARD_KEY, "Numbers"))
        }

        // Function Keys F1-F12
        val fKeys = (1..12).map { i ->
            KeyOption("F$i", KeyEvent.KEYCODE_F1 + (i - 1), ControlActionType.KEYBOARD_KEY, "Function")
        }
        addAll(fKeys)

        // Control / Modifiers / Navigation
        val specials = listOf(
            "ESC" to KeyEvent.KEYCODE_ESCAPE,
            "TAB" to KeyEvent.KEYCODE_TAB,
            "CAPS" to KeyEvent.KEYCODE_CAPS_LOCK,
            "SHIFT" to KeyEvent.KEYCODE_SHIFT_LEFT,
            "RSHIFT" to KeyEvent.KEYCODE_SHIFT_RIGHT,
            "CTRL" to KeyEvent.KEYCODE_CTRL_LEFT,
            "RCTRL" to KeyEvent.KEYCODE_CTRL_RIGHT,
            "ALT" to KeyEvent.KEYCODE_ALT_LEFT,
            "RALT" to KeyEvent.KEYCODE_ALT_RIGHT,
            "WIN" to KeyEvent.KEYCODE_META_LEFT,
            "SPACE" to KeyEvent.KEYCODE_SPACE,
            "ENTER" to KeyEvent.KEYCODE_ENTER,
            "BKSP" to KeyEvent.KEYCODE_DEL,
            "DEL" to KeyEvent.KEYCODE_FORWARD_DEL,
            "INS" to KeyEvent.KEYCODE_INSERT,
            "HOME" to KeyEvent.KEYCODE_MOVE_HOME,
            "END" to KeyEvent.KEYCODE_MOVE_END,
            "PGUP" to KeyEvent.KEYCODE_PAGE_UP,
            "PGDN" to KeyEvent.KEYCODE_PAGE_DOWN,
            "PRTSC" to KeyEvent.KEYCODE_SYSRQ,
            "UP" to KeyEvent.KEYCODE_DPAD_UP,
            "DOWN" to KeyEvent.KEYCODE_DPAD_DOWN,
            "LEFT" to KeyEvent.KEYCODE_DPAD_LEFT,
            "RIGHT" to KeyEvent.KEYCODE_DPAD_RIGHT
        )
        specials.forEach { (label, code) ->
            add(KeyOption(label, code, ControlActionType.KEYBOARD_KEY, "System"))
        }

        // Symbols
        val symbols = listOf(
            "`" to KeyEvent.KEYCODE_GRAVE,
            "-" to KeyEvent.KEYCODE_MINUS,
            "=" to KeyEvent.KEYCODE_EQUALS,
            "[" to KeyEvent.KEYCODE_LEFT_BRACKET,
            "]" to KeyEvent.KEYCODE_RIGHT_BRACKET,
            "\\" to KeyEvent.KEYCODE_BACKSLASH,
            ";" to KeyEvent.KEYCODE_SEMICOLON,
            "'" to KeyEvent.KEYCODE_APOSTROPHE,
            "," to KeyEvent.KEYCODE_COMMA,
            "." to KeyEvent.KEYCODE_PERIOD,
            "/" to KeyEvent.KEYCODE_SLASH
        )
        symbols.forEach { (label, code) ->
            add(KeyOption(label, code, ControlActionType.KEYBOARD_KEY, "Symbols"))
        }

        // Mouse actions
        add(KeyOption("LMB", 1, ControlActionType.MOUSE_LEFT, "Mouse"))
        add(KeyOption("RMB", 2, ControlActionType.MOUSE_RIGHT, "Mouse"))
        add(KeyOption("MMB", 3, ControlActionType.MOUSE_MIDDLE, "Mouse"))
        add(KeyOption("SCR ↑", 4, ControlActionType.MOUSE_SCROLL_UP, "Mouse"))
        add(KeyOption("SCR ↓", 5, ControlActionType.MOUSE_SCROLL_DOWN, "Mouse"))

        // Gamepad buttons (so AFK/Editor can pick any gamepad button too)
        val gamepadButtons = listOf(
            "A" to KeyEvent.KEYCODE_BUTTON_A,
            "B" to KeyEvent.KEYCODE_BUTTON_B,
            "X" to KeyEvent.KEYCODE_BUTTON_X,
            "Y" to KeyEvent.KEYCODE_BUTTON_Y,
            "LB" to KeyEvent.KEYCODE_BUTTON_L1,
            "RB" to KeyEvent.KEYCODE_BUTTON_R1,
            "LT" to KeyEvent.KEYCODE_BUTTON_L2,
            "RT" to KeyEvent.KEYCODE_BUTTON_R2,
            "L3" to KeyEvent.KEYCODE_BUTTON_THUMBL,
            "R3" to KeyEvent.KEYCODE_BUTTON_THUMBR,
            "START" to KeyEvent.KEYCODE_BUTTON_START,
            "SELECT" to KeyEvent.KEYCODE_BUTTON_SELECT,
            "HOME" to KeyEvent.KEYCODE_BUTTON_MODE
        )
        gamepadButtons.forEach { (label, code) ->
            add(KeyOption(label, code, ControlActionType.GAMEPAD_BUTTON, "Gamepad"))
        }

        // TV Remote & Phone keys
        val tvPhoneKeys = listOf(
            "VOL +" to KeyEvent.KEYCODE_VOLUME_UP,
            "VOL -" to KeyEvent.KEYCODE_VOLUME_DOWN,
            "MUTE" to KeyEvent.KEYCODE_VOLUME_MUTE,
            "CH +" to KeyEvent.KEYCODE_CHANNEL_UP,
            "CH -" to KeyEvent.KEYCODE_CHANNEL_DOWN,
            "TV POWER" to KeyEvent.KEYCODE_TV_POWER,
            "OK / CENTER" to KeyEvent.KEYCODE_DPAD_CENTER,
            "CALL (ON)" to KeyEvent.KEYCODE_CALL,
            "END (BACK)" to KeyEvent.KEYCODE_ENDCALL,
            "REWIND" to KeyEvent.KEYCODE_MEDIA_REWIND,
            "PLAY/PAUSE" to KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE,
            "FAST FWD" to KeyEvent.KEYCODE_MEDIA_FAST_FORWARD,
            "VOICE / MIC" to KeyEvent.KEYCODE_VOICE_ASSIST
        )
        tvPhoneKeys.forEach { (label, code) ->
            add(KeyOption(label, code, ControlActionType.KEYBOARD_KEY, "TV & Phone"))
        }

        // Unbound slot
        add(KeyOption("NONE", KeyEvent.KEYCODE_UNKNOWN, ControlActionType.NONE, "System"))
    }

    val categories: List<String> = listOf("Letters", "Numbers", "Function", "System", "Symbols", "Mouse", "Gamepad", "TV & Phone")

    /**
     * Default PC Mode layout matching the user's attached screenshot:
     *  - Top-left: ESC, NONE pills; B, N, M circles; TAB circle
     *  - Bottom-left: Classic 4-way cross D-Pad (WASD / movement)
     *  - Bottom-center: NONE, ENTER pills
     *  - Top-right: F5, F9 pills; 2x5 grid of 1..0 circles
     *  - Bottom-right: CTRL, SHIFT, ALT circles
     */
    fun defaultPcLayout(): List<CustomControlItem> = listOf(
        // Top-left pills
        CustomControlItem("pc_esc", "ESC", ControlActionType.KEYBOARD_KEY, KeyEvent.KEYCODE_ESCAPE, 0.095f, 0.11f, 44f, 1.65f, ControlShape.ROUNDED_RECT),
        CustomControlItem("pc_none_l", "NONE", ControlActionType.NONE, KeyEvent.KEYCODE_UNKNOWN, 0.195f, 0.11f, 44f, 1.65f, ControlShape.ROUNDED_RECT),
        // Row B, N, M
        CustomControlItem("pc_b", "B", ControlActionType.KEYBOARD_KEY, KeyEvent.KEYCODE_B, 0.08f, 0.24f, 42f, 1f, ControlShape.CIRCLE),
        CustomControlItem("pc_n", "N", ControlActionType.KEYBOARD_KEY, KeyEvent.KEYCODE_N, 0.132f, 0.24f, 42f, 1f, ControlShape.CIRCLE),
        CustomControlItem("pc_m", "M", ControlActionType.KEYBOARD_KEY, KeyEvent.KEYCODE_M, 0.184f, 0.24f, 42f, 1f, ControlShape.CIRCLE),
        // TAB
        CustomControlItem("pc_tab", "TAB", ControlActionType.KEYBOARD_KEY, KeyEvent.KEYCODE_TAB, 0.088f, 0.44f, 46f, 1f, ControlShape.CIRCLE),
        // Classic 4-way cross D-Pad (WASD)
        CustomControlItem("pc_wasd", "WASD", ControlActionType.WASD_GROUP, KeyEvent.KEYCODE_UNKNOWN, 0.125f, 0.74f, 118f, 1f, ControlShape.CIRCLE, DirectionalStyle.DPAD_CROSS),

        // Bottom-center pills
        CustomControlItem("pc_none_b", "NONE", ControlActionType.NONE, KeyEvent.KEYCODE_UNKNOWN, 0.468f, 0.88f, 40f, 1.65f, ControlShape.PILL),
        CustomControlItem("pc_enter", "ENTER", ControlActionType.KEYBOARD_KEY, KeyEvent.KEYCODE_ENTER, 0.55f, 0.88f, 40f, 1.65f, ControlShape.PILL),

        // Top-right pills
        CustomControlItem("pc_f5", "F5", ControlActionType.KEYBOARD_KEY, KeyEvent.KEYCODE_F5, 0.805f, 0.11f, 44f, 1.65f, ControlShape.ROUNDED_RECT),
        CustomControlItem("pc_f9", "F9", ControlActionType.KEYBOARD_KEY, KeyEvent.KEYCODE_F9, 0.905f, 0.11f, 44f, 1.65f, ControlShape.ROUNDED_RECT),

        // 2x5 number grid (1..0)
        CustomControlItem("pc_1", "1", ControlActionType.KEYBOARD_KEY, KeyEvent.KEYCODE_1, 0.905f, 0.23f, 36f, 1f, ControlShape.CIRCLE),
        CustomControlItem("pc_2", "2", ControlActionType.KEYBOARD_KEY, KeyEvent.KEYCODE_2, 0.955f, 0.23f, 36f, 1f, ControlShape.CIRCLE),
        CustomControlItem("pc_3", "3", ControlActionType.KEYBOARD_KEY, KeyEvent.KEYCODE_3, 0.905f, 0.33f, 36f, 1f, ControlShape.CIRCLE),
        CustomControlItem("pc_4", "4", ControlActionType.KEYBOARD_KEY, KeyEvent.KEYCODE_4, 0.955f, 0.33f, 36f, 1f, ControlShape.CIRCLE),
        CustomControlItem("pc_5", "5", ControlActionType.KEYBOARD_KEY, KeyEvent.KEYCODE_5, 0.905f, 0.43f, 36f, 1f, ControlShape.CIRCLE),
        CustomControlItem("pc_6", "6", ControlActionType.KEYBOARD_KEY, KeyEvent.KEYCODE_6, 0.955f, 0.43f, 36f, 1f, ControlShape.CIRCLE),
        CustomControlItem("pc_7", "7", ControlActionType.KEYBOARD_KEY, KeyEvent.KEYCODE_7, 0.905f, 0.53f, 36f, 1f, ControlShape.CIRCLE),
        CustomControlItem("pc_8", "8", ControlActionType.KEYBOARD_KEY, KeyEvent.KEYCODE_8, 0.955f, 0.53f, 36f, 1f, ControlShape.CIRCLE),
        CustomControlItem("pc_9", "9", ControlActionType.KEYBOARD_KEY, KeyEvent.KEYCODE_9, 0.905f, 0.63f, 36f, 1f, ControlShape.CIRCLE),
        CustomControlItem("pc_0", "0", ControlActionType.KEYBOARD_KEY, KeyEvent.KEYCODE_0, 0.955f, 0.63f, 36f, 1f, ControlShape.CIRCLE),

        // Bottom-right modifiers
        CustomControlItem("pc_ctrl", "CTRL", ControlActionType.KEYBOARD_KEY, KeyEvent.KEYCODE_CTRL_LEFT, 0.798f, 0.63f, 52f, 1f, ControlShape.CIRCLE),
        CustomControlItem("pc_shift", "SHIFT", ControlActionType.KEYBOARD_KEY, KeyEvent.KEYCODE_SHIFT_LEFT, 0.798f, 0.82f, 52f, 1f, ControlShape.CIRCLE),
        CustomControlItem("pc_alt", "ALT", ControlActionType.KEYBOARD_KEY, KeyEvent.KEYCODE_ALT_LEFT, 0.868f, 0.82f, 52f, 1f, ControlShape.CIRCLE)
    )
}

object CustomLayoutStorage {
    private const val PREFS_NAME = "virtcontroller_prefs"
    private const val KEY_PC_LAYOUT = "layout_pc"
    private const val KEY_KBM_LAYOUT = "layout_kbm"
    private const val KEY_SETTINGS = "settings_json"

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private fun controlsToJson(items: List<CustomControlItem>): JSONArray =
        JSONArray().apply {
            items.forEach { item ->
                put(
                    JSONObject().apply {
                        put("id", item.id)
                        put("label", item.label)
                        put("actionType", item.actionType.name)
                        put("keyCode", item.keyCode)
                        put("xFrac", item.xFrac.toDouble())
                        put("yFrac", item.yFrac.toDouble())
                        put("sizeDp", item.sizeDp.toDouble())
                        put("widthRatio", item.widthRatio.toDouble())
                        put("shape", item.shape.name)
                        put("directionalStyle", item.directionalStyle.name)
                    }
                )
            }
        }

    private fun controlsFromJson(arr: JSONArray): List<CustomControlItem> = buildList {
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            add(
                CustomControlItem(
                    id = o.optString("id", UUID.randomUUID().toString()),
                    label = o.optString("label", "KEY"),
                    actionType = runCatching {
                        ControlActionType.valueOf(o.optString("actionType"))
                    }.getOrDefault(ControlActionType.KEYBOARD_KEY),
                    keyCode = o.optInt("keyCode", KeyEvent.KEYCODE_UNKNOWN),
                    xFrac = o.optDouble("xFrac", 0.5).toFloat().coerceIn(0.03f, 0.97f),
                    yFrac = o.optDouble("yFrac", 0.5).toFloat().coerceIn(0.05f, 0.95f),
                    sizeDp = o.optDouble("sizeDp", 52.0).toFloat().coerceIn(32f, 150f),
                    widthRatio = o.optDouble("widthRatio", 1.0).toFloat().coerceIn(0.8f, 3.0f),
                    shape = runCatching {
                        ControlShape.valueOf(o.optString("shape"))
                    }.getOrDefault(ControlShape.CIRCLE),
                    directionalStyle = runCatching {
                        DirectionalStyle.valueOf(o.optString("directionalStyle"))
                    }.getOrDefault(DirectionalStyle.DPAD_CROSS)
                )
            )
        }
    }

    fun saveControls(context: Context, isPcMode: Boolean, items: List<CustomControlItem>) {
        prefs(context).edit()
            .putString(if (isPcMode) KEY_PC_LAYOUT else KEY_KBM_LAYOUT, controlsToJson(items).toString())
            .apply()
    }

    fun loadControls(context: Context, isPcMode: Boolean): List<CustomControlItem> {
        val raw = prefs(context).getString(if (isPcMode) KEY_PC_LAYOUT else KEY_KBM_LAYOUT, null)
            ?: return if (isPcMode) KeyboardCatalog.defaultPcLayout() else emptyList()
        return try {
            controlsFromJson(JSONArray(raw))
        } catch (_: Throwable) {
            if (isPcMode) KeyboardCatalog.defaultPcLayout() else emptyList()
        }
    }

    fun saveSettings(context: Context, settings: ControllerSettings) {
        val json = JSONObject().apply {
            put("type", settings.type.name)
            put("opacity", settings.opacity.toDouble())
            put("scale", settings.scale.toDouble())
            put("hapticFeedback", settings.hapticFeedback)
            put("enableTurboButton", settings.enableTurboButton)
            put("enableHoldButton", settings.enableHoldButton)
            put("enableAfkButton", settings.enableAfkButton)
            put("turboIntervalMs", settings.turboIntervalMs)
            put("afkTargetLabel", settings.afkTargetLabel)
            put("afkTargetKeyCode", settings.afkTargetKeyCode)
            put("afkTargetActionType", settings.afkTargetActionType.name)
            put("afkCooldownMs", settings.afkCooldownMs)
            put("mouseSensitivity", settings.mouseSensitivity.toDouble())
            put("enableTouchOffButton", settings.enableTouchOffButton)
            put("volumeButtonRestoresTouch", settings.volumeButtonRestoresTouch)
            put("rightSideAsRightStick", settings.rightSideAsRightStick)
            put("uiStyle", settings.uiStyle.name)
            put("enableSettingsButton", settings.enableSettingsButton)
            put("settingsButtonXFrac", settings.settingsButtonXFrac.toDouble())
            put("settingsButtonYFrac", settings.settingsButtonYFrac.toDouble())
            put("hiddenButtonIds", JSONArray().apply { settings.hiddenButtonIds.forEach { put(it.name) } })
            put("dpadMode", settings.dpadMode.name)
            put("enableTabButton", settings.enableTabButton)
            put("desktopSiteMode", settings.desktopSiteMode)
            put("browserHomeUrl", settings.browserHomeUrl)
            put("enableMacroButton", settings.enableMacroButton)
            put("enableGeminiMode", settings.enableGeminiMode)
            put("geminiApiKey", settings.geminiApiKey)
            put("geminiModel", settings.geminiModel)
            put("geminiPrompt", settings.geminiPrompt)
            put("geminiIntervalMs", settings.geminiIntervalMs)
        }
        prefs(context).edit().putString(KEY_SETTINGS, json.toString()).apply()
    }

    fun loadSettings(context: Context): ControllerSettings {
        val raw = prefs(context).getString(KEY_SETTINGS, null) ?: return ControllerSettings()
        return try {
            val o = JSONObject(raw)
            ControllerSettings(
                type = runCatching { ControllerType.valueOf(o.optString("type")) }
                    .getOrDefault(ControllerType.XBOX),
                opacity = o.optDouble("opacity", 0.9).toFloat().coerceIn(0.2f, 1f),
                scale = o.optDouble("scale", 1.0).toFloat().coerceIn(0.75f, 1.25f),
                hapticFeedback = o.optBoolean("hapticFeedback", true),
                enableTurboButton = o.optBoolean("enableTurboButton", false),
                enableHoldButton = o.optBoolean("enableHoldButton", false),
                enableAfkButton = o.optBoolean("enableAfkButton", false),
                turboIntervalMs = o.optInt("turboIntervalMs", 80).coerceIn(30, 1000),
                afkTargetLabel = o.optString("afkTargetLabel", "A"),
                afkTargetKeyCode = o.optInt("afkTargetKeyCode", KeyEvent.KEYCODE_BUTTON_A),
                afkTargetActionType = runCatching {
                    ControlActionType.valueOf(o.optString("afkTargetActionType"))
                }.getOrDefault(ControlActionType.GAMEPAD_BUTTON),
                afkCooldownMs = o.optInt("afkCooldownMs", 500).coerceIn(50, 10000),
                mouseSensitivity = o.optDouble("mouseSensitivity", 1.4).toFloat().coerceIn(0.3f, 4.0f),
                enableTouchOffButton = o.optBoolean("enableTouchOffButton", true),
                volumeButtonRestoresTouch = o.optBoolean("volumeButtonRestoresTouch", true),
                rightSideAsRightStick = o.optBoolean("rightSideAsRightStick", false),
                uiStyle = runCatching {
                    ControllerUiStyle.valueOf(o.optString("uiStyle"))
                }.getOrDefault(ControllerUiStyle.GEFORCE_NOW),
                enableSettingsButton = o.optBoolean("enableSettingsButton", true),
                settingsButtonXFrac = o.optDouble("settingsButtonXFrac", 0.03).toFloat().coerceIn(0f, 0.95f),
                settingsButtonYFrac = o.optDouble("settingsButtonYFrac", 0.88).toFloat().coerceIn(0f, 0.95f),
                hiddenButtonIds = runCatching {
                    val arr = o.optJSONArray("hiddenButtonIds") ?: JSONArray()
                    buildSet {
                        for (i in 0 until arr.length()) {
                            runCatching { add(ButtonId.valueOf(arr.getString(i))) }
                        }
                    }
                }.getOrDefault(emptySet()),
                dpadMode = runCatching {
                    DpadMode.valueOf(o.optString("dpadMode"))
                }.getOrDefault(DpadMode.BUTTONS),
                enableTabButton = o.optBoolean("enableTabButton", true),
                desktopSiteMode = o.optBoolean("desktopSiteMode", true),
                browserHomeUrl = o.optString("browserHomeUrl", "https://www.google.com")
                    .ifBlank { "https://www.google.com" },
                enableMacroButton = o.optBoolean("enableMacroButton", true),
                enableGeminiMode = o.optBoolean("enableGeminiMode", true),
                geminiApiKey = o.optString("geminiApiKey", ""),
                geminiModel = o.optString("geminiModel", "gemini-2.5-flash")
                    .ifBlank { "gemini-2.5-flash" },
                geminiPrompt = o.optString(
                    "geminiPrompt",
                    "Observe the screen and play/interact intelligently toward the goal."
                ),
                geminiIntervalMs = o.optInt("geminiIntervalMs", 1800).coerceIn(700, 10000)
            )
        } catch (_: Throwable) {
            ControllerSettings()
        }
    }

    private const val KEY_GAMEPAD_LAYOUTS = "gamepad_layouts_json"
    private const val KEY_SAVED_LAYOUTS = "saved_custom_layouts_json"

    private fun adjustmentMapToJson(map: Map<ButtonId, GamepadLayoutAdjustment>): JSONObject =
        JSONObject().apply {
            map.forEach { (btnId, adj) ->
                put(
                    btnId.name,
                    JSONObject().apply {
                        put("dx", adj.offsetXFrac.toDouble())
                        put("dy", adj.offsetYFrac.toDouble())
                        put("s", adj.sizeScale.toDouble())
                        put("wr", adj.widthRatio.toDouble())
                        adj.shape?.let { put("sh", it.name) }
                        adj.customLabel?.let { put("lb", it) }
                    }
                )
            }
        }

    private fun adjustmentMapFromJson(typeObj: JSONObject): Map<ButtonId, GamepadLayoutAdjustment> {
        val btnMap = mutableMapOf<ButtonId, GamepadLayoutAdjustment>()
        val btnKeys = typeObj.keys()
        while (btnKeys.hasNext()) {
            val btnName = btnKeys.next()
            val btnId = runCatching { ButtonId.valueOf(btnName) }.getOrNull() ?: continue
            val o = typeObj.optJSONObject(btnName) ?: continue
            val shapeName = o.optString("sh", "")
            val labelRaw = if (o.has("lb") && !o.isNull("lb")) o.optString("lb") else null
            btnMap[btnId] = GamepadLayoutAdjustment(
                offsetXFrac = o.optDouble("dx", 0.0).toFloat().coerceIn(-0.6f, 0.6f),
                offsetYFrac = o.optDouble("dy", 0.0).toFloat().coerceIn(-0.6f, 0.6f),
                sizeScale = o.optDouble("s", 1.0).toFloat().coerceIn(0.6f, 1.8f),
                widthRatio = o.optDouble("wr", 1.0).toFloat().coerceIn(0.8f, 2.5f),
                shape = if (shapeName.isNotEmpty()) runCatching { ControlShape.valueOf(shapeName) }.getOrNull() else null,
                customLabel = labelRaw?.takeIf { it.isNotBlank() }
            )
        }
        return btnMap
    }

    fun saveGamepadLayouts(
        context: Context,
        layouts: Map<ControllerType, Map<ButtonId, GamepadLayoutAdjustment>>
    ) {
        val root = JSONObject()
        layouts.forEach { (type, map) ->
            root.put(type.name, adjustmentMapToJson(map))
        }
        prefs(context).edit().putString(KEY_GAMEPAD_LAYOUTS, root.toString()).apply()
    }

    fun loadGamepadLayouts(
        context: Context
    ): Map<ControllerType, Map<ButtonId, GamepadLayoutAdjustment>> {
        val raw = prefs(context).getString(KEY_GAMEPAD_LAYOUTS, null) ?: return emptyMap()
        return try {
            val root = JSONObject(raw)
            val result = mutableMapOf<ControllerType, Map<ButtonId, GamepadLayoutAdjustment>>()
            val typeKeys = root.keys()
            while (typeKeys.hasNext()) {
                val typeName = typeKeys.next()
                val type = runCatching { ControllerType.valueOf(typeName) }.getOrNull() ?: continue
                val typeObj = root.optJSONObject(typeName) ?: continue
                result[type] = adjustmentMapFromJson(typeObj)
            }
            result
        } catch (_: Throwable) {
            emptyMap()
        }
    }

    fun saveSavedLayouts(context: Context, layouts: List<SavedCustomLayout>) {
        val arr = JSONArray()
        layouts.forEach { preset ->
            arr.put(
                JSONObject().apply {
                    put("id", preset.id)
                    put("name", preset.name)
                    put("type", preset.type.name)
                    put("gamepadAdjustments", adjustmentMapToJson(preset.gamepadAdjustments))
                    put("customItems", controlsToJson(preset.customItems))
                }
            )
        }
        prefs(context).edit().putString(KEY_SAVED_LAYOUTS, arr.toString()).apply()
    }

    fun loadSavedLayouts(context: Context): List<SavedCustomLayout> {
        val raw = prefs(context).getString(KEY_SAVED_LAYOUTS, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val type = runCatching { ControllerType.valueOf(o.optString("type")) }
                        .getOrNull() ?: continue
                    val adjObj = o.optJSONObject("gamepadAdjustments")
                    val itemsArr = o.optJSONArray("customItems")
                    add(
                        SavedCustomLayout(
                            id = o.optString("id", UUID.randomUUID().toString()),
                            name = o.optString("name", "${type.shortName} Layout"),
                            type = type,
                            gamepadAdjustments = if (adjObj != null) adjustmentMapFromJson(adjObj) else emptyMap(),
                            customItems = if (itemsArr != null) controlsFromJson(itemsArr) else emptyList()
                        )
                    )
                }
            }
        } catch (_: Throwable) {
            emptyList()
        }
    }
}
