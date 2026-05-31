package com.example.ui.browser

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import android.util.Log
import java.util.Locale

class TextToSpeechManager(
    private val context: Context,
    private val onSpeechProgress: (index: Int, state: SpeechState) -> Unit
) {
    enum class SpeechState { START, COMPLETED, ERROR }

    private var tts: TextToSpeech? = null
    
    var isInitialized = false
        private set
        
    private var sentences: List<Pair<String, String>> = emptyList() // Korean to Vietnamese
    private var currentIndex = -1
    private var speechMode: SpeechMode = SpeechMode.BOTH_KO_VI
    private var playbackSpeed: Float = 1.0f
    private var playbackPitch: Float = 1.0f
    private var selectedKoVoiceName: String = ""
    private var selectedViVoiceName: String = ""

    var onInitializedListener: (() -> Unit)? = null

    enum class SpeechMode {
        KO_ONLY, VI_ONLY, BOTH_KO_VI
    }

    init {
        tts = TextToSpeech(context) { status ->
            if (status == TextToSpeech.SUCCESS) {
                isInitialized = true
                onInitializedListener?.invoke()
                tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {
                        val parsedIndex = parseUtteranceId(utteranceId)
                        if (parsedIndex == currentIndex) {
                            onSpeechProgress(currentIndex, SpeechState.START)
                        }
                    }

                    override fun onDone(utteranceId: String?) {
                        val isLang1 = utteranceId?.endsWith("_ko") == true
                        val isLang2 = utteranceId?.endsWith("_vi") == true
                        val parsedIndex = parseUtteranceId(utteranceId)
                        
                        // If we read Korean first, now read Vietnamese translation if mode is BOTH
                        if (isLang1 && speechMode == SpeechMode.BOTH_KO_VI) {
                            speakVietnamesePart(parsedIndex)
                        } else if (isLang2 || (isLang1 && speechMode == SpeechMode.KO_ONLY) || (utteranceId?.endsWith("_vi_only") == true)) {
                            // Completed sentence! Move next in main controller
                            onSpeechProgress(parsedIndex, SpeechState.COMPLETED)
                        }
                    }

                    override fun onError(utteranceId: String?) {
                        onSpeechProgress(currentIndex, SpeechState.ERROR)
                    }
                })
            } else {
                Log.e("TTS", "Initialization failed")
            }
        }
    }

    private fun parseUtteranceId(uId: String?): Int {
        if (uId == null) return -1
        return try {
            uId.substringBefore("_").toInt()
        } catch (e: Exception) {
            -1
        }
    }

    fun setSpeed(speed: Float) {
        playbackSpeed = speed
        tts?.setSpeechRate(speed)
    }

    fun setPitch(pitch: Float) {
        playbackPitch = pitch
        tts?.setPitch(pitch)
    }

    fun setKoVoice(voiceName: String) {
        selectedKoVoiceName = voiceName
    }

    fun setViVoice(voiceName: String) {
        selectedViVoiceName = voiceName
    }

    fun getAvailableKoVoices(): List<Voice> {
        if (!isInitialized) return emptyList()
        return try {
            tts?.voices?.filter { 
                it.locale.language == "ko"
            }?.sortedBy { it.name } ?: emptyList()
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun getAvailableViVoices(): List<Voice> {
        if (!isInitialized) return emptyList()
        return try {
            tts?.voices?.filter { 
                it.locale.language == "vi"
            }?.sortedBy { it.name } ?: emptyList()
        } catch (e: Exception) {
            emptyList()
        }
    }

    private fun setLanguageOrVoice(locale: Locale, voiceName: String) {
        if (!isInitialized) return
        var success = false
        if (voiceName.isNotEmpty()) {
            try {
                val voice = tts?.voices?.firstOrNull { it.name == voiceName }
                if (voice != null) {
                    tts?.voice = voice
                    success = true
                }
            } catch (e: java.lang.Exception) {
                Log.e("TTS", "Error setting voice: $voiceName", e)
            }
        }
        if (!success) {
            tts?.language = locale
        }
    }

    fun setMode(mode: SpeechMode) {
        speechMode = mode
    }

    fun speakSentence(index: Int, items: List<Pair<String, String>>) {
        if (!isInitialized) return
        sentences = items
        currentIndex = index

        if (index < 0 || index >= items.size) return
        val item = items[index]

        tts?.setSpeechRate(playbackSpeed)
        tts?.setPitch(playbackPitch)

        when (speechMode) {
            SpeechMode.KO_ONLY -> {
                setLanguageOrVoice(Locale.KOREAN, selectedKoVoiceName)
                val uId = "${index}_ko"
                tts?.speak(item.first, TextToSpeech.QUEUE_FLUSH, null, uId)
            }
            SpeechMode.VI_ONLY -> {
                setLanguageOrVoice(Locale("vi", "VN"), selectedViVoiceName)
                val uId = "${index}_vi_only"
                tts?.speak(item.second, TextToSpeech.QUEUE_FLUSH, null, uId)
            }
            SpeechMode.BOTH_KO_VI -> {
                // Speak Korean segment first
                setLanguageOrVoice(Locale.KOREAN, selectedKoVoiceName)
                val uId = "${index}_ko"
                tts?.speak(item.first, TextToSpeech.QUEUE_FLUSH, null, uId)
            }
        }
    }

    fun speakSingleWord(word: String, locale: Locale = Locale.KOREAN) {
        if (!isInitialized) return
        tts?.setSpeechRate(playbackSpeed)
        tts?.setPitch(playbackPitch)
        val voiceName = if (locale.language == "ko") selectedKoVoiceName else selectedViVoiceName
        setLanguageOrVoice(locale, voiceName)
        tts?.speak(word, TextToSpeech.QUEUE_FLUSH, null, "single_word_${word.hashCode()}")
    }

    private fun speakVietnamesePart(index: Int) {
        if (index < 0 || index >= sentences.size) return
        val item = sentences[index]
        
        setLanguageOrVoice(Locale("vi", "VN"), selectedViVoiceName)
        val uId = "${index}_vi"
        tts?.speak(item.second, TextToSpeech.QUEUE_ADD, null, uId)
    }

    fun stop() {
        tts?.stop()
    }

    fun shutdown() {
        tts?.shutdown()
    }
}
