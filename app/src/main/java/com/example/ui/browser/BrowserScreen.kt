package com.example.ui.browser

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.text.ClickableText
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.draw.scale
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.entity.HistoryItem
import kotlinx.coroutines.launch
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.lazy.items

val JS_INJECTION_CODE = """
window.hanViSelector = {
    translatePage: function() {
        var elements = document.querySelectorAll('p, h1, h2, h3, h4, h5, span, article, section, a, li');
        var batch = [];
        var idCounter = 0;
        
        elements.forEach(function(el) {
            if (el.tagName === 'SCRIPT' || el.tagName === 'STYLE' || el.tagName === 'NOSCRIPT' || el.tagName === 'NAV') return;
            if (el.closest('header, footer, nav, aside, .sidebarIndex, .menu')) return;
            
            var txt = '';
            if (el.childNodes.length > 0) {
                for (var i = 0; i < el.childNodes.length; i++) {
                    var node = el.childNodes[i];
                    if (node.nodeType === 3) {
                        txt += node.nodeValue;
                    }
                }
            }
            txt = txt.trim();
            
            if (txt.length > 2 && /[\uac00-\ud7af\u1100-\u11ff]/.test(txt)) {
                var hviId = el.getAttribute('data-hvi-id');
                if (!hviId) {
                    hviId = 'hvi_' + idCounter++;
                    el.setAttribute('data-hvi-id', hviId);
                    el.setAttribute('data-hvi-original', txt);
                }
                
                if (!el.querySelector('.hvi-translation')) {
                    batch.push({
                        id: hviId,
                        text: txt
                    });
                }
            }
        });
        
        if (batch.length > 0) {
            AndroidTranslationInterface.onTextBatchExtracted(JSON.stringify(batch));
        } else {
            AndroidTranslationInterface.onTranslationFinished(0);
        }
    },
    
    applyTranslations: function(resultsJson) {
        var results = JSON.parse(resultsJson);
        var appliedCount = 0;
        results.forEach(function(item) {
            var el = document.querySelector('[data-hvi-id="' + item.id + '"]');
            if (el && !el.querySelector('.hvi-translation')) {
                var transDiv = document.createElement('span');
                transDiv.className = 'hvi-translation';
                transDiv.style.color = '#10B981'; 
                transDiv.style.fontSize = '0.9em';
                transDiv.style.fontWeight = 'normal';
                transDiv.style.display = 'block';
                transDiv.style.marginTop = '4px';
                transDiv.style.lineHeight = '1.4';
                transDiv.style.fontFamily = 'system-ui, sans-serif';
                transDiv.textContent = item.translation;
                el.appendChild(transDiv);
                appliedCount++;
            }
        });
        AndroidTranslationInterface.onTranslationFinished(appliedCount);
    },
    
    extractTextForReader: function() {
        var elements = document.querySelectorAll('p, article, h1, h2, h3, h4');
        var list = [];
        elements.forEach(function(el) {
            if (el.closest('header, footer, nav, aside, .sidebar, .menu, .comments, #comments')) return;
            var txt = el.innerText ? el.innerText.trim() : "";
            if (txt.length > 4 && /[\uac00-\ud7af\u1100-\u11ff]/.test(txt)) {
                list.push(txt);
            }
        });
        AndroidTranslationInterface.onReaderSourceExtracted(JSON.stringify(list));
    },
    
    highlightSentence: function(originalText) {
        var prevs = document.querySelectorAll('.hvi-highlight-active');
        prevs.forEach(function(p) {
            p.style.backgroundColor = '';
            p.classList.remove('hvi-highlight-active');
        });
        
        var elements = document.querySelectorAll('[data-hvi-original]');
        for (var i = 0; i < elements.length; i++) {
            var el = elements[i];
            var orig = el.getAttribute('data-hvi-original') || '';
            if (orig.indexOf(originalText) !== -1 || originalText.indexOf(orig) !== -1) {
                el.style.backgroundColor = 'rgba(16, 185, 129, 0.25)';
                el.classList.add('hvi-highlight-active');
                el.scrollIntoView({ behavior: 'smooth', block: 'center' });
                return true;
            }
        }
        return false;
    }
};
""".trimIndent()

@OptIn(ExperimentalMaterial3Api::class)
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun BrowserScreen(
    viewModel: BrowserViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val coroutineScope = rememberCoroutineScope()

    val storedVocabularies by viewModel.storedVocabularies.collectAsStateWithLifecycle()
    val vocabSortOrder by viewModel.vocabSortOrder.collectAsStateWithLifecycle()
    val activeWordDetail by viewModel.activeWordDetail.collectAsStateWithLifecycle()

    val txtFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        uri?.let {
            try {
                context.contentResolver.openInputStream(it)?.use { inputStream ->
                    val content = inputStream.bufferedReader().use { reader -> reader.readText() }
                    if (content.isNotEmpty()) {
                        viewModel.loadCustomText(content)
                        Toast.makeText(context, "Đã nhập tài liệu thành công!", Toast.LENGTH_SHORT).show()
                    }
                }
            } catch (e: Exception) {
                Toast.makeText(context, "Mở tài liệu thất bại: ${e.message}", Toast.LENGTH_SHORT).show()
            }
        }
    }

    val urlInput by viewModel.urlInput.collectAsStateWithLifecycle()
    val currentUrl by viewModel.currentUrl.collectAsStateWithLifecycle()
    val pageTitle by viewModel.pageTitle.collectAsStateWithLifecycle()
    val isLoading by viewModel.isLoading.collectAsStateWithLifecycle()
    val isBookmarked by viewModel.isBookmarked.collectAsStateWithLifecycle()

    val isWebTranslating by viewModel.isWebTranslating.collectAsStateWithLifecycle()
    val webTranslationCount by viewModel.webTranslationCount.collectAsStateWithLifecycle()
    val translationEngine by viewModel.translationEngine.collectAsStateWithLifecycle()

    val booksList by viewModel.bookmarks.collectAsStateWithLifecycle()
    val historyList by viewModel.recentHistory.collectAsStateWithLifecycle()

    var showHistoryDialog by remember { mutableStateOf(false) }
    var isReaderConfigMode by remember { mutableStateOf(false) }

    // Active reference to WebView instance
    var webViewInstance by remember { mutableStateOf<WebView?>(null) }

    // TTS Setup
    val isPlaying by viewModel.isPlayingTextToSpeech.collectAsStateWithLifecycle()
    val activeIndex by viewModel.activeSentenceIndex.collectAsStateWithLifecycle()
    val speechMode by viewModel.speechMode.collectAsStateWithLifecycle()
    val playbackSpeed by viewModel.playbackSpeed.collectAsStateWithLifecycle()
    val playbackPitch by viewModel.playbackPitch.collectAsStateWithLifecycle()
    val selectedKoVoice by viewModel.selectedKoVoice.collectAsStateWithLifecycle()
    val selectedViVoice by viewModel.selectedViVoice.collectAsStateWithLifecycle()
    val readerSentences by viewModel.readerSentences.collectAsStateWithLifecycle()

    val playbackQueueMode by viewModel.playbackQueueMode.collectAsStateWithLifecycle()
    val activeVocabPlayIndex by viewModel.activeVocabPlayIndex.collectAsStateWithLifecycle()
    val vocabList by viewModel.vocabList.collectAsStateWithLifecycle()
    val isExtractingVocab by viewModel.isExtractingVocab.collectAsStateWithLifecycle()
    val playVocabFirst by viewModel.playVocabFirst.collectAsStateWithLifecycle()

    val ttsManager = remember {
        TextToSpeechManager(context) { index, state ->
            when (state) {
                TextToSpeechManager.SpeechState.START -> {
                    viewModel.updateActiveSentenceIndex(index)
                    // Highlights on web elements
                    if (viewModel.playbackQueueMode.value == BrowserViewModel.QueueMode.SENTENCES && index >= 0 && index < readerSentences.size) {
                        val koText = readerSentences[index].first.replace("'", "\\'")
                        webViewInstance?.post {
                            webViewInstance?.evaluateJavascript(
                                "window.hanViSelector.highlightSentence('$koText');",
                                null
                            )
                        }
                    }
                }
                TextToSpeechManager.SpeechState.COMPLETED -> {
                    viewModel.nextSentence()
                }
                TextToSpeechManager.SpeechState.ERROR -> {
                    viewModel.stopSpeech()
                }
            }
        }
    }

    var availableKoVoices by remember { mutableStateOf<List<android.speech.tts.Voice>>(emptyList()) }
    var availableViVoices by remember { mutableStateOf<List<android.speech.tts.Voice>>(emptyList()) }

    LaunchedEffect(ttsManager) {
        ttsManager.onInitializedListener = {
            availableKoVoices = ttsManager.getAvailableKoVoices()
            availableViVoices = ttsManager.getAvailableViVoices()
        }
        if (ttsManager.isInitialized) {
            availableKoVoices = ttsManager.getAvailableKoVoices()
            availableViVoices = ttsManager.getAvailableViVoices()
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            ttsManager.shutdown()
        }
    }

    LaunchedEffect(speechMode) {
        ttsManager.setMode(speechMode)
    }

    LaunchedEffect(playbackSpeed) {
        ttsManager.setSpeed(playbackSpeed)
    }

    LaunchedEffect(playbackPitch) {
        ttsManager.setPitch(playbackPitch)
    }

    LaunchedEffect(selectedKoVoice) {
        ttsManager.setKoVoice(selectedKoVoice)
    }

    LaunchedEffect(selectedViVoice) {
        ttsManager.setViVoice(selectedViVoice)
    }

    LaunchedEffect(isPlaying, activeIndex, activeVocabPlayIndex, playbackQueueMode, readerSentences, vocabList) {
        if (isPlaying) {
            if (playbackQueueMode == BrowserViewModel.QueueMode.VOCABULARY) {
                val currentVocabIdx = activeVocabPlayIndex ?: -1
                if (currentVocabIdx >= 0 && currentVocabIdx < vocabList.size) {
                    val vocabPairs = vocabList.map { Pair(it.word, it.translation) }
                    ttsManager.speakSentence(currentVocabIdx, vocabPairs)
                }
            } else {
                if (activeIndex >= 0 && activeIndex < readerSentences.size) {
                    ttsManager.speakSentence(activeIndex, readerSentences)
                }
            }
        } else {
            ttsManager.stop()
        }
    }

    // Trigger WebView changes
    LaunchedEffect(currentUrl) {
        webViewInstance?.let { wv ->
            if (wv.url != currentUrl) {
                wv.loadUrl(currentUrl)
            }
        }
    }

    // JS interface listener
    val webAppInterface = remember(webViewInstance) {
        WebAppInterface(coroutineScope, viewModel) { batchResults ->
            val escapedResults = batchResults.replace("'", "\\'")
            webViewInstance?.post {
                webViewInstance?.evaluateJavascript(
                    "window.hanViSelector.applyTranslations('$escapedResults');",
                    { appliedCount ->
                        val count = appliedCount?.toIntOrNull() ?: 0
                        viewModel.onWebTranslationFinished(count)
                    }
                )
            }
        }
    }

    // Observe translation result confirmation to trigger a Toast
    LaunchedEffect(webTranslationCount) {
        webTranslationCount?.let { count ->
            if (count > 0) {
                Toast.makeText(context, "Đã dịch song ngữ $count vị trí!", Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(context, "Không còn đoạn tiếng Hàn mới cần dịch", Toast.LENGTH_SHORT).show()
            }
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            Surface(
                tonalElevation = 8.dp,
                shadowElevation = 4.dp,
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier.windowInsetsPadding(WindowInsets.statusBars)
            ) {
                Column {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = {
                                if (webViewInstance?.canGoBack() == true) {
                                    webViewInstance?.goBack()
                                }
                            },
                            enabled = webViewInstance?.canGoBack() == true,
                            modifier = Modifier.testTag("back_button")
                        ) {
                            Icon(Icons.Filled.ArrowBack, contentDescription = "Back")
                        }

                        IconButton(
                            onClick = {
                                if (webViewInstance?.canGoForward() == true) {
                                    webViewInstance?.goForward()
                                }
                            },
                            enabled = webViewInstance?.canGoForward() == true,
                            modifier = Modifier.testTag("forward_button")
                        ) {
                            Icon(Icons.Filled.ArrowForward, contentDescription = "Forward")
                        }

                        IconButton(
                            onClick = {
                                webViewInstance?.reload()
                            },
                            modifier = Modifier.testTag("refresh_button")
                        ) {
                            Icon(Icons.Filled.Refresh, contentDescription = "Refresh")
                        }

                        TextField(
                            value = urlInput,
                            onValueChange = { viewModel.updateUrlInput(it) },
                            modifier = Modifier
                                .weight(1f)
                                .height(52.dp)
                                .testTag("url_input"),
                            placeholder = { Text("Nhập liên kết hoặc tìm kiếm...", fontSize = 13.sp) },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp),
                            shape = RoundedCornerShape(26.dp),
                            colors = TextFieldDefaults.colors(
                                focusedIndicatorColor = Color.Transparent,
                                unfocusedIndicatorColor = Color.Transparent,
                                disabledIndicatorColor = Color.Transparent
                            ),
                            trailingIcon = {
                                if (urlInput.isNotEmpty()) {
                                    IconButton(onClick = { viewModel.updateUrlInput("") }) {
                                        Icon(Icons.Filled.Clear, contentDescription = "Xóa", modifier = Modifier.size(18.dp))
                                    }
                                }
                            },
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                            keyboardActions = KeyboardActions(onGo = {
                                viewModel.loadUrl(urlInput)
                                focusManager.clearFocus()
                            })
                        )

                        Spacer(modifier = Modifier.width(4.dp))

                        IconButton(
                            onClick = { txtFileLauncher.launch("text/plain") },
                            modifier = Modifier.testTag("import_txt_button")
                        ) {
                            Icon(Icons.Filled.SnippetFolder, contentDescription = "Đọc file TXT", tint = MaterialTheme.colorScheme.primary)
                        }

                        IconButton(
                            onClick = { showHistoryDialog = true },
                            modifier = Modifier.testTag("history_button")
                        ) {
                            Icon(Icons.Filled.History, contentDescription = "Lịch sử / Đánh dấu")
                        }
                    }

                    // Geometric Balance Badge Indicator Row
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.surface)
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // Bilingual Mode Tag
                            Box(
                                modifier = Modifier
                                    .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(12.dp))
                                    .padding(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    text = "BILINGUAL MODE",
                                    color = Color.White,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.5.sp
                                )
                            }
                            
                            // Translation direction badge 
                            Box(
                                modifier = Modifier
                                    .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.3f), RoundedCornerShape(12.dp))
                                    .background(MaterialTheme.colorScheme.primaryContainer, RoundedCornerShape(12.dp))
                                    .padding(horizontal = 8.dp, vertical = 3.dp)
                            ) {
                                Text(
                                    text = "KO → VI",
                                    color = MaterialTheme.colorScheme.primary,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontStyle = androidx.compose.ui.text.font.FontStyle.Italic
                                )
                            }

                            // Translation Engine Selection Badge
                            val isGemActive = viewModel.isGeminiActive()
                            Box(
                                modifier = Modifier
                                    .border(
                                        width = 1.dp,
                                        color = if (translationEngine == com.example.network.TranslationEngine.EngineType.GEMINI) {
                                            MaterialTheme.colorScheme.tertiary.copy(alpha = 0.5f)
                                        } else {
                                            MaterialTheme.colorScheme.outlineVariant
                                        },
                                        shape = RoundedCornerShape(12.dp)
                                    )
                                    .background(
                                        color = if (translationEngine == com.example.network.TranslationEngine.EngineType.GEMINI) {
                                            MaterialTheme.colorScheme.tertiaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                                        },
                                        shape = RoundedCornerShape(12.dp)
                                    )
                                    .clickable {
                                        if (isGemActive) {
                                            viewModel.toggleTranslationEngine()
                                            Toast.makeText(
                                                context,
                                                "Đã chuyển sang trình dịch: ${if (viewModel.translationEngine.value == com.example.network.TranslationEngine.EngineType.GEMINI) "AI Gemini" else "Google Translate"}",
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        } else {
                                            Toast.makeText(
                                                context,
                                                "Nhập GEMINI_API_KEY ở bảng Secrets Panel trong AI Studio để kích hoạt Trình dịch AI Gemini đẳng cấp!",
                                                Toast.LENGTH_LONG
                                            ).show()
                                        }
                                    }
                                    .padding(horizontal = 8.dp, vertical = 3.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = if (translationEngine == com.example.network.TranslationEngine.EngineType.GEMINI) {
                                            Icons.Filled.AutoAwesome
                                        } else {
                                            Icons.Filled.Translate
                                        },
                                        contentDescription = null,
                                        tint = if (translationEngine == com.example.network.TranslationEngine.EngineType.GEMINI) {
                                            MaterialTheme.colorScheme.tertiary
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        modifier = Modifier.size(11.dp)
                                    )
                                    Text(
                                        text = if (translationEngine == com.example.network.TranslationEngine.EngineType.GEMINI) "Dịch: AI Gemini" else "Dịch: Google",
                                        color = if (translationEngine == com.example.network.TranslationEngine.EngineType.GEMINI) {
                                            MaterialTheme.colorScheme.onTertiaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    if (!isGemActive) {
                                        Icon(
                                            imageVector = Icons.Filled.Lock,
                                            contentDescription = "Cần cài đặt khóa",
                                            tint = MaterialTheme.colorScheme.outline,
                                            modifier = Modifier.size(9.dp)
                                        )
                                    }
                                }
                            }
                        }

                        // Right side info indicators (Speed & active mode)
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Voice: KR+VI",
                                fontSize = 10.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.3.sp
                            )
                            
                            Box(
                                modifier = Modifier
                                    .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(4.dp))
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = "${playbackSpeed}x",
                                    fontSize = 9.sp,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                        }
                    }

                    if (isLoading) {
                        LinearProgressIndicator(
                            modifier = Modifier.fillMaxWidth(),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            // Main Webview
            AndroidView(
                factory = { ctx ->
                    WebView(ctx).apply {
                        webViewClient = object : WebViewClient() {
                            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                                super.onPageStarted(view, url, favicon)
                                url?.let { viewModel.onPageStarted(it) }
                            }

                            override fun onPageFinished(view: WebView?, url: String?) {
                                super.onPageFinished(view, url)
                                url?.let { viewModel.onPageFinished(it, view?.title) }
                                // Inject helper JS file automatically
                                view?.evaluateJavascript(JS_INJECTION_CODE, null)
                            }
                        }
                        webChromeClient = WebChromeClient()
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.useWideViewPort = true
                        settings.loadWithOverviewMode = true
                        
                        addJavascriptInterface(webAppInterface, "AndroidTranslationInterface")
                        
                        webViewInstance = this
                        loadUrl(currentUrl)
                    }
                },
                modifier = Modifier.fillMaxSize()
            )

            // Fast Hover Actions Overlay (Translate or Open TTS Subtitle Reader)
            Column(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Bookmark Toggle Ball
                FloatingActionButton(
                    onClick = { viewModel.toggleBookmark() },
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    shape = CircleShape,
                    modifier = Modifier.size(52.dp).testTag("bookmark_toggle_fab")
                ) {
                    Icon(
                        imageVector = if (isBookmarked) Icons.Filled.Star else Icons.Filled.StarBorder,
                        contentDescription = "Bookmark",
                        tint = if (isBookmarked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSecondaryContainer
                    )
                }

                // Settings Reader Config button
                FloatingActionButton(
                    onClick = {
                        isReaderConfigMode = true
                        val js = "$JS_INJECTION_CODE; window.hanViSelector.extractTextForReader();"
                        webViewInstance?.evaluateJavascript(js, null)
                    },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.testTag("config_reader_fab")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Filled.Settings, contentDescription = "Cài đặt")
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Cài đặt", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                }

                // Immersive TTS Reader Launcher Button
                FloatingActionButton(
                    onClick = {
                        isReaderConfigMode = false
                        val js = "$JS_INJECTION_CODE; window.hanViSelector.extractTextForReader();"
                        webViewInstance?.evaluateJavascript(js, null)
                    },
                    containerColor = MaterialTheme.colorScheme.tertiary,
                    contentColor = MaterialTheme.colorScheme.onTertiary,
                    modifier = Modifier.testTag("reader_tts_fab")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Filled.Hearing, contentDescription = "Nghe")
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Đọc & TTS", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            // Bookmarks & History Bottom Sheet Dialog
            if (showHistoryDialog) {
                HistoryAndBookmarksSheet(
                    bookmarksList = booksList,
                    historyList = historyList,
                    onUrlSelected = { url ->
                        viewModel.loadUrl(url)
                        showHistoryDialog = false
                    },
                    onDeleteHistory = { item -> coroutineScope.launch { viewModel.toggleBookmark() } }, // placeholder delete
                    onDismiss = { showHistoryDialog = false }
                )
            }

            // Reader & Karaoke TTS Overlay Pane
            val isReaderActive by viewModel.isReaderActive.collectAsStateWithLifecycle()
            val isTranslatingReader by viewModel.isTranslatingReader.collectAsStateWithLifecycle()

            AnimatedVisibility(
                visible = isReaderActive,
                enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
                exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(),
                modifier = Modifier.align(Alignment.BottomCenter)
            ) {
                ReaderTtsPane(
                    sentences = readerSentences,
                    isTranslating = isTranslatingReader,
                    activeIndex = activeIndex,
                    isPlaying = isPlaying,
                    speechMode = speechMode,
                    speed = playbackSpeed,
                    playbackQueueMode = playbackQueueMode,
                    vocabList = vocabList,
                    activeVocabPlayIndex = activeVocabPlayIndex,
                    isExtractingVocab = isExtractingVocab,
                    playVocabFirst = playVocabFirst,
                    storedVocabularies = storedVocabularies,
                    vocabSortOrder = vocabSortOrder,
                    onSortOrderChanged = { viewModel.setVocabSortOrder(it) },
                    onDeleteStoredWord = { viewModel.deleteStoredWord(it) },
                    audioManager = ttsManager,
                    onPlayPause = { viewModel.togglePlayPause() },
                    onStop = { viewModel.stopSpeech() },
                    onNext = { viewModel.nextSentence() },
                    onPrev = { viewModel.prevSentence() },
                    onSentenceClicked = { index -> viewModel.playSentence(index) },
                    onVocabClicked = { index -> viewModel.playVocabularyItem(index) },
                    onTogglePlayVocabFirst = { viewModel.togglePlayVocabFirst() },
                    onSpeedChanged = { viewModel.setPlaybackSpeed(it) },
                    onSpeechModeChanged = { viewModel.setSpeechMode(it) },
                    onClose = { viewModel.closeReader() },
                    onWordClicked = { word ->
                        viewModel.showWordDetail(word)
                    },
                    pitch = playbackPitch,
                    selectedKoVoice = selectedKoVoice,
                    selectedViVoice = selectedViVoice,
                    availableKoVoices = availableKoVoices,
                    availableViVoices = availableViVoices,
                    onPitchChanged = { viewModel.setPlaybackPitch(it) },
                    onKoVoiceChanged = { viewModel.setSelectedKoVoice(it) },
                    onViVoiceChanged = { viewModel.setSelectedViVoice(it) },
                    isConfigMode = isReaderConfigMode,
                    onConfigModeChanged = { isReaderConfigMode = it }
                )
            }
        }

        activeWordDetail?.let { detail ->
            WordDetailDialog(
                detail = detail,
                audioManager = ttsManager,
                onToggleSave = { word, translation ->
                    viewModel.toggleSaveWord(word, translation)
                },
                onDismiss = {
                    viewModel.dismissWordDetail()
                }
            )
        }
    }
}

@Composable
fun WordDetailDialog(
    detail: BrowserViewModel.WordDetail,
    audioManager: TextToSpeechManager?,
    onToggleSave: (String, String) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Khảo sát từ Hàn - Việt",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                IconButton(
                    onClick = {
                        audioManager?.speakSingleWord(detail.word)
                    }
                ) {
                    Icon(
                        Icons.Filled.VolumeUp,
                        contentDescription = "Nghe phát âm",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(28.dp)
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = detail.word,
                    fontSize = 32.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(vertical = 4.dp)
                )

                Divider(
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
                    modifier = Modifier.padding(vertical = 12.dp)
                )

                Text(
                    text = "Ý NGHĨA",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Black,
                    color = MaterialTheme.colorScheme.primary,
                    letterSpacing = 1.sp
                )
                
                Spacer(modifier = Modifier.height(4.dp))
                
                Text(
                    text = detail.translation.ifEmpty { "Đang dịch nghĩa qua AI..." },
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF047857),
                    lineHeight = 24.sp
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onToggleSave(detail.word, detail.translation)
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (detail.isSaved) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                )
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = if (detail.isSaved) Icons.Filled.Star else Icons.Filled.StarBorder,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (detail.isSaved) "Xóa sổ tay" else "Lưu sổ tay ⭐")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Đóng")
            }
        }
    )
}

@Composable
fun ClickableKoreanSentence(
    text: String,
    fontSize: androidx.compose.ui.unit.TextUnit,
    fontWeight: FontWeight,
    color: Color,
    lineHeight: androidx.compose.ui.unit.TextUnit,
    fontFamily: androidx.compose.ui.text.font.FontFamily = androidx.compose.ui.text.font.FontFamily.Default,
    onWordClick: (String) -> Unit
) {
    val annotatedString = remember(text) {
        val builder = AnnotatedString.Builder()
        val wordsAndSpaces = text.split(Regex("(?<=\\s)|(?=\\s)"))
        var currentIndex = 0
        wordsAndSpaces.forEach { part ->
            val start = currentIndex
            val end = start + part.length
            builder.append(part)
            
            val hasKorean = part.any { it.code in 0xAC00..0xD7AF || it.code in 0x1100..0x11FF || it.code in 0x3130..0x318F }
            if (hasKorean && part.trim().isNotEmpty()) {
                val cleaned = part.filter { it.code in 0xAC00..0xD7AF || it.code in 0x1100..0x11FF || it.code in 0x3130..0x318F }
                if (cleaned.length >= 1) {
                    builder.addStringAnnotation(
                        tag = "KOREAN_WORD",
                        annotation = cleaned,
                        start = start,
                        end = end
                    )
                }
            }
            currentIndex = end
        }
        builder.toAnnotatedString()
    }

    ClickableText(
        text = annotatedString,
        style = LocalTextStyle.current.copy(
            fontSize = fontSize,
            fontWeight = fontWeight,
            color = color,
            lineHeight = lineHeight,
            fontFamily = fontFamily
        ),
        onClick = { offset ->
            annotatedString.getStringAnnotations(tag = "KOREAN_WORD", start = offset, end = offset)
                .firstOrNull()?.let { annotation ->
                    onWordClick(annotation.item)
                }
        }
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ReaderTtsPane(
    sentences: List<Pair<String, String>>,
    isTranslating: Boolean,
    activeIndex: Int,
    isPlaying: Boolean,
    speechMode: TextToSpeechManager.SpeechMode,
    speed: Float,
    playbackQueueMode: BrowserViewModel.QueueMode,
    vocabList: List<VocabularyItem>,
    activeVocabPlayIndex: Int?,
    isExtractingVocab: Boolean,
    playVocabFirst: Boolean,
    storedVocabularies: List<com.example.data.entity.VocabularyEntity>,
    vocabSortOrder: BrowserViewModel.VocabSortOrder,
    onSortOrderChanged: (BrowserViewModel.VocabSortOrder) -> Unit,
    onDeleteStoredWord: (String) -> Unit,
    audioManager: TextToSpeechManager?,
    onPlayPause: () -> Unit,
    onStop: () -> Unit,
    onNext: () -> Unit,
    onPrev: () -> Unit,
    onSentenceClicked: (Int) -> Unit,
    onVocabClicked: (Int) -> Unit,
    onTogglePlayVocabFirst: () -> Unit,
    onSpeedChanged: (Float) -> Unit,
    onSpeechModeChanged: (TextToSpeechManager.SpeechMode) -> Unit,
    onClose: () -> Unit,
    onWordClicked: (String) -> Unit,
    pitch: Float,
    selectedKoVoice: String,
    selectedViVoice: String,
    availableKoVoices: List<android.speech.tts.Voice>,
    availableViVoices: List<android.speech.tts.Voice>,
    onPitchChanged: (Float) -> Unit,
    onKoVoiceChanged: (String) -> Unit,
    onViVoiceChanged: (String) -> Unit,
    isConfigMode: Boolean,
    onConfigModeChanged: (Boolean) -> Unit
) {
    val listState = rememberLazyListState()
    val vocabListState = rememberLazyListState()
    var activeTab by remember { mutableStateOf(0) } // 0 = Bilingual sentences, 1 = Focus Solo Reader, 2 = Pocket Vocabulary Notebook
    var vocabSubTab by remember { mutableStateOf(0) } // 0 = Web Extracted words, 1 = Personal Notebook Saved words
    var showTtsSettings by remember { mutableStateOf(false) }
    
    val context = LocalContext.current
    val sharedPrefs = remember { context.getSharedPreferences("reader_default_settings", Context.MODE_PRIVATE) }
    
    var isFullScreen by remember { mutableStateOf(true) } // Sẽ mặc định mở rộng toàn màn hình
    var scaleLevel by remember { mutableStateOf(sharedPrefs.getInt("scaleLevel", 2)) } // 0 = Small, 1 = Medium, 2 = Large, 3 = XLarge, 4 = XXLarge
    var lineSpacing by remember { mutableStateOf(sharedPrefs.getFloat("lineSpacing", 1.4f)) }
    var fontStyleSelected by remember { mutableStateOf(sharedPrefs.getString("fontStyleSelected", "Roboto") ?: "Roboto") }
    var themeMode by remember { mutableStateOf(sharedPrefs.getInt("themeMode", 0)) } // 0 = Cosmic Slate, 1 = Sepia, 2 = Sáng, 3 = Midnight
    var showBilingual by remember { mutableStateOf(sharedPrefs.getBoolean("showBilingual", true)) }
    var bilingualPosition by remember { mutableStateOf(sharedPrefs.getInt("bilingualPosition", 0)) } // 0 = Dưới, 1 = Trên, 2 = Song song
    var paddingLevel by remember { mutableStateOf(sharedPrefs.getInt("paddingLevel", 1)) } // 0 = Hẹp, 1 = Vừa, 2 = Rộng
    var autoNextByTts by remember { mutableStateOf(sharedPrefs.getBoolean("autoNextByTts", true)) }

    val baseKoFontSize = when(scaleLevel) {
        0 -> 15.sp
        1 -> 18.sp
        2 -> 22.sp
        3 -> 26.sp
        else -> 30.sp
    }
    
    val baseViFontSize = when(scaleLevel) {
        0 -> 12.sp
        1 -> 15.sp
        2 -> 18.sp
        3 -> 21.sp
        else -> 24.sp
    }

    // Keep scrolling list synchronized and perfectly centered!
    LaunchedEffect(activeIndex, playbackQueueMode) {
        if (playbackQueueMode == BrowserViewModel.QueueMode.SENTENCES && activeIndex >= 0 && activeIndex < sentences.size) {
            listState.animateScrollToItem(index = activeIndex, scrollOffset = -220)
        }
    }

    // Keep active vocabulary visible
    LaunchedEffect(activeVocabPlayIndex, playbackQueueMode) {
        if (playbackQueueMode == BrowserViewModel.QueueMode.VOCABULARY && activeVocabPlayIndex != null && activeVocabPlayIndex >= 0 && activeVocabPlayIndex < vocabList.size) {
            vocabListState.animateScrollToItem(index = activeVocabPlayIndex, scrollOffset = -180)
        }
    }

    // Auto switch tabs when playback target shifts
    LaunchedEffect(playbackQueueMode) {
        if (playbackQueueMode == BrowserViewModel.QueueMode.VOCABULARY) {
            activeTab = 2 // Vocabulary list is tab 2 now
        } else if (playbackQueueMode == BrowserViewModel.QueueMode.SENTENCES && activeIndex >= 0) {
            if (activeTab != 1) { // Stay in Focus card if already active
                activeTab = 0
            }
        }
    }

    val themeBg = when (themeMode) {
        1 -> Color(0xFFFBF0D9)
        2 -> Color(0xFFFAF9F6)
        3 -> Color(0xFF030712)
        else -> Color(0xFF0F172A)
    }
    val themeTextColor = when (themeMode) {
        1 -> Color(0xFF433422)
        2 -> Color(0xFF1F2937)
        3 -> Color(0xFFF3F4F6)
        else -> Color(0xFFF8FAFC)
    }
    val themeCardBg = when (themeMode) {
        1 -> Color(0xFFF3E3C3)
        2 -> Color(0xFFE5E7EB).copy(alpha = 0.5f)
        3 -> Color(0xFF111827)
        else -> Color(0xFF1E293B)
    }
    val themePrimary = when (themeMode) {
        1 -> Color(0xFF8D6E63)
        2 -> Color(0xFF1E40AF)
        3 -> Color(0xFF38BDF8)
        else -> Color(0xFF06B6D4)
    }
    val themeEmerald = when (themeMode) {
        1 -> Color(0xFF2E7D32)
        2 -> Color(0xFF0369A1)
        3 -> Color(0xFF34D399)
        else -> Color(0xFF10B981)
    }
    val themeTopGradient = when (themeMode) {
        1 -> Color(0xFFF5E6C6)
        2 -> Color(0xFFFAFAFA)
        3 -> Color(0xFF030712)
        else -> Color(0xFF1E293B)
    }
    val themeBottomGradient = when (themeMode) {
        1 -> Color(0xFFEDE0C0)
        2 -> Color(0xFFF3F4F6)
        3 -> Color(0xFF0B1329)
        else -> Color(0xFF0F172A)
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .fillMaxHeight(if (isFullScreen) 1.0f else 0.72f)
            .shadow(
                elevation = 16.dp, 
                shape = RoundedCornerShape(
                    topStart = if (isFullScreen) 0.dp else 28.dp, 
                    topEnd = if (isFullScreen) 0.dp else 28.dp
                )
            )
            .background(
                Brush.verticalGradient(
                    colors = listOf(themeTopGradient, themeBottomGradient)
                ),
                shape = RoundedCornerShape(
                    topStart = if (isFullScreen) 0.dp else 28.dp, 
                    topEnd = if (isFullScreen) 0.dp else 28.dp
                )
            )
            .border(
                width = 1.dp, 
                color = themeTextColor.copy(alpha = 0.12f), 
                shape = RoundedCornerShape(
                    topStart = if (isFullScreen) 0.dp else 28.dp, 
                    topEnd = if (isFullScreen) 0.dp else 28.dp
                )
            )
    ) {
        Column(
            modifier = Modifier.fillMaxSize()
        ) {
            // Drag-indicator style pill and title
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Icon(
                        if (isConfigMode) Icons.Filled.Settings else Icons.Filled.Hearing,
                        contentDescription = "Karaoke Mode",
                        tint = themePrimary,
                        modifier = Modifier.padding(end = 8.dp)
                    )
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                if (isConfigMode) "Cấu hình Giọng đọc & TTS" else "Đọc Song Ngữ & TTS",
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp,
                                color = themeTextColor
                            )
                            if (isFullScreen) {
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    "[TOÀN MÀN HÌNH]",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = themePrimary,
                                    modifier = Modifier
                                        .background(themePrimary.copy(alpha = 0.15f), RoundedCornerShape(4.dp))
                                        .padding(horizontal = 4.dp, vertical = 2.dp)
                                )
                            }
                        }
                        Text(
                            if (isConfigMode) "Tùy chỉnh chế độ, cỡ chữ, tông giọng và theme" else "Chạm từ tiếng Hàn để tra và bộ lọc lưu tự động",
                            fontSize = 11.sp,
                            color = themeTextColor.copy(alpha = 0.73f)
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    // Zoom level button
                    IconButton(
                        onClick = { scaleLevel = (scaleLevel + 1) % 5 },
                        modifier = Modifier
                            .padding(end = 6.dp)
                            .background(themeTextColor.copy(alpha = 0.08f), CircleShape)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically, 
                            modifier = Modifier.padding(horizontal = 4.dp),
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                Icons.Filled.FormatSize,
                                contentDescription = "Cỡ chữ",
                                tint = themeTextColor,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = when(scaleLevel) {
                                    0 -> "-"
                                    1 -> ""
                                    2 -> "+"
                                    3 -> "++"
                                    else -> "+++"
                                },
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Black,
                                color = themeTextColor
                            )
                        }
                    }

                    // Full Screen Toggle button
                    IconButton(
                        onClick = { isFullScreen = !isFullScreen },
                        modifier = Modifier
                            .padding(end = 6.dp)
                            .background(themeTextColor.copy(alpha = 0.08f), CircleShape)
                    ) {
                        Icon(
                            imageVector = if (isFullScreen) Icons.Filled.FullscreenExit else Icons.Filled.Fullscreen,
                            contentDescription = "Toàn màn hình",
                            tint = themeTextColor
                        )
                    }

                    // Close button
                    IconButton(
                        onClick = onClose,
                        modifier = Modifier.background(themeTextColor.copy(alpha = 0.08f), CircleShape)
                    ) {
                        Icon(Icons.Filled.Close, contentDescription = "Đóng", tint = themeTextColor)
                    }
                }
            }

            Divider(color = themeTextColor.copy(alpha = 0.12f))

            if (!isConfigMode) {
                // Three-tab study modes (Song ngữ, Tập trung, Sổ tay)
                TabRow(
                    selectedTabIndex = activeTab,
                    containerColor = Color.Transparent,
                    contentColor = themePrimary,
                    modifier = Modifier.padding(horizontal = 16.dp)
                ) {
                    Tab(
                        selected = activeTab == 0,
                        onClick = { activeTab = 0 },
                        text = { 
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    Icons.Filled.Article, 
                                    contentDescription = null, 
                                    modifier = Modifier.size(15.dp),
                                    tint = if (activeTab == 0) themePrimary else themeTextColor.copy(alpha = 0.6f)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    "Sách song ngữ", 
                                    fontWeight = FontWeight.Bold, 
                                    fontSize = 12.sp,
                                    color = if (activeTab == 0) themePrimary else themeTextColor.copy(alpha = 0.6f)
                                )
                            } 
                        }
                    )
                    Tab(
                        selected = activeTab == 1,
                        onClick = { activeTab = 1 },
                        text = { 
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    Icons.Filled.Hearing, 
                                    contentDescription = null, 
                                    modifier = Modifier.size(15.dp),
                                    tint = if (activeTab == 1) themePrimary else themeTextColor.copy(alpha = 0.6f)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    "Đọc tập trung", 
                                    fontWeight = FontWeight.Bold, 
                                    fontSize = 12.sp,
                                    color = if (activeTab == 1) themePrimary else themeTextColor.copy(alpha = 0.6f)
                                )
                            } 
                        }
                    )
                    Tab(
                        selected = activeTab == 2,
                        onClick = { activeTab = 2 },
                        text = { 
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    Icons.Filled.AutoAwesome, 
                                    contentDescription = null, 
                                    modifier = Modifier.size(15.dp),
                                    tint = if (activeTab == 2) Color(0xFFF59E0B) else themeTextColor.copy(alpha = 0.6f)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    "Sổ tay từ", 
                                    fontWeight = FontWeight.Bold, 
                                    fontSize = 12.sp,
                                    color = if (activeTab == 2) themePrimary else themeTextColor.copy(alpha = 0.6f)
                                )
                                val totalCount = vocabList.size + storedVocabularies.size
                                if (totalCount > 0) {
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Box(
                                        modifier = Modifier
                                            .background(themePrimary, CircleShape)
                                            .padding(horizontal = 6.dp, vertical = 2.dp)
                                    ) {
                                        Text(
                                            text = totalCount.toString(),
                                            color = themeBg,
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            } 
                        }
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))
            }

            // Swipeable or simple container columns
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                if (isConfigMode) {
                    // Cấu hình/Thiết lập giao diện, hiển thị & giọng đọc
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 20.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        // Section 1: HIỂN THỊ & BỐ CỤC VĂN BẢN
                        Text("BỐ CỤC & TÙY CHỈNH CHỮ", fontSize = 11.sp, fontWeight = FontWeight.Black, color = themePrimary, letterSpacing = 1.sp)
                        
                        Card(
                            colors = CardDefaults.cardColors(containerColor = themeCardBg),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                // 1. Cỡ chữ zoom slider
                                Column {
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text("Cỡ chữ hiển thị", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = themeTextColor)
                                        Text(
                                            when(scaleLevel) {
                                                0 -> "Rất nhỏ"
                                                1 -> "Nhỏ"
                                                2 -> "Vừa phải"
                                                3 -> "Lớn"
                                                else -> "Rất lớn"
                                            },
                                            fontSize = 12.sp, color = themePrimary, fontWeight = FontWeight.Bold
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Slider(
                                        value = scaleLevel.toFloat(),
                                        onValueChange = { scaleLevel = it.toInt() },
                                        valueRange = 0f..4f,
                                        steps = 3,
                                        colors = SliderDefaults.colors(thumbColor = themePrimary, activeTrackColor = themePrimary)
                                    )
                                }

                                Divider(color = themeTextColor.copy(alpha = 0.08f))

                                // 2. Kiểu Font Chữ
                                Column {
                                    Text("Phông chữ", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = themeTextColor)
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Row(modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(themeTextColor.copy(alpha = 0.05f)).padding(2.dp)) {
                                        listOf("Roboto" to "Không chân", "Serif" to "Serif cổ điển", "Cozy Monospace" to "Đơn cách").forEach { pair ->
                                            val isSel = fontStyleSelected == pair.first
                                            Box(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .clip(RoundedCornerShape(6.dp))
                                                    .background(if (isSel) themePrimary else Color.Transparent)
                                                    .clickable { fontStyleSelected = pair.first }
                                                    .padding(vertical = 8.dp),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(pair.second, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = if (isSel) themeBg else themeTextColor.copy(alpha = 0.7f))
                                            }
                                        }
                                    }
                                }

                                Divider(color = themeTextColor.copy(alpha = 0.08f))

                                // 3. Khoảng cách dòng
                                Column {
                                    Text("Khoảng cách dòng", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = themeTextColor)
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Row(modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(themeTextColor.copy(alpha = 0.05f)).padding(2.dp)) {
                                        listOf(1.2f to "1.2x", 1.4f to "1.4x", 1.6f to "1.6x", 1.8f to "1.8x").forEach { pair ->
                                            val isSel = lineSpacing == pair.first
                                            Box(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .clip(RoundedCornerShape(6.dp))
                                                    .background(if (isSel) themePrimary else Color.Transparent)
                                                    .clickable { lineSpacing = pair.first }
                                                    .padding(vertical = 8.dp),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(pair.second, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = if (isSel) themeBg else themeTextColor.copy(alpha = 0.7f))
                                            }
                                        }
                                    }
                                }

                                Divider(color = themeTextColor.copy(alpha = 0.08f))

                                // 4. Bật tắt Dịch song ngữ
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("Hiển thị bản dịch tiếng Việt", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = themeTextColor)
                                        Text("Ẩn đi để luyện tự dịch nhẩm, giúp nhớ lâu hơn", fontSize = 11.sp, color = themeTextColor.copy(alpha = 0.6f))
                                    }
                                    Switch(
                                        checked = showBilingual,
                                        onCheckedChange = { showBilingual = it },
                                        colors = SwitchDefaults.colors(checkedThumbColor = themePrimary, checkedTrackColor = themePrimary.copy(alpha = 0.5f)),
                                        modifier = Modifier.scale(0.85f)
                                    )
                                }

                                if (showBilingual) {
                                    Divider(color = themeTextColor.copy(alpha = 0.08f))

                                    // 5. Vị trí dịch song ngữ
                                    Column {
                                        Text("Cách xếp hàng dịch song ngữ", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = themeTextColor)
                                        Spacer(modifier = Modifier.height(8.dp))
                                        Row(modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(themeTextColor.copy(alpha = 0.05f)).padding(2.dp)) {
                                            listOf(0 to "Dưới câu Hàn", 1 to "Trên câu Hàn", 2 to "Song song dọc").forEach { pair ->
                                                val isSel = bilingualPosition == pair.first
                                                Box(
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .clip(RoundedCornerShape(6.dp))
                                                        .background(if (isSel) themePrimary else Color.Transparent)
                                                        .clickable { bilingualPosition = pair.first }
                                                        .padding(vertical = 8.dp),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Text(pair.second, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = if (isSel) themeBg else themeTextColor.copy(alpha = 0.7f))
                                                }
                                            }
                                        }
                                    }
                                }

                                Divider(color = themeTextColor.copy(alpha = 0.08f))

                                // 6. Padding lề trang sách
                                Column {
                                    Text("Lề trang giấy (Padding)", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = themeTextColor)
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Row(modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(themeTextColor.copy(alpha = 0.05f)).padding(2.dp)) {
                                        listOf(0 to "Khít", 1 to "Cân đối", 2 to "Trải rộng").forEach { pair ->
                                            val isSel = paddingLevel == pair.first
                                            Box(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .clip(RoundedCornerShape(6.dp))
                                                    .background(if (isSel) themePrimary else Color.Transparent)
                                                    .clickable { paddingLevel = pair.first }
                                                    .padding(vertical = 8.dp),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(pair.second, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = if (isSel) themeBg else themeTextColor.copy(alpha = 0.7f))
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // Section 2: ÂM THANH & GIỌNG ĐỌC TTS
                        Text("ÂM THANH & GIỌNG ĐỌC TTS", fontSize = 11.sp, fontWeight = FontWeight.Black, color = themePrimary, letterSpacing = 1.sp)
                        
                        Card(
                            colors = CardDefaults.cardColors(containerColor = themeCardBg),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                // 1. Chế độ phát TTS
                                Column {
                                    Text("Ngôn ngữ phát giọng", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = themeTextColor)
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Row(modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(themeTextColor.copy(alpha = 0.05f)).padding(2.dp)) {
                                        listOf(
                                            TextToSpeechManager.SpeechMode.BOTH_KO_VI to "Hàn + Việt",
                                            TextToSpeechManager.SpeechMode.KO_ONLY to "Chỉ đọc Hàn",
                                            TextToSpeechManager.SpeechMode.VI_ONLY to "Chỉ đọc Việt"
                                        ).forEach { pair ->
                                            val isSel = speechMode == pair.first
                                            Box(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .clip(RoundedCornerShape(6.dp))
                                                    .background(if (isSel) themePrimary else Color.Transparent)
                                                    .clickable { onSpeechModeChanged(pair.first) }
                                                    .padding(vertical = 8.dp),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(pair.second, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = if (isSel) themeBg else themeTextColor.copy(alpha = 0.7f))
                                            }
                                        }
                                    }
                                }

                                Divider(color = themeTextColor.copy(alpha = 0.08f))

                                // 2. Tốc độ Speech rate
                                Column {
                                    Text("Tốc độ giọng đọc", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = themeTextColor)
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Row(modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(themeTextColor.copy(alpha = 0.05f)).padding(2.dp)) {
                                        listOf(0.8f, 1.0f, 1.25f, 1.5f).forEach { spItem ->
                                            val isSel = speed == spItem
                                            Box(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .clip(RoundedCornerShape(6.dp))
                                                    .background(if (isSel) themePrimary else Color.Transparent)
                                                    .clickable { onSpeedChanged(spItem) }
                                                    .padding(vertical = 8.dp),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text("${spItem}x", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = if (isSel) themeBg else themeTextColor.copy(alpha = 0.7f))
                                            }
                                        }
                                    }
                                }

                                Divider(color = themeTextColor.copy(alpha = 0.08f))

                                // 3. Tông trầm bổng pitch slider
                                Column {
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text("Trầm bổng (Pitch)", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = themeTextColor)
                                        Text("${String.format("%.2f", pitch)}x", fontSize = 12.sp, color = themePrimary, fontWeight = FontWeight.Bold)
                                    }
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Slider(
                                        value = pitch,
                                        onValueChange = onPitchChanged,
                                        valueRange = 0.75f..1.25f,
                                        steps = 10,
                                        colors = SliderDefaults.colors(thumbColor = themePrimary, activeTrackColor = themePrimary)
                                    )
                                }

                                Divider(color = themeTextColor.copy(alpha = 0.08f))

                                // 4. Giọng Hàn selection
                                Column {
                                    Text("Chọn giọng phát tiếng Hàn", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = themeTextColor)
                                    Spacer(modifier = Modifier.height(8.dp))
                                    if (availableKoVoices.isEmpty()) {
                                        Text("Hỗ trợ giọng Hàn chuẩn của hệ thống.", fontSize = 11.sp, color = themeTextColor.copy(alpha = 0.6f))
                                    } else {
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 4.dp)
                                        ) {
                                            val isSelDefault = selectedKoVoice.isEmpty()
                                            Box(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .background(if (isSelDefault) themePrimary else themeTextColor.copy(alpha = 0.05f))
                                                    .clickable { onKoVoiceChanged("") }
                                                    .padding(horizontal = 12.dp, vertical = 8.dp)
                                            ) {
                                                Text("Mặc định", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = if (isSelDefault) themeBg else themeTextColor.copy(alpha = 0.7f))
                                            }
                                            availableKoVoices.forEach { voice ->
                                                val isSel = selectedKoVoice == voice.name
                                                val label = voice.name.substringAfter("ko-kr-x-").substringBefore("-local").replace("network", "VIP").uppercase()
                                                Box(
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(8.dp))
                                                        .background(if (isSel) themePrimary else themeTextColor.copy(alpha = 0.05f))
                                                        .clickable { onKoVoiceChanged(voice.name) }
                                                        .padding(horizontal = 12.dp, vertical = 8.dp)
                                                ) {
                                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                                        Text(label, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = if (isSel) themeBg else themeTextColor.copy(alpha = 0.7f))
                                                        if (voice.isNetworkConnectionRequired) {
                                                            Spacer(modifier = Modifier.width(3.dp))
                                                            Icon(Icons.Filled.Cloud, contentDescription = null, modifier = Modifier.size(10.dp), tint = if (isSel) themeBg else themePrimary)
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }

                                Divider(color = themeTextColor.copy(alpha = 0.08f))

                                // 5. Giọng Việt selection
                                Column {
                                    Text("Chọn giọng phát tiếng Việt", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = themeTextColor)
                                    Spacer(modifier = Modifier.height(8.dp))
                                    if (availableViVoices.isEmpty()) {
                                        Text("Hỗ trợ giọng Việt chuẩn của hệ thống.", fontSize = 11.sp, color = themeTextColor.copy(alpha = 0.6f))
                                    } else {
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 4.dp)
                                        ) {
                                            val isSelDefault = selectedViVoice.isEmpty()
                                            Box(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .background(if (isSelDefault) themePrimary else themeTextColor.copy(alpha = 0.05f))
                                                    .clickable { onViVoiceChanged("") }
                                                    .padding(horizontal = 12.dp, vertical = 8.dp)
                                            ) {
                                                Text("Mặc định", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = if (isSelDefault) themeBg else themeTextColor.copy(alpha = 0.7f))
                                            }
                                            availableViVoices.forEach { voice ->
                                                val isSel = selectedViVoice == voice.name
                                                val label = voice.name.substringAfter("vi-vn-x-").substringBefore("-local").replace("network", "VIP").uppercase()
                                                Box(
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(8.dp))
                                                        .background(if (isSel) themePrimary else themeTextColor.copy(alpha = 0.05f))
                                                        .clickable { onViVoiceChanged(voice.name) }
                                                        .padding(horizontal = 12.dp, vertical = 8.dp)
                                                ) {
                                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                                        Text(label, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = if (isSel) themeBg else themeTextColor.copy(alpha = 0.7f))
                                                        if (voice.isNetworkConnectionRequired) {
                                                            Spacer(modifier = Modifier.width(3.dp))
                                                            Icon(Icons.Filled.Cloud, contentDescription = null, modifier = Modifier.size(10.dp), tint = if (isSel) themeBg else themePrimary)
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }

                                Divider(color = themeTextColor.copy(alpha = 0.08f))

                                // 6. Bật tắt Tự động đọc câu tiếp theo
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("Chuyển câu tự động liên tiếp", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = themeTextColor)
                                        Text("Tự bắt đầu đọc câu tiếp theo khi đọc xong câu hiện tại", fontSize = 11.sp, color = themeTextColor.copy(alpha = 0.6f))
                                    }
                                    Switch(
                                        checked = autoNextByTts,
                                        onCheckedChange = { autoNextByTts = it },
                                        colors = SwitchDefaults.colors(checkedThumbColor = themePrimary, checkedTrackColor = themePrimary.copy(alpha = 0.5f)),
                                        modifier = Modifier.scale(0.85f)
                                    )
                                }
                            }
                        }

                        // Section 3: CHỦ ĐỀ GIAO DIỆN
                        Text("CHỦ ĐỀ HỌC TẬP THƯ GIÃN", fontSize = 11.sp, fontWeight = FontWeight.Black, color = themePrimary, letterSpacing = 1.sp)
                        
                        Card(
                            colors = CardDefaults.cardColors(containerColor = themeCardBg),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    listOf(
                                        0 to "Cosmic Slate",
                                        1 to "Giấy Sepia",
                                        2 to "Giấy Sáng",
                                        3 to "Midnight OLED"
                                    ).forEach { pair ->
                                        val isSel = themeMode == pair.first
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(if (isSel) themePrimary else themeTextColor.copy(alpha = 0.05f))
                                                .clickable { themeMode = pair.first }
                                                .padding(vertical = 10.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(pair.second, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = if (isSel) themeBg else themeTextColor.copy(alpha = 0.7f))
                                        }
                                    }
                                }
                            }
                        }
                    }
                } else {
                if (activeTab == 0) {
                    // TAB 0: Bilingual sentences list
                    if (isTranslating) {
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            CircularProgressIndicator()
                            Spacer(modifier = Modifier.height(16.dp))
                            Text("Đang phân tích & dịch bài viết...", fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("Tách song ngữ từng câu giúp phát âm tối ưu", fontSize = 11.sp, color = MaterialTheme.colorScheme.outline)
                        }
                    } else if (sentences.isEmpty()) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(32.dp),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(Icons.Filled.Article, contentDescription = null, modifier = Modifier.size(48.dp), tint = MaterialTheme.colorScheme.outline)
                            Spacer(modifier = Modifier.height(12.dp))
                            Text("Không tìm thấy đoạn văn tiếng Hàn", fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
                            Text("Hãy load trang báo chứa nội dung tiếng Hàn khác", fontSize = 11.sp, color = MaterialTheme.colorScheme.outline, textAlign = TextAlign.Center)
                        }
                    } else {
                        val sidePadding = when(paddingLevel) {
                            0 -> 8.dp
                            2 -> 24.dp
                            else -> 16.dp
                        }
                        LazyColumn(
                            state = listState,
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(horizontal = sidePadding, vertical = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            itemsIndexed(sentences) { idx, item ->
                                val isActive = playbackQueueMode == BrowserViewModel.QueueMode.SENTENCES && idx == activeIndex
                                Card(
                                    colors = CardDefaults.cardColors(
                                        containerColor = if (isActive) {
                                            themePrimary.copy(alpha = 0.15f)
                                        } else {
                                            themeCardBg
                                        }
                                    ),
                                    elevation = CardDefaults.cardElevation(
                                        defaultElevation = if (isActive) 4.dp else 0.dp
                                    ),
                                    shape = RoundedCornerShape(16.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .combinedClickable(
                                            onClick = { onSentenceClicked(idx) }
                                        )
                                        .border(
                                            width = if (isActive) 2.dp else 1.dp,
                                            color = if (isActive) themePrimary else themeTextColor.copy(alpha = 0.15f),
                                            shape = RoundedCornerShape(16.dp)
                                        )
                                ) {
                                    Column(
                                        modifier = Modifier.padding(16.dp)
                                    ) {
                                        val fontStyle = when (fontStyleSelected) {
                                            "Serif" -> FontFamily.Serif
                                            "Cozy Monospace" -> FontFamily.Monospace
                                            else -> FontFamily.Default
                                        }

                                        // Dynamic Bilingual Positioning - ABOVE
                                        if (showBilingual && bilingualPosition == 1) {
                                            Text(
                                                text = item.second, // Vietnamese 
                                                fontSize = if (isActive) (baseViFontSize.value + 1).sp else baseViFontSize,
                                                fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal,
                                                color = themeEmerald,
                                                lineHeight = if (isActive) (baseViFontSize.value + 6).sp else (baseViFontSize.value + 4).sp
                                            )
                                            Spacer(modifier = Modifier.height(6.dp))
                                        }

                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.Top
                                        ) {
                                            Box(modifier = Modifier.weight(1f)) {
                                                ClickableKoreanSentence(
                                                    text = item.first,
                                                    fontSize = if (isActive) (baseKoFontSize.value + 2).sp else baseKoFontSize,
                                                    fontWeight = if (isActive) FontWeight.ExtraBold else FontWeight.Medium,
                                                    color = if (isActive) themePrimary else themeTextColor,
                                                    lineHeight = if (isActive) (baseKoFontSize.value + 8).sp else (baseKoFontSize.value + 6).sp,
                                                    onWordClick = onWordClicked,
                                                    fontFamily = fontStyle
                                                )
                                            }
                                            if (isActive) {
                                                Icon(
                                                    Icons.Filled.VolumeUp,
                                                    contentDescription = "Đang đọc",
                                                    tint = themePrimary,
                                                    modifier = Modifier
                                                        .size(24.dp)
                                                        .padding(start = 6.dp)
                                                )
                                            }
                                        }

                                        // Dynamic Bilingual Positioning - BELOW
                                        if (showBilingual && bilingualPosition == 0) {
                                            Spacer(modifier = Modifier.height(10.dp))
                                            Text(
                                                text = item.second, // Vietnamese 
                                                fontSize = if (isActive) (baseViFontSize.value + 1).sp else baseViFontSize,
                                                fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal,
                                                color = themeEmerald,
                                                lineHeight = if (isActive) (baseViFontSize.value + 6).sp else (baseViFontSize.value + 4).sp
                                            )
                                        }

                                        // Dynamic Bilingual Positioning - SIDE-BY-SIDE / DỌC SONG SONG
                                        if (showBilingual && bilingualPosition == 2) {
                                            Spacer(modifier = Modifier.height(8.dp))
                                            Divider(color = themeTextColor.copy(alpha = 0.08f))
                                            Spacer(modifier = Modifier.height(6.dp))
                                            Row(modifier = Modifier.fillMaxWidth()) {
                                                Icon(
                                                    Icons.Filled.Translate,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(14.dp).padding(top = 2.dp),
                                                    tint = themeEmerald.copy(alpha = 0.7f)
                                                )
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text(
                                                    text = item.second, // Vietnamese 
                                                    modifier = Modifier.weight(1f),
                                                    fontSize = if (isActive) (baseViFontSize.value + 0.5f).sp else (baseViFontSize.value - 0.5f).sp,
                                                    fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal,
                                                    color = themeEmerald,
                                                    lineHeight = if (isActive) (baseViFontSize.value + 5).sp else (baseViFontSize.value + 3).sp
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                } else if (activeTab == 1) {
                    // TAB 1: Đọc tập trung (Focus Solo Reader Mode)
                    if (sentences.isEmpty()) {
                        Column(
                            modifier = Modifier.fillMaxSize().padding(16.dp),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(Icons.Filled.Visibility, contentDescription = null, modifier = Modifier.size(48.dp), tint = themeTextColor.copy(alpha = 0.4f))
                            Spacer(modifier = Modifier.height(12.dp))
                            Text("Chưa có câu nào để đọc tập trung", fontWeight = FontWeight.Bold, color = themeTextColor)
                            Text("Vui lòng tải hoặc duyệt một trang chứa bài báo học tiếng Hàn.", fontSize = 12.sp, color = themeTextColor.copy(alpha = 0.6f))
                        }
                    } else {
                        val activeIdx = if (activeIndex >= 0 && activeIndex < sentences.size) activeIndex else 0
                        val currentSentence = sentences[activeIdx]
                        
                        // Focus card with custom scroll and styling
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState())
                                .padding(16.dp),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = "CÂU ${activeIdx + 1} / ${sentences.size}",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = themeBg,
                                modifier = Modifier
                                    .background(themePrimary, RoundedCornerShape(6.dp))
                                    .padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                            
                            Spacer(modifier = Modifier.height(24.dp))
                            
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .border(2.dp, themePrimary.copy(alpha = 0.3f), RoundedCornerShape(20.dp)),
                                shape = RoundedCornerShape(20.dp),
                                colors = CardDefaults.cardColors(
                                    containerColor = themeCardBg
                                ),
                                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                            ) {
                                Column(
                                    modifier = Modifier.padding(24.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    val fontStyle = when (fontStyleSelected) {
                                        "Serif" -> FontFamily.Serif
                                        "Cozy Monospace" -> FontFamily.Monospace
                                        else -> FontFamily.Default
                                    }

                                    ClickableKoreanSentence(
                                        text = currentSentence.first,
                                        fontSize = (baseKoFontSize.value + 4).sp,
                                        fontWeight = FontWeight.Bold,
                                        color = themeTextColor,
                                        lineHeight = (baseKoFontSize.value + 12).sp,
                                        onWordClick = onWordClicked,
                                        fontFamily = fontStyle
                                    )
                                    
                                    if (showBilingual) {
                                        Spacer(modifier = Modifier.height(20.dp))
                                        Divider(color = themeTextColor.copy(alpha = 0.12f), thickness = 1.dp)
                                        Spacer(modifier = Modifier.height(20.dp))
                                        
                                        Text(
                                            text = currentSentence.second,
                                            fontSize = (baseViFontSize.value + 3).sp,
                                            fontWeight = FontWeight.Medium,
                                            color = themeEmerald, // Dynamic theme emerald color
                                            textAlign = TextAlign.Center,
                                            lineHeight = (baseViFontSize.value + 8).sp
                                        )
                                    }
                                }
                            }
                            
                            Spacer(modifier = Modifier.height(20.dp))
                            Text(
                                text = "Chạm vào từng từ Hàn để xem giải nghĩa ngay lập tức",
                                fontSize = 11.sp,
                                color = themeTextColor.copy(alpha = 0.6f),
                                fontStyle = FontStyle.Italic
                            )
                        }
                    }
                } else if (activeTab == 2) {
                    // TAB 2: Notebook study hub
                    Column(modifier = Modifier.fillMaxSize()) {
                        // Sub-navigation tab row (0 = Web Extracted, 1 = Personal Notebook)
                        TabRow(
                            selectedTabIndex = vocabSubTab,
                            containerColor = Color.Transparent,
                            contentColor = themePrimary,
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp)
                        ) {
                            Tab(
                                selected = vocabSubTab == 0,
                                onClick = { vocabSubTab = 0 },
                                text = { Text("Bài học hôm nay (${vocabList.size})", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = if (vocabSubTab == 0) themePrimary else themeTextColor.copy(alpha = 0.6f)) }
                            )
                            Tab(
                                selected = vocabSubTab == 1,
                                onClick = { vocabSubTab = 1 },
                                text = { Text("Đã lưu cá nhân (${storedVocabularies.size})", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = if (vocabSubTab == 1) themePrimary else themeTextColor.copy(alpha = 0.6f)) }
                            )
                        }
                        
                        if (vocabSubTab == 0) {
                            // Subtab 0: Automatically Extracted Vocabularies
                            Column(modifier = Modifier.fillMaxSize()) {
                                // Add playVocabFirst switch options
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp)
                                        .background(themeCardBg, RoundedCornerShape(12.dp))
                                        .border(1.dp, themePrimary.copy(alpha = 0.25f), RoundedCornerShape(12.dp))
                                        .padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Phát tất cả từ vựng trước khi đọc bài",
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 12.sp,
                                            color = themeTextColor
                                        )
                                        Text(
                                            text = "Đọc luân phiên song ngữ Hàn - Việt toàn bộ từ vựng trước khi phát bài đọc",
                                            fontSize = 10.sp,
                                            color = themeTextColor.copy(alpha = 0.65f),
                                            lineHeight = 13.sp
                                        )
                                    }
                                    Switch(
                                        checked = playVocabFirst,
                                        onCheckedChange = { onTogglePlayVocabFirst() },
                                        colors = SwitchDefaults.colors(checkedThumbColor = themePrimary, checkedTrackColor = themePrimary.copy(alpha = 0.5f)),
                                        modifier = Modifier.scale(0.85f)
                                    )
                                }

                                // Giant active card if playing vocabulary
                                val activeVocabIdx = activeVocabPlayIndex ?: -1
                                val activeItem = if (playbackQueueMode == BrowserViewModel.QueueMode.VOCABULARY && activeVocabIdx >= 0 && activeVocabIdx < vocabList.size) vocabList[activeVocabIdx] else null

                                if (activeItem != null) {
                                    Card(
                                        colors = CardDefaults.cardColors(containerColor = themePrimary.copy(alpha = 0.12f)),
                                        elevation = CardDefaults.cardElevation(defaultElevation = 6.dp),
                                        shape = RoundedCornerShape(16.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 6.dp)
                                            .border(2.dp, themePrimary, RoundedCornerShape(16.dp))
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(16.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally
                                        ) {
                                            Text("TỪ VỰNG ĐANG PHÁT", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = themePrimary)
                                            Spacer(modifier = Modifier.height(10.dp))
                                            Text(activeItem.word, fontSize = 28.sp, fontWeight = FontWeight.Black, color = themeTextColor)
                                            Text(activeItem.translation, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = themeEmerald, textAlign = TextAlign.Center)
                                        }
                                    }
                                }

                                if (isExtractingVocab) {
                                    Column(
                                        modifier = Modifier.weight(1f).fillMaxWidth(),
                                        verticalArrangement = Arrangement.Center,
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        CircularProgressIndicator(color = themePrimary)
                                        Spacer(modifier = Modifier.height(12.dp))
                                        Text("Đang lọc từ vựng bật lên...", fontSize = 13.sp, color = themeTextColor.copy(alpha = 0.7f))
                                    }
                                } else if (vocabList.isEmpty()) {
                                    Column(
                                        modifier = Modifier.weight(1f).fillMaxWidth().padding(24.dp),
                                        verticalArrangement = Arrangement.Center,
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(40.dp), tint = themeTextColor.copy(alpha = 0.4f))
                                        Spacer(modifier = Modifier.height(8.dp))
                                        Text("Chưa lọc được từ nào nổi bật Hôm nay", fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = themeTextColor)
                                        Text("Nhấn vào các từ tiếng Hàn ở phần song ngữ để tự lưu lưu bút cá nhân!", fontSize = 11.sp, color = themeTextColor.copy(alpha = 0.6f), textAlign = TextAlign.Center)
                                    }
                                } else {
                                    LazyColumn(
                                        state = vocabListState,
                                        modifier = Modifier.weight(1f).fillMaxWidth(),
                                        contentPadding = PaddingValues(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        itemsIndexed(vocabList) { idx, vocab ->
                                            val isVocabActive = playbackQueueMode == BrowserViewModel.QueueMode.VOCABULARY && idx == activeVocabPlayIndex
                                            Card(
                                                colors = CardDefaults.cardColors(
                                                    containerColor = if (isVocabActive) themePrimary.copy(alpha = 0.15f) else themeCardBg
                                                ),
                                                shape = RoundedCornerShape(12.dp),
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clickable { onVocabClicked(idx) }
                                                    .border(
                                                        width = if (isVocabActive) 2.dp else 1.dp,
                                                        color = if (isVocabActive) themePrimary else themeTextColor.copy(alpha = 0.1f),
                                                        shape = RoundedCornerShape(12.dp)
                                                    )
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(12.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Column(modifier = Modifier.weight(1f)) {
                                                        Text(vocab.word, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = themeTextColor)
                                                        Text(vocab.translation, fontSize = 14.sp, color = themeEmerald)
                                                    }
                                                    IconButton(onClick = { audioManager?.speakSingleWord(vocab.word) }) {
                                                        Icon(Icons.Filled.VolumeUp, contentDescription = "Đọc thử", tint = themePrimary)
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        } else {
                            // Subtab 1: Personal Saved Notebook with advanced sort and deletion
                            Column(modifier = Modifier.fillMaxSize()) {
                                // Sorting selector row
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("Sắp xếp:", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = themeTextColor.copy(alpha = 0.7f))
                                    
                                    val sortingModes = listOf<Pair<BrowserViewModel.VocabSortOrder, String>>(
                                        BrowserViewModel.VocabSortOrder.CHRONOLOGICAL to "Mới nhất",
                                        BrowserViewModel.VocabSortOrder.ALPHA_KO to "A-Z",
                                        BrowserViewModel.VocabSortOrder.WORD_LENGTH to "Tần suất"
                                    )
                                    
                                    sortingModes.forEach { (order, label) ->
                                        val isSel = vocabSortOrder == order
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(if (isSel) themePrimary else themeCardBg)
                                                .border(1.dp, if (isSel) themePrimary else themeTextColor.copy(alpha = 0.1f), RoundedCornerShape(8.dp))
                                                .clickable { onSortOrderChanged(order) }
                                                .padding(horizontal = 10.dp, vertical = 5.dp)
                                        ) {
                                            Text(
                                                text = label,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = if (isSel) themeBg else themeTextColor.copy(alpha = 0.8f)
                                            )
                                        }
                                    }
                                }

                                if (storedVocabularies.isEmpty()) {
                                    Column(
                                        modifier = Modifier.weight(1f).fillMaxWidth().padding(24.dp),
                                        verticalArrangement = Arrangement.Center,
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Icon(Icons.Filled.Class, contentDescription = null, modifier = Modifier.size(40.dp), tint = themeTextColor.copy(alpha = 0.4f))
                                        Spacer(modifier = Modifier.height(8.dp))
                                        Text("Sổ tay học tập đang trống", fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = themeTextColor)
                                        Text("Hãy mở mục song ngữ, chạm vào từ cần học rồi click 'Lưu sổ tay' để lưu trữ lâu dài nhé!", fontSize = 11.sp, color = themeTextColor.copy(alpha = 0.6f), textAlign = TextAlign.Center)
                                    }
                                } else {
                                    LazyColumn(
                                        modifier = Modifier.weight(1f).fillMaxWidth(),
                                        contentPadding = PaddingValues(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        items(items = storedVocabularies, key = { it.word }) { vocab ->
                                            Card(
                                                colors = CardDefaults.cardColors(containerColor = themeCardBg),
                                                shape = RoundedCornerShape(12.dp),
                                                modifier = Modifier.fillMaxWidth().border(1.dp, themeTextColor.copy(alpha = 0.1f), RoundedCornerShape(12.dp))
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(12.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Column(modifier = Modifier.weight(1f)) {
                                                        Text(vocab.word, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = themeTextColor)
                                                        Spacer(modifier = Modifier.height(2.dp))
                                                        Text(vocab.translation, fontSize = 14.sp, color = themeEmerald)
                                                    }
                                                    
                                                    Row {
                                                        IconButton(onClick = { audioManager?.speakSingleWord(vocab.word) }) {
                                                            Icon(Icons.Filled.VolumeUp, contentDescription = "Phát âm", tint = themePrimary)
                                                        }
                                                        IconButton(onClick = { onDeleteStoredWord(vocab.word) }) {
                                                            Icon(Icons.Filled.Delete, contentDescription = "Xóa khỏi sổ tay", tint = Color(0xFFEF4444).copy(alpha = 0.85f))
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                } // Ends 'else' of isConfigMode
            } // Ends Box wrapper

            // Player Bar Controller Interface
            Surface(
                tonalElevation = 6.dp,
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.35f)
            ) {
                if (isConfigMode) {
                    // Big button to apply and start reading and save defaults
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = {
                                val editor = sharedPrefs.edit()
                                editor.putInt("scaleLevel", scaleLevel)
                                editor.putFloat("lineSpacing", lineSpacing)
                                editor.putString("fontStyleSelected", fontStyleSelected)
                                editor.putInt("themeMode", themeMode)
                                editor.putBoolean("showBilingual", showBilingual)
                                editor.putInt("bilingualPosition", bilingualPosition)
                                editor.putInt("paddingLevel", paddingLevel)
                                editor.putBoolean("autoNextByTts", autoNextByTts)
                                
                                // TTS settings from ViewModel / state arguments
                                editor.putString("speechMode", speechMode.name)
                                editor.putFloat("speed", speed)
                                editor.putFloat("pitch", pitch)
                                editor.putString("selectedKoVoice", selectedKoVoice)
                                editor.putString("selectedViVoice", selectedViVoice)
                                editor.putBoolean("playVocabFirst", playVocabFirst)
                                editor.apply()
                                
                                Toast.makeText(context, "Lưu cài đặt mặc định thành công!", Toast.LENGTH_SHORT).show()
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(52.dp),
                            border = BorderStroke(1.5.dp, themePrimary),
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = themePrimary
                            )
                        ) {
                            Icon(
                                Icons.Filled.Save,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                "Lưu mặc định",
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp
                            )
                        }

                        Button(
                            onClick = {
                                onConfigModeChanged(false)
                                if (!isPlaying) {
                                    onPlayPause()
                                }
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = themePrimary
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1.3f)
                                .height(52.dp)
                        ) {
                            Icon(
                                Icons.Filled.Hearing,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                "Bắt đầu Đọc & TTS",
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                color = if (themeMode == 1 || themeMode == 2) Color.White else Color.Black
                            )
                        }
                    }
                } else {
                    // COMPACT SINGLE LANE player bar
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Quick switch back to Settings Mode
                        OutlinedButton(
                            onClick = { onConfigModeChanged(true) },
                            shape = RoundedCornerShape(8.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier.height(36.dp)
                        ) {
                            Icon(
                                Icons.Filled.Settings,
                                contentDescription = "Cấu hình",
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Cài đặt", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }

                        // Compact controls
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            IconButton(
                                onClick = onPrev,
                                enabled = sentences.isNotEmpty() || (vocabList.isNotEmpty() && playbackQueueMode == BrowserViewModel.QueueMode.VOCABULARY),
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(Icons.Filled.SkipPrevious, contentDescription = "Trở về", modifier = Modifier.size(22.dp))
                            }

                            FilledIconButton(
                                onClick = onPlayPause,
                                enabled = sentences.isNotEmpty() || vocabList.isNotEmpty(),
                                colors = IconButtonDefaults.filledIconButtonColors(
                                    containerColor = MaterialTheme.colorScheme.primary
                                ),
                                modifier = Modifier.size(42.dp)
                            ) {
                                Icon(
                                    if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                    contentDescription = "Chạy/Dừng",
                                    modifier = Modifier.size(24.dp)
                                )
                            }

                            IconButton(
                                onClick = onStop,
                                enabled = sentences.isNotEmpty() || vocabList.isNotEmpty(),
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(Icons.Filled.Stop, contentDescription = "Dừng lại", modifier = Modifier.size(22.dp))
                            }

                            IconButton(
                                onClick = onNext,
                                enabled = sentences.isNotEmpty() || (vocabList.isNotEmpty() && playbackQueueMode == BrowserViewModel.QueueMode.VOCABULARY),
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(Icons.Filled.SkipNext, contentDescription = "Tiếp theo", modifier = Modifier.size(22.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun HistoryAndBookmarksSheet(
    bookmarksList: List<HistoryItem>,
    historyList: List<HistoryItem>,
    onUrlSelected: (String) -> Unit,
    onDeleteHistory: (HistoryItem) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedTab by remember { mutableStateOf(0) } // 0 = Bookmark, 1 = History

    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Đóng")
            }
        },
        title = {
            Column(modifier = Modifier.fillMaxWidth()) {
                TabRow(selectedTabIndex = selectedTab) {
                    Tab(
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        text = { Text("Được đánh dấu") }
                    )
                    Tab(
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        text = { Text("Lịch sử duyệt") }
                    )
                }
            }
        },
        text = {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(350.dp)
            ) {
                val currentItems = if (selectedTab == 0) bookmarksList else historyList
                if (currentItems.isEmpty()) {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(Icons.Filled.StarOutline, contentDescription = null, modifier = Modifier.size(40.dp), tint = MaterialTheme.colorScheme.outline)
                        Spacer(modifier = Modifier.height(8.dp))
                        Text("Trống", color = MaterialTheme.colorScheme.outline, fontSize = 14.sp)
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(currentItems.size) { index ->
                            val item = currentItems[index]
                            Card(
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onUrlSelected(item.url) }
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = item.title.ifEmpty { item.url },
                                            fontWeight = FontWeight.Medium,
                                            fontSize = 13.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = item.url,
                                            fontSize = 11.sp,
                                            color = MaterialTheme.colorScheme.primary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Icon(
                                        Icons.Filled.ArrowOutward,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    )
}

private fun String.toIntOrNull(): Int? {
    return try {
        this.toInt()
    } catch (e: Exception) {
        null
    }
}

private data class SpeechModeOption(
    val mode: TextToSpeechManager.SpeechMode,
    val label: String,
    val icon: androidx.compose.ui.graphics.vector.ImageVector
)

