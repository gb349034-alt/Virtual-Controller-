package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.ButtonSpec
import com.example.model.ControlShape
import com.example.model.FaceGlyph
import kotlin.math.hypot
import kotlin.math.min

/**
 * Custom rounded slanted shoulder wing shapes matching the Gamehub Emulator Style screenshot:
 *  - LT: top-left sloped inward
 *  - LB: bottom-left sloped inward
 *  - RT: top-right sloped inward
 *  - RB: bottom-right sloped inward
 */
internal fun gamehubWingShape(isLeft: Boolean, isTop: Boolean): Shape = GenericShape { size, _ ->
    val w = size.width
    val h = size.height
    val slant = (w * 0.21f).coerceAtMost(h * 0.52f)
    val r = (h * 0.24f).coerceAtLeast(6f)

    val tlX = if (isLeft && isTop) slant else 0f
    val trX = if (!isLeft && isTop) w - slant else w
    val brX = if (!isLeft && !isTop) w - slant else w
    val blX = if (isLeft && !isTop) slant else 0f

    // Build clockwise polygon with smooth rounded corners
    val pts = listOf(
        Offset(tlX, 0f),
        Offset(trX, 0f),
        Offset(brX, h),
        Offset(blX, h)
    )
    for (i in pts.indices) {
        val prev = pts[(i + pts.size - 1) % pts.size]
        val curr = pts[i]
        val next = pts[(i + 1) % pts.size]
        val v1 = prev - curr
        val v2 = next - curr
        val l1 = hypot(v1.x, v1.y).coerceAtLeast(1f)
        val l2 = hypot(v2.x, v2.y).coerceAtLeast(1f)
        val cr = minOf(r, l1 * 0.42f, l2 * 0.42f)
        val p1 = Offset(curr.x + v1.x / l1 * cr, curr.y + v1.y / l1 * cr)
        val p2 = Offset(curr.x + v2.x / l2 * cr, curr.y + v2.y / l2 * cr)
        if (i == 0) moveTo(p1.x, p1.y) else lineTo(p1.x, p1.y)
        quadraticTo(curr.x, curr.y, p2.x, p2.y)
    }
    close()
}

/**
 * Rounded home-plate arrow tile matching the Gamehub Emulator Style D-Pad.
 */
internal fun gamehubDpadTileShape(direction: ChevronDirection): Shape = GenericShape { size, _ ->
    val w = size.width
    val h = size.height
    val r = (min(w, h) * 0.14f).coerceAtLeast(3f)

    // Points oriented clockwise; tip points toward center of D-Pad cross
    val pts = when (direction) {
        ChevronDirection.UP -> listOf(
            Offset(w * 0.08f, 0f),
            Offset(w * 0.92f, 0f),
            Offset(w * 0.92f, h * 0.66f),
            Offset(w * 0.50f, h),
            Offset(w * 0.08f, h * 0.66f)
        )
        ChevronDirection.DOWN -> listOf(
            Offset(w * 0.50f, 0f),
            Offset(w * 0.92f, h * 0.34f),
            Offset(w * 0.92f, h),
            Offset(w * 0.08f, h),
            Offset(w * 0.08f, h * 0.34f)
        )
        ChevronDirection.LEFT -> listOf(
            Offset(0f, h * 0.08f),
            Offset(w * 0.66f, h * 0.08f),
            Offset(w, h * 0.50f),
            Offset(w * 0.66f, h * 0.92f),
            Offset(0f, h * 0.92f)
        )
        ChevronDirection.RIGHT -> listOf(
            Offset(0f, h * 0.50f),
            Offset(w * 0.34f, h * 0.08f),
            Offset(w, h * 0.08f),
            Offset(w, h * 0.92f),
            Offset(w * 0.34f, h * 0.92f)
        )
    }

    for (i in pts.indices) {
        val prev = pts[(i + pts.size - 1) % pts.size]
        val curr = pts[i]
        val next = pts[(i + 1) % pts.size]
        val v1 = prev - curr
        val v2 = next - curr
        val l1 = hypot(v1.x, v1.y).coerceAtLeast(1f)
        val l2 = hypot(v2.x, v2.y).coerceAtLeast(1f)
        val cr = minOf(r, l1 * 0.35f, l2 * 0.35f)
        val p1 = Offset(curr.x + v1.x / l1 * cr, curr.y + v1.y / l1 * cr)
        val p2 = Offset(curr.x + v2.x / l2 * cr, curr.y + v2.y / l2 * cr)
        if (i == 0) moveTo(p1.x, p1.y) else lineTo(p1.x, p1.y)
        quadraticTo(curr.x, curr.y, p2.x, p2.y)
    }
    close()
}

internal val GamehubWingLtShape: Shape = gamehubWingShape(isLeft = true, isTop = true)
internal val GamehubWingLbShape: Shape = gamehubWingShape(isLeft = true, isTop = false)
internal val GamehubWingRtShape: Shape = gamehubWingShape(isLeft = false, isTop = true)
internal val GamehubWingRbShape: Shape = gamehubWingShape(isLeft = false, isTop = false)
internal val GamehubDpadTileUpShape: Shape = gamehubDpadTileShape(ChevronDirection.UP)

private val GhBorderIdle = Color(0x66DCDFE6)
private val GhBorderPressed = Color(0xFFFFFFFF)

/**
 * Smoked dark glass brush with subtle inner bottom/edge frosted glow matching Gamehub.
 */
internal fun gamehubGlassBrush(pressed: Boolean, widthPx: Float, heightPx: Float): Brush {
    if (pressed) {
        return Brush.verticalGradient(
            colors = listOf(Color(0x99FFFFFF), Color(0x66D0D4DC), Color(0xAAFFFFFF)),
            startY = 0f,
            endY = heightPx
        )
    }
    return Brush.verticalGradient(
        0.0f to Color(0x30C8CDD6),
        0.22f to Color(0x68101216),
        0.78f to Color(0x780B0C10),
        1.0f to Color(0x4AD4D9E2),
        startY = 0f,
        endY = heightPx
    )
}

internal fun gamehubRadialGlassBrush(pressed: Boolean, radiusPx: Float): Brush {
    if (pressed) {
        return Brush.radialGradient(
            colors = listOf(Color(0x88FFFFFF), Color(0xAAECEFF4)),
            radius = radiusPx.coerceAtLeast(1f)
        )
    }
    return Brush.radialGradient(
        0.0f to Color(0x6007080A),
        0.58f to Color(0x640D0F14),
        0.84f to Color(0x448E94A0),
        1.0f to Color(0x52D8DCE4),
        radius = radiusPx.coerceAtLeast(1f)
    )
}

enum class GamehubSpecialGlyph { NONE, VIEW_SQUARES, MENU_LINES }

@Composable
internal fun GamehubFrostedButton(
    spec: ButtonSpec,
    width: Dp,
    height: Dp,
    defaultShape: Shape,
    shapeOverride: ControlShape? = null,
    customLabel: String? = null,
    fontSize: TextUnit = 14.sp,
    useRadialGlow: Boolean = false,
    specialGlyph: GamehubSpecialGlyph = GamehubSpecialGlyph.NONE,
    onPress: () -> Unit,
    onRelease: () -> Unit,
    modifier: Modifier = Modifier
) {
    var pressed by remember { mutableStateOf(false) }
    val composeShape = shapeOverride?.toComposeShape() ?: defaultShape
    val displayLabel = customLabel?.takeIf { it.isNotBlank() }
    val density = LocalDensity.current
    val widthPx = with(density) { width.toPx() }.coerceAtLeast(1f)
    val heightPx = with(density) { height.toPx() }.coerceAtLeast(1f)

    val fillBrush = remember(pressed, useRadialGlow, widthPx, heightPx) {
        if (useRadialGlow) {
            gamehubRadialGlassBrush(pressed, maxOf(widthPx, heightPx) * 0.56f)
        } else {
            gamehubGlassBrush(pressed, widthPx, heightPx)
        }
    }

    val adaptiveFontSp = remember(displayLabel, spec.label, fontSize) {
        val text = displayLabel ?: spec.label
        when {
            text.length >= 6 -> (fontSize.value * 0.65f).coerceAtLeast(8.5f).sp
            text.length >= 4 -> (fontSize.value * 0.80f).coerceAtLeast(9.5f).sp
            else -> fontSize
        }
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .width(width.coerceAtLeast(48.dp))
            .height(height.coerceAtLeast(40.dp))
            .clip(composeShape)
            .background(fillBrush)
            .border(
                width = if (pressed) 1.75.dp else 1.15.dp,
                color = if (pressed) GhBorderPressed else GhBorderIdle,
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
        when {
            displayLabel != null -> {
                Text(
                    text = displayLabel,
                    color = Color.White,
                    fontSize = adaptiveFontSp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
            }
            specialGlyph == GamehubSpecialGlyph.VIEW_SQUARES -> {
                Canvas(modifier = Modifier.size(minOf(width, height) * 0.48f)) {
                    val s = min(size.width, size.height)
                    val stroke = Stroke(width = 1.9.dp.toPx(), join = StrokeJoin.Round)
                    val sq = s * 0.62f
                    // Back rectangle (top-left)
                    drawRect(
                        color = Color.White,
                        topLeft = Offset(s * 0.08f, s * 0.08f),
                        size = Size(sq, sq),
                        style = stroke
                    )
                    // Front filled mask + crisp border (bottom-right)
                    drawRect(
                        color = Color(0xFF101216),
                        topLeft = Offset(s * 0.30f, s * 0.30f),
                        size = Size(sq, sq)
                    )
                    drawRect(
                        color = Color.White,
                        topLeft = Offset(s * 0.30f, s * 0.30f),
                        size = Size(sq, sq),
                        style = stroke
                    )
                }
            }
            specialGlyph == GamehubSpecialGlyph.MENU_LINES -> {
                Canvas(modifier = Modifier.size(minOf(width, height) * 0.48f)) {
                    val w = size.width
                    val h = size.height
                    val strokeW = 2.1.dp.toPx()
                    listOf(0.22f, 0.50f, 0.78f).forEach { yFrac ->
                        drawLine(
                            color = Color.White,
                            start = Offset(w * 0.06f, h * yFrac),
                            end = Offset(w * 0.94f, h * yFrac),
                            strokeWidth = strokeW,
                            cap = StrokeCap.Round
                        )
                    }
                }
            }
            spec.glyph != FaceGlyph.TEXT -> {
                GamehubPlayStationGlyph(
                    glyph = spec.glyph,
                    modifier = Modifier.size(minOf(width, height) * 0.38f)
                )
            }
            else -> {
                Text(
                    text = spec.label,
                    color = Color.White,
                    fontSize = adaptiveFontSp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun GamehubPlayStationGlyph(
    glyph: FaceGlyph,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val stroke = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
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
                drawPath(path, Color.White, style = stroke)
            }
            FaceGlyph.PS_CIRCLE -> {
                drawCircle(Color.White, radius = (min(w, h) / 2f) - pad, style = stroke)
            }
            FaceGlyph.PS_CROSS -> {
                drawLine(Color.White, Offset(pad, pad), Offset(w - pad, h - pad), strokeWidth = 2.2.dp.toPx(), cap = StrokeCap.Round)
                drawLine(Color.White, Offset(w - pad, pad), Offset(pad, h - pad), strokeWidth = 2.2.dp.toPx(), cap = StrokeCap.Round)
            }
            FaceGlyph.PS_SQUARE -> {
                drawRect(Color.White, topLeft = Offset(pad, pad), size = Size(w - pad * 2f, h - pad * 2f), style = stroke)
            }
            FaceGlyph.TEXT -> Unit
        }
    }
}

@Composable
internal fun GamehubDpadButton(
    spec: ButtonSpec,
    direction: ChevronDirection,
    width: Dp,
    height: Dp,
    shapeOverride: ControlShape? = null,
    customLabel: String? = null,
    onPress: () -> Unit,
    onRelease: () -> Unit,
    modifier: Modifier = Modifier
) {
    var pressed by remember { mutableStateOf(false) }
    val composeShape = shapeOverride?.toComposeShape() ?: gamehubDpadTileShape(direction)
    val displayLabel = customLabel?.takeIf { it.isNotBlank() }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .width(width)
            .height(height)
            .clip(composeShape)
            .background(
                if (pressed) Color(0x88FFFFFF) else Color(0x52111318)
            )
            .border(
                width = if (pressed) 1.75.dp else 1.2.dp,
                color = if (pressed) Color.White else Color(0x709EA4B0),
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
                color = Color.White,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1
            )
        }
    }
}

/**
 * Smooth Gamehub Emulator Style analog thumbstick:
 * feathered dark translucent outer disc with luminous frosted rim gradient + smooth
 * matte light-gray thumbstick cap (no dots).
 */
@Composable
internal fun GamehubAnalogJoystick(
    outerSize: Dp,
    contentDesc: String,
    testTagName: String,
    onMove: (x: Float, y: Float) -> Unit,
    onRelease: () -> Unit,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val outerPx = with(density) { outerSize.toPx() }
    val capRatio = 0.39f
    val maxTravelPx = outerPx * (1f - capRatio) * 0.48f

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
            val capRadius = outerRadius * capRatio

            // Feathered soft outer glass disc (deep center fading to soft frosted gray edge)
            drawCircle(
                brush = Brush.radialGradient(
                    0.0f to Color(0x88080A0D),
                    0.48f to Color(0x66161920),
                    0.82f to if (active) Color(0x72C4CAD4) else Color(0x4CB0B5BF),
                    1.0f to if (active) Color(0x90ECEFF4) else Color(0x60C8CDD6),
                    center = center,
                    radius = outerRadius
                ),
                radius = outerRadius,
                center = center
            )

            // Very soft thin rim highlight
            drawCircle(
                color = if (active) Color(0xCCFFFFFF) else Color(0x44DCDFE6),
                radius = outerRadius - 0.8.dp.toPx(),
                center = center,
                style = Stroke(width = if (active) 1.5.dp.toPx() else 1.dp.toPx())
            )

            // Smooth matte light-gray thumbstick cap with subtle top lighting (no dots)
            val capCenter = center + knobOffset
            drawCircle(
                brush = Brush.radialGradient(
                    colors = if (active) {
                        listOf(Color(0xFFC8CDD6), Color(0xFF9EA4B0))
                    } else {
                        listOf(Color(0xFFA0A5AE), Color(0xFF7B8089))
                    },
                    center = Offset(capCenter.x, capCenter.y - capRadius * 0.2f),
                    radius = capRadius * 1.15f
                ),
                radius = capRadius,
                center = capCenter
            )
            // Subtle crisp bezel ring around thumb cap
            drawCircle(
                color = if (active) Color(0xFFEAECEF) else Color(0x55FFFFFF),
                radius = capRadius - 0.6.dp.toPx(),
                center = capCenter,
                style = Stroke(width = 1.dp.toPx())
            )
        }
    }
}
