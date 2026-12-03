package com.jaben.tools.data

import android.content.Context
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.UUID

enum class CloudDriveType(
    val key: String,
    val displayName: String,
    val appHint: String
) {
    ALI("ali", "阿里网盘", "请使用「阿里云盘」App 扫码确认"),
    QUARK("quark", "夸克网盘", "请使用「夸克」App 扫码确认"),
    UC("uc", "UC网盘", "请使用「UC浏览器」App 扫码确认"),
    BAIDU("baidu", "百度网盘", "请使用「百度网盘」App 扫码确认")
}

data class CloudDriveQrSession(
    val drive: CloudDriveType,
    val qrContent: String,
    val tokenOrSign: String,
    val extraParam: String = ""
)

sealed class CloudDrivePollResult {
    data object Waiting : CloudDrivePollResult()
    data object Scanned : CloudDrivePollResult()
    data object Expired : CloudDrivePollResult()
    data class Success(val credential: String) : CloudDrivePollResult()
    data class Error(val message: String) : CloudDrivePollResult()
}

object TvBoxCloudDriveAuthManager {
    private const val PREFS_NAME = "tvbox_cloud_auth"
    private const val UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"

    fun getCredential(context: Context, drive: CloudDriveType): String {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getString("cred_${drive.key}", "").orEmpty().trim()
    }

    fun isLoggedIn(context: Context, drive: CloudDriveType): Boolean {
        return getCredential(context, drive).isNotBlank()
    }

    fun saveCredential(context: Context, drive: CloudDriveType, credential: String) {
        val clean = credential.trim()
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString("cred_${drive.key}", clean)
            .apply()
        syncToSpiderStorage(context)
    }

    fun clearCredential(context: Context, drive: CloudDriveType) {
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .remove("cred_${drive.key}")
            .apply()
        syncToSpiderStorage(context)
    }

    fun loggedInCount(context: Context): Int {
        return CloudDriveType.entries.count { isLoggedIn(context, it) }
    }

    /**
     * 同步网盘凭证到 CatVod / TvBox JAR 爬虫常用读取路径（SharedPreferences 与 filesDir/cacheDir 文本文件）
     */
    fun syncToSpiderStorage(context: Context) {
        val app = context.applicationContext
        val ali = getCredential(app, CloudDriveType.ALI)
        val quark = getCredential(app, CloudDriveType.QUARK)
        val uc = getCredential(app, CloudDriveType.UC)
        val baidu = getCredential(app, CloudDriveType.BAIDU)

        runCatching {
            val tvPrefs = app.getSharedPreferences("tvbox_spider_auth", Context.MODE_PRIVATE)
            tvPrefs.edit()
                .putString("ali_token", ali)
                .putString("quark_cookie", quark)
                .putString("uc_cookie", uc)
                .putString("baidu_cookie", baidu)
                .apply()
        }

        val dirs = listOfNotNull(app.filesDir, app.cacheDir)
        val fileMap = mapOf(
            "alitoken.txt" to ali,
            "ali_token.txt" to ali,
            "quark_cookie.txt" to quark,
            "uc_cookie.txt" to uc,
            "baidu_cookie.txt" to baidu
        )
        for (dir in dirs) {
            for ((name, value) in fileMap) {
                runCatching {
                    val f = File(dir, name)
                    if (value.isBlank()) {
                        if (f.exists()) f.delete()
                    } else {
                        f.writeText(value, Charsets.UTF_8)
                    }
                }
            }
        }
    }

    suspend fun generateQrSession(drive: CloudDriveType): Result<CloudDriveQrSession> = withContext(Dispatchers.IO) {
        runCatching {
            when (drive) {
                CloudDriveType.ALI -> {
                    val url = "https://passport.aliyundrive.com/newlogin/qrcode/generate.do?appName=aliyun_drive&fromSite=52&appEntrance=web&_bx-v=2.0.31"
                    val (body, _) = httpRequest(url, "GET")
                    val data = JSONObject(body).getJSONObject("content").getJSONObject("data")
                    val qr = data.getString("codeContent")
                    val ck = data.getString("ck")
                    val t = data.get("t").toString()
                    CloudDriveQrSession(drive, qr, ck, t)
                }
                CloudDriveType.QUARK -> {
                    val reqId = UUID.randomUUID().toString()
                    val url = "https://uop.quark.cn/cas/ajax/getTokenForQrcodeLogin?client_id=532&v=1.2&request_id=$reqId"
                    val (body, _) = httpRequest(url, "GET")
                    val token = JSONObject(body).getJSONObject("data").getJSONObject("members").getString("token")
                    val qr = "https://su.quark.cn/4_eMHBJ?token=${enc(token)}&client_id=532&ssb=weblogin&uc_param_str=&uc_biz_str=S%3Acustom%7COPT%3ASAREA%400%7COPT%3AIMMERSIVE%401%7COPT%3ABACK_BTN_STYLE%400"
                    CloudDriveQrSession(drive, qr, token, reqId)
                }
                CloudDriveType.UC -> {
                    val reqId = UUID.randomUUID().toString()
                    val url = "https://api.open.uc.cn/cas/ajax/getTokenForQrcodeLogin?client_id=381&v=1.2&request_id=$reqId"
                    val (body, _) = httpRequest(url, "GET")
                    val token = JSONObject(body).getJSONObject("data").getJSONObject("members").getString("token")
                    val qr = "https://su.uc.cn/1_n0ZGm?token=${enc(token)}&client_id=381&ssb=weblogin&uc_param_str=&uc_biz_str=S%3Acustom%7COPT%3ASAREA%400%7COPT%3AIMMERSIVE%401%7COPT%3ABACK_BTN_STYLE%400"
                    CloudDriveQrSession(drive, qr, token, reqId)
                }
                CloudDriveType.BAIDU -> {
                    val tt = System.currentTimeMillis()
                    val url = "https://passport.baidu.com/v2/api/getqrcode?lp=pc&qrloginfrom=pc&apiver=v3&tt=$tt&tpl=netdisk"
                    val (body, _) = httpRequest(url, "GET")
                    val obj = JSONObject(body)
                    val sign = obj.getString("sign")
                    val qr = "https://wappass.baidu.com/wp/?qrlogin=&sign=${enc(sign)}&lp=pc&qrloginfrom=pc&tpl=netdisk"
                    CloudDriveQrSession(drive, qr, sign, tt.toString())
                }
            }
        }
    }

    suspend fun pollQrStatus(session: CloudDriveQrSession): CloudDrivePollResult = withContext(Dispatchers.IO) {
        runCatching {
            when (session.drive) {
                CloudDriveType.ALI -> {
                    val url = "https://passport.aliyundrive.com/newlogin/qrcode/query.do?appName=aliyun_drive&fromSite=52"
                    val form = "t=${enc(session.extraParam)}&ck=${enc(session.tokenOrSign)}&appName=aliyun_drive&fromSite=52"
                    val (body, _) = httpRequest(url, "POST", form)
                    val data = JSONObject(body).getJSONObject("content").getJSONObject("data")
                    when (data.optString("qrCodeStatus")) {
                        "CONFIRMED" -> {
                            val bizExtB64 = data.optString("bizExt")
                            val bizJson = String(Base64.decode(bizExtB64, Base64.DEFAULT), Charsets.UTF_8)
                            val refresh = JSONObject(bizJson)
                                .getJSONObject("pds_login_result")
                                .getString("refreshToken")
                            CloudDrivePollResult.Success(refresh)
                        }
                        "SCANED" -> CloudDrivePollResult.Scanned
                        "EXPIRED", "CANCELED" -> CloudDrivePollResult.Expired
                        else -> CloudDrivePollResult.Waiting
                    }
                }
                CloudDriveType.QUARK -> {
                    val reqId = UUID.randomUUID().toString()
                    val url = "https://uop.quark.cn/cas/ajax/getServiceTicketByQrcodeToken?client_id=532&v=1.2&token=${enc(session.tokenOrSign)}&request_id=$reqId"
                    val (body, _) = httpRequest(url, "GET")
                    val obj = JSONObject(body)
                    val status = obj.optInt("status", -1)
                    when (status) {
                        2000000 -> {
                            val st = obj.getJSONObject("data").getJSONObject("members").getString("service_ticket")
                            val (_, cookies) = httpRequest("https://pan.quark.cn/account/info?st=${enc(st)}&fr=pc&platform=pc", "GET")
                            if (cookies.isBlank()) CloudDrivePollResult.Error("已确认登录但未获取到 Cookie")
                            else CloudDrivePollResult.Success(cookies)
                        }
                        50004002, 50004001 -> CloudDrivePollResult.Expired
                        else -> CloudDrivePollResult.Waiting
                    }
                }
                CloudDriveType.UC -> {
                    val reqId = UUID.randomUUID().toString()
                    val url = "https://api.open.uc.cn/cas/ajax/getServiceTicketByQrcodeToken?client_id=381&v=1.2&token=${enc(session.tokenOrSign)}&request_id=$reqId"
                    val (body, _) = httpRequest(url, "GET")
                    val obj = JSONObject(body)
                    val status = obj.optInt("status", -1)
                    when (status) {
                        2000000 -> {
                            val st = obj.getJSONObject("data").getJSONObject("members").getString("service_ticket")
                            val (_, cookies) = httpRequest("https://drive.uc.cn/account/info?st=${enc(st)}&fr=pc&platform=pc", "GET")
                            if (cookies.isBlank()) CloudDrivePollResult.Error("已确认登录但未获取到 Cookie")
                            else CloudDrivePollResult.Success(cookies)
                        }
                        50004002, 50004001 -> CloudDrivePollResult.Expired
                        else -> CloudDrivePollResult.Waiting
                    }
                }
                CloudDriveType.BAIDU -> {
                    val tt = System.currentTimeMillis()
                    val url = "https://passport.baidu.com/channel/unicast?channel_id=${enc(session.tokenOrSign)}&tpl=netdisk&apiver=v3&tt=$tt&callback=tangram_guid"
                    val (raw, _) = httpRequest(url, "GET")
                    val start = raw.indexOf('{')
                    val end = raw.lastIndexOf('}')
                    if (start < 0 || end <= start) return@runCatching CloudDrivePollResult.Waiting
                    val obj = JSONObject(raw.substring(start, end + 1))
                    if (obj.optInt("errno", -1) != 0) return@runCatching CloudDrivePollResult.Waiting
                    val cv = JSONObject(obj.getString("channel_v"))
                    when (cv.optInt("status", -1)) {
                        0 -> {
                            val v = cv.getString("v")
                            val loginUrl = "https://passport.baidu.com/v3/login/main/qrbdusslogin?v=$tt&bduss=${enc(v)}&u=${enc("https://pan.baidu.com/disk/main")}&loginVersion=v4&tpl=netdisk"
                            val (_, cookies) = httpRequest(loginUrl, "GET")
                            val finalCookie = if (cookies.contains("BDUSS=", ignoreCase = true)) {
                                cookies
                            } else if (cookies.isNotBlank()) {
                                "BDUSS=$v; $cookies"
                            } else {
                                "BDUSS=$v"
                            }
                            CloudDrivePollResult.Success(finalCookie)
                        }
                        1 -> CloudDrivePollResult.Scanned
                        2 -> CloudDrivePollResult.Expired
                        else -> CloudDrivePollResult.Waiting
                    }
                }
            }
        }.getOrElse { err ->
            CloudDrivePollResult.Error(err.message ?: "轮询失败")
        }
    }

    private fun enc(s: String): String = URLEncoder.encode(s, "UTF-8")

    private fun httpRequest(urlStr: String, method: String, formBody: String? = null): Pair<String, String> {
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 8_000
            readTimeout = 8_000
            setRequestProperty("User-Agent", UA)
            if (method == "POST") {
                doOutput = true
                setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
            }
        }
        try {
            if (formBody != null) {
                conn.outputStream.use { it.write(formBody.toByteArray(Charsets.UTF_8)) }
            }
            val stream = if (conn.responseCode in 200..299) conn.inputStream else (conn.errorStream ?: conn.inputStream)
            val body = stream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            val setCookies = conn.headerFields
                .filterKeys { it != null && it.equals("Set-Cookie", ignoreCase = true) }
                .values
                .flatten()
                .mapNotNull { it.substringBefore(';').trim().takeIf { kv -> kv.contains('=') } }
                .distinct()
                .joinToString("; ")
            return body to setCookies
        } finally {
            conn.disconnect()
        }
    }
}
