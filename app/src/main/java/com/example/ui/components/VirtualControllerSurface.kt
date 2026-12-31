package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.ButtonId
import com.example.model.ButtonSpec
import com.example.model.ControlShape
import com.example.model.ControllerProfile
import com.example.model.ControllerUiStyle
import com.example.model.DpadMode
import com.example.model.FaceGlyph
import com.example.model.GamepadLayoutAdjustment
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.roundToInt

private val OutlineColor = Color(0xFFD0D4DC)
private val InnerRingColor = Color(0xFF4A4D55)
private val IdleFillColor = Color(0x400E0F12)
private val PressedFillColor = Color(0x66FFFFFF)
private val StickCapColor = Color(0xFFB8BDC5)
private val StickCapPressedColor = Color(0xFFE1E5EC)
private val StickDotColor = Color(0xFF4C5058)
private val GlyphColor = Color(0xFFEAECEF)
private val EditBorderColor = Color(0xFFFFB74D)

enum class ChevronDirection { UP, DOWN, LEFT, RIGHT }

/**
 * Full-screen landscape virtual controller surface matching the minimalist dark outlined
 * layout: LT/LB, RB/RT, top-center Select/Home/Start, diamond D-Pad, diamond face buttons
 * (Xbox/PlayStation/Switch), dual draggable dotted-cap joysticks, and L3/R3 buttons.
 *
 * Uses per-control gesture detectors for true multi-touch gameplay.
 */
@Composable
fun VirtualControllerSurface(
    profile: ControllerProfile,
    opacity: Float = 0.9f,
    scale: Float = 1.0f,
    backgroundColor: Color = Color.Black,
    controlsVisible: Boolean = true,
    editMode: Boolean = false,
    rightSideAsRightStick: Boolean = false,
    allowTextEditing: Boolean = true,
    uiStyle: ControllerUiStyle = ControllerUiStyle.GEFORCE_NOW,
    dpadMode: DpadMode = DpadMode.BUTTONS,
    hiddenButtonIds: Set<ButtonId> = emptySet(),
    layoutAdjustments: Map<ButtonId, GamepadLayoutAdjustment> = emptyMap(),
    onUpdateAdjustment: ((ButtonId, GamepadLayoutAdjustment) -> Unit)? = null,
    onResetButton: ((ButtonId) -> Unit)? = null,
    onResetAll: (() -> Unit)? = null,
    onQuickSave: (() -> Unit)? = null,
    onDoneEditing: (() -> Unit)? = null,
    onToggleControlsVisibility: (() -> Unit)? = null,
    onHomeLongPress: (() -> Unit)? = null,
    onHomeDoubleTap: (() -> Unit)? = null,
    onHomeTripleTap: (() -> Unit)? = null,
    onButtonPress: (ButtonSpec) -> Unit,
    onButtonRelease: (ButtonSpec) -> Unit = {},
    onStickMove: (isLeft: Boolean, x: Float, y: Float) -> Unit = { _, _, _ -> },
    onStickRelease: (isLeft: Boolean) -> Unit = {},
    modifier: Modifier = Modifier
) {
    var selectedEditId by remember(editMode, profile.type) { mutableStateOf<ButtonId?>(null) }
    var selectedEditLabel by remember(editMode, profile.type) { mutableStateOf("") }
    var selectedDefaultShape by remember(editMode, profile.type) { mutableStateOf(ControlShape.CIRCLE) }
    var showButtonEditor by remember(editMode, profile.type) { mutableStateOf(false) }
    var aimOrigin by remember { mutableStateOf<Offset?>(null) }
    var aimKnob by remember { mutableStateOf(Offset.Zero) }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(if (controlsVisible) backgroundColor else Color.Transparent)
    ) {
        val density = LocalDensity.current
        val boxWPx = with(density) { maxWidth.toPx() }.coerceAtLeast(100f)
        val boxHPx = with(density) { maxHeight.toPx() }.coerceAtLeast(100f)

        // Compute responsive base unit scaled to a ~890x410 reference landscape screen
        val rawUnit = min(maxWidth.value / 890f, maxHeight.value / 410f)
        val u = (rawUnit * scale).coerceIn(0.65f, 1.5f)

        fun adjFor(id: ButtonId): GamepadLayoutAdjustment =
            layoutAdjustments[id] ?: GamepadLayoutAdjustment()

        fun isVisible(id: ButtonId): Boolean = !hiddenButtonIds.contains(id)

        @Composable
        fun EditableGamepadControl(
            buttonId: ButtonId,
            label: String,
            adjustment: GamepadLayoutAdjustment,
            editMode: Boolean,
            isSelected: Boolean,
            boxWPx: Float,
            boxHPx: Float,
            onSelect: () -> Unit,
            onTapEdit: () -> Unit,
            onUpdate: ((ButtonId, GamepadLayoutAdjustment) -> Unit)?,
            modifier: Modifier = Modifier,
            content: @Composable () -> Unit
        ) {
            if (hiddenButtonIds.contains(buttonId)) return
            val latestAdj by rememberUpdatedState(adjustment)
            val latestOnUpdate by rememberUpdatedState(onUpdate)
            val latestOnSelect by rememberUpdatedState(onSelect)
            val latestOnTapEdit by rememberUpdatedState(onTapEdit)
            val density = LocalDensity.current
            var coords by remember { mutableStateOf<LayoutCoordinates?>(null) }

            Box(
                modifier = modifier
                    .offset {
                        IntOffset(
                            x = (adjustment.offsetXFrac * boxWPx).roundToInt(),
                            y = (adjustment.offsetYFrac * boxHPx).roundToInt()
                        )
                    }
                    .onGloballyPositioned { coords = it }
                    .then(
                        if (editMode) {
                            Modifier.border(
                                width = if (isSelected) 2.5.dp else 1.25.dp,
                                color = if (isSelected) Color(0xFF00E676) else EditBorderColor.copy(alpha = 0.85f),
                                shape = RoundedCornerShape(14.dp)
                            )
                        } else {
                            Modifier
                        }
                    )
            ) {
                content()
                if (editMode) {
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .semantics { contentDescription = "Move or tap to customize $label" }
                            .testTag("edit_${buttonId.name.lowercase()}")
                            .pointerInput(buttonId, boxWPx, boxHPx) {
                                val tapSlopPx = 8f * density.density
                                awaitEachGesture {
                                    val down = awaitFirstDown(requireUnconsumed = false)
                                    down.consume()
                                    var totalMoved = 0f
                                    var accDx = latestAdj.offsetXFrac
                                    var accDy = latestAdj.offsetYFrac
                                    var lastWindowPos = coords?.localToWindow(down.position) ?: down.position
                                    latestOnSelect()
                                    while (true) {
                                        val event = awaitPointerEvent(PointerEventPass.Main)
                                        val ch = event.changes.firstOrNull { it.id == down.id } ?: break
                                        if (!ch.pressed) {
                                            ch.consume()
                                            break
                                        }
                                        val curWindowPos = coords?.localToWindow(ch.position) ?: ch.position
                                        val delta = curWindowPos - lastWindowPos
                                        lastWindowPos = curWindowPos
                                        if (delta != Offset.Zero) {
                                            totalMoved += hypot(delta.x, delta.y)
                                            accDx = (accDx + delta.x / boxWPx).coerceIn(-0.6f, 0.6f)
                                            accDy = (accDy + delta.y / boxHPx).coerceIn(-0.6f, 0.6f)
                                            latestOnUpdate?.invoke(
                                                buttonId,
                                                latestAdj.copy(offsetXFrac = accDx, offsetYFrac = accDy)
                                            )
                                            ch.consume()
                                        }
                                    }
                                    if (totalMoved < tapSlopPx) {
                                        latestOnTapEdit()
                                    }
                                }
                            }
                    )
                }
            }
        }

        val shoulderSize = (58f * u).coerceAtLeast(48f).dp
        val dpadBtnSize = (54f * u).coerceAtLeast(48f).dp
        val faceBtnSize = (54f * u).coerceAtLeast(48f).dp
        val l3r3Size = (54f * u).coerceAtLeast(48f).dp
        val homeSize = (46f * u).coerceAtLeast(48f).dp
        val pillWidth = (62f * u).coerceAtLeast(52f).dp
        val pillHeight = (30f * u).coerceAtLeast(28f).dp
        val stickOuterSize = (138f * u).coerceIn(104f, 190f).dp

        val sideMargin = (18f * u).dp
        val topShoulderY = (54f * u).dp
        val shoulderGap = (50f * u).dp

        val dpadArmOffset = (54f * u).dp
        val dpadCenterX = sideMargin + shoulderSize / 2f + shoulderGap / 2f + dpadBtnSize / 2f
        val dpadCenterY = topShoulderY + shoulderSize + (68f * u).dp

        val faceArmOffset = (54f * u).dp
        val faceCenterX = maxWidth - dpadCenterX
        val faceCenterY = dpadCenterY

        val stickBottomMargin = (14f * u).dp
        val stickHorizontalOffset = maxOf(
            (132f * u).dp,
            maxWidth * 0.16f
        ).coerceAtMost((maxWidth - stickOuterSize * 2f) / 2f - 8.dp).coerceAtLeast(sideMargin + l3r3Size + 8.dp)

        val labelSp = (13f * u).coerceIn(10f, 17f).sp

        Box(
            modifier = Modifier
                .fillMaxSize()
                .alpha(if (controlsVisible) opacity.coerceIn(0.2f, 1f) else 1f)
        ) {
            // === RIGHT SIDE OF SCREEN AS RIGHT ANALOG STICK (optional setting) ===
            // Sits BEHIND buttons/sticks so buttons keep working normally while any drag on
            // empty space on the right half acts as a smooth floating right analog stick!
            if (controlsVisible && !editMode && rightSideAsRightStick) {
                val aimMaxRadiusPx = with(density) { (78f * u).dp.toPx() }.coerceAtLeast(50f)
                val latestOnStickMove by rememberUpdatedState(onStickMove)
                val latestOnStickRelease by rememberUpdatedState(onStickRelease)
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .fillMaxSize()
                        .padding(start = this@BoxWithConstraints.maxWidth / 2f)
                        .pointerInput(aimMaxRadiusPx) {
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false)
                                if (down.isConsumed || down.type == PointerType.Mouse) {
                                    return@awaitEachGesture
                                }
                                val pointerId = down.id
                                val origin = down.position
                                aimOrigin = origin
                                aimKnob = Offset.Zero
                                down.consume()
                                while (true) {
                                    val event = awaitPointerEvent(PointerEventPass.Main)
                                    val ch = event.changes.firstOrNull { it.id == pointerId } ?: break
                                    if (!ch.pressed) {
                                        ch.consume()
                                        break
                                    }
                                    val raw = ch.position - origin
                                    val dist = hypot(raw.x, raw.y)
                                    val clamped = if (dist > aimMaxRadiusPx && dist > 0f) {
                                        Offset(raw.x / dist * aimMaxRadiusPx, raw.y / dist * aimMaxRadiusPx)
                                    } else {
                                        raw
                                    }
                                    aimKnob = clamped
                                    val nx = (clamped.x / aimMaxRadiusPx).coerceIn(-1f, 1f)
                                    val ny = (clamped.y / aimMaxRadiusPx).coerceIn(-1f, 1f)
                                    latestOnStickMove(false, nx, ny)
                                    ch.consume()
                                }
                                aimOrigin = null
                                aimKnob = Offset.Zero
                                latestOnStickRelease(false)
                            }
                        }
                ) {
                    aimOrigin?.let { origin ->
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            drawCircle(
                                color = Color.White.copy(alpha = 0.22f),
                                radius = aimMaxRadiusPx * 0.65f,
                                center = origin,
                                style = Stroke(width = 1.5.dp.toPx())
                            )
                            drawCircle(
                                color = StickCapPressedColor.copy(alpha = 0.6f),
                                radius = 14.dp.toPx(),
                                center = origin + aimKnob
                            )
                        }
                    }
                }
            }

            val isGamehub = uiStyle == ControllerUiStyle.GAMEHUB_EMULATOR
            if (isGamehub) {
                // =========================================================================
                // === GAMEHUB EMULATOR STYLE LAYOUT (matching user's Postal 2 screenshot) ===
                // =========================================================================
                val ghMargin = (20f * u).dp
                val ghWingW = (96f * u).coerceAtLeast(66f).dp
                val ghWingH = (44f * u).coerceAtLeast(36f).dp
                val ghL3R3Size = (50f * u).coerceAtLeast(42f).dp
                val ghStickSize = (132f * u).coerceIn(92f, 182f).dp
                val ghFaceSize = (50f * u).coerceAtLeast(40f).dp
                val ghFaceArm = (46f * u).dp
                val ghDpadW = (34f * u).coerceAtLeast(24f).dp
                val ghDpadH = (42f * u).coerceAtLeast(30f).dp
                val ghDpadArm = (40f * u).dp
                val ghPillW = (66f * u).coerceAtLeast(52f).dp
                val ghPillH = (36f * u).coerceAtLeast(30f).dp
                val ghBottomStickPad = (46f * u).dp
                val ghStickCenterY = this@BoxWithConstraints.maxHeight - ghBottomStickPad - ghStickSize / 2f

                // Top-center Home icon (keeps hide/show, double-tap Xbox, triple-tap Home, hold to customize!)
                if (!hiddenButtonIds.contains(profile.home.id)) {
                    HomeGamepadButton(
                        spec = profile.home,
                        size = homeSize,
                        isOverlayHidden = !controlsVisible,
                        isEditingLayout = editMode,
                        onPress = {
                            if (editMode) {
                                onDoneEditing?.invoke()
                            } else if (onToggleControlsVisibility != null) {
                                onToggleControlsVisibility()
                            } else {
                                onButtonPress(profile.home)
                            }
                        },
                        onRelease = {
                            if (onToggleControlsVisibility == null && !editMode) {
                                onButtonRelease(profile.home)
                            }
                        },
                        onDoubleTap = onHomeDoubleTap,
                        onTripleTap = onHomeTripleTap,
                        onLongPress = onHomeLongPress,
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = (12f * u).dp)
                    )
                }

                if (controlsVisible) {
                    // --- TOP LEFT STACK: LT (Wing), LB (Wing), L3 (Circle) ---
                    val ltAdj = adjFor(profile.lt.id)
                    EditableGamepadControl(
                        buttonId = profile.lt.id,
                        label = ltAdj.customLabel ?: profile.lt.label,
                        adjustment = ltAdj,
                        editMode = editMode,
                        isSelected = selectedEditId == profile.lt.id,
                        boxWPx = boxWPx,
                        boxHPx = boxHPx,
                        onSelect = { selectedEditId = profile.lt.id; selectedEditLabel = profile.lt.label; selectedDefaultShape = ControlShape.WING_LT },
                        onTapEdit = { selectedEditId = profile.lt.id; selectedEditLabel = profile.lt.label; selectedDefaultShape = ControlShape.WING_LT; showButtonEditor = true },
                        onUpdate = onUpdateAdjustment,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .offset(x = ghMargin, y = (18f * u).dp)
                    ) {
                        GamehubFrostedButton(
                            spec = profile.lt,
                            width = ghWingW * ltAdj.sizeScale * ltAdj.widthRatio,
                            height = ghWingH * ltAdj.sizeScale,
                            defaultShape = GamehubWingLtShape,
                            shapeOverride = ltAdj.shape,
                            customLabel = ltAdj.customLabel,
                            fontSize = (15f * u).coerceIn(11f, 20f).sp,
                            onPress = { onButtonPress(profile.lt) },
                            onRelease = { onButtonRelease(profile.lt) }
                        )
                    }

                    val lbAdj = adjFor(profile.lb.id)
                    EditableGamepadControl(
                        buttonId = profile.lb.id,
                        label = lbAdj.customLabel ?: profile.lb.label,
                        adjustment = lbAdj,
                        editMode = editMode,
                        isSelected = selectedEditId == profile.lb.id,
                        boxWPx = boxWPx,
                        boxHPx = boxHPx,
                        onSelect = { selectedEditId = profile.lb.id; selectedEditLabel = profile.lb.label; selectedDefaultShape = ControlShape.WING_LB },
                        onTapEdit = { selectedEditId = profile.lb.id; selectedEditLabel = profile.lb.label; selectedDefaultShape = ControlShape.WING_LB; showButtonEditor = true },
                        onUpdate = onUpdateAdjustment,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .offset(x = ghMargin, y = (18f * u).dp + ghWingH + (18f * u).dp)
                    ) {
                        GamehubFrostedButton(
                            spec = profile.lb,
                            width = ghWingW * lbAdj.sizeScale * lbAdj.widthRatio,
                            height = ghWingH * lbAdj.sizeScale,
                            defaultShape = GamehubWingLbShape,
                            shapeOverride = lbAdj.shape,
                            customLabel = lbAdj.customLabel,
                            fontSize = (15f * u).coerceIn(11f, 20f).sp,
                            onPress = { onButtonPress(profile.lb) },
                            onRelease = { onButtonRelease(profile.lb) }
                        )
                    }

                    val l3Adj = adjFor(profile.l3.id)
                    EditableGamepadControl(
                        buttonId = profile.l3.id,
                        label = l3Adj.customLabel ?: profile.l3.label,
                        adjustment = l3Adj,
                        editMode = editMode,
                        isSelected = selectedEditId == profile.l3.id,
                        boxWPx = boxWPx,
                        boxHPx = boxHPx,
                        onSelect = { selectedEditId = profile.l3.id; selectedEditLabel = profile.l3.label; selectedDefaultShape = ControlShape.CIRCLE },
                        onTapEdit = { selectedEditId = profile.l3.id; selectedEditLabel = profile.l3.label; selectedDefaultShape = ControlShape.CIRCLE; showButtonEditor = true },
                        onUpdate = onUpdateAdjustment,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .offset(x = ghMargin, y = (18f * u).dp + (ghWingH + (18f * u).dp) * 2f)
                    ) {
                        GamehubFrostedButton(
                            spec = profile.l3,
                            width = ghL3R3Size * l3Adj.sizeScale * l3Adj.widthRatio,
                            height = ghL3R3Size * l3Adj.sizeScale,
                            defaultShape = CircleShape,
                            shapeOverride = l3Adj.shape,
                            customLabel = l3Adj.customLabel,
                            fontSize = (14f * u).coerceIn(10f, 18f).sp,
                            useRadialGlow = true,
                            onPress = { onButtonPress(profile.l3) },
                            onRelease = { onButtonRelease(profile.l3) }
                        )
                    }

                    // --- TOP RIGHT STACK: RT (Wing), RB (Wing), R3 (Circle) ---
                    val rtAdj = adjFor(profile.rt.id)
                    EditableGamepadControl(
                        buttonId = profile.rt.id,
                        label = rtAdj.customLabel ?: profile.rt.label,
                        adjustment = rtAdj,
                        editMode = editMode,
                        isSelected = selectedEditId == profile.rt.id,
                        boxWPx = boxWPx,
                        boxHPx = boxHPx,
                        onSelect = { selectedEditId = profile.rt.id; selectedEditLabel = profile.rt.label; selectedDefaultShape = ControlShape.WING_RT },
                        onTapEdit = { selectedEditId = profile.rt.id; selectedEditLabel = profile.rt.label; selectedDefaultShape = ControlShape.WING_RT; showButtonEditor = true },
                        onUpdate = onUpdateAdjustment,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .offset(x = -ghMargin, y = (18f * u).dp)
                    ) {
                        GamehubFrostedButton(
                            spec = profile.rt,
                            width = ghWingW * rtAdj.sizeScale * rtAdj.widthRatio,
                            height = ghWingH * rtAdj.sizeScale,
                            defaultShape = GamehubWingRtShape,
                            shapeOverride = rtAdj.shape,
                            customLabel = rtAdj.customLabel,
                            fontSize = (15f * u).coerceIn(11f, 20f).sp,
                            onPress = { onButtonPress(profile.rt) },
                            onRelease = { onButtonRelease(profile.rt) }
                        )
                    }

                    val rbAdj = adjFor(profile.rb.id)
                    EditableGamepadControl(
                        buttonId = profile.rb.id,
                        label = rbAdj.customLabel ?: profile.rb.label,
                        adjustment = rbAdj,
                        editMode = editMode,
                        isSelected = selectedEditId == profile.rb.id,
                        boxWPx = boxWPx,
                        boxHPx = boxHPx,
                        onSelect = { selectedEditId = profile.rb.id; selectedEditLabel = profile.rb.label; selectedDefaultShape = ControlShape.WING_RB },
                        onTapEdit = { selectedEditId = profile.rb.id; selectedEditLabel = profile.rb.label; selectedDefaultShape = ControlShape.WING_RB; showButtonEditor = true },
                        onUpdate = onUpdateAdjustment,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .offset(x = -ghMargin, y = (18f * u).dp + ghWingH + (18f * u).dp)
                    ) {
                        GamehubFrostedButton(
                            spec = profile.rb,
                            width = ghWingW * rbAdj.sizeScale * rbAdj.widthRatio,
                            height = ghWingH * rbAdj.sizeScale,
                            defaultShape = GamehubWingRbShape,
                            shapeOverride = rbAdj.shape,
                            customLabel = rbAdj.customLabel,
                            fontSize = (15f * u).coerceIn(11f, 20f).sp,
                            onPress = { onButtonPress(profile.rb) },
                            onRelease = { onButtonRelease(profile.rb) }
                        )
                    }

                    val r3Adj = adjFor(profile.r3.id)
                    EditableGamepadControl(
                        buttonId = profile.r3.id,
                        label = r3Adj.customLabel ?: profile.r3.label,
                        adjustment = r3Adj,
                        editMode = editMode,
                        isSelected = selectedEditId == profile.r3.id,
                        boxWPx = boxWPx,
                        boxHPx = boxHPx,
                        onSelect = { selectedEditId = profile.r3.id; selectedEditLabel = profile.r3.label; selectedDefaultShape = ControlShape.CIRCLE },
                        onTapEdit = { selectedEditId = profile.r3.id; selectedEditLabel = profile.r3.label; selectedDefaultShape = ControlShape.CIRCLE; showButtonEditor = true },
                        onUpdate = onUpdateAdjustment,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .offset(x = -ghMargin, y = (18f * u).dp + (ghWingH + (18f * u).dp) * 2f)
                    ) {
                        GamehubFrostedButton(
                            spec = profile.r3,
                            width = ghL3R3Size * r3Adj.sizeScale * r3Adj.widthRatio,
                            height = ghL3R3Size * r3Adj.sizeScale,
                            defaultShape = CircleShape,
                            shapeOverride = r3Adj.shape,
                            customLabel = r3Adj.customLabel,
                            fontSize = (14f * u).coerceIn(10f, 18f).sp,
                            useRadialGlow = true,
                            onPress = { onButtonPress(profile.r3) },
                            onRelease = { onButtonRelease(profile.r3) }
                        )
                    }

                    // --- BOTTOM LEFT: Smooth Left Analog Stick ---
                    val ghLeftStickAdj = adjFor(ButtonId.LEFT_STICK)
                    val ghLeftStickStart = (54f * u).dp
                    EditableGamepadControl(
                        buttonId = ButtonId.LEFT_STICK,
                        label = "Left Stick",
                        adjustment = ghLeftStickAdj,
                        editMode = editMode,
                        isSelected = selectedEditId == ButtonId.LEFT_STICK,
                        boxWPx = boxWPx,
                        boxHPx = boxHPx,
                        onSelect = { selectedEditId = ButtonId.LEFT_STICK; selectedEditLabel = "Left Stick" },
                        onTapEdit = { selectedEditId = ButtonId.LEFT_STICK; selectedEditLabel = "Left Stick"; showButtonEditor = true },
                        onUpdate = onUpdateAdjustment,
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(start = ghLeftStickStart, bottom = ghBottomStickPad)
                    ) {
                        GamehubAnalogJoystick(
                            outerSize = (ghStickSize * ghLeftStickAdj.sizeScale).coerceIn(78.dp, 230.dp),
                            contentDesc = "Left analog joystick",
                            testTagName = "left_joystick",
                            onMove = { x, y -> onStickMove(true, x, y) },
                            onRelease = { onStickRelease(true) }
                        )
                    }

                    // --- LEFT-CENTER: D-Pad (Connected Swipe Cross OR Separate Pointed Tiles) ---
                    val ghDpadCenterX = (ghLeftStickStart + ghStickSize + (86f * u).dp)
                        .coerceAtMost(this@BoxWithConstraints.maxWidth * 0.36f)
                    if (dpadMode == DpadMode.CONNECTED_SWIPE && !editMode) {
                        val anyDpadVisible = listOf(
                            ButtonId.DPAD_UP, ButtonId.DPAD_DOWN, ButtonId.DPAD_LEFT, ButtonId.DPAD_RIGHT
                        ).any { !hiddenButtonIds.contains(it) }
                        if (anyDpadVisible) {
                            val crossAdj = adjFor(ButtonId.DPAD_UP)
                            val crossSize = ((ghDpadArm.value * 2f + ghDpadH.value) * crossAdj.sizeScale).coerceAtLeast(108f).dp
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopStart)
                                    .offset(x = ghDpadCenterX - crossSize / 2f, y = ghStickCenterY - crossSize / 2f)
                                    .offset {
                                        IntOffset(
                                            x = (crossAdj.offsetXFrac * boxWPx).roundToInt(),
                                            y = (crossAdj.offsetYFrac * boxHPx).roundToInt()
                                        )
                                    }
                            ) {
                                SwipeableConnectedDpad(
                                    size = crossSize,
                                    isGamehubStyle = true,
                                    profile = profile,
                                    onButtonPress = onButtonPress,
                                    onButtonRelease = onButtonRelease
                                )
                            }
                        }
                    } else {
                        val ghDpadItems = listOf(
                            Triple(profile.dpadUp, ChevronDirection.UP, Triple(ghDpadCenterX - ghDpadW / 2f, ghStickCenterY - ghDpadArm - ghDpadH / 2f, ghDpadW to ghDpadH)),
                            Triple(profile.dpadDown, ChevronDirection.DOWN, Triple(ghDpadCenterX - ghDpadW / 2f, ghStickCenterY + ghDpadArm - ghDpadH / 2f, ghDpadW to ghDpadH)),
                            Triple(profile.dpadLeft, ChevronDirection.LEFT, Triple(ghDpadCenterX - ghDpadArm - ghDpadH / 2f, ghStickCenterY - ghDpadW / 2f, ghDpadH to ghDpadW)),
                            Triple(profile.dpadRight, ChevronDirection.RIGHT, Triple(ghDpadCenterX + ghDpadArm - ghDpadH / 2f, ghStickCenterY - ghDpadW / 2f, ghDpadH to ghDpadW))
                        )
                        ghDpadItems.forEach { (spec, dir, geom) ->
                            val (px, py, dims) = geom
                            val adj = adjFor(spec.id)
                            EditableGamepadControl(
                                buttonId = spec.id,
                                label = adj.customLabel ?: "D-Pad ${spec.label}",
                                adjustment = adj,
                                editMode = editMode,
                                isSelected = selectedEditId == spec.id,
                                boxWPx = boxWPx,
                                boxHPx = boxHPx,
                                onSelect = { selectedEditId = spec.id; selectedEditLabel = "D-Pad ${spec.label}"; selectedDefaultShape = ControlShape.DPAD_TILE },
                                onTapEdit = { selectedEditId = spec.id; selectedEditLabel = "D-Pad ${spec.label}"; selectedDefaultShape = ControlShape.DPAD_TILE; showButtonEditor = true },
                                onUpdate = onUpdateAdjustment,
                                modifier = Modifier
                                    .align(Alignment.TopStart)
                                    .offset(x = px, y = py)
                            ) {
                                GamehubDpadButton(
                                    spec = spec,
                                    direction = dir,
                                    width = dims.first * adj.sizeScale * adj.widthRatio,
                                    height = dims.second * adj.sizeScale,
                                    shapeOverride = adj.shape,
                                    customLabel = adj.customLabel,
                                    onPress = { onButtonPress(spec) },
                                    onRelease = { onButtonRelease(spec) }
                                )
                            }
                        }
                    }

                    // --- BOTTOM RIGHT-CENTER: Smooth Right Analog Stick ---
                    val ghRightStickAdj = adjFor(ButtonId.RIGHT_STICK)
                    val ghRightStickEnd = (196f * u).dp.coerceAtMost(this@BoxWithConstraints.maxWidth * 0.25f)
                    EditableGamepadControl(
                        buttonId = ButtonId.RIGHT_STICK,
                        label = "Right Stick",
                        adjustment = ghRightStickAdj,
                        editMode = editMode,
                        isSelected = selectedEditId == ButtonId.RIGHT_STICK,
                        boxWPx = boxWPx,
                        boxHPx = boxHPx,
                        onSelect = { selectedEditId = ButtonId.RIGHT_STICK; selectedEditLabel = "Right Stick" },
                        onTapEdit = { selectedEditId = ButtonId.RIGHT_STICK; selectedEditLabel = "Right Stick"; showButtonEditor = true },
                        onUpdate = onUpdateAdjustment,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(end = ghRightStickEnd, bottom = ghBottomStickPad)
                    ) {
                        GamehubAnalogJoystick(
                            outerSize = (ghStickSize * ghRightStickAdj.sizeScale).coerceIn(78.dp, 230.dp),
                            contentDesc = "Right analog joystick",
                            testTagName = "right_joystick",
                            onMove = { x, y -> onStickMove(false, x, y) },
                            onRelease = { onStickRelease(false) }
                        )
                    }

                    // --- RIGHT EDGE: Frosted Radial-Glow Face Diamond (Y/X/B/A or PS/Switch) ---
                    val ghFaceCenterX = this@BoxWithConstraints.maxWidth - (102f * u).dp
                    val ghFaceSpecs = listOf(
                        Pair(profile.faceTop, Pair(ghFaceCenterX - ghFaceSize / 2f, ghStickCenterY - ghFaceArm - ghFaceSize / 2f)),
                        Pair(profile.faceBottom, Pair(ghFaceCenterX - ghFaceSize / 2f, ghStickCenterY + ghFaceArm - ghFaceSize / 2f)),
                        Pair(profile.faceLeft, Pair(ghFaceCenterX - ghFaceArm - ghFaceSize / 2f, ghStickCenterY - ghFaceSize / 2f)),
                        Pair(profile.faceRight, Pair(ghFaceCenterX + ghFaceArm - ghFaceSize / 2f, ghStickCenterY - ghFaceSize / 2f))
                    )
                    ghFaceSpecs.forEach { (spec, pos) ->
                        val adj = adjFor(spec.id)
                        EditableGamepadControl(
                            buttonId = spec.id,
                            label = adj.customLabel ?: spec.label,
                            adjustment = adj,
                            editMode = editMode,
                            isSelected = selectedEditId == spec.id,
                            boxWPx = boxWPx,
                            boxHPx = boxHPx,
                            onSelect = { selectedEditId = spec.id; selectedEditLabel = spec.label; selectedDefaultShape = ControlShape.CIRCLE },
                            onTapEdit = { selectedEditId = spec.id; selectedEditLabel = spec.label; selectedDefaultShape = ControlShape.CIRCLE; showButtonEditor = true },
                            onUpdate = onUpdateAdjustment,
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .offset(x = pos.first, y = pos.second)
                        ) {
                            GamehubFrostedButton(
                                spec = spec,
                                width = ghFaceSize * adj.sizeScale * adj.widthRatio,
                                height = ghFaceSize * adj.sizeScale,
                                defaultShape = CircleShape,
                                shapeOverride = adj.shape,
                                customLabel = adj.customLabel,
                                fontSize = (16f * u * adj.sizeScale).coerceIn(11f, 24f).sp,
                                useRadialGlow = true,
                                onPress = { onButtonPress(spec) },
                                onRelease = { onButtonRelease(spec) }
                            )
                        }
                    }

                    // --- BOTTOM CENTER: View (overlapping squares) & Menu (3 lines) pills ---
                    val ghPillGap = (16f * u).dp
                    val ghPillBottom = if (editMode) 62.dp else (14f * u).dp
                    val ghSelAdj = adjFor(profile.select.id)
                    EditableGamepadControl(
                        buttonId = profile.select.id,
                        label = ghSelAdj.customLabel ?: profile.select.label,
                        adjustment = ghSelAdj,
                        editMode = editMode,
                        isSelected = selectedEditId == profile.select.id,
                        boxWPx = boxWPx,
                        boxHPx = boxHPx,
                        onSelect = { selectedEditId = profile.select.id; selectedEditLabel = profile.select.label; selectedDefaultShape = ControlShape.PILL },
                        onTapEdit = { selectedEditId = profile.select.id; selectedEditLabel = profile.select.label; selectedDefaultShape = ControlShape.PILL; showButtonEditor = true },
                        onUpdate = onUpdateAdjustment,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .offset(x = -(ghPillW / 2f + ghPillGap), y = -ghPillBottom)
                    ) {
                        GamehubFrostedButton(
                            spec = profile.select,
                            width = ghPillW * ghSelAdj.sizeScale * ghSelAdj.widthRatio,
                            height = ghPillH * ghSelAdj.sizeScale,
                            defaultShape = RoundedCornerShape(50),
                            shapeOverride = ghSelAdj.shape,
                            customLabel = ghSelAdj.customLabel,
                            specialGlyph = GamehubSpecialGlyph.VIEW_SQUARES,
                            onPress = { onButtonPress(profile.select) },
                            onRelease = { onButtonRelease(profile.select) }
                        )
                    }

                    val ghStartAdj = adjFor(profile.start.id)
                    EditableGamepadControl(
                        buttonId = profile.start.id,
                        label = ghStartAdj.customLabel ?: profile.start.label,
                        adjustment = ghStartAdj,
                        editMode = editMode,
                        isSelected = selectedEditId == profile.start.id,
                        boxWPx = boxWPx,
                        boxHPx = boxHPx,
                        onSelect = { selectedEditId = profile.start.id; selectedEditLabel = profile.start.label; selectedDefaultShape = ControlShape.PILL },
                        onTapEdit = { selectedEditId = profile.start.id; selectedEditLabel = profile.start.label; selectedDefaultShape = ControlShape.PILL; showButtonEditor = true },
                        onUpdate = onUpdateAdjustment,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .offset(x = ghPillW / 2f + ghPillGap, y = -ghPillBottom)
                    ) {
                        GamehubFrostedButton(
                            spec = profile.start,
                            width = ghPillW * ghStartAdj.sizeScale * ghStartAdj.widthRatio,
                            height = ghPillH * ghStartAdj.sizeScale,
                            defaultShape = RoundedCornerShape(50),
                            shapeOverride = ghStartAdj.shape,
                            customLabel = ghStartAdj.customLabel,
                            specialGlyph = GamehubSpecialGlyph.MENU_LINES,
                            onPress = { onButtonPress(profile.start) },
                            onRelease = { onButtonRelease(profile.start) }
                        )
                    }
                }
            } else {
            // === GEFORCE NOW STYLE (original minimalist outlined layout) ===
            // === TOP CENTER CLUSTER: Select (<), Home (gamepad icon toggle), Start (>) ===
            // Positioned independently from TopCenter so widening Select or Start never shifts Home!
            val topClusterY = (22f * u).dp
            val topClusterGap = (20f * u).dp
            val selectStartOffset = -(homeSize / 2f + topClusterGap + pillWidth / 2f)

            if (controlsVisible) {
                val selAdj = adjFor(profile.select.id)
                EditableGamepadControl(
                    buttonId = profile.select.id,
                    label = selAdj.customLabel ?: profile.select.label,
                    adjustment = selAdj,
                    editMode = editMode,
                    isSelected = selectedEditId == profile.select.id,
                    boxWPx = boxWPx,
                    boxHPx = boxHPx,
                    onSelect = {
                        selectedEditId = profile.select.id
                        selectedEditLabel = profile.select.label
                        selectedDefaultShape = ControlShape.PILL
                    },
                    onTapEdit = {
                        selectedEditId = profile.select.id
                        selectedEditLabel = profile.select.label
                        selectedDefaultShape = ControlShape.PILL
                        showButtonEditor = true
                    },
                    onUpdate = onUpdateAdjustment,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .offset(x = selectStartOffset, y = topClusterY + (homeSize - pillHeight.coerceAtLeast(48.dp)) / 2f)
                ) {
                    PillTriangleButton(
                        spec = profile.select,
                        width = pillWidth * selAdj.sizeScale * selAdj.widthRatio,
                        height = pillHeight * selAdj.sizeScale,
                        pointRight = false,
                        shapeOverride = selAdj.shape,
                        customLabel = selAdj.customLabel,
                        onPress = { onButtonPress(profile.select) },
                        onRelease = { onButtonRelease(profile.select) }
                    )
                }
            }

            if (!hiddenButtonIds.contains(profile.home.id)) {
                HomeGamepadButton(
                    spec = profile.home,
                    size = homeSize,
                    isOverlayHidden = !controlsVisible,
                    isEditingLayout = editMode,
                    onPress = {
                        if (editMode) {
                            onDoneEditing?.invoke()
                        } else if (onToggleControlsVisibility != null) {
                            onToggleControlsVisibility()
                        } else {
                            onButtonPress(profile.home)
                        }
                    },
                    onRelease = {
                        if (onToggleControlsVisibility == null && !editMode) {
                            onButtonRelease(profile.home)
                        }
                    },
                    onDoubleTap = onHomeDoubleTap,
                    onTripleTap = onHomeTripleTap,
                    onLongPress = onHomeLongPress,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = topClusterY)
                )
            }

            if (controlsVisible) {
                val startAdj = adjFor(profile.start.id)
                EditableGamepadControl(
                    buttonId = profile.start.id,
                    label = startAdj.customLabel ?: profile.start.label,
                    adjustment = startAdj,
                    editMode = editMode,
                    isSelected = selectedEditId == profile.start.id,
                    boxWPx = boxWPx,
                    boxHPx = boxHPx,
                    onSelect = {
                        selectedEditId = profile.start.id
                        selectedEditLabel = profile.start.label
                        selectedDefaultShape = ControlShape.PILL
                    },
                    onTapEdit = {
                        selectedEditId = profile.start.id
                        selectedEditLabel = profile.start.label
                        selectedDefaultShape = ControlShape.PILL
                        showButtonEditor = true
                    },
                    onUpdate = onUpdateAdjustment,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .offset(x = -selectStartOffset, y = topClusterY + (homeSize - pillHeight.coerceAtLeast(48.dp)) / 2f)
                ) {
                    PillTriangleButton(
                        spec = profile.start,
                        width = pillWidth * startAdj.sizeScale * startAdj.widthRatio,
                        height = pillHeight * startAdj.sizeScale,
                        pointRight = true,
                        shapeOverride = startAdj.shape,
                        customLabel = startAdj.customLabel,
                        onPress = { onButtonPress(profile.start) },
                        onRelease = { onButtonRelease(profile.start) }
                    )
                }
            }

            if (!controlsVisible) {
                return@Box
            }

            // === TOP LEFT: LT (L2/ZL) & LB (L1/L) ===
            val ltAdj = adjFor(profile.lt.id)
            EditableGamepadControl(
                buttonId = profile.lt.id,
                label = ltAdj.customLabel ?: profile.lt.label,
                adjustment = ltAdj,
                editMode = editMode,
                isSelected = selectedEditId == profile.lt.id,
                boxWPx = boxWPx,
                boxHPx = boxHPx,
                onSelect = { selectedEditId = profile.lt.id; selectedEditLabel = profile.lt.label; selectedDefaultShape = ControlShape.CIRCLE },
                onTapEdit = { selectedEditId = profile.lt.id; selectedEditLabel = profile.lt.label; selectedDefaultShape = ControlShape.CIRCLE; showButtonEditor = true },
                onUpdate = onUpdateAdjustment,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .offset(x = sideMargin, y = topShoulderY)
            ) {
                CircleControllerButton(
                    spec = profile.lt,
                    size = (shoulderSize * ltAdj.sizeScale).coerceAtLeast(42.dp),
                    widthRatio = ltAdj.widthRatio,
                    shapeOverride = ltAdj.shape,
                    customLabel = ltAdj.customLabel,
                    fontSize = labelSp,
                    onPress = { onButtonPress(profile.lt) },
                    onRelease = { onButtonRelease(profile.lt) }
                )
            }

            val lbAdj = adjFor(profile.lb.id)
            EditableGamepadControl(
                buttonId = profile.lb.id,
                label = lbAdj.customLabel ?: profile.lb.label,
                adjustment = lbAdj,
                editMode = editMode,
                isSelected = selectedEditId == profile.lb.id,
                boxWPx = boxWPx,
                boxHPx = boxHPx,
                onSelect = { selectedEditId = profile.lb.id; selectedEditLabel = profile.lb.label; selectedDefaultShape = ControlShape.CIRCLE },
                onTapEdit = { selectedEditId = profile.lb.id; selectedEditLabel = profile.lb.label; selectedDefaultShape = ControlShape.CIRCLE; showButtonEditor = true },
                onUpdate = onUpdateAdjustment,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .offset(x = sideMargin + shoulderSize + shoulderGap, y = topShoulderY)
            ) {
                CircleControllerButton(
                    spec = profile.lb,
                    size = (shoulderSize * lbAdj.sizeScale).coerceAtLeast(42.dp),
                    widthRatio = lbAdj.widthRatio,
                    shapeOverride = lbAdj.shape,
                    customLabel = lbAdj.customLabel,
                    fontSize = labelSp,
                    onPress = { onButtonPress(profile.lb) },
                    onRelease = { onButtonRelease(profile.lb) }
                )
            }

            // === TOP RIGHT: RB (R1/R) & RT (R2/ZR) ===
            val rbAdj = adjFor(profile.rb.id)
            EditableGamepadControl(
                buttonId = profile.rb.id,
                label = rbAdj.customLabel ?: profile.rb.label,
                adjustment = rbAdj,
                editMode = editMode,
                isSelected = selectedEditId == profile.rb.id,
                boxWPx = boxWPx,
                boxHPx = boxHPx,
                onSelect = { selectedEditId = profile.rb.id; selectedEditLabel = profile.rb.label; selectedDefaultShape = ControlShape.CIRCLE },
                onTapEdit = { selectedEditId = profile.rb.id; selectedEditLabel = profile.rb.label; selectedDefaultShape = ControlShape.CIRCLE; showButtonEditor = true },
                onUpdate = onUpdateAdjustment,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = -(sideMargin + shoulderSize + shoulderGap), y = topShoulderY)
            ) {
                CircleControllerButton(
                    spec = profile.rb,
                    size = (shoulderSize * rbAdj.sizeScale).coerceAtLeast(42.dp),
                    widthRatio = rbAdj.widthRatio,
                    shapeOverride = rbAdj.shape,
                    customLabel = rbAdj.customLabel,
                    fontSize = labelSp,
                    onPress = { onButtonPress(profile.rb) },
                    onRelease = { onButtonRelease(profile.rb) }
                )
            }

            val rtAdj = adjFor(profile.rt.id)
            EditableGamepadControl(
                buttonId = profile.rt.id,
                label = rtAdj.customLabel ?: profile.rt.label,
                adjustment = rtAdj,
                editMode = editMode,
                isSelected = selectedEditId == profile.rt.id,
                boxWPx = boxWPx,
                boxHPx = boxHPx,
                onSelect = { selectedEditId = profile.rt.id; selectedEditLabel = profile.rt.label; selectedDefaultShape = ControlShape.CIRCLE },
                onTapEdit = { selectedEditId = profile.rt.id; selectedEditLabel = profile.rt.label; selectedDefaultShape = ControlShape.CIRCLE; showButtonEditor = true },
                onUpdate = onUpdateAdjustment,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = -sideMargin, y = topShoulderY)
            ) {
                CircleControllerButton(
                    spec = profile.rt,
                    size = (shoulderSize * rtAdj.sizeScale).coerceAtLeast(42.dp),
                    widthRatio = rtAdj.widthRatio,
                    shapeOverride = rtAdj.shape,
                    customLabel = rtAdj.customLabel,
                    fontSize = labelSp,
                    onPress = { onButtonPress(profile.rt) },
                    onRelease = { onButtonRelease(profile.rt) }
                )
            }

            // === LEFT D-PAD (Connected Swipe Cross OR Separate Diamond Buttons) ===
            if (dpadMode == DpadMode.CONNECTED_SWIPE && !editMode) {
                val anyDpadVisible = listOf(
                    ButtonId.DPAD_UP, ButtonId.DPAD_DOWN, ButtonId.DPAD_LEFT, ButtonId.DPAD_RIGHT
                ).any { !hiddenButtonIds.contains(it) }
                if (anyDpadVisible) {
                    val crossAdj = adjFor(ButtonId.DPAD_UP)
                    val crossSize = ((dpadArmOffset.value * 2f + dpadBtnSize.value) * crossAdj.sizeScale).coerceAtLeast(116f).dp
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .offset(x = dpadCenterX - crossSize / 2f, y = dpadCenterY - crossSize / 2f)
                            .offset {
                                IntOffset(
                                    x = (crossAdj.offsetXFrac * boxWPx).roundToInt(),
                                    y = (crossAdj.offsetYFrac * boxHPx).roundToInt()
                                )
                            }
                    ) {
                        SwipeableConnectedDpad(
                            size = crossSize,
                            isGamehubStyle = false,
                            profile = profile,
                            onButtonPress = onButtonPress,
                            onButtonRelease = onButtonRelease
                        )
                    }
                }
            } else {
                val dpadSpecs = listOf(
                    Triple(profile.dpadUp, ChevronDirection.UP, Pair(dpadCenterX - dpadBtnSize / 2f, dpadCenterY - dpadArmOffset - dpadBtnSize / 2f)),
                    Triple(profile.dpadDown, ChevronDirection.DOWN, Pair(dpadCenterX - dpadBtnSize / 2f, dpadCenterY + dpadArmOffset - dpadBtnSize / 2f)),
                    Triple(profile.dpadLeft, ChevronDirection.LEFT, Pair(dpadCenterX - dpadArmOffset - dpadBtnSize / 2f, dpadCenterY - dpadBtnSize / 2f)),
                    Triple(profile.dpadRight, ChevronDirection.RIGHT, Pair(dpadCenterX + dpadArmOffset - dpadBtnSize / 2f, dpadCenterY - dpadBtnSize / 2f))
                )
                dpadSpecs.forEach { (spec, dir, pos) ->
                    val adj = adjFor(spec.id)
                    EditableGamepadControl(
                        buttonId = spec.id,
                        label = adj.customLabel ?: "D-Pad ${spec.label}",
                        adjustment = adj,
                        editMode = editMode,
                        isSelected = selectedEditId == spec.id,
                        boxWPx = boxWPx,
                        boxHPx = boxHPx,
                        onSelect = { selectedEditId = spec.id; selectedEditLabel = "D-Pad ${spec.label}"; selectedDefaultShape = ControlShape.CIRCLE },
                        onTapEdit = { selectedEditId = spec.id; selectedEditLabel = "D-Pad ${spec.label}"; selectedDefaultShape = ControlShape.CIRCLE; showButtonEditor = true },
                        onUpdate = onUpdateAdjustment,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .offset(x = pos.first, y = pos.second)
                    ) {
                        DpadChevronButton(
                            spec = spec,
                            direction = dir,
                            size = (dpadBtnSize * adj.sizeScale).coerceAtLeast(42.dp),
                            widthRatio = adj.widthRatio,
                            shapeOverride = adj.shape,
                            customLabel = adj.customLabel,
                            onPress = { onButtonPress(spec) },
                            onRelease = { onButtonRelease(spec) }
                        )
                    }
                }
            }

            // === RIGHT FACE BUTTON DIAMOND (Xbox Y/B/A/X, PS △/○/✕/□, Switch X/A/B/Y) ===
            val faceSpecs = listOf(
                Pair(profile.faceTop, Pair(faceCenterX - faceBtnSize / 2f, faceCenterY - faceArmOffset - faceBtnSize / 2f)),
                Pair(profile.faceBottom, Pair(faceCenterX - faceBtnSize / 2f, faceCenterY + faceArmOffset - faceBtnSize / 2f)),
                Pair(profile.faceLeft, Pair(faceCenterX - faceArmOffset - faceBtnSize / 2f, faceCenterY - faceBtnSize / 2f)),
                Pair(profile.faceRight, Pair(faceCenterX + faceArmOffset - faceBtnSize / 2f, faceCenterY - faceBtnSize / 2f))
            )
            faceSpecs.forEach { (spec, pos) ->
                val adj = adjFor(spec.id)
                EditableGamepadControl(
                    buttonId = spec.id,
                    label = adj.customLabel ?: spec.label,
                    adjustment = adj,
                    editMode = editMode,
                    isSelected = selectedEditId == spec.id,
                    boxWPx = boxWPx,
                    boxHPx = boxHPx,
                    onSelect = { selectedEditId = spec.id; selectedEditLabel = spec.label; selectedDefaultShape = ControlShape.CIRCLE },
                    onTapEdit = { selectedEditId = spec.id; selectedEditLabel = spec.label; selectedDefaultShape = ControlShape.CIRCLE; showButtonEditor = true },
                    onUpdate = onUpdateAdjustment,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .offset(x = pos.first, y = pos.second)
                ) {
                    CircleControllerButton(
                        spec = spec,
                        size = (faceBtnSize * adj.sizeScale).coerceAtLeast(42.dp),
                        widthRatio = adj.widthRatio,
                        shapeOverride = adj.shape,
                        customLabel = adj.customLabel,
                        fontSize = (16f * u * adj.sizeScale).coerceIn(12f, 26f).sp,
                        onPress = { onButtonPress(spec) },
                        onRelease = { onButtonRelease(spec) }
                    )
                }
            }

            // === LEFT ANALOG JOYSTICK ===
            val leftStickAdj = adjFor(ButtonId.LEFT_STICK)
            EditableGamepadControl(
                buttonId = ButtonId.LEFT_STICK,
                label = "Left Stick",
                adjustment = leftStickAdj,
                editMode = editMode,
                isSelected = selectedEditId == ButtonId.LEFT_STICK,
                boxWPx = boxWPx,
                boxHPx = boxHPx,
                onSelect = { selectedEditId = ButtonId.LEFT_STICK; selectedEditLabel = "Left Stick" },
                onTapEdit = { selectedEditId = ButtonId.LEFT_STICK; selectedEditLabel = "Left Stick"; showButtonEditor = true },
                onUpdate = onUpdateAdjustment,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = stickHorizontalOffset, bottom = stickBottomMargin)
            ) {
                AnalogJoystickControl(
                    outerSize = (stickOuterSize * leftStickAdj.sizeScale).coerceIn(84.dp, 240.dp),
                    contentDesc = "Left analog joystick",
                    testTagName = "left_joystick",
                    onMove = { x, y -> onStickMove(true, x, y) },
                    onRelease = { onStickRelease(true) }
                )
            }

            // === RIGHT ANALOG JOYSTICK ===
            val rightStickAdj = adjFor(ButtonId.RIGHT_STICK)
            EditableGamepadControl(
                buttonId = ButtonId.RIGHT_STICK,
                label = "Right Stick",
                adjustment = rightStickAdj,
                editMode = editMode,
                isSelected = selectedEditId == ButtonId.RIGHT_STICK,
                boxWPx = boxWPx,
                boxHPx = boxHPx,
                onSelect = { selectedEditId = ButtonId.RIGHT_STICK; selectedEditLabel = "Right Stick" },
                onTapEdit = { selectedEditId = ButtonId.RIGHT_STICK; selectedEditLabel = "Right Stick"; showButtonEditor = true },
                onUpdate = onUpdateAdjustment,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = stickHorizontalOffset, bottom = stickBottomMargin)
            ) {
                AnalogJoystickControl(
                    outerSize = (stickOuterSize * rightStickAdj.sizeScale).coerceIn(84.dp, 240.dp),
                    contentDesc = "Right analog joystick",
                    testTagName = "right_joystick",
                    onMove = { x, y -> onStickMove(false, x, y) },
                    onRelease = { onStickRelease(false) }
                )
            }

            // === BOTTOM LEFT: L3 ===
            val l3Adj = adjFor(profile.l3.id)
            EditableGamepadControl(
                buttonId = profile.l3.id,
                label = l3Adj.customLabel ?: profile.l3.label,
                adjustment = l3Adj,
                editMode = editMode,
                isSelected = selectedEditId == profile.l3.id,
                boxWPx = boxWPx,
                boxHPx = boxHPx,
                onSelect = { selectedEditId = profile.l3.id; selectedEditLabel = profile.l3.label; selectedDefaultShape = ControlShape.CIRCLE },
                onTapEdit = { selectedEditId = profile.l3.id; selectedEditLabel = profile.l3.label; selectedDefaultShape = ControlShape.CIRCLE; showButtonEditor = true },
                onUpdate = onUpdateAdjustment,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = sideMargin, bottom = (18f * u).dp)
            ) {
                CircleControllerButton(
                    spec = profile.l3,
                    size = (l3r3Size * l3Adj.sizeScale).coerceAtLeast(42.dp),
                    widthRatio = l3Adj.widthRatio,
                    shapeOverride = l3Adj.shape,
                    customLabel = l3Adj.customLabel,
                    fontSize = labelSp,
                    onPress = { onButtonPress(profile.l3) },
                    onRelease = { onButtonRelease(profile.l3) }
                )
            }

            // === BOTTOM RIGHT: R3 ===
            val r3Adj = adjFor(profile.r3.id)
            EditableGamepadControl(
                buttonId = profile.r3.id,
                label = r3Adj.customLabel ?: profile.r3.label,
                adjustment = r3Adj,
                editMode = editMode,
                isSelected = selectedEditId == profile.r3.id,
                boxWPx = boxWPx,
                boxHPx = boxHPx,
                onSelect = { selectedEditId = profile.r3.id; selectedEditLabel = profile.r3.label; selectedDefaultShape = ControlShape.CIRCLE },
                onTapEdit = { selectedEditId = profile.r3.id; selectedEditLabel = profile.r3.label; selectedDefaultShape = ControlShape.CIRCLE; showButtonEditor = true },
                onUpdate = onUpdateAdjustment,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = sideMargin, bottom = (18f * u).dp)
            ) {
                CircleControllerButton(
                    spec = profile.r3,
                    size = (l3r3Size * r3Adj.sizeScale).coerceAtLeast(42.dp),
                    widthRatio = r3Adj.widthRatio,
                    shapeOverride = r3Adj.shape,
                    customLabel = r3Adj.customLabel,
                    fontSize = labelSp,
                    onPress = { onButtonPress(profile.r3) },
                    onRelease = { onButtonRelease(profile.r3) }
                )
            }
            } // end GeForce NOW Style branch

            // === INLINE EDIT TOOLBAR (visible when holding middle controller button) ===
            if (editMode) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = Color(0xEB151820),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(horizontal = 12.dp, vertical = 12.dp)
                        .border(1.25.dp, EditBorderColor, RoundedCornerShape(20.dp))
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 12.dp, vertical = 4.dp)
                    ) {
                        val activeId = selectedEditId
                        if (activeId != null) {
                            val current = adjFor(activeId)
                            Text(
                                text = "$selectedEditLabel ${(current.sizeScale * 100).roundToInt()}%",
                                color = EditBorderColor,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                            EditBarChip("Shape/Size") {
                                showButtonEditor = true
                            }
                            EditBarChip("-") {
                                onUpdateAdjustment?.invoke(
                                    activeId,
                                    current.copy(sizeScale = (current.sizeScale - 0.1f).coerceAtLeast(0.6f))
                                )
                            }
                            EditBarChip("+") {
                                onUpdateAdjustment?.invoke(
                                    activeId,
                                    current.copy(sizeScale = (current.sizeScale + 0.1f).coerceAtMost(1.8f))
                                )
                            }
                            EditBarChip("Reset") {
                                onResetButton?.invoke(activeId)
                            }
                        } else {
                            Text(
                                text = "CUSTOMIZE: Drag to move • Tap to edit shape/size",
                                color = EditBorderColor,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1
                            )
                        }
                        if (onQuickSave != null) {
                            EditBarChip("Save") {
                                onQuickSave()
                            }
                        }
                        if (onResetAll != null) {
                            EditBarChip("Reset All") {
                                selectedEditId = null
                                showButtonEditor = false
                                onResetAll()
                            }
                        }
                        if (onDoneEditing != null) {
                            EditBarChip("Done", highlight = true) {
                                selectedEditId = null
                                showButtonEditor = false
                                onDoneEditing()
                            }
                        }
                    }
                }
            }

            // Full in-surface Button/Stick Editor Panel (safe inside Overlay Service too!)
            val editTargetId = selectedEditId
            if (editMode && showButtonEditor && editTargetId != null) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0x99000000))
                        .clickable { showButtonEditor = false }
                        .padding(16.dp)
                ) {
                    GamepadButtonEditorPanel(
                        buttonId = editTargetId,
                        defaultLabel = selectedEditLabel,
                        defaultShape = selectedDefaultShape,
                        adjustment = adjFor(editTargetId),
                        onUpdate = { updated -> onUpdateAdjustment?.invoke(editTargetId, updated) },
                        onReset = { onResetButton?.invoke(editTargetId) },
                        onDismiss = { showButtonEditor = false },
                        allowTextEditing = allowTextEditing,
                        modifier = Modifier
                            .widthIn(max = 460.dp)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = {}
                            )
                    )
                }
            }
        }
    }
}

@Composable
private fun EditBarChip(
    label: String,
    highlight: Boolean = false,
    onClick: () -> Unit
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .widthIn(min = 42.dp)
            .height(36.dp)
            .clip(RoundedCornerShape(50))
            .background(if (highlight) EditBorderColor else Color(0xFF282C36))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp)
    ) {
        Text(
            text = label,
            color = if (highlight) Color(0xFF101216) else Color.White,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1
        )
    }
}



@Composable
private fun CircleControllerButton(
    spec: ButtonSpec,
    size: Dp,
    fontSize: androidx.compose.ui.unit.TextUnit,
    widthRatio: Float = 1.0f,
    shapeOverride: ControlShape? = null,
    customLabel: String? = null,
    onPress: () -> Unit,
    onRelease: () -> Unit,
    modifier: Modifier = Modifier
) {
    var pressed by remember { mutableStateOf(false) }
    val composeShape = (shapeOverride ?: ControlShape.CIRCLE).toComposeShape()
    val displayLabel = customLabel?.takeIf { it.isNotBlank() }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .width(size * widthRatio)
            .height(size)
            .clip(composeShape)
            .background(if (pressed) PressedFillColor else IdleFillColor)
            .border(
                width = if (pressed) 2.dp else 1.25.dp,
                color = if (pressed) Color.White else OutlineColor.copy(alpha = 0.85f),
                shape = composeShape
            )
            .semantics { contentDescription = displayLabel ?: spec.label }
            .testTag("btn_${spec.id.name.lowercase()}")
            .pointerInput(spec.id, spec.keyCode) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    pressed = true
                    onPress()
                    waitForUpOrCancellation()
                    pressed = false
                    onRelease()
                }
            }
    ) {
        if (displayLabel != null || spec.glyph == FaceGlyph.TEXT) {
            val text = displayLabel ?: spec.label
            val adaptiveFontSp = when {
                text.length >= 6 -> (fontSize.value * 0.65f).coerceAtLeast(8.5f).sp
                text.length >= 4 -> (fontSize.value * 0.78f).coerceAtLeast(9.5f).sp
                else -> fontSize
            }
            Text(
                text = text,
                color = GlyphColor,
                fontSize = adaptiveFontSp,
                fontWeight = FontWeight.Medium,
                maxLines = 1
            )
        } else {
            PlayStationGlyphCanvas(
                glyph = spec.glyph,
                color = GlyphColor,
                modifier = Modifier.size(size * 0.38f)
            )
        }
    }
}

@Composable
private fun PlayStationGlyphCanvas(
    glyph: FaceGlyph,
    color: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val stroke = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        val w = size.width
        val h = size.height
        val pad = w * 0.08f
        when (glyph) {
            FaceGlyph.PS_TRIANGLE -> {
                val path = Path().apply {
                    moveTo(w / 2f, pad)
                    lineTo(w - pad, h - pad)
                    lineTo(pad, h - pad)
                    close()
                }
                drawPath(path, color, style = stroke)
            }
            FaceGlyph.PS_CIRCLE -> {
                drawCircle(color, radius = (min(w, h) / 2f) - pad, style = stroke)
            }
            FaceGlyph.PS_CROSS -> {
                drawLine(color, Offset(pad, pad), Offset(w - pad, h - pad), strokeWidth = 2.dp.toPx(), cap = StrokeCap.Round)
                drawLine(color, Offset(w - pad, pad), Offset(pad, h - pad), strokeWidth = 2.dp.toPx(), cap = StrokeCap.Round)
            }
            FaceGlyph.PS_SQUARE -> {
                drawRect(
                    color = color,
                    topLeft = Offset(pad, pad),
                    size = Size(w - pad * 2f, h - pad * 2f),
                    style = stroke
                )
            }
            FaceGlyph.TEXT -> Unit
        }
    }
}

@Composable
private fun DpadChevronButton(
    spec: ButtonSpec,
    direction: ChevronDirection,
    size: Dp,
    widthRatio: Float = 1.0f,
    shapeOverride: ControlShape? = null,
    customLabel: String? = null,
    onPress: () -> Unit,
    onRelease: () -> Unit,
    modifier: Modifier = Modifier
) {
    var pressed by remember { mutableStateOf(false) }
    val composeShape = (shapeOverride ?: ControlShape.CIRCLE).toComposeShape()
    val displayLabel = customLabel?.takeIf { it.isNotBlank() }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .width(size * widthRatio)
            .height(size)
            .clip(composeShape)
            .background(if (pressed) PressedFillColor else IdleFillColor)
            .border(
                width = if (pressed) 2.dp else 1.25.dp,
                color = if (pressed) Color.White else OutlineColor.copy(alpha = 0.85f),
                shape = composeShape
            )
            .semantics { contentDescription = displayLabel ?: "D-Pad ${spec.label}" }
            .testTag("btn_${spec.id.name.lowercase()}")
            .pointerInput(spec.id, spec.keyCode) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    pressed = true
                    onPress()
                    waitForUpOrCancellation()
                    pressed = false
                    onRelease()
                }
            }
    ) {
        if (displayLabel != null) {
            Text(
                text = displayLabel,
                color = GlyphColor,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1
            )
        } else {
        Canvas(modifier = Modifier.size(size * 0.28f)) {
            val w = this.size.width
            val h = this.size.height
            val path = Path().apply {
                when (direction) {
                    ChevronDirection.UP -> {
                        moveTo(0f, h * 0.72f)
                        lineTo(w * 0.5f, h * 0.22f)
                        lineTo(w, h * 0.72f)
                    }
                    ChevronDirection.DOWN -> {
                        moveTo(0f, h * 0.28f)
                        lineTo(w * 0.5f, h * 0.78f)
                        lineTo(w, h * 0.28f)
                    }
                    ChevronDirection.LEFT -> {
                        moveTo(w * 0.72f, 0f)
                        lineTo(w * 0.22f, h * 0.5f)
                        lineTo(w * 0.72f, h)
                    }
                    ChevronDirection.RIGHT -> {
                        moveTo(w * 0.28f, 0f)
                        lineTo(w * 0.78f, h * 0.5f)
                        lineTo(w * 0.28f, h)
                    }
                }
            }
            drawPath(
                path = path,
                color = GlyphColor,
                style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
        }
        }
    }
}

@Composable
private fun PillTriangleButton(
    spec: ButtonSpec,
    width: Dp,
    height: Dp,
    pointRight: Boolean,
    shapeOverride: ControlShape? = null,
    customLabel: String? = null,
    onPress: () -> Unit,
    onRelease: () -> Unit,
    modifier: Modifier = Modifier
) {
    var pressed by remember { mutableStateOf(false) }
    val composeShape = (shapeOverride ?: ControlShape.PILL).toComposeShape()
    val displayLabel = customLabel?.takeIf { it.isNotBlank() }

    // Ensure at least 48.dp touch target height invisibly around the pill visual
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .width(width.coerceAtLeast(52.dp))
            .height(height.coerceAtLeast(48.dp))
            .semantics { contentDescription = displayLabel ?: spec.label }
            .testTag("btn_${spec.id.name.lowercase()}")
            .pointerInput(spec.id, spec.keyCode) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    pressed = true
                    onPress()
                    waitForUpOrCancellation()
                    pressed = false
                    onRelease()
                }
            }
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(width = width, height = height)
                .clip(composeShape)
                .background(if (pressed) PressedFillColor else IdleFillColor)
                .border(
                    width = if (pressed) 2.dp else 1.25.dp,
                    color = if (pressed) Color.White else OutlineColor.copy(alpha = 0.85f),
                    shape = composeShape
                )
        ) {
            if (displayLabel != null) {
                Text(
                    text = displayLabel,
                    color = GlyphColor,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1
                )
            } else {
                Canvas(modifier = Modifier.size(width = height * 0.36f, height = height * 0.38f)) {
                    val w = size.width
                    val h = size.height
                    val path = Path().apply {
                        if (pointRight) {
                            moveTo(0f, 0f)
                            lineTo(w, h / 2f)
                            lineTo(0f, h)
                        } else {
                            moveTo(w, 0f)
                            lineTo(0f, h / 2f)
                            lineTo(w, h)
                        }
                        close()
                    }
                    drawPath(path, GlyphColor)
                }
            }
        }
    }
}

@Composable
fun HomeGamepadButton(
    spec: ButtonSpec,
    size: Dp,
    isOverlayHidden: Boolean = false,
    isEditingLayout: Boolean = false,
    onPress: () -> Unit,
    onRelease: () -> Unit = {},
    onLongPress: (() -> Unit)? = null,
    onDoubleTap: (() -> Unit)? = null,
    onTripleTap: (() -> Unit)? = null,
    onDrag: ((Offset) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    var pressed by remember { mutableStateOf(false) }
    var tapCount by remember { mutableIntStateOf(0) }
    var tapTimerJob by remember { mutableStateOf<Job?>(null) }
    val tapScope = rememberCoroutineScope()

    val latestOnPress by rememberUpdatedState(onPress)
    val latestOnRelease by rememberUpdatedState(onRelease)
    val latestOnLongPress by rememberUpdatedState(onLongPress)
    val latestOnDoubleTap by rememberUpdatedState(onDoubleTap)
    val latestOnTripleTap by rememberUpdatedState(onTripleTap)
    val latestOnDrag by rememberUpdatedState(onDrag)

    val borderColor = when {
        pressed -> Color.White
        isEditingLayout -> Color(0xFF00E676)
        isOverlayHidden -> Color(0xFFFF9800)
        else -> OutlineColor.copy(alpha = 0.85f)
    }
    val fillColor = when {
        pressed -> PressedFillColor
        isEditingLayout -> Color(0xCC0D2818)
        isOverlayHidden -> Color(0xCC1A1307)
        else -> IdleFillColor
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(fillColor)
            .border(
                width = if (pressed || isOverlayHidden || isEditingLayout) 2.dp else 1.25.dp,
                color = borderColor,
                shape = CircleShape
            )
            .semantics {
                contentDescription = when {
                    isEditingLayout -> "Finish customizing controller layout"
                    isOverlayHidden -> "Show controller overlay. Double-tap for Xbox button, triple-tap for Home screen, hold to customize."
                    else -> "Hide controller overlay. Double-tap for Xbox button, triple-tap for Home screen, hold to customize."
                }
            }
            .testTag("btn_${spec.id.name.lowercase()}")
            .pointerInput(spec.id, spec.keyCode) {
                val dragSlopPx = viewConfiguration.touchSlop
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    down.consume()
                    pressed = true

                    val downTime = System.currentTimeMillis()
                    var totalDrag = 0f
                    var dragging = false
                    var longPressed = false
                    var lastPos = down.position

                    while (true) {
                        val remaining = (450L - (System.currentTimeMillis() - downTime)).coerceAtLeast(1L)
                        val event = if (!dragging && !longPressed && latestOnLongPress != null) {
                            withTimeoutOrNull(remaining) { awaitPointerEvent(PointerEventPass.Main) }
                        } else {
                            awaitPointerEvent(PointerEventPass.Main)
                        }

                        if (event == null) {
                            // Held past 450ms without dragging -> toggle Customize Layout!
                            longPressed = true
                            tapTimerJob?.cancel()
                            tapCount = 0
                            latestOnLongPress?.invoke()
                            continue
                        }

                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) {
                            change.consume()
                            break
                        }

                        val delta = change.position - lastPos
                        lastPos = change.position
                        if (!longPressed && delta != Offset.Zero) {
                            totalDrag += hypot(delta.x, delta.y)
                            if (latestOnDrag != null && (dragging || totalDrag > dragSlopPx)) {
                                dragging = true
                                tapTimerJob?.cancel()
                                tapCount = 0
                                latestOnDrag?.invoke(delta)
                                change.consume()
                            }
                        }
                    }

                    pressed = false
                    if (longPressed || dragging) return@awaitEachGesture

                    val hasMultiTap = latestOnDoubleTap != null || latestOnTripleTap != null
                    if (!hasMultiTap) {
                        latestOnPress()
                        latestOnRelease()
                        return@awaitEachGesture
                    }

                    tapCount += 1
                    tapTimerJob?.cancel()
                    if (tapCount >= 3) {
                        tapCount = 0
                        latestOnTripleTap?.invoke() ?: latestOnPress()
                    } else {
                        tapTimerJob = tapScope.launch {
                            delay(280L)
                            val count = tapCount
                            tapCount = 0
                            if (count == 2) {
                                latestOnDoubleTap?.invoke() ?: latestOnPress()
                            } else {
                                latestOnPress()
                                latestOnRelease()
                            }
                        }
                    }
                }
            }
    ) {
        // Minimal filled gamepad silhouette matching the top-center icon in the reference image
        Canvas(modifier = Modifier.size(size * 0.48f)) {
            val w = this.size.width
            val h = this.size.height
            val body = Path().apply {
                moveTo(w * 0.22f, h * 0.24f)
                lineTo(w * 0.78f, h * 0.24f)
                quadraticTo(w * 0.94f, h * 0.26f, w * 0.96f, h * 0.56f)
                quadraticTo(w * 0.97f, h * 0.84f, w * 0.82f, h * 0.82f)
                lineTo(w * 0.67f, h * 0.64f)
                lineTo(w * 0.33f, h * 0.64f)
                lineTo(w * 0.18f, h * 0.82f)
                quadraticTo(w * 0.03f, h * 0.84f, w * 0.04f, h * 0.56f)
                quadraticTo(w * 0.06f, h * 0.26f, w * 0.22f, h * 0.24f)
                close()
            }
            drawPath(
                body,
                when {
                    isEditingLayout -> Color(0xFF69F0AE)
                    isOverlayHidden -> Color(0xFFFFD180)
                    else -> GlyphColor
                }
            )
            // Cutout eyes/d-pad & buttons inside the silhouette
            val dotColor = Color(0xFF141518)
            drawCircle(dotColor, radius = w * 0.075f, center = Offset(w * 0.31f, h * 0.46f))
            drawCircle(dotColor, radius = w * 0.065f, center = Offset(w * 0.69f, h * 0.46f))
            drawCircle(dotColor, radius = w * 0.045f, center = Offset(w * 0.5f, h * 0.38f))
        }
    }
}

@Composable
private fun AnalogJoystickControl(
    outerSize: Dp,
    contentDesc: String,
    testTagName: String,
    onMove: (x: Float, y: Float) -> Unit,
    onRelease: () -> Unit,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val outerPx = with(density) { outerSize.toPx() }
    val innerRingRatio = 0.72f
    val capRatio = 0.42f
    val maxTravelPx = (outerPx * (1f - capRatio) * 0.5f)

    var knobOffset by remember { mutableStateOf(Offset.Zero) }
    var active by remember { mutableStateOf(false) }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(outerSize)
            .semantics { contentDescription = contentDesc }
            .testTag(testTagName)
            .pointerInput(outerPx) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val pointerId = down.id
                    active = true

                    val center = Offset(size.width / 2f, size.height / 2f)
                    fun updateFromPosition(pos: Offset) {
                        val raw = pos - center
                        val dist = hypot(raw.x, raw.y)
                        val clamped = if (dist > maxTravelPx && dist > 0f) {
                            Offset(raw.x / dist * maxTravelPx, raw.y / dist * maxTravelPx)
                        } else {
                            raw
                        }
                        knobOffset = clamped
                        val normX = if (maxTravelPx > 0f) (clamped.x / maxTravelPx).coerceIn(-1f, 1f) else 0f
                        val normY = if (maxTravelPx > 0f) (clamped.y / maxTravelPx).coerceIn(-1f, 1f) else 0f
                        onMove(normX, normY)
                    }

                    updateFromPosition(down.position)
                    down.consume()

                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Main)
                        val change = event.changes.firstOrNull { it.id == pointerId } ?: break
                        if (!change.pressed) {
                            change.consume()
                            break
                        }
                        if (change.positionChange() != Offset.Zero) {
                            updateFromPosition(change.position)
                            change.consume()
                        }
                    }

                    knobOffset = Offset.Zero
                    active = false
                    onRelease()
                }
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val outerRadius = size.minDimension / 2f
            val innerRadius = outerRadius * innerRingRatio
            val capRadius = outerRadius * capRatio

            // Outer translucent disc
            drawCircle(
                color = IdleFillColor,
                radius = outerRadius,
                center = center
            )
            // Outer crisp thin ring
            drawCircle(
                color = if (active) Color.White else OutlineColor.copy(alpha = 0.85f),
                radius = outerRadius - 1.dp.toPx(),
                center = center,
                style = Stroke(width = if (active) 2.dp.toPx() else 1.25.dp.toPx())
            )
            // Inner concentric dark ring
            drawCircle(
                color = InnerRingColor.copy(alpha = 0.8f),
                radius = innerRadius,
                center = center,
                style = Stroke(width = 1.2.dp.toPx())
            )

            // Draggable solid light-gray thumbstick cap
            val capCenter = center + knobOffset
            drawCircle(
                color = if (active) StickCapPressedColor else StickCapColor,
                radius = capRadius,
                center = capCenter
            )

            // Dotted grip texture matching the reference screenshot
            val dotSpacing = capRadius * 0.25f
            val dotRadius = (capRadius * 0.048f).coerceAtLeast(1.1f)
            for (row in -2..2) {
                for (col in -2..2) {
                    // Trim the 4 extreme corners so dots form a natural circle
                    if (kotlin.math.abs(row) == 2 && kotlin.math.abs(col) == 2) continue
                    val dotCenter = Offset(
                        x = capCenter.x + col * dotSpacing,
                        y = capCenter.y + row * dotSpacing
                    )
                    drawCircle(
                        color = StickDotColor.copy(alpha = 0.85f),
                        radius = dotRadius,
                        center = dotCenter
                    )
                }
            }
        }
    }
}

/**
 * Normal connected 4/8-way cross D-Pad that you can smoothly slide/swipe your thumb across.
 * Supports simultaneous diagonals (e.g., Up+Right, Down+Left) and works in both
 * GeForce NOW and Gamehub Emulator visual styles.
 */
@Composable
private fun SwipeableConnectedDpad(
    size: Dp,
    isGamehubStyle: Boolean,
    profile: ControllerProfile,
    onButtonPress: (ButtonSpec) -> Unit,
    onButtonRelease: (ButtonSpec) -> Unit
) {
    var activeDirs by remember { mutableStateOf(setOf<ChevronDirection>()) }
    val latestOnPress by rememberUpdatedState(onButtonPress)
    val latestOnRelease by rememberUpdatedState(onButtonRelease)

    fun specFor(dir: ChevronDirection): ButtonSpec = when (dir) {
        ChevronDirection.UP -> profile.dpadUp
        ChevronDirection.DOWN -> profile.dpadDown
        ChevronDirection.LEFT -> profile.dpadLeft
        ChevronDirection.RIGHT -> profile.dpadRight
    }

    Box(
        modifier = Modifier
            .size(size)
            .testTag("connected_swipe_dpad")
            .semantics { contentDescription = "Connected swipeable D-Pad" }
            .pointerInput(profile.type) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    if (down.type == PointerType.Mouse) return@awaitEachGesture
                    down.consume()

                    val cx = this.size.width / 2f
                    val cy = this.size.height / 2f
                    val deadzone = minOf(this.size.width, this.size.height) * 0.08f
                    val diagThreshold = 0.38f

                    fun detectDirs(pos: Offset): Set<ChevronDirection> {
                        val dx = pos.x - cx
                        val dy = pos.y - cy
                        val dist = hypot(dx, dy)
                        if (dist < deadzone) return emptySet()
                        val nx = dx / dist
                        val ny = dy / dist
                        return buildSet {
                            if (ny < -diagThreshold) add(ChevronDirection.UP)
                            if (ny > diagThreshold) add(ChevronDirection.DOWN)
                            if (nx < -diagThreshold) add(ChevronDirection.LEFT)
                            if (nx > diagThreshold) add(ChevronDirection.RIGHT)
                        }
                    }

                    var currentDirs = detectDirs(down.position)
                    activeDirs = currentDirs
                    currentDirs.forEach { latestOnPress(specFor(it)) }

                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Main)
                        val ch = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!ch.pressed) {
                            ch.consume()
                            break
                        }
                        val nextDirs = detectDirs(ch.position)
                        if (nextDirs != currentDirs) {
                            (currentDirs - nextDirs).forEach { latestOnRelease(specFor(it)) }
                            (nextDirs - currentDirs).forEach { latestOnPress(specFor(it)) }
                            currentDirs = nextDirs
                            activeDirs = nextDirs
                        }
                        ch.consume()
                    }

                    currentDirs.forEach { latestOnRelease(specFor(it)) }
                    activeDirs = emptySet()
                }
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = this.size.width
            val h = this.size.height
            val arm = w * 0.36f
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

            val baseFill = if (isGamehubStyle) Color(0x55202533) else IdleFillColor
            val borderCol = if (isGamehubStyle) Color(0x99DCDFE6) else OutlineColor.copy(alpha = 0.9f)
            drawPath(crossPath, baseFill)

            // Active arm highlights for smooth swipe feedback
            val highlight = Color.White.copy(alpha = if (isGamehubStyle) 0.42f else 0.36f)
            if (activeDirs.contains(ChevronDirection.UP)) {
                drawRect(highlight, topLeft = Offset(left, 0f), size = Size(arm, top + 6f))
            }
            if (activeDirs.contains(ChevronDirection.DOWN)) {
                drawRect(highlight, topLeft = Offset(left, bottom - 6f), size = Size(arm, h - bottom + 6f))
            }
            if (activeDirs.contains(ChevronDirection.LEFT)) {
                drawRect(highlight, topLeft = Offset(0f, top), size = Size(left + 6f, arm))
            }
            if (activeDirs.contains(ChevronDirection.RIGHT)) {
                drawRect(highlight, topLeft = Offset(right - 6f, top), size = Size(w - right + 6f, arm))
            }

            drawPath(crossPath, borderCol, style = Stroke(width = 1.6.dp.toPx(), join = StrokeJoin.Round))

            // Center pivot circle
            drawCircle(
                color = if (activeDirs.isEmpty()) borderCol.copy(alpha = 0.35f) else Color.White.copy(alpha = 0.7f),
                radius = arm * 0.24f,
                center = Offset(w / 2f, h / 2f),
                style = Stroke(width = 1.2.dp.toPx())
            )

            // Crisp directional chevron arrows on each arm
            val arrowLen = arm * 0.26f
            val stroke = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            val upColor = if (activeDirs.contains(ChevronDirection.UP)) Color.White else GlyphColor.copy(alpha = 0.85f)
            val downColor = if (activeDirs.contains(ChevronDirection.DOWN)) Color.White else GlyphColor.copy(alpha = 0.85f)
            val leftColor = if (activeDirs.contains(ChevronDirection.LEFT)) Color.White else GlyphColor.copy(alpha = 0.85f)
            val rightColor = if (activeDirs.contains(ChevronDirection.RIGHT)) Color.White else GlyphColor.copy(alpha = 0.85f)

            // UP arrow
            drawPath(
                Path().apply {
                    moveTo(w / 2f - arrowLen, top * 0.62f)
                    lineTo(w / 2f, top * 0.30f)
                    lineTo(w / 2f + arrowLen, top * 0.62f)
                },
                upColor, style = stroke
            )
            // DOWN arrow
            drawPath(
                Path().apply {
                    moveTo(w / 2f - arrowLen, bottom + (h - bottom) * 0.38f)
                    lineTo(w / 2f, bottom + (h - bottom) * 0.70f)
                    lineTo(w / 2f + arrowLen, bottom + (h - bottom) * 0.38f)
                },
                downColor, style = stroke
            )
            // LEFT arrow
            drawPath(
                Path().apply {
                    moveTo(left * 0.62f, h / 2f - arrowLen)
                    lineTo(left * 0.30f, h / 2f)
                    lineTo(left * 0.62f, h / 2f + arrowLen)
                },
                leftColor, style = stroke
            )
            // RIGHT arrow
            drawPath(
                Path().apply {
                    moveTo(right + (w - right) * 0.38f, h / 2f - arrowLen)
                    lineTo(right + (w - right) * 0.70f, h / 2f)
                    lineTo(right + (w - right) * 0.38f, h / 2f + arrowLen)
                },
                rightColor, style = stroke
            )
        }
    }
}

