package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.draw.clip
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.model.ButtonId
import com.example.model.ControlShape
import com.example.model.GamepadLayoutAdjustment
import kotlin.math.roundToInt

/**
 * Full button/stick customizer for Xbox, PlayStation, and Switch modes:
 * change icon shape (Circle, Pill, Rounded, Square, Hexagon), size, width ratio,
 * and optional custom label—safe inside both StudioScreen and OverlayControllerService.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GamepadButtonEditorPanel(
    buttonId: ButtonId,
    defaultLabel: String,
    defaultShape: ControlShape,
    adjustment: GamepadLayoutAdjustment,
    onUpdate: (GamepadLayoutAdjustment) -> Unit,
    onReset: () -> Unit,
    onDismiss: () -> Unit,
    allowTextEditing: Boolean = true,
    modifier: Modifier = Modifier
) {
    val isStick = buttonId == ButtonId.LEFT_STICK || buttonId == ButtonId.RIGHT_STICK
    var labelText by remember(buttonId, adjustment.customLabel) {
        mutableStateOf(adjustment.customLabel ?: "")
    }
    val activeShape = adjustment.shape ?: defaultShape

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = Color(0xF514171F),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)),
        modifier = modifier
            .fillMaxWidth()
            .heightIn(max = 460.dp)
    ) {
        Column(
            modifier = Modifier
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Customize $defaultLabel",
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White,
                    fontWeight = FontWeight.Bold
                )
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = "Close editor", tint = Color.White)
                }
            }

            if (!isStick) {
                val previewShape = activeShape.toComposeShape()
                val previewH = (44f * adjustment.sizeScale).coerceIn(34f, 64f).dp
                val previewW = (previewH * adjustment.widthRatio).coerceAtMost(180.dp)
                val previewLabel = adjustment.customLabel?.takeIf { it.isNotBlank() } ?: defaultLabel
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(width = previewW, height = previewH)
                            .clip(previewShape)
                            .background(Color(0x400E0F12))
                            .border(1.5.dp, Color(0xFFD0D4DC), previewShape)
                    ) {
                        Text(
                            text = previewLabel,
                            color = Color.White,
                            fontSize = if (previewLabel.length >= 5) 11.sp else 13.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1
                        )
                    }
                }

                Text(
                    text = "Button Shape",
                    color = Color(0xFFFFD180),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ControlShape.entries.forEach { shape ->
                        FilterChip(
                            selected = activeShape == shape,
                            onClick = { onUpdate(adjustment.copy(shape = shape)) },
                            label = { Text(shape.displayName, fontSize = 11.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = Color(0xFFFF8F00),
                                selectedLabelColor = Color.Black
                            ),
                            modifier = Modifier.testTag("shape_chip_${shape.name.lowercase()}")
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Size", color = Color.White, fontSize = 13.sp)
                Text("${(adjustment.sizeScale * 100).roundToInt()}%", color = Color(0xFFFFD180), fontSize = 13.sp)
            }
            Slider(
                value = adjustment.sizeScale,
                onValueChange = { onUpdate(adjustment.copy(sizeScale = it)) },
                valueRange = 0.6f..1.8f
            )

            if (!isStick) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Width", color = Color.White, fontSize = 13.sp)
                    Text("${String.format("%.1f", adjustment.widthRatio)}x", color = Color(0xFFFFD180), fontSize = 13.sp)
                }
                Slider(
                    value = adjustment.widthRatio,
                    onValueChange = { onUpdate(adjustment.copy(widthRatio = it)) },
                    valueRange = 0.8f..2.5f
                )
            }

            if (allowTextEditing && !isStick) {
                OutlinedTextField(
                    value = labelText,
                    onValueChange = { next ->
                        labelText = next.take(10)
                        onUpdate(adjustment.copy(customLabel = labelText.ifBlank { null }))
                    },
                    label = { Text("Custom Label (optional)") },
                    placeholder = { Text(defaultLabel) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("gamepad_custom_label_input")
                )
            }

            Spacer(modifier = Modifier.height(2.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        labelText = ""
                        onReset()
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = null)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Reset")
                }
                Button(
                    onClick = onDismiss,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("gamepad_editor_done_button")
                ) {
                    Text("Done")
                }
            }
        }
    }
}

/**
 * Dialog for saving the active layout (any of the 5 modes) under a user-chosen name.
 */
@Composable
fun SaveLayoutDialog(
    defaultName: String,
    onSave: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf(defaultName) }
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = Color(0xF514171F),
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.2f))
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Save Custom Layout",
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White,
                    fontWeight = FontWeight.Bold
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(32) },
                    label = { Text("Layout Name") },
                    placeholder = { Text("e.g., FPS Claw, Racing") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("save_layout_name_input")
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Cancel")
                    }
                    Button(
                        onClick = {
                            onSave(name)
                            onDismiss()
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("save_layout_confirm_button")
                    ) {
                        Text("Save")
                    }
                }
            }
        }
    }
}
