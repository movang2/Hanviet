package com.example.ui.browser

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.database.AppDatabase
import com.example.data.entity.HistoryItem
import com.example.data.repository.HistoryRepository
import com.example.network.TranslationEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import com.example.data.entity.VocabularyEntity
import com.example.data.dao.VocabularyDao

class BrowserViewModel(application: Application) : AndroidViewModel(application) {
    private val repository: HistoryRepository
    private val database = AppDatabase.getDatabase(application)
    private val vocabDao = database.vocabularyDao()
    private val sharedPrefs = application.getSharedPreferences("reader_default_settings", android.content.Context.MODE_PRIVATE)
    
    val bookmarks: StateFlow<List<HistoryItem>>
    val recentHistory: StateFlow<List<HistoryItem>>
    
    // Persistent Vocabulary Study Notebook Flow
    val storedVocabularies: StateFlow<List<VocabularyEntity>> = vocabDao.getAllVocabularyFlow().stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    init {
        repository = HistoryRepository(database.historyDao())
        
        bookmarks = repository.bookmarks.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )
        recentHistory = repository.recentHistory.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )
    }

    // UI States
    private val _urlInput = MutableStateFlow("https://imnews.imbc.com/")
    val urlInput = _urlInput.asStateFlow()

    private val _currentUrl = MutableStateFlow("https://imnews.imbc.com/")
    val currentUrl = _currentUrl.asStateFlow()

    private val _pageTitle = MutableStateFlow("")
    val pageTitle = _pageTitle.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    val isLoading = _isLoading.asStateFlow()

    private val _isBookmarked = MutableStateFlow(false)
    val isBookmarked = _isBookmarked.asStateFlow()

    // Vocabulary Sorting Modes
    enum class VocabSortOrder {
        CHRONOLOGICAL, ALPHA_KO, WORD_LENGTH
    }
    private val _vocabSortOrder = MutableStateFlow(VocabSortOrder.CHRONOLOGICAL)
    val vocabSortOrder = _vocabSortOrder.asStateFlow()

    fun setVocabSortOrder(order: VocabSortOrder) {
        _vocabSortOrder.value = order
    }

    // Interactive Word Detail Popup States (for study click lookup)
    data class WordDetail(val word: String, val translation: String, val isSaved: Boolean)
    private val _activeWordDetail = MutableStateFlow<WordDetail?>(null)
    val activeWordDetail = _activeWordDetail.asStateFlow()

    // Web translation states
    private val _isWebTranslating = MutableStateFlow(false)
    val isWebTranslating = _isWebTranslating.asStateFlow()

    private val _webTranslationCount = MutableStateFlow<Int?>(null)
    val webTranslationCount = _webTranslationCount.asStateFlow()

    // Translation engine state
    private val _translationEngine = MutableStateFlow(TranslationEngine.selectedEngine)
    val translationEngine = _translationEngine.asStateFlow()

    fun isGeminiActive(): Boolean {
        return TranslationEngine.isGeminiAvailable()
    }

    fun setTranslationEngine(engine: TranslationEngine.EngineType) {
        TranslationEngine.selectedEngine = engine
        _translationEngine.value = engine
    }

    fun toggleTranslationEngine() {
        val next = if (_translationEngine.value == TranslationEngine.EngineType.GOOGLE) {
            TranslationEngine.EngineType.GEMINI
        } else {
            TranslationEngine.EngineType.GOOGLE
        }
        setTranslationEngine(next)
    }

    // Immersive Reader states
    private val _isReaderActive = MutableStateFlow(false)
    val isReaderActive = _isReaderActive.asStateFlow()

    private val _isTranslatingReader = MutableStateFlow(false)
    val isTranslatingReader = _isTranslatingReader.asStateFlow()

    // List of Pair(Korean sentence, Vietnamese translation)
    private val _readerSentences = MutableStateFlow<List<Pair<String, String>>>(emptyList())
    val readerSentences = _readerSentences.asStateFlow()

    // Active playing index in the Reader
    private val _activeSentenceIndex = MutableStateFlow(-1)
    val activeSentenceIndex = _activeSentenceIndex.asStateFlow()

    private val _isPlayingTextToSpeech = MutableStateFlow(false)
    val isPlayingTextToSpeech = _isPlayingTextToSpeech.asStateFlow()

    private val _speechMode = MutableStateFlow(
        run {
            val savedName = sharedPrefs.getString("speechMode", TextToSpeechManager.SpeechMode.BOTH_KO_VI.name)
            try {
                TextToSpeechManager.SpeechMode.valueOf(savedName ?: TextToSpeechManager.SpeechMode.BOTH_KO_VI.name)
            } catch (e: Exception) {
                TextToSpeechManager.SpeechMode.BOTH_KO_VI
            }
        }
    )
    val speechMode = _speechMode.asStateFlow()

    private val _playbackSpeed = MutableStateFlow(sharedPrefs.getFloat("speed", 1.0f))
    val playbackSpeed = _playbackSpeed.asStateFlow()

    private val _playbackPitch = MutableStateFlow(sharedPrefs.getFloat("pitch", 1.0f))
    val playbackPitch = _playbackPitch.asStateFlow()

    private val _selectedKoVoice = MutableStateFlow(sharedPrefs.getString("selectedKoVoice", "") ?: "")
    val selectedKoVoice = _selectedKoVoice.asStateFlow()

    private val _selectedViVoice = MutableStateFlow(sharedPrefs.getString("selectedViVoice", "") ?: "")
    val selectedViVoice = _selectedViVoice.asStateFlow()

    // Vocabulary states
    enum class QueueMode {
        VOCABULARY, SENTENCES
    }

    private val _playbackQueueMode = MutableStateFlow(QueueMode.SENTENCES)
    val playbackQueueMode = _playbackQueueMode.asStateFlow()

    private val _vocabList = MutableStateFlow<List<VocabularyItem>>(emptyList())
    // Sorted list version based on active user sorting preference
    val vocabList: StateFlow<List<VocabularyItem>> = combine(_vocabList, _vocabSortOrder) { list, order ->
        when (order) {
            VocabSortOrder.CHRONOLOGICAL -> list
            VocabSortOrder.ALPHA_KO -> list.sortedBy { it.word }
            VocabSortOrder.WORD_LENGTH -> list.sortedByDescending { it.word.length }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _isExtractingVocab = MutableStateFlow(false)
    val isExtractingVocab = _isExtractingVocab.asStateFlow()

    private val _playVocabFirst = MutableStateFlow(sharedPrefs.getBoolean("playVocabFirst", true)) // Checked by default to showcase the beautiful vocabulary player!
    val playVocabFirst = _playVocabFirst.asStateFlow()

    private val _activeVocabPlayIndex = MutableStateFlow<Int?>(-1)
    val activeVocabPlayIndex = _activeVocabPlayIndex.asStateFlow()

    fun togglePlayVocabFirst() {
        _playVocabFirst.value = !_playVocabFirst.value
    }

    fun updateUrlInput(url: String) {
        _urlInput.value = url
    }

    fun onPageStarted(url: String) {
        _currentUrl.value = url
        _urlInput.value = url
        _isLoading.value = true
        _webTranslationCount.value = null
        checkIfCurrentIsBookmarked(url)
    }

    fun onPageFinished(url: String, title: String?) {
        _isLoading.value = false
        if (title != null && title.isNotEmpty()) {
            _pageTitle.value = title
            saveHistory(title, url)
        }
    }

    private fun checkIfCurrentIsBookmarked(url: String) {
        viewModelScope.launch {
            _isBookmarked.value = repository.isBookmarked(url)
        }
    }

    fun toggleBookmark() {
        val url = _currentUrl.value
        val title = _pageTitle.value.ifEmpty { url }
        viewModelScope.launch {
            if (_isBookmarked.value) {
                repository.deleteByUrl(url)
                _isBookmarked.value = false
            } else {
                repository.insertItem(HistoryItem(title = title, url = url, isBookmark = true))
                _isBookmarked.value = true
            }
        }
    }

    private fun saveHistory(title: String, url: String) {
        viewModelScope.launch {
            // Check if last saved same URL to avoid duplicate pollution
            repository.insertItem(HistoryItem(title = title, url = url, isBookmark = false))
        }
    }

    fun loadUrl(url: String) {
        var formatted = url.trim()
        if (formatted.isNotEmpty()) {
            if (!formatted.startsWith("http://") && !formatted.startsWith("https://")) {
                // If it looks like search, search on google, else prepend https://
                formatted = if (formatted.contains(".") && !formatted.contains(" ")) {
                    "https://$formatted"
                } else {
                    "https://www.google.com/search?q=" + java.net.URLEncoder.encode(formatted, "UTF-8")
                }
            }
            _currentUrl.value = formatted
            _urlInput.value = formatted
        }
    }

    // Handles the list of webpage Korean text segments for translation
    suspend fun translateWebElements(jsonList: String): String = withContext(Dispatchers.IO) {
        _isWebTranslating.value = true
        try {
            val arr = JSONArray(jsonList)
            val translatedItems = mutableListOf<JSONObject>()
            
            // Translate sentences in parallel for speed!
            val tasks = List(arr.length()) { i ->
                val obj = arr.getJSONObject(i)
                val id = obj.getString("id")
                val text = obj.getString("text")
                async {
                    val translation = TranslationEngine.translateKoToVi(text)
                    JSONObject().apply {
                        put("id", id)
                        put("translation", translation)
                    }
                }
            }
            
            val results = tasks.awaitAll()
            val resultArr = JSONArray()
            results.forEach { resultArr.put(it) }
            
            _isWebTranslating.value = false
            return@withContext resultArr.toString()
        } catch (e: Exception) {
            _isWebTranslating.value = false
            return@withContext "[]"
        }
    }

    fun onWebTranslationFinished(count: Int) {
        _webTranslationCount.value = count
    }

    // Load extracted page text blocks for Immersive Reader Mode
    fun loadReaderContent(blocksJson: String) {
        _isReaderActive.value = true
        _isTranslatingReader.value = true
        _readerSentences.value = emptyList()
        _vocabList.value = emptyList()
        _activeSentenceIndex.value = -1
        _activeVocabPlayIndex.value = -1
        _isPlayingTextToSpeech.value = false
        _playbackQueueMode.value = QueueMode.SENTENCES

        viewModelScope.launch {
            val sentencesList = mutableListOf<String>()
            try {
                val array = JSONArray(blocksJson)
                for (i in 0 until array.length()) {
                    val block = array.getString(i)
                    // Split the block into sentences using standard punctuation splitters
                    val sentencesSplitted = block.split(Regex("(?<=[.!?])\\s+"))
                    for (sentence in sentencesSplitted) {
                        val trimmed = sentence.trim()
                        // Ensure it contains text and Korean character to avoid noise
                        if (trimmed.length > 2 && trimmed.containsKoreanRegex()) {
                            sentencesList.add(trimmed)
                        }
                    }
                }

                // Translate all sentences in parallel groups of 6 to avoid overloading
                val pairs = mutableListOf<Pair<String,String>>()
                val chunked = sentencesList.chunked(6)
                for (chunk in chunked) {
                    val translatedChunk = chunk.map { sentence ->
                        async {
                            val translation = TranslationEngine.translateKoToVi(sentence)
                            Pair(sentence, translation)
                        }
                    }.awaitAll()
                    pairs.addAll(translatedChunk)
                }

                _readerSentences.value = pairs

                // Restore reading position if we have a saved one for this URL
                val savedProgress = getSavedPosition(_currentUrl.value)
                if (savedProgress >= 0 && savedProgress < pairs.size) {
                    _activeSentenceIndex.value = savedProgress
                }

                // Extract and translate intermediate or advanced vocabularies automatically!
                extractVocabularyFromSentences(pairs)

            } catch (e: Exception) {
                // Empty state handling
            } finally {
                _isTranslatingReader.value = false
            }
        }
    }

    fun extractVocabularyFromSentences(pairs: List<Pair<String, String>>) {
        viewModelScope.launch {
            _isExtractingVocab.value = true
            try {
                _vocabList.value = emptyList()
                val wordsSet = mutableSetOf<String>()
                val beginnerKoreanWords = setOf(
                    "우리", "한국", "사람", "이름", "오늘", "내일", "어제", "지금", "아주", "매우", "정말", "진짜", "많이", "조금",
                    "하나", "개", "명", "번", "원", "네", "예", "아니", "아니요", "친구", "나라", "생각", "시간", "공부", "사랑",
                    "학교", "선생", "학생", "음식", "커피", "우유", "맥주", "영화", "노래", "서울", "바다", "하늘", "아이", "가족",
                    "부모", "아침", "점심", "저녁", "매일", "자주", "보통", "항상", "가다", "오다", "하다", "보다", "먹다", "있다",
                    "없다", "좋다", "안녕", "감사", "고맙", "미안", "죄송", "수고", "축하", "환영", "소개", "안녕", "인사", "하루",
                    "매주", "매월", "매년", "이번", "지난", "다음", "요즘"
                )

                for (pair in pairs) {
                    val tokens = pair.first.split(Regex("\\s+"))
                    for (token in tokens) {
                        val cleaned = token.filter { char ->
                            val code = char.code
                            code in 0xAC00..0xD7AF
                        }
                        if (cleaned.length < 2 || cleaned.length > 5) continue

                        // strip common suffixes
                        var baseNoun = cleaned
                        val particles = listOf("은", "는", "이", "가", "을", "를", "에", "의", "로", "으로", "과", "와", "고", "에서", "에게", "부터", "까지")
                        for (p in particles) {
                            if (cleaned.endsWith(p) && cleaned.length > p.length) {
                                val candidate = cleaned.substring(0, cleaned.length - p.length)
                                if (candidate.length >= 2) {
                                    baseNoun = candidate
                                    break
                                }
                            }
                        }

                        if (baseNoun !in beginnerKoreanWords && baseNoun.isNotEmpty()) {
                            wordsSet.add(baseNoun)
                        }
                    }
                }

                val candidates = wordsSet.toList().distinct().take(12)
                if (candidates.isNotEmpty()) {
                    val items = candidates.map { word ->
                        async {
                            val trans = TranslationEngine.translateKoToVi("단어: $word")
                            val cleaned = trans.replace("단어:", "").trim().removePrefix("đơn vị:").removePrefix("Từ:").removePrefix("từ:").trim()
                            VocabularyItem(word, cleaned)
                        }
                    }.awaitAll()
                    _vocabList.value = items
                }
            } catch (e: Exception) {
                e.printStackTrace()
            } finally {
                _isExtractingVocab.value = false
            }
        }
    }

    fun addVocabularyItem(word: String) {
        viewModelScope.launch {
            val cleaned = word.filter { char ->
                val code = char.code
                code in 0xAC00..0xD7AF
            }
            if (cleaned.length < 2) return@launch
            
            if (_vocabList.value.any { it.word == cleaned }) return@launch
            
            _isExtractingVocab.value = true
            try {
                val translation = withContext(Dispatchers.IO) {
                    val trans = TranslationEngine.translateKoToVi("단어: $cleaned")
                    trans.replace("단어:", "")
                        .trim()
                        .removePrefix("đơn vị:")
                        .removePrefix("Từ:")
                        .removePrefix("từ:")
                        .trim()
                }
                val newItem = VocabularyItem(cleaned, translation)
                _vocabList.value = _vocabList.value + newItem
            } catch (e: Exception) {
                e.printStackTrace()
            } finally {
                _isExtractingVocab.value = false
            }
        }
    }

    private fun String.containsKorean(): Boolean {
        return this.containsKoreanRegex()
    }

    fun closeReader() {
        _isReaderActive.value = false
        _readerSentences.value = emptyList()
        _vocabList.value = emptyList()
        _activeSentenceIndex.value = -1
        _activeVocabPlayIndex.value = -1
        _isPlayingTextToSpeech.value = false
        _playbackQueueMode.value = QueueMode.SENTENCES
    }

    fun setSpeechMode(mode: TextToSpeechManager.SpeechMode) {
        _speechMode.value = mode
    }

    fun setPlaybackSpeed(speed: Float) {
        _playbackSpeed.value = speed
    }

    fun setPlaybackPitch(pitch: Float) {
        _playbackPitch.value = pitch
    }

    fun setSelectedKoVoice(voice: String) {
        _selectedKoVoice.value = voice
    }

    fun setSelectedViVoice(voice: String) {
        _selectedViVoice.value = voice
    }

    fun playVocabularyItem(index: Int) {
        if (index >= 0 && index < _vocabList.value.size) {
            _playbackQueueMode.value = QueueMode.VOCABULARY
            _activeSentenceIndex.value = -1
            _activeVocabPlayIndex.value = index
            _isPlayingTextToSpeech.value = true
        } else {
            _activeVocabPlayIndex.value = -1
            _isPlayingTextToSpeech.value = false
        }
    }

    fun playSentence(index: Int) {
        if (index >= 0 && index < _readerSentences.value.size) {
            _playbackQueueMode.value = QueueMode.SENTENCES
            _activeVocabPlayIndex.value = -1
            _activeSentenceIndex.value = index
            _isPlayingTextToSpeech.value = true
        } else {
            _isPlayingTextToSpeech.value = false
            _activeSentenceIndex.value = -1
        }
    }

    fun updateActiveSentenceIndex(index: Int) {
        if (_playbackQueueMode.value == QueueMode.SENTENCES) {
            _activeSentenceIndex.value = index
            savePosition(_currentUrl.value, index)
        } else {
            _activeVocabPlayIndex.value = index
        }
    }

    fun togglePlayPause() {
        if (_readerSentences.value.isEmpty()) return
        if (_isPlayingTextToSpeech.value) {
            _isPlayingTextToSpeech.value = false
        } else {
            // Check if player should speak vocab list first!
            if (_playVocabFirst.value && _vocabList.value.isNotEmpty() && _activeSentenceIndex.value == -1 && _activeVocabPlayIndex.value == -1) {
                _playbackQueueMode.value = QueueMode.VOCABULARY
                _activeVocabPlayIndex.value = 0
                _isPlayingTextToSpeech.value = true
            } else if (_playbackQueueMode.value == QueueMode.VOCABULARY) {
                val idx = if (_activeVocabPlayIndex.value == null || _activeVocabPlayIndex.value == -1) 0 else _activeVocabPlayIndex.value ?: 0
                playVocabularyItem(idx)
            } else {
                val idx = if (_activeSentenceIndex.value == -1) 0 else _activeSentenceIndex.value
                playSentence(idx)
            }
        }
    }

    fun stopSpeech() {
        _isPlayingTextToSpeech.value = false
        _activeSentenceIndex.value = -1
        _activeVocabPlayIndex.value = -1
        _playbackQueueMode.value = QueueMode.SENTENCES
    }

    fun nextSentence() {
        if (_playbackQueueMode.value == QueueMode.VOCABULARY) {
            val nextIdx = (_activeVocabPlayIndex.value ?: -1) + 1
            if (nextIdx < _vocabList.value.size) {
                _activeVocabPlayIndex.value = nextIdx
            } else {
                // Finished vocabulary, switch to sentences!
                _playbackQueueMode.value = QueueMode.SENTENCES
                _activeVocabPlayIndex.value = -1
                if (_readerSentences.value.isNotEmpty()) {
                    _activeSentenceIndex.value = 0
                } else {
                    stopSpeech()
                }
            }
        } else {
            val nextIdx = _activeSentenceIndex.value + 1
            if (nextIdx < _readerSentences.value.size) {
                playSentence(nextIdx)
            } else {
                stopSpeech()
            }
        }
    }

    fun prevSentence() {
        if (_playbackQueueMode.value == QueueMode.VOCABULARY) {
            val prevIdx = (_activeVocabPlayIndex.value ?: -1) - 1
            if (prevIdx >= 0) {
                _activeVocabPlayIndex.value = prevIdx
            }
        } else {
            val prevIdx = _activeSentenceIndex.value - 1
            if (prevIdx >= 0) {
                playSentence(prevIdx)
            } else if (prevIdx == -1 && _playVocabFirst.value && _vocabList.value.isNotEmpty()) {
                // Revert to vocabulary playing!
                _playbackQueueMode.value = QueueMode.VOCABULARY
                _activeSentenceIndex.value = -1
                _activeVocabPlayIndex.value = _vocabList.value.size - 1
            }
        }
    }

    // Save reading progress map
    private val _savedPositions = mutableMapOf<String, Int>()

    fun savePosition(url: String, index: Int) {
        if (url.isNotEmpty() && url != "file://local_import_txt" && index >= 0) {
            _savedPositions[url] = index
        }
    }

    fun getSavedPosition(url: String): Int {
        return if (url.isNotEmpty()) _savedPositions[url] ?: -1 else -1
    }

    // Load custom Local Text (.txt)
    fun loadCustomText(text: String) {
        _currentUrl.value = "file://local_import_txt"
        _pageTitle.value = "Nhập tệp văn bản"
        val jsonArray = JSONArray().apply {
            put(text)
        }
        loadReaderContent(jsonArray.toString())
    }

    // Word popup definition interactions
    fun showWordDetail(word: String) {
        viewModelScope.launch {
            val cleaned = word.filter { char ->
                val code = char.code
                code in 0xAC00..0xD7AF
            }
            if (cleaned.length < 2) return@launch

            _isExtractingVocab.value = true
            try {
                // Fetch translation, utilizing cache if already lookup before
                val translation = withContext(Dispatchers.IO) {
                    val rawTrans = TranslationEngine.translateKoToVi("단어: $cleaned")
                    rawTrans.replace("단어:", "")
                        .trim()
                        .removePrefix("đơn vị:")
                        .removePrefix("Từ:")
                        .removePrefix("từ:")
                        .trim()
                }
                val isSaved = vocabDao.exists(cleaned)
                _activeWordDetail.value = WordDetail(cleaned, translation, isSaved)
            } catch (e: Exception) {
                e.printStackTrace()
            } finally {
                _isExtractingVocab.value = false
            }
        }
    }

    fun dismissWordDetail() {
        _activeWordDetail.value = null
    }

    fun toggleSaveWord(word: String, translation: String) {
        viewModelScope.launch {
            val cleaned = word.trim()
            if (vocabDao.exists(cleaned)) {
                vocabDao.deleteByWord(cleaned)
                _activeWordDetail.value = _activeWordDetail.value?.copy(isSaved = false)
            } else {
                vocabDao.insertVocabulary(VocabularyEntity(cleaned, translation))
                _activeWordDetail.value = _activeWordDetail.value?.copy(isSaved = true)
            }
        }
    }

    fun deleteStoredWord(word: String) {
        viewModelScope.launch {
            vocabDao.deleteByWord(word)
            if (_activeWordDetail.value?.word == word) {
                _activeWordDetail.value = _activeWordDetail.value?.copy(isSaved = false)
            }
        }
    }
}

// Inline JS Korean checker
private fun CharSequence.containsKoreanRegex(): Boolean {
    for (char in this) {
        val code = char.code
        if (code in 0xAC00..0xD7AF || code in 0x1100..0x11FF || code in 0x3130..0x318F) {
            return true
        }
    }
    return false
}

data class VocabularyItem(
    val word: String,
    val translation: String
)
