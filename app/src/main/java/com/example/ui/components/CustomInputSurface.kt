package com.example.ui.components

import android.view.KeyEvent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.ButtonId
import com.example.model.ButtonSpec
import com.example.model.ControlActionType
import com.example.model.ControlShape
import com.example.model.ControllerUiStyle
import com.example.model.CustomControlItem
import com.example.model.DirectionalStyle
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sign
import kotlin.math.sin

private val PcOutline = Color(0xFFD0D4DC)
private val PcFill = Color(0x48101116)
private val PcPressedFill = Color(0x66FFFFFF)
private val EditHighlight = Color(0xFFFFB74D)

internal val HexagonShape: Shape = GenericShape { size, _ ->
    val cx = size.width / 2f
    val cy = size.height / 2f
    val r = min(cx, cy)
    for (i in 0 until 6) {
        val angle = Math.toRadians((60 * i - 30).toDouble())
        val x = cx + r * cos(angle).toFloat()
        val y = cy + r * sin(angle).toFloat()
        if (i == 0) moveTo(x, y) else lineTo(x, y)
    }
    close()
}

internal fun ControlShape.toComposeShape(): Shape = when (this) {
    ControlShape.CIRCLE -> CircleShape
    ControlShape.PILL -> RoundedCornerShape(50)
    ControlShape.ROUNDED_RECT -> RoundedCornerShape(10.dp)
    ControlShape.SQUARE -> RoundedCornerShape(4.dp)
    ControlShape.HEXAGON -> HexagonShape
    ControlShape.WING_LT -> GamehubWingLtShape
    ControlShape.WING_LB -> GamehubWingLbShape
    ControlShape.WING_RT -> GamehubWingRtShape
    ControlShape.WING_RB -> GamehubWingRbShape
    ControlShape.DPAD_TILE -> GamehubDpadTileUpShape
}

/**
 * Interactive PC Mode & Keyboard/Mouse canvas:
 *  - Any empty (non-button) area acts as a live touchpad mouse (drag = move cursor,
 *    1-finger tap = LMB, 2-finger tap = RMB).
 *  - Supports PC Mode default layout (matching user's screenshot) and blank KB/Mouse start.
 *  - Supports dragging & editing every control's shape, size, label, key, and directional style.
 */
@Composable
fun CustomInputSurface(
    items: List<CustomControlItem>,
    opacity: Float = 0.9f,
    scale: Float = 1.0f,
    mouseSensitivity: Float = 1.4f,
    backgroundColor: Color = Color.Black,
    controlsVisible: Boolean = true,
    editMode: Boolean = false,
    fullScreenMouseOnly: Boolean = false,
    showEmptyMouseHint: Boolean = false,
    uiStyle: ControllerUiStyle = ControllerUiStyle.GEFORCE_NOW,
    onToggleControlsVisibility: (() -> Unit)? = null,
    onHomeLongPress: (() -> Unit)? = null,
    onHomeDoubleTap: (() -> Unit)? = null,
    onHomeTripleTap: (() -> Unit)? = null,
    onActionPress: (ControlActionType, Int, String) -> Unit,
    onActionRelease: (ControlActionType, Int, String) -> Unit,
    onMouseMove: (dx: Float, dy: Float, maxW: Float, maxH: Float) -> Unit,
    onMouseClick: (button: Int, pressed: Boolean) -> Unit,
    onMouseScroll: ((Float) -> Unit)? = null,
    onUpdateItem: (CustomControlItem) -> Unit,
    onEditItem: (CustomControlItem) -> Unit,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val densityVal = density.density.coerceAtLeast(1f)
    var cursorPos by remember { mutableStateOf<Offset?>(null) }
    var activeFingerPos by remember { mutableStateOf<Offset?>(null) }
    var lastSingleTapUpMs by remember { mutableStateOf(0L) }
    var isMouseDragging by remember { mutableStateOf(false) }

    val latestSens by rememberUpdatedState(mouseSensitivity)
    val latestOnMouseMove by rememberUpdatedState(onMouseMove)
    val latestOnMouseClick by rememberUpdatedState(onMouseClick)
    val latestOnMouseScroll by rememberUpdatedState(onMouseScroll)

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(if (controlsVisible) backgroundColor else Color.Transparent)
    ) {
        val boxWidthPx = with(density) { maxWidth.toPx() }.coerceAtLeast(100f)
        val boxHeightPx = with(density) { maxHeight.toPx() }.coerceAtLeast(100f)
        val rawUnit = min(maxWidth.value / 890f, maxHeight.value / 410f)
        val u = (rawUnit * scale).coerceIn(0.65f, 1.5f)
        val homeSize = (46f * u).coerceAtLeast(48f).dp

        // Initialize virtual trackpad cursor to screen center once (never teleports on touch-down!)
        if (cursorPos == null) {
            cursorPos = Offset(boxWidthPx / 2f, boxHeightPx / 2f)
        }

        // === TRUE LAPTOP TRACKPAD (BOTH PC MODE & KEYBOARD/MOUSE MODE) ===
        //  - Swipe anywhere on empty space (or 100% of screen when Mouse-Only is toggled ON)
        //    to move cursor purely RELATIVELY (lift & swipe again without cursor jumping!).
        //  - 1-finger tap = Left Click (LMB)
        //  - 2-finger tap = Right Click (RMB)
        //  - 2-finger vertical drag = Mouse Wheel Scroll
        //  - Double-tap & drag = Hold Left Click + Drag
        if (controlsVisible && !editMode) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(boxWidthPx, boxHeightPx, fullScreenMouseOnly) {
                        awaitEachGesture {
                            val firstDown = awaitFirstDown(requireUnconsumed = false)
                            // Ignore real/virtual mouse events to prevent infinite self-click loops!
                            if (firstDown.isConsumed || firstDown.type == PointerType.Mouse) {
                                return@awaitEachGesture
                            }

                            val primaryId = firstDown.id
                            var lastPrimaryPos = firstDown.position
                            var lastMultiCenterY: Float? = null
                            var totalMovePx = 0f
                            var scrollAccumPx = 0f
                            var maxPointersSeen = 1
                            var didScroll = false
                            var holdingLeftDrag = false
                            val downTimeMs = System.currentTimeMillis()
                            val armedDoubleTapDrag = (downTimeMs - lastSingleTapUpMs) in 35L..260L
                            var prevCursor = cursorPos ?: Offset(boxWidthPx / 2f, boxHeightPx / 2f)
                            activeFingerPos = firstDown.position

                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Main)
                                val touchChanges = event.changes.filter { it.type != PointerType.Mouse }
                                val pressed = touchChanges.filter { it.pressed }
                                if (pressed.isEmpty()) break

                                if (pressed.size > maxPointersSeen) {
                                    maxPointersSeen = pressed.size
                                }

                                if (pressed.size >= 2) {
                                    // Two-finger vertical scroll mode (average Y delta of both fingers)
                                    val centerY = (pressed[0].position.y + pressed[1].position.y) * 0.5f
                                    val prevY = lastMultiCenterY
                                    if (prevY != null) {
                                        val dy = centerY - prevY
                                        totalMovePx += abs(dy)
                                        scrollAccumPx += dy
                                        val scrollThreshold = 24f * densityVal
                                        if (abs(scrollAccumPx) >= scrollThreshold && latestOnMouseScroll != null) {
                                            didScroll = true
                                            // Natural trackpad scroll: drag up -> scroll down, drag down -> scroll up
                                            latestOnMouseScroll?.invoke(if (scrollAccumPx > 0f) 1f else -1f)
                                            scrollAccumPx = 0f
                                        }
                                    }
                                    lastMultiCenterY = centerY
                                    activeFingerPos = Offset(
                                        (pressed[0].position.x + pressed[1].position.x) * 0.5f,
                                        centerY
                                    )
                                    pressed.forEach { it.consume() }
                                } else {
                                    // Single-finger relative laptop trackpad movement
                                    lastMultiCenterY = null
                                    val active = pressed.first()
                                    val rawDelta = if (active.id == primaryId) {
                                        active.position - lastPrimaryPos
                                    } else {
                                        active.positionChange()
                                    }
                                    lastPrimaryPos = active.position
                                    activeFingerPos = active.position

                                    // Skip movement right after a 2-finger gesture lifts one finger
                                    if (maxPointersSeen >= 2) {
                                        active.consume()
                                        continue
                                    }

                                    val stepDist = hypot(rawDelta.x, rawDelta.y)
                                    if (stepDist > 0.25f) {
                                        totalMovePx += stepDist

                                        // Activate drag-lock only once the finger actually moves after double-tap
                                        if (armedDoubleTapDrag && !holdingLeftDrag && totalMovePx > 6f * densityVal) {
                                            holdingLeftDrag = true
                                            isMouseDragging = true
                                            latestOnMouseClick(1, true)
                                        }

                                        // DPI-normalized trackpad acceleration:
                                        // slow move = pinpoint precision; fast flick = brisk full-screen glide
                                        val dpDist = stepDist / densityVal
                                        val accel = (0.72f + (dpDist * 0.055f)).coerceIn(0.72f, 2.35f)
                                        val gain = (latestSens * accel) / (densityVal * 0.58f)
                                        val dx = (rawDelta.x * gain).coerceIn(-180f, 180f)
                                        val dy = (rawDelta.y * gain).coerceIn(-180f, 180f)

                                        prevCursor = Offset(
                                            x = (prevCursor.x + dx).coerceIn(0f, boxWidthPx),
                                            y = (prevCursor.y + dy).coerceIn(0f, boxHeightPx)
                                        )
                                        cursorPos = prevCursor
                                        latestOnMouseMove(dx, dy, boxWidthPx, boxHeightPx)
                                        active.consume()
                                    }
                                }
                            }

                            activeFingerPos = null
                            val tapLimitPx = 12f * densityVal

                            if (holdingLeftDrag) {
                                latestOnMouseClick(1, false)
                                isMouseDragging = false
                                lastSingleTapUpMs = 0L
                            } else if (!didScroll && totalMovePx < tapLimitPx) {
                                val btn = if (maxPointersSeen >= 2) 2 else 1
                                latestOnMouseClick(btn, true)
                                latestOnMouseClick(btn, false)
                                if (btn == 1) {
                                    lastSingleTapUpMs = System.currentTimeMillis()
                                } else {
                                    lastSingleTapUpMs = 0L
                                }
                            }
                        }
                    }
            )
        }

        // Subtle empty-state or full-screen mouse-only guide
        if (controlsVisible && !editMode && ((showEmptyMouseHint && items.isEmpty()) || fullScreenMouseOnly)) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(24.dp)
            ) {
                Text(
                    text = if (fullScreenMouseOnly) {
                        "Full-Screen Trackpad Active\nSwipe = Move Cursor • Tap = Left Click • 2-Finger Tap = Right Click\n2-Finger Drag = Scroll • Double-Tap & Drag = Hold Click\nTap the Mouse icon at top to show buttons again"
                    } else {
                        "Trackpad Active Across Empty Space\nSwipe = Move Cursor • Tap = Left Click • 2-Finger Tap = Right Click\nTap the Keyboard icon at top to add buttons, WASD, or sticks"
                    },
                    color = Color.White.copy(alpha = 0.55f),
                    fontSize = 13.sp,
                    textAlign = TextAlign.Center
                )
            }
        }

        // Subtle trackpad crosshair cursor (moves strictly relatively!) + soft active-finger ring
        if (controlsVisible && !editMode) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                activeFingerPos?.let { finger ->
                    drawCircle(
                        color = Color.White.copy(alpha = 0.14f),
                        radius = 22.dp.toPx(),
                        center = finger
                    )
                    drawCircle(
                        color = Color.White.copy(alpha = 0.35f),
                        radius = 22.dp.toPx(),
                        center = finger,
                        style = Stroke(width = 1.dp.toPx())
                    )
                }
                cursorPos?.let { pos ->
                    val ringColor = if (isMouseDragging) Color(0xFF00E676) else Color(0xCCFF9800)
                    drawCircle(
                        color = ringColor,
                        radius = if (isMouseDragging) 8.dp.toPx() else 6.dp.toPx(),
                        center = pos,
                        style = Stroke(width = 1.5.dp.toPx())
                    )
                    drawCircle(color = Color.White.copy(alpha = 0.9f), radius = 2.dp.toPx(), center = pos)
                }
            }
        }

        // === TOP CENTER: Middle Controller Icon (hides ALL overlays except itself!) ===
        if (onToggleControlsVisibility != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = (22f * u).dp)
            ) {
                HomeGamepadButton(
                    spec = ButtonSpec(ButtonId.BTN_HOME, "Home", KeyEvent.KEYCODE_BUTTON_MODE),
                    size = homeSize,
                    isOverlayHidden = !controlsVisible,
                    isEditingLayout = editMode,
                    onPress = onToggleControlsVisibility,
                    onLongPress = onHomeLongPress,
                    onDoubleTap = onHomeDoubleTap,
                    onTripleTap = onHomeTripleTap
                )
            }
        }

        if (!controlsVisible || fullScreenMouseOnly) {
            return@BoxWithConstraints
        }

        // === RENDER ALL CUSTOMIZABLE CONTROLS ===
        Box(
            modifier = Modifier
                .fillMaxSize()
                .alpha(opacity.coerceIn(0.2f, 1f))
        ) {
            items.forEach { item ->
                val scaledDp = (item.sizeDp * u).dp
                val widthDp = if (item.actionType == ControlActionType.WASD_GROUP ||
                    item.actionType == ControlActionType.ARROW_GROUP ||
                    item.actionType == ControlActionType.LOOK_STICK
                ) {
                    scaledDp
                } else {
                    (item.sizeDp * item.widthRatio * u).dp
                }

                val centerXPx = item.xFrac * boxWidthPx
                val centerYPx = item.yFrac * boxHeightPx
                val widthPx = with(density) { widthDp.toPx() }
                val heightPx = with(density) { scaledDp.toPx() }

                val offsetX = with(density) { (centerXPx - widthPx / 2f).roundToInt().toDp() }
                val offsetY = with(density) { (centerYPx - heightPx / 2f).roundToInt().toDp() }

                val latestItem by androidx.compose.runtime.rememberUpdatedState(item)
                val latestOnUpdateItem by androidx.compose.runtime.rememberUpdatedState(onUpdateItem)
                val latestOnEditItem by androidx.compose.runtime.rememberUpdatedState(onEditItem)

                var itemCoords by remember(item.id) { mutableStateOf<LayoutCoordinates?>(null) }
                val editModifier = if (editMode) {
                    Modifier
                        .border(1.5.dp, EditHighlight, RoundedCornerShape(12.dp))
                        .onGloballyPositioned { itemCoords = it }
                        .pointerInput(item.id, boxWidthPx, boxHeightPx) {
                            val tapSlopPx = 8f * densityVal
                            awaitEachGesture {
                                val down = awaitFirstDown()
                                down.consume()
                                var totalMoved = 0f
                                var curX = latestItem.xFrac
                                var curY = latestItem.yFrac
                                var lastWindowPos = itemCoords?.localToWindow(down.position) ?: down.position
                                while (true) {
                                    val event = awaitPointerEvent(PointerEventPass.Main)
                                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                    if (!change.pressed) break
                                    val curWindowPos = itemCoords?.localToWindow(change.position) ?: change.position
                                    val d = curWindowPos - lastWindowPos
                                    lastWindowPos = curWindowPos
                                    if (d != Offset.Zero) {
                                        totalMoved += hypot(d.x, d.y)
                                        curX = (curX + d.x / boxWidthPx).coerceIn(0.03f, 0.97f)
                                        curY = (curY + d.y / boxHeightPx).coerceIn(0.05f, 0.95f)
                                        latestOnUpdateItem(latestItem.copy(xFrac = curX, yFrac = curY))
                                        change.consume()
                                    }
                                }
                                if (totalMoved < tapSlopPx) {
                                    latestOnEditItem(latestItem)
                                }
                            }
                        }
                } else {
                    Modifier
                }

                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .offset(x = offsetX, y = offsetY)
                        .size(width = widthDp, height = scaledDp)
                        .then(editModifier)
                ) {
                    when (item.actionType) {
                        ControlActionType.WASD_GROUP -> DirectionalControlWidget(
                            style = item.directionalStyle,
                            size = scaledDp,
                            isWasd = true,
                            editMode = editMode,
                            onActionPress = onActionPress,
                            onActionRelease = onActionRelease
                        )
                        ControlActionType.ARROW_GROUP -> DirectionalControlWidget(
                            style = item.directionalStyle,
                            size = scaledDp,
                            isWasd = false,
                            editMode = editMode,
                            onActionPress = onActionPress,
                            onActionRelease = onActionRelease
                        )
                        ControlActionType.LOOK_STICK -> MouseLookStickWidget(
                            size = scaledDp,
                            sensitivity = mouseSensitivity,
                            editMode = editMode,
                            onMove = { dx, dy -> onMouseMove(dx, dy, boxWidthPx, boxHeightPx) }
                        )
                        else -> CustomKeyButton(
                            item = item,
                            width = widthDp,
                            height = scaledDp,
                            fontSize = (11.5f * u).coerceIn(9f, 15f).sp,
                            editMode = editMode,
                            uiStyle = uiStyle,
                            onPress = { onActionPress(item.actionType, item.keyCode, item.label) },
                            onRelease = { onActionRelease(item.actionType, item.keyCode, item.label) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CustomKeyButton(
    item: CustomControlItem,
    width: Dp,
    height: Dp,
    fontSize: androidx.compose.ui.unit.TextUnit,
    editMode: Boolean,
    uiStyle: ControllerUiStyle = ControllerUiStyle.GEFORCE_NOW,
    onPress: () -> Unit,
    onRelease: () -> Unit
) {
    var pressed by remember { mutableStateOf(false) }
    val shape = item.shape.toComposeShape()
    val density = LocalDensity.current
    val wPx = with(density) { width.toPx() }.coerceAtLeast(1f)
    val hPx = with(density) { height.toPx() }.coerceAtLeast(1f)
    val isGamehub = uiStyle == ControllerUiStyle.GAMEHUB_EMULATOR

    val touchModifier = if (editMode) {
        Modifier
    } else {
        Modifier.pointerInput(item.id, item.keyCode, item.actionType) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                if (down.type == PointerType.Mouse) return@awaitEachGesture
                down.consume()
                pressed = true
                onPress()
                waitForUpOrCancellation()
                pressed = false
                onRelease()
            }
        }
    }

    val bgModifier = if (isGamehub) {
        val brush = if (item.shape == ControlShape.CIRCLE) {
            gamehubRadialGlassBrush(pressed, maxOf(wPx, hPx) * 0.56f)
        } else {
            gamehubGlassBrush(pressed, wPx, hPx)
        }
        Modifier.background(brush)
    } else {
        Modifier.background(if (pressed) PcPressedFill else PcFill)
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(width = width, height = height)
            .clip(shape)
            .then(bgModifier)
            .border(
                width = if (pressed) 2.dp else if (isGamehub) 1.15.dp else 1.25.dp,
                color = if (pressed) Color.White else if (isGamehub) Color(0x66DCDFE6) else PcOutline.copy(alpha = 0.85f),
                shape = shape
            )
            .testTag("custom_btn_${item.id}")
            .then(touchModifier)
    ) {
        Text(
            text = item.label,
            color = if (item.actionType == ControlActionType.NONE) Color.White.copy(alpha = 0.65f) else Color.White,
            fontSize = fontSize,
            fontWeight = if (isGamehub) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1
        )
    }
}

@Composable
private fun DirectionalControlWidget(
    style: DirectionalStyle,
    size: Dp,
    isWasd: Boolean,
    editMode: Boolean,
    onActionPress: (ControlActionType, Int, String) -> Unit,
    onActionRelease: (ControlActionType, Int, String) -> Unit
) {
    val upKey = if (isWasd) KeyEvent.KEYCODE_W else KeyEvent.KEYCODE_DPAD_UP
    val downKey = if (isWasd) KeyEvent.KEYCODE_S else KeyEvent.KEYCODE_DPAD_DOWN
    val leftKey = if (isWasd) KeyEvent.KEYCODE_A else KeyEvent.KEYCODE_DPAD_LEFT
    val rightKey = if (isWasd) KeyEvent.KEYCODE_D else KeyEvent.KEYCODE_DPAD_RIGHT
    val labels = if (isWasd) listOf("W", "S", "A", "D") else listOf("↑", "↓", "←", "→")

    when (style) {
        DirectionalStyle.DPAD_CROSS -> ConnectedCrossDpad(
            size = size,
            editMode = editMode,
            onDirChange = { dir, pressed ->
                val (key, lbl) = when (dir) {
                    0 -> upKey to labels[0]
                    1 -> downKey to labels[1]
                    2 -> leftKey to labels[2]
                    else -> rightKey to labels[3]
                }
                if (pressed) onActionPress(ControlActionType.KEYBOARD_KEY, key, lbl)
                else onActionRelease(ControlActionType.KEYBOARD_KEY, key, lbl)
            }
        )
        DirectionalStyle.STICK -> {
            var knob by remember { mutableStateOf(Offset.Zero) }
            var activeDirs by remember { mutableStateOf(setOf<Int>()) }
            val density = LocalDensity.current
            val outerPx = with(density) { size.toPx() }
            val maxTravel = outerPx * 0.28f

            val stickModifier = if (editMode) Modifier else Modifier.pointerInput(outerPx, isWasd) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    if (down.type == PointerType.Mouse) return@awaitEachGesture
                    down.consume()
                    val center = Offset(this.size.width / 2f, this.size.height / 2f)

                    fun applyPos(pos: Offset) {
                        val raw = pos - center
                        val dist = hypot(raw.x, raw.y)
                        val clamped = if (dist > maxTravel && dist > 0f) {
                            Offset(raw.x / dist * maxTravel, raw.y / dist * maxTravel)
                        } else raw
                        knob = clamped
                        val nx = if (maxTravel > 0f) clamped.x / maxTravel else 0f
                        val ny = if (maxTravel > 0f) clamped.y / maxTravel else 0f
                        val next = mutableSetOf<Int>()
                        if (ny < -0.3f) next.add(0)
                        if (ny > 0.3f) next.add(1)
                        if (nx < -0.3f) next.add(2)
                        if (nx > 0.3f) next.add(3)
                        (next - activeDirs).forEach { dir ->
                            val (k, l) = when (dir) { 0 -> upKey to labels[0]; 1 -> downKey to labels[1]; 2 -> leftKey to labels[2]; else -> rightKey to labels[3] }
                            onActionPress(ControlActionType.KEYBOARD_KEY, k, l)
                        }
                        (activeDirs - next).forEach { dir ->
                            val (k, l) = when (dir) { 0 -> upKey to labels[0]; 1 -> downKey to labels[1]; 2 -> leftKey to labels[2]; else -> rightKey to labels[3] }
                            onActionRelease(ControlActionType.KEYBOARD_KEY, k, l)
                        }
                        activeDirs = next
                    }

                    applyPos(down.position)
                    while (true) {
                        val e = awaitPointerEvent(PointerEventPass.Main)
                        val c = e.changes.firstOrNull { it.id == down.id } ?: break
                        if (!c.pressed) break
                        applyPos(c.position)
                        c.consume()
                    }
                    activeDirs.forEach { dir ->
                        val (k, l) = when (dir) { 0 -> upKey to labels[0]; 1 -> downKey to labels[1]; 2 -> leftKey to labels[2]; else -> rightKey to labels[3] }
                        onActionRelease(ControlActionType.KEYBOARD_KEY, k, l)
                    }
                    activeDirs = emptySet()
                    knob = Offset.Zero
                }
            }

            Box(modifier = Modifier.size(size).then(stickModifier)) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val center = Offset(this.size.width / 2f, this.size.height / 2f)
                    val outerR = this.size.minDimension / 2f
                    drawCircle(PcFill, radius = outerR, center = center)
                    drawCircle(PcOutline.copy(alpha = 0.85f), radius = outerR - 1.dp.toPx(), center = center, style = Stroke(1.3.dp.toPx()))
                    drawCircle(Color(0xFFB8BDC5), radius = outerR * 0.4f, center = center + knob)
                }
                Text(
                    text = if (isWasd) "WASD" else "ARW",
                    color = Color(0xFF202226),
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.align(Alignment.Center)
                )
            }
        }
        DirectionalStyle.BUTTONS -> {
            val btnSize = size * 0.34f
            Box(modifier = Modifier.size(size)) {
                MiniKeyCircle(labels[0], btnSize, editMode,
                    { onActionPress(ControlActionType.KEYBOARD_KEY, upKey, labels[0]) },
                    { onActionRelease(ControlActionType.KEYBOARD_KEY, upKey, labels[0]) },
                    Modifier.align(Alignment.TopCenter))
                MiniKeyCircle(labels[1], btnSize, editMode,
                    { onActionPress(ControlActionType.KEYBOARD_KEY, downKey, labels[1]) },
                    { onActionRelease(ControlActionType.KEYBOARD_KEY, downKey, labels[1]) },
                    Modifier.align(Alignment.BottomCenter))
                MiniKeyCircle(labels[2], btnSize, editMode,
                    { onActionPress(ControlActionType.KEYBOARD_KEY, leftKey, labels[2]) },
                    { onActionRelease(ControlActionType.KEYBOARD_KEY, leftKey, labels[2]) },
                    Modifier.align(Alignment.CenterStart))
                MiniKeyCircle(labels[3], btnSize, editMode,
                    { onActionPress(ControlActionType.KEYBOARD_KEY, rightKey, labels[3]) },
                    { onActionRelease(ControlActionType.KEYBOARD_KEY, rightKey, labels[3]) },
                    Modifier.align(Alignment.CenterEnd))
            }
        }
    }
}

@Composable
private fun MiniKeyCircle(
    label: String,
    size: Dp,
    editMode: Boolean,
    onPress: () -> Unit,
    onRelease: () -> Unit,
    modifier: Modifier = Modifier
) {
    var pressed by remember { mutableStateOf(false) }
    val pointerMod = if (editMode) Modifier else Modifier.pointerInput(label) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            if (down.type == PointerType.Mouse) return@awaitEachGesture
            down.consume()
            pressed = true
            onPress()
            waitForUpOrCancellation()
            pressed = false
            onRelease()
        }
    }
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(if (pressed) PcPressedFill else PcFill)
            .border(1.25.dp, if (pressed) Color.White else PcOutline, CircleShape)
            .then(pointerMod)
    ) {
        Text(label, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Medium)
    }
}

/**
 * Classic connected 4-way cross D-Pad matching the user's PC Mode reference screenshot.
 */
@Composable
private fun ConnectedCrossDpad(
    size: Dp,
    editMode: Boolean,
    onDirChange: (dir: Int, pressed: Boolean) -> Unit
) {
    var activeDir by remember { mutableStateOf<Int?>(null) }
    val pointerMod = if (editMode) Modifier else Modifier.pointerInput(Unit) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            if (down.type == PointerType.Mouse) return@awaitEachGesture
            down.consume()
            fun pickDir(pos: Offset): Int {
                val dx = pos.x - this.size.width / 2f
                val dy = pos.y - this.size.height / 2f
                return if (abs(dx) > abs(dy)) {
                    if (dx < 0) 2 else 3
                } else {
                    if (dy < 0) 0 else 1
                }
            }
            var cur = pickDir(down.position)
            activeDir = cur
            onDirChange(cur, true)
            while (true) {
                val e = awaitPointerEvent(PointerEventPass.Main)
                val c = e.changes.firstOrNull { it.id == down.id } ?: break
                if (!c.pressed) break
                val next = pickDir(c.position)
                if (next != cur) {
                    onDirChange(cur, false)
                    cur = next
                    activeDir = cur
                    onDirChange(cur, true)
                }
                c.consume()
            }
            onDirChange(cur, false)
            activeDir = null
        }
    }

    Canvas(modifier = Modifier.size(size).then(pointerMod)) {
        val w = this.size.width
        val h = this.size.height
        val arm = w * 0.34f
        val left = (w - arm) / 2f
        val right = left + arm
        val top = (h - arm) / 2f
        val bottom = top + arm

        val crossPath = Path().apply {
            moveTo(left, 0f)
            lineTo(right, 0f)
            lineTo(right, top)
            lineTo(w, top)
            lineTo(w, bottom)
            lineTo(right, bottom)
            lineTo(right, h)
            lineTo(left, h)
            lineTo(left, bottom)
            lineTo(0f, bottom)
            lineTo(0f, top)
            lineTo(left, top)
            close()
        }
        drawPath(crossPath, PcFill)
        drawPath(crossPath, PcOutline.copy(alpha = 0.85f), style = Stroke(width = 1.4.dp.toPx()))

        // Subtle highlight on active arm
        activeDir?.let { dir ->
            val (tl, sz) = when (dir) {
                0 -> Offset(left, 0f) to Size(arm, top)
                1 -> Offset(left, bottom) to Size(arm, h - bottom)
                2 -> Offset(0f, top) to Size(left, arm)
                else -> Offset(right, top) to Size(w - right, arm)
            }
            drawRoundRect(
                color = Color.White.copy(alpha = 0.35f),
                topLeft = tl,
                size = sz,
                cornerRadius = CornerRadius(4.dp.toPx())
            )
        }
    }
}

@Composable
private fun MouseLookStickWidget(
    size: Dp,
    sensitivity: Float,
    editMode: Boolean,
    onMove: (dx: Float, dy: Float) -> Unit
) {
    var knob by remember { mutableStateOf(Offset.Zero) }
    val density = LocalDensity.current
    val outerPx = with(density) { size.toPx() }
    val maxTravel = outerPx * 0.28f

    val mod = if (editMode) Modifier else Modifier.pointerInput(outerPx, sensitivity) {
        detectDragGestures(
            onDragEnd = { knob = Offset.Zero },
            onDragCancel = { knob = Offset.Zero }
        ) { change, dragAmount ->
            change.consume()
            val next = knob + dragAmount
            val dist = hypot(next.x, next.y)
            knob = if (dist > maxTravel && dist > 0f) Offset(next.x / dist * maxTravel, next.y / dist * maxTravel) else next
            onMove(dragAmount.x * sensitivity, dragAmount.y * sensitivity)
        }
    }
    Box(modifier = Modifier.size(size).then(mod)) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(this.size.width / 2f, this.size.height / 2f)
            val r = this.size.minDimension / 2f
            drawCircle(PcFill, radius = r, center = center)
            drawCircle(PcOutline.copy(alpha = 0.85f), radius = r - 1.dp.toPx(), center = center, style = Stroke(1.3.dp.toPx()))
            drawCircle(Color(0xFFB8BDC5), radius = r * 0.38f, center = center + knob)
        }
        Text("LOOK", color = Color(0xFF202226), fontSize = 9.sp, fontWeight = FontWeight.Bold, modifier = Modifier.align(Alignment.Center))
    }
}
