package com.jaben.tools.data

import android.content.Context
import android.webkit.WebView
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

object AppCacheCleaner {
    private const val PREFS_NAME = "jools_cache_cleaner"
    private const val KEY_LAST_CLEAN_MS = "last_clean_ms"
    private const val AUTO_CLEAN_INTERVAL_MS = 6L * 60L * 60L * 1000L
    private const val MAX_CACHE_BYTES = 180L * 1024L * 1024L
    private const val TARGET_CACHE_BYTES = 80L * 1024L * 1024L
    private const val SHARE_EXPIRE_MS = 2L * 60L * 60L * 1000L
    private const val TOOL_TEMP_EXPIRE_MS = 2L * 60L * 60L * 1000L
    private const val DL_PART_EXPIRE_MS = 24L * 60L * 60L * 1000L
    private const val APK_EXPIRE_MS = 30L * 60L * 1000L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun scheduleAutoCleanup(context: Context) {
        val appCtx = context.applicationContext
        scope.launch {
            runCatching { cleanupIfNeeded(appCtx) }
        }
    }

    fun cleanupIfNeeded(context: Context) {
        val appCtx = context.applicationContext
        val prefs = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val now = System.currentTimeMillis()
        val lastClean = prefs.getLong(KEY_LAST_CLEAN_MS, 0L)
        val currentSize = calculateCacheSizeBytes(appCtx)
        if (now - lastClean < AUTO_CLEAN_INTERVAL_MS && currentSize < MAX_CACHE_BYTES) {
            return
        }

        cleanupExpiredTemp(appCtx, now)

        val afterSize = calculateCacheSizeBytes(appCtx)
        if (afterSize > MAX_CACHE_BYTES) {
            pruneOldestCacheFiles(appCtx, afterSize - TARGET_CACHE_BYTES)
        }

        prefs.edit().putLong(KEY_LAST_CLEAN_MS, now).apply()
    }

    fun calculateCacheSizeBytes(context: Context): Long {
        val appCtx = context.applicationContext
        var total = dirSize(appCtx.cacheDir)
        appCtx.externalCacheDir?.let { total += dirSize(it) }
        return total
    }

    suspend fun clearAllCache(context: Context): Long = withContext(Dispatchers.IO) {
        val appCtx = context.applicationContext
        val before = calculateCacheSizeBytes(appCtx)
        val activePaths = IncomingShareManager.activeTempPaths()

        deleteChildrenExcept(appCtx.cacheDir, activePaths)
        appCtx.externalCacheDir?.let { deleteChildrenExcept(it, activePaths) }

        withContext(Dispatchers.Main) {
            runCatching {
                WebView(appCtx).apply {
                    clearCache(true)
                    destroy()
                }
            }
        }

        appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putLong(KEY_LAST_CLEAN_MS, System.currentTimeMillis())
            .apply()

        val after = calculateCacheSizeBytes(appCtx)
        (before - after).coerceAtLeast(0L)
    }

    private fun cleanupExpiredTemp(context: Context, now: Long) {
        val activePaths = IncomingShareManager.activeTempPaths()

        // 1. 分享导入临时目录 (>2h 且非当前待处理文件)
        val incomingDir = File(context.cacheDir, "incoming_share")
        if (incomingDir.exists()) {
            incomingDir.listFiles()?.forEach { sub ->
                if (now - sub.lastModified() > SHARE_EXPIRE_MS && !containsActivePath(sub, activePaths)) {
                    runCatching { sub.deleteRecursively() }
                }
            }
        }

        // 2. 格式工厂 / 文件压缩临时输出 (>2h)
        listOf("format_factory_out", "compressor_out").forEach { name ->
            val dir = File(context.cacheDir, name)
            if (dir.exists()) {
                dir.listFiles()?.forEach { f ->
                    if (now - f.lastModified() > TOOL_TEMP_EXPIRE_MS) {
                        runCatching { f.deleteRecursively() }
                    }
                }
            }
        }

        // 3. 更新包 APK (>30m)
        listOfNotNull(context.cacheDir, context.externalCacheDir).forEach { root ->
            root.listFiles()?.forEach { f ->
                if (f.isFile && f.name.endsWith(".apk", ignoreCase = true) && now - f.lastModified() > APK_EXPIRE_MS) {
                    runCatching { f.delete() }
                }
            }
        }

        // 4. 浏览器 / 全能下载器残留分片 (>24h)
        val browserDl = File(context.cacheDir, "browser_dl")
        if (browserDl.exists()) {
            browserDl.listFiles()?.forEach { f ->
                if (now - f.lastModified() > DL_PART_EXPIRE_MS) {
                    runCatching { f.deleteRecursively() }
                }
            }
        }
        context.cacheDir.listFiles()?.forEach { f ->
            if (f.isDirectory && f.name.startsWith("udl_") && now - f.lastModified() > DL_PART_EXPIRE_MS) {
                runCatching { f.deleteRecursively() }
            }
        }
    }

    private fun pruneOldestCacheFiles(context: Context, bytesToFree: Long) {
        if (bytesToFree <= 0L) return
        val activePaths = IncomingShareManager.activeTempPaths()
        val files = mutableListOf<File>()
        listOfNotNull(context.cacheDir, context.externalCacheDir).forEach { root ->
            collectFiles(root, files)
        }
        files.sortBy { it.lastModified() }

        var freed = 0L
        for (f in files) {
            if (freed >= bytesToFree) break
            if (activePaths.contains(f.absolutePath)) continue
            val len = f.length()
            if (runCatching { f.delete() }.getOrDefault(false)) {
                freed += len
            }
        }
    }

    private fun collectFiles(dir: File, out: MutableList<File>) {
        val list = dir.listFiles() ?: return
        for (item in list) {
            if (item.isDirectory) {
                collectFiles(item, out)
            } else if (item.isFile) {
                out.add(item)
            }
        }
    }

    private fun deleteChildrenExcept(dir: File, activePaths: Set<String>) {
        dir.listFiles()?.forEach { child ->
            if (!containsActivePath(child, activePaths)) {
                runCatching { child.deleteRecursively() }
            }
        }
    }

    private fun containsActivePath(file: File, activePaths: Set<String>): Boolean {
        if (activePaths.isEmpty()) return false
        val prefix = file.absolutePath
        return activePaths.any { it == prefix || it.startsWith("$prefix/") }
    }

    private fun dirSize(file: File?): Long {
        if (file == null || !file.exists()) return 0L
        if (file.isFile) return file.length()
        var sum = 0L
        file.listFiles()?.forEach { child ->
            sum += dirSize(child)
        }
        return sum
    }
}
