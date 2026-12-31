package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.ControllerSettings

/**
 * Renders the action chips tucked cleanly below the center Home icon:
 *  - T (Turbo), HOLD, AFK auto-spam (settings-gated)
 *  - NO TOUCH (Touch Screen Off mode)
 *  - TAB (quick focus key for desktop sites & apps)
 *  - REC / LOOP (gesture & button macro loop recorder)
 *  - AI / STOP AI (Gemini BYO-API vision agent Take Control / Stop)
 */
@Composable
fun SpecialActionRow(
    settings: ControllerSettings,
    onToggleTurbo: () -> Unit,
    onToggleHold: () -> Unit,
    onToggleAfk: () -> Unit,
    onToggleTouchOff: (() -> Unit)? = null,
    onTapTab: (() -> Unit)? = null,
    isMacroRecording: Boolean = false,
    isMacroPlaying: Boolean = false,
    macroEventCount: Int = 0,
    onToggleMacroRecord: (() -> Unit)? = null,
    onToggleMacroPlay: (() -> Unit)? = null,
    isGeminiRunning: Boolean = false,
    onToggleGemini: (() -> Unit)? = null,
    isGeminiAsking: Boolean = false,
    onToggleGeminiAsk: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val showTouchOff = settings.enableTouchOffButton && onToggleTouchOff != null
    val showTab = settings.enableTabButton && onTapTab != null
    val showMacro = settings.enableMacroButton && (onToggleMacroRecord != null || onToggleMacroPlay != null)
    val showGemini = settings.enableGeminiMode && (onToggleGemini != null || onToggleGeminiAsk != null)

    if (!settings.enableTurboButton &&
        !settings.enableHoldButton &&
        !settings.enableAfkButton &&
        !showTouchOff &&
        !showTab &&
        !showMacro &&
        !showGemini
    ) {
        return
    }

    Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 8.dp)
    ) {
        if (showTab) {
            SpecialToggleChip(
                label = "TAB",
                active = false,
                activeColor = Color(0xFF64B5F6),
                idleBorderColor = Color(0xFF64B5F6).copy(alpha = 0.85f),
                testTagName = "btn_tab_focus",
                onClick = onTapTab!!
            )
        }
        if (showMacro && onToggleMacroRecord != null) {
            SpecialToggleChip(
                label = if (isMacroRecording) "STOP REC ($macroEventCount)" else "REC",
                active = isMacroRecording,
                activeColor = Color(0xFFFF5252),
                idleBorderColor = Color(0xFFFF8A80).copy(alpha = 0.8f),
                testTagName = "btn_macro_record",
                onClick = onToggleMacroRecord
            )
        }
        if (showMacro && onToggleMacroPlay != null) {
            SpecialToggleChip(
                label = if (isMacroPlaying) "STOP LOOP" else "LOOP",
                active = isMacroPlaying,
                activeColor = Color(0xFF00E676),
                idleBorderColor = Color(0xFF69F0AE).copy(alpha = 0.8f),
                testTagName = "btn_macro_loop",
                onClick = onToggleMacroPlay
            )
        }
        if (showGemini && onToggleGemini != null) {
            SpecialToggleChip(
                label = if (isGeminiRunning) "STOP AI" else "AI PLAY",
                active = isGeminiRunning,
                activeColor = Color(0xFFAB47BC),
                idleBorderColor = Color(0xFFCE93D8).copy(alpha = 0.85f),
                testTagName = "btn_gemini_toggle",
                onClick = onToggleGemini
            )
        }
        if (showGemini && onToggleGeminiAsk != null) {
            SpecialToggleChip(
                label = if (isGeminiAsking) "STOP ASK" else "ASK AI",
                active = isGeminiAsking,
                activeColor = Color(0xFF26C6DA),
                idleBorderColor = Color(0xFF80DEEA).copy(alpha = 0.85f),
                testTagName = "btn_gemini_ask_toggle",
                onClick = onToggleGeminiAsk
            )
        }
        if (settings.enableTurboButton) {
            SpecialToggleChip(
                label = "T",
                active = settings.turboArmed,
                activeColor = Color(0xFFFF9800),
                testTagName = "btn_turbo_toggle",
                onClick = onToggleTurbo
            )
        }
        if (settings.enableHoldButton) {
            SpecialToggleChip(
                label = "HOLD",
                active = settings.holdArmed,
                activeColor = Color(0xFF00E5FF),
                testTagName = "btn_hold_toggle",
                onClick = onToggleHold
            )
        }
        if (settings.enableAfkButton) {
            SpecialToggleChip(
                label = if (settings.afkActive) "AFK •" else "AFK",
                active = settings.afkActive,
                activeColor = Color(0xFF00E676),
                testTagName = "btn_afk_toggle",
                onClick = onToggleAfk
            )
        }
        if (showTouchOff) {
            SpecialToggleChip(
                label = if (settings.touchScreenOffActive) "NO TOUCH •" else "NO TOUCH",
                active = settings.touchScreenOffActive,
                activeColor = Color(0xFFFF5252),
                testTagName = "btn_touch_off_toggle",
                onClick = onToggleTouchOff!!
            )
        }
    }
}

@Composable
private fun SpecialToggleChip(
    label: String,
    active: Boolean,
    activeColor: Color,
    idleBorderColor: Color = Color(0xFFD0D4DC).copy(alpha = 0.85f),
    testTagName: String,
    onClick: () -> Unit
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .widthIn(min = 48.dp)
            .height(48.dp)
            .padding(vertical = 7.dp)
            .clip(RoundedCornerShape(50))
            .background(if (active) activeColor.copy(alpha = 0.9f) else Color(0xA614151A))
            .border(
                width = if (active) 2.dp else 1.25.dp,
                color = if (active) Color.White else idleBorderColor,
                shape = RoundedCornerShape(50)
            )
            .testTag(testTagName)
            .clickable(onClick = onClick)
            .padding(horizontal = 11.dp)
    ) {
        Text(
            text = label,
            color = if (active) Color(0xFF101216) else Color(0xFFEAECEF),
            fontSize = 10.5.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1
        )
    }
}
