package com.example.ui.components

import android.view.KeyEvent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FastRewind
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.RocketLaunch
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material.icons.filled.VolumeDown
import androidx.compose.material.icons.filled.VolumeMute
import androidx.compose.material.icons.filled.VolumeUp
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
import androidx.compose.ui.graphics.Shape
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

private val RokuPurple = Color(0xFF6A1B9A)
private val RokuPurpleLight = Color(0xFF8E24AA)
private val RokuPurpleDark = Color(0xFF4A148C)
private val RemoteBodyBg = Color(0xFF181A20)
private val RemoteBodyBorder = Color(0xFF2E323D)
private val ButtonDarkBg = Color(0xFF242730)
private val ButtonDarkBorder = Color(0xFF383D4C)
private val ButtonPressedBg = Color(0xFF424756)
private val RokuTextGold = Color(0xFFFFD54F)

/**
 * Authentic Roku Voice Remote Pro interface matching the user's attachment:
 *  - Ergonomic rounded matte black remote chassis with front volume & channel buttons (made bigger for comfortable touch)
 *  - Top: Red Power, Back (←), Home (house)
 *  - Signature purple D-Pad cross (Up, Down, Left, Right) with center "OK" button
 *  - Front face: Volume Down, Mute, Volume Up AND Channel Down, Channel Up
 *  - Navigation / Backlit row: Replay, Mic/Voice, Star (*) options
 *  - Transport playback: Rewind, Play/Pause, Fast Forward
 *  - Quick launch app pills: Netflix, Disney+, Apple TV+, Live TV
 *  - Bottom purple fabric Roku branding tag
 */
@Composable
fun RokuRemoteSurface(
    opacity: Float = 0.95f,
    scale: Float = 1.0f,
    backgroundColor: Color = Color.Transparent,
    controlsVisible: Boolean = true,
    onActionPress: (actionType: ControlActionType, keyCode: Int, label: String) -> Unit,
    onActionRelease: (actionType: ControlActionType, keyCode: Int, label: String) -> Unit = { _, _, _ -> },
    modifier: Modifier = Modifier
) {
    if (!controlsVisible) return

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

        val remoteWidth = (280f * s).coerceIn(240f, 380f).dp
        val dpadOuterSize = (168f * s).coerceIn(140f, 220f).dp
        val dpadCenterSize = (54f * s).coerceIn(46f, 72f).dp

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .padding(vertical = 12.dp)
        ) {
            // Main Remote Body
            Surface(
                shape = RoundedCornerShape(44.dp),
                color = RemoteBodyBg,
                border = androidx.compose.foundation.BorderStroke(1.5.dp, RemoteBodyBorder),
                shadowElevation = 12.dp,
                modifier = Modifier
                    .width(remoteWidth)
                    .testTag("roku_remote_body")
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy((10f * s).dp),
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 20.dp)
                ) {
                    // --- TOP ROW: Power (center/right) & Back/Home ---
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RokuCircularButton(
                            icon = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDesc = "Back",
                            size = (42f * s).coerceAtLeast(38f).dp,
                            onPress = { onActionPress(ControlActionType.KEYBOARD_KEY, KeyEvent.KEYCODE_BACK, "Back") },
                            onRelease = { onActionRelease(ControlActionType.KEYBOARD_KEY, KeyEvent.KEYCODE_BACK, "Back") }
                        )

                        // Red TV Power button at top center
                        RokuCircularButton(
                            icon = Icons.Default.PowerSettingsNew,
                            contentDesc = "TV Power",
                            size = (44f * s).coerceAtLeast(40f).dp,
                            tint = Color(0xFFFF3D00),
                            bgBrush = Brush.radialGradient(listOf(Color(0x33FF3D00), ButtonDarkBg)),
                            onPress = { onActionPress(ControlActionType.KEYBOARD_KEY, KeyEvent.KEYCODE_TV_POWER, "TV Power") },
                            onRelease = { onActionRelease(ControlActionType.KEYBOARD_KEY, KeyEvent.KEYCODE_TV_POWER, "TV Power") }
                        )

                        RokuCircularButton(
                            icon = Icons.Default.Home,
                            contentDesc = "Home",
                            size = (42f * s).coerceAtLeast(38f).dp,
                            onPress = { onActionPress(ControlActionType.KEYBOARD_KEY, KeyEvent.KEYCODE_HOME, "Home") },
                            onRelease = { onActionRelease(ControlActionType.KEYBOARD_KEY, KeyEvent.KEYCODE_HOME, "Home") }
                        )
                    }

                    Spacer(modifier = Modifier.height((2f * s).dp))

                    // --- ICONIC ROKU PURPLE DIRECTIONAL D-PAD WITH CENTER "OK" ---
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(dpadOuterSize)
                            .testTag("roku_dpad")
                    ) {
                        // Background Cross / Circular Bezel
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(CircleShape)
                                .background(
                                    Brush.radialGradient(
                                        listOf(RokuPurpleLight, RokuPurple, RokuPurpleDark)
                                    )
                                )
                                .border(2.dp, Color(0x66FFFFFF), CircleShape)
                        )

                        // Up Arrow
                        RokuDpadArm(
                            direction = Icons.Default.KeyboardArrowUp,
                            contentDesc = "D-Pad Up",
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .size(width = (56f * s).dp, height = (52f * s).dp),
                            onPress = { onActionPress(ControlActionType.KEYBOARD_KEY, KeyEvent.KEYCODE_DPAD_UP, "Up") },
                            onRelease = { onActionRelease(ControlActionType.KEYBOARD_KEY, KeyEvent.KEYCODE_DPAD_UP, "Up") }
                        )

                        // Down Arrow
                        RokuDpadArm(
                            direction = Icons.Default.KeyboardArrowDown,
                            contentDesc = "D-Pad Down",
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .size(width = (56f * s).dp, height = (52f * s).dp),
                            onPress = { onActionPress(ControlActionType.KEYBOARD_KEY, KeyEvent.KEYCODE_DPAD_DOWN, "Down") },
                            onRelease = { onActionRelease(ControlActionType.KEYBOARD_KEY, KeyEvent.KEYCODE_DPAD_DOWN, "Down") }
                        )

                        // Left Arrow
                        RokuDpadArm(
                            direction = Icons.Default.KeyboardArrowLeft,
                            contentDesc = "D-Pad Left",
                            modifier = Modifier
                                .align(Alignment.CenterStart)
                                .size(width = (52f * s).dp, height = (56f * s).dp),
                            onPress = { onActionPress(ControlActionType.KEYBOARD_KEY, KeyEvent.KEYCODE_DPAD_LEFT, "Left") },
                            onRelease = { onActionRelease(ControlActionType.KEYBOARD_KEY, KeyEvent.KEYCODE_DPAD_LEFT, "Left") }
                        )

                        // Right Arrow
                        RokuDpadArm(
                            direction = Icons.Default.KeyboardArrowRight,
                            contentDesc = "D-Pad Right",
                            modifier = Modifier
                                .align(Alignment.CenterEnd)
                                .size(width = (52f * s).dp, height = (56f * s).dp),
                            onPress = { onActionPress(ControlActionType.KEYBOARD_KEY, KeyEvent.KEYCODE_DPAD_RIGHT, "Right") },
                            onRelease = { onActionRelease(ControlActionType.KEYBOARD_KEY, KeyEvent.KEYCODE_DPAD_RIGHT, "Right") }
                        )

                        // Center OK Button
                        RokuDpadCenterButton(
                            size = dpadCenterSize,
                            onPress = { onActionPress(ControlActionType.KEYBOARD_KEY, KeyEvent.KEYCODE_DPAD_CENTER, "OK") },
                            onRelease = { onActionRelease(ControlActionType.KEYBOARD_KEY, KeyEvent.KEYCODE_DPAD_CENTER, "OK") }
                        )
                    }

                    Spacer(modifier = Modifier.height((4f * s).dp))

                    // --- FRONT FACE VOLUME & CHANNEL CONTROLS (Requested: Bigger & on Front!) ---
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = Color(0xFF1E2129),
                        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF323644)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("roku_front_vol_ch_cluster")
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            // Volume Row
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                RokuPillButton(
                                    label = "VOL −",
                                    icon = Icons.Default.VolumeDown,
                                    height = (40f * s).coerceAtLeast(36f).dp,
                                    modifier = Modifier.weight(1f),
                                    onPress = { onActionPress(ControlActionType.KEYBOARD_KEY, KeyEvent.KEYCODE_VOLUME_DOWN, "Vol -") },
                                    onRelease = { onActionRelease(ControlActionType.KEYBOARD_KEY, KeyEvent.KEYCODE_VOLUME_DOWN, "Vol -") }
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                RokuCircularButton(
                                    icon = Icons.Default.VolumeMute,
                                    contentDesc = "Mute",
                                    size = (38f * s).coerceAtLeast(34f).dp,
                                    tint = Color(0xFFFFB74D),
                                    onPress = { onActionPress(ControlActionType.KEYBOARD_KEY, KeyEvent.KEYCODE_VOLUME_MUTE, "Mute") },
                                    onRelease = { onActionRelease(ControlActionType.KEYBOARD_KEY, KeyEvent.KEYCODE_VOLUME_MUTE, "Mute") }
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                RokuPillButton(
                                    label = "VOL +",
                                    icon = Icons.Default.VolumeUp,
                                    height = (40f * s).coerceAtLeast(36f).dp,
                                    modifier = Modifier.weight(1f),
                                    onPress = { onActionPress(ControlActionType.KEYBOARD_KEY, KeyEvent.KEYCODE_VOLUME_UP, "Vol +") },
                                    onRelease = { onActionRelease(ControlActionType.KEYBOARD_KEY, KeyEvent.KEYCODE_VOLUME_UP, "Vol +") }
                                )
                            }

                            // Channel Row (CH Down & CH Up buttons - explicitly requested!)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                RokuPillButton(
                                    label = "CH ▼",
                                    height = (38f * s).coerceAtLeast(34f).dp,
                                    modifier = Modifier.weight(1f),
                                    onPress = { onActionPress(ControlActionType.KEYBOARD_KEY, KeyEvent.KEYCODE_CHANNEL_DOWN, "CH -") },
                                    onRelease = { onActionRelease(ControlActionType.KEYBOARD_KEY, KeyEvent.KEYCODE_CHANNEL_DOWN, "CH -") }
                                )
                                RokuPillButton(
                                    label = "CH ▲",
                                    height = (38f * s).coerceAtLeast(34f).dp,
                                    modifier = Modifier.weight(1f),
                                    onPress = { onActionPress(ControlActionType.KEYBOARD_KEY, KeyEvent.KEYCODE_CHANNEL_UP, "CH +") },
                                    onRelease = { onActionRelease(ControlActionType.KEYBOARD_KEY, KeyEvent.KEYCODE_CHANNEL_UP, "CH +") }
                                )
                            }
                        }
                    }

                    // --- NAVIGATION & UTILITY ROW: Replay (left), Voice / Mic (center), Options (*) (right) ---
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RokuCircularButton(
                            icon = Icons.Default.Replay,
                            contentDesc = "Instant Replay",
                            size = (40f * s).coerceAtLeast(36f).dp,
                            onPress = { onActionPress(ControlActionType.KEYBOARD_KEY, KeyEvent.KEYCODE_MEDIA_PREVIOUS, "Replay") },
                            onRelease = { onActionRelease(ControlActionType.KEYBOARD_KEY, KeyEvent.KEYCODE_MEDIA_PREVIOUS, "Replay") }
                        )

                        // Voice / Search button with microphone
                        RokuCircularButton(
                            icon = Icons.Default.Mic,
                            contentDesc = "Voice Search",
                            size = (44f * s).coerceAtLeast(40f).dp,
                            tint = RokuPurpleLight,
                            bgBrush = Brush.radialGradient(listOf(Color(0x33AB47BC), ButtonDarkBg)),
                            onPress = { onActionPress(ControlActionType.KEYBOARD_KEY, KeyEvent.KEYCODE_VOICE_ASSIST, "Voice") },
                            onRelease = { onActionRelease(ControlActionType.KEYBOARD_KEY, KeyEvent.KEYCODE_VOICE_ASSIST, "Voice") }
                        )

                        // Star / Options button (*)
                        RokuCircularButton(
                            icon = Icons.Default.Star,
                            contentDesc = "Options Menu",
                            size = (40f * s).coerceAtLeast(36f).dp,
                            onPress = { onActionPress(ControlActionType.KEYBOARD_KEY, KeyEvent.KEYCODE_MENU, "Options (*)") },
                            onRelease = { onActionRelease(ControlActionType.KEYBOARD_KEY, KeyEvent.KEYCODE_MENU, "Options (*)") }
                        )
                    }

                    // --- TRANSPORT / MEDIA ROW: Rewind, Play/Pause, Fast Forward ---
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RokuCircularButton(
                            icon = Icons.Default.FastRewind,
                            contentDesc = "Rewind",
                            size = (40f * s).coerceAtLeast(36f).dp,
                            onPress = { onActionPress(ControlActionType.KEYBOARD_KEY, KeyEvent.KEYCODE_MEDIA_REWIND, "Rewind") },
                            onRelease = { onActionRelease(ControlActionType.KEYBOARD_KEY, KeyEvent.KEYCODE_MEDIA_REWIND, "Rewind") }
                        )
                        RokuCircularButton(
                            icon = Icons.Default.PlayArrow,
                            contentDesc = "Play / Pause",
                            size = (46f * s).coerceAtLeast(42f).dp,
                            tint = Color.White,
                            bgBrush = Brush.radialGradient(listOf(Color(0xFF3F4654), ButtonDarkBg)),
                            onPress = { onActionPress(ControlActionType.KEYBOARD_KEY, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, "Play/Pause") },
                            onRelease = { onActionRelease(ControlActionType.KEYBOARD_KEY, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, "Play/Pause") }
                        )
                        RokuCircularButton(
                            icon = Icons.Default.FastForward,
                            contentDesc = "Fast Forward",
                            size = (40f * s).coerceAtLeast(36f).dp,
                            onPress = { onActionPress(ControlActionType.KEYBOARD_KEY, KeyEvent.KEYCODE_MEDIA_FAST_FORWARD, "Fast Forward") },
                            onRelease = { onActionRelease(ControlActionType.KEYBOARD_KEY, KeyEvent.KEYCODE_MEDIA_FAST_FORWARD, "Fast Forward") }
                        )
                    }

                    // --- APP SHORTCUT BUTTONS (Netflix, Disney+, Apple TV, Live TV) ---
                    Column(
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            RokuAppButton(
                                label = "NETFLIX",
                                labelColor = Color(0xFFE50914),
                                modifier = Modifier.weight(1f),
                                height = (36f * s).coerceAtLeast(32f).dp,
                                onPress = { onActionPress(ControlActionType.KEYBOARD_KEY, KeyEvent.KEYCODE_BUTTON_1, "Netflix") },
                                onRelease = { onActionRelease(ControlActionType.KEYBOARD_KEY, KeyEvent.KEYCODE_BUTTON_1, "Netflix") }
                            )
                            RokuAppButton(
                                label = "Disney+",
                                labelColor = Color(0xFF42A5F5),
                                modifier = Modifier.weight(1f),
                                height = (36f * s).coerceAtLeast(32f).dp,
                                onPress = { onActionPress(ControlActionType.KEYBOARD_KEY, KeyEvent.KEYCODE_BUTTON_2, "Disney+") },
                                onRelease = { onActionRelease(ControlActionType.KEYBOARD_KEY, KeyEvent.KEYCODE_BUTTON_2, "Disney+") }
                            )
                        }
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            RokuAppButton(
                                label = " tv",
                                labelColor = Color.White,
                                modifier = Modifier.weight(1f),
                                height = (36f * s).coerceAtLeast(32f).dp,
                                onPress = { onActionPress(ControlActionType.KEYBOARD_KEY, KeyEvent.KEYCODE_BUTTON_3, "Apple TV") },
                                onRelease = { onActionRelease(ControlActionType.KEYBOARD_KEY, KeyEvent.KEYCODE_BUTTON_3, "Apple TV") }
                            )
                            RokuAppButton(
                                label = "Live TV",
                                icon = Icons.Default.Tv,
                                labelColor = RokuTextGold,
                                modifier = Modifier.weight(1f),
                                height = (36f * s).coerceAtLeast(32f).dp,
                                onPress = { onActionPress(ControlActionType.KEYBOARD_KEY, KeyEvent.KEYCODE_TV, "Live TV") },
                                onRelease = { onActionRelease(ControlActionType.KEYBOARD_KEY, KeyEvent.KEYCODE_TV, "Live TV") }
                            )
                        }
                    }
                }
            }

            // Purple Roku cloth tag sticking out at the bottom!
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .offset(y = (-4).dp)
                    .width((78f * s).dp)
                    .height((24f * s).dp)
                    .clip(RoundedCornerShape(bottomStart = 8.dp, bottomEnd = 8.dp))
                    .background(RokuPurple)
                    .border(1.dp, Color(0x66FFFFFF), RoundedCornerShape(bottomStart = 8.dp, bottomEnd = 8.dp))
                    .testTag("roku_cloth_tag")
            ) {
                Text(
                    text = "Roku",
                    color = Color.White,
                    fontSize = (12f * s).coerceIn(10f, 15f).sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.SansSerif
                )
            }
        }
    }
}

@Composable
private fun RokuCircularButton(
    icon: ImageVector,
    contentDesc: String,
    size: Dp,
    tint: Color = Color(0xFFE0E3EB),
    bgBrush: Brush? = null,
    onPress: () -> Unit,
    onRelease: () -> Unit = {}
) {
    var isPressed by remember { mutableStateOf(false) }

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(size)
            .shadow(if (isPressed) 1.dp else 3.dp, CircleShape)
            .clip(CircleShape)
            .background(
                bgBrush ?: Brush.radialGradient(
                    if (isPressed) listOf(ButtonPressedBg, ButtonDarkBg)
                    else listOf(ButtonDarkBg, Color(0xFF1B1D24))
                )
            )
            .border(1.2.dp, if (isPressed) Color.White.copy(alpha = 0.6f) else ButtonDarkBorder, CircleShape)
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
            tint = tint,
            modifier = Modifier.size((size.value * 0.52f).dp)
        )
    }
}

@Composable
private fun RokuDpadArm(
    direction: ImageVector,
    contentDesc: String,
    modifier: Modifier = Modifier,
    onPress: () -> Unit,
    onRelease: () -> Unit
) {
    var isPressed by remember { mutableStateOf(false) }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .background(if (isPressed) Color(0x55FFFFFF) else Color.Transparent)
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
            imageVector = direction,
            contentDescription = null,
            tint = if (isPressed) Color.White else Color(0xFFE1BEE7),
            modifier = Modifier.size(28.dp)
        )
    }
}

@Composable
private fun RokuDpadCenterButton(
    size: Dp,
    onPress: () -> Unit,
    onRelease: () -> Unit
) {
    var isPressed by remember { mutableStateOf(false) }

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(size)
            .shadow(if (isPressed) 1.dp else 4.dp, CircleShape)
            .clip(CircleShape)
            .background(
                Brush.radialGradient(
                    if (isPressed) listOf(RokuPurpleLight, RokuPurple)
                    else listOf(RokuPurple, RokuPurpleDark)
                )
            )
            .border(1.5.dp, Color(0x99FFFFFF), CircleShape)
            .semantics { contentDescription = "OK Button" }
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
        Text(
            text = "OK",
            color = Color.White,
            fontWeight = FontWeight.Bold,
            fontSize = (size.value * 0.32f).sp,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun RokuPillButton(
    label: String,
    icon: ImageVector? = null,
    height: Dp,
    modifier: Modifier = Modifier,
    onPress: () -> Unit,
    onRelease: () -> Unit
) {
    var isPressed by remember { mutableStateOf(false) }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (isPressed) ButtonPressedBg else ButtonDarkBg,
        border = androidx.compose.foundation.BorderStroke(1.dp, if (isPressed) Color.White.copy(alpha = 0.7f) else ButtonDarkBorder),
        shadowElevation = if (isPressed) 1.dp else 3.dp,
        modifier = modifier
            .height(height)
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
            icon?.let {
                Icon(
                    imageVector = it,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size((height.value * 0.42f).dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
            }
            Text(
                text = label,
                color = Color.White,
                fontSize = (height.value * 0.35f).sp,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
private fun RokuAppButton(
    label: String,
    icon: ImageVector? = null,
    labelColor: Color = Color.White,
    height: Dp,
    modifier: Modifier = Modifier,
    onPress: () -> Unit,
    onRelease: () -> Unit
) {
    var isPressed by remember { mutableStateOf(false) }

    Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (isPressed) Color(0xFF333845) else Color(0xFF1E212A),
        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF363B4B)),
        shadowElevation = 2.dp,
        modifier = modifier
            .height(height)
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
            icon?.let {
                Icon(
                    imageVector = it,
                    contentDescription = null,
                    tint = labelColor,
                    modifier = Modifier.size((height.value * 0.45f).dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
            }
            Text(
                text = label,
                color = labelColor,
                fontSize = (height.value * 0.36f).sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.SansSerif
            )
        }
    }
}
