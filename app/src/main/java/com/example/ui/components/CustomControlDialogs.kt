package com.example.ui.components

import android.view.KeyEvent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.model.ControlActionType
import com.example.model.ControlShape
import com.example.model.CustomControlItem
import com.example.model.DirectionalStyle
import com.example.model.KeyOption
import com.example.model.KeyboardCatalog

/**
 * Keyboard & Mouse Control Builder Dialog opened by the Keyboard icon.
 * Allows adding every keyboard key, mouse clicks/scroll, WASD (as Stick / D-Pad / Buttons),
 * Arrows, Look Stick, or loading the PC preset.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun KeyboardBuilderDialog(
    onAddControl: (CustomControlItem) -> Unit,
    onLoadPcPreset: () -> Unit,
    onClearAll: () -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        KeyboardBuilderPanel(
            onAddControl = onAddControl,
            onLoadPcPreset = onLoadPcPreset,
            onClearAll = onClearAll,
            onDismiss = onDismiss
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun KeyboardBuilderPanel(
    onAddControl: (CustomControlItem) -> Unit,
    onLoadPcPreset: () -> Unit,
    onClearAll: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedCategory by remember { mutableStateOf("Quick") }
    val tabs = listOf("Quick") + KeyboardCatalog.categories

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = Color(0xF514171F),
        border = androidx.compose.foundation.BorderStroke(1.dp, Color.White.copy(alpha = 0.2f)),
        modifier = modifier
            .fillMaxWidth()
            .heightIn(max = 520.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Add Keyboard & Mouse Control",
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White,
                    fontWeight = FontWeight.Bold
                )
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = "Close", tint = Color.White)
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                tabs.forEach { tab ->
                    FilterChip(
                        selected = selectedCategory == tab,
                        onClick = { selectedCategory = tab },
                        label = { Text(tab, fontSize = 11.sp) }
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Column(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (selectedCategory == "Quick") {
                    Text("Directional & Sticks", color = Color(0xFFFFD180), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        QuickAddChip("WASD Stick") {
                            onAddControl(
                                CustomControlItem(
                                    label = "WASD",
                                    actionType = ControlActionType.WASD_GROUP,
                                    xFrac = 0.16f,
                                    yFrac = 0.72f,
                                    sizeDp = 122f,
                                    directionalStyle = DirectionalStyle.STICK
                                )
                            )
                        }
                        QuickAddChip("WASD D-Pad") {
                            onAddControl(
                                CustomControlItem(
                                    label = "WASD",
                                    actionType = ControlActionType.WASD_GROUP,
                                    xFrac = 0.16f,
                                    yFrac = 0.72f,
                                    sizeDp = 118f,
                                    directionalStyle = DirectionalStyle.DPAD_CROSS
                                )
                            )
                        }
                        QuickAddChip("WASD Buttons") {
                            onAddControl(
                                CustomControlItem(
                                    label = "WASD",
                                    actionType = ControlActionType.WASD_GROUP,
                                    xFrac = 0.16f,
                                    yFrac = 0.72f,
                                    sizeDp = 120f,
                                    directionalStyle = DirectionalStyle.BUTTONS
                                )
                            )
                        }
                        QuickAddChip("Arrow D-Pad") {
                            onAddControl(
                                CustomControlItem(
                                    label = "Arrows",
                                    actionType = ControlActionType.ARROW_GROUP,
                                    xFrac = 0.82f,
                                    yFrac = 0.72f,
                                    sizeDp = 114f,
                                    directionalStyle = DirectionalStyle.DPAD_CROSS
                                )
                            )
                        }
                        QuickAddChip("Look Stick") {
                            onAddControl(
                                CustomControlItem(
                                    label = "LOOK",
                                    actionType = ControlActionType.LOOK_STICK,
                                    xFrac = 0.80f,
                                    yFrac = 0.72f,
                                    sizeDp = 122f,
                                    directionalStyle = DirectionalStyle.STICK
                                )
                            )
                        }
                    }

                    Text("Mouse Clicks & Scroll", color = Color(0xFFFFD180), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(
                            Triple("LMB", ControlActionType.MOUSE_LEFT, 1),
                            Triple("RMB", ControlActionType.MOUSE_RIGHT, 2),
                            Triple("MMB", ControlActionType.MOUSE_MIDDLE, 3),
                            Triple("SCR ↑", ControlActionType.MOUSE_SCROLL_UP, 4),
                            Triple("SCR ↓", ControlActionType.MOUSE_SCROLL_DOWN, 5)
                        ).forEach { (label, type, code) ->
                            QuickAddChip(label) {
                                onAddControl(
                                    CustomControlItem(
                                        label = label,
                                        actionType = type,
                                        keyCode = code,
                                        xFrac = 0.78f,
                                        yFrac = 0.42f,
                                        sizeDp = 50f,
                                        widthRatio = 1.25f,
                                        shape = ControlShape.PILL
                                    )
                                )
                            }
                        }
                    }

                    Text("Presets", color = Color(0xFFFFD180), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { onLoadPcPreset(); onDismiss() }) {
                            Text("Load PC Preset", fontSize = 12.sp)
                        }
                        OutlinedButton(onClick = { onClearAll(); onDismiss() }) {
                            Text("Blank (Mouse Only)", fontSize = 12.sp, color = Color(0xFFFF8A80))
                        }
                    }
                } else {
                    val keys = remember(selectedCategory) {
                        KeyboardCatalog.allKeys.filter { it.category == selectedCategory }
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        keys.forEach { option ->
                            QuickAddChip(option.label) {
                                val shape = if (option.label.length > 2) ControlShape.ROUNDED_RECT else ControlShape.CIRCLE
                                val widthRatio = if (option.label.length > 2) 1.45f else 1f
                                onAddControl(
                                    CustomControlItem(
                                        label = option.label,
                                        actionType = option.actionType,
                                        keyCode = option.keyCode,
                                        xFrac = 0.5f,
                                        yFrac = 0.48f,
                                        sizeDp = 48f,
                                        widthRatio = widthRatio,
                                        shape = shape
                                    )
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
private fun QuickAddChip(label: String, onClick: () -> Unit) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .height(40.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xFF232834))
            .border(1.dp, Color.White.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp)
    ) {
        Text(label, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Medium)
    }
}

/**
 * Dialog to customize ANY placed button or directional control: label, action/key,
 * shape, size, width ratio, directional style (Stick / D-Pad / Buttons), duplicate, or delete.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ButtonEditorDialog(
    item: CustomControlItem,
    onSave: (CustomControlItem) -> Unit,
    onDuplicate: (CustomControlItem) -> Unit,
    onDelete: (String) -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        ButtonEditorPanel(
            item = item,
            onSave = onSave,
            onDuplicate = onDuplicate,
            onDelete = onDelete,
            onDismiss = onDismiss,
            allowTextEditing = true
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ButtonEditorPanel(
    item: CustomControlItem,
    onSave: (CustomControlItem) -> Unit,
    onDuplicate: (CustomControlItem) -> Unit,
    onDelete: (String) -> Unit,
    onDismiss: () -> Unit,
    allowTextEditing: Boolean = true,
    modifier: Modifier = Modifier
) {
    var label by remember(item.id) { mutableStateOf(item.label) }
    var actionType by remember(item.id) { mutableStateOf(item.actionType) }
    var keyCode by remember(item.id) { mutableStateOf(item.keyCode) }
    var shape by remember(item.id) { mutableStateOf(item.shape) }
    var sizeDp by remember(item.id) { mutableStateOf(item.sizeDp) }
    var widthRatio by remember(item.id) { mutableStateOf(item.widthRatio) }
    var directionalStyle by remember(item.id) { mutableStateOf(item.directionalStyle) }
    var showKeyPicker by remember { mutableStateOf(false) }

    val isDirectional = actionType == ControlActionType.WASD_GROUP ||
        actionType == ControlActionType.ARROW_GROUP

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = Color(0xF514171F),
        border = androidx.compose.foundation.BorderStroke(1.dp, Color.White.copy(alpha = 0.2f)),
        modifier = modifier
            .fillMaxWidth()
            .heightIn(max = 540.dp)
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
                    text = "Customize Button",
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White,
                    fontWeight = FontWeight.Bold
                )
                Row {
                    IconButton(onClick = {
                        onDuplicate(
                            item.copy(
                                id = java.util.UUID.randomUUID().toString(),
                                xFrac = (item.xFrac + 0.06f).coerceAtMost(0.95f),
                                yFrac = (item.yFrac + 0.06f).coerceAtMost(0.92f)
                            )
                        )
                        onDismiss()
                    }) {
                        Icon(Icons.Default.ContentCopy, contentDescription = "Duplicate", tint = Color.White)
                    }
                    IconButton(onClick = { onDelete(item.id); onDismiss() }) {
                        Icon(Icons.Default.Delete, contentDescription = "Delete", tint = Color(0xFFFF5252))
                    }
                }
            }

            if (allowTextEditing) {
                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it.take(8) },
                    label = { Text("Label") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            if (isDirectional) {
                Text("Style (Stick / D-Pad / Buttons)", color = Color(0xFFFFD180), fontSize = 12.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    DirectionalStyle.entries.forEach { st ->
                        FilterChip(
                            selected = directionalStyle == st,
                            onClick = { directionalStyle = st },
                            label = { Text(st.displayName, fontSize = 11.sp) }
                        )
                    }
                }
            } else {
                Text("Shape", color = Color(0xFFFFD180), fontSize = 12.sp)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ControlShape.entries.forEach { sh ->
                        FilterChip(
                            selected = shape == sh,
                            onClick = { shape = sh },
                            label = { Text(sh.displayName, fontSize = 11.sp) }
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Action: $label (${actionType.name.replace('_', ' ')})",
                        color = Color.White,
                        fontSize = 12.sp
                    )
                    OutlinedButton(onClick = { showKeyPicker = !showKeyPicker }) {
                        Text(if (showKeyPicker) "Hide Keys" else "Pick Key", fontSize = 11.sp)
                    }
                }

                if (showKeyPicker) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 180.dp)
                            .verticalScroll(rememberScrollState())
                    ) {
                        KeyboardCatalog.allKeys.forEach { opt ->
                            QuickAddChip(opt.label) {
                                label = opt.label
                                actionType = opt.actionType
                                keyCode = opt.keyCode
                                showKeyPicker = false
                            }
                        }
                    }
                }
            }

            Text("Size: ${sizeDp.toInt()} dp", color = Color.White, fontSize = 12.sp)
            Slider(
                value = sizeDp,
                onValueChange = { sizeDp = it },
                valueRange = if (isDirectional) 80f..180f else 34f..110f
            )

            if (!isDirectional && shape != ControlShape.CIRCLE && shape != ControlShape.SQUARE && shape != ControlShape.HEXAGON) {
                Text("Width Ratio: ${String.format("%.1f", widthRatio)}x", color = Color.White, fontSize = 12.sp)
                Slider(
                    value = widthRatio,
                    onValueChange = { widthRatio = it },
                    valueRange = 1.0f..2.6f
                )
            }

            Spacer(modifier = Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                OutlinedButton(onClick = onDismiss) {
                    Text("Cancel")
                }
                Spacer(modifier = Modifier.width(8.dp))
                Button(
                    onClick = {
                        onSave(
                            item.copy(
                                label = label.ifBlank { "KEY" },
                                actionType = actionType,
                                keyCode = keyCode,
                                shape = shape,
                                sizeDp = sizeDp,
                                widthRatio = widthRatio,
                                directionalStyle = directionalStyle
                            )
                        )
                        onDismiss()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                ) {
                    Text("Save")
                }
            }
        }
    }
}

/**
 * Simple picker dialog to choose the target button/key for AFK Auto-Spam.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AfkKeyPickerDialog(
    onSelect: (KeyOption) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedCategory by remember { mutableStateOf("Gamepad") }
    val categories = listOf("Gamepad", "Letters", "Numbers", "Mouse", "System", "Function")

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = Color(0xF514171F),
            border = androidx.compose.foundation.BorderStroke(1.dp, Color.White.copy(alpha = 0.2f)),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 460.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = "Pick AFK Spam Button",
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    categories.forEach { cat ->
                        FilterChip(
                            selected = selectedCategory == cat,
                            onClick = { selectedCategory = cat },
                            label = { Text(cat, fontSize = 11.sp) }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.verticalScroll(rememberScrollState())
                ) {
                    KeyboardCatalog.allKeys
                        .filter { it.category == selectedCategory && it.actionType != ControlActionType.NONE }
                        .forEach { opt ->
                            QuickAddChip(opt.label) {
                                onSelect(opt)
                                onDismiss()
                            }
                        }
                }
            }
        }
    }
}
