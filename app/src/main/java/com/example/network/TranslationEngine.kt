package com.example.network

import android.util.Log
import com.example.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

object TranslationEngine {
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, java.util.concurrent.TimeUnit.SECONDS)
        .readTimeout(15, java.util.concurrent.TimeUnit.SECONDS)
        .build()

    enum class EngineType {
        GOOGLE, GEMINI
    }

    var selectedEngine = EngineType.GOOGLE

    fun isGeminiAvailable(): Boolean {
        val key = BuildConfig.GEMINI_API_KEY
        return key.isNotEmpty() && key != "MY_GEMINI_API_KEY" && !key.startsWith("YOUR_")
    }

    // Thread-safe memory cache to optimize speed and preserve API quota
    private val translationCache = java.util.concurrent.ConcurrentHashMap<String, String>()

    fun clearCache() {
        translationCache.clear()
    }

    suspend fun translateKoToVi(text: String): String {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return ""

        // Return from cache if available (Instantaneous match!)
        translationCache[trimmed]?.let {
            return it
        }

        val result = if (selectedEngine == EngineType.GEMINI && isGeminiAvailable()) {
            translateKoToViGemini(trimmed)
        } else {
            translateKoToViGoogle(trimmed)
        }

        if (result.isNotEmpty()) {
            translationCache[trimmed] = result
        }
        return result
    }

    /**
     * Translates Korean text to Vietnamese using Gemini API.
     */
    private suspend fun translateKoToViGemini(text: String): String = withContext(Dispatchers.IO) {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return@withContext ""

        try {
            val key = BuildConfig.GEMINI_API_KEY
            val url = "https://generativelanguage.googleapis.com/v1beta/models/gemini-3.5-flash:generateContent?key=$key"

            // Construct Gemini request JSON
            val requestBodyJson = JSONObject().apply {
                val contentsArray = JSONArray().apply {
                    put(JSONObject().apply {
                        put("parts", JSONArray().apply {
                            put(JSONObject().apply {
                                val prompt = if (trimmed.startsWith("단어:")) {
                                    "Translate this Korean word or phrase to Vietnamese. Provide a short, direct definition. Clean up any prefix like '단어: ' or 'đơn vị: '. Word details:\n$trimmed"
                                } else {
                                    "Translate this Korean text to natural Vietnamese. Keep any HTML, formatting, numbers, symbols intact. Return ONLY the translated Vietnamese text, absolutely nothing else:\n$trimmed"
                                }
                                put("text", prompt)
                            })
                        })
                    })
                }
                put("contents", contentsArray)

                put("systemInstruction", JSONObject().apply {
                    put("parts", JSONArray().apply {
                        put(JSONObject().apply {
                            put("text", "You are an expert HanVi Korean-Vietnamese bilingual assistant. Translate text precisely, naturally and accurately without conversational commentary.")
                        })
                    })
                })

                put("generationConfig", JSONObject().apply {
                    put("temperature", 0.1)
                })
            }

            val request = Request.Builder()
                .url(url)
                .post(requestBodyJson.toString().toRequestBody("application/json".toMediaType()))
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    val errBody = response.body?.string() ?: ""
                    Log.e("TranslationEngine", "Gemini error: ${response.code} -> $errBody")
                    // Fall back to Google Translate if Gemini fails
                    return@withContext translateKoToViGoogle(text)
                }

                val bodyJson = response.body?.string() ?: return@withContext translateKoToViGoogle(text)
                val jsonResponse = JSONObject(bodyJson)
                val candidates = jsonResponse.optJSONArray("candidates")
                if (candidates == null || candidates.length() == 0) {
                    return@withContext translateKoToViGoogle(text)
                }
                
                val content = candidates.getJSONObject(0).optJSONObject("content")
                val parts = content?.optJSONArray("parts")
                if (parts == null || parts.length() == 0) {
                    return@withContext translateKoToViGoogle(text)
                }

                val result = parts.getJSONObject(0).optString("text").trim()
                if (result.isNotEmpty()) {
                    return@withContext result
                } else {
                    return@withContext translateKoToViGoogle(text)
                }
            }
        } catch (e: Exception) {
            Log.e("TranslationEngine", "Gemini Translate failed, falling back to Google", e)
            return@withContext translateKoToViGoogle(text)
        }
    }

    /**
     * Translates Korean text to Vietnamese using Google Translate.
     */
    private suspend fun translateKoToViGoogle(text: String): String = withContext(Dispatchers.IO) {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return@withContext ""
        
        try {
            val encodedText = URLEncoder.encode(trimmed, "UTF-8")
            val url = "https://translate.googleapis.com/translate_a/single?client=gtx&sl=ko&tl=vi&dt=t&q=$encodedText"
            
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36")
                .build()
                
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    Log.e("TranslationEngine", "Error response: ${response.code}")
                    return@withContext "[Error: ${response.code}]"
                }
                
                val bodyString = response.body?.string() ?: return@withContext "[Error: Empty response]"
                return@withContext parseTranslationResult(bodyString)
            }
        } catch (e: Exception) {
            Log.e("TranslationEngine", "Translation failed: $text", e)
            return@withContext "[Dịch lỗi: ${e.localizedMessage ?: "Mạng không khả dụng"}]"
        }
    }

    /**
     * Parses the Google Translate JSON array response.
     */
    private fun parseTranslationResult(json: String): String {
        try {
            val jsonArray = JSONArray(json)
            val sentencesArray = jsonArray.optJSONArray(0) ?: return ""
            val result = StringBuilder()
            for (i in 0 until sentencesArray.length()) {
                val sentence = sentencesArray.optJSONArray(i)
                if (sentence != null) {
                    val translatedText = sentence.optString(0)
                    if (translatedText != "null") {
                        result.append(translatedText)
                    }
                }
            }
            return result.toString().trim()
        } catch (e: Exception) {
            Log.e("TranslationEngine", "JSON parsing failed", e)
            return parseFallback(json)
        }
    }

    private fun parseFallback(raw: String): String {
        try {
            val startIdx = raw.indexOf("\"")
            if (startIdx == -1) return "Lỗi dịch thuật"
            val endIdx = raw.indexOf("\"", startIdx + 1)
            if (endIdx != -1) {
                return raw.substring(startIdx + 1, endIdx)
                    .replace("\\\"", "\"")
                    .replace("\\n", "\n")
            }
        } catch (e: Exception) {
            Log.e("TranslationEngine", "Fallback parsing failed", e)
        }
        return "Kết nối mạng lỗi"
    }
}
