package com.jaben.tools.data

import android.content.Context
import android.net.Uri

object GitHubMirrorHelper {
    private const val PREFS_NAME = "jools_github_mirror_prefs"
    private const val KEY_ENABLED = "mirror_enabled"

    // Stable public GitHub file/release acceleration mirrors (not exposed in UI)
    private val MIRROR_PREFIXES = listOf(
        "https://gh-proxy.org/",
        "https://ghproxy.net/",
        "https://gh-proxy.com/",
        "https://github.akams.cn/",
        "https://gh.llkk.cc/",
        "https://gh.ddlc.top/",
        "https://ghproxy.1888866.xyz/",
        "https://ghfast.top/"
    )

    fun isEnabled(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getBoolean(KEY_ENABLED, true)
    }

    fun setEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_ENABLED, enabled)
            .apply()
    }

    fun unwrapMirrorUrl(url: String): String {
        for (prefix in MIRROR_PREFIXES) {
            if (url.startsWith(prefix, ignoreCase = true)) {
                return url.substring(prefix.length)
            }
        }
        return url
    }

    fun isGitHubResourceUrl(url: String): Boolean {
        val host = runCatching { Uri.parse(url).host?.lowercase() }.getOrNull().orEmpty()
        if (host.isEmpty()) return false
        return host == "github.com" ||
            host == "raw.githubusercontent.com" ||
            host == "gist.githubusercontent.com" ||
            host == "objects.githubusercontent.com" ||
            host == "release-assets.githubusercontent.com" ||
            host == "codeload.github.com"
    }

    fun accelerateUrl(context: Context, originalUrl: String): String {
        val baseUrl = unwrapMirrorUrl(originalUrl)
        if (!isEnabled(context) || !isGitHubResourceUrl(baseUrl)) return baseUrl
        return "${MIRROR_PREFIXES.first()}$baseUrl"
    }

    fun buildFallbackMirrorUrls(originalUrl: String): List<String> {
        val baseUrl = unwrapMirrorUrl(originalUrl)
        if (!isGitHubResourceUrl(baseUrl)) return emptyList()
        return MIRROR_PREFIXES.map { "$it$baseUrl" }
    }

    fun buildCandidateUrls(context: Context, originalUrl: String): List<String> {
        val baseUrl = unwrapMirrorUrl(originalUrl)
        if (!isEnabled(context) || !isGitHubResourceUrl(baseUrl)) return listOf(baseUrl)
        return MIRROR_PREFIXES.map { "$it$baseUrl" } + baseUrl
    }
}
