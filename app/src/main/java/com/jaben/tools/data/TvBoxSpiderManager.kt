package com.jaben.tools.data

import android.content.Context
import com.chaquo.python.Python
import com.chaquo.python.android.AndroidPlatform
import app.cash.quickjs.QuickJs
import dalvik.system.DexClassLoader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import javax.net.ssl.HostnameVerifier
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SSLContext
import javax.net.ssl.TrustManager
import javax.net.ssl.X509TrustManager

/**
 * Android 端 TVBox 插件运行时：
 * 1. 通过 DexClassLoader 动态加载配置中的 spider.jar，反射调用 com.github.catvod.spider.*
 * 2. 若站点为 csp_XBPQ / csp_XYQHiker 且 jar 不可用，自动回退至内置纯 Kotlin 规则解析引擎。
 */
class TvBoxSpiderManager(
    private val context: Context,
    private val onLog: ((String) -> Unit)? = null
) {

    private val appContext = context.applicationContext
    private val jarCacheDir = File(appContext.codeCacheDir, "tvbox_spiders").apply { mkdirs() }
    private val optDir = File(appContext.codeCacheDir, "tvbox_spiders_opt").apply { mkdirs() }
    private val pyCacheDir = File(appContext.codeCacheDir, "tvbox_py_spiders").apply { mkdirs() }
    private val jsCacheDir = File(appContext.codeCacheDir, "tvbox_js_spiders").apply { mkdirs() }
    private val loaderMutex = Mutex()
    private val pyMutex = Mutex()
    private val jsMutex = Mutex()
    private val classLoaders = ConcurrentHashMap<String, DexClassLoader>()
    private val failedJarUrls = java.util.Collections.synchronizedSet(mutableSetOf<String>())
    private val failedPyUrls = java.util.Collections.synchronizedSet(mutableSetOf<String>())
    private val failedJsUrls = java.util.Collections.synchronizedSet(mutableSetOf<String>())
    private val jsRunnerScript by lazy {
        appContext.assets.open("tvbox_drpy_runner.js").bufferedReader(Charsets.UTF_8).use { it.readText() }
    }

    fun clearInstances() {
        spiderInstances.clear()
        runCatching {
            if (Python.isStarted()) {
                Python.getInstance().getModule("py_spider_runner").callAttr("clear_instances")
            }
        }
    }

    private fun ensurePython(): Python {
        if (!Python.isStarted()) {
            synchronized(this) {
                if (!Python.isStarted()) {
                    Python.start(AndroidPlatform(appContext))
                }
            }
        }
        return Python.getInstance()
    }

    private fun performJsHttpRequest(urlStr: String, optionsJson: String): String {
        return runCatching {
            val opts = runCatching { JSONObject(optionsJson) }.getOrNull() ?: JSONObject()
            val method = opts.optString("method", "GET").uppercase().ifBlank { "GET" }
            val bodyData = opts.optString("data", "")
            val hdrObj = opts.optJSONObject("headers")
            val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                requestMethod = method
                connectTimeout = 10000
                readTimeout = 15000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 13; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36")
                if (this is HttpsURLConnection) {
                    sslFactory?.let { sslSocketFactory = it }
                    hostnameVerifier = trustAllHosts
                }
                if (hdrObj != null) {
                    val keys = hdrObj.keys()
                    while (keys.hasNext()) {
                        val k = keys.next()
                        setRequestProperty(k, hdrObj.optString(k))
                    }
                }
                if (method == "POST" && bodyData.isNotEmpty()) {
                    doOutput = true
                    outputStream.use { it.write(bodyData.toByteArray(Charsets.UTF_8)) }
                }
            }
            try {
                val code = conn.responseCode
                val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                val content = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
                JSONObject().apply {
                    put("code", code)
                    put("headers", JSONObject())
                    put("content", content)
                }.toString()
            } finally {
                conn.disconnect()
            }
        }.getOrElse {
            JSONObject().apply {
                put("code", 0)
                put("headers", JSONObject())
                put("content", "")
            }.toString()
        }
    }

    private suspend fun downloadJsScript(site: TvBoxSite): String? = withContext(Dispatchers.IO) {
        val rawUrl = when {
            site.extHttpUrl.substringBefore('?').endsWith(".js", ignoreCase = true) -> site.extHttpUrl
            site.api.trim().substringBefore('?').endsWith(".js", ignoreCase = true) -> site.api.trim()
            else -> ""
        }
        if (!rawUrl.startsWith("http://", ignoreCase = true) && !rawUrl.startsWith("https://", ignoreCase = true)) {
            return@withContext null
        }
        if (failedJsUrls.contains(rawUrl)) return@withContext null
        val key = md5Hex(rawUrl)
        val cached = File(jsCacheDir, "$key.js")
        if (cached.exists() && cached.length() > 32L) {
            return@withContext runCatching { cached.readText(Charsets.UTF_8) }.getOrNull()
        }
        jsMutex.withLock {
            if (cached.exists() && cached.length() > 32L) {
                return@withLock runCatching { cached.readText(Charsets.UTF_8) }.getOrNull()
            }
            val candidates = listOf(GitHubMirrorHelper.accelerateUrl(appContext, rawUrl), rawUrl).distinct()
            for (urlStr in candidates) {
                val text = runCatching {
                    val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                        connectTimeout = 10000
                        readTimeout = 15000
                        instanceFollowRedirects = true
                        setRequestProperty("User-Agent", "okhttp/4.12.0")
                        if (this is HttpsURLConnection) {
                            sslFactory?.let { sslSocketFactory = it }
                            hostnameVerifier = trustAllHosts
                        }
                    }
                    try {
                        val code = conn.responseCode
                        if (code !in 200..299) return@runCatching null
                        val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                        val head = body.trimStart().lowercase()
                        if (body.length < 32 || head.startsWith("<!doctype") || head.startsWith("<html")) null else body
                    } finally {
                        conn.disconnect()
                    }
                }.getOrNull()
                if (!text.isNullOrBlank()) {
                    runCatching { cached.writeText(text, Charsets.UTF_8) }
                    return@withLock text
                }
            }
            failedJsUrls.add(rawUrl)
            onLog?.invoke("[ERR-JS] 下载脚本失败: ${site.name} ($rawUrl)")
            null
        }
    }

    @androidx.annotation.Keep
    private interface JoolsJsBridge {
        fun req(url: String, optionsJson: String): String
    }

    private suspend fun runJsSpider(site: TvBoxSite, method: String, a1: String = "", a2: String = ""): String =
        withContext(Dispatchers.IO) {
            val rawScript = downloadJsScript(site) ?: return@withContext ""
            val sanitized = rawScript
                .replace(Regex("^\\s*import\\s+.*?;?\\s*$", RegexOption.MULTILINE), "")
                .replace(Regex("\\bexport\\s+default\\s+"), "var __JS_SPIDER__ = ")
            runCatching {
                QuickJs.create().use { qjs ->
                    qjs.set("__joolsBridge", JoolsJsBridge::class.java, object : JoolsJsBridge {
                        override fun req(url: String, optionsJson: String): String =
                            performJsHttpRequest(url, optionsJson)
                    })
                    qjs.evaluate("var __jools_req = function(u, o) { return __joolsBridge.req(String(u), String(o || '{}')); };")
                    qjs.evaluate(jsRunnerScript)
                    qjs.evaluate(sanitized)
                    qjs.evaluate("__jools_run('init', ${JSONObject.quote(site.ext)}, '', '', '')")
                    qjs.evaluate("__jools_run(${JSONObject.quote(method)}, ${JSONObject.quote(a1)}, ${JSONObject.quote(a2)}, '', '')")
                        ?.toString().orEmpty()
                }
            }.onFailure { err ->
                onLog?.invoke("[ERR-JS-$method] ${site.name}: ${err.message}")
            }.getOrDefault("")
        }

    private suspend fun downloadPyScript(site: TvBoxSite): File? = withContext(Dispatchers.IO) {
        val rawUrl = when {
            site.api.trim().substringBefore('?').endsWith(".py", ignoreCase = true) -> site.api.trim()
            site.extHttpUrl.substringBefore('?').endsWith(".py", ignoreCase = true) -> site.extHttpUrl
            else -> ""
        }
        if (!rawUrl.startsWith("http://", ignoreCase = true) && !rawUrl.startsWith("https://", ignoreCase = true)) {
            return@withContext null
        }
        if (failedPyUrls.contains(rawUrl)) return@withContext null
        val key = md5Hex(rawUrl)
        val cached = File(pyCacheDir, "$key.py")
        if (cached.exists() && cached.length() > 64L) return@withContext cached

        pyMutex.withLock {
            if (cached.exists() && cached.length() > 64L) return@withLock cached
            val candidates = listOf(GitHubMirrorHelper.accelerateUrl(appContext, rawUrl), rawUrl).distinct()
            for (urlStr in candidates) {
                val ok = runCatching {
                    val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                        connectTimeout = 12000
                        readTimeout = 20000
                        instanceFollowRedirects = true
                        setRequestProperty("User-Agent", "okhttp/4.12.0")
                        if (this is HttpsURLConnection) {
                            sslFactory?.let { sslSocketFactory = it }
                            hostnameVerifier = trustAllHosts
                        }
                    }
                    try {
                        val code = conn.responseCode
                        if (code !in 200..299) return@runCatching false
                        val bytes = conn.inputStream.use { it.readBytes() }
                        val textHead = String(bytes, 0, minOf(bytes.size, 128), Charsets.UTF_8).trimStart().lowercase()
                        if (bytes.size < 32 || textHead.startsWith("<!doctype") || textHead.startsWith("<html")) {
                            return@runCatching false
                        }
                        val tmp = File(pyCacheDir, "$key.tmp")
                        tmp.writeBytes(bytes)
                        tmp.renameTo(cached)
                        true
                    } finally {
                        conn.disconnect()
                    }
                }.getOrDefault(false)
                if (ok) return@withLock cached
            }
            failedPyUrls.add(rawUrl)
            onLog?.invoke("[ERR-PY] 下载脚本失败: ${site.name} ($rawUrl)")
            null
        }
    }
    private val spiderInstances = ConcurrentHashMap<String, Any>()
    private val spiderSearchSem = Semaphore(6)

    private val sslFactory by lazy {
        runCatching {
            val tm = arrayOf<TrustManager>(object : X509TrustManager {
                override fun checkClientTrusted(c: Array<java.security.cert.X509Certificate>, a: String) {}
                override fun checkServerTrusted(c: Array<java.security.cert.X509Certificate>, a: String) {}
                override fun getAcceptedIssuers(): Array<java.security.cert.X509Certificate> = emptyArray()
            })
            SSLContext.getInstance("TLS").apply { init(null, tm, java.security.SecureRandom()) }.socketFactory
        }.getOrNull()
    }
    private val trustAllHosts = HostnameVerifier { _, _ -> true }

    private fun cleanJarUrl(raw: String): String {
        val t = raw.trim()
        val semi = t.indexOf(";md5;")
        val clean = if (semi > 0) t.substring(0, semi).trim() else t.substringBefore(";").trim()
        return clean
    }

    private fun md5Hex(s: String): String {
        val bytes = MessageDigest.getInstance("MD5").digest(s.toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }

    private fun downloadBytes(rawUrl: String, timeoutMs: Int = 10_000): ByteArray {
        val candidates = if (GitHubMirrorHelper.isGitHubResourceUrl(rawUrl) && GitHubMirrorHelper.isEnabled(appContext)) {
            GitHubMirrorHelper.buildCandidateUrls(appContext, rawUrl)
        } else {
            listOf(rawUrl)
        }
        var lastErr: Throwable? = null
        for (cand in candidates) {
            val res = runCatching {
                var cur = cand
                var redirects = 0
                while (redirects < 5) {
                    val conn = (URL(cur).openConnection() as HttpURLConnection).apply {
                        if (this is HttpsURLConnection) {
                            sslFactory?.let { sslSocketFactory = it }
                            hostnameVerifier = trustAllHosts
                        }
                        requestMethod = "GET"
                        instanceFollowRedirects = false
                        connectTimeout = timeoutMs
                        readTimeout = timeoutMs + 4_000
                        setRequestProperty("User-Agent", "okhttp/3.12.11")
                    }
                    try {
                        val code = conn.responseCode
                        if (code in 300..399) {
                            val loc = conn.getHeaderField("Location")?.trim()
                            if (!loc.isNullOrBlank()) {
                                cur = URL(URL(cur), loc).toString()
                                redirects++
                                continue
                            }
                        }
                        if (code !in 200..299) throw IllegalStateException("HTTP $code")
                        return@runCatching conn.inputStream.use { it.readBytes() }
                    } finally {
                        conn.disconnect()
                    }
                }
                throw IllegalStateException("Redirect loop")
            }
            if (res.isSuccess) return res.getOrThrow()
            lastErr = res.exceptionOrNull()
        }
        throw lastErr ?: IllegalStateException("Download failed")
    }

    private suspend fun getClassLoader(jarSpec: String): DexClassLoader? = withContext(Dispatchers.IO) {
        val url = cleanJarUrl(jarSpec)
        if (!url.startsWith("http://", ignoreCase = true) && !url.startsWith("https://", ignoreCase = true)) {
            return@withContext null
        }
        if (url in failedJarUrls) return@withContext null
        classLoaders[url]?.let { return@withContext it }
        loaderMutex.withLock {
            if (url in failedJarUrls) return@withLock null
            classLoaders[url]?.let { return@withLock it }
            val loaded = runCatching {
                val hash = md5Hex(url)
                val jarFile = File(jarCacheDir, "$hash.jar")
                if (!jarFile.exists() || jarFile.length() < 1024L) {
                    val bytes = downloadBytes(url, 12_000)
                    val pkIdx = findZipMagic(bytes)
                    val dexBytes = if (pkIdx > 0) bytes.copyOfRange(pkIdx, bytes.size) else bytes
                    if (jarFile.exists()) {
                        jarFile.setWritable(true)
                        jarFile.delete()
                    }
                    jarFile.writeBytes(dexBytes)
                }
                val hasDex = runCatching {
                    java.util.zip.ZipFile(jarFile).use { zf -> zf.getEntry("classes.dex") != null }
                }.getOrDefault(false)
                if (!hasDex) {
                    throw IllegalStateException("非有效 Android DEX 插件包 (缺少 classes.dex)")
                }
                // Android 14+ 要求动态加载的 dex/jar 必须只读
                jarFile.setReadOnly()
                val subOpt = File(optDir, hash).apply { mkdirs() }
                val loader = DexClassLoader(
                    jarFile.absolutePath,
                    subOpt.absolutePath,
                    null,
                    appContext.classLoader
                )
                loader to jarFile.length()
            }
            if (loaded.isFailure) {
                val err = loaded.exceptionOrNull()
                failedJarUrls.add(url)
                onLog?.invoke("[JAR-ERR] $url -> ${err?.javaClass?.simpleName}: ${err?.message}")
                return@withLock null
            }
            val (loader, sizeBytes) = loaded.getOrThrow()
            TvBoxCloudDriveAuthManager.syncToSpiderStorage(appContext)
            // Init.init 必须在主线程执行（避免插件内部创建 Handler/WebView 时因无 Looper 崩溃）
            withContext(Dispatchers.Main) {
                runCatching {
                    val act = com.jaben.tools.JoolsApplication.currentActivityRef?.get()
                    val initCtx: Context = act ?: appContext
                    val initCls = loader.loadClass("com.github.catvod.spider.Init")
                    initCls.getMethod("init", Context::class.java).invoke(null, initCtx)
                    if (act != null) {
                        runCatching {
                            initCls.getMethod("setActivity", android.app.Activity::class.java).invoke(null, act)
                        }
                    }
                }
            }
            onLog?.invoke("[JAR-OK] 加载成功: $url (${sizeBytes / 1024}KB)")
            classLoaders[url] = loader
            loader
        }
    }

    private fun findZipMagic(bytes: ByteArray): Int {
        val limit = (bytes.size - 4).coerceAtMost(262144)
        for (i in 0..limit) {
            if (bytes[i] == 0x50.toByte() && bytes[i + 1] == 0x4B.toByte() &&
                bytes[i + 2] == 0x03.toByte() && bytes[i + 3] == 0x04.toByte()
            ) {
                return i
            }
        }
        return 0
    }

    private suspend fun resolveExtString(rawExt: String, forceDownloadJson: Boolean = false): String {
        val t = rawExt.trim()
        val lower = t.lowercase()
        val urlPath = runCatching { android.net.Uri.parse(t).path?.lowercase().orEmpty() }.getOrDefault("")
        if ((lower.startsWith("http://") || lower.startsWith("https://")) &&
            (forceDownloadJson || lower.endsWith(".json") || lower.endsWith(".txt") ||
                urlPath.endsWith(".json") || urlPath.endsWith(".txt"))
        ) {
            return runCatching {
                String(downloadBytes(t, 6_000), Charsets.UTF_8)
            }.getOrDefault(t)
        }
        return t
    }


    private fun injectCloudDriveAuthIntoExt(site: TvBoxSite, rawExt: String): String {
        val ali = TvBoxCloudDriveAuthManager.getCredential(appContext, CloudDriveType.ALI)
        val quark = TvBoxCloudDriveAuthManager.getCredential(appContext, CloudDriveType.QUARK)
        val uc = TvBoxCloudDriveAuthManager.getCredential(appContext, CloudDriveType.UC)
        val baidu = TvBoxCloudDriveAuthManager.getCredential(appContext, CloudDriveType.BAIDU)
        if (ali.isBlank() && quark.isBlank() && uc.isBlank() && baidu.isBlank()) return rawExt
        val t = rawExt.trim()
        if (t.startsWith("{")) {
            return runCatching {
                val obj = org.json.JSONObject(t)
                if (ali.isNotBlank()) {
                    if (obj.optString("token").isBlank()) obj.put("token", ali)
                    if (obj.optString("aliToken").isBlank()) obj.put("aliToken", ali)
                }
                if (quark.isNotBlank() && obj.optString("quarkCookie").isBlank()) {
                    obj.put("quarkCookie", quark)
                }
                if (uc.isNotBlank() && obj.optString("ucCookie").isBlank()) {
                    obj.put("ucCookie", uc)
                }
                if (baidu.isNotBlank() && obj.optString("baiduCookie").isBlank()) {
                    obj.put("baiduCookie", baidu)
                }
                obj.toString()
            }.getOrDefault(rawExt)
        }
        val keyHint = "${site.api} ${site.name}".lowercase()
        if (t.isBlank()) {
            val obj = org.json.JSONObject()
            if (ali.isNotBlank() && (keyHint.contains("ali") || keyHint.contains("阿里") || keyHint.contains("玩偶") || keyHint.contains("wogg"))) {
                obj.put("token", ali)
            }
            if (quark.isNotBlank() && (keyHint.contains("quark") || keyHint.contains("夸克"))) {
                obj.put("cookie", quark)
            }
            if (uc.isNotBlank() && keyHint.contains("uc")) {
                obj.put("cookie", uc)
            }
            if (baidu.isNotBlank() && (keyHint.contains("baidu") || keyHint.contains("百度"))) {
                obj.put("cookie", baidu)
            }
            if (obj.length() > 0) return obj.toString()
        }
        return rawExt
    }

    private suspend fun getSpiderInstance(site: TvBoxSite, configSpiderUrl: String): Any? = withContext(Dispatchers.IO) {
        val jarSpec = site.jar.ifBlank { configSpiderUrl }
        val cleanJar = cleanJarUrl(jarSpec)
        if (cleanJar.isBlank()) return@withContext null
        val cacheKey = "${site.key}_${site.api}_$cleanJar"
        spiderInstances[cacheKey]?.let { return@withContext it }

        val loader = getClassLoader(cleanJar) ?: return@withContext null
        val clsName = site.api.trim().removePrefix("csp_").trim()
        if (clsName.isBlank()) return@withContext null

        runCatching {
            val clazz = runCatching { loader.loadClass("com.github.catvod.spider.$clsName") }.getOrNull()
                ?: runCatching { loader.loadClass(clsName) }.getOrNull()
                ?: return@runCatching null
            val instance = clazz.getDeclaredConstructor().newInstance()
            val rawExtText = resolveExtString(site.ext, forceDownloadJson = false)
            val extText = injectCloudDriveAuthIntoExt(site, rawExtText)
            val init2 = runCatching { clazz.getMethod("init", Context::class.java, String::class.java) }.getOrNull()
            if (init2 != null) {
                init2.invoke(instance, appContext, extText)
            } else {
                val init1 = runCatching { clazz.getMethod("init", Context::class.java) }.getOrNull()
                init1?.invoke(instance, appContext)
            }
            spiderInstances[cacheKey] = instance
            instance
        }.onFailure { err ->
            val cause = (err as? java.lang.reflect.InvocationTargetException)?.targetException ?: err
            onLog?.invoke("[SPIDER-INIT-ERR] ${site.name} (${site.api}): ${cause.javaClass.simpleName}: ${cause.message}")
        }.getOrNull()
    }

    suspend fun homeContent(site: TvBoxSite, configSpiderUrl: String): Pair<List<VodCategory>, List<VodItem>>? =
        withContext(Dispatchers.IO) {
            if (site.isJsSpider) {
                val raw = runJsSpider(site, "home")
                var parsed = parseSpiderHomeResult(raw, site)
                if (parsed.first.isNotEmpty() && parsed.second.isEmpty()) {
                    val firstCat = categoryContent(site, configSpiderUrl, parsed.first.first().typeId, 1).orEmpty()
                    if (firstCat.isNotEmpty()) parsed = parsed.first to firstCat
                }
                if (parsed.first.isNotEmpty() || parsed.second.isNotEmpty()) return@withContext parsed
                return@withContext null
            }
            if (site.isPythonSpider) {
                val pyFile = downloadPyScript(site) ?: return@withContext null
                val raw = runCatching {
                    val py = ensurePython()
                    py.getModule("py_spider_runner")
                        .callAttr("home_content", pyFile.absolutePath, site.ext)
                        ?.toString().orEmpty()
                }.onFailure { err ->
                    onLog?.invoke("[ERR-PY-HOME] ${site.name}: ${err.message}")
                }.getOrNull().orEmpty()
                var parsed = parseSpiderHomeResult(raw, site)
                if (parsed.first.isNotEmpty() && parsed.second.isEmpty()) {
                    val firstCat = categoryContent(site, configSpiderUrl, parsed.first.first().typeId, 1).orEmpty()
                    if (firstCat.isNotEmpty()) parsed = parsed.first to firstCat
                }
                if (parsed.first.isNotEmpty() || parsed.second.isNotEmpty()) return@withContext parsed
                return@withContext null
            }
            val inst = getSpiderInstance(site, configSpiderUrl)
            if (inst != null) {
                val hcMethod = runCatching {
                    inst.javaClass.getMethod("homeContent", Boolean::class.javaPrimitiveType)
                }.getOrNull()
                val raw = runCatching { hcMethod?.invoke(inst, true) as? String }.getOrNull().orEmpty()
                    .ifBlank { runCatching { hcMethod?.invoke(inst, false) as? String }.getOrNull().orEmpty() }
                var parsed = parseSpiderHomeResult(raw, site)
                if (parsed.second.isEmpty()) {
                    val hvRaw = runCatching {
                        inst.javaClass.getMethod("homeVideoContent").invoke(inst) as? String
                    }.getOrNull().orEmpty()
                    if (hvRaw.isNotBlank()) {
                        val hvParsed = parseSpiderHomeResult(hvRaw, site)
                        if (hvParsed.second.isNotEmpty()) {
                            parsed = parsed.first.ifEmpty { hvParsed.first } to hvParsed.second
                        }
                    }
                }
                if (parsed.first.isNotEmpty() && parsed.second.isEmpty()) {
                    val firstCatItems = categoryContent(site, configSpiderUrl, parsed.first.first().typeId, 1).orEmpty()
                    if (firstCatItems.isNotEmpty()) {
                        parsed = parsed.first to firstCatItems
                    }
                }
                if (parsed.first.isNotEmpty() || parsed.second.isNotEmpty()) {
                    return@withContext parsed
                }
            }
            if (site.isXbpqOrXyq) {
                return@withContext xbpqHome(site)
            }
            null
        }

    suspend fun categoryContent(site: TvBoxSite, configSpiderUrl: String, tid: String, page: Int): List<VodItem>? =
        withContext(Dispatchers.IO) {
            if (site.isJsSpider) {
                val raw = runJsSpider(site, "category", tid, page.toString())
                return@withContext parseSpiderVodList(raw, site)
            }
            if (site.isPythonSpider) {
                val pyFile = downloadPyScript(site) ?: return@withContext null
                val raw = runCatching {
                    val py = ensurePython()
                    py.getModule("py_spider_runner")
                        .callAttr("category_content", pyFile.absolutePath, site.ext, tid, page.toString(), "")
                        ?.toString().orEmpty()
                }.onFailure { err ->
                    onLog?.invoke("[ERR-PY-CAT] ${site.name}: ${err.message}")
                }.getOrNull().orEmpty()
                val items = parseSpiderVodList(raw, site)
                return@withContext items
            }
            val inst = getSpiderInstance(site, configSpiderUrl)
            if (inst != null) {
                val raw = runCatching {
                    inst.javaClass.getMethod(
                        "categoryContent",
                        String::class.java,
                        String::class.java,
                        Boolean::class.javaPrimitiveType,
                        HashMap::class.java
                    ).invoke(inst, tid, page.toString(), false, HashMap<String, String>()) as? String
                }.getOrNull().orEmpty()
                val items = parseSpiderVodList(raw, site)
                if (items.isNotEmpty()) return@withContext items
            }
            if (site.isXbpqOrXyq) {
                return@withContext xbpqCategory(site, tid, page)
            }
            null
        }

    suspend fun searchContent(site: TvBoxSite, configSpiderUrl: String, keyword: String): List<VodItem> =
        withContext(Dispatchers.IO) {
            spiderSearchSem.withPermit {
                runCatching { searchContentInternal(site, configSpiderUrl, keyword) }.getOrDefault(emptyList())
            }
        }

    private suspend fun searchContentInternal(site: TvBoxSite, configSpiderUrl: String, keyword: String): List<VodItem> {
            if (site.isJsSpider) {
                val raw = runJsSpider(site, "search", keyword, "1")
                return parseSpiderVodList(raw, site)
            }
            if (site.isPythonSpider) {
                val pyFile = downloadPyScript(site) ?: return emptyList()
                val raw = runCatching {
                    val py = ensurePython()
                    py.getModule("py_spider_runner")
                        .callAttr("search_content", pyFile.absolutePath, site.ext, keyword, "1")
                        ?.toString().orEmpty()
                }.onFailure { err ->
                    onLog?.invoke("[ERR-PY-SEARCH] ${site.name}: ${err.message}")
                }.getOrNull().orEmpty()
                return parseSpiderVodList(raw, site)
            }
            val inst = getSpiderInstance(site, configSpiderUrl)
            if (inst != null) {
                var raw = ""
                var lastErr: Throwable? = null
                val res2 = runCatching {
                    inst.javaClass.getMethod(
                        "searchContent",
                        String::class.java,
                        Boolean::class.javaPrimitiveType
                    ).invoke(inst, keyword, false) as? String
                }
                if (res2.isSuccess) {
                    raw = res2.getOrNull().orEmpty()
                } else {
                    lastErr = res2.exceptionOrNull()
                }
                if (raw.isBlank() || parseSpiderVodList(raw, site).isEmpty()) {
                    val res3 = runCatching {
                        inst.javaClass.getMethod(
                            "searchContent",
                            String::class.java,
                            Boolean::class.javaPrimitiveType,
                            String::class.java
                        ).invoke(inst, keyword, false, "1") as? String
                    }
                    if (res3.isSuccess && !res3.getOrNull().isNullOrBlank()) {
                        raw = res3.getOrNull().orEmpty()
                        lastErr = null
                    } else if (lastErr == null && res3.isFailure) {
                        lastErr = res3.exceptionOrNull()
                    }
                }
                if (raw.isNotBlank()) {
                    val items = parseSpiderVodList(raw, site)
                    if (items.isNotEmpty()) return items
                    onLog?.invoke("[EMPTY-JAR] ${site.name} len=${raw.length}")
                } else if (lastErr != null) {
                    val cause = (lastErr as? java.lang.reflect.InvocationTargetException)?.targetException ?: lastErr
                    onLog?.invoke("[ERR-JAR] ${site.name}: ${cause?.javaClass?.simpleName}: ${cause?.message}")
                }
            } else if (!site.isXbpqOrXyq) {
                val jarSpec = site.jar.ifBlank { configSpiderUrl }
                onLog?.invoke("[SKIP-JAR] ${site.name} (${site.api}) jar=${jarSpec.take(50)}")
            }
            if (site.isXbpqOrXyq) {
                return xbpqSearch(site, keyword)
            }
        return emptyList()
    }

    suspend fun detailContent(site: TvBoxSite, configSpiderUrl: String, vodId: String): VodDetail? =
        withContext(Dispatchers.IO) {
            if (site.isJsSpider) {
                val raw = runJsSpider(site, "detail", vodId)
                return@withContext parseSpiderDetail(raw, site)
            }
            if (site.isPythonSpider) {
                val pyFile = downloadPyScript(site) ?: return@withContext null
                val raw = runCatching {
                    val py = ensurePython()
                    py.getModule("py_spider_runner")
                        .callAttr("detail_content", pyFile.absolutePath, site.ext, vodId)
                        ?.toString().orEmpty()
                }.onFailure { err ->
                    onLog?.invoke("[ERR-PY-DETAIL] ${site.name}: ${err.message}")
                }.getOrNull().orEmpty()
                return@withContext parseSpiderDetail(raw, site)
            }
            val inst = getSpiderInstance(site, configSpiderUrl)
            if (inst != null) {
                val raw = runCatching {
                    inst.javaClass.getMethod("detailContent", List::class.java)
                        .invoke(inst, listOf(vodId)) as? String
                }.getOrNull().orEmpty()
                val detail = parseSpiderDetail(raw, site)
                if (detail != null) return@withContext detail
            }
            if (site.isXbpqOrXyq) {
                return@withContext xbpqDetail(site, vodId)
            }
            null
        }

    suspend fun playerContent(site: TvBoxSite, configSpiderUrl: String, flag: String, id: String): String? =
        withContext(Dispatchers.IO) {
            if (site.isJsSpider) {
                val raw = runJsSpider(site, "play", flag, id)
                if (raw.isBlank()) return@withContext null
                return@withContext runCatching {
                    val o = JSONObject(raw)
                    o.optString("url").trim().takeIf { it.startsWith("http://") || it.startsWith("https://") }
                }.getOrNull()
            }
            if (site.isPythonSpider) {
                val pyFile = downloadPyScript(site) ?: return@withContext null
                val raw = runCatching {
                    val py = ensurePython()
                    py.getModule("py_spider_runner")
                        .callAttr("player_content", pyFile.absolutePath, site.ext, flag, id)
                        ?.toString().orEmpty()
                }.onFailure { err ->
                    onLog?.invoke("[ERR-PY-PLAY] ${site.name}: ${err.message}")
                }.getOrNull().orEmpty()
                if (raw.isBlank()) return@withContext null
                return@withContext runCatching {
                    val o = JSONObject(raw)
                    o.optString("url").trim().takeIf { it.startsWith("http://") || it.startsWith("https://") }
                }.getOrNull()
            }
            val inst = getSpiderInstance(site, configSpiderUrl) ?: return@withContext null
            val raw = runCatching {
                inst.javaClass.getMethod(
                    "playerContent",
                    String::class.java,
                    String::class.java,
                    List::class.java
                ).invoke(inst, flag, id, emptyList<String>()) as? String
            }.getOrNull().orEmpty()
            if (raw.isBlank()) return@withContext null
            runCatching {
                val o = JSONObject(raw)
                o.optString("url").trim().takeIf { it.startsWith("http://") || it.startsWith("https://") }
            }.getOrNull()
        }

    // ==================== TVBox Result JSON 解析 ====================

    private fun parseSpiderHomeResult(raw: String, site: TvBoxSite): Pair<List<VodCategory>, List<VodItem>> {
        val t = raw.trim()
        if (!t.startsWith("{")) return emptyList<VodCategory>() to emptyList()
        return runCatching {
            val root = JSONObject(t)
            val cats = mutableListOf<VodCategory>()
            val clsArr = root.optJSONArray("class")
            if (clsArr != null) {
                for (i in 0 until clsArr.length()) {
                    val o = clsArr.optJSONObject(i) ?: continue
                    val id = o.opt("type_id")?.toString().orEmpty()
                    val name = o.optString("type_name").trim()
                    if (id.isNotBlank() && name.isNotBlank()) cats.add(VodCategory(id, name))
                }
            }
            cats to parseSpiderVodList(t, site)
        }.getOrDefault(emptyList<VodCategory>() to emptyList())
    }

    private fun parseSpiderVodList(raw: String, site: TvBoxSite): List<VodItem> {
        val t = raw.trim()
        if (!t.startsWith("{")) return emptyList()
        return runCatching {
            val arr = JSONObject(t).optJSONArray("list") ?: return emptyList()
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val name = o.optString("vod_name").trim()
                    if (name.isEmpty()) continue
                    add(
                        VodItem(
                            vodId = o.opt("vod_id")?.toString().orEmpty(),
                            vodName = name,
                            vodPic = o.optString("vod_pic").trim(),
                            vodRemarks = o.optString("vod_remarks").trim(),
                            vodYear = o.optString("vod_year").trim(),
                            vodArea = o.optString("vod_area").trim(),
                            vodActor = o.optString("vod_actor").trim(),
                            vodDirector = o.optString("vod_director").trim(),
                            vodContent = o.optString("vod_content").replace(Regex("<[^>]+>"), "").trim(),
                            typeName = o.optString("type_name").trim(),
                            siteKey = site.key,
                            siteName = site.name,
                            siteApi = site.effectiveApi
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun parseSpiderDetail(raw: String, site: TvBoxSite): VodDetail? {
        val t = raw.trim()
        if (!t.startsWith("{")) return null
        return runCatching {
            val arr = JSONObject(t).optJSONArray("list") ?: return null
            if (arr.length() == 0) return null
            val o = arr.getJSONObject(0)
            val item = VodItem(
                vodId = o.opt("vod_id")?.toString().orEmpty(),
                vodName = o.optString("vod_name").trim(),
                vodPic = o.optString("vod_pic").trim(),
                vodRemarks = o.optString("vod_remarks").trim(),
                vodYear = o.optString("vod_year").trim(),
                vodArea = o.optString("vod_area").trim(),
                vodActor = o.optString("vod_actor").trim(),
                vodDirector = o.optString("vod_director").trim(),
                vodContent = o.optString("vod_content").replace(Regex("<[^>]+>"), "").trim(),
                typeName = o.optString("type_name").trim(),
                siteKey = site.key,
                siteName = site.name,
                siteApi = site.effectiveApi
            )
            val flags = o.optString("vod_play_from").split("$$$")
            val urlGroups = o.optString("vod_play_url").split("$$$")
            val lines = urlGroups.indices.mapNotNull { idx ->
                val flag = flags.getOrNull(idx)?.trim().orEmpty().ifBlank { "线路 ${idx + 1}" }
                val eps = urlGroups[idx].split('#').mapNotNull { entry ->
                    val clean = entry.trim()
                    if (clean.isEmpty()) return@mapNotNull null
                    val parts = clean.split('$', limit = 2)
                    if (parts.size == 2) VodEpisode(parts[0].trim().ifBlank { "正片" }, parts[1].trim())
                    else VodEpisode("正片", clean)
                }.filter { it.url.isNotBlank() }
                if (eps.isEmpty()) null else VodPlayLine(flag, eps)
            }
            VodDetail(item = item, playLines = lines)
        }.getOrNull()
    }

    // ==================== 内置轻量 XBPQ / XYQHiker JSON 规则回退引擎 ====================

    private suspend fun loadRuleJson(site: TvBoxSite): JSONObject? {
        val txt = resolveExtString(site.ext, forceDownloadJson = true)
        return runCatching { JSONObject(txt) }.getOrNull()
    }

    private fun extractByRule(html: String, rule: String): String {
        if (rule.isBlank()) return ""
        val parts = rule.split("&&")
        if (parts.size == 2) {
            val sIdx = html.indexOf(parts[0])
            if (sIdx < 0) return ""
            val start = sIdx + parts[0].length
            val eIdx = html.indexOf(parts[1], startIndex = start)
            if (eIdx < 0) return ""
            return html.substring(start, eIdx).replace(Regex("<[^>]+>"), "").trim()
        }
        return runCatching {
            Regex(rule).find(html)?.groupValues?.lastOrNull()?.replace(Regex("<[^>]+>"), "")?.trim().orEmpty()
        }.getOrDefault("")
    }

    private fun extractAllByRule(html: String, rule: String): List<String> {
        if (rule.isBlank()) return emptyList()
        val parts = rule.split("&&")
        if (parts.size == 2) {
            val out = mutableListOf<String>()
            var pos = 0
            while (pos < html.length) {
                val s = html.indexOf(parts[0], startIndex = pos)
                if (s < 0) break
                val start = s + parts[0].length
                val e = html.indexOf(parts[1], startIndex = start)
                if (e < 0) break
                out.add(html.substring(start, e))
                pos = e + parts[1].length
            }
            return out
        }
        return emptyList()
    }

    private fun resolveUrl(base: String, rel: String): String {
        val c = rel.trim()
        if (c.startsWith("http://") || c.startsWith("https://")) return c
        return runCatching { URL(URL(base), c).toString() }.getOrDefault(c)
    }

    private suspend fun xbpqHome(site: TvBoxSite): Pair<List<VodCategory>, List<VodItem>>? {
        val rule = loadRuleJson(site) ?: return null
        val homeUrl = rule.optString("主页url").ifBlank { rule.optString("首页url") }.trim()
        if (!homeUrl.startsWith("http")) return null
        val catNames = rule.optString("分类").split("#").filter { it.contains("$") }
        val cats = catNames.mapNotNull {
            val p = it.split("$", limit = 2)
            if (p.size == 2) VodCategory(p[1].trim(), p[0].trim()) else null
        }
        val html = runCatching { String(downloadBytes(homeUrl, 7_000), Charsets.UTF_8) }.getOrNull().orEmpty()
        val items = parseRuleVodBlocks(html, homeUrl, rule, site)
        return cats to items
    }

    private suspend fun xbpqCategory(site: TvBoxSite, tid: String, page: Int): List<VodItem> {
        val rule = loadRuleJson(site) ?: return emptyList()
        val tpl = rule.optString("分类url").trim()
        if (tpl.isBlank()) return emptyList()
        val url = tpl.replace("{cateId}", tid).replace("{catePg}", page.toString())
        val html = runCatching { String(downloadBytes(url, 7_000), Charsets.UTF_8) }.getOrNull().orEmpty()
        return parseRuleVodBlocks(html, url, rule, site)
    }

    private suspend fun xbpqSearch(site: TvBoxSite, keyword: String): List<VodItem> {
        val rule = loadRuleJson(site) ?: return emptyList()
        val tpl = rule.optString("搜索url").trim()
        if (tpl.isBlank()) return emptyList()
        val wd = URLEncoder.encode(keyword.trim(), "UTF-8")
        val url = tpl.replace("{wd}", wd).replace("{pg}", "1")
        val html = runCatching { String(downloadBytes(url, 5_000), Charsets.UTF_8) }.getOrNull().orEmpty()
        return parseRuleVodBlocks(html, url, rule, site)
    }

    private fun parseRuleVodBlocks(html: String, baseUrl: String, rule: JSONObject, site: TvBoxSite): List<VodItem> {
        if (html.isBlank()) return emptyList()
        val arrRule = rule.optString("数组").ifBlank { rule.optString("搜索数组") }
        val blocks = extractAllByRule(html, arrRule)
        val titleRule = rule.optString("标题").ifBlank { "title=\"&&\"" }
        val linkRule = rule.optString("链接").ifBlank { "href=\"&&\"" }
        val picRule = rule.optString("图片").ifBlank { "data-original=\"&&\"" }
        val remarkRule = rule.optString("副标题")
        return blocks.mapNotNull { blk ->
            val name = extractByRule(blk, titleRule)
            val link = extractByRule(blk, linkRule)
            if (name.isBlank() || link.isBlank()) return@mapNotNull null
            VodItem(
                vodId = resolveUrl(baseUrl, link),
                vodName = name,
                vodPic = extractByRule(blk, picRule).let { if (it.isNotBlank()) resolveUrl(baseUrl, it) else "" },
                vodRemarks = extractByRule(blk, remarkRule),
                siteKey = site.key,
                siteName = site.name,
                siteApi = site.effectiveApi
            )
        }
    }

    private suspend fun xbpqDetail(site: TvBoxSite, vodId: String): VodDetail? {
        val rule = loadRuleJson(site) ?: return null
        val url = if (vodId.startsWith("http")) vodId else resolveUrl(rule.optString("主页url"), vodId)
        val html = runCatching { String(downloadBytes(url, 7_000), Charsets.UTF_8) }.getOrNull().orEmpty()
        if (html.isBlank()) return null
        val lineBlocks = extractAllByRule(html, rule.optString("播放数组"))
        val flagNames = extractAllByRule(html, rule.optString("线路数组"))
            .map { it.replace(Regex("<[^>]+>"), "").trim() }
        val epRule = rule.optString("播放列表").ifBlank { "<a&&</a>" }
        val lines = lineBlocks.mapIndexedNotNull { idx, blk ->
            val eps = extractAllByRule(blk, epRule).mapNotNull { a ->
                val href = extractByRule(a, "href=\"&&\"")
                val epName = a.replace(Regex("<[^>]+>"), "").trim().ifBlank { "正片" }
                if (href.isBlank()) null else VodEpisode(epName, resolveUrl(url, href))
            }
            if (eps.isEmpty()) null else VodPlayLine(flagNames.getOrNull(idx)?.ifBlank { "线路 ${idx + 1}" } ?: "线路 ${idx + 1}", eps)
        }
        if (lines.isEmpty()) return null
        return VodDetail(
            item = VodItem(vodId = vodId, vodName = extractByRule(html, "<h1&&</h1>").ifBlank { site.name }, siteKey = site.key, siteName = site.name),
            playLines = lines
        )
    }
}
