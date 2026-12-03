package com.jaben.tools.tools.qr

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.widget.Toast

object QrRouter {

    private val SCHEME_REGEX = Regex("^[a-zA-Z][a-zA-Z0-9+.-]{1,30}$")
    private val WWW_DOMAIN_REGEX = Regex("^www\\.[a-zA-Z0-9-]+(\\.[a-zA-Z0-9-]+)*\\.[a-zA-Z]{2,}(/.*|\\?.*)?$")

    fun isLinkOrAppUri(scanned: String): Boolean {
        val text = scanned.trim()
        if (text.isEmpty() || text.contains('\n') || text.contains('\r')) return false
        val lower = text.lowercase()
        if (lower.startsWith("http://") || lower.startsWith("https://")) {
            val host = runCatching { Uri.parse(text).host }.getOrNull()
            return !host.isNullOrBlank()
        }
        if (WWW_DOMAIN_REGEX.matches(text)) {
            return true
        }
        val schemeIdx = text.indexOf("://")
        if (schemeIdx > 0) {
            val scheme = text.substring(0, schemeIdx)
            val rest = text.substring(schemeIdx + 3)
            return SCHEME_REGEX.matches(scheme) && rest.isNotBlank()
        }
        return false
    }

    private fun normalizeUrl(text: String): String {
        val trimmed = text.trim()
        return if (WWW_DOMAIN_REGEX.matches(trimmed) &&
            !trimmed.lowercase().startsWith("http://") &&
            !trimmed.lowercase().startsWith("https://")
        ) {
            "https://$trimmed"
        } else {
            trimmed
        }
    }

    /**
     * Handles a scanned link or app URI:
     * - Custom app schemes (alipays://, weixin://, xhsdiscover://, snssdk1128://, taobao://, tg://, etc.) -> launch target app directly; fallback to built-in browser if not installed
     * - Known app HTTPS URLs (Alipay, WeChat/微信公众号, Xiaohongshu, Douyin, Taobao, Telegram, etc.) or native app links -> launch target app directly; fallback to built-in browser if not installed
     * - Plain text / numbers -> ignored here (handled in scanner UI without launching browser)
     */
    fun openScannedResult(
        context: Context,
        scanned: String,
        openInBuiltInBrowser: (String) -> Unit
    ) {
        val raw = scanned.trim()
        if (!isLinkOrAppUri(raw)) return

        val text = normalizeUrl(raw)
        val lower = text.lowercase()

        // 1. Custom non-HTTP app scheme (alipays://, weixin://, xhsdiscover://, snssdk1128://, taobao://, tbopen://, tg://, etc.)
        if (!lower.startsWith("http://") && !lower.startsWith("https://") && text.contains("://")) {
            val appIntent = Intent(Intent.ACTION_VIEW, Uri.parse(text))
            if (tryStartActivity(context, appIntent)) {
                return
            } else {
                Toast.makeText(context, "未安装对应应用，改用内置浏览器打开", Toast.LENGTH_SHORT).show()
                openInBuiltInBrowser(text)
                return
            }
        }

        val uri = Uri.parse(text)
        val host = uri.host?.lowercase().orEmpty()

        // 2. Known app HTTPS URLs -> try native app first, fallback to built-in browser
        when {
            host == "qr.alipay.com" -> {
                val alipayUri = Uri.parse("alipays://platformapi/startapp?saId=10000007&qrcode=${Uri.encode(text)}")
                if (tryStartActivity(context, Intent(Intent.ACTION_VIEW, alipayUri))) return
            }
            host == "u.wechat.com" || host == "weixin.qq.com" || host == "mp.weixin.qq.com" -> {
                val wechatIntent = Intent(Intent.ACTION_VIEW, uri).setPackage("com.tencent.mm")
                if (tryStartActivity(context, wechatIntent)) return
            }
            host.endsWith("xhslink.com") || host.endsWith("xiaohongshu.com") -> {
                val xhsIntent = Intent(Intent.ACTION_VIEW, uri).setPackage("com.xingin.xhs")
                if (tryStartActivity(context, xhsIntent)) return
            }
            host.endsWith("douyin.com") || host.endsWith("iesdouyin.com") -> {
                val dyIntent = Intent(Intent.ACTION_VIEW, uri).setPackage("com.ss.android.ugc.aweme")
                if (tryStartActivity(context, dyIntent)) return
            }
            host.endsWith("tb.cn") || host.endsWith("taobao.com") || host.endsWith("tmall.com") -> {
                val tbIntent = Intent(Intent.ACTION_VIEW, uri).setPackage("com.taobao.taobao")
                if (tryStartActivity(context, tbIntent)) return
                val strippedTb = text.removePrefix("https://").removePrefix("http://")
                val tbSchemeUri = Uri.parse("taobao://$strippedTb")
                if (tryStartActivity(context, Intent(Intent.ACTION_VIEW, tbSchemeUri))) return
            }
            host == "t.me" || host == "telegram.me" || host == "telegram.dog" -> {
                val tgPath = uri.path?.trimStart('/').orEmpty()
                if (tgPath.isNotEmpty() && !tgPath.contains('/')) {
                    val tgUri = Uri.parse("tg://resolve?domain=${Uri.encode(tgPath)}")
                    if (tryStartActivity(context, Intent(Intent.ACTION_VIEW, tgUri))) return
                }
                val tgIntent = Intent(Intent.ACTION_VIEW, uri).setPackage("org.telegram.messenger")
                if (tryStartActivity(context, tgIntent)) return
            }
        }

        // 3. Android 11+ generic non-browser native app handler (Bilibili, Zhihu, Weibo, JD, Pinduoduo, Kuaishou, etc.)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val nonBrowserIntent = Intent(Intent.ACTION_VIEW, uri).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REQUIRE_NON_BROWSER)
            }
            val openedNative = try {
                context.startActivity(nonBrowserIntent)
                true
            } catch (_: ActivityNotFoundException) {
                false
            } catch (_: Exception) {
                false
            }
            if (openedNative) return
        }

        // 4. Fallback: open inside built-in Lightweight Browser
        openInBuiltInBrowser(text)
    }

    private fun tryStartActivity(context: Context, intent: Intent): Boolean {
        return try {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            false
        }
    }
}
