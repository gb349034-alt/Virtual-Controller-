package com.example.ui.screens

import android.annotation.SuppressLint
import android.view.KeyEvent
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.viewmodel.ControllerViewModel

private const val DESKTOP_USER_AGENT =
    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

@SuppressLint("SetJavaScriptEnabled")
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DesktopBrowserScreen(
    viewModel: ControllerViewModel,
    onBack: () -> Unit
) {
    val settings by viewModel.settings.collectAsState()
    val geminiState by viewModel.geminiState.collectAsState()

    var urlText by remember { mutableStateOf(settings.browserHomeUrl.ifBlank { "https://www.google.com" }) }
    var progress by remember { mutableIntStateOf(0) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    fun normalizeUrl(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return "https://www.google.com"
        return if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
            trimmed
        } else {
            "https://$trimmed"
        }
    }

    fun applyDesktopMode(wv: WebView, desktop: Boolean) {
        wv.settings.apply {
            userAgentString = if (desktop) DESKTOP_USER_AGENT else null
            useWideViewPort = desktop
            loadWithOverviewMode = desktop
            builtInZoomControls = true
            displayZoomControls = false
            setSupportZoom(true)
        }
    }

    fun sendKeyToWebView(keyCode: Int, shift: Boolean = false) {
        val wv = webViewRef ?: return
        wv.requestFocus()
        val downTime = System.currentTimeMillis()
        val meta = if (shift) KeyEvent.META_SHIFT_ON or KeyEvent.META_SHIFT_LEFT_ON else 0
        wv.dispatchKeyEvent(KeyEvent(downTime, downTime, KeyEvent.ACTION_DOWN, keyCode, 0, meta))
        wv.dispatchKeyEvent(KeyEvent(downTime, downTime + 20, KeyEvent.ACTION_UP, keyCode, 0, meta))
    }

    BackHandler {
        val wv = webViewRef
        if (wv != null && wv.canGoBack()) {
            wv.goBack()
        } else {
            onBack()
        }
    }

    Scaffold(
        topBar = {
            Column(modifier = Modifier.background(MaterialTheme.colorScheme.surface)) {
                TopAppBar(
                    navigationIcon = {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier.testTag("browser_back_to_app_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Close browser"
                            )
                        }
                    },
                    title = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.Language,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (settings.desktopSiteMode) "Desktop Browser" else "Mobile Browser",
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    },
                    actions = {
                        FilterChip(
                            selected = settings.desktopSiteMode,
                            onClick = {
                                val next = !settings.desktopSiteMode
                                viewModel.setDesktopSiteMode(next)
                                webViewRef?.let { wv ->
                                    applyDesktopMode(wv, next)
                                    wv.reload()
                                }
                            },
                            label = { Text(if (settings.desktopSiteMode) "Desktop" else "Mobile", fontSize = 11.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primary,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            modifier = Modifier
                                .padding(end = 8.dp)
                                .testTag("browser_desktop_switch_chip")
                        )
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface
                    )
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    IconButton(
                        onClick = { webViewRef?.takeIf { it.canGoBack() }?.goBack() },
                        modifier = Modifier.testTag("browser_nav_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Page back")
                    }
                    IconButton(
                        onClick = { webViewRef?.takeIf { it.canGoForward() }?.goForward() },
                        modifier = Modifier.testTag("browser_nav_forward_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = "Page forward")
                    }
                    OutlinedTextField(
                        value = urlText,
                        onValueChange = { urlText = it },
                        singleLine = true,
                        placeholder = { Text("Enter URL...") },
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                        keyboardActions = KeyboardActions(
                            onGo = {
                                val target = normalizeUrl(urlText)
                                urlText = target
                                viewModel.setBrowserHomeUrl(target)
                                webViewRef?.loadUrl(target)
                            }
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("browser_url_input")
                    )
                    IconButton(
                        onClick = {
                            val target = normalizeUrl(urlText)
                            urlText = target
                            webViewRef?.reload()
                        },
                        modifier = Modifier.testTag("browser_reload_button")
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = "Reload page")
                    }
                }
                if (progress in 1..99) {
                    LinearProgressIndicator(
                        progress = { progress / 100f },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        },
        bottomBar = {
            Surface(
                tonalElevation = 4.dp,
                color = MaterialTheme.colorScheme.surfaceVariant
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    if (geminiState.lastAdvice.isNotEmpty() || geminiState.isAsking || geminiState.isRunning) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = when {
                                    geminiState.isRunning -> "AI active: ${geminiState.status}"
                                    geminiState.isAsking -> geminiState.status
                                    else -> "Gemini: ${geminiState.lastAdvice.take(90)}"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 2,
                                modifier = Modifier.weight(1f)
                            )
                            if (geminiState.isRunning || geminiState.isAsking) {
                                OutlinedButton(
                                    onClick = { viewModel.geminiStopControl() },
                                    modifier = Modifier.testTag("browser_gemini_stop_inline")
                                ) {
                                    Icon(Icons.Default.Stop, contentDescription = "Stop Gemini", modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Stop", fontSize = 11.sp)
                                }
                            }
                        }
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Button(
                            onClick = {
                                sendKeyToWebView(KeyEvent.KEYCODE_TAB, shift = false)
                                viewModel.sendTabFocusKey(shiftHeld = false)
                            },
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("browser_tab_focus_button")
                        ) {
                            Text("TAB (Focus)")
                        }
                        OutlinedButton(
                            onClick = {
                                sendKeyToWebView(KeyEvent.KEYCODE_TAB, shift = true)
                                viewModel.sendTabFocusKey(shiftHeld = true)
                            },
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("browser_shift_tab_button")
                        ) {
                            Text("Shift+TAB")
                        }
                        OutlinedButton(
                            onClick = { sendKeyToWebView(KeyEvent.KEYCODE_ENTER) },
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("browser_enter_button")
                        ) {
                            Text("Enter")
                        }
                        OutlinedButton(
                            onClick = { viewModel.geminiToggleAsk() },
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("browser_ask_gemini_button")
                        ) {
                            Icon(
                                if (geminiState.isAsking) Icons.Default.Stop else Icons.Default.SmartToy,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(if (geminiState.isAsking) "Stop Ask" else "Ask AI")
                        }
                        Button(
                            onClick = { viewModel.geminiToggleControl() },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (geminiState.isRunning) Color(0xFFD32F2F) else MaterialTheme.colorScheme.primary
                            ),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("browser_ai_control_button")
                        ) {
                            Icon(
                                if (geminiState.isRunning) Icons.Default.Stop else Icons.Default.SmartToy,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(if (geminiState.isRunning) "Stop AI" else "AI Play")
                        }
                    }
                }
            }
        }
    ) { padding ->
        val initialDesktopMode = settings.desktopSiteMode
        AndroidView(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            factory = { ctx ->
                WebView(ctx).apply {
                    webViewRef = this
                    this.settings.javaScriptEnabled = true
                    this.settings.domStorageEnabled = true
                    this.settings.cacheMode = WebSettings.LOAD_DEFAULT
                    isFocusable = true
                    isFocusableInTouchMode = true
                    applyDesktopMode(this, initialDesktopMode)
                    webViewClient = object : WebViewClient() {
                        override fun onPageFinished(view: WebView?, url: String?) {
                            if (!url.isNullOrBlank()) {
                                urlText = url
                            }
                        }
                    }
                    webChromeClient = object : WebChromeClient() {
                        override fun onProgressChanged(view: WebView?, newProgress: Int) {
                            progress = newProgress
                        }
                    }
                    loadUrl(normalizeUrl(urlText))
                }
            }
        )
    }
}
