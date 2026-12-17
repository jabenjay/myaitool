package com.jaben.tools.data

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import java.util.Locale

enum class NovelTtsVoice(
    val label: String,
    val subtitle: String,
    val basePitch: Float,
    val baseRate: Float,
    val preferFemale: Boolean
) {
    STORYTELLER("说书大师", "沉稳评书韵味", 0.84f, 0.92f, false),
    CLEAR_MALE("清朗男声", "自然清朗男声", 0.95f, 1.02f, false),
    SWEET_FEMALE("温甜女声", "温柔甜美女声", 1.15f, 1.00f, true)
}

enum class NovelTtsTimerOption(val label: String, val minutes: Int) {
    NONE("不定时", 0),
    MIN_15("15分钟", 15),
    MIN_30("30分钟", 30),
    MIN_60("60分钟", 60),
    CHAPTER_END("听完本章", -1)
}

class NovelTtsPlayer(
    private val context: Context,
    private val onParagraphChanged: (Int) -> Unit,
    private val onChapterFinished: () -> Unit,
    private val onStateChanged: (isPlaying: Boolean, isActive: Boolean) -> Unit,
    private val onError: (String) -> Unit
) {
    companion object {
        private const val PREFS_NAME = "jools_novel_tts"
        private const val KEY_VOICE = "tts_voice"
        private const val KEY_SPEED = "tts_speed"

        fun getSavedVoice(context: Context): NovelTtsVoice {
            val raw = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getString(KEY_VOICE, NovelTtsVoice.STORYTELLER.name)
            return NovelTtsVoice.entries.firstOrNull { it.name == raw } ?: NovelTtsVoice.STORYTELLER
        }

        fun saveVoice(context: Context, voice: NovelTtsVoice) {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit().putString(KEY_VOICE, voice.name).apply()
        }

        fun getSavedSpeed(context: Context): Float =
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getFloat(KEY_SPEED, 1.0f).coerceIn(0.75f, 2.0f)

        fun saveSpeed(context: Context, speed: Float) {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit().putFloat(KEY_SPEED, speed.coerceIn(0.75f, 2.0f)).apply()
        }
    }

    private val mainHandler = Handler(Looper.getMainLooper())
    private var tts: TextToSpeech? = null
    private var isInitialized = false
    private var pendingStart = false

    private var paragraphs: List<String> = emptyList()
    private var currentIndex: Int = 0
    private var isPlaying: Boolean = false
    private var isActive: Boolean = false
    private var currentVoice: NovelTtsVoice = getSavedVoice(context)
    private var speedMultiplier: Float = getSavedSpeed(context)
    private var sessionToken: Int = 0

    private fun ensureInit() {
        if (tts != null) return
        tts = TextToSpeech(context.applicationContext) { status ->
            mainHandler.post {
                if (status == TextToSpeech.SUCCESS) {
                    isInitialized = true
                    tts?.setLanguage(Locale.SIMPLIFIED_CHINESE)
                    tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                        override fun onStart(utteranceId: String?) {}

                        override fun onDone(utteranceId: String?) {
                            mainHandler.post {
                                if (!isPlaying) return@post
                                val expectedPrefix = "jools_${sessionToken}_"
                                if (utteranceId?.startsWith(expectedPrefix) != true) return@post
                                val idx = utteranceId.removePrefix(expectedPrefix).toIntOrNull() ?: return@post
                                if (idx + 1 < paragraphs.size) {
                                    currentIndex = idx + 1
                                    onParagraphChanged(currentIndex)
                                    speakCurrent()
                                } else {
                                    onChapterFinished()
                                }
                            }
                        }

                        @Deprecated("Deprecated in Java")
                        override fun onError(utteranceId: String?) {
                            mainHandler.post {
                                if (!isPlaying) return@post
                                pause()
                                onError("语音朗读出错，请检查系统 TTS 引擎")
                            }
                        }
                    })
                    applyVoiceConfig()
                    if (pendingStart && paragraphs.isNotEmpty()) {
                        pendingStart = false
                        speakCurrent()
                    }
                } else {
                    isPlaying = false
                    isActive = false
                    onStateChanged(false, false)
                    onError("未能初始化系统语音引擎")
                }
            }
        }
    }

    private fun applyVoiceConfig() {
        val engine = tts ?: return
        if (!isInitialized) return
        engine.setPitch(currentVoice.basePitch)
        engine.setSpeechRate((currentVoice.baseRate * speedMultiplier).coerceIn(0.5f, 2.5f))
        runCatching {
            val zhVoices = engine.voices.orEmpty().filter {
                val loc = it.locale
                loc.language.equals("zh", ignoreCase = true)
            }
            if (zhVoices.isNotEmpty()) {
                val picked = pickBestVoice(zhVoices, currentVoice)
                if (picked != null) engine.voice = picked
            }
        }
    }

    private fun pickBestVoice(voices: List<Voice>, preset: NovelTtsVoice): Voice? {
        val maleKeywords = listOf("male", "man", "boy", "yunjian", "yunxi", "yunyang", "kangkang", "zh-cn-x-afs", "zh-cn-x-ccd", "zh-cn-x-dhi")
        val femaleKeywords = listOf("female", "woman", "girl", "xiaoxiao", "xiaoyi", "tingting", "yaoyao", "huihui", "zh-cn-x-adh", "zh-cn-x-cbe")
        val targetKeys = if (preset.preferFemale) femaleKeywords else maleKeywords
        val matched = voices.firstOrNull { v ->
            val name = v.name.lowercase(Locale.ROOT)
            targetKeys.any { name.contains(it) }
        }
        return matched ?: voices.firstOrNull { !it.isNetworkConnectionRequired } ?: voices.firstOrNull()
    }

    fun start(chapterTitle: String, bodyParagraphs: List<String>, startIndex: Int = 0) {
        val all = buildList {
            if (chapterTitle.isNotBlank()) add(chapterTitle)
            addAll(bodyParagraphs)
        }
        if (all.isEmpty()) return
        paragraphs = all
        currentIndex = startIndex.coerceIn(0, all.lastIndex)
        isPlaying = true
        isActive = true
        onParagraphChanged(currentIndex)
        onStateChanged(true, true)
        ensureInit()
        if (isInitialized) {
            applyVoiceConfig()
            speakCurrent()
        } else {
            pendingStart = true
        }
    }

    fun updateChapterAndPlay(chapterTitle: String, bodyParagraphs: List<String>) {
        if (!isActive) return
        start(chapterTitle, bodyParagraphs, 0)
    }

    private fun speakCurrent() {
        val engine = tts ?: return
        if (!isInitialized || !isPlaying || currentIndex !in paragraphs.indices) return
        sessionToken++
        val utteranceId = "jools_${sessionToken}_$currentIndex"
        engine.speak(paragraphs[currentIndex], TextToSpeech.QUEUE_FLUSH, null, utteranceId)
    }

    fun pause() {
        isPlaying = false
        pendingStart = false
        sessionToken++
        tts?.stop()
        onStateChanged(false, isActive)
    }

    fun resume() {
        if (paragraphs.isEmpty()) return
        isPlaying = true
        isActive = true
        onStateChanged(true, true)
        ensureInit()
        if (isInitialized) {
            applyVoiceConfig()
            speakCurrent()
        } else {
            pendingStart = true
        }
    }

    fun stop() {
        isPlaying = false
        isActive = false
        pendingStart = false
        sessionToken++
        tts?.stop()
        onStateChanged(false, false)
    }

    fun skipParagraph(delta: Int) {
        if (paragraphs.isEmpty()) return
        val next = (currentIndex + delta).coerceIn(0, paragraphs.lastIndex)
        currentIndex = next
        onParagraphChanged(next)
        if (isPlaying && isInitialized) {
            speakCurrent()
        }
    }

    fun setVoice(voice: NovelTtsVoice) {
        currentVoice = voice
        saveVoice(context, voice)
        applyVoiceConfig()
        if (isPlaying && isInitialized) {
            speakCurrent()
        }
    }

    fun setSpeed(speed: Float) {
        speedMultiplier = speed.coerceIn(0.75f, 2.0f)
        saveSpeed(context, speedMultiplier)
        applyVoiceConfig()
        if (isPlaying && isInitialized) {
            speakCurrent()
        }
    }

    fun release() {
        isPlaying = false
        isActive = false
        pendingStart = false
        sessionToken++
        tts?.stop()
        tts?.shutdown()
        tts = null
        isInitialized = false
    }
}
