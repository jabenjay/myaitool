package com.jaben.tools.data

import android.util.Base64
import org.json.JSONObject

data class TvBoxSubscription(
    val id: String,
    val name: String,
    val url: String,
    val isPreset: Boolean = false
)

data class TvBoxRepoEntry(
    val name: String,
    val url: String
)

data class TvBoxSite(
    val key: String,
    val name: String,
    val type: Int,
    val api: String,
    val searchable: Boolean = true,
    val quickSearch: Boolean = true,
    val filterable: Boolean = false,
    val ext: String = "",
    val playUrl: String = "",
    val categories: List<String> = emptyList(),
    val jar: String = ""
) {
    private val extHttpUrl: String
        get() {
            val t = ext.trim()
            if (t.startsWith("http://", ignoreCase = true) || t.startsWith("https://", ignoreCase = true)) {
                return t
            }
            if (t.startsWith("{")) {
                val u = runCatching {
                    val o = JSONObject(t)
                    listOf("url", "api", "site", "host", "主页url")
                        .firstNotNullOfOrNull { k ->
                            o.optString(k).trim().takeIf {
                                it.startsWith("http://", ignoreCase = true) || it.startsWith("https://", ignoreCase = true)
                            }
                        }
                }.getOrNull()
                if (!u.isNullOrBlank()) return u
            }
            if (t.length in 12..512 && !t.contains("{") && !t.contains(" ")) {
                val decoded = runCatching {
                    String(Base64.decode(t, Base64.DEFAULT), Charsets.UTF_8).trim()
                }.getOrNull()
                if (!decoded.isNullOrBlank() &&
                    (decoded.startsWith("http://", ignoreCase = true) || decoded.startsWith("https://", ignoreCase = true))
                ) {
                    return decoded
                }
            }
            return ""
        }

    val effectiveApi: String
        get() = when {
            api.startsWith("http://", ignoreCase = true) || api.startsWith("https://", ignoreCase = true) -> api
            extHttpUrl.isNotEmpty() -> extHttpUrl
            else -> api
        }

    val isAppYsV2: Boolean
        get() = api.contains("appysv2", ignoreCase = true) && extHttpUrl.isNotEmpty()

    val isXbpqOrXyq: Boolean
        get() {
            val a = api.lowercase()
            return (a.contains("xbpq") || a.contains("xyqhiker") || a.contains("xyq")) && ext.trim().isNotEmpty()
        }

    val isPythonSpider: Boolean
        get() {
            val cleanApi = api.trim().substringBefore('?')
            val cleanExt = ext.trim().substringBefore('?')
            return cleanApi.endsWith(".py", ignoreCase = true) ||
                api.trim().startsWith("py_", ignoreCase = true) ||
                cleanExt.endsWith(".py", ignoreCase = true)
        }

    val isJsSpider: Boolean
        get() {
            if (isPythonSpider) return false
            val cleanApi = api.trim().substringBefore('?')
            val cleanExt = ext.trim().substringBefore('?')
            return cleanApi.endsWith(".js", ignoreCase = true) ||
                cleanExt.endsWith(".js", ignoreCase = true) ||
                api.contains("drpy", ignoreCase = true)
        }

    val isSpiderPlugin: Boolean
        get() = !isPythonSpider && !isJsSpider && api.trim().startsWith("csp_", ignoreCase = true)

    val isHttpDirectSupported: Boolean
        get() = !isPythonSpider && !isJsSpider && (isAppYsV2 || ((type == 0 || type == 1 || type == 4 ||
            api.startsWith("http://", ignoreCase = true) ||
            api.startsWith("https://", ignoreCase = true) ||
            ext.contains("provide/vod", ignoreCase = true)) &&
            effectiveApi.startsWith("http", ignoreCase = true)))

    val isAnySupported: Boolean
        get() = isHttpDirectSupported || isSpiderPlugin || isXbpqOrXyq || isPythonSpider || isJsSpider
}

data class TvBoxParse(
    val name: String,
    val type: Int,
    val url: String
)

data class TvBoxLive(
    val name: String,
    val url: String
)

data class TvBoxParsedConfig(
    val repos: List<TvBoxRepoEntry> = emptyList(),
    val sites: List<TvBoxSite> = emptyList(),
    val parses: List<TvBoxParse> = emptyList(),
    val lives: List<TvBoxLive> = emptyList(),
    val wallpaper: String = "",
    val spider: String = ""
)

data class VodCategory(
    val typeId: String,
    val typeName: String
)

data class VodItem(
    val vodId: String,
    val vodName: String,
    val vodPic: String = "",
    val vodRemarks: String = "",
    val vodYear: String = "",
    val vodArea: String = "",
    val vodActor: String = "",
    val vodDirector: String = "",
    val vodContent: String = "",
    val typeName: String = "",
    val siteKey: String = "",
    val siteName: String = "",
    val latencyMs: Int = -1,
    val speedKbps: Double = -1.0,
    val resolutionLabel: String = "",
    val siteApi: String = "",
    val episodeCount: Int = 0
)

data class VodEpisode(
    val name: String,
    val url: String
)

data class VodPlayLine(
    val flag: String,
    val episodes: List<VodEpisode>
)

data class VodDetail(
    val item: VodItem,
    val playLines: List<VodPlayLine> = emptyList()
)

data class TvBoxWatchHistory(
    val siteKey: String,
    val siteName: String,
    val vodId: String,
    val vodName: String,
    val vodPic: String,
    val episodeName: String,
    val lineIndex: Int,
    val episodeIndex: Int,
    val positionMs: Long,
    val updatedAtMs: Long
)

data class DanmakuSource(
    val id: String,
    val name: String,
    val url: String,
    val isBuiltinHidden: Boolean = false
)

data class DanmakuComment(
    val timeSec: Float,
    val mode: Int,      // 1 = 滚动, 4 = 底部, 5 = 顶部
    val colorInt: Int,  // RGB 十进制
    val text: String
)

data class DanmakuAnimeResult(
    val animeId: String,
    val title: String,
    val typeDesc: String = "",
    val episodeCount: Int = 0
)

data class DanmakuEpisodeResult(
    val episodeId: String,
    val episodeTitle: String,
    val episodeNumber: Int = 0
)

data class DanmakuSettings(
    val enabled: Boolean = true,
    val opacity: Float = 0.85f,
    val fontSizeSp: Float = 16f,
    val areaFraction: Float = 0.5f,
    val speedFactor: Float = 1.0f,
    val offsetSec: Float = 0f,
    val preventOverlap: Boolean = true,
    val maxCount: Int = 0
)
