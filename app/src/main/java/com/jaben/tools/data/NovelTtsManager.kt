package com.jaben.tools.data

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.UUID
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume
import kotlin.math.roundToInt

enum class NovelTtsEngineMode(val label: String) {
    ONLINE("在线神经语音"),
    SYSTEM("系统语音")
}

data class NovelTtsSystemVoice(
    val name: String,
    val label: String,
    val isNetwork: Boolean
)

enum class NovelTtsVoice(
    val label: String,
    val subtitle: String,
    val basePitch: Float,
    val baseRate: Float,
    val preferFemale: Boolean,
    val edgeNeuralId: String,
    val ssmlPitch: String
) {
    STORYTELLER("说书大师", "沉稳评书男声", 0.80f, 0.94f, false, "zh-CN-YunjianNeural", "-4Hz"),
    MATURE_UNCLE("沧桑大叔", "低沉浑厚大叔", 0.78f, 0.92f, false, "zh-CN-YunzeNeural", "-8Hz"),
    CLEAR_MALE("清朗男声", "自然清朗男声", 0.92f, 1.00f, false, "zh-CN-YunxiNeural", "+0Hz"),
    NEWS_MALE("播音男声", "专业厚重播音", 0.88f, 0.98f, false, "zh-CN-YunyangNeural", "-2Hz"),
    SWEET_FEMALE("温甜女声", "温柔甜美女声", 1.12f, 1.00f, true, "zh-CN-XiaoxiaoNeural", "+0Hz"),
    LIVELY_FEMALE("活力女声", "灵动轻快女声", 1.16f, 1.02f, true, "zh-CN-XiaoyiNeural", "+2Hz"),
    YOUNG_BOY("少年正太", "活泼清爽少年", 1.08f, 1.02f, false, "zh-CN-YunxiaNeural", "+0Hz"),
    DONGBEI_FEMALE("东北晓北", "趣味东北方言", 1.05f, 1.00f, true, "zh-CN-liaoning-XiaobeiNeural", "+0Hz")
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
    private val onError: (String) -> Unit,
    private val onVoicesUpdated: (voices: List<NovelTtsSystemVoice>, usingMaleFallback: Boolean, activeVoiceLabel: String) -> Unit = { _, _, _ -> }
) {
    companion object {
        private const val PREFS_NAME = "jools_novel_tts"
        private const val KEY_VOICE = "tts_voice"
        private const val KEY_SPEED = "tts_speed"
        private const val KEY_CUSTOM_VOICE = "tts_custom_voice"
        private const val KEY_ENGINE_MODE = "tts_engine_mode"
        private const val KEY_CUSTOM_API_URL = "tts_custom_api_url"
        private const val KEY_CUSTOM_API_KEY = "tts_custom_api_key"

        private const val EDGE_TRUSTED_TOKEN = "6A5AA1D4EAFF4E9FB37E23D68491D6F4"
        private const val EDGE_WSS_BASE = "wss://api.msedgeservices.com/tts/cognitiveservices/websocket/v1"
        private const val EDGE_UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36 Edg/131.0.0.0"

        private val MALE_KEYWORDS = listOf(
            "male", "man", "boy", "yunjian", "yunxi", "yunyang", "yunze", "yunjhe",
            "kangkang", "daming", "xiaoyu", "xiaofeng", "liang",
            "zh-cn-x-afs", "zh-cn-x-ccd", "zh-cn-x-cce", "zh-cn-x-dhi", "zh-cn-x-dfd",
            "zh-cn-x-ccc"
        )
        private val FEMALE_KEYWORDS = listOf(
            "female", "woman", "girl", "xiaoxiao", "xiaoyi", "xiaochen", "xiaohan",
            "xiaomo", "xiaoqiu", "xiaorui", "xiaoxuan", "xiaoyan", "xiaoyou",
            "tingting", "yaoyao", "huihui", "lili", "meijia", "sin-ji",
            "zh-cn-x-adh", "zh-cn-x-cbe", "zh-cn-x-cje", "zh-cn-x-cdc"
        )

        private val sharedHttpClient: OkHttpClient by lazy {
            OkHttpClient.Builder()
                .connectTimeout(10, TimeUnit.SECONDS)
                .readTimeout(25, TimeUnit.SECONDS)
                .writeTimeout(15, TimeUnit.SECONDS)
                .build()
        }

        fun getSavedEngineMode(context: Context): NovelTtsEngineMode {
            val raw = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getString(KEY_ENGINE_MODE, NovelTtsEngineMode.ONLINE.name)
            return NovelTtsEngineMode.entries.firstOrNull { it.name == raw } ?: NovelTtsEngineMode.ONLINE
        }

        fun saveEngineMode(context: Context, mode: NovelTtsEngineMode) {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit().putString(KEY_ENGINE_MODE, mode.name).apply()
        }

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

        fun getSavedCustomVoice(context: Context): String =
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getString(KEY_CUSTOM_VOICE, "") ?: ""

        fun saveCustomVoice(context: Context, voiceName: String) {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit().putString(KEY_CUSTOM_VOICE, voiceName).apply()
        }

        fun getSavedCustomApiUrl(context: Context): String =
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getString(KEY_CUSTOM_API_URL, "") ?: ""

        fun getSavedCustomApiKey(context: Context): String =
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getString(KEY_CUSTOM_API_KEY, "") ?: ""

        fun saveCustomApiConfig(context: Context, url: String, apiKey: String) {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_CUSTOM_API_URL, url.trim())
                .putString(KEY_CUSTOM_API_KEY, apiKey.trim())
                .apply()
        }

        private fun isConfirmedMale(name: String): Boolean {
            val low = name.lowercase(Locale.ROOT)
            return MALE_KEYWORDS.any { low.contains(it) }
        }

        private fun isConfirmedFemale(name: String): Boolean {
            val low = name.lowercase(Locale.ROOT)
            return FEMALE_KEYWORDS.any { low.contains(it) }
        }

        private fun formatVoiceLabel(v: Voice): String {
            val raw = v.name
            val low = raw.lowercase(Locale.ROOT)
            val genderTag = when {
                isConfirmedMale(low) -> "男"
                isConfirmedFemale(low) -> "女"
                else -> ""
            }
            val shortName = raw
                .removePrefix("zh-cn-x-")
                .removePrefix("cmn-cn-x-")
                .removeSuffix("-local")
                .removeSuffix("-network")
                .take(12)
            val netTag = if (v.isNetworkConnectionRequired) "在线" else "离线"
            return if (genderTag.isNotEmpty()) "$shortName($genderTag·$netTag)" else "$shortName($netTag)"
        }

        private val BUILTIN_MASK_K = intArrayOf(0x5A, 0x3C, 0x71, 0x9E, 0x24, 0xB7, 0x4D, 0xE2)
        private val BUILTIN_ENDPOINT_DATA = intArrayOf(
            0x3F, 0x5C, 0x20, 0x10, 0x47, 0xC8, 0x99, 0x11, 0xB3, 0x56, 0xB2, 0x05, 0x73, 0x01, 0xEB, 0x4D, 0xE6, 0x96, 0xCB, 0x3A, 0xAF, 0x2D, 0x1F, 0x80, 0x24, 0xC8, 0x21, 0xB2, 0xE6, 0x70, 0x0B, 0x7D, 0x2B, 0x49, 0x19, 0xB3, 0x60, 0xD7, 0x3F, 0xA5, 0x5E, 0x80
        )

        private fun resolveBuiltinEndpoint(): String {
            val out = ByteArray(BUILTIN_ENDPOINT_DATA.size)
            for (i in BUILTIN_ENDPOINT_DATA.indices) {
                val v = (BUILTIN_ENDPOINT_DATA[i] - ((i * 7 + 13) and 0xFF)) and 0xFF
                out[i] = (v xor BUILTIN_MASK_K[i % BUILTIN_MASK_K.size]).toByte()
            }
            return String(out, Charsets.UTF_8)
        }

        private fun escapeXml(s: String): String = s
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
            .replace("'", "&apos;")

        private fun edgeTimestamp(): String {
            val sdf = SimpleDateFormat("EEE MMM dd yyyy HH:mm:ss 'GMT+0000 (Coordinated Universal Time)'", Locale.US)
            sdf.timeZone = TimeZone.getTimeZone("UTC")
            return sdf.format(Date())
        }
    }

    private val mainHandler = Handler(Looper.getMainLooper())
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var tts: TextToSpeech? = null
    private var mediaPlayer: MediaPlayer? = null
    private var onlineJob: Job? = null
    private var prefetchJob: Job? = null
    private var prefetchedKey: String? = null
    private var prefetchedFile: File? = null
    private var isInitialized = false
    private var pendingSystemStart = false
    private var notifiedFallbackInSession = false

    private var paragraphs: List<String> = emptyList()
    private var currentIndex: Int = 0
    private var isPlaying: Boolean = false
    private var isActive: Boolean = false
    private var engineMode: NovelTtsEngineMode = getSavedEngineMode(context)
    private var currentVoice: NovelTtsVoice = getSavedVoice(context)
    private var customVoiceName: String = getSavedCustomVoice(context)
    private var customApiUrl: String = getSavedCustomApiUrl(context)
    private var customApiKey: String = getSavedCustomApiKey(context)
    private var speedMultiplier: Float = getSavedSpeed(context)
    private var sessionToken: Int = 0

    private val cacheDir: File by lazy {
        File(context.cacheDir, "novel_tts").apply { mkdirs() }
    }

    private fun clearPrefetch() {
        prefetchJob?.cancel()
        prefetchJob = null
        prefetchedKey = null
        prefetchedFile?.delete()
        prefetchedFile = null
    }

    private fun stopAudioOnly() {
        onlineJob?.cancel()
        onlineJob = null
        runCatching {
            mediaPlayer?.stop()
            mediaPlayer?.release()
        }
        mediaPlayer = null
        tts?.stop()
    }

    private fun ensureSystemInit() {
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
                                advanceAfterIndex(idx)
                            }
                        }

                        @Deprecated("Deprecated in Java")
                        override fun onError(utteranceId: String?) {
                            mainHandler.post {
                                if (!isPlaying) return@post
                                pause()
                                onError("系统语音朗读出错，请检查 TTS 引擎")
                            }
                        }
                    })
                    applySystemVoiceConfig()
                    if (pendingSystemStart && paragraphs.isNotEmpty() && isPlaying) {
                        pendingSystemStart = false
                        speakWithSystem(currentIndex)
                    }
                } else if (engineMode == NovelTtsEngineMode.SYSTEM) {
                    isPlaying = false
                    isActive = false
                    onStateChanged(false, false)
                    onError("未能初始化系统语音引擎")
                }
            }
        }
    }

    fun refreshVoices() {
        ensureSystemInit()
        if (isInitialized) {
            applySystemVoiceConfig()
        }
    }

    private fun applySystemVoiceConfig() {
        val engine = tts ?: return
        if (!isInitialized) return
        engine.setPitch(currentVoice.basePitch)
        engine.setSpeechRate((currentVoice.baseRate * speedMultiplier).coerceIn(0.5f, 2.5f))
        runCatching {
            val zhVoices = engine.voices.orEmpty()
                .filter { it.locale.language.equals("zh", ignoreCase = true) }
                .sortedWith(
                    compareBy<Voice> { it.isNetworkConnectionRequired }
                        .thenByDescending { isConfirmedMale(it.name) }
                        .thenBy { it.name }
                )
            val uiList = zhVoices.map {
                NovelTtsSystemVoice(
                    name = it.name,
                    label = formatVoiceLabel(it),
                    isNetwork = it.isNetworkConnectionRequired
                )
            }
            var usingMaleFallback = false
            var activeLabel = "系统默认"
            if (zhVoices.isNotEmpty()) {
                val manual = if (customVoiceName.isNotBlank()) {
                    zhVoices.firstOrNull { it.name == customVoiceName }
                } else null
                val picked: Voice?
                if (manual != null) {
                    picked = manual
                } else {
                    val result = pickBestVoice(zhVoices, currentVoice)
                    picked = result.first
                    usingMaleFallback = result.second
                }
                if (picked != null) {
                    engine.voice = picked
                    activeLabel = formatVoiceLabel(picked)
                }
            } else if (!currentVoice.preferFemale) {
                usingMaleFallback = true
            }
            onVoicesUpdated(uiList, usingMaleFallback, activeLabel)
        }
    }

    private fun pickBestVoice(voices: List<Voice>, preset: NovelTtsVoice): Pair<Voice?, Boolean> {
        if (preset.preferFemale) {
            val female = voices.firstOrNull { isConfirmedFemale(it.name) && !it.isNetworkConnectionRequired }
                ?: voices.firstOrNull { isConfirmedFemale(it.name) }
                ?: voices.firstOrNull { !it.isNetworkConnectionRequired }
                ?: voices.firstOrNull()
            return Pair(female, false)
        }
        val male = voices.firstOrNull { isConfirmedMale(it.name) && !it.isNetworkConnectionRequired }
            ?: voices.firstOrNull { isConfirmedMale(it.name) }
        if (male != null) return Pair(male, false)
        val neutral = voices.firstOrNull { !isConfirmedFemale(it.name) && !it.isNetworkConnectionRequired }
            ?: voices.firstOrNull { !isConfirmedFemale(it.name) }
        val fallback = neutral ?: voices.firstOrNull { !it.isNetworkConnectionRequired } ?: voices.firstOrNull()
        return Pair(fallback, true)
    }

    private fun advanceAfterIndex(idx: Int) {
        if (!isPlaying) return
        if (idx + 1 < paragraphs.size) {
            currentIndex = idx + 1
            onParagraphChanged(currentIndex)
            speakCurrent()
        } else {
            onChapterFinished()
        }
    }

    fun start(chapterTitle: String, bodyParagraphs: List<String>, startIndex: Int = 0) {
        val all = buildList {
            if (chapterTitle.isNotBlank()) add(chapterTitle)
            addAll(bodyParagraphs)
        }
        if (all.isEmpty()) return
        clearPrefetch()
        notifiedFallbackInSession = false
        paragraphs = all
        currentIndex = startIndex.coerceIn(0, all.lastIndex)
        isPlaying = true
        isActive = true
        onParagraphChanged(currentIndex)
        onStateChanged(true, true)
        speakCurrent()
    }

    fun updateChapterAndPlay(chapterTitle: String, bodyParagraphs: List<String>) {
        if (!isActive) return
        start(chapterTitle, bodyParagraphs, 0)
    }

    private fun cacheKey(idx: Int): String =
        "${engineMode.name}_${currentVoice.edgeNeuralId}_${(speedMultiplier * 100).roundToInt()}_${customApiUrl}_$idx"

    private fun speakCurrent() {
        if (!isPlaying || currentIndex !in paragraphs.indices) return
        stopAudioOnly()
        sessionToken++
        if (engineMode == NovelTtsEngineMode.ONLINE) {
            speakWithOnline(currentIndex, sessionToken)
        } else {
            speakWithSystem(currentIndex)
        }
    }

    private fun speakWithSystem(idx: Int) {
        ensureSystemInit()
        if (!isInitialized) {
            pendingSystemStart = true
            return
        }
        applySystemVoiceConfig()
        val utteranceId = "jools_${sessionToken}_$idx"
        tts?.speak(paragraphs[idx], TextToSpeech.QUEUE_FLUSH, null, utteranceId)
    }

    private fun speakWithOnline(idx: Int, token: Int) {
        val text = paragraphs[idx].trim()
        if (text.isEmpty()) {
            advanceAfterIndex(idx)
            return
        }
        val key = cacheKey(idx)
        val cached = if (prefetchedKey == key && prefetchedFile?.exists() == true) {
            val f = prefetchedFile
            prefetchedKey = null
            prefetchedFile = null
            f
        } else null

        onlineJob = ioScope.launch {
            val file = cached ?: synthesizeOnlineAudio(text, currentVoice, speedMultiplier)
            withContext(Dispatchers.Main) {
                if (!isPlaying || token != sessionToken) return@withContext
                if (file != null && file.exists() && file.length() > 128) {
                    playMp3File(file, idx, token)
                    prefetchNextIfNeeded(idx + 1)
                } else {
                    if (!notifiedFallbackInSession) {
                        notifiedFallbackInSession = true
                        onError("在线语音连接失败，已临时切换系统语音朗读")
                    }
                    speakWithSystem(idx)
                }
            }
        }
    }

    private fun prefetchNextIfNeeded(nextIdx: Int) {
        if (engineMode != NovelTtsEngineMode.ONLINE || nextIdx !in paragraphs.indices) return
        val nextKey = cacheKey(nextIdx)
        if (prefetchedKey == nextKey) return
        val nextText = paragraphs[nextIdx].trim()
        if (nextText.isEmpty()) return
        val voice = currentVoice
        val speed = speedMultiplier
        prefetchJob?.cancel()
        prefetchJob = ioScope.launch {
            val file = synthesizeOnlineAudio(nextText, voice, speed)
            if (file != null && file.exists() && file.length() > 128) {
                prefetchedFile?.delete()
                prefetchedKey = nextKey
                prefetchedFile = file
            }
        }
    }

    private fun playMp3File(file: File, idx: Int, token: Int) {
        runCatching {
            val mp = MediaPlayer()
            mp.setAudioAttributes(
                AudioAttributes.Builder()
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .build()
            )
            mp.setDataSource(file.absolutePath)
            mp.setOnCompletionListener { player ->
                runCatching { player.release() }
                if (mediaPlayer === player) mediaPlayer = null
                file.delete()
                mainHandler.post {
                    if (isPlaying && token == sessionToken) {
                        advanceAfterIndex(idx)
                    }
                }
            }
            mp.setOnErrorListener { player, _, _ ->
                runCatching { player.release() }
                if (mediaPlayer === player) mediaPlayer = null
                file.delete()
                mainHandler.post {
                    if (isPlaying && token == sessionToken) {
                        speakWithSystem(idx)
                    }
                }
                true
            }
            mediaPlayer = mp
            mp.prepare()
            mp.start()
        }.onFailure {
            file.delete()
            speakWithSystem(idx)
        }
    }

    private suspend fun synthesizeOnlineAudio(
        text: String,
        voice: NovelTtsVoice,
        speed: Float
    ): File? {
        val targetUrl = customApiUrl.ifBlank { resolveBuiltinEndpoint() }
        val targetKey = if (customApiUrl.isNotBlank()) customApiKey else ""
        return synthesizeCustomHttp(text, voice, speed, targetUrl, targetKey)
    }

    private fun synthesizeCustomHttp(
        text: String,
        voice: NovelTtsVoice,
        speed: Float,
        endpointUrl: String,
        apiKey: String
    ): File? {
        return runCatching {
            val payload = JSONObject().apply {
                put("model", "tts-1")
                put("input", text)
                put("voice", voice.edgeNeuralId)
                put("speed", speed.toDouble())
                put("response_format", "mp3")
            }.toString()
            val reqBuilder = Request.Builder()
                .url(endpointUrl)
                .post(payload.toRequestBody("application/json; charset=utf-8".toMediaType()))
            if (apiKey.isNotBlank()) {
                reqBuilder.addHeader("Authorization", "Bearer $apiKey")
            }
            sharedHttpClient.newCall(reqBuilder.build()).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val bytes = resp.body?.bytes() ?: return null
                if (bytes.size < 128) return null
                val out = File(cacheDir, "tts_${UUID.randomUUID()}.mp3")
                out.writeBytes(bytes)
                out
            }
        }.getOrNull()
    }

    private suspend fun synthesizeEdgeWebSocket(
        text: String,
        voice: NovelTtsVoice,
        speed: Float
    ): File? = suspendCancellableCoroutine { cont ->
        val connId = UUID.randomUUID().toString().replace("-", "")
        val reqId = UUID.randomUUID().toString().replace("-", "")
        val url = "$EDGE_WSS_BASE?Ocp-Apim-Subscription-Key=$EDGE_TRUSTED_TOKEN&ConnectionId=$connId"
        val ratePct = ((speed - 1.0f) * 100f).roundToInt()
        val rateStr = if (ratePct >= 0) "+$ratePct%" else "$ratePct%"
        val ts = edgeTimestamp()

        val configMsg =
            "X-Timestamp:$ts\r\n" +
                "Content-Type:application/json; charset=utf-8\r\n" +
                "Path:speech.config\r\n\r\n" +
                "{\"context\":{\"synthesis\":{\"audio\":{\"metadataoptions\":{\"sentenceBoundaryEnabled\":\"false\",\"wordBoundaryEnabled\":\"false\"},\"outputFormat\":\"audio-24khz-48kbitrate-mono-mp3\"}}}}"

        val ssml = "<speak version='1.0' xmlns='http://www.w3.org/2001/10/synthesis' xml:lang='zh-CN'>" +
            "<voice name='${voice.edgeNeuralId}'>" +
            "<prosody rate='$rateStr' pitch='${voice.ssmlPitch}'>${escapeXml(text)}</prosody>" +
            "</voice></speak>"

        val ssmlMsg =
            "X-RequestId:$reqId\r\n" +
                "Content-Type:application/ssml+xml\r\n" +
                "X-Timestamp:$ts\r\n" +
                "Path:ssml\r\n\r\n$ssml"

        val audioStream = ByteArrayOutputStream()
        val finished = AtomicBoolean(false)
        val audioMarker = "Path:audio\r\n".toByteArray(Charsets.UTF_8)

        fun finish(result: File?) {
            if (finished.compareAndSet(false, true) && cont.isActive) {
                cont.resume(result)
            }
        }

        val request = Request.Builder()
            .url(url)
            .addHeader("Origin", "chrome-extension://jdiccldimpdaibmpdkjnbmckianbfold")
            .addHeader("User-Agent", EDGE_UA)
            .addHeader("Pragma", "no-cache")
            .addHeader("Cache-Control", "no-cache")
            .build()

        val ws = sharedHttpClient.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                webSocket.send(configMsg)
                webSocket.send(ssmlMsg)
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                if (text.contains("Path:turn.end")) {
                    webSocket.close(1000, "done")
                    val bytes = audioStream.toByteArray()
                    if (bytes.size > 128) {
                        val out = File(cacheDir, "edge_${UUID.randomUUID()}.mp3")
                        runCatching { out.writeBytes(bytes) }.onSuccess { finish(out) }.onFailure { finish(null) }
                    } else {
                        finish(null)
                    }
                }
            }

            override fun onMessage(webSocket: WebSocket, bytes: ByteString) {
                val arr = bytes.toByteArray()
                val markerIdx = indexOfBytes(arr, audioMarker)
                if (markerIdx >= 0) {
                    val start = markerIdx + audioMarker.size
                    if (start < arr.size) {
                        audioStream.write(arr, start, arr.size - start)
                    }
                }
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                finish(null)
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                val bytes = audioStream.toByteArray()
                if (bytes.size > 128) {
                    val out = File(cacheDir, "edge_${UUID.randomUUID()}.mp3")
                    runCatching { out.writeBytes(bytes) }.onSuccess { finish(out) }.onFailure { finish(null) }
                } else {
                    finish(null)
                }
            }
        })

        cont.invokeOnCancellation {
            ws.cancel()
        }
    }

    private fun indexOfBytes(haystack: ByteArray, needle: ByteArray): Int {
        outer@ for (i in 0..(haystack.size - needle.size)) {
            for (j in needle.indices) {
                if (haystack[i + j] != needle[j]) continue@outer
            }
            return i
        }
        return -1
    }

    fun pause() {
        isPlaying = false
        pendingSystemStart = false
        sessionToken++
        stopAudioOnly()
        onStateChanged(false, isActive)
    }

    fun resume() {
        if (paragraphs.isEmpty()) return
        isPlaying = true
        isActive = true
        onStateChanged(true, true)
        speakCurrent()
    }

    fun stop() {
        isPlaying = false
        isActive = false
        pendingSystemStart = false
        sessionToken++
        clearPrefetch()
        stopAudioOnly()
        onStateChanged(false, false)
    }

    fun skipParagraph(delta: Int) {
        if (paragraphs.isEmpty()) return
        val next = (currentIndex + delta).coerceIn(0, paragraphs.lastIndex)
        currentIndex = next
        onParagraphChanged(next)
        if (isPlaying) {
            speakCurrent()
        }
    }

    fun jumpToParagraph(index: Int, autoPlay: Boolean = true) {
        if (paragraphs.isEmpty()) return
        val next = index.coerceIn(0, paragraphs.lastIndex)
        currentIndex = next
        onParagraphChanged(next)
        if (autoPlay || isPlaying) {
            isPlaying = true
            isActive = true
            onStateChanged(true, true)
            speakCurrent()
        }
    }

    fun setEngineMode(mode: NovelTtsEngineMode) {
        if (engineMode == mode) return
        engineMode = mode
        notifiedFallbackInSession = false
        saveEngineMode(context, mode)
        clearPrefetch()
        if (isPlaying) {
            speakCurrent()
        } else if (mode == NovelTtsEngineMode.SYSTEM) {
            refreshVoices()
        }
    }

    fun setCustomApiConfig(url: String, apiKey: String) {
        customApiUrl = url.trim()
        customApiKey = apiKey.trim()
        notifiedFallbackInSession = false
        saveCustomApiConfig(context, customApiUrl, customApiKey)
        clearPrefetch()
        if (isPlaying && engineMode == NovelTtsEngineMode.ONLINE) {
            speakCurrent()
        }
    }

    fun setVoice(voice: NovelTtsVoice) {
        currentVoice = voice
        notifiedFallbackInSession = false
        saveVoice(context, voice)
        clearPrefetch()
        if (engineMode == NovelTtsEngineMode.SYSTEM) {
            applySystemVoiceConfig()
        }
        if (isPlaying) {
            speakCurrent()
        }
    }

    fun setCustomVoice(voiceName: String) {
        customVoiceName = voiceName
        saveCustomVoice(context, voiceName)
        applySystemVoiceConfig()
        if (isPlaying && engineMode == NovelTtsEngineMode.SYSTEM) {
            speakCurrent()
        }
    }

    fun setSpeed(speed: Float) {
        speedMultiplier = speed.coerceIn(0.75f, 2.0f)
        saveSpeed(context, speedMultiplier)
        clearPrefetch()
        if (engineMode == NovelTtsEngineMode.SYSTEM) {
            applySystemVoiceConfig()
        }
        if (isPlaying) {
            speakCurrent()
        }
    }

    fun release() {
        isPlaying = false
        isActive = false
        pendingSystemStart = false
        sessionToken++
        clearPrefetch()
        stopAudioOnly()
        tts?.shutdown()
        tts = null
        isInitialized = false
        ioScope.cancel()
    }
}
