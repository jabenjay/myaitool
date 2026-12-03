package com.jaben.tools.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.net.Uri
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.io.FileOutputStream

enum class ThemeMode(val label: String) {
    SYSTEM("跟随系统"),
    LIGHT("浅色"),
    DARK("深色")
}

enum class UiStyle(val label: String) {
    MATERIAL("Material 3"),
    LIQUID_GLASS("透明材质")
}

enum class M3ColorSource(val label: String) {
    DEFAULT("默认"),
    SYSTEM("系统取色"),
    WALLPAPER("壁纸取色")
}

data class HomeGridItem(
    val id: String,
    val isFolder: Boolean = false,
    val toolId: String = "",
    val folderName: String = "文件夹",
    val toolIds: List<String> = emptyList()
)

data class ToolCustomization(
    val customName: String = "",
    val iconType: String = "default", // default, symbol, emoji, image
    val iconValue: String = ""
)

data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val uiStyle: UiStyle = UiStyle.MATERIAL,
    val m3ColorSource: M3ColorSource = M3ColorSource.SYSTEM,
    val glassOpacity: Float = 0.55f,
    val defaultShowLineNumbers: Boolean = true,
    val defaultSoftWrap: Boolean = true,
    val homeColumns: Int = 1,
    val toolOrder: List<String> = listOf("browser", "tvbox", "novel_reader", "downloader", "base64", "qr", "file_processor", "pushgit", "ssh"),
    val backgroundImagePath: String? = null,
    val backgroundBlurDp: Float = 12f,
    val backgroundVersion: Int = 0,
    val wallpaperSeedColor: Int? = null,
    val outputRootUri: String? = null,
    val outputRootLabel: String = "Download/Jools",
    val homeItems: List<HomeGridItem> = emptyList(),
    val stashedTools: List<String> = emptyList(),
    val toolCustomizations: Map<String, ToolCustomization> = emptyMap()
)

class ThemePreferences(private val context: Context) {
    private val prefs = context.getSharedPreferences("toolbox_settings", Context.MODE_PRIVATE)
    private val bgFile = File(context.filesDir, "custom_theme_bg.jpg")

    private val _settings = MutableStateFlow(loadSettings())
    val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    private fun loadSettings(): AppSettings {
        val modeName = prefs.getString(KEY_THEME_MODE, ThemeMode.SYSTEM.name)
        val themeMode = runCatching { ThemeMode.valueOf(modeName ?: ThemeMode.SYSTEM.name) }
            .getOrDefault(ThemeMode.SYSTEM)

        val styleName = prefs.getString(KEY_UI_STYLE, UiStyle.MATERIAL.name)
        val uiStyle = runCatching { UiStyle.valueOf(styleName ?: UiStyle.MATERIAL.name) }
            .getOrDefault(UiStyle.MATERIAL)

        val colorSrcName = prefs.getString(KEY_M3_COLOR_SOURCE, M3ColorSource.SYSTEM.name)
        val m3ColorSource = runCatching { M3ColorSource.valueOf(colorSrcName ?: M3ColorSource.SYSTEM.name) }
            .getOrDefault(M3ColorSource.SYSTEM)

        val bgPath = if (bgFile.exists() && prefs.getBoolean(KEY_HAS_BG, false)) {
            bgFile.absolutePath
        } else {
            null
        }

        val savedSeed = if (prefs.contains(KEY_WALLPAPER_SEED)) {
            prefs.getInt(KEY_WALLPAPER_SEED, 0)
        } else if (bgPath != null) {
            extractDominantSeedFromFile(bgPath)?.also {
                prefs.edit().putInt(KEY_WALLPAPER_SEED, it).apply()
            }
        } else {
            null
        }

        val savedOrder = (
            (prefs.getString(KEY_TOOL_ORDER, ALL_TOOL_IDS.joinToString(",")) ?: "")
                .split(",")
                .filter { it in ALL_TOOL_IDS } + ALL_TOOL_IDS
            ).distinct()
        val loadedStashed = loadStashedToolsInternal()
        val loadedHomeItems = loadHomeItemsInternal(savedOrder, loadedStashed)
        val loadedCustom = loadCustomizationsInternal()

        return AppSettings(
            themeMode = themeMode,
            uiStyle = uiStyle,
            m3ColorSource = m3ColorSource,
            glassOpacity = prefs.getFloat(KEY_GLASS_OPACITY, 0.55f).coerceIn(0.15f, 0.90f),
            defaultShowLineNumbers = prefs.getBoolean(KEY_LINE_NUMBERS, true),
            defaultSoftWrap = prefs.getBoolean(KEY_SOFT_WRAP, true),
            homeColumns = prefs.getInt(KEY_HOME_COLUMNS, 1).coerceIn(1, 4),
            toolOrder = (
                (prefs.getString(KEY_TOOL_ORDER, ALL_TOOL_IDS.joinToString(",")) ?: "")
                    .split(",")
                    .filter { it in ALL_TOOL_IDS } + ALL_TOOL_IDS
                ).distinct(),
            backgroundImagePath = bgPath,
            backgroundBlurDp = prefs.getFloat(KEY_BG_BLUR, 12f),
            backgroundVersion = prefs.getInt(KEY_BG_VERSION, 0),
            wallpaperSeedColor = savedSeed,
            outputRootUri = prefs.getString(KEY_OUTPUT_ROOT_URI, null),
            outputRootLabel = prefs.getString(KEY_OUTPUT_ROOT_LABEL, "Download/Jools") ?: "Download/Jools",
            homeItems = loadedHomeItems,
            stashedTools = loadedStashed,
            toolCustomizations = loadedCustom
        )
    }

    fun setThemeMode(mode: ThemeMode) {
        prefs.edit().putString(KEY_THEME_MODE, mode.name).apply()
        _settings.value = _settings.value.copy(themeMode = mode)
    }

    fun setUiStyle(style: UiStyle) {
        prefs.edit().putString(KEY_UI_STYLE, style.name).apply()
        _settings.value = _settings.value.copy(uiStyle = style)
    }

    fun setM3ColorSource(source: M3ColorSource) {
        prefs.edit().putString(KEY_M3_COLOR_SOURCE, source.name).apply()
        _settings.value = _settings.value.copy(m3ColorSource = source)
    }

    fun setGlassOpacity(opacity: Float) {
        val clamped = opacity.coerceIn(0.15f, 0.90f)
        prefs.edit().putFloat(KEY_GLASS_OPACITY, clamped).apply()
        _settings.value = _settings.value.copy(glassOpacity = clamped)
    }

    fun setDefaultLineNumbers(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_LINE_NUMBERS, enabled).apply()
        _settings.value = _settings.value.copy(defaultShowLineNumbers = enabled)
    }

    fun setDefaultSoftWrap(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_SOFT_WRAP, enabled).apply()
        _settings.value = _settings.value.copy(defaultSoftWrap = enabled)
    }

    fun moveTool(fromIndex: Int, toIndex: Int) {
        val current = (_settings.value.toolOrder.filter { it in ALL_TOOL_IDS } + ALL_TOOL_IDS)
            .distinct()
            .toMutableList()
        if (fromIndex !in current.indices || toIndex !in current.indices || fromIndex == toIndex) return
        val item = current.removeAt(fromIndex)
        current.add(toIndex, item)
        prefs.edit().putString(KEY_TOOL_ORDER, current.joinToString(",")).apply()
        _settings.value = _settings.value.copy(toolOrder = current)
    }

    private fun loadStashedToolsInternal(): List<String> {
        val raw = prefs.getString(KEY_STASHED_TOOLS, null) ?: return emptyList()
        return runCatching {
            val arr = org.json.JSONArray(raw)
            (0 until arr.length()).mapNotNull { val rawId = arr.optString(it); val mapped = if (rawId == "format_factory" || rawId == "compressor") "file_processor" else rawId; mapped.takeIf { id -> id in ALL_TOOL_IDS } }.distinct()
        }.getOrDefault(emptyList())
    }

    private fun loadHomeItemsInternal(fallbackOrder: List<String>, stashed: List<String>): List<HomeGridItem> {
        val raw = prefs.getString(KEY_HOME_ITEMS, null)
        val parsed = if (!raw.isNullOrBlank()) {
            runCatching {
                val arr = org.json.JSONArray(raw)
                buildList {
                    for (i in 0 until arr.length()) {
                        val o = arr.optJSONObject(i) ?: continue
                        val id = o.optString("id").trim()
                        val isFolder = o.optBoolean("isFolder", false)
                        if (isFolder) {
                            val tArr = o.optJSONArray("toolIds")
                            val tIds = buildList {
                                if (tArr != null) {
                                    for (j in 0 until tArr.length()) {
                                        val rawTid = tArr.optString(j)
                                        val tid = if (rawTid == "format_factory" || rawTid == "compressor") "file_processor" else rawTid
                                        if (tid in ALL_TOOL_IDS && tid !in stashed && !contains(tid)) add(tid)
                                    }
                                }
                            }
                            if (tIds.isNotEmpty()) {
                                add(
                                    HomeGridItem(
                                        id = id.ifBlank { "folder_${java.util.UUID.randomUUID()}" },
                                        isFolder = true,
                                        folderName = o.optString("folderName", "文件夹").ifBlank { "文件夹" },
                                        toolIds = tIds
                                    )
                                )
                            }
                        } else {
                            val rawTid = o.optString("toolId").trim()
                            val tid = if (rawTid == "format_factory" || rawTid == "compressor") "file_processor" else rawTid
                            if (tid in ALL_TOOL_IDS && tid !in stashed && none { !it.isFolder && it.toolId == tid }) {
                                add(HomeGridItem(id = "tool:$tid", isFolder = false, toolId = tid))
                            }
                        }
                    }
                }
            }.getOrDefault(emptyList())
        } else emptyList()

        val present = mutableSetOf<String>()
        parsed.forEach { item ->
            if (item.isFolder) present.addAll(item.toolIds) else present.add(item.toolId)
        }
        present.addAll(stashed)
        val missing = fallbackOrder.filter { it !in present }.map { HomeGridItem(id = "tool:$it", isFolder = false, toolId = it) }
        return if (parsed.isEmpty()) {
            fallbackOrder.filter { it !in stashed }.map { HomeGridItem(id = "tool:$it", isFolder = false, toolId = it) }
        } else {
            parsed + missing
        }
    }

    private fun loadCustomizationsInternal(): Map<String, ToolCustomization> {
        val raw = prefs.getString(KEY_TOOL_CUSTOMS, null) ?: return emptyMap()
        return runCatching {
            val obj = org.json.JSONObject(raw)
            buildMap {
                obj.keys().forEach { k ->
                    val o = obj.optJSONObject(k) ?: return@forEach
                    put(
                        k,
                        ToolCustomization(
                            customName = o.optString("customName", ""),
                            iconType = o.optString("iconType", "default"),
                            iconValue = o.optString("iconValue", "")
                        )
                    )
                }
            }
        }.getOrDefault(emptyMap())
    }

    private fun persistHomeState(items: List<HomeGridItem>, stashed: List<String>) {
        val arr = org.json.JSONArray()
        items.forEach { item ->
            arr.put(org.json.JSONObject().apply {
                put("id", item.id)
                put("isFolder", item.isFolder)
                put("toolId", item.toolId)
                put("folderName", item.folderName)
                put("toolIds", org.json.JSONArray().apply { item.toolIds.forEach { put(it) } })
            })
        }
        val stArr = org.json.JSONArray().apply { stashed.forEach { put(it) } }
        prefs.edit()
            .putString(KEY_HOME_ITEMS, arr.toString())
            .putString(KEY_STASHED_TOOLS, stArr.toString())
            .apply()
        _settings.value = _settings.value.copy(homeItems = items, stashedTools = stashed)
    }

    fun moveHomeItem(fromIndex: Int, toIndex: Int) {
        val current = _settings.value.homeItems.toMutableList()
        if (fromIndex !in current.indices || toIndex !in current.indices || fromIndex == toIndex) return
        val item = current.removeAt(fromIndex)
        current.add(toIndex, item)
        persistHomeState(current, _settings.value.stashedTools)
    }

    fun mergeHomeItems(draggedIndex: Int, targetIndex: Int) {
        val current = _settings.value.homeItems.toMutableList()
        if (draggedIndex !in current.indices || targetIndex !in current.indices || draggedIndex == targetIndex) return
        val dragged = current[draggedIndex]
        val target = current[targetIndex]
        val draggedTools = if (dragged.isFolder) dragged.toolIds else listOf(dragged.toolId)
        val targetTools = if (target.isFolder) target.toolIds else listOf(target.toolId)
        val mergedTools = (targetTools + draggedTools).distinct()
        val newFolder = if (target.isFolder) {
            target.copy(toolIds = mergedTools)
        } else {
            HomeGridItem(
                id = "folder_${java.util.UUID.randomUUID()}",
                isFolder = true,
                folderName = "文件夹",
                toolIds = mergedTools
            )
        }
        current[targetIndex] = newFolder
        current.removeAt(draggedIndex)
        persistHomeState(current, _settings.value.stashedTools)
    }

    fun removeFromFolder(folderId: String, toolId: String) {
        val current = _settings.value.homeItems.toMutableList()
        val fIdx = current.indexOfFirst { it.id == folderId && it.isFolder }
        if (fIdx < 0) return
        val folder = current[fIdx]
        val remaining = folder.toolIds.filterNot { it == toolId }
        if (remaining.size == folder.toolIds.size) return
        when {
            remaining.isEmpty() -> current.removeAt(fIdx)
            remaining.size == 1 -> {
                val lastTool = remaining.first()
                current[fIdx] = HomeGridItem(id = "tool:$lastTool", isFolder = false, toolId = lastTool)
            }
            else -> current[fIdx] = folder.copy(toolIds = remaining)
        }
        val insertIdx = (fIdx + 1).coerceAtMost(current.size)
        current.add(insertIdx, HomeGridItem(id = "tool:$toolId", isFolder = false, toolId = toolId))
        persistHomeState(current, _settings.value.stashedTools)
    }

    fun stashHomeItem(itemId: String) {
        val current = _settings.value.homeItems.toMutableList()
        val idx = current.indexOfFirst { it.id == itemId }
        if (idx < 0) return
        val item = current.removeAt(idx)
        val toStash = if (item.isFolder) item.toolIds else listOf(item.toolId)
        val nextStashed = (_settings.value.stashedTools + toStash).distinct()
        persistHomeState(current, nextStashed)
    }

    fun stashToolFromFolder(folderId: String, toolId: String) {
        val current = _settings.value.homeItems.toMutableList()
        val fIdx = current.indexOfFirst { it.id == folderId && it.isFolder }
        if (fIdx < 0) return
        val folder = current[fIdx]
        val remaining = folder.toolIds.filterNot { it == toolId }
        when {
            remaining.isEmpty() -> current.removeAt(fIdx)
            remaining.size == 1 -> {
                val lastTool = remaining.first()
                current[fIdx] = HomeGridItem(id = "tool:$lastTool", isFolder = false, toolId = lastTool)
            }
            else -> current[fIdx] = folder.copy(toolIds = remaining)
        }
        val nextStashed = (_settings.value.stashedTools + toolId).distinct()
        persistHomeState(current, nextStashed)
    }

    fun unstashTool(toolId: String) {
        val nextStashed = _settings.value.stashedTools.filterNot { it == toolId }
        val current = _settings.value.homeItems.toMutableList()
        val alreadyOnHome = current.any { (!it.isFolder && it.toolId == toolId) || (it.isFolder && toolId in it.toolIds) }
        if (!alreadyOnHome && toolId in ALL_TOOL_IDS) {
            current.add(HomeGridItem(id = "tool:$toolId", isFolder = false, toolId = toolId))
        }
        persistHomeState(current, nextStashed)
    }

    fun updateItemCustomization(itemKey: String, customName: String, iconType: String, iconValue: String) {
        val cleanName = customName.trim()
        val cur = _settings.value.toolCustomizations.toMutableMap()
        if (itemKey.startsWith("folder_")) {
            val items = _settings.value.homeItems.map {
                if (it.id == itemKey) it.copy(folderName = cleanName.ifBlank { "文件夹" }) else it
            }
            persistHomeState(items, _settings.value.stashedTools)
        }
        if (cleanName.isEmpty() && iconType == "default") {
            cur.remove(itemKey)
        } else {
            cur[itemKey] = ToolCustomization(customName = cleanName, iconType = iconType, iconValue = iconValue)
        }
        val obj = org.json.JSONObject()
        cur.forEach { (k, v) ->
            obj.put(k, org.json.JSONObject().apply {
                put("customName", v.customName)
                put("iconType", v.iconType)
                put("iconValue", v.iconValue)
            })
        }
        prefs.edit().putString(KEY_TOOL_CUSTOMS, obj.toString()).apply()
        _settings.value = _settings.value.copy(toolCustomizations = cur)
    }

    fun saveCustomToolIconImage(itemKey: String, uri: Uri): String? {
        return runCatching {
            val dir = File(context.filesDir, "tool_icons").apply { mkdirs() }
            val safeName = itemKey.replace(Regex("[^A-Za-z0-9_-]"), "_") + ".jpg"
            val dest = File(dir, safeName)
            context.contentResolver.openInputStream(uri)?.use { inp ->
                val bmp = android.graphics.BitmapFactory.decodeStream(inp) ?: return null
                val maxSide = 256
                val scale = minOf(maxSide.toFloat() / bmp.width, maxSide.toFloat() / bmp.height, 1f)
                val outBmp = if (scale < 1f) {
                    android.graphics.Bitmap.createScaledBitmap(bmp, (bmp.width * scale).toInt().coerceAtLeast(1), (bmp.height * scale).toInt().coerceAtLeast(1), true)
                } else bmp
                java.io.FileOutputStream(dest).use { fos ->
                    outBmp.compress(android.graphics.Bitmap.CompressFormat.JPEG, 90, fos)
                }
                if (outBmp !== bmp) outBmp.recycle()
                bmp.recycle()
            } ?: return null
            dest.absolutePath
        }.getOrNull()
    }

    fun setHomeColumns(columns: Int) {
        val clamped = columns.coerceIn(1, 4)
        prefs.edit().putInt(KEY_HOME_COLUMNS, clamped).apply()
        _settings.value = _settings.value.copy(homeColumns = clamped)
    }

    fun setBackgroundBlur(blurDp: Float) {
        val clamped = blurDp.coerceIn(0f, 30f)
        prefs.edit().putFloat(KEY_BG_BLUR, clamped).apply()
        _settings.value = _settings.value.copy(backgroundBlurDp = clamped)
    }

    fun saveBackgroundImage(uri: Uri): Boolean {
        return runCatching {
            var extractedSeed: Int? = null
            context.contentResolver.openInputStream(uri)?.use { input ->
                val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                val bytes = input.readBytes()
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, boundsOpts)

                var sampleSize = 1
                val maxDim = 1600
                while (boundsOpts.outWidth / sampleSize > maxDim || boundsOpts.outHeight / sampleSize > maxDim) {
                    sampleSize *= 2
                }

                val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
                val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOpts)
                    ?: return false

                extractedSeed = extractDominantSeed(bitmap)

                FileOutputStream(bgFile).use { out ->
                    bitmap.compress(Bitmap.CompressFormat.JPEG, 88, out)
                }
                bitmap.recycle()
            } ?: return false

            val nextVersion = _settings.value.backgroundVersion + 1
            val editor = prefs.edit()
                .putBoolean(KEY_HAS_BG, true)
                .putInt(KEY_BG_VERSION, nextVersion)
            if (extractedSeed != null) {
                editor.putInt(KEY_WALLPAPER_SEED, extractedSeed!!)
            }
            editor.apply()

            _settings.value = _settings.value.copy(
                backgroundImagePath = bgFile.absolutePath,
                backgroundVersion = nextVersion,
                wallpaperSeedColor = extractedSeed
            )
            true
        }.getOrDefault(false)
    }

    fun clearBackgroundImage() {
        if (bgFile.exists()) {
            bgFile.delete()
        }
        val nextVersion = _settings.value.backgroundVersion + 1
        prefs.edit()
            .putBoolean(KEY_HAS_BG, false)
            .putInt(KEY_BG_VERSION, nextVersion)
            .remove(KEY_WALLPAPER_SEED)
            .apply()
        _settings.value = _settings.value.copy(
            backgroundImagePath = null,
            backgroundVersion = nextVersion,
            wallpaperSeedColor = null
        )
    }

    private fun extractDominantSeedFromFile(path: String): Int? {
        return runCatching {
            val bmp = BitmapFactory.decodeFile(path) ?: return null
            extractDominantSeed(bmp).also { bmp.recycle() }
        }.getOrNull()
    }

    private fun extractDominantSeed(bitmap: Bitmap): Int {
        val scaled = Bitmap.createScaledBitmap(bitmap, 24, 24, true)
        val hsv = FloatArray(3)
        var bestScore = -1f
        var bestColor = Color.rgb(57, 91, 169)

        for (y in 0 until scaled.height) {
            for (x in 0 until scaled.width) {
                val pixel = scaled.getPixel(x, y)
                Color.colorToHSV(pixel, hsv)
                val sat = hsv[1]
                val value = hsv[2]
                // Prefer vibrant mid-brightness colors
                if (value in 0.20f..0.95f) {
                    val score = sat * 2f + (1f - kotlin.math.abs(value - 0.55f))
                    if (score > bestScore) {
                        bestScore = score
                        bestColor = pixel
                    }
                }
            }
        }
        if (scaled != bitmap) scaled.recycle()
        return bestColor
    }

    fun setOutputRoot(uri: Uri, label: String) {
        prefs.edit()
            .putString(KEY_OUTPUT_ROOT_URI, uri.toString())
            .putString(KEY_OUTPUT_ROOT_LABEL, label)
            .apply()
        _settings.value = _settings.value.copy(outputRootUri = uri.toString(), outputRootLabel = label)
    }

    fun resetOutputRoot() {
        prefs.edit()
            .remove(KEY_OUTPUT_ROOT_URI)
            .putString(KEY_OUTPUT_ROOT_LABEL, "Download/Jools")
            .apply()
        _settings.value = _settings.value.copy(outputRootUri = null, outputRootLabel = "Download/Jools")
    }

    private companion object {
        const val KEY_THEME_MODE = "theme_mode"
        const val KEY_UI_STYLE = "ui_style"
        const val KEY_M3_COLOR_SOURCE = "m3_color_source"
        const val KEY_GLASS_OPACITY = "glass_opacity"
        const val KEY_LINE_NUMBERS = "default_line_numbers"
        const val KEY_SOFT_WRAP = "default_soft_wrap"
        const val KEY_HOME_COLUMNS = "home_columns"
        val ALL_TOOL_IDS = listOf("tvbox", "novel_reader", "browser", "qr", "file_processor", "downloader", "base64", "ssh", "pushgit")
        const val KEY_TOOL_ORDER = "tool_order"
        const val KEY_HOME_ITEMS = "home_items_json_v1"
        const val KEY_STASHED_TOOLS = "stashed_tools_json_v1"
        const val KEY_TOOL_CUSTOMS = "tool_customs_json_v1"
        const val KEY_OUTPUT_ROOT_URI = "output_root_uri"
        const val KEY_OUTPUT_ROOT_LABEL = "output_root_label"
        const val KEY_HAS_BG = "has_custom_bg"
        const val KEY_BG_BLUR = "custom_bg_blur"
        const val KEY_BG_VERSION = "custom_bg_version"
        const val KEY_WALLPAPER_SEED = "wallpaper_seed_color"
    }
}
