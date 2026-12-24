package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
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
 * Renders the optional Turbo (T), HOLD, and AFK auto-spam buttons ONLY when
 * enabled in Settings.
 */
@Composable
fun SpecialActionRow(
    settings: ControllerSettings,
    onToggleTurbo: () -> Unit,
    onToggleHold: () -> Unit,
    onToggleAfk: () -> Unit,
    onToggleTouchOff: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val showTouchOff = settings.enableTouchOffButton && onToggleTouchOff != null
    if (!settings.enableTurboButton && !settings.enableHoldButton && !settings.enableAfkButton && !showTouchOff) {
        return
    }
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
    ) {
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
            .background(if (active) activeColor.copy(alpha = 0.85f) else Color(0x8814151A))
            .border(
                width = if (active) 2.dp else 1.25.dp,
                color = if (active) Color.White else Color(0xFFD0D4DC).copy(alpha = 0.85f),
                shape = RoundedCornerShape(50)
            )
            .testTag(testTagName)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp)
    ) {
        Text(
            text = label,
            color = if (active) Color(0xFF101216) else Color(0xFFEAECEF),
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1
        )
    }
}
