package com.example.ui.browser

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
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
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.entity.HistoryItem
import kotlinx.coroutines.launch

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

    // Active reference to WebView instance
    var webViewInstance by remember { mutableStateOf<WebView?>(null) }

    // TTS Setup
    val isPlaying by viewModel.isPlayingTextToSpeech.collectAsStateWithLifecycle()
    val activeIndex by viewModel.activeSentenceIndex.collectAsStateWithLifecycle()
    val speechMode by viewModel.speechMode.collectAsStateWithLifecycle()
    val playbackSpeed by viewModel.playbackSpeed.collectAsStateWithLifecycle()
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

                // Bilingual Webpage Translate Button
                FloatingActionButton(
                    onClick = {
                        if (isWebTranslating) return@FloatingActionButton
                        webViewInstance?.evaluateJavascript(
                            "window.hanViSelector.translatePage();",
                            null
                        )
                    },
                    containerColor = if (isWebTranslating) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.testTag("translate_web_fab")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (isWebTranslating) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                color = MaterialTheme.colorScheme.onSecondary,
                                strokeWidth = 2.dp
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Đang dịch...", fontSize = 13.sp)
                        } else {
                            Icon(Icons.Filled.Translate, contentDescription = "Dịch")
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Dịch Song Ngữ", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                // Immersive TTS Reader Launcher Button
                FloatingActionButton(
                    onClick = {
                        webViewInstance?.evaluateJavascript(
                            "window.hanViSelector.extractTextForReader();",
                            null
                        )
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
                        viewModel.addVocabularyItem(word)
                        Toast.makeText(context, "Đã lưu từ '$word' vào học bạ trung - cao!", Toast.LENGTH_SHORT).show()
                    }
                )
            }
        }
    }
}

@Composable
fun ClickableKoreanSentence(
    text: String,
    fontSize: androidx.compose.ui.unit.TextUnit,
    fontWeight: FontWeight,
    color: Color,
    lineHeight: androidx.compose.ui.unit.TextUnit,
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
            lineHeight = lineHeight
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
    onWordClicked: (String) -> Unit
) {
    val listState = rememberLazyListState()
    val vocabListState = rememberLazyListState()
    var activeTab by remember { mutableStateOf(0) } // 0 = Bilingual sentences, 1 = Vocabulary review
    
    var isFullScreen by remember { mutableStateOf(true) } // Sẽ mặc định mở rộng toàn màn hình
    var scaleLevel by remember { mutableStateOf(1) } // 0 = Small, 1 = Medium, 2 = Large, 3 = XLarge

    val baseKoFontSize = when(scaleLevel) {
        0 -> 16.sp
        1 -> 20.sp
        2 -> 24.sp
        else -> 28.sp
    }
    
    val baseViFontSize = when(scaleLevel) {
        0 -> 13.sp
        1 -> 16.sp
        2 -> 19.sp
        else -> 22.sp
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
            activeTab = 1
        } else if (playbackQueueMode == BrowserViewModel.QueueMode.SENTENCES && activeIndex >= 0) {
            activeTab = 0
        }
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
                    colors = listOf(
                        MaterialTheme.colorScheme.surfaceColorAtElevation(4.dp),
                        MaterialTheme.colorScheme.surface
                    )
                ),
                shape = RoundedCornerShape(
                    topStart = if (isFullScreen) 0.dp else 28.dp, 
                    topEnd = if (isFullScreen) 0.dp else 28.dp
                )
            )
            .border(
                width = 1.dp, 
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f), 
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
                        Icons.Filled.Hearing,
                        contentDescription = "Karaoke Mode",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(end = 8.dp)
                    )
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "Đọc Song Ngữ & TTS",
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            if (isFullScreen) {
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    "[TOÀN MÀN HÌNH]",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier
                                        .background(MaterialTheme.colorScheme.primaryContainer, RoundedCornerShape(4.dp))
                                        .padding(horizontal = 4.dp, vertical = 2.dp)
                                )
                            }
                        }
                        Text(
                            "Chạm từ tiếng Hàn để tra và bộ lọc lưu tự động",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    // Zoom level button
                    IconButton(
                        onClick = { scaleLevel = (scaleLevel + 1) % 4 },
                        modifier = Modifier
                            .padding(end = 6.dp)
                            .background(MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f), CircleShape)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically, 
                            modifier = Modifier.padding(horizontal = 4.dp),
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                Icons.Filled.FormatSize,
                                contentDescription = "Cỡ chữ",
                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = when(scaleLevel) {
                                    0 -> "-"
                                    1 -> ""
                                    2 -> "+"
                                    else -> "++"
                                },
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Black,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                    }

                    // Full Screen Toggle button
                    IconButton(
                        onClick = { isFullScreen = !isFullScreen },
                        modifier = Modifier
                            .padding(end = 6.dp)
                            .background(MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f), CircleShape)
                    ) {
                        Icon(
                            imageVector = if (isFullScreen) Icons.Filled.FullscreenExit else Icons.Filled.Fullscreen,
                            contentDescription = "Toàn màn hình",
                            tint = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }

                    // Close button
                    IconButton(
                        onClick = onClose,
                        modifier = Modifier.background(MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f), CircleShape)
                    ) {
                        Icon(Icons.Filled.Close, contentDescription = "Đóng", tint = MaterialTheme.colorScheme.onSecondaryContainer)
                    }
                }
            }

            Divider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))

            // Tab selection for Bilingual sentences vs. Prominent/Intermediate Vocabularies
            TabRow(
                selectedTabIndex = activeTab,
                containerColor = Color.Transparent,
                contentColor = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 16.dp)
            ) {
                Tab(
                    selected = activeTab == 0,
                    onClick = { activeTab = 0 },
                    text = { 
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.Article, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Đoạn song ngữ", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        } 
                    }
                )
                Tab(
                    selected = activeTab == 1,
                    onClick = { activeTab = 1 },
                    text = { 
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp), tint = Color(0xFFF59E0B))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Từ vựng trung - cao", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            if (vocabList.isNotEmpty()) {
                                Spacer(modifier = Modifier.width(6.dp))
                                Box(
                                    modifier = Modifier
                                        .background(MaterialTheme.colorScheme.primary, CircleShape)
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = vocabList.size.toString(),
                                        color = Color.White,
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

            // Swipeable or simple container columns
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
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
                        LazyColumn(
                            state = listState,
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            itemsIndexed(sentences) { idx, item ->
                                val isActive = playbackQueueMode == BrowserViewModel.QueueMode.SENTENCES && idx == activeIndex
                                Card(
                                    colors = CardDefaults.cardColors(
                                        containerColor = if (isActive) {
                                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f)
                                        } else {
                                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f)
                                        }
                                    ),
                                    elevation = CardDefaults.cardElevation(
                                        defaultElevation = if (isActive) 6.dp else 0.dp
                                    ),
                                    shape = RoundedCornerShape(16.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .combinedClickable(
                                            onClick = { onSentenceClicked(idx) }
                                        )
                                        .border(
                                            width = if (isActive) 2.5.dp else 1.dp,
                                            color = if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f),
                                            shape = RoundedCornerShape(16.dp)
                                        )
                                ) {
                                    Column(
                                        modifier = Modifier.padding(16.dp)
                                    ) {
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
                                                    color = if (isActive) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                                                    lineHeight = if (isActive) (baseKoFontSize.value + 8).sp else (baseKoFontSize.value + 6).sp,
                                                    onWordClick = onWordClicked
                                                )
                                            }
                                            if (isActive) {
                                                Icon(
                                                    Icons.Filled.VolumeUp,
                                                    contentDescription = "Đang đọc",
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier
                                                        .size(24.dp)
                                                        .padding(start = 6.dp)
                                                )
                                            }
                                        }
                                        Spacer(modifier = Modifier.height(10.dp))
                                        Text(
                                            text = item.second, // Vietnamese 
                                            fontSize = if (isActive) (baseViFontSize.value + 1).sp else baseViFontSize,
                                            fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal,
                                            color = if (isActive) MaterialTheme.colorScheme.primary else Color(0xFF047857), // Rich emerald color for translation
                                            lineHeight = if (isActive) (baseViFontSize.value + 6).sp else (baseViFontSize.value + 4).sp
                                        )
                                    }
                                }
                            }
                        }
                    }
                } else {
                    // TAB 1: Filtered Intermediate/Advanced Vocabulary Review
                    Column(
                        modifier = Modifier.fillMaxSize()
                    ) {
                        // Switch option to play vocabulary before the paragraph
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 6.dp)
                                .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f), RoundedCornerShape(12.dp))
                                .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.15f), RoundedCornerShape(12.dp))
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Phát tất cả từ vựng trước khi đọc bài",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                                Text(
                                    text = "Đọc luân phiên Việt - Hàn toàn bộ từ mới trước khi phát bài đọc",
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f),
                                    lineHeight = 14.sp
                                )
                            }
                            Switch(
                                checked = playVocabFirst,
                                onCheckedChange = { onTogglePlayVocabFirst() },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = MaterialTheme.colorScheme.primary
                                )
                            )
                        }

                        // Giant highlighted card for the active playing vocabulary word!
                        val activeVocabIdx = activeVocabPlayIndex ?: -1
                        val activeItem = if (playbackQueueMode == BrowserViewModel.QueueMode.VOCABULARY && activeVocabIdx >= 0 && activeVocabIdx < vocabList.size) vocabList[activeVocabIdx] else null

                        if (activeItem != null) {
                            Card(
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.95f)
                                ),
                                elevation = CardDefaults.cardElevation(defaultElevation = 8.dp),
                                shape = RoundedCornerShape(18.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 12.dp)
                                    .border(2.5.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(18.dp))
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(20.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            Icons.Filled.AutoAwesome,
                                            contentDescription = null,
                                            tint = Color(0xFFF59E0B),
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = "FOCUS MODE - TỪ VỰNG ĐANG ĐỌC",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = MaterialTheme.colorScheme.primary,
                                            letterSpacing = 1.sp
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(14.dp))
                                    Text(
                                        text = activeItem.word,
                                        fontSize = 34.sp,
                                        fontWeight = FontWeight.Black,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        textAlign = TextAlign.Center
                                    )
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = activeItem.translation,
                                        fontSize = 22.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFF047857), // Rich green translation
                                        textAlign = TextAlign.Center,
                                        lineHeight = 28.sp
                                    )
                                    Spacer(modifier = Modifier.height(10.dp))
                                    Box(
                                        modifier = Modifier
                                            .background(Color(0xFFFEF3C7), RoundedCornerShape(6.dp))
                                            .border(1.dp, Color(0xFFF59E0B).copy(alpha = 0.4f), RoundedCornerShape(6.dp))
                                            .padding(horizontal = 10.dp, vertical = 3.dp)
                                    ) {
                                        Text(
                                            text = "TOPIK II • Từ Vựng Đọc Lọc",
                                            color = Color(0xFFD97706),
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }

                        if (isExtractingVocab) {
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth(),
                                verticalArrangement = Arrangement.Center,
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                CircularProgressIndicator(color = Color(0xFFF59E0B))
                                Spacer(modifier = Modifier.height(16.dp))
                                Text("Đang phân tích & lọc từ vựng trung - cao cấp...", fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text("Dịch thuật chuẩn xác qua động cơ song ngữ", fontSize = 11.sp, color = MaterialTheme.colorScheme.outline)
                            }
                        } else if (vocabList.isEmpty()) {
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth()
                                    .padding(32.dp),
                                verticalArrangement = Arrangement.Center,
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(48.dp), tint = MaterialTheme.colorScheme.outline)
                                Spacer(modifier = Modifier.height(12.dp))
                                Text("Không lọc được từ vựng nổi bật", fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
                                Text("Chạm từ vựng tiếng Hàn ở phần song ngữ để học bạ ghi lại!", fontSize = 12.sp, color = MaterialTheme.colorScheme.outline, textAlign = TextAlign.Center)
                            }
                        } else {
                            LazyColumn(
                                state = vocabListState,
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth(),
                                contentPadding = PaddingValues(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                itemsIndexed(vocabList) { idx, vocab ->
                                    val isVocabActive = playbackQueueMode == BrowserViewModel.QueueMode.VOCABULARY && idx == activeVocabPlayIndex
                                    Card(
                                        colors = CardDefaults.cardColors(
                                            containerColor = if (isVocabActive) {
                                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.9f)
                                            } else {
                                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)
                                            }
                                        ),
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { onVocabClicked(idx) }
                                            .border(
                                                width = if (isVocabActive) 2.dp else 1.dp,
                                                color = if (isVocabActive) MaterialTheme.colorScheme.primary else Color.Transparent,
                                                shape = RoundedCornerShape(14.dp)
                                            )
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(14.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Row(verticalAlignment = Alignment.CenterVertically) {
                                                    Text(
                                                        text = vocab.word,
                                                        fontSize = if (isVocabActive) 22.sp else 18.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = if (isVocabActive) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
                                                    )
                                                    Spacer(modifier = Modifier.width(8.dp))
                                                    Box(
                                                        modifier = Modifier
                                                            .background(Color(0xFFFFFAF0), RoundedCornerShape(4.dp))
                                                            .border(1.dp, Color(0xFFF59E0B).copy(alpha = 0.4f), RoundedCornerShape(4.dp))
                                                            .padding(horizontal = 6.dp, vertical = 2.dp)
                                                    ) {
                                                        Text(
                                                            text = "TOPIK II",
                                                            color = Color(0xFFD97706),
                                                            fontSize = 9.sp,
                                                            fontWeight = FontWeight.ExtraBold
                                                        )
                                                    }
                                                }
                                                Spacer(modifier = Modifier.height(4.dp))
                                                Text(
                                                    text = vocab.translation,
                                                    fontSize = if (isVocabActive) 17.sp else 14.sp,
                                                    color = if (isVocabActive) MaterialTheme.colorScheme.primary else Color(0xFF047857),
                                                    fontWeight = if (isVocabActive) FontWeight.Bold else FontWeight.Medium
                                                )
                                            }

                                            IconButton(
                                                onClick = { onVocabClicked(idx) },
                                                colors = IconButtonDefaults.iconButtonColors(
                                                    contentColor = if (isVocabActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                                                )
                                            ) {
                                                Icon(
                                                    imageVector = if (isVocabActive) Icons.Filled.VolumeUp else Icons.Filled.VolumeDown,
                                                    contentDescription = "Nghe từ vựng",
                                                    modifier = Modifier.size(24.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Player Bar Controller Interface
            Surface(
                tonalElevation = 6.dp,
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.35f)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(16.dp)
                ) {
                    // Controls (Mode select & Speed select)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Play options: Mode
                        Column {
                            Text("Chế độ đọc TTS", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant)
                                    .padding(2.dp)
                            ) {
                                val modes = listOf(
                                    SpeechModeOption(TextToSpeechManager.SpeechMode.BOTH_KO_VI, "Song Ngữ", Icons.Filled.CompareArrows),
                                    SpeechModeOption(TextToSpeechManager.SpeechMode.KO_ONLY, "Hàn", Icons.Filled.Translate),
                                    SpeechModeOption(TextToSpeechManager.SpeechMode.VI_ONLY, "Việt", Icons.Filled.Language)
                                )
                                modes.forEach { option ->
                                    val isSel = speechMode == option.mode
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(if (isSel) MaterialTheme.colorScheme.primary else Color.Transparent)
                                            .clickable { onSpeechModeChanged(option.mode) }
                                            .padding(horizontal = 8.dp, vertical = 4.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(option.icon, contentDescription = null, modifier = Modifier.size(12.dp), tint = if (isSel) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant)
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(option.label, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = if (isSel) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                }
                            }
                        }

                        // Play options: Speed
                        Column(horizontalAlignment = Alignment.End) {
                            Text("Tốc độ", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant)
                                    .padding(2.dp)
                            ) {
                                val speeds = listOf(0.8f, 1.0f, 1.25f)
                                speeds.forEach { spItem ->
                                    val isSel = speed == spItem
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(if (isSel) MaterialTheme.colorScheme.primary else Color.Transparent)
                                            .clickable { onSpeedChanged(spItem) }
                                            .padding(horizontal = 10.dp, vertical = 4.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text("${spItem}x", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = if (isSel) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    // Player Buttons
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = onPrev,
                            enabled = sentences.isNotEmpty() || (vocabList.isNotEmpty() && playbackQueueMode == BrowserViewModel.QueueMode.VOCABULARY),
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(Icons.Filled.SkipPrevious, contentDescription = "Trở về", modifier = Modifier.size(28.dp))
                        }

                        Spacer(modifier = Modifier.width(16.dp))

                        FilledIconButton(
                            onClick = onPlayPause,
                            enabled = sentences.isNotEmpty() || vocabList.isNotEmpty(),
                            colors = IconButtonDefaults.filledIconButtonColors(
                                containerColor = MaterialTheme.colorScheme.primary
                            ),
                            modifier = Modifier.size(56.dp)
                        ) {
                            Icon(
                                if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                contentDescription = "Chạy/Dừng",
                                modifier = Modifier.size(32.dp)
                            )
                        }

                        Spacer(modifier = Modifier.width(16.dp))

                        IconButton(
                            onClick = onStop,
                            enabled = sentences.isNotEmpty() || vocabList.isNotEmpty(),
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(Icons.Filled.Stop, contentDescription = "Dừng lại", modifier = Modifier.size(28.dp))
                        }

                        Spacer(modifier = Modifier.width(16.dp))

                        IconButton(
                            onClick = onNext,
                            enabled = sentences.isNotEmpty() || (vocabList.isNotEmpty() && playbackQueueMode == BrowserViewModel.QueueMode.VOCABULARY),
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(Icons.Filled.SkipNext, contentDescription = "Tiếp theo", modifier = Modifier.size(28.dp))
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

