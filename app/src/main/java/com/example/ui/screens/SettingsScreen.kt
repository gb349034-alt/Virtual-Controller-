package com.example.ui.screens

import android.content.pm.PackageManager
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DoNotTouch
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.Gamepad
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Loop
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Style
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Badge
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.ButtonId
import com.example.model.ControllerUiStyle
import com.example.model.DpadMode
import com.example.ui.components.AfkKeyPickerDialog
import com.example.viewmodel.ControllerViewModel

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    viewModel: ControllerViewModel,
    onBack: () -> Unit,
    onOpenBrowser: () -> Unit
) {
    val context = LocalContext.current
    val settings by viewModel.settings.collectAsState()
    val macroState by viewModel.macroState.collectAsState()
    val geminiState by viewModel.geminiState.collectAsState()

    var showApiKey by remember { mutableStateOf(false) }
    var showAfkKeyPicker by remember { mutableStateOf(false) }
    var askQuestionText by remember { mutableStateOf("") }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("settings_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back to home"
                        )
                    }
                },
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.Settings,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Settings", fontWeight = FontWeight.Bold)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    titleContentColor = MaterialTheme.colorScheme.onSurface
                )
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // === 1. D-PAD STYLE (BUTTONS vs CONNECTED SWIPE) ===
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                shape = RoundedCornerShape(20.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Gamepad, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "D-Pad Style",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Text(
                        text = if (settings.dpadMode == DpadMode.CONNECTED_SWIPE) {
                            "Connected Swipe D-Pad: slide your thumb smoothly across one connected cross D-Pad with 8-way diagonals."
                        } else {
                            "Button D-Pad: 4 separate directional buttons for crisp individual taps."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilterChip(
                            selected = settings.dpadMode == DpadMode.BUTTONS,
                            onClick = { viewModel.setDpadMode(DpadMode.BUTTONS) },
                            label = { Text("Button D-Pad") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primary,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            modifier = Modifier.testTag("settings_dpad_buttons_chip")
                        )
                        FilterChip(
                            selected = settings.dpadMode == DpadMode.CONNECTED_SWIPE,
                            onClick = { viewModel.setDpadMode(DpadMode.CONNECTED_SWIPE) },
                            label = { Text("Connected Swipe D-Pad") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primary,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            modifier = Modifier.testTag("settings_dpad_swipe_chip")
                        )
                    }
                }
            }

            // === 2. DESKTOP SITE BROWSER & TAB FOCUS ===
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                shape = RoundedCornerShape(20.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Language, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Desktop Site Browser & TAB Focus",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Open Desktop Site Mode", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                            Text("Use desktop User-Agent & wide viewport by default", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(
                            checked = settings.desktopSiteMode,
                            onCheckedChange = { viewModel.setDesktopSiteMode(it) },
                            modifier = Modifier.testTag("settings_desktop_mode_switch")
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Show TAB Focus Button", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                            Text("Adds a quick TAB button on the controller bar to cycle focus", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(
                            checked = settings.enableTabButton,
                            onCheckedChange = { viewModel.setEnableTabButton(it) },
                            modifier = Modifier.testTag("settings_tab_button_switch")
                        )
                    }
                    OutlinedTextField(
                        value = settings.browserHomeUrl,
                        onValueChange = { viewModel.setBrowserHomeUrl(it) },
                        label = { Text("Browser Home URL") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_browser_url_input")
                    )
                    Button(
                        onClick = onOpenBrowser,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_open_browser_button")
                    ) {
                        Icon(Icons.Default.Language, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Open Desktop Browser")
                    }
                }
            }

            // === 3. MACRO / GESTURE LOOP RECORDER ===
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                shape = RoundedCornerShape(20.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Loop, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Gesture & Input Loop Recorder",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Badge(containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)) {
                            Text(
                                text = "${macroState.macros.size} Saved",
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Show REC & LOOP Buttons", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                            Text("Display macro recorder chips on full-screen and overlay controller", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(
                            checked = settings.enableMacroButton,
                            onCheckedChange = { viewModel.setEnableMacroButton(it) },
                            modifier = Modifier.testTag("settings_macro_button_switch")
                        )
                    }
                    Text(
                        text = macroState.statusText,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (macroState.isRecording) Color(0xFFFF5252) else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { viewModel.toggleMacroRecording() },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (macroState.isRecording) Color(0xFFD32F2F) else MaterialTheme.colorScheme.primary
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("settings_macro_record_button")
                        ) {
                            Icon(
                                if (macroState.isRecording) Icons.Default.Stop else Icons.Default.FiberManualRecord,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (macroState.isRecording) "Stop Rec (${macroState.recordedEventCount})" else "Record Inputs")
                        }
                        OutlinedButton(
                            onClick = {
                                if (macroState.isPlaying) {
                                    viewModel.stopMacroPlayback()
                                } else {
                                    viewModel.playSelectedMacro(loop = true)
                                }
                            },
                            enabled = macroState.isPlaying || macroState.macros.isNotEmpty(),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("settings_macro_play_loop_button")
                        ) {
                            Icon(
                                if (macroState.isPlaying) Icons.Default.Stop else Icons.Default.Loop,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (macroState.isPlaying) "Stop Loop" else "Play Loop")
                        }
                    }

                    if (macroState.macros.isNotEmpty()) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        macroState.macros.forEach { macro ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.7f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 12.dp, top = 6.dp, bottom = 6.dp, end = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(macro.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 1)
                                        Text(
                                            text = "${macro.events.size} events • ${macro.durationMs}ms",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    IconButton(
                                        onClick = { viewModel.playMacro(macro, loop = false) },
                                        modifier = Modifier.testTag("macro_play_once_${macro.id}")
                                    ) {
                                        Icon(Icons.Default.PlayArrow, contentDescription = "Play ${macro.name} once")
                                    }
                                    IconButton(
                                        onClick = { viewModel.playMacro(macro, loop = true) },
                                        modifier = Modifier.testTag("macro_loop_${macro.id}")
                                    ) {
                                        Icon(
                                            Icons.Default.Loop,
                                            contentDescription = "Loop ${macro.name}",
                                            tint = if (macro.loopEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    IconButton(
                                        onClick = { viewModel.deleteMacro(macro.id) },
                                        modifier = Modifier.testTag("macro_delete_${macro.id}")
                                    ) {
                                        Icon(
                                            Icons.Default.Delete,
                                            contentDescription = "Delete ${macro.name}",
                                            tint = MaterialTheme.colorScheme.error
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // === 4. GEMINI AI MODE (TAKE CONTROL, ASK WHAT TO DO & STOP — API KEY NOT INCLUDED) ===
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                shape = RoundedCornerShape(20.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.SmartToy, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Gemini AI Mode (Bring Your Own API Key)",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Text(
                        text = "API key is NOT included. Paste your own Gemini API key to let Gemini see your screen, play with Take Control, or tell you what to do next with Ask Gemini. Both modes have an instant Stop button.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Enable Gemini Mode Chips", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                            Text("Shows AI PLAY / ASK AI / STOP buttons on controller", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(
                            checked = settings.enableGeminiMode,
                            onCheckedChange = { viewModel.setEnableGeminiMode(it) },
                            modifier = Modifier.testTag("settings_gemini_enable_switch")
                        )
                    }
                    OutlinedTextField(
                        value = settings.geminiApiKey,
                        onValueChange = { viewModel.setGeminiApiKey(it) },
                        label = { Text("Your Gemini API Key (Not Included)") },
                        placeholder = { Text("AIza...") },
                        singleLine = true,
                        leadingIcon = { Icon(Icons.Default.Key, contentDescription = null) },
                        visualTransformation = if (showApiKey) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(
                                onClick = { showApiKey = !showApiKey },
                                modifier = Modifier.testTag("settings_gemini_key_visibility_button")
                            ) {
                                Icon(
                                    imageVector = if (showApiKey) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                    contentDescription = if (showApiKey) "Hide API key" else "Show API key"
                                )
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_gemini_api_key_input")
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Gemini Model (${geminiState.availableModels.size})",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        OutlinedButton(
                            onClick = { viewModel.fetchGeminiModels() },
                            enabled = !geminiState.isLoadingModels,
                            modifier = Modifier.testTag("settings_gemini_fetch_models_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = "Load all Gemini models from API",
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                if (geminiState.isLoadingModels) "Loading..." else "Load All Models",
                                fontSize = 11.sp
                            )
                        }
                    }
                    Text(
                        text = geminiState.modelsStatus,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = settings.geminiModel,
                        onValueChange = { viewModel.setGeminiModel(it) },
                        label = { Text("Selected / Custom Model ID") },
                        placeholder = { Text("e.g. gemini-3.5-flash") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_gemini_model_input")
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        geminiState.availableModels.forEach { option ->
                            FilterChip(
                                selected = settings.geminiModel.trim() == option.id,
                                onClick = { viewModel.setGeminiModel(option.id) },
                                label = { Text(option.displayName, fontSize = 11.sp, maxLines = 1) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primary,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                                ),
                                modifier = Modifier.testTag("settings_gemini_model_${option.id}")
                            )
                        }
                    }

                    OutlinedTextField(
                        value = settings.geminiPrompt,
                        onValueChange = { viewModel.setGeminiPrompt(it) },
                        label = { Text("Take Control Goal Prompt") },
                        placeholder = { Text("e.g. Play the game and avoid obstacles") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_gemini_prompt_input")
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Step Delay (lower = faster)", style = MaterialTheme.typography.bodySmall)
                        Text(
                            text = if (settings.geminiIntervalMs == 0) "Instant (0 ms)" else "${settings.geminiIntervalMs} ms",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Slider(
                        value = settings.geminiIntervalMs.toFloat().coerceIn(0f, 3000f),
                        onValueChange = { viewModel.setGeminiIntervalMs(it.toInt()) },
                        valueRange = 0f..3000f
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        listOf(
                            0 to "Instant (0ms)",
                            150 to "Fast (150ms)",
                            500 to "Normal (500ms)",
                            1500 to "Slow (1.5s)"
                        ).forEach { (ms, label) ->
                            FilterChip(
                                selected = settings.geminiIntervalMs == ms,
                                onClick = { viewModel.setGeminiIntervalMs(ms) },
                                label = { Text(label, fontSize = 11.sp) },
                                modifier = Modifier.testTag("settings_gemini_speed_$ms")
                            )
                        }
                    }

                    // Persistent AI Learning Memory
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.6f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "AI Learning Memory (${geminiState.learnedNotes.size})",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                if (geminiState.learnedNotes.isNotEmpty()) {
                                    OutlinedButton(
                                        onClick = { viewModel.clearGeminiMemory() },
                                        modifier = Modifier.testTag("settings_gemini_clear_memory_button")
                                    ) {
                                        Text("Clear Memory", fontSize = 11.sp)
                                    }
                                }
                            }
                            if (geminiState.learnedNotes.isEmpty()) {
                                Text(
                                    text = "As Gemini plays, it automatically remembers which moves change the screen and saves game rules here.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            } else {
                                geminiState.learnedNotes.takeLast(6).reversed().forEach { note ->
                                    Text(
                                        text = "• $note",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }

                    // Take Control + Stop buttons
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { viewModel.geminiTakeControl() },
                            enabled = !geminiState.isRunning,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("settings_gemini_take_control_button")
                        ) {
                            Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Take Control")
                        }
                        OutlinedButton(
                            onClick = { viewModel.geminiStopControl() },
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFFF5252)),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("settings_gemini_stop_button")
                        ) {
                            Icon(Icons.Default.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Stop")
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    // Ask Gemini What to Do + Stop button
                    Text(
                        text = "Ask Gemini What to Do",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    OutlinedTextField(
                        value = askQuestionText,
                        onValueChange = { askQuestionText = it },
                        label = { Text("Ask a question (optional)") },
                        placeholder = { Text("What should I do next on this screen?") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_gemini_ask_input")
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { viewModel.geminiAskWhatToDo(askQuestionText) },
                            enabled = !geminiState.isAsking,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("settings_gemini_ask_button")
                        ) {
                            Icon(Icons.Default.SmartToy, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (geminiState.isAsking) "Asking..." else "Ask Gemini")
                        }
                        OutlinedButton(
                            onClick = { viewModel.geminiStopAsk() },
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFFF5252)),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("settings_gemini_stop_ask_button")
                        ) {
                            Icon(Icons.Default.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Stop")
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = geminiState.status,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = when {
                                    geminiState.isRunning || geminiState.isAsking -> Color(0xFF00E676)
                                    geminiState.lastError != null -> Color(0xFFFF5252)
                                    else -> MaterialTheme.colorScheme.onSurface
                                }
                            )
                            if (geminiState.lastAction.isNotEmpty()) {
                                Text(
                                    text = "Last action: ${geminiState.lastAction}",
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                            if (geminiState.lastLatencyMs > 0L) {
                                Text(
                                    text = "Speed: ${geminiState.lastLatencyMs} ms/step • Screen changed: ${geminiState.lastScreenDeltaPct}%${if (geminiState.isStuck) " (stuck — switching strategy)" else ""}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (geminiState.isStuck) Color(0xFFFFB74D) else Color(0xFF00E676)
                                )
                            }
                            if (geminiState.lastReasoning.isNotEmpty()) {
                                Text(
                                    text = "Reason: ${geminiState.lastReasoning}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (geminiState.lastAdvice.isNotEmpty()) {
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "Gemini says:",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = geminiState.lastAdvice,
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                            geminiState.lastError?.let { err ->
                                Text(
                                    text = err,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color(0xFFFF5252)
                                )
                            }
                        }
                    }
                }
            }

            // === 5. CONTROLLER STYLE & DISPLAY ===
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                shape = RoundedCornerShape(20.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Style, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Controller Style & Display", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    }
                    Text(settings.uiStyle.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        ControllerUiStyle.entries.forEach { style ->
                            FilterChip(
                                selected = settings.uiStyle == style,
                                onClick = { viewModel.setUiStyle(style) },
                                label = { Text(style.displayName, maxLines = 1) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primary,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                                ),
                                modifier = Modifier.testTag("settings_style_chip_${style.name.lowercase()}")
                            )
                        }
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Opacity", style = MaterialTheme.typography.bodyMedium)
                        Text("${(settings.opacity * 100).toInt()}%", style = MaterialTheme.typography.bodyMedium)
                    }
                    Slider(value = settings.opacity, onValueChange = { viewModel.setOpacity(it) }, valueRange = 0.25f..1f)

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Control Size", style = MaterialTheme.typography.bodyMedium)
                        Text("${(settings.scale * 100).toInt()}%", style = MaterialTheme.typography.bodyMedium)
                    }
                    Slider(value = settings.scale, onValueChange = { viewModel.setScale(it) }, valueRange = 0.75f..1.25f)

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Haptic Feedback", style = MaterialTheme.typography.bodyMedium)
                        Switch(checked = settings.hapticFeedback, onCheckedChange = { viewModel.setHapticFeedback(it) })
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Right Side as Right Stick", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                            Text("Swipe right half of screen to aim right stick", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(
                            checked = settings.rightSideAsRightStick,
                            onCheckedChange = { viewModel.setRightSideAsRightStick(it) },
                            modifier = Modifier.testTag("settings_right_side_stick_switch")
                        )
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Show Orange Settings Bubble", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                            Text("Draggable toolbar bubble on controller screens", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(
                            checked = settings.enableSettingsButton,
                            onCheckedChange = { viewModel.setEnableSettingsButton(it) },
                            modifier = Modifier.testTag("settings_bubble_switch")
                        )
                    }
                }
            }

            // === 6. SPECIAL BUTTONS & MOUSE ===
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                shape = RoundedCornerShape(20.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Bolt, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Special Buttons & Mouse", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Turbo (T) Button", style = MaterialTheme.typography.bodyMedium)
                        Switch(
                            checked = settings.enableTurboButton,
                            onCheckedChange = { viewModel.setEnableTurboButton(it) },
                            modifier = Modifier.testTag("settings_switch_turbo")
                        )
                    }
                    if (settings.enableTurboButton) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Turbo Interval", style = MaterialTheme.typography.bodySmall)
                            Text("${settings.turboIntervalMs} ms", style = MaterialTheme.typography.bodySmall)
                        }
                        Slider(value = settings.turboIntervalMs.toFloat(), onValueChange = { viewModel.setTurboIntervalMs(it.toInt()) }, valueRange = 30f..500f)
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Hold Button", style = MaterialTheme.typography.bodyMedium)
                        Switch(
                            checked = settings.enableHoldButton,
                            onCheckedChange = { viewModel.setEnableHoldButton(it) },
                            modifier = Modifier.testTag("settings_switch_hold")
                        )
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("AFK Auto-Spam Button", style = MaterialTheme.typography.bodyMedium)
                        Switch(
                            checked = settings.enableAfkButton,
                            onCheckedChange = { viewModel.setEnableAfkButton(it) },
                            modifier = Modifier.testTag("settings_switch_afk")
                        )
                    }
                    if (settings.enableAfkButton) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("Target: ${settings.afkTargetLabel}", style = MaterialTheme.typography.bodyMedium)
                            OutlinedButton(onClick = { showAfkKeyPicker = true }) { Text("Choose Key") }
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("AFK Cooldown", style = MaterialTheme.typography.bodySmall)
                            Text("${settings.afkCooldownMs} ms", style = MaterialTheme.typography.bodySmall)
                        }
                        Slider(value = settings.afkCooldownMs.toFloat(), onValueChange = { viewModel.setAfkCooldownMs(it.toInt()) }, valueRange = 50f..10000f)
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Mouse Sensitivity", style = MaterialTheme.typography.bodyMedium)
                        Text("${String.format("%.1f", settings.mouseSensitivity)}x", style = MaterialTheme.typography.bodyMedium)
                    }
                    Slider(value = settings.mouseSensitivity, onValueChange = { viewModel.setMouseSensitivity(it) }, valueRange = 0.3f..4.0f)
                }
            }

            // === 7. TOUCH SCREEN OFF MODE ===
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                shape = RoundedCornerShape(20.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.DoNotTouch, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Touch Screen Off Mode", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    }
                    val hasTouch = remember(context) { context.packageManager.hasSystemFeature(PackageManager.FEATURE_TOUCHSCREEN) }
                    Text(
                        text = "Hardware feature flag: ${if (hasTouch) "Visible (OS read-only)" else "Hidden"}. Overlay blocks direct finger taps when NO TOUCH is active.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Show NO TOUCH Button", style = MaterialTheme.typography.bodyMedium)
                        Switch(checked = settings.enableTouchOffButton, onCheckedChange = { viewModel.setEnableTouchOffButton(it) })
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Volume Button Restores Touch", style = MaterialTheme.typography.bodyMedium)
                        Switch(checked = settings.volumeButtonRestoresTouch, onCheckedChange = { viewModel.setVolumeButtonRestoresTouch(it) })
                    }
                }
            }

            // === 8. CONTROLLER BUTTON VISIBILITY ===
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                shape = RoundedCornerShape(20.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Checklist, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Controller Button Visibility", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        }
                        Badge(containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)) {
                            val activeCount = ButtonId.entries.size - settings.hiddenButtonIds.size
                            Text("$activeCount / ${ButtonId.entries.size}", color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                        }
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { viewModel.selectAllButtons() }, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Select All")
                        }
                        OutlinedButton(onClick = { viewModel.deselectAllButtons() }, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Default.VisibilityOff, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Deselect All")
                        }
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        ButtonId.entries.forEach { btnId ->
                            val isVisible = !settings.hiddenButtonIds.contains(btnId)
                            FilterChip(
                                selected = isVisible,
                                onClick = { viewModel.toggleButtonHidden(btnId) },
                                label = { Text(btnId.name.removePrefix("BTN_").replace('_', ' '), fontSize = 11.sp) }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showAfkKeyPicker) {
        AfkKeyPickerDialog(
            onSelect = { opt -> viewModel.setAfkTarget(opt.label, opt.keyCode, opt.actionType) },
            onDismiss = { showAfkKeyPicker = false }
        )
    }
}
