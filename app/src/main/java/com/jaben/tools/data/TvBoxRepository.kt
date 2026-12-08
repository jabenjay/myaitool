package com.jaben.tools.data

import android.content.Context
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.StringReader
import java.net.HttpURLConnection
import java.net.IDN
import java.net.URI
import java.net.URL
import java.net.URLEncoder
import java.util.Locale
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

data class TvBoxOrganizeState(
    val isRunning: Boolean = false,
    val hasRun: Boolean = false,
    val totalSteps: Int = 0,
    val completedSteps: Int = 0,
    val currentLabel: String = "",
    val totalSubs: Int = 0,
    val builtinSubCount: Int = 0,
    val customSubCount: Int = 0,
    val collectedSiteCount: Int = 0,
    val duplicateSkippedCount: Int = 0,
    val failedSubs: List<String> = emptyList(),
    val subLogs: List<String> = emptyList(),
    val finishedAtMs: Long = 0L
) {
    val progress: Float
        get() = if (totalSteps <= 0) 0f else (completedSteps.toFloat() / totalSteps.toFloat()).coerceIn(0f, 1f)
}

class TvBoxRepository(context: Context) {

    private val prefs = context.getSharedPreferences("jools_tvbox_repo", Context.MODE_PRIVATE)

    private val appContext = context.applicationContext
    private val spiderManager by lazy { TvBoxSpiderManager(appContext) { appendSearchLog(it) } }
    private val siteSpiderJarMap = java.util.concurrent.ConcurrentHashMap<String, String>()

    private val searchLogBuffer = java.util.Collections.synchronizedList(mutableListOf<String>())
    private val searchLogTimeFmt = java.text.SimpleDateFormat("HH:mm:ss.SSS", Locale.ROOT)

    fun clearSpiderInstances() {
        spiderManager.clearInstances()
    }

    fun clearSearchLogs() {
        searchLogBuffer.clear()
    }

    fun appendSearchLog(msg: String) {
        val ts = synchronized(searchLogTimeFmt) { searchLogTimeFmt.format(java.util.Date()) }
        synchronized(searchLogBuffer) {
            if (searchLogBuffer.size >= 400) {
                searchLogBuffer.removeAt(0)
            }
            searchLogBuffer.add("[$ts] $msg")
        }
    }

    fun getSearchLogsText(): String = synchronized(searchLogBuffer) {
        if (searchLogBuffer.isEmpty()) "暂无搜索日志，请先执行一次影片搜索。"
        else searchLogBuffer.joinToString("\n")
    }

    private val tvBoxSslSocketFactory: javax.net.ssl.SSLSocketFactory? by lazy {
        runCatching {
            val tm = arrayOf<javax.net.ssl.TrustManager>(object : javax.net.ssl.X509TrustManager {
                override fun checkClientTrusted(chain: Array<java.security.cert.X509Certificate>, authType: String) {}
                override fun checkServerTrusted(chain: Array<java.security.cert.X509Certificate>, authType: String) {}
                override fun getAcceptedIssuers(): Array<java.security.cert.X509Certificate> = emptyArray()
            })
            val sc = javax.net.ssl.SSLContext.getInstance("TLS")
            sc.init(null, tm, java.security.SecureRandom())
            sc.socketFactory
        }.getOrNull()
    }

    private val tvBoxHostnameVerifier = javax.net.ssl.HostnameVerifier { _, _ -> true }

    private val searchDispatcher by lazy {
        java.util.concurrent.Executors.newFixedThreadPool(48).asCoroutineDispatcher()
    }


    companion object {
        const val PRESET_FANTAIYING_ID = "preset_fantaiying"
        const val PRESET_FANTAIYING_URL = "http://www.饭太硬.cc/tv"
        private val FANTAIYING_FALLBACK_URLS = listOf(
            "http://www.饭太硬.cc/tv",
            "http://www.xn--z7x900a.cc/tv",
            "http://www.xn--z7x900a.com/tv",
            "http://www.饭太硬.com/tv",
            "http://xn--z7x900a.top/tv",
            "http://饭太硬.top/tv",
            "https://www.xn--z7x900a.com/tv",
            "https://www.饭太硬.com/tv"
        )

        private val FEIMAO_FALLBACK_URLS = listOf(
            "http://肥猫.com",
            "https://肥猫.com",
            "http://www.xn--z7x900a.com",
            "http://肥猫.live/tv",
            "https://肥猫.live/tv",
            "http://我不是.摸鱼儿.top",
            "http://cdn.qiaoji8.com/tvbox.json"
        )

        private const val KEY_SUBSCRIPTIONS = "tvbox_subscriptions"
        private const val KEY_SEEDED_V2 = "tvbox_seeded_v3"
        private const val KEY_ACTIVE_SUB_ID = "tvbox_active_sub_id"
        private const val KEY_CACHED_CONFIG_PREFIX = "tvbox_cached_cfg_"
        private const val KEY_HISTORY = "tvbox_watch_history"
        private const val KEY_ACTIVE_SITE_KEY = "tvbox_active_site_key"
        private const val KEY_ACTIVE_REPO_URL = "tvbox_active_repo_url"
        private const val KEY_SEARCH_HISTORY = "tvbox_search_history"
        const val BUILTIN_CMS_DIRECT_ID = "builtin_cms_direct"

        val BUILTIN_DIRECT_CMS_SITES = listOf(
            TvBoxSite(key = "builtin_dytt", name = "电影天堂资源", type = 1, api = "http://caiji.dyttzyapi.com/api.php/provide/vod/"),
            TvBoxSite(key = "builtin_lz", name = "量子资源", type = 1, api = "https://cj.lziapi.com/api.php/provide/vod/"),
            TvBoxSite(key = "builtin_ff", name = "非凡资源", type = 1, api = "https://cj.ffzyapi.com/api.php/provide/vod/"),
            TvBoxSite(key = "builtin_sn", name = "索尼资源", type = 1, api = "https://suoniapi.com/api.php/provide/vod/"),
            TvBoxSite(key = "builtin_bf", name = "暴风资源", type = 1, api = "https://bfzyapi.com/api.php/provide/vod/"),
            TvBoxSite(key = "builtin_wl", name = "卧龙资源", type = 1, api = "https://collect.wolongzy.cc/api.php/provide/vod/"),
            TvBoxSite(key = "builtin_js", name = "极速资源", type = 1, api = "https://jszyapi.com/api.php/provide/vod/"),
            TvBoxSite(key = "builtin_hn", name = "红牛资源", type = 1, api = "https://www.hongniuzy2.com/api.php/provide/vod/"),
            TvBoxSite(key = "builtin_gs", name = "光速资源", type = 1, api = "https://api.guangsuapi.com/api.php/provide/vod/"),
            TvBoxSite(key = "builtin_mt", name = "茅台资源", type = 1, api = "https://mtzy.me/api.php/provide/vod/")
        )

        private val DEFAULT_BUILTIN_SOURCES = listOf(
            TvBoxSubscription(PRESET_FANTAIYING_ID, "饭太硬", PRESET_FANTAIYING_URL, isPreset = false),
            TvBoxSubscription(BUILTIN_CMS_DIRECT_ID, "精选直连片源", "builtin://cms_direct", isPreset = false),
            TvBoxSubscription("builtin_feimao", "肥猫多仓", "http://肥猫.com", isPreset = false),
            TvBoxSubscription("builtin_xc", "采集直连源 (XC)", "https://raw.githubusercontent.com/hy5528/tvbox/main/XC.json", isPreset = false),
            TvBoxSubscription("builtin_dianshi", "Qist 电视直连源", "https://raw.githubusercontent.com/qist/tvbox/master/dianshi.json", isPreset = false),
            TvBoxSubscription("builtin_zy", "采集接口大全 (zy)", "https://raw.githubusercontent.com/hd9211/Tvbox1/main/zy.json", isPreset = false),
            TvBoxSubscription("builtin_gao", "高天流云 (0821)", "https://raw.githubusercontent.com/gaotianliuyun/gao/master/0821.json", isPreset = false)
        )

        private val organizeStateFlow = kotlinx.coroutines.flow.MutableStateFlow(TvBoxOrganizeState())
        private val organizeScope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + Dispatchers.IO)
        @Volatile
        private var organizeJob: kotlinx.coroutines.Job? = null
    }

    val organizeState: kotlinx.coroutines.flow.StateFlow<TvBoxOrganizeState>
        get() = organizeStateFlow

    private fun isBuiltinSub(sub: TvBoxSubscription): Boolean {
        return sub.isPreset ||
            sub.id == PRESET_FANTAIYING_ID ||
            sub.id == BUILTIN_CMS_DIRECT_ID ||
            sub.id.startsWith("builtin_") ||
            DEFAULT_BUILTIN_SOURCES.any { it.id == sub.id || it.url == sub.url }
    }

    private fun ensureBuiltinSeeded(): List<TvBoxSubscription> {
        val raw = prefs.getString(KEY_SUBSCRIPTIONS, null).orEmpty()
        val existing = if (raw.isBlank()) emptyList() else runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val id = o.optString("id")
                    val name = o.optString("name")
                    val url = o.optString("url")
                    if (id.isNotBlank() && url.isNotBlank()) {
                        val fixedUrl = if (id == PRESET_FANTAIYING_ID && url == "http://www.饭太硬.com/tv") PRESET_FANTAIYING_URL else url
                        add(TvBoxSubscription(id = id, name = name.ifBlank { "自定义影视源" }, url = fixedUrl, isPreset = false))
                    }
                }
            }
        }.getOrDefault(emptyList())

        if (!prefs.getBoolean(KEY_SEEDED_V2, false)) {
            val existingIds = existing.map { it.id }.toSet()
            val existingUrls = existing.map { it.url }.toSet()
            val merged = (DEFAULT_BUILTIN_SOURCES.filter { it.id !in existingIds && it.url !in existingUrls } + existing)
            saveCustomSubscriptions(merged)
            prefs.edit().putBoolean(KEY_SEEDED_V2, true).apply()
            return merged
        }
        return existing
    }

    fun getSubscriptions(): List<TvBoxSubscription> = ensureBuiltinSeeded()

    fun getActiveSubscriptionId(): String {
        val subs = getSubscriptions().sortedBy { if (isBuiltinSub(it)) 1 else 0 }
        val saved = prefs.getString(KEY_ACTIVE_SUB_ID, "").orEmpty()
        return subs.firstOrNull { it.id == saved }?.id
            ?: subs.firstOrNull { it.id == "builtin_gao" }?.id
            ?: subs.firstOrNull()?.id
            ?: "builtin_gao"
    }

    fun saveSubscriptionOrder(orderedIds: List<String>) {
        val current = getSubscriptions()
        val byId = current.associateBy { it.id }
        val reordered = orderedIds.mapNotNull { byId[it] } + current.filter { it.id !in orderedIds }
        saveCustomSubscriptions(reordered)
    }

    fun setActiveSubscriptionId(id: String) {
        prefs.edit().putString(KEY_ACTIVE_SUB_ID, id).apply()
    }

    fun addSubscription(name: String, url: String): TvBoxSubscription {
        val sub = TvBoxSubscription(
            id = "sub_${UUID.randomUUID()}",
            name = name.trim().ifBlank { "自定义影视源" },
            url = url.trim(),
            isPreset = false
        )
        val all = getSubscriptions() + sub
        saveCustomSubscriptions(all)
        setActiveSubscriptionId(sub.id)
        return sub
    }

    fun updateSubscription(id: String, name: String, url: String) {
        val all = getSubscriptions().map {
            if (it.id == id) it.copy(name = name.trim().ifBlank { it.name }, url = url.trim()) else it
        }
        saveCustomSubscriptions(all)
        prefs.edit().remove(KEY_CACHED_CONFIG_PREFIX + id).apply()
    }

    fun deleteSubscription(id: String) {
        val all = getSubscriptions().filter { it.id != id }
        saveCustomSubscriptions(all)
        prefs.edit().remove(KEY_CACHED_CONFIG_PREFIX + id).apply()
        if (getActiveSubscriptionId() == id) {
            all.firstOrNull()?.let { setActiveSubscriptionId(it.id) }
        }
    }

    private fun saveCustomSubscriptions(list: List<TvBoxSubscription>) {
        val arr = JSONArray()
        list.forEach {
            arr.put(JSONObject().apply {
                put("id", it.id)
                put("name", it.name)
                put("url", it.url)
            })
        }
        prefs.edit().putString(KEY_SUBSCRIPTIONS, arr.toString()).apply()
    }

    data class HomeWallCache(
        val siteKey: String,
        val siteName: String,
        val selectedCategoryId: String,
        val categories: List<VodCategory>,
        val items: List<VodItem>,
        val lastRefreshDate: String,
        val isDoubanFallback: Boolean = false
    )

    fun todayDateString(): String {
        return java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.getDefault()).format(java.util.Date())
    }

    fun getCachedHomeWall(): HomeWallCache? {
        val raw = prefs.getString("tvbox_home_wall_cache", null) ?: return null
        return runCatching {
            val obj = JSONObject(raw)
            val siteKey = obj.optString("siteKey")
            if (siteKey.isBlank()) return null
            val catsArr = obj.optJSONArray("categories") ?: JSONArray()
            val cats = buildList {
                for (i in 0 until catsArr.length()) {
                    val c = catsArr.optJSONObject(i) ?: continue
                    add(VodCategory(c.optString("typeId"), c.optString("typeName")))
                }
            }
            val itemsArr = obj.optJSONArray("items") ?: JSONArray()
            val items = buildList {
                for (i in 0 until itemsArr.length()) {
                    val it = itemsArr.optJSONObject(i) ?: continue
                    add(
                        VodItem(
                            vodId = it.optString("vodId"),
                            vodName = it.optString("vodName"),
                            vodPic = it.optString("vodPic"),
                            vodRemarks = it.optString("vodRemarks"),
                            vodYear = it.optString("vodYear"),
                            vodArea = it.optString("vodArea"),
                            vodActor = it.optString("vodActor"),
                            vodContent = it.optString("vodContent"),
                            typeName = it.optString("typeName"),
                            siteKey = it.optString("siteKey"),
                            siteName = it.optString("siteName"),
                            siteApi = it.optString("siteApi")
                        )
                    )
                }
            }
            if (items.isEmpty()) return null
            HomeWallCache(
                siteKey = siteKey,
                siteName = obj.optString("siteName"),
                selectedCategoryId = obj.optString("selectedCategoryId"),
                categories = cats,
                items = items,
                lastRefreshDate = obj.optString("lastRefreshDate"),
                isDoubanFallback = obj.optBoolean("isDoubanFallback", false)
            )
        }.getOrNull()
    }

    fun saveCachedHomeWall(
        site: TvBoxSite,
        selectedCategoryId: String,
        categories: List<VodCategory>,
        items: List<VodItem>,
        isDoubanFallback: Boolean = false,
        refreshDate: String = todayDateString()
    ) {
        if (items.isEmpty()) return
        runCatching {
            val catsArr = JSONArray()
            categories.forEach { c ->
                catsArr.put(JSONObject().put("typeId", c.typeId).put("typeName", c.typeName))
            }
            val itemsArr = JSONArray()
            items.take(60).forEach { it ->
                itemsArr.put(
                    JSONObject()
                        .put("vodId", it.vodId)
                        .put("vodName", it.vodName)
                        .put("vodPic", it.vodPic)
                        .put("vodRemarks", it.vodRemarks)
                        .put("vodYear", it.vodYear)
                        .put("vodArea", it.vodArea)
                        .put("vodActor", it.vodActor)
                        .put("vodContent", it.vodContent)
                        .put("typeName", it.typeName)
                        .put("siteKey", it.siteKey)
                        .put("siteName", it.siteName)
                        .put("siteApi", it.siteApi)
                )
            }
            val root = JSONObject()
                .put("siteKey", site.key)
                .put("siteName", site.name)
                .put("selectedCategoryId", selectedCategoryId)
                .put("categories", catsArr)
                .put("items", itemsArr)
                .put("lastRefreshDate", refreshDate)
                .put("isDoubanFallback", isDoubanFallback)
            prefs.edit().putString("tvbox_home_wall_cache", root.toString()).apply()
        }
    }

    fun getSavedActiveSiteKey(): String = prefs.getString(KEY_ACTIVE_SITE_KEY, "").orEmpty()

    fun saveActiveSiteKey(key: String) {
        prefs.edit().putString(KEY_ACTIVE_SITE_KEY, key).apply()
    }

    fun getSavedSiteCategoryId(siteKey: String): String {
        if (siteKey.isBlank()) return ""
        val raw = prefs.getString("tvbox_site_category_map", null) ?: return ""
        return runCatching { JSONObject(raw).optString(siteKey, "") }.getOrDefault("")
    }

    fun saveSiteCategoryId(siteKey: String, categoryId: String) {
        if (siteKey.isBlank()) return
        runCatching {
            val raw = prefs.getString("tvbox_site_category_map", null)
            val obj = if (!raw.isNullOrBlank()) JSONObject(raw) else JSONObject()
            if (categoryId.isBlank()) obj.remove(siteKey) else obj.put(siteKey, categoryId)
            prefs.edit().putString("tvbox_site_category_map", obj.toString()).apply()
        }
    }

    fun getSavedActiveRepoUrl(): String = prefs.getString(KEY_ACTIVE_REPO_URL, "").orEmpty()

    fun saveActiveRepoUrl(url: String) {
        prefs.edit().putString(KEY_ACTIVE_REPO_URL, url).apply()
    }

    fun getSearchHistory(): List<String> {
        val raw = prefs.getString(KEY_SEARCH_HISTORY, "[]") ?: "[]"
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { arr.optString(it).trim().takeIf { s -> s.isNotEmpty() } }
        }.getOrDefault(emptyList())
    }

    fun addSearchHistory(query: String): List<String> {
        val clean = query.trim()
        if (clean.isEmpty()) return getSearchHistory()
        val updated = (listOf(clean) + getSearchHistory().filterNot { it.equals(clean, ignoreCase = true) }).take(30)
        prefs.edit().putString(KEY_SEARCH_HISTORY, JSONArray(updated).toString()).apply()
        return updated
    }

    fun removeSearchHistory(query: String): List<String> {
        val updated = getSearchHistory().filterNot { it == query }
        prefs.edit().putString(KEY_SEARCH_HISTORY, JSONArray(updated).toString()).apply()
        return updated
    }

    private val mergedPoolFile by lazy { java.io.File(appContext.filesDir, "tvbox_merged_sites_v1.json") }

    private fun normalizeDedupUrl(raw: String): String {
        return raw.trim()
            .lowercase(Locale.ROOT)
            .replaceFirst(Regex("^https?://"), "")
            .trimEnd('/')
    }

    private fun siteDedupKey(site: TvBoxSite): String {
        return if (site.isHttpDirectSupported) {
            "http|${normalizeDedupUrl(site.effectiveApi)}"
        } else {
            val apiNorm = normalizeDedupUrl(site.api)
            val extTrim = site.ext.trim()
            val extNorm = if (extTrim.startsWith("http://", ignoreCase = true) || extTrim.startsWith("https://", ignoreCase = true)) {
                normalizeDedupUrl(extTrim)
            } else {
                extTrim
            }
            "plugin|$apiNorm|$extNorm"
        }
    }


    suspend fun refreshSingleSubscription(sub: TvBoxSubscription): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val cfg = if (sub.id == BUILTIN_CMS_DIRECT_ID || sub.url == "builtin://cms_direct") {
                TvBoxParsedConfig(sites = BUILTIN_DIRECT_CMS_SITES)
            } else {
                withTimeoutOrNull(20_000L) { loadConfig(sub) }
                    ?: error("获取超时或解析失败")
            }
            val collected = mutableListOf<TvBoxSite>()
            collected.addAll(cfg.sites.filter { it.isAnySupported && it.searchable })
            if (cfg.repos.isNotEmpty()) {
                val repoConfigs = coroutineScope {
                    cfg.repos.take(30).map { r ->
                        async {
                            withTimeoutOrNull(15_000L) {
                                runCatching { loadConfig(sub, overrideUrl = r.url) }.getOrNull()
                            }
                        }
                    }.awaitAll()
                }.filterNotNull()
                repoConfigs.forEach { rc ->
                    collected.addAll(rc.sites.filter { it.isAnySupported && it.searchable })
                }
            }
            val existing = loadMergedSitePool()
            val seen = mutableSetOf<String>()
            val merged = mutableListOf<TvBoxSite>()
            // 新刷新的站点优先放前面
            for (s in collected) {
                if (seen.add(siteDedupKey(s))) {
                    val jarVal = s.jar.ifBlank { siteSpiderJarMap[s.key].orEmpty() }
                    merged.add(if (s.jar.isBlank() && jarVal.isNotBlank()) s.copy(jar = jarVal) else s)
                }
            }
            for (s in existing) {
                if (seen.add(siteDedupKey(s))) {
                    merged.add(s)
                }
            }
            if (merged.isNotEmpty()) {
                saveMergedSitePool(merged)
            }
            appendSearchLog("单个订阅更新完成: ${sub.name}, 可搜站点=${collected.size}, 总池=${merged.size}")
            collected.size
        }
    }

    fun loadMergedSitePool(): List<TvBoxSite> {
        return runCatching {
            if (!mergedPoolFile.exists()) return emptyList()
            val arr = JSONArray(mergedPoolFile.readText(Charsets.UTF_8))
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val site = TvBoxSite(
                        key = o.optString("key"),
                        name = o.optString("name"),
                        type = o.optInt("type", 1),
                        api = o.optString("api"),
                        searchable = o.optBoolean("searchable", true),
                        quickSearch = o.optBoolean("quickSearch", true),
                        filterable = o.optBoolean("filterable", false),
                        ext = o.optString("ext"),
                        jar = o.optString("jar")
                    )
                    if (site.isAnySupported && site.searchable) {
                        if (site.jar.isNotBlank() && !siteSpiderJarMap.containsKey(site.key)) {
                            siteSpiderJarMap[site.key] = site.jar
                        }
                        add(site)
                    }
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun saveMergedSitePool(sites: List<TvBoxSite>) {
        runCatching {
            val arr = JSONArray()
            sites.forEach { s ->
                val jarVal = s.jar.ifBlank { siteSpiderJarMap[s.key].orEmpty() }
                arr.put(JSONObject().apply {
                    put("key", s.key)
                    put("name", s.name)
                    put("type", s.type)
                    put("api", s.api)
                    put("searchable", s.searchable)
                    put("quickSearch", s.quickSearch)
                    put("filterable", s.filterable)
                    put("ext", s.ext)
                    put("jar", jarVal)
                })
            }
            mergedPoolFile.writeText(arr.toString(), Charsets.UTF_8)
        }
    }

    suspend fun syncMergedSitePoolInBackground(
        currentSites: List<TvBoxSite> = emptyList(),
        forceRefreshSubs: Boolean = true
    ): List<TvBoxSite> =
        withContext(Dispatchers.IO) {
            val result = mutableListOf<TvBoxSite>()
            val seenKeys = mutableSetOf<String>()
            var dupSkipped = 0
            fun addSite(s: TvBoxSite) {
                if (s.isAnySupported && s.searchable) {
                    if (seenKeys.add(siteDedupKey(s))) {
                        val jarVal = s.jar.ifBlank { siteSpiderJarMap[s.key].orEmpty() }
                        result.add(if (s.jar.isBlank() && jarVal.isNotBlank()) s.copy(jar = jarVal) else s)
                    } else {
                        dupSkipped++
                    }
                }
            }

            // 1. 用户自定义订阅优先刷新并排在前面，确保不被内置源挤到队列末尾
            val subs = getSubscriptions()
            val orderedSubs = subs
                .sortedBy { if (isBuiltinSub(it)) 1 else 0 }
                .distinctBy { normalizeDedupUrl(it.url) }
            val loadedSubConfigs = coroutineScope {
                orderedSubs.map { sub ->
                    async {
                        val fresh = if (forceRefreshSubs && sub.id != BUILTIN_CMS_DIRECT_ID && sub.url != "builtin://cms_direct") {
                            withTimeoutOrNull(20_000L) {
                                runCatching { loadConfig(sub) }.getOrNull()
                            }
                        } else null
                        val cfg = fresh ?: getCachedConfig(sub.id) ?: if (sub.id == BUILTIN_CMS_DIRECT_ID || sub.url == "builtin://cms_direct") {
                            TvBoxParsedConfig(sites = BUILTIN_DIRECT_CMS_SITES)
                        } else {
                            withTimeoutOrNull(20_000L) { runCatching { loadConfig(sub) }.getOrNull() }
                        }
                        sub to cfg
                    }
                }.awaitAll()
            }

            val multiRepoTargets = mutableListOf<Pair<TvBoxSubscription, TvBoxRepoEntry>>()
            for ((sub, cfg) in loadedSubConfigs) {
                if (cfg != null) {
                    cfg.sites.forEach { addSite(it) }
                    cfg.repos.forEach { r -> multiRepoTargets.add(sub to r) }
                }
            }

            // 2. 当前页站点与多仓子仓站点汇总
            currentSites.forEach { addSite(it) }
            if (multiRepoTargets.isNotEmpty()) {
                val uniqueRepos = multiRepoTargets.distinctBy { it.second.url }.take(100)
                coroutineScope {
                    uniqueRepos.map { (sub, repoEntry) ->
                        async {
                            withTimeoutOrNull(20_000L) {
                                runCatching { loadConfig(sub, overrideUrl = repoEntry.url) }.getOrNull()
                            }
                        }
                    }.awaitAll()
                }.filterNotNull().forEach { cfg ->
                    cfg.sites.forEach { addSite(it) }
                }
            }

            // 3. 内置直连 CMS 站点兜底补充
            BUILTIN_DIRECT_CMS_SITES.forEach { addSite(it) }

            if (result.isNotEmpty()) {
                saveMergedSitePool(result)
            }
            appendSearchLog("后台更新汇总全部订阅完成: 订阅=${subs.size}, 多仓子源=${multiRepoTargets.size}, 去重可搜站点=${result.size}")
            result
        }

    fun startOrganizeAllSubscriptions(
        currentSites: List<TvBoxSite> = emptyList(),
        forceRestart: Boolean = false
    ) {
        if (organizeJob?.isActive == true && !forceRestart) return
        if (forceRestart) {
            organizeJob?.cancel()
        }
        organizeJob = organizeScope.launch {
            val subs = getSubscriptions()
            val orderedSubs = subs.sortedBy { if (isBuiltinSub(it)) 1 else 0 }
            val builtinCount = orderedSubs.count { isBuiltinSub(it) }
            val customCount = orderedSubs.size - builtinCount
            val logs = mutableListOf<String>()
            val failed = mutableListOf<String>()
            val result = mutableListOf<TvBoxSite>()
            val seenKeys = mutableSetOf<String>()
            val multiRepoTargets = mutableListOf<Pair<TvBoxSubscription, TvBoxRepoEntry>>()
            val stateMutex = Mutex()
            var dupSkipped = 0

            fun addSite(s: TvBoxSite) {
                if (s.isAnySupported && s.searchable) {
                    if (seenKeys.add(siteDedupKey(s))) {
                        val jarVal = s.jar.ifBlank { siteSpiderJarMap[s.key].orEmpty() }
                        result.add(if (s.jar.isBlank() && jarVal.isNotBlank()) s.copy(jar = jarVal) else s)
                    } else {
                        dupSkipped++
                    }
                }
            }

            currentSites.forEach { addSite(it) }

            organizeStateFlow.value = TvBoxOrganizeState(
                isRunning = true,
                hasRun = true,
                totalSteps = orderedSubs.size.coerceAtLeast(1),
                completedSteps = 0,
                currentLabel = "正在准备整理 ${orderedSubs.size} 个订阅源...",
                totalSubs = orderedSubs.size,
                builtinSubCount = builtinCount,
                customSubCount = customCount,
                collectedSiteCount = result.size,
                failedSubs = emptyList(),
                subLogs = emptyList(),
                finishedAtMs = 0L
            )

            val subSem = Semaphore(4)
            coroutineScope {
                orderedSubs.map { sub ->
                    async {
                        subSem.withPermit {
                            val isBuiltin = isBuiltinSub(sub)
                            val tag = if (isBuiltin) "内置" else "自建"
                            stateMutex.withLock {
                                organizeStateFlow.value = organizeStateFlow.value.copy(
                                    currentLabel = "正在获取[$tag]: ${sub.name}"
                                )
                            }
                            val cfg = if (sub.id == BUILTIN_CMS_DIRECT_ID || sub.url == "builtin://cms_direct") {
                                TvBoxParsedConfig(sites = BUILTIN_DIRECT_CMS_SITES)
                            } else {
                                withTimeoutOrNull(20_000L) {
                                    runCatching { loadConfig(sub) }.getOrNull()
                                } ?: getCachedConfig(sub.id)
                            }
                            stateMutex.withLock {
                                if (cfg != null) {
                                    var addedCount = 0
                                    cfg.sites.forEach { s ->
                                        val before = result.size
                                        addSite(s)
                                        if (result.size > before) addedCount++
                                    }
                                    cfg.repos.forEach { r -> multiRepoTargets.add(sub to r) }
                                    val searchableInCfg = cfg.sites.count { it.isAnySupported && it.searchable }
                                    val repoNote = if (cfg.repos.isNotEmpty()) " (+${cfg.repos.size} 子仓)" else ""
                                    logs.add("[$tag] ${sub.name} · 共${searchableInCfg}站，新增${addedCount}站$repoNote")
                                } else {
                                    failed.add(sub.name)
                                    logs.add("[失败] [$tag] ${sub.name} · 获取超时或解析失败")
                                }
                                val cur = organizeStateFlow.value
                                organizeStateFlow.value = cur.copy(
                                    completedSteps = cur.completedSteps + 1,
                                    collectedSiteCount = result.size,
                                    duplicateSkippedCount = dupSkipped,
                                    failedSubs = failed.toList(),
                                    subLogs = logs.toList()
                                )
                            }
                        }
                    }
                }.awaitAll()
            }

            val uniqueRepos = multiRepoTargets.distinctBy { it.second.url }.take(100)
            if (uniqueRepos.isNotEmpty()) {
                stateMutex.withLock {
                    val cur = organizeStateFlow.value
                    organizeStateFlow.value = cur.copy(
                        totalSteps = cur.totalSteps + uniqueRepos.size,
                        currentLabel = "正在整理 ${uniqueRepos.size} 个多仓子源..."
                    )
                }
                val repoSem = Semaphore(6)
                coroutineScope {
                    uniqueRepos.map { (sub, repoEntry) ->
                        async {
                            repoSem.withPermit {
                                val cfg = withTimeoutOrNull(20_000L) {
                                    runCatching { loadConfig(sub, overrideUrl = repoEntry.url) }.getOrNull()
                                }
                                stateMutex.withLock {
                                    if (cfg != null) {
                                        var addedCount = 0
                                        cfg.sites.forEach { s ->
                                            val before = result.size
                                            addSite(s)
                                            if (result.size > before) addedCount++
                                        }
                                        if (addedCount > 0) {
                                            logs.add("[子仓] ${repoEntry.name} · 新增${addedCount}站")
                                        }
                                    }
                                    val cur = organizeStateFlow.value
                                    organizeStateFlow.value = cur.copy(
                                        completedSteps = cur.completedSteps + 1,
                                        currentLabel = "已整理子仓: ${repoEntry.name}",
                                        collectedSiteCount = result.size,
                                        duplicateSkippedCount = dupSkipped,
                                        subLogs = logs.toList()
                                    )
                                }
                            }
                        }
                    }.awaitAll()
                }
            }

            BUILTIN_DIRECT_CMS_SITES.forEach { addSite(it) }
            if (result.isNotEmpty()) {
                saveMergedSitePool(result)
            }
            appendSearchLog("手动整理全部订阅完成: 订阅=${subs.size}(自建=$customCount), 多仓子源=${uniqueRepos.size}, 去重可搜站点=${result.size}")
            val finalCur = organizeStateFlow.value
            organizeStateFlow.value = finalCur.copy(
                isRunning = false,
                hasRun = true,
                completedSteps = finalCur.totalSteps.coerceAtLeast(1),
                currentLabel = "整理完成，保留 ${result.size} 个站点（已自动去重 $dupSkipped 个）",
                collectedSiteCount = result.size,
                duplicateSkippedCount = dupSkipped,
                failedSubs = failed.toList(),
                subLogs = logs.toList(),
                finishedAtMs = System.currentTimeMillis()
            )
        }
    }

    suspend fun collectHttpDirectSites(currentSites: List<TvBoxSite>): List<TvBoxSite> = withContext(Dispatchers.IO) {
        val result = mutableListOf<TvBoxSite>()
        val seenKeys = mutableSetOf<String>()
        loadMergedSitePool().forEach { s ->
            if (seenKeys.add(siteDedupKey(s))) result.add(s)
        }
        currentSites.filter { it.isAnySupported && it.searchable }.forEach { s ->
            if (seenKeys.add(siteDedupKey(s))) result.add(s)
        }
        BUILTIN_DIRECT_CMS_SITES.forEach { s ->
            if (seenKeys.add(siteDedupKey(s))) result.add(s)
        }
        val subs = getSubscriptions()
        val uncachedSubs = mutableListOf<TvBoxSubscription>()
        for (sub in subs) {
            val cached = getCachedConfig(sub.id)
            val cfg = cached ?: if (sub.id == BUILTIN_CMS_DIRECT_ID || sub.url == "builtin://cms_direct") {
                TvBoxParsedConfig(sites = BUILTIN_DIRECT_CMS_SITES)
            } else {
                uncachedSubs.add(sub)
                null
            }
            cfg?.sites?.filter { it.isAnySupported && it.searchable }?.forEach { s ->
                if (seenKeys.add(siteDedupKey(s))) {
                    result.add(s)
                }
            }
            if (result.size >= 2000) break
        }
        val multiRepoTargets = mutableListOf<Pair<TvBoxSubscription, TvBoxRepoEntry>>()
        for (sub in subs) {
            val cached = getCachedConfig(sub.id)
            if (cached != null && cached.repos.isNotEmpty()) {
                cached.repos.take(6).forEach { r -> multiRepoTargets.add(sub to r) }
            }
        }
        if (uncachedSubs.isNotEmpty() && result.size < 1000) {
            val ch = Channel<Pair<TvBoxSubscription, TvBoxParsedConfig>>(Channel.UNLIMITED)
            val bg = kotlinx.coroutines.CoroutineScope(searchDispatcher)
            val jobs = uncachedSubs.map { sub ->
                bg.launch {
                    val cfg = runCatching { loadConfig(sub) }.getOrNull()
                    if (cfg != null) ch.trySend(sub to cfg) else ch.trySend(sub to TvBoxParsedConfig())
                }
            }
            val loadedPairs = mutableListOf<Pair<TvBoxSubscription, TvBoxParsedConfig>>()
            withTimeoutOrNull(3_500L) {
                repeat(uncachedSubs.size) {
                    val pair = ch.receive()
                    if (pair.second.sites.isNotEmpty() || pair.second.repos.isNotEmpty()) {
                        loadedPairs.add(pair)
                    }
                }
            }
            jobs.forEach { it.cancel() }
            ch.close()
            for ((sub, cfg) in loadedPairs) {
                cfg.sites.filter { it.isAnySupported && it.searchable }.forEach { s ->
                    if (seenKeys.add(siteDedupKey(s))) result.add(s)
                }
                cfg.repos.take(6).forEach { r -> multiRepoTargets.add(sub to r) }
                if (result.size >= 2000) break
            }
        }
        if (multiRepoTargets.isNotEmpty() && result.size < 1000) {
            val uniqueRepos = multiRepoTargets.distinctBy { it.second.url }.take(12)
            val ch = Channel<TvBoxParsedConfig>(Channel.UNLIMITED)
            val bg = kotlinx.coroutines.CoroutineScope(searchDispatcher)
            val jobs = uniqueRepos.map { (sub, repoEntry) ->
                bg.launch {
                    val cfg = runCatching { loadConfig(sub, overrideUrl = repoEntry.url) }.getOrNull()
                    ch.trySend(cfg ?: TvBoxParsedConfig())
                }
            }
            val innerConfigs = mutableListOf<TvBoxParsedConfig>()
            withTimeoutOrNull(3_000L) {
                repeat(uniqueRepos.size) {
                    val cfg = ch.receive()
                    if (cfg.sites.isNotEmpty()) innerConfigs.add(cfg)
                }
            }
            jobs.forEach { it.cancel() }
            ch.close()
            for (cfg in innerConfigs) {
                cfg.sites.filter { it.isAnySupported && it.searchable }.forEach { s ->
                    if (seenKeys.add(siteDedupKey(s))) result.add(s)
                }
                if (result.size >= 2000) break
            }
        }
        val finalSites = result.take(2000)
        appendSearchLog("collectSites: current=${currentSites.size}, subs=${subs.size}, uncached=${uncachedSubs.size}, multiRepo=${multiRepoTargets.size} -> 收集=${finalSites.size}")
        finalSites
    }

    fun getCachedConfig(subId: String): TvBoxParsedConfig? {
        val raw = prefs.getString(KEY_CACHED_CONFIG_PREFIX + subId, null) ?: return null
        return runCatching { parseTvBoxJson(raw) }.getOrNull()
    }

    suspend fun loadConfig(sub: TvBoxSubscription, overrideUrl: String? = null): TvBoxParsedConfig {
        val targetUrl = overrideUrl?.trim()?.takeIf { it.isNotBlank() } ?: sub.url
        if (targetUrl == "builtin://cms_direct" || (overrideUrl == null && sub.id == BUILTIN_CMS_DIRECT_ID && sub.url == "builtin://cms_direct")) {
            return TvBoxParsedConfig(sites = BUILTIN_DIRECT_CMS_SITES)
        }
        val candidates = when {
            overrideUrl == null && sub.id == PRESET_FANTAIYING_ID && sub.url == PRESET_FANTAIYING_URL -> FANTAIYING_FALLBACK_URLS
            overrideUrl == null && (sub.id == "builtin_feimao" || targetUrl.contains("肥猫") || targetUrl.contains("xn--z7x900a")) -> FEIMAO_FALLBACK_URLS
            else -> GitHubMirrorHelper.buildFallbackMirrorUrls(targetUrl) + targetUrl
        }

        var lastError: Throwable? = null
        for (candidate in candidates) {
            val res = runCatching {
                val rawBytes = httpGetBytes(candidate)
                val jsonText = decodeTvBoxConfig(rawBytes)
                val parsed = parseTvBoxJson(jsonText)
                if (parsed.sites.isEmpty() && parsed.repos.isEmpty()) {
                    throw IllegalStateException("配置中未找到有效站点或仓库")
                }
                if (overrideUrl == null) {
                    prefs.edit().putString(KEY_CACHED_CONFIG_PREFIX + sub.id, jsonText).apply()
                }
                parsed
            }
            if (res.isSuccess) return res.getOrThrow()
            lastError = res.exceptionOrNull()
        }
        throw lastError ?: IllegalStateException("加载影视源配置失败")
    }

    private fun normalizeIdnUrl(rawUrl: String): String {
        val trimmed = rawUrl.trim()
        val urlObj = runCatching { URL(trimmed) }.getOrNull() ?: return trimmed
        val host = urlObj.host ?: return trimmed
        if (host.isEmpty() || host.all { it.code < 128 }) return trimmed
        val asciiHost = runCatching { IDN.toASCII(host) }.getOrDefault(host)
        if (asciiHost == host) return trimmed
        val schemeEnd = trimmed.indexOf("://")
        if (schemeEnd < 0) return trimmed
        val hostStart = trimmed.indexOf(host, startIndex = schemeEnd + 3)
        if (hostStart < 0) return trimmed
        return trimmed.substring(0, hostStart) + asciiHost + trimmed.substring(hostStart + host.length)
    }

    private suspend fun httpGetBytes(
        rawUrl: String,
        connectTimeoutMs: Int = 8_000,
        readTimeoutMs: Int = 12_000,
        allowSchemeFallback: Boolean = true
    ): ByteArray = withContext(Dispatchers.IO) {
        val primary = normalizeIdnUrl(rawUrl)
        if (GitHubMirrorHelper.isGitHubResourceUrl(primary) && GitHubMirrorHelper.isEnabled(appContext)) {
            var lastErr: Exception? = null
            val fastConnect = connectTimeoutMs.coerceAtMost(3_500)
            val fastRead = readTimeoutMs.coerceAtMost(5_500)
            for (cand in GitHubMirrorHelper.buildCandidateUrls(appContext, primary)) {
                try {
                    return@withContext httpGetBytesOnce(cand, fastConnect, fastRead)
                } catch (e: Exception) {
                    lastErr = e
                }
            }
            if (lastErr != null) throw lastErr
        }
        try {
            httpGetBytesOnce(primary, connectTimeoutMs, readTimeoutMs)
        } catch (e: Exception) {
            if (!allowSchemeFallback) throw e
            val alt = when {
                primary.startsWith("http://", ignoreCase = true) -> "https://" + primary.substring(7)
                primary.startsWith("https://", ignoreCase = true) -> "http://" + primary.substring(8)
                else -> null
            }
            if (alt != null) {
                runCatching { httpGetBytesOnce(alt, connectTimeoutMs, readTimeoutMs) }.getOrElse { throw e }
            } else {
                throw e
            }
        }
    }

    private fun httpGetBytesWithUa(
        rawUrl: String,
        connectTimeoutMs: Int,
        readTimeoutMs: Int,
        userAgent: String
    ): Pair<Int, ByteArray?> {
        var current = normalizeIdnUrl(rawUrl)
        var redirects = 0
        while (redirects < 5) {
            val conn = (URL(current).openConnection() as HttpURLConnection).apply {
                if (this is javax.net.ssl.HttpsURLConnection) {
                    tvBoxSslSocketFactory?.let { sslSocketFactory = it }
                    hostnameVerifier = tvBoxHostnameVerifier
                }
                requestMethod = "GET"
                instanceFollowRedirects = false
                connectTimeout = connectTimeoutMs
                readTimeout = readTimeoutMs
                setRequestProperty("User-Agent", userAgent)
                setRequestProperty("Accept", "*/*")
            }
            try {
                val code = conn.responseCode
                if (code in 300..399) {
                    val loc = conn.getHeaderField("Location")?.trim()
                    if (!loc.isNullOrBlank()) {
                        current = normalizeIdnUrl(URL(URL(current), loc).toString())
                        redirects++
                        continue
                    }
                }
                if (code !in 200..299) {
                    return code to null
                }
                return code to conn.inputStream.use { it.readBytes() }
            } finally {
                conn.disconnect()
            }
        }
        throw IllegalStateException("重定向次数过多")
    }

    private fun httpGetBytesOnce(
        rawUrl: String,
        connectTimeoutMs: Int,
        readTimeoutMs: Int
    ): ByteArray {
        val (code1, bytes1) = httpGetBytesWithUa(rawUrl, connectTimeoutMs, readTimeoutMs, "okhttp/3.12.11")
        if (bytes1 != null) return bytes1
        if (code1 == 403 || code1 == 404) {
            val (code2, bytes2) = httpGetBytesWithUa(
                rawUrl,
                connectTimeoutMs,
                readTimeoutMs,
                "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36"
            )
            if (bytes2 != null) return bytes2
            throw IllegalStateException("HTTP $code2")
        }
        throw IllegalStateException("HTTP $code1")
    }

    private suspend fun httpGetText(
        rawUrl: String,
        connectTimeoutMs: Int = 8_000,
        readTimeoutMs: Int = 12_000,
        allowSchemeFallback: Boolean = true
    ): String {
        val bytes = httpGetBytes(rawUrl, connectTimeoutMs, readTimeoutMs, allowSchemeFallback)
        val utf8 = bytes.toString(Charsets.UTF_8)
        val text = if (utf8.count { it == '\uFFFD' } > (utf8.length / 40).coerceAtLeast(2)) {
            runCatching { String(bytes, java.nio.charset.Charset.forName("GB18030")) }.getOrDefault(utf8)
        } else {
            utf8
        }
        return text.trimStart('\uFEFF')
    }

    /**
     * 解码 TVBox 配置文件：
     * 1. 纯 JSON（支持 // 与 /* */ 注释）
     * 2. ** + Base64（含图片隐写尾部追加 **Base64）
     * 3. 2423...2324 Hex AES-128-CBC
     */
    private fun decodeTvBoxConfig(bytes: ByteArray): String {
        val rawStr = bytes.toString(Charsets.UTF_8).trimStart('\uFEFF').trim()
        // 1. 直接就是 JSON
        val cleaned = stripJsonComments(rawStr).trim()
        if (cleaned.startsWith("{") && runCatching { JSONObject(cleaned) }.isSuccess) {
            return cleaned
        }

        // 2. 包含 **Base64（可能在开头或图片字节末尾）
        val markerIdx = rawStr.indexOf("**")
        if (markerIdx >= 0) {
            val b64 = rawStr.substring(markerIdx + 2).trim()
            val decoded = runCatching {
                String(Base64.decode(b64, Base64.DEFAULT), Charsets.UTF_8)
            }.getOrNull()
            if (!decoded.isNullOrBlank()) {
                val inner = stripJsonComments(decoded).trim()
                if (inner.startsWith("{")) return inner
            }
        }

        // 3. 2423...2324 TVBox AES-CBC Hex 加密 (支持 26/32 位等不同长度 IV 后缀)
        val cleanHexStr = rawStr.replace(Regex("\\s+"), "")
        if (cleanHexStr.startsWith("2423", ignoreCase = true)) {
            val endKeyIdx = cleanHexStr.indexOf("2324", startIndex = 4, ignoreCase = true)
            if (endKeyIdx > 4 && cleanHexStr.length > endKeyIdx + 36) {
                val keyHex = cleanHexStr.substring(4, endKeyIdx)
                val bodyHex = cleanHexStr.substring(endKeyIdx + 4)
                val mod32 = bodyHex.length % 32
                val ivHexLens = listOf(if (mod32 == 0) 32 else mod32, 32, 26).filter { it in 2 until bodyHex.length }.distinct()
                val rawKeyStr = runCatching { String(hexToBytes(keyHex), Charsets.UTF_8) }.getOrNull().orEmpty()
                for (ivHexLen in ivHexLens) {
                    val ivHex = bodyHex.takeLast(ivHexLen)
                    val cipherHex = bodyHex.dropLast(ivHexLen)
                    if (cipherHex.length % 32 != 0) continue
                    val rawIvStr = runCatching { String(hexToBytes(ivHex), Charsets.UTF_8) }.getOrNull().orEmpty()
                    for (padChar in listOf('0', '\u0000')) {
                        val decrypted = runCatching {
                            val keyBytes = rawKeyStr.padEnd(16, padChar).take(16).toByteArray(Charsets.UTF_8)
                            val ivBytes = rawIvStr.padEnd(16, padChar).take(16).toByteArray(Charsets.UTF_8)
                            val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
                            cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(keyBytes, "AES"), IvParameterSpec(ivBytes))
                            String(cipher.doFinal(hexToBytes(cipherHex)), Charsets.UTF_8)
                        }.getOrNull()
                        if (!decrypted.isNullOrBlank()) {
                            val inner = stripJsonComments(decrypted).trimStart('\uFEFF').trim()
                            if (inner.startsWith("{")) return inner
                        }
                    }
                }
            }
        }

        // 4. 尝试整体 Base64
        val wholeB64 = runCatching {
            String(Base64.decode(rawStr, Base64.DEFAULT), Charsets.UTF_8)
        }.getOrNull()
        if (!wholeB64.isNullOrBlank()) {
            val inner = stripJsonComments(wholeB64).trim()
            if (inner.startsWith("{")) return inner
        }

        return cleaned
    }

    private fun hexToBytes(hex: String): ByteArray {
        val clean = hex.trim()
        val len = clean.length / 2
        val out = ByteArray(len)
        for (i in 0 until len) {
            out[i] = clean.substring(i * 2, i * 2 + 2).toInt(16).toByte()
        }
        return out
    }

    private fun stripJsonComments(input: String): String {
        val sb = StringBuilder(input.length)
        var i = 0
        var inString = false
        var escape = false
        while (i < input.length) {
            val c = input[i]
            if (inString) {
                if (escape) {
                    sb.append(c)
                    escape = false
                } else if (c == '\\') {
                    sb.append(c)
                    escape = true
                } else if (c == '"') {
                    sb.append(c)
                    inString = false
                } else if (c == '\n') {
                    sb.append("\\n")
                } else if (c == '\r') {
                    sb.append("\\r")
                } else if (c == '\t') {
                    sb.append("\\t")
                } else if (c.code < 0x20) {
                    // 跳过未转义的控制字符
                } else {
                    sb.append(c)
                }
                i++
                continue
            }
            if (c == '"') {
                inString = true
                sb.append(c)
                i++
                continue
            }
            if (c == '/' && i + 1 < input.length) {
                val next = input[i + 1]
                if (next == '/') {
                    i += 2
                    while (i < input.length && input[i] != '\n') i++
                    continue
                }
                if (next == '*') {
                    i += 2
                    while (i + 1 < input.length && !(input[i] == '*' && input[i + 1] == '/')) i++
                    i += 2
                    continue
                }
            }
            if (c == ',') {
                var j = i + 1
                while (j < input.length && (input[j] == ' ' || input[j] == '\t' || input[j] == '\n' || input[j] == '\r')) {
                    j++
                }
                if (j < input.length && (input[j] == '}' || input[j] == ']')) {
                    i++
                    continue
                }
            }
            sb.append(c)
            i++
        }
        return sb.toString()
    }

    private fun parseTvBoxJson(jsonText: String): TvBoxParsedConfig {
        var sanitized = stripJsonComments(jsonText).trim()
        if (!sanitized.startsWith("{")) {
            val firstBrace = sanitized.indexOf('{')
            val lastBrace = sanitized.lastIndexOf('}')
            if (firstBrace >= 0 && lastBrace > firstBrace) {
                sanitized = sanitized.substring(firstBrace, lastBrace + 1)
            }
        }
        val obj = JSONObject(sanitized)
        val repos = mutableListOf<TvBoxRepoEntry>()
        val urlsArr = obj.optJSONArray("urls") ?: obj.optJSONArray("storeHouse")
        if (urlsArr != null) {
            for (i in 0 until urlsArr.length()) {
                val uo = urlsArr.optJSONObject(i) ?: continue
                val u = uo.optString("url").ifBlank { uo.optString("sourceUrl") }.trim()
                val n = uo.optString("name").ifBlank { uo.optString("sourceName") }.trim().ifBlank { "线路 ${i + 1}" }
                if (u.isNotBlank()) repos.add(TvBoxRepoEntry(name = n, url = u))
            }
        }

        val sites = mutableListOf<TvBoxSite>()
        val sitesArr = obj.optJSONArray("sites")
        if (sitesArr != null) {
            for (i in 0 until sitesArr.length()) {
                val so = sitesArr.optJSONObject(i) ?: continue
                val key = so.optString("key").trim()
                val name = so.optString("name").trim().ifBlank { key }
                val type = so.optInt("type", 0)
                val api = so.optString("api").trim()
                if (key.isBlank() && api.isBlank()) continue
                val cats = mutableListOf<String>()
                so.optJSONArray("categories")?.let { ca ->
                    for (j in 0 until ca.length()) {
                        ca.optString(j).takeIf { it.isNotBlank() }?.let { cats.add(it) }
                    }
                }
                val extStr = when (val extVal = so.opt("ext")) {
                    is String -> extVal
                    is JSONObject -> extVal.toString()
                    else -> ""
                }
                val jar = so.optString("jar").trim()
                val siteKey = key.ifBlank { "site_$i" }
                sites.add(
                    TvBoxSite(
                        key = siteKey,
                        name = name,
                        type = type,
                        api = api,
                        searchable = so.optInt("searchable", 1) != 0,
                        quickSearch = so.optInt("quickSearch", 1) != 0,
                        filterable = so.optInt("filterable", 0) != 0,
                        ext = extStr,
                        playUrl = so.optString("playUrl").trim(),
                        categories = cats,
                        jar = jar
                    )
                )
            }
        }

        val parses = mutableListOf<TvBoxParse>()
        val parsesArr = obj.optJSONArray("parses")
        if (parsesArr != null) {
            for (i in 0 until parsesArr.length()) {
                val po = parsesArr.optJSONObject(i) ?: continue
                val name = po.optString("name").trim().ifBlank { "解析 ${i + 1}" }
                val type = po.optInt("type", 0)
                val url = po.optString("url").trim()
                if (url.isNotBlank()) parses.add(TvBoxParse(name = name, type = type, url = url))
            }
        }

        val lives = mutableListOf<TvBoxLive>()
        val livesArr = obj.optJSONArray("lives")
        if (livesArr != null) {
            for (i in 0 until livesArr.length()) {
                val lo = livesArr.optJSONObject(i) ?: continue
                val name = lo.optString("name").trim().ifBlank { "直播 ${i + 1}" }
                val url = lo.optString("url").trim()
                if (url.isNotBlank()) lives.add(TvBoxLive(name = name, url = url))
            }
        }

        val spider = obj.optString("spider").trim()
        val finalSites = if (spider.isNotBlank()) {
            sites.map { s ->
                val effectiveJar = s.jar.ifBlank { spider }
                if (effectiveJar.isNotBlank()) siteSpiderJarMap[s.key] = effectiveJar
                if (s.jar.isBlank() && effectiveJar.isNotBlank()) s.copy(jar = effectiveJar) else s
            }
        } else sites
        return TvBoxParsedConfig(
            repos = repos,
            sites = finalSites,
            parses = parses,
            lives = lives,
            wallpaper = obj.optString("wallpaper").trim(),
            spider = spider
        )
    }

    // ==================== 站点点播数据拉取 ====================

    suspend fun fetchHomeAndCategories(
        site: TvBoxSite,
        fastTimeout: Boolean = false
    ): Pair<List<VodCategory>, List<VodItem>> {
        if (!site.isHttpDirectSupported) {
            if (site.isAnySupported && (site.isXbpqOrXyq || site.isPythonSpider || site.isJsSpider || getEnableJarSpider())) {
                val jarUrl = if (getEnableJarSpider()) site.jar.ifBlank { siteSpiderJarMap[site.key].orEmpty() } else ""
                val res = spiderManager.homeContent(site, jarUrl)
                if (res != null) return res
            }
            throw IllegalStateException("站点「${site.name}」插件加载失败或暂不支持当前规则 (type=${site.type})")
        }
        val cMs = if (fastTimeout) 3_000 else 8_000
        val rMs = if (fastTimeout) 4_000 else 12_000
        val base = site.effectiveApi.trim()
        val listUrl = appendQuery(base, "ac=list")
        val detailUrl = appendQuery(base, "ac=detail&pg=1")

        val listRaw = runCatching { httpGetText(listUrl, cMs, rMs) }.getOrNull().orEmpty()
        val categories = parseCategories(listRaw)
        val listItems = parseVodList(listRaw, site)

        val detailRaw = runCatching { httpGetText(detailUrl, cMs, rMs) }.getOrNull().orEmpty()
        val items = parseVodList(detailRaw, site).ifEmpty { listItems }
        return categories to items
    }

    suspend fun fetchCategoryPage(site: TvBoxSite, typeId: String, page: Int): List<VodItem> {
        if (!site.isHttpDirectSupported) {
            if (site.isAnySupported && (site.isXbpqOrXyq || site.isPythonSpider || site.isJsSpider || getEnableJarSpider())) {
                val jarUrl = if (getEnableJarSpider()) site.jar.ifBlank { siteSpiderJarMap[site.key].orEmpty() } else ""
                return spiderManager.categoryContent(site, jarUrl, typeId, page).orEmpty()
            }
            return emptyList()
        }
        val q = if (typeId.isBlank()) "ac=detail&pg=$page" else "ac=detail&t=${URLEncoder.encode(typeId, "UTF-8")}&pg=$page"
        val raw = runCatching { httpGetText(appendQuery(site.effectiveApi, q)) }.getOrNull().orEmpty()
        val items = parseVodList(raw, site)
        if (items.isNotEmpty()) return items
        val fallbackQ = if (typeId.isBlank()) "ac=videolist&pg=$page" else "ac=videolist&t=${URLEncoder.encode(typeId, "UTF-8")}&pg=$page"
        val fallbackRaw = runCatching { httpGetText(appendQuery(site.effectiveApi, fallbackQ)) }.getOrNull().orEmpty()
        return parseVodList(fallbackRaw, site)
    }


    fun getSearchThreads(): Int =
        prefs.getInt("tvbox_search_threads", 16).coerceIn(1, 64)

    fun setSearchThreads(threads: Int) {
        prefs.edit().putInt("tvbox_search_threads", threads.coerceIn(1, 64)).apply()
    }

    fun getDownloadThreads(): Int =
        prefs.getInt("tvbox_download_threads", 8).coerceIn(1, 16)

    fun setDownloadThreads(threads: Int) {
        prefs.edit().putInt("tvbox_download_threads", threads.coerceIn(1, 16)).apply()
    }

    fun getShowDownloadedInGallery(): Boolean =
        prefs.getBoolean("tvbox_show_in_gallery", false)

    fun setShowDownloadedInGallery(show: Boolean) {
        prefs.edit().putBoolean("tvbox_show_in_gallery", show).apply()
    }

    fun getEnableJarSpider(): Boolean =
        prefs.getBoolean("tvbox_enable_jar_spider", true)

    fun setEnableJarSpider(enabled: Boolean) {
        prefs.edit().putBoolean("tvbox_enable_jar_spider", enabled).apply()
    }

    private fun normalizeSearchText(text: String): String {
        return text.lowercase(Locale.ROOT)
            .replace(Regex("[\\s\\p{P}\\p{S}]"), "")
    }

    private fun scoreSearchRelevance(item: VodItem, normKw: String): Int {
        if (normKw.isEmpty()) return 1
        val normTitle = normalizeSearchText(item.vodName)
        if (normTitle.isNotEmpty()) {
            if (normTitle == normKw) return 1000
            if (normTitle.startsWith(normKw)) return 850 - (normTitle.length - normKw.length).coerceAtMost(100)
            if (normTitle.contains(normKw)) return 700 - (normTitle.length - normKw.length).coerceAtMost(150)
            if (normKw.length >= 2 && normKw.contains(normTitle) && normTitle.length >= 2) return 450
            val kwChars = normKw.toSet()
            val matchCount = kwChars.count { it in normTitle }
            val ratio = matchCount.toFloat() / kwChars.size.toFloat()
            if (normKw.length >= 2 && ratio >= 0.50f) {
                return (ratio * 320f).toInt()
            }
        }
        val normExtra = normalizeSearchText("${item.vodActor} ${item.vodDirector} ${item.vodRemarks}")
        if (normExtra.contains(normKw)) return 320
        val normContent = normalizeSearchText(item.vodContent)
        if (normContent.contains(normKw)) return 200
        return 0
    }

    private fun rankSearchResults(rawItems: List<VodItem>, normKw: String): List<VodItem> {
        val seenIds = HashSet<String>(rawItems.size)
        val deduped = ArrayList<VodItem>(rawItems.size)
        for (item in rawItems) {
            val uid = "${item.siteKey}_${item.vodId}_${item.vodName}"
            if (seenIds.add(uid)) deduped.add(item)
        }
        val bestPicByTitle = HashMap<String, String>()
        for (item in deduped) {
            val k = normalizeSearchText(item.vodName)
            val p = item.vodPic.trim()
            if (k.isNotEmpty() && p.isNotEmpty() && !bestPicByTitle.containsKey(k)) {
                bestPicByTitle[k] = p
            }
        }
        val items = deduped.map { item ->
            if (item.vodPic.trim().isEmpty()) {
                val shared = bestPicByTitle[normalizeSearchText(item.vodName)]
                if (!shared.isNullOrEmpty()) item.copy(vodPic = shared) else item
            } else item
        }
        if (normKw.isEmpty()) return items
        return items.mapNotNull { item ->
            val score = scoreSearchRelevance(item, normKw)
            if (score > 0) item to score else null
        }.sortedWith(
            compareByDescending<Pair<VodItem, Int>> { it.second }
                .thenByDescending { if (it.first.speedKbps > 0.0) it.first.speedKbps else -1.0 }
                .thenBy { if (it.first.latencyMs > 0) it.first.latencyMs else Int.MAX_VALUE }
        ).map { it.first }
    }

    suspend fun searchSitesConcurrently(
        sites: List<TvBoxSite>,
        keyword: String,
        threads: Int = getSearchThreads(),
        onPartialResults: (suspend (List<VodItem>) -> Unit)? = null
    ): List<VodItem> = withContext(Dispatchers.IO) {
        val allowJar = getEnableJarSpider()
        val builtinKeys = BUILTIN_DIRECT_CMS_SITES.map { it.key }.toSet()
        val rawHttp = sites.filter { it.isHttpDirectSupported && it.searchable }
        val httpTargets = (rawHttp.filter { it.key in builtinKeys } + rawHttp.filterNot { it.key in builtinKeys }).take(1500)
        val ruleTargets = sites.filter { !it.isHttpDirectSupported && (it.isXbpqOrXyq || it.isPythonSpider || it.isJsSpider) && it.searchable }
        val cloudHints = listOf("玩偶", "4盘", "四盘", "橙", "木偶", "至臻", "二小", "多多", "闪电", "欧哥", "夸克", "阿里", "优汐", "云盘", "wogg", "mogg", "pan", "quark", "ali", "uc")
        val jarTargets = if (allowJar) {
            sites.filter { !it.isHttpDirectSupported && !it.isXbpqOrXyq && !it.isPythonSpider && !it.isJsSpider && it.isSpiderPlugin && it.searchable }
                .sortedByDescending { st ->
                    val hay = "${st.name} ${st.api}".lowercase(Locale.ROOT)
                    if (cloudHints.any { hay.contains(it) }) 1 else 0
                }
                .take(80)
        } else emptyList()
        val spiderTargets = (ruleTargets + jarTargets).take(400)
        val totalTargets = httpTargets.size + spiderTargets.size
        val effectiveHttpThreads = threads.coerceIn(24, 36)
        appendSearchLog("searchStart: kw=\"$keyword\", totalSites=${sites.size}, http=${httpTargets.size}, spider=${spiderTargets.size}, threads=$effectiveHttpThreads")
        if (totalTargets == 0) return@withContext emptyList()
        val normKw = normalizeSearchText(keyword)
        val httpSem = Semaphore(effectiveHttpThreads)
        val spiderSem = Semaphore(10)
        val channel = Channel<List<VodItem>>(Channel.UNLIMITED)
        val errHandler = kotlinx.coroutines.CoroutineExceptionHandler { _, _ -> }
        val bgScope = kotlinx.coroutines.CoroutineScope(searchDispatcher + kotlinx.coroutines.SupervisorJob() + errHandler)

        val httpJobs = httpTargets.map { site ->
            bgScope.launch {
                val part = runCatching {
                    httpSem.withPermit {
                        withTimeoutOrNull(4_500L) {
                            searchSite(site, keyword)
                        }.orEmpty()
                    }
                }.getOrDefault(emptyList())
                channel.trySend(part)
            }
        }
        val spiderJobs = spiderTargets.map { site ->
            bgScope.launch {
                val part = runCatching {
                    spiderSem.withPermit {
                        withTimeoutOrNull(8_000L) {
                            searchSite(site, keyword)
                        }.orEmpty()
                    }
                }.getOrDefault(emptyList())
                channel.trySend(part)
            }
        }

        val collected = mutableListOf<VodItem>()
        var lastEmitAt = 0L
        var receivedCount = 0
        withTimeoutOrNull(75_000L) {
            while (receivedCount < totalTargets) {
                val part = channel.receive()
                receivedCount++
                if (part.isNotEmpty()) {
                    collected.addAll(part)
                    val now = System.currentTimeMillis()
                    if (onPartialResults != null && (lastEmitAt == 0L || now - lastEmitAt >= 180L)) {
                        lastEmitAt = now
                        onPartialResults.invoke(rankSearchResults(collected, normKw))
                    }
                }
            }
        }
        httpJobs.forEach { it.cancel() }
        spiderJobs.forEach { it.cancel() }
        channel.close()

        val finalRanked = rankSearchResults(collected, normKw)
        appendSearchLog("searchDone: received=$receivedCount/$totalTargets, raw=${collected.size}, ranked=${finalRanked.size}")
        onPartialResults?.invoke(finalRanked)
        finalRanked
    }

    suspend fun searchSite(site: TvBoxSite, keyword: String, page: Int = 1): List<VodItem> {
        if (!site.isAnySupported || !site.searchable) return emptyList()
        val startMs = System.currentTimeMillis()
        if (!site.isHttpDirectSupported) {
            if (!site.isXbpqOrXyq && !site.isPythonSpider && !site.isJsSpider && !getEnableJarSpider()) return emptyList()
            val jarUrl = if (getEnableJarSpider()) site.jar.ifBlank { siteSpiderJarMap[site.key].orEmpty() } else ""
            val res = runCatching { spiderManager.searchContent(site, jarUrl, keyword.trim()) }
            val ms = (System.currentTimeMillis() - startMs).toInt().coerceAtLeast(1)
            val items = res.getOrDefault(emptyList())
            if (items.isNotEmpty()) {
                appendSearchLog("[OK-JAR] ${site.name} -> ${items.size}条 (${ms}ms)")
            }
            return items.map { it.copy(latencyMs = ms) }
        }
        val wd = URLEncoder.encode(keyword.trim(), "UTF-8")
        if (site.isAppYsV2) {
            val base = if (site.effectiveApi.endsWith("/")) site.effectiveApi else "${site.effectiveApi}/"
            val res = runCatching {
                httpGetText("${base}search?text=$wd&pg=$page", 3_000, 3_500, allowSchemeFallback = true)
            }
            val ms = (System.currentTimeMillis() - startMs).toInt().coerceAtLeast(1)
            if (res.isFailure) {
                appendSearchLog("[ERR] ${site.name} (AppYsV2): ${res.exceptionOrNull()?.javaClass?.simpleName}: ${res.exceptionOrNull()?.message}")
                return emptyList()
            }
            val parsed = parseVodList(res.getOrNull().orEmpty(), site).map { it.copy(latencyMs = ms) }
            appendSearchLog("[${if (parsed.isEmpty()) "0" else "OK"}] ${site.name} (AppYsV2) -> ${parsed.size}条 (${ms}ms)")
            return parsed
        }
        // 先请求轻量的 ac=list（体积小、速度快且兼容性最高），存活但无结果时再回退 ac=videolist
        val firstUrl = appendQuery(site.effectiveApi, "ac=list&wd=$wd&pg=$page")
        val firstRes = runCatching {
            httpGetText(firstUrl, 3_000, 3_500, allowSchemeFallback = true)
        }
        if (firstRes.isFailure) {
            val err = firstRes.exceptionOrNull()
            appendSearchLog("[ERR] ${site.name}: ${err?.javaClass?.simpleName}: ${err?.message} (${site.effectiveApi})")
            return emptyList()
        }
        val raw = firstRes.getOrNull().orEmpty()
        val items = parseVodList(raw, site)
        if (items.isNotEmpty()) {
            val ms = (System.currentTimeMillis() - startMs).toInt().coerceAtLeast(1)
            appendSearchLog("[OK] ${site.name} -> ${items.size}条 (${ms}ms)")
            return items.map { it.copy(latencyMs = ms) }
        }
        val vlRes = runCatching {
            httpGetText(appendQuery(site.effectiveApi, "ac=videolist&wd=$wd&pg=$page"), 3_000, 3_500, allowSchemeFallback = true)
        }
        val vlRaw = vlRes.getOrNull().orEmpty()
        val vlItems = parseVodList(vlRaw, site)
        val ms = (System.currentTimeMillis() - startMs).toInt().coerceAtLeast(1)
        if (vlItems.isNotEmpty()) {
            appendSearchLog("[OK-VL] ${site.name} -> ${vlItems.size}条 (${ms}ms)")
        } else {
            val preview = raw.replace("\n", " ").take(80)
            appendSearchLog("[EMPTY] ${site.name} (${ms}ms) listLen=${raw.length} vlLen=${vlRaw.length} preview=$preview")
        }
        return vlItems.map { it.copy(latencyMs = ms) }
    }


    private fun extractResolutionHint(text: String): String {
        val u = text.uppercase(Locale.ROOT)
        return when {
            u.contains("4K") || u.contains("2160P") -> "4K"
            u.contains("1080P") || u.contains("1080I") -> "1080P"
            u.contains("720P") -> "720P"
            u.contains("480P") -> "480P"
            else -> ""
        }
    }

    private fun resolutionFromDimensions(w: Int, h: Int): String {
        return when {
            h >= 2000 || w >= 3800 -> "4K"
            h >= 1000 || w >= 1900 -> "1080P"
            h >= 700 || w >= 1200 -> "720P"
            h >= 460 -> "480P"
            else -> ""
        }
    }

    private fun resolveRelativeUrl(baseUrl: String, rel: String): String {
        val clean = rel.trim()
        if (clean.startsWith("http://") || clean.startsWith("https://")) return clean
        return runCatching { URI(baseUrl).resolve(clean).toString() }.getOrDefault(clean)
    }

    private suspend fun probeStreamSpeedAndResolution(streamUrl: String): Pair<Double, String> {
        var targetUrl = streamUrl.trim()
        if (!targetUrl.startsWith("http://") && !targetUrl.startsWith("https://")) return -1.0 to ""
        var resLabel = extractResolutionHint(targetUrl)

        if (targetUrl.lowercase(Locale.ROOT).contains(".m3u8")) {
            val m3u8Text = runCatching { httpGetText(targetUrl, 2_000, 2_500) }.getOrNull().orEmpty()
            if (m3u8Text.isNotEmpty()) {
                val resMatch = Regex("RESOLUTION=(\\d+)x(\\d+)").findAll(m3u8Text).mapNotNull { m ->
                    val w = m.groupValues[1].toIntOrNull() ?: 0
                    val h = m.groupValues[2].toIntOrNull() ?: 0
                    w to h
                }.maxByOrNull { it.second }
                if (resMatch != null) {
                    val detected = resolutionFromDimensions(resMatch.first, resMatch.second)
                    if (detected.isNotEmpty()) resLabel = detected
                }
                var firstSub = m3u8Text.lineSequence()
                    .map { it.trim() }
                    .firstOrNull { it.isNotEmpty() && !it.startsWith("#") }
                if (!firstSub.isNullOrEmpty()) {
                    var resolved = resolveRelativeUrl(targetUrl, firstSub)
                    if (resolved.lowercase(Locale.ROOT).contains(".m3u8")) {
                        val subText = runCatching { httpGetText(resolved, 2_000, 2_500) }.getOrNull().orEmpty()
                        val seg = subText.lineSequence().map { it.trim() }.firstOrNull { it.isNotEmpty() && !it.startsWith("#") }
                        if (!seg.isNullOrEmpty()) resolved = resolveRelativeUrl(resolved, seg)
                    }
                    targetUrl = resolved
                }
            }
        }

        val speedKbps = runCatching {
            val conn = (URL(targetUrl).openConnection() as HttpURLConnection).apply {
                if (this is javax.net.ssl.HttpsURLConnection) {
                    tvBoxSslSocketFactory?.let { sslSocketFactory = it }
                    hostnameVerifier = tvBoxHostnameVerifier
                }
                connectTimeout = 2_200
                readTimeout = 2_500
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "Mozilla/5.0")
                setRequestProperty("Range", "bytes=0-262143")
            }
            val t0 = System.nanoTime()
            var totalBytes = 0
            conn.inputStream.use { input ->
                val buf = ByteArray(16384)
                while (totalBytes < 262144) {
                    val n = input.read(buf)
                    if (n <= 0) break
                    totalBytes += n
                }
            }
            conn.disconnect()
            val elapsedSec = ((System.nanoTime() - t0) / 1_000_000_000.0).coerceAtLeast(0.05)
            if (totalBytes >= 1024) (totalBytes / 1024.0) / elapsedSec else -1.0
        }.getOrDefault(-1.0)

        return speedKbps to resLabel
    }

    suspend fun probeSearchResultsMetrics(
        items: List<VodItem>,
        sites: List<TvBoxSite>,
        keyword: String,
        onUpdated: suspend (List<VodItem>) -> Unit
    ): List<VodItem> = withContext(Dispatchers.IO) {
        if (items.isEmpty()) return@withContext items
        val siteMap = sites.associateBy { it.key }
        val siteApiMap = sites.associateBy { it.effectiveApi }
        val normKw = normalizeSearchText(keyword)
        val initial = items.map { item ->
            if (item.resolutionLabel.isEmpty()) {
                val hint = extractResolutionHint("${item.vodName} ${item.vodRemarks}")
                if (hint.isNotEmpty()) item.copy(resolutionLabel = hint) else item
            } else item
        }
        onUpdated(initial)

        val nonDouban = initial.filter { it.siteKey != "__douban_hot__" && !it.vodId.startsWith("douban_") }
        val bySite = nonDouban.distinctBy { it.siteKey }
        val extra = nonDouban.filter { item -> bySite.none { it.siteKey == item.siteKey && it.vodId == item.vodId } }
        val candidates = (bySite + extra).distinctBy { "${it.siteKey}_${it.vodId}" }.take(28)
        if (candidates.isEmpty()) return@withContext initial

        val siteSpeedMap = java.util.concurrent.ConcurrentHashMap<String, Double>()
        val itemResMap = java.util.concurrent.ConcurrentHashMap<String, String>()
        val itemEpCountMap = java.util.concurrent.ConcurrentHashMap<String, Int>()
        val sem = Semaphore(10)
        val lastEmitMs = java.util.concurrent.atomic.AtomicLong(0L)
        val emitMutex = kotlinx.coroutines.sync.Mutex()

        fun buildRankedSnapshot(): List<VodItem> {
            val enriched = initial.map { item ->
                val kbps = siteSpeedMap[item.siteKey] ?: item.speedKbps
                val res = itemResMap["${item.siteKey}_${item.vodId}"] ?: item.resolutionLabel
                val epCount = itemEpCountMap["${item.siteKey}_${item.vodId}"] ?: item.episodeCount
                if (kbps != item.speedKbps || res != item.resolutionLabel || epCount != item.episodeCount) {
                    item.copy(speedKbps = kbps, resolutionLabel = res, episodeCount = epCount)
                } else item
            }
            return rankSearchResults(enriched, normKw)
        }

        suspend fun maybeEmitIncremental() {
            val now = System.currentTimeMillis()
            val prev = lastEmitMs.get()
            if (now - prev < 250L) return
            if (!lastEmitMs.compareAndSet(prev, now)) return
            emitMutex.lock()
            try {
                onUpdated(buildRankedSnapshot())
            } finally {
                emitMutex.unlock()
            }
        }

        withTimeoutOrNull(9_500L) {
            coroutineScope {
                candidates.map { item ->
                    async {
                        sem.withPermit {
                            val site = (if (item.siteApi.isNotEmpty()) siteApiMap[item.siteApi] else null) ?: siteMap[item.siteKey] ?: return@withPermit
                            val detail = runCatching { fetchVodDetail(site, item.vodId) }.getOrNull() ?: return@withPermit
                            val epCount = detail.playLines.maxOfOrNull { it.episodes.size } ?: 0
                            if (epCount > 0) {
                                itemEpCountMap["${item.siteKey}_${item.vodId}"] = epCount
                            }
                            val allUrls = detail.playLines.flatMap { it.episodes }.map { it.url.trim() }
                            val streamUrl = allUrls.firstOrNull {
                                val l = it.lowercase(Locale.ROOT)
                                l.contains(".m3u8") || l.contains(".mp4") || l.contains(".flv") || l.contains(".ts")
                            } ?: allUrls.firstOrNull {
                                val l = it.lowercase(Locale.ROOT)
                                (l.startsWith("http://") || l.startsWith("https://")) && !l.contains(".html") && !l.contains(".htm")
                            } ?: run {
                                maybeEmitIncremental()
                                return@withPermit
                            }
                            val (kbps, res) = probeStreamSpeedAndResolution(streamUrl)
                            if (kbps > 0.0) {
                                siteSpeedMap[item.siteKey] = kbps
                            }
                            if (res.isNotEmpty()) {
                                itemResMap["${item.siteKey}_${item.vodId}"] = res
                            }
                            maybeEmitIncremental()
                        }
                    }
                }.awaitAll()
            }
        }

        val ranked = buildRankedSnapshot()
        onUpdated(ranked)
        ranked
    }

    suspend fun resolveSpiderPlayUrl(site: TvBoxSite, flag: String, id: String): String? {
        if (site.isHttpDirectSupported || (!site.isPythonSpider && !site.isJsSpider && !getEnableJarSpider())) return null
        val jarUrl = site.jar.ifBlank { siteSpiderJarMap[site.key].orEmpty() }
        return spiderManager.playerContent(site, jarUrl, flag, id)
    }

    suspend fun fetchVodDetail(site: TvBoxSite, vodId: String): VodDetail {
        if (!site.isHttpDirectSupported) {
            if (site.isAnySupported && (site.isXbpqOrXyq || site.isPythonSpider || site.isJsSpider || getEnableJarSpider())) {
                val jarUrl = if (getEnableJarSpider()) site.jar.ifBlank { siteSpiderJarMap[site.key].orEmpty() } else ""
                val spDetail = spiderManager.detailContent(site, jarUrl, vodId)
                if (spDetail != null) return spDetail
            }
            throw IllegalStateException("该插件站点暂未返回详情")
        }
        if (site.isAppYsV2) {
            val base = if (site.effectiveApi.endsWith("/")) site.effectiveApi else "${site.effectiveApi}/"
            val raw = httpGetText("${base}video_detail?id=${URLEncoder.encode(vodId, "UTF-8")}")
            val dataObj = JSONObject(raw).optJSONObject("data")
            if (dataObj != null) {
                val item = jsonToVodItem(dataObj, site)
                val lines = mutableListOf<VodPlayLine>()
                val urlArr = dataObj.optJSONArray("vod_url_with_player")
                if (urlArr != null) {
                    for (i in 0 until urlArr.length()) {
                        val uo = urlArr.optJSONObject(i) ?: continue
                        val flag = uo.optString("name").ifBlank { uo.optString("code") }.ifBlank { "线路 ${i + 1}" }
                        val eps = parseEpisodeList(uo.optString("url"))
                        if (eps.isNotEmpty()) lines.add(VodPlayLine(flag, eps))
                    }
                }
                if (lines.isEmpty()) {
                    lines.addAll(parsePlayLines(dataObj.optString("vod_play_from"), dataObj.optString("vod_play_url")))
                }
                return VodDetail(item = item, playLines = lines)
            }
        }
        val raw = httpGetText(appendQuery(site.effectiveApi, "ac=detail&ids=${URLEncoder.encode(vodId, "UTF-8")}"))
        val trimmed = raw.trim()
        if (trimmed.startsWith("{")) {
            val obj = JSONObject(trimmed)
            val arr = obj.optJSONArray("list")
            if (arr != null && arr.length() > 0) {
                val vo = arr.getJSONObject(0)
                val item = jsonToVodItem(vo, site)
                val playFrom = vo.optString("vod_play_from")
                val playUrl = vo.optString("vod_play_url")
                return VodDetail(item = item, playLines = parsePlayLines(playFrom, playUrl))
            }
        } else if (trimmed.startsWith("<")) {
            val details = parseXmlVodList(trimmed, site, includePlayLines = true)
            if (details.isNotEmpty()) return details.first()
        }
        throw IllegalStateException("未获取到影片详情")
    }

    /**
     * 豆瓣热门影视推荐（当默认站为 csp_ 插件源时用于展示热门片单，点击可直接跨站聚合搜索播放）
     */
    suspend fun fetchDoubanHot(type: String = "movie"): List<VodItem> = withContext(Dispatchers.IO) {
        val url = "https://movie.douban.com/j/search_subjects?type=$type&tag=%E7%83%AD%E9%97%A8&page_limit=24&page_start=0"
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 10_000
            readTimeout = 12_000
            setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/126.0 Mobile Safari/537.36")
            setRequestProperty("Referer", "https://movie.douban.com/")
        }
        try {
            if (conn.responseCode !in 200..299) return@withContext emptyList()
            val text = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            val arr = JSONObject(text).optJSONArray("subjects") ?: return@withContext emptyList()
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val title = o.optString("title").trim()
                    if (title.isEmpty()) continue
                    val rate = o.optString("rate").trim()
                    add(
                        VodItem(
                            vodId = "douban_${o.optString("id")}",
                            vodName = title,
                            vodPic = o.optString("cover"),
                            vodRemarks = if (rate.isNotBlank()) "豆瓣 $rate" else "热门推荐",
                            siteKey = "__douban_hot__",
                            siteName = "豆瓣热门"
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        } finally {
            conn.disconnect()
        }
    }

    suspend fun searchDoubanSuggest(query: String): List<VodItem> = withContext(Dispatchers.IO) {
        val encoded = URLEncoder.encode(query.trim(), "UTF-8")
        val url = "https://movie.douban.com/j/subject_suggest?q=$encoded"
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 10_000
            readTimeout = 12_000
            setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/126.0 Mobile Safari/537.36")
            setRequestProperty("Referer", "https://movie.douban.com/")
        }
        try {
            if (conn.responseCode !in 200..299) return@withContext emptyList()
            val text = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            val arr = JSONArray(text)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val title = o.optString("title").trim()
                    if (title.isEmpty()) continue
                    val year = o.optString("year").trim()
                    add(
                        VodItem(
                            vodId = "douban_${o.optString("id")}",
                            vodName = title,
                            vodPic = o.optString("img"),
                            vodRemarks = if (year.isNotBlank()) year else "豆瓣",
                            vodYear = year,
                            vodActor = o.optString("sub_title").trim(),
                            siteKey = "__douban_hot__",
                            siteName = "豆瓣搜索"
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        } finally {
            conn.disconnect()
        }
    }

    private fun appendQuery(baseUrl: String, query: String): String {
        val sep = if (baseUrl.contains("?")) "&" else "?"
        return "$baseUrl$sep$query"
    }

    private fun parseCategories(raw: String): List<VodCategory> {
        val t = raw.trim()
        if (t.isEmpty()) return emptyList()
        if (t.startsWith("{")) {
            return runCatching {
                val arr = JSONObject(t).optJSONArray("class") ?: return emptyList()
                buildList {
                    for (i in 0 until arr.length()) {
                        val o = arr.optJSONObject(i) ?: continue
                        val id = o.opt("type_id")?.toString().orEmpty()
                        val name = o.optString("type_name").trim()
                        if (id.isNotBlank() && name.isNotBlank()) {
                            add(VodCategory(typeId = id, typeName = name))
                        }
                    }
                }
            }.getOrDefault(emptyList())
        }
        if (t.startsWith("<")) {
            return runCatching {
                val factory = XmlPullParserFactory.newInstance()
                val parser = factory.newPullParser()
                parser.setInput(StringReader(t))
                val out = mutableListOf<VodCategory>()
                var event = parser.eventType
                while (event != XmlPullParser.END_DOCUMENT) {
                    if (event == XmlPullParser.START_TAG && parser.name == "ty") {
                        val id = parser.getAttributeValue(null, "id").orEmpty()
                        val name = parser.nextText().trim()
                        if (id.isNotBlank() && name.isNotBlank()) {
                            out.add(VodCategory(typeId = id, typeName = name))
                        }
                    }
                    event = parser.next()
                }
                out
            }.getOrDefault(emptyList())
        }
        return emptyList()
    }

    private fun parseVodList(raw: String, site: TvBoxSite): List<VodItem> {
        var t = raw.trim().trimStart('\uFEFF')
        if (t.isEmpty()) return emptyList()
        val braceIdx = t.indexOf('{')
        if (braceIdx in 1..64 && (t.indexOf('<') !in 0 until braceIdx)) {
            t = t.substring(braceIdx)
        }
        if (t.startsWith("{")) {
            return runCatching {
                val root = JSONObject(t)
                val arr = root.optJSONArray("list")
                    ?: root.optJSONObject("data")?.optJSONArray("list")
                    ?: return emptyList()
                buildList {
                    for (i in 0 until arr.length()) {
                        val o = arr.optJSONObject(i) ?: continue
                        add(jsonToVodItem(o, site))
                    }
                }
            }.getOrDefault(emptyList())
        }
        if (t.startsWith("<")) {
            return runCatching {
                parseXmlVodList(t, site, includePlayLines = false).map { it.item }
            }.getOrDefault(emptyList())
        }
        return emptyList()
    }

    private fun jsonToVodItem(o: JSONObject, site: TvBoxSite): VodItem {
        return VodItem(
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
    }

    private fun parseXmlVodList(xml: String, site: TvBoxSite, includePlayLines: Boolean): List<VodDetail> {
        val factory = XmlPullParserFactory.newInstance()
        val parser = factory.newPullParser()
        parser.setInput(StringReader(xml))
        val out = mutableListOf<VodDetail>()
        var id = ""
        var name = ""
        var pic = ""
        var remarks = ""
        var year = ""
        var area = ""
        var actor = ""
        var director = ""
        var des = ""
        var type = ""
        var inVideo = false
        val playFlags = mutableListOf<String>()
        val playUrls = mutableListOf<String>()

        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    when (parser.name) {
                        "video" -> {
                            inVideo = true
                            id = ""; name = ""; pic = ""; remarks = ""; year = ""
                            area = ""; actor = ""; director = ""; des = ""; type = ""
                            playFlags.clear(); playUrls.clear()
                        }
                        "id" -> if (inVideo) id = parser.nextText().trim()
                        "name" -> if (inVideo) name = parser.nextText().trim()
                        "pic" -> if (inVideo) pic = parser.nextText().trim()
                        "note" -> if (inVideo) remarks = parser.nextText().trim()
                        "year" -> if (inVideo) year = parser.nextText().trim()
                        "area" -> if (inVideo) area = parser.nextText().trim()
                        "actor" -> if (inVideo) actor = parser.nextText().trim()
                        "director" -> if (inVideo) director = parser.nextText().trim()
                        "des" -> if (inVideo) des = parser.nextText().replace(Regex("<[^>]+>"), "").trim()
                        "type" -> if (inVideo) type = parser.nextText().trim()
                        "dd" -> if (inVideo && includePlayLines) {
                            val flag = parser.getAttributeValue(null, "flag").orEmpty().ifBlank { "线路${playFlags.size + 1}" }
                            val body = parser.nextText().trim()
                            playFlags.add(flag)
                            playUrls.add(body)
                        }
                    }
                }
                XmlPullParser.END_TAG -> {
                    if (parser.name == "video" && inVideo) {
                        inVideo = false
                        val item = VodItem(
                            vodId = id,
                            vodName = name,
                            vodPic = pic,
                            vodRemarks = remarks,
                            vodYear = year,
                            vodArea = area,
                            vodActor = actor,
                            vodDirector = director,
                            vodContent = des,
                            typeName = type,
                            siteKey = site.key,
                            siteName = site.name,
                            siteApi = site.effectiveApi
                        )
                        val lines = if (includePlayLines) {
                            playFlags.indices.mapNotNull { idx ->
                                val eps = parseEpisodeList(playUrls[idx])
                                if (eps.isEmpty()) null else VodPlayLine(flag = playFlags[idx], episodes = eps)
                            }
                        } else emptyList()
                        out.add(VodDetail(item = item, playLines = lines))
                    }
                }
            }
            event = parser.next()
        }
        return out
    }

    private fun parsePlayLines(playFrom: String, playUrl: String): List<VodPlayLine> {
        if (playUrl.isBlank()) return emptyList()
        val flags = playFrom.split("$$$")
        val urlGroups = playUrl.split("$$$")
        return urlGroups.indices.mapNotNull { idx ->
            val flag = flags.getOrNull(idx)?.trim().orEmpty().ifBlank { "线路 ${idx + 1}" }
            val eps = parseEpisodeList(urlGroups[idx])
            if (eps.isEmpty()) null else VodPlayLine(flag = flag, episodes = eps)
        }
    }

    private fun extractEpisodeSortKey(name: String): Int {
        val trimmed = name.trim()
        val m1 = Regex("(?:第\\s*0*(\\d+)\\s*[集话期部]|^0*(\\d+)(?:\\s*[集话期])?$|ep\\s*0*(\\d+))", RegexOption.IGNORE_CASE).find(trimmed)
        if (m1 != null) {
            val numStr = m1.groupValues.drop(1).firstOrNull { it.isNotEmpty() }
            numStr?.toIntOrNull()?.let { return it }
        }
        val cleaned = trimmed.replace(Regex("\\b(4k|2k|1080p|720p|480p|2160p)\\b", RegexOption.IGNORE_CASE), "")
        val m2 = Regex("(\\d+)").find(cleaned)
        return m2?.groupValues?.getOrNull(1)?.toIntOrNull() ?: Int.MAX_VALUE
    }

    private fun parseEpisodeList(rawGroup: String): List<VodEpisode> {
        val list = rawGroup.split('#').mapNotNull { entry ->
            val trimmed = entry.trim()
            if (trimmed.isEmpty()) return@mapNotNull null
            val parts = trimmed.split('$', limit = 2)
            if (parts.size == 2) {
                VodEpisode(name = parts[0].trim().ifBlank { "正片" }, url = parts[1].trim())
            } else {
                VodEpisode(name = "正片", url = trimmed)
            }
        }.filter { it.url.isNotBlank() }
        if (list.size <= 1) return list
        return list.withIndex()
            .sortedWith(compareBy<IndexedValue<VodEpisode>>({ extractEpisodeSortKey(it.value.name) }, { it.index }))
            .map { it.value }
    }

    // ==================== 观看历史 ====================

    private fun normalizeVodTitleForProgress(raw: String): String {
        return raw.trim()
            .replace(Regex("\\s*[（(\\[【][^）)\\]】]{1,20}[）)\\]】]\\s*$"), "")
            .replace(Regex("\\s+"), "")
            .lowercase()
    }

    fun saveEpisodeProgress(vodName: String, episodeName: String, episodeIndex: Int, positionMs: Long) {
        val normTitle = normalizeVodTitleForProgress(vodName)
        if (normTitle.isBlank() || positionMs < 3000L) return
        val cleanEp = episodeName.trim().lowercase()
        runCatching {
            val raw = prefs.getString("tvbox_episode_progress_map", null)
            val obj = if (!raw.isNullOrBlank()) JSONObject(raw) else JSONObject()
            obj.put("$normTitle::idx::$episodeIndex", positionMs)
            if (cleanEp.isNotBlank()) {
                obj.put("$normTitle::name::$cleanEp", positionMs)
            }
            while (obj.length() > 400) {
                val firstKey = obj.keys().next()
                obj.remove(firstKey)
            }
            prefs.edit().putString("tvbox_episode_progress_map", obj.toString()).apply()
        }
    }

    fun findSavedEpisodePosition(vodName: String, episodeName: String, episodeIndex: Int): Long {
        val normTitle = normalizeVodTitleForProgress(vodName)
        if (normTitle.isBlank()) return 0L
        val cleanEp = episodeName.trim().lowercase()
        val fromMap = runCatching {
            val raw = prefs.getString("tvbox_episode_progress_map", null) ?: return@runCatching 0L
            val obj = JSONObject(raw)
            val byName = if (cleanEp.isNotBlank()) obj.optLong("$normTitle::name::$cleanEp", 0L) else 0L
            if (byName > 3000L) byName else obj.optLong("$normTitle::idx::$episodeIndex", 0L)
        }.getOrDefault(0L)
        if (fromMap > 3000L) return fromMap
        return getWatchHistory()
            .firstOrNull { h ->
                normalizeVodTitleForProgress(h.vodName) == normTitle &&
                    (h.episodeIndex == episodeIndex || (cleanEp.isNotBlank() && h.episodeName.trim().lowercase() == cleanEp)) &&
                    h.positionMs > 3000L
            }
            ?.positionMs ?: 0L
    }

    fun getWatchHistory(): List<TvBoxWatchHistory> {
        val raw = prefs.getString(KEY_HISTORY, null).orEmpty()
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    add(
                        TvBoxWatchHistory(
                            siteKey = o.optString("siteKey"),
                            siteName = o.optString("siteName"),
                            vodId = o.optString("vodId"),
                            vodName = o.optString("vodName"),
                            vodPic = o.optString("vodPic"),
                            episodeName = o.optString("episodeName"),
                            lineIndex = o.optInt("lineIndex", 0),
                            episodeIndex = o.optInt("episodeIndex", 0),
                            positionMs = o.optLong("positionMs", 0L),
                            updatedAtMs = o.optLong("updatedAtMs", 0L)
                        )
                    )
                }
            }.sortedByDescending { it.updatedAtMs }
        }.getOrDefault(emptyList())
    }

    fun saveWatchHistory(record: TvBoxWatchHistory) {
        val existing = getWatchHistory().filterNot { it.siteKey == record.siteKey && it.vodId == record.vodId }
        val updated = (listOf(record) + existing).take(60)
        val arr = JSONArray()
        updated.forEach { r ->
            arr.put(JSONObject().apply {
                put("siteKey", r.siteKey)
                put("siteName", r.siteName)
                put("vodId", r.vodId)
                put("vodName", r.vodName)
                put("vodPic", r.vodPic)
                put("episodeName", r.episodeName)
                put("lineIndex", r.lineIndex)
                put("episodeIndex", r.episodeIndex)
                put("positionMs", r.positionMs)
                put("updatedAtMs", r.updatedAtMs)
            })
        }
        prefs.edit().putString(KEY_HISTORY, arr.toString()).apply()
    }

    fun clearWatchHistory() {
        prefs.edit().remove(KEY_HISTORY).apply()
    }
}
