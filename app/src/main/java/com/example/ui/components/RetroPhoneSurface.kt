package com.example.ui.components

import android.view.KeyEvent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.BatteryFull
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.NetworkCell
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.ControlActionType
import kotlin.math.min

// Nokia 3510i authentic color palette
private val PhoneBodyNavy = Color(0xFF142442)
private val PhoneBodyNavyDark = Color(0xFF0C1628)
private val PhoneOrangeGrip = Color(0xFFFF6D00)
private val PhoneOrangeGripDark = Color(0xFFD84315)
private val PhoneBezelSilver = Color(0xFF8C9BAE)
private val KeySilver = Color(0xFFCFD8DC)
private val KeySilverPressed = Color(0xFFECEFF1)
private val KeyBorderSilver = Color(0xFF78909C)

// Retro 3510i Color LCD screen palette (96x65 CSTN display)
private val RetroLcdBg = Color(0xFF9EA7B8)
private val RetroLcdContentBg = Color(0xFFB0BACB)
private val RetroLcdTextDark = Color(0xFF1A2238)
private val RetroLcdAccent = Color(0xFF37474F)

/**
 * Authentic Nokia 3510i retro phone surface with:
 * - Top cropped retro LCD display (status bar, carrier, clock, dialed number / live key feedback)
 * - Silver curved D-Pad rocker with Up, Down, Left, Right and Center Select
 * - Left Soft Key (Menu) and Right Soft Key (Back / Clear)
 * - Green Call / "On" button (KEYCODE_CALL)
 * - Red End / "Back" button (KEYCODE_ENDCALL)
 * - Full 12-key curved T9 numeric keypad (1..9, *, 0, #) with authentic 3510i winged layout
 * - Navy blue chassis with iconic orange side rubber grips and earpiece slots
 */
@Composable
fun RetroPhoneSurface(
    opacity: Float = 0.95f,
    scale: Float = 1.0f,
    backgroundColor: Color = Color.Transparent,
    controlsVisible: Boolean = true,
    onActionPress: (actionType: ControlActionType, keyCode: Int, label: String) -> Unit,
    onActionRelease: (actionType: ControlActionType, keyCode: Int, label: String) -> Unit = { _, _, _ -> },
    modifier: Modifier = Modifier
) {
    if (!controlsVisible) return

    var dialedNumber by remember { mutableStateOf("") }
    var lastActionLabel by remember { mutableStateOf("Ready") }

    BoxWithConstraints(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .fillMaxSize()
            .background(backgroundColor)
            .alpha(opacity.coerceIn(0.2f, 1f))
            .padding(8.dp)
    ) {
        val availableW = maxWidth
        val availableH = maxHeight
        val s = (scale * min(availableW.value / 360f, availableH.value / 720f).coerceIn(0.85f, 1.35f)).coerceIn(0.75f, 1.4f)

        val phoneWidth = (290f * s).coerceIn(250f, 390f).dp

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .padding(vertical = 10.dp)
        ) {
            // Main Phone Chassis (Navy blue body flanked with orange grips)
            Surface(
                shape = RoundedCornerShape(topStart = 48.dp, topEnd = 48.dp, bottomStart = 40.dp, bottomEnd = 40.dp),
                color = PhoneBodyNavy,
                border = androidx.compose.foundation.BorderStroke(2.dp, Color(0xFF283E65)),
                shadowElevation = 14.dp,
                modifier = Modifier
                    .width(phoneWidth)
                    .testTag("retro_phone_chassis")
            ) {
                Box(modifier = Modifier.fillMaxWidth()) {
                    // Left Orange Rubber Grip
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .width(8.dp)
                            .height((420f * s).dp)
                            .clip(RoundedCornerShape(topEnd = 8.dp, bottomEnd = 8.dp))
                            .background(
                                Brush.verticalGradient(
                                    listOf(PhoneOrangeGrip, PhoneOrangeGripDark, PhoneOrangeGrip)
                                )
                            )
                    )

                    // Right Orange Rubber Grip
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .width(8.dp)
                            .height((420f * s).dp)
                            .clip(RoundedCornerShape(topStart = 8.dp, bottomStart = 8.dp))
                            .background(
                                Brush.verticalGradient(
                                    listOf(PhoneOrangeGrip, PhoneOrangeGripDark, PhoneOrangeGrip)
                                )
                            )
                    )

                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 16.dp)
                    ) {
                        // --- EARPIECE SPEAKER SLOTS ---
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(bottom = 8.dp)
                        ) {
                            repeat(5) {
                                Box(
                                    modifier = Modifier
                                        .width(3.dp)
                                        .height(10.dp)
                                        .clip(RoundedCornerShape(2.dp))
                                        .background(Color(0xFF090E18))
                                )
                            }
                        }

                        // --- NOKIA BRANDING ---
                        Text(
                            text = "NOKIA",
                            color = Color(0xFFE0E6F0),
                            fontSize = (15f * s).coerceIn(12f, 18f).sp,
                            fontWeight = FontWeight.ExtraBold,
                            fontFamily = FontFamily.SansSerif,
                            letterSpacing = 2.sp,
                            modifier = Modifier.padding(bottom = 8.dp)
                        )

                        // --- CROPPED RETRO COLOR LCD SCREEN (User requested cropped screen) ---
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color(0xFF1E2638),
                            border = androidx.compose.foundation.BorderStroke(2.dp, Color(0xFF3A4763)),
                            shadowElevation = 6.dp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height((140f * s).coerceIn(120f, 180f).dp)
                                .testTag("retro_phone_lcd_screen")
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(5.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(
                                        Brush.verticalGradient(
                                            listOf(RetroLcdContentBg, RetroLcdBg)
                                        )
                                    )
                                    .border(1.dp, Color(0x66000000), RoundedCornerShape(8.dp))
                                    .padding(6.dp)
                            ) {
                                // LCD Status Bar (Top: Signal, Operator/Clock, Battery)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .align(Alignment.TopCenter),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = Icons.Default.NetworkCell,
                                            contentDescription = null,
                                            tint = RetroLcdTextDark,
                                            modifier = Modifier.size(12.dp)
                                        )
                                        Text(
                                            text = " VirtGSM",
                                            color = RetroLcdTextDark,
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.Bold,
                                            fontFamily = FontFamily.Monospace
                                        )
                                    }
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = "12:30 ",
                                            color = RetroLcdTextDark,
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.Bold,
                                            fontFamily = FontFamily.Monospace
                                        )
                                        Icon(
                                            imageVector = Icons.Default.BatteryFull,
                                            contentDescription = null,
                                            tint = RetroLcdTextDark,
                                            modifier = Modifier.size(12.dp)
                                        )
                                    }
                                }

                                // LCD Center: Display dialed number or Nokia connecting graphic / status
                                Column(
                                    modifier = Modifier
                                        .align(Alignment.Center)
                                        .fillMaxWidth(),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    if (dialedNumber.isNotEmpty()) {
                                        Text(
                                            text = dialedNumber,
                                            color = RetroLcdTextDark,
                                            fontSize = (16f * s).coerceIn(14f, 22f).sp,
                                            fontWeight = FontWeight.Bold,
                                            fontFamily = FontFamily.Monospace,
                                            textAlign = TextAlign.Center,
                                            maxLines = 2
                                        )
                                        Text(
                                            text = "Press Call (On)",
                                            color = RetroLcdAccent,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Medium,
                                            fontFamily = FontFamily.Monospace
                                        )
                                    } else {
                                        Text(
                                            text = "🤝 NOKIA 3510i",
                                            color = RetroLcdTextDark,
                                            fontSize = (13f * s).coerceIn(11f, 16f).sp,
                                            fontWeight = FontWeight.Bold,
                                            fontFamily = FontFamily.Monospace,
                                            textAlign = TextAlign.Center
                                        )
                                        Text(
                                            text = "Last: $lastActionLabel",
                                            color = RetroLcdAccent,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Medium,
                                            fontFamily = FontFamily.Monospace
                                        )
                                    }
                                }

                                // LCD Bottom Soft Key Labels
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .align(Alignment.BottomCenter),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Menu",
                                        color = RetroLcdTextDark,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        fontFamily = FontFamily.Monospace
                                    )
                                    Text(
                                        text = if (dialedNumber.isNotEmpty()) "Clear" else "Names",
                                        color = RetroLcdTextDark,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        fontFamily = FontFamily.Monospace
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height((10f * s).dp))

                        // --- CURVED NAVIGATION D-PAD ROCKER & SOFT KEYS ---
                        // Winged D-Pad rocker with Up, Down, Left, Right and Center
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height((54f * s).coerceIn(46f, 66f).dp)
                        ) {
                            // Left Soft Key
                            Box(
                                modifier = Modifier
                                    .align(Alignment.CenterStart)
                                    .padding(start = 2.dp)
                            ) {
                                RetroSoftKey(
                                    label = "—",
                                    contentDesc = "Left Soft Key (Menu)",
                                    width = (48f * s).dp,
                                    height = (28f * s).dp,
                                    onPress = {
                                        lastActionLabel = "Menu"
                                        onActionPress(ControlActionType.KEYBOARD_KEY, KeyEvent.KEYCODE_MENU, "Menu")
                                    },
                                    onRelease = {
                                        onActionRelease(ControlActionType.KEYBOARD_KEY, KeyEvent.KEYCODE_MENU, "Menu")
                                    }
                                )
                            }

                            // Curved Silver D-Pad Rocker (Center)
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = KeySilver,
                                border = androidx.compose.foundation.BorderStroke(1.5.dp, KeyBorderSilver),
                                shadowElevation = 4.dp,
                                modifier = Modifier
                                    .align(Alignment.Center)
                                    .width((120f * s).coerceIn(100f, 150f).dp)
                                    .height((48f * s).coerceIn(42f, 58f).dp)
                                    .testTag("retro_phone_dpad")
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxSize(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    // Left
                                    RetroDpadDirection(
                                        icon = Icons.Default.KeyboardArrowLeft,
                                        contentDesc = "D-Pad Left",
                                        modifier = Modifier.weight(1f),
                                        onPress = {
                                            lastActionLabel = "Left"
                                            onActionPress(ControlActionType.KEYBOARD_KEY, KeyEvent.KEYCODE_DPAD_LEFT, "Left")
                                        },
                                        onRelease = {
                                            onActionRelease(ControlActionType.KEYBOARD_KEY, KeyEvent.KEYCODE_DPAD_LEFT, "Left")
                                        }
                                    )

                                    // Up/Down / Center column
                                    Column(
                                        modifier = Modifier.weight(1.2f),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.Center
                                    ) {
                                        RetroDpadDirection(
                                            icon = Icons.Default.KeyboardArrowUp,
                                            contentDesc = "D-Pad Up",
                                            modifier = Modifier.fillMaxWidth().weight(1f),
                                            onPress = {
                                                lastActionLabel = "Up"
                                                onActionPress(ControlActionType.KEYBOARD_KEY, KeyEvent.KEYCODE_DPAD_UP, "Up")
                                            },
                                            onRelease = {
                                                onActionRelease(ControlActionType.KEYBOARD_KEY, KeyEvent.KEYCODE_DPAD_UP, "Up")
                                            }
                                        )
                                        RetroDpadDirection(
                                            icon = Icons.Default.KeyboardArrowDown,
                                            contentDesc = "D-Pad Down",
                                            modifier = Modifier.fillMaxWidth().weight(1f),
                                            onPress = {
                                                lastActionLabel = "Down"
                                                onActionPress(ControlActionType.KEYBOARD_KEY, KeyEvent.KEYCODE_DPAD_DOWN, "Down")
                                            },
                                            onRelease = {
                                                onActionRelease(ControlActionType.KEYBOARD_KEY, KeyEvent.KEYCODE_DPAD_DOWN, "Down")
                                            }
                                        )
                                    }

                                    // Right
                                    RetroDpadDirection(
                                        icon = Icons.Default.KeyboardArrowRight,
                                        contentDesc = "D-Pad Right",
                                        modifier = Modifier.weight(1f),
                                        onPress = {
                                            lastActionLabel = "Right"
                                            onActionPress(ControlActionType.KEYBOARD_KEY, KeyEvent.KEYCODE_DPAD_RIGHT, "Right")
                                        },
                                        onRelease = {
                                            onActionRelease(ControlActionType.KEYBOARD_KEY, KeyEvent.KEYCODE_DPAD_RIGHT, "Right")
                                        }
                                    )
                                }
                            }

                            // Right Soft Key (Back / Clear)
                            Box(
                                modifier = Modifier
                                    .align(Alignment.CenterEnd)
                                    .padding(end = 2.dp)
                            ) {
                                RetroSoftKey(
                                    label = "—",
                                    contentDesc = "Right Soft Key (Back/Clear)",
                                    width = (48f * s).dp,
                                    height = (28f * s).dp,
                                    onPress = {
                                        if (dialedNumber.isNotEmpty()) {
                                            dialedNumber = dialedNumber.dropLast(1)
                                            lastActionLabel = "Clear"
                                        } else {
                                            lastActionLabel = "Back"
                                        }
                                        onActionPress(ControlActionType.KEYBOARD_KEY, KeyEvent.KEYCODE_BACK, "Back")
                                    },
                                    onRelease = {
                                        onActionRelease(ControlActionType.KEYBOARD_KEY, KeyEvent.KEYCODE_BACK, "Back")
                                    }
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height((6f * s).dp))

                        // --- CALL (ON) & END (BACK) ROW (Explicitly requested: "you can use dpad and on and back") ---
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // Green Call / "On" key
                            RetroActionButton(
                                label = "ON / CALL",
                                icon = Icons.Default.Phone,
                                color = Color(0xFF00C853),
                                contentDesc = "On / Call Button",
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 8.dp),
                                height = (38f * s).coerceAtLeast(34f).dp,
                                onPress = {
                                    lastActionLabel = if (dialedNumber.isNotEmpty()) "Calling..." else "Call / On"
                                    onActionPress(ControlActionType.KEYBOARD_KEY, KeyEvent.KEYCODE_CALL, "Call")
                                },
                                onRelease = {
                                    onActionRelease(ControlActionType.KEYBOARD_KEY, KeyEvent.KEYCODE_CALL, "Call")
                                }
                            )

                            // Red End / "Back" key
                            RetroActionButton(
                                label = "BACK / END",
                                icon = Icons.AutoMirrored.Filled.ArrowBack,
                                color = Color(0xFFD50000),
                                contentDesc = "Back / End Button",
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(start = 8.dp),
                                height = (38f * s).coerceAtLeast(34f).dp,
                                onPress = {
                                    if (dialedNumber.isNotEmpty()) {
                                        dialedNumber = ""
                                        lastActionLabel = "Cleared"
                                    } else {
                                        lastActionLabel = "End / Back"
                                    }
                                    onActionPress(ControlActionType.KEYBOARD_KEY, KeyEvent.KEYCODE_ENDCALL, "End")
                                },
                                onRelease = {
                                    onActionRelease(ControlActionType.KEYBOARD_KEY, KeyEvent.KEYCODE_ENDCALL, "End")
                                }
                            )
                        }

                        Spacer(modifier = Modifier.height((8f * s).dp))

                        // --- 12-KEY RETRO NOKIA 3510i KEYPAD (Rows 1..4) ---
                        Column(
                            verticalArrangement = Arrangement.spacedBy((6f * s).dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            // Row 1: 1, 2, 3
                            Row(
                                horizontalArrangement = Arrangement.spacedBy((6f * s).dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                RetroKeypadButton(
                                    digit = "1",
                                    subtext = "oo",
                                    modifier = Modifier.weight(1f),
                                    scale = s,
                                    onPress = {
                                        if (dialedNumber.length < 24) dialedNumber += "1"
                                        lastActionLabel = "Key 1"
                                        onActionPress(ControlActionType.KEYBOARD_KEY, KeyEvent.KEYCODE_1, "1")
                                    },
                                    onRelease = { onActionRelease(ControlActionType.KEYBOARD_KEY, KeyEvent.KEYCODE_1, "1") }
                                )
                                RetroKeypadButton(
                                    digit = "2",
                                    subtext = "abc",
                                    modifier = Modifier.weight(1f),
                                    scale = s,
                                    onPress = {
                                        if (dialedNumber.length < 24) dialedNumber += "2"
                                        lastActionLabel = "Key 2"
                                        onActionPress(ControlActionType.KEYBOARD_KEY, KeyEvent.KEYCODE_2, "2")
                                    },
                                    onRelease = { onActionRelease(ControlActionType.KEYBOARD_KEY, KeyEvent.KEYCODE_2, "2") }
                                )
                                RetroKeypadButton(
                                    digit = "3",
                                    subtext = "def",
                                    modifier = Modifier.weight(1f),
                                    scale = s,
                                    onPress = {
                                        if (dialedNumber.length < 24) dialedNumber += "3"
                                        lastActionLabel = "Key 3"
                                        onActionPress(ControlActionType.KEYBOARD_KEY, KeyEvent.KEYCODE_3, "3")
                                    },
                                    onRelease = { onActionRelease(ControlActionType.KEYBOARD_KEY, KeyEvent.KEYCODE_3, "3") }
                                )
                            }

                            // Row 2: 4, 5, 6
                            Row(
                                horizontalArrangement = Arrangement.spacedBy((6f * s).dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                RetroKeypadButton(
                                    digit = "4",
                                    subtext = "ghi",
                                    modifier = Modifier.weight(1f),
                                    scale = s,
                                    onPress = {
                                        if (dialedNumber.length < 24) dialedNumber += "4"
                                        lastActionLabel = "Key 4"
                                        onActionPress(ControlActionType.KEYBOARD_KEY, KeyEvent.KEYCODE_4, "4")
                                    },
                                    onRelease = { onActionRelease(ControlActionType.KEYBOARD_KEY, KeyEvent.KEYCODE_4, "4") }
                                )
                                RetroKeypadButton(
                                    digit = "5",
                                    subtext = "jkl",
                                    modifier = Modifier.weight(1f),
                                    scale = s,
                                    onPress = {
                                        if (dialedNumber.length < 24) dialedNumber += "5"
                                        lastActionLabel = "Key 5"
                                        onActionPress(ControlActionType.KEYBOARD_KEY, KeyEvent.KEYCODE_5, "5")
                                    },
                                    onRelease = { onActionRelease(ControlActionType.KEYBOARD_KEY, KeyEvent.KEYCODE_5, "5") }
                                )
                                RetroKeypadButton(
                                    digit = "6",
                                    subtext = "mno",
                                    modifier = Modifier.weight(1f),
                                    scale = s,
                                    onPress = {
                                        if (dialedNumber.length < 24) dialedNumber += "6"
                                        lastActionLabel = "Key 6"
                                        onActionPress(ControlActionType.KEYBOARD_KEY, KeyEvent.KEYCODE_6, "6")
                                    },
                                    onRelease = { onActionRelease(ControlActionType.KEYBOARD_KEY, KeyEvent.KEYCODE_6, "6") }
                                )
                            }

                            // Row 3: 7, 8, 9
                            Row(
                                horizontalArrangement = Arrangement.spacedBy((6f * s).dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                RetroKeypadButton(
                                    digit = "7",
                                    subtext = "pqrs",
                                    modifier = Modifier.weight(1f),
                                    scale = s,
                                    onPress = {
                                        if (dialedNumber.length < 24) dialedNumber += "7"
                                        lastActionLabel = "Key 7"
                                        onActionPress(ControlActionType.KEYBOARD_KEY, KeyEvent.KEYCODE_7, "7")
                                    },
                                    onRelease = { onActionRelease(ControlActionType.KEYBOARD_KEY, KeyEvent.KEYCODE_7, "7") }
                                )
                                RetroKeypadButton(
                                    digit = "8",
                                    subtext = "tuv",
                                    modifier = Modifier.weight(1f),
                                    scale = s,
                                    onPress = {
                                        if (dialedNumber.length < 24) dialedNumber += "8"
                                        lastActionLabel = "Key 8"
                                        onActionPress(ControlActionType.KEYBOARD_KEY, KeyEvent.KEYCODE_8, "8")
                                    },
                                    onRelease = { onActionRelease(ControlActionType.KEYBOARD_KEY, KeyEvent.KEYCODE_8, "8") }
                                )
                                RetroKeypadButton(
                                    digit = "9",
                                    subtext = "wxyz",
                                    modifier = Modifier.weight(1f),
                                    scale = s,
                                    onPress = {
                                        if (dialedNumber.length < 24) dialedNumber += "9"
                                        lastActionLabel = "Key 9"
                                        onActionPress(ControlActionType.KEYBOARD_KEY, KeyEvent.KEYCODE_9, "9")
                                    },
                                    onRelease = { onActionRelease(ControlActionType.KEYBOARD_KEY, KeyEvent.KEYCODE_9, "9") }
                                )
                            }

                            // Row 4: *, 0, #
                            Row(
                                horizontalArrangement = Arrangement.spacedBy((6f * s).dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                RetroKeypadButton(
                                    digit = "*",
                                    subtext = "+",
                                    modifier = Modifier.weight(1f),
                                    scale = s,
                                    onPress = {
                                        if (dialedNumber.length < 24) dialedNumber += "*"
                                        lastActionLabel = "Key *"
                                        onActionPress(ControlActionType.KEYBOARD_KEY, KeyEvent.KEYCODE_STAR, "*")
                                    },
                                    onRelease = { onActionRelease(ControlActionType.KEYBOARD_KEY, KeyEvent.KEYCODE_STAR, "*") }
                                )
                                RetroKeypadButton(
                                    digit = "0",
                                    subtext = "␣",
                                    modifier = Modifier.weight(1f),
                                    scale = s,
                                    onPress = {
                                        if (dialedNumber.length < 24) dialedNumber += "0"
                                        lastActionLabel = "Key 0"
                                        onActionPress(ControlActionType.KEYBOARD_KEY, KeyEvent.KEYCODE_0, "0")
                                    },
                                    onRelease = { onActionRelease(ControlActionType.KEYBOARD_KEY, KeyEvent.KEYCODE_0, "0") }
                                )
                                RetroKeypadButton(
                                    digit = "#",
                                    subtext = "⇧",
                                    modifier = Modifier.weight(1f),
                                    scale = s,
                                    onPress = {
                                        if (dialedNumber.length < 24) dialedNumber += "#"
                                        lastActionLabel = "Key #"
                                        onActionPress(ControlActionType.KEYBOARD_KEY, KeyEvent.KEYCODE_POUND, "#")
                                    },
                                    onRelease = { onActionRelease(ControlActionType.KEYBOARD_KEY, KeyEvent.KEYCODE_POUND, "#") }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RetroDpadDirection(
    icon: ImageVector,
    contentDesc: String,
    modifier: Modifier = Modifier,
    onPress: () -> Unit,
    onRelease: () -> Unit
) {
    var isPressed by remember { mutableStateOf(false) }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .fillMaxSize()
            .background(if (isPressed) Color(0x44FFFFFF) else Color.Transparent)
            .semantics { this.contentDescription = contentDesc }
            .pointerInput(Unit) {
                detectTapGestures(
                    onPress = {
                        isPressed = true
                        onPress()
                        tryAwaitRelease()
                        isPressed = false
                        onRelease()
                    }
                )
            }
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (isPressed) Color(0xFF0D47A1) else Color(0xFF37474F),
            modifier = Modifier.size(24.dp)
        )
    }
}

@Composable
private fun RetroSoftKey(
    label: String,
    contentDesc: String,
    width: Dp,
    height: Dp,
    onPress: () -> Unit,
    onRelease: () -> Unit
) {
    var isPressed by remember { mutableStateOf(false) }

    Surface(
        shape = RoundedCornerShape(8.dp),
        color = if (isPressed) KeySilverPressed else KeySilver,
        border = androidx.compose.foundation.BorderStroke(1.2.dp, KeyBorderSilver),
        shadowElevation = if (isPressed) 1.dp else 3.dp,
        modifier = Modifier
            .size(width = width, height = height)
            .semantics { this.contentDescription = contentDesc }
            .pointerInput(Unit) {
                detectTapGestures(
                    onPress = {
                        isPressed = true
                        onPress()
                        tryAwaitRelease()
                        isPressed = false
                        onRelease()
                    }
                )
            }
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = label,
                color = Color(0xFF37474F),
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp
            )
        }
    }
}

@Composable
private fun RetroActionButton(
    label: String,
    icon: ImageVector,
    color: Color,
    contentDesc: String,
    modifier: Modifier = Modifier,
    height: Dp,
    onPress: () -> Unit,
    onRelease: () -> Unit
) {
    var isPressed by remember { mutableStateOf(false) }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (isPressed) color.copy(alpha = 0.8f) else Color(0xFF1E283C),
        border = androidx.compose.foundation.BorderStroke(1.5.dp, color),
        shadowElevation = if (isPressed) 1.dp else 4.dp,
        modifier = modifier
            .height(height)
            .semantics { this.contentDescription = contentDesc }
            .pointerInput(Unit) {
                detectTapGestures(
                    onPress = {
                        isPressed = true
                        onPress()
                        tryAwaitRelease()
                        isPressed = false
                        onRelease()
                    }
                )
            }
    ) {
        Row(
            modifier = Modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (isPressed) Color.White else color,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                color = if (isPressed) Color.White else color,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.SansSerif
            )
        }
    }
}

@Composable
private fun RetroKeypadButton(
    digit: String,
    subtext: String,
    modifier: Modifier = Modifier,
    scale: Float,
    onPress: () -> Unit,
    onRelease: () -> Unit
) {
    var isPressed by remember { mutableStateOf(false) }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (isPressed) KeySilverPressed else KeySilver,
        border = androidx.compose.foundation.BorderStroke(1.5.dp, if (isPressed) Color.White else KeyBorderSilver),
        shadowElevation = if (isPressed) 1.dp else 3.dp,
        modifier = modifier
            .height((44f * scale).coerceIn(38f, 54f).dp)
            .semantics { contentDescription = "Key $digit $subtext" }
            .pointerInput(Unit) {
                detectTapGestures(
                    onPress = {
                        isPressed = true
                        onPress()
                        tryAwaitRelease()
                        isPressed = false
                        onRelease()
                    }
                )
            }
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = digit,
                color = Color(0xFF1A233A),
                fontSize = (17f * scale).coerceIn(15f, 21f).sp,
                fontWeight = FontWeight.ExtraBold,
                lineHeight = 18.sp
            )
            if (subtext.isNotEmpty()) {
                Text(
                    text = subtext,
                    color = Color(0xFF455A64),
                    fontSize = (9f * scale).coerceIn(8f, 11f).sp,
                    fontWeight = FontWeight.Bold,
                    lineHeight = 10.sp
                )
            }
        }
    }
}
