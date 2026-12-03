package com.jaben.tools.tools.format

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.Presentation
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import com.jaben.tools.data.AppLogManager
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.coroutines.coroutineContext
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

enum class MediaCategory(val label: String, val pickerMime: String) {
    IMAGE("图片", "image/*"),
    VIDEO("视频", "video/*"),
    AUDIO("音频", "audio/*")
}

enum class TargetFormat(
    val id: String,
    val label: String,
    val ext: String,
    val mime: String,
    val category: MediaCategory,
    val desc: String
) {
    // Image (10 formats)
    IMG_JPG("img_jpg", "JPG", "jpg", "image/jpeg", MediaCategory.IMAGE, "通用压缩"),
    IMG_PNG("img_png", "PNG", "png", "image/png", MediaCategory.IMAGE, "无损透明"),
    IMG_WEBP_LOSSY("img_webp_lossy", "WebP 有损", "webp", "image/webp", MediaCategory.IMAGE, "高压缩比"),
    IMG_WEBP_LOSSLESS("img_webp_lossless", "WebP 无损", "webp", "image/webp", MediaCategory.IMAGE, "无损小体积"),
    IMG_BMP("img_bmp", "BMP", "bmp", "image/bmp", MediaCategory.IMAGE, "位图无压缩"),
    IMG_ICO("img_ico", "ICO", "ico", "image/x-icon", MediaCategory.IMAGE, "网页/桌面图标"),
    IMG_GIF("img_gif", "GIF", "gif", "image/gif", MediaCategory.IMAGE, "256色兼容"),
    IMG_TIFF("img_tiff", "TIFF", "tif", "image/tiff", MediaCategory.IMAGE, "印刷归档"),
    IMG_TGA("img_tga", "TGA", "tga", "image/x-tga", MediaCategory.IMAGE, "游戏贴图"),
    IMG_PPM("img_ppm", "PPM", "ppm", "image/x-portable-pixmap", MediaCategory.IMAGE, "RGB原始图"),

    // Video (11 formats)
    VID_MP4_H264("vid_mp4_h264", "MP4 (H.264)", "mp4", "video/mp4", MediaCategory.VIDEO, "全平台兼容"),
    VID_MP4_HEVC("vid_mp4_hevc", "MP4 (HEVC)", "mp4", "video/mp4", MediaCategory.VIDEO, "H.265高压缩"),
    VID_MKV("vid_mkv", "MKV", "mkv", "video/x-matroska", MediaCategory.VIDEO, "Matroska 通用封装"),
    VID_AVI("vid_avi", "AVI", "avi", "video/x-msvideo", MediaCategory.VIDEO, "RIFF 经典格式"),
    VID_FLV("vid_flv", "FLV", "flv", "video/x-flv", MediaCategory.VIDEO, "流媒体封装"),
    VID_TS("vid_ts", "TS", "ts", "video/mp2t", MediaCategory.VIDEO, "MPEG-TS 传输流"),
    VID_MOV("vid_mov", "MOV", "mov", "video/quicktime", MediaCategory.VIDEO, "苹果生态封装"),
    VID_3GP("vid_3gp", "3GP", "3gp", "video/3gpp", MediaCategory.VIDEO, "移动兼容格式"),
    VID_GIF("vid_gif", "GIF 动图", "gif", "image/gif", MediaCategory.VIDEO, "表情/动图"),
    VID_TO_M4A("vid_to_m4a", "提取 M4A", "m4a", "audio/mp4", MediaCategory.VIDEO, "提取AAC音轨"),
    VID_TO_WAV("vid_to_wav", "提取 WAV", "wav", "audio/wav", MediaCategory.VIDEO, "提取无损音轨"),

    // Audio (7 formats)
    AUD_M4A("aud_m4a", "M4A (AAC)", "m4a", "audio/mp4", MediaCategory.AUDIO, "主流高效"),
    AUD_AAC("aud_aac", "AAC", "aac", "audio/aac", MediaCategory.AUDIO, "标准音频流"),
    AUD_WAV("aud_wav", "WAV", "wav", "audio/wav", MediaCategory.AUDIO, "无损音质"),
    AUD_AIFF("aud_aiff", "AIFF", "aiff", "audio/aiff", MediaCategory.AUDIO, "苹果无损"),
    AUD_OGG("aud_ogg", "OGG (Opus)", "ogg", "audio/ogg", MediaCategory.AUDIO, "高音质低码率"),
    AUD_3GP("aud_3gp", "3GP (AMR)", "3gp", "audio/3gpp", MediaCategory.AUDIO, "语音极简"),
    AUD_PCM("aud_pcm", "PCM", "pcm", "application/octet-stream", MediaCategory.AUDIO, "无压缩音频")
}

data class SourceMediaInfo(
    val uri: Uri,
    val displayName: String,
    val sizeBytes: Long,
    val detailText: String,
    val width: Int = 0,
    val height: Int = 0,
    val durationMs: Long = 0L
)

data class ConversionResult(
    val tempFile: File,
    val outputName: String,
    val format: TargetFormat,
    val outputSizeBytes: Long
)

object FormatFactoryEngine {

    fun clearCache(context: Context) {
        runCatching { File(context.cacheDir, "format_factory_out").deleteRecursively() }
    }

    fun detectMediaCategory(context: Context, uri: Uri): MediaCategory {
        val mime = runCatching { context.contentResolver.getType(uri) }.getOrNull().orEmpty().lowercase()
        if (mime.startsWith("image/")) return MediaCategory.IMAGE
        if (mime.startsWith("video/")) return MediaCategory.VIDEO
        if (mime.startsWith("audio/")) return MediaCategory.AUDIO

        var name = if (uri.scheme == "file") {
            uri.path?.let { File(it).name } ?: uri.lastPathSegment.orEmpty()
        } else {
            uri.lastPathSegment.orEmpty()
        }
        if (uri.scheme != "file") runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) name = c.getString(idx) ?: name
                }
            }
        }
        val ext = name.substringAfterLast('.', "").lowercase()
        if (ext in setOf("jpg", "jpeg", "png", "webp", "heic", "heif", "bmp", "gif", "avif", "tiff", "tif")) {
            return MediaCategory.IMAGE
        }
        if (ext in setOf("mp4", "mkv", "mov", "avi", "webm", "flv", "ts", "m4v", "3gp", "wmv", "rmvb", "mpeg", "mpg")) {
            return MediaCategory.VIDEO
        }
        if (ext in setOf("mp3", "aac", "m4a", "wav", "flac", "ogg", "opus", "wma", "amr", "aiff")) {
            return MediaCategory.AUDIO
        }
        val hasVideo = runCatching {
            val mmr = MediaMetadataRetriever()
            mmr.setDataSource(context, uri)
            val v = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_VIDEO)
            val a = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO)
            mmr.release()
            when {
                v.equals("yes", ignoreCase = true) -> MediaCategory.VIDEO
                a.equals("yes", ignoreCase = true) -> MediaCategory.AUDIO
                else -> null
            }
        }.getOrNull()
        return hasVideo ?: MediaCategory.IMAGE
    }

    fun inspectSource(context: Context, uri: Uri, category: MediaCategory): SourceMediaInfo {
        var name = "未命名文件"
        var size = -1L
        if (uri.scheme == "file") {
            val f = uri.path?.let { File(it) }
            if (f != null) {
                if (f.name.isNotBlank()) name = f.name
                if (f.exists()) size = f.length()
            }
        } else {
            runCatching {
                context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                        if (nameIdx >= 0) name = cursor.getString(nameIdx) ?: name
                        if (sizeIdx >= 0) size = cursor.getLong(sizeIdx)
                    }
                }
            }
        }
        if (name == "未命名文件") {
            uri.lastPathSegment?.takeIf { it.isNotBlank() }?.let { name = it }
        }
        var imgW = 0
        var imgH = 0
        var durMsOut = 0L
        val detail = when (category) {
            MediaCategory.IMAGE -> {
                runCatching {
                    val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
                    if (opts.outWidth > 0 && opts.outHeight > 0) {
                        imgW = opts.outWidth
                        imgH = opts.outHeight
                        "${imgW} × ${imgH}"
                    } else "图片文件"
                }.getOrDefault("图片文件")
            }
            MediaCategory.VIDEO, MediaCategory.AUDIO -> {
                runCatching {
                    val mmr = MediaMetadataRetriever()
                    mmr.setDataSource(context, uri)
                    val durMs = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
                    val w = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
                    val h = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
                    mmr.release()
                    durMsOut = durMs
                    if (category == MediaCategory.VIDEO && w > 0 && h > 0) {
                        imgW = w
                        imgH = h
                    }
                    val sec = durMs / 1000
                    val durStr = if (sec >= 60) "${sec / 60}分${sec % 60}秒" else "${sec}秒"
                    if (category == MediaCategory.VIDEO && w > 0 && h > 0) "${w}×${h} · $durStr" else "时长 $durStr"
                }.getOrDefault(if (category == MediaCategory.VIDEO) "视频文件" else "音频文件")
            }
        }
        return SourceMediaInfo(uri = uri, displayName = name, sizeBytes = size, detailText = detail, width = imgW, height = imgH, durationMs = durMsOut)
    }

    fun estimateImageOutputBytes(
        width: Int,
        height: Int,
        target: TargetFormat,
        quality: Int
    ): Long {
        val w = width.coerceAtLeast(1)
        val h = height.coerceAtLeast(1)
        val pixels = w.toLong() * h.toLong()
        return when (target) {
            TargetFormat.IMG_BMP -> 54L + (((w * 3L + 3L) / 4L) * 4L) * h
            TargetFormat.IMG_TGA -> 18L + pixels * 4L
            TargetFormat.IMG_TIFF -> 142L + pixels * 4L
            TargetFormat.IMG_PPM -> 16L + pixels * 3L
            TargetFormat.IMG_ICO -> {
                val ratio = min(256.0 / w, 256.0 / h).coerceAtMost(1.0)
                val iw = max(1, (w * ratio).roundToInt())
                val ih = max(1, (h * ratio).roundToInt())
                (iw.toLong() * ih * 1.1).toLong().coerceAtLeast(1024L)
            }
            TargetFormat.IMG_PNG -> (pixels * 1.35).toLong().coerceAtLeast(2048L)
            TargetFormat.IMG_WEBP_LOSSLESS -> (pixels * 1.05).toLong().coerceAtLeast(1536L)
            TargetFormat.IMG_GIF -> (pixels * 0.45).toLong().coerceAtLeast(1024L)
            TargetFormat.IMG_JPG -> {
                val bpp = 0.08 + (quality.coerceIn(10, 100) / 100.0).let { it * it } * 0.55
                (pixels * bpp).toLong().coerceAtLeast(2048L)
            }
            TargetFormat.IMG_WEBP_LOSSY -> {
                val bpp = 0.05 + (quality.coerceIn(10, 100) / 100.0).let { it * it } * 0.40
                (pixels * bpp).toLong().coerceAtLeast(1536L)
            }
            else -> 0L
        }
    }

    suspend fun convert(
        context: Context,
        source: SourceMediaInfo,
        target: TargetFormat,
        imageQuality: Int = 90,
        imageScalePercent: Int = 100,
        targetWidth: Int = 0,
        targetHeight: Int = 0,
        videoMaxHeight: Int = 0, // 0 = original
        audioBitrateKbps: Int = 192,
        gifMaxDimension: Int = 480,
        gifAspectRatio: String = "original",
        gifFps: Int = 12,
        gifQuality: String = "high",
        gifStartSec: Float = 0f,
        gifDurationSec: Int = 10,
        gifSpeed: Float = 1.0f,
        onProgress: (Float) -> Unit
    ): ConversionResult {
        val outDir = File(context.cacheDir, "format_factory_out").apply { mkdirs() }
        // Clean previous temp files
        outDir.listFiles()?.forEach { runCatching { it.delete() } }

        val baseName = source.displayName.substringBeforeLast(".").ifBlank { "converted" }
        val outputName = "${baseName}_${System.currentTimeMillis() % 10000}.${target.ext}"
        val outFile = File(outDir, outputName)

        AppLogManager.log("FORMAT", "开始转换: ${source.displayName} -> ${target.label}")

        when (target.category) {
            MediaCategory.IMAGE -> convertImage(
                context, source.uri, target, outFile, imageQuality, imageScalePercent, targetWidth, targetHeight, onProgress
            )
            MediaCategory.VIDEO -> when (target) {
                TargetFormat.VID_GIF -> convertVideoToGif(
                    context = context,
                    uri = source.uri,
                    outFile = outFile,
                    maxDimension = gifMaxDimension,
                    aspectRatio = gifAspectRatio,
                    fps = gifFps,
                    quality = gifQuality,
                    startSec = gifStartSec,
                    durationSec = gifDurationSec,
                    speed = gifSpeed,
                    onProgress = onProgress
                )
                TargetFormat.VID_TO_M4A -> convertAudio(context, source.uri, TargetFormat.AUD_M4A, outFile, audioBitrateKbps, onProgress)
                TargetFormat.VID_TO_WAV -> convertAudio(context, source.uri, TargetFormat.AUD_WAV, outFile, audioBitrateKbps, onProgress)
                TargetFormat.VID_MKV, TargetFormat.VID_AVI, TargetFormat.VID_FLV, TargetFormat.VID_TS, TargetFormat.VID_3GP -> {
                    val tempMp4 = File(outDir, "tmp_h264_${System.currentTimeMillis()}.mp4")
                    try {
                        convertVideoWithMedia3(context, source.uri, TargetFormat.VID_MP4_H264, tempMp4, videoMaxHeight) { p ->
                            onProgress(p * 0.75f)
                        }
                        withContext(Dispatchers.IO) {
                            when (target) {
                                TargetFormat.VID_MKV -> VideoContainerMuxer.remuxMp4ToMkv(tempMp4, outFile) { p -> onProgress(0.75f + p * 0.25f) }
                                TargetFormat.VID_AVI -> VideoContainerMuxer.remuxMp4ToAvi(tempMp4, outFile) { p -> onProgress(0.75f + p * 0.25f) }
                                TargetFormat.VID_FLV -> VideoContainerMuxer.remuxMp4ToFlv(tempMp4, outFile) { p -> onProgress(0.75f + p * 0.25f) }
                                TargetFormat.VID_TS -> VideoContainerMuxer.remuxMp4ToTs(tempMp4, outFile) { p -> onProgress(0.75f + p * 0.25f) }
                                TargetFormat.VID_3GP -> {
                                    VideoContainerMuxer.remuxMp4To3gp(tempMp4, outFile)
                                    onProgress(1f)
                                }
                                else -> {}
                            }
                        }
                    } finally {
                        runCatching { tempMp4.delete() }
                    }
                }
                else -> convertVideoWithMedia3(context, source.uri, target, outFile, videoMaxHeight, onProgress)
            }
            MediaCategory.AUDIO -> convertAudio(context, source.uri, target, outFile, audioBitrateKbps, onProgress)
        }

        if (!outFile.exists() || outFile.length() == 0L) {
            throw IllegalStateException("输出文件为空，转换失败")
        }

        AppLogManager.log("FORMAT", "转换完成: $outputName (${outFile.length()} bytes)")
        return ConversionResult(
            tempFile = outFile,
            outputName = outputName,
            format = target,
            outputSizeBytes = outFile.length()
        )
    }

    fun saveToGalleryOrDownloads(context: Context, result: ConversionResult): Uri? {
        val subFolder = when {
            result.format.mime.startsWith("image/") -> com.jaben.tools.data.OutputStorageHelper.SUB_PICTURES
            result.format.mime.startsWith("video/") -> com.jaben.tools.data.OutputStorageHelper.SUB_VIDEOS
            else -> com.jaben.tools.data.OutputStorageHelper.SUB_SOUNDS
        }
        return com.jaben.tools.data.OutputStorageHelper.saveFile(
            context = context,
            subFolder = subFolder,
            fileName = result.outputName,
            mimeType = result.format.mime,
            sourceFile = result.tempFile
        )
    }

    // ==================== IMAGE ENGINE ====================

    private suspend fun convertImage(
        context: Context,
        uri: Uri,
        target: TargetFormat,
        outFile: File,
        quality: Int,
        scalePercent: Int,
        targetWidth: Int,
        targetHeight: Int,
        onProgress: (Float) -> Unit
    ) = withContext(Dispatchers.IO) {
        onProgress(0.15f)
        var bitmap = decodeSoftwareBitmap(context, uri)
            ?: throw IllegalArgumentException("无法解码该图片格式")

        val finalW = when {
            targetWidth > 0 -> targetWidth.coerceIn(1, 16384)
            scalePercent in 10..99 -> max(1, (bitmap.width * scalePercent / 100f).roundToInt())
            else -> bitmap.width
        }
        val finalH = when {
            targetHeight > 0 -> targetHeight.coerceIn(1, 16384)
            scalePercent in 10..99 -> max(1, (bitmap.height * scalePercent / 100f).roundToInt())
            else -> bitmap.height
        }
        if (finalW != bitmap.width || finalH != bitmap.height) {
            val scaled = Bitmap.createScaledBitmap(bitmap, finalW, finalH, true)
            if (scaled != bitmap) bitmap.recycle()
            bitmap = scaled
        }

        onProgress(0.45f)

        try {
            FileOutputStream(outFile).use { fos ->
                when (target) {
                    TargetFormat.IMG_JPG -> bitmap.compress(Bitmap.CompressFormat.JPEG, quality.coerceIn(10, 100), fos)
                    TargetFormat.IMG_PNG -> bitmap.compress(Bitmap.CompressFormat.PNG, 100, fos)
                    TargetFormat.IMG_WEBP_LOSSY -> {
                        val fmt = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                            Bitmap.CompressFormat.WEBP_LOSSY
                        } else {
                            @Suppress("DEPRECATION") Bitmap.CompressFormat.WEBP
                        }
                        bitmap.compress(fmt, quality.coerceIn(10, 100), fos)
                    }
                    TargetFormat.IMG_WEBP_LOSSLESS -> {
                        val fmt = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                            Bitmap.CompressFormat.WEBP_LOSSLESS
                        } else {
                            @Suppress("DEPRECATION") Bitmap.CompressFormat.WEBP
                        }
                        bitmap.compress(fmt, 100, fos)
                    }
                    TargetFormat.IMG_BMP -> writeBmp(bitmap, fos)
                    TargetFormat.IMG_ICO -> writeIco(bitmap, fos)
                    TargetFormat.IMG_GIF -> writeGif89a(listOf(bitmap), 0, fos)
                    TargetFormat.IMG_TIFF -> writeTiff(bitmap, fos)
                    TargetFormat.IMG_TGA -> writeTga(bitmap, fos)
                    TargetFormat.IMG_PPM -> writePpm(bitmap, fos)
                    else -> throw IllegalArgumentException("不支持的图片格式")
                }
            }
        } finally {
            if (!bitmap.isRecycled) bitmap.recycle()
        }
        onProgress(1f)
    }

    private fun decodeSoftwareBitmap(context: Context, uri: Uri): Bitmap? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val source = ImageDecoder.createSource(context.contentResolver, uri)
            ImageDecoder.decodeBitmap(source) { decoder, _, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                decoder.isMutableRequired = true
            }
        } else {
            context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it)?.copy(Bitmap.Config.ARGB_8888, true)
            }
        }
    }

    private fun writeBmp(bitmap: Bitmap, out: OutputStream) {
        val w = bitmap.width
        val h = bitmap.height
        val pixels = IntArray(w * h)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
        val rowPad = (4 - (w * 3) % 4) % 4
        val rowStride = w * 3 + rowPad
        val imgSize = rowStride * h
        val fileSize = 54 + imgSize

        val header = ByteBuffer.allocate(54).order(ByteOrder.LITTLE_ENDIAN).apply {
            put('B'.code.toByte()); put('M'.code.toByte())
            putInt(fileSize)
            putInt(0)
            putInt(54)
            putInt(40)
            putInt(w)
            putInt(h)
            putShort(1)
            putShort(24)
            putInt(0)
            putInt(imgSize)
            putInt(2835)
            putInt(2835)
            putInt(0)
            putInt(0)
        }
        out.write(header.array())
        val rowBuf = ByteArray(rowStride)
        for (y in h - 1 downTo 0) {
            var idx = 0
            val rowOffset = y * w
            for (x in 0 until w) {
                val c = pixels[rowOffset + x]
                rowBuf[idx++] = (c and 0xFF).toByte()        // B
                rowBuf[idx++] = ((c shr 8) and 0xFF).toByte() // G
                rowBuf[idx++] = ((c shr 16) and 0xFF).toByte()// R
            }
            for (p in 0 until rowPad) rowBuf[idx++] = 0
            out.write(rowBuf)
        }
    }

    private fun writeIco(bitmap: Bitmap, out: OutputStream) {
        val maxDim = 256
        val ratio = min(maxDim.toFloat() / bitmap.width, maxDim.toFloat() / bitmap.height).coerceAtMost(1f)
        val w = max(1, (bitmap.width * ratio).roundToInt())
        val h = max(1, (bitmap.height * ratio).roundToInt())
        val iconBmp = if (w != bitmap.width || h != bitmap.height) {
            Bitmap.createScaledBitmap(bitmap, w, h, true)
        } else bitmap

        val pngBytes = ByteArrayOutputStream().use { baos ->
            iconBmp.compress(Bitmap.CompressFormat.PNG, 100, baos)
            baos.toByteArray()
        }
        if (iconBmp != bitmap) iconBmp.recycle()

        val header = ByteBuffer.allocate(22).order(ByteOrder.LITTLE_ENDIAN).apply {
            putShort(0) // Reserved
            putShort(1) // ICO type
            putShort(1) // 1 image
            put(if (w >= 256) 0 else w.toByte())
            put(if (h >= 256) 0 else h.toByte())
            put(0) // palette
            put(0) // reserved
            putShort(1) // planes
            putShort(32) // bpp
            putInt(pngBytes.size)
            putInt(22) // offset
        }
        out.write(header.array())
        out.write(pngBytes)
    }

    private fun writeTga(bitmap: Bitmap, out: OutputStream) {
        val w = bitmap.width
        val h = bitmap.height
        val pixels = IntArray(w * h)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)

        val header = ByteBuffer.allocate(18).order(ByteOrder.LITTLE_ENDIAN).apply {
            put(0); put(0); put(2) // Uncompressed true-color
            putShort(0); putShort(0); put(0)
            putShort(0); putShort(0)
            putShort(w.toShort()); putShort(h.toShort())
            put(32) // BGRA 32-bit
            put(0x28.toByte()) // Top-left origin + 8 alpha bits
        }
        out.write(header.array())
        val rowBuf = ByteArray(w * 4)
        for (y in 0 until h) {
            var idx = 0
            val off = y * w
            for (x in 0 until w) {
                val c = pixels[off + x]
                rowBuf[idx++] = (c and 0xFF).toByte()
                rowBuf[idx++] = ((c shr 8) and 0xFF).toByte()
                rowBuf[idx++] = ((c shr 16) and 0xFF).toByte()
                rowBuf[idx++] = ((c ushr 24) and 0xFF).toByte()
            }
            out.write(rowBuf)
        }
    }

    private fun writePpm(bitmap: Bitmap, out: OutputStream) {
        val w = bitmap.width
        val h = bitmap.height
        val pixels = IntArray(w * h)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
        out.write("P6\n$w $h\n255\n".toByteArray(Charsets.US_ASCII))
        val rowBuf = ByteArray(w * 3)
        for (y in 0 until h) {
            var idx = 0
            val off = y * w
            for (x in 0 until w) {
                val c = pixels[off + x]
                rowBuf[idx++] = ((c shr 16) and 0xFF).toByte()
                rowBuf[idx++] = ((c shr 8) and 0xFF).toByte()
                rowBuf[idx++] = (c and 0xFF).toByte()
            }
            out.write(rowBuf)
        }
    }

    private fun writeTiff(bitmap: Bitmap, out: OutputStream) {
        val w = bitmap.width
        val h = bitmap.height
        val pixels = IntArray(w * h)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
        val stripSize = w * h * 4
        val ifdOffset = 8 + stripSize

        // Little-endian TIFF header
        val hdr = ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN).apply {
            put('I'.code.toByte()); put('I'.code.toByte())
            putShort(42)
            putInt(ifdOffset)
        }
        out.write(hdr.array())

        val rowBuf = ByteArray(w * 4)
        for (y in 0 until h) {
            var idx = 0
            val off = y * w
            for (x in 0 until w) {
                val c = pixels[off + x]
                rowBuf[idx++] = ((c shr 16) and 0xFF).toByte() // R
                rowBuf[idx++] = ((c shr 8) and 0xFF).toByte()  // G
                rowBuf[idx++] = (c and 0xFF).toByte()          // B
                rowBuf[idx++] = ((c ushr 24) and 0xFF).toByte()// A
            }
            out.write(rowBuf)
        }

        // Extra values area after IFD: BitsPerSample (4 shorts = 8 bytes)
        val extraOffset = ifdOffset + 2 + 10 * 12 + 4
        val ifd = ByteBuffer.allocate(2 + 10 * 12 + 4 + 8).order(ByteOrder.LITTLE_ENDIAN).apply {
            putShort(10) // 10 tags
            fun tag(id: Int, type: Int, count: Int, value: Int) {
                putShort(id.toShort()); putShort(type.toShort()); putInt(count); putInt(value)
            }
            tag(256, 4, 1, w)                 // ImageWidth
            tag(257, 4, 1, h)                 // ImageLength
            tag(258, 3, 4, extraOffset)       // BitsPerSample (8,8,8,8)
            tag(259, 3, 1, 1)                 // Compression = None
            tag(262, 3, 1, 2)                 // Photometric = RGB
            tag(273, 4, 1, 8)                 // StripOffsets
            tag(277, 3, 1, 4)                 // SamplesPerPixel = 4
            tag(278, 4, 1, h)                 // RowsPerStrip
            tag(279, 4, 1, stripSize)         // StripByteCounts
            tag(338, 3, 1, 2)                 // ExtraSamples = Unassociated alpha
            putInt(0)                         // Next IFD
            putShort(8); putShort(8); putShort(8); putShort(8)
        }
        out.write(ifd.array())
    }

    // ==================== GIF89a LZW ENCODER ====================

    private fun writeGif89a(
        frames: List<Bitmap>,
        delayCs: Int,
        out: OutputStream,
        maxColors: Int = 256,
        enableDither: Boolean = true,
        onEncodeProgress: ((Float) -> Unit)? = null
    ) {
        val first = frames.first()
        val w = first.width
        val h = first.height
        val colorLimit = maxColors.coerceIn(16, 256)

        // Build adaptive global palette via Median-Cut across sampled pixels from all frames
        val paletteColors = buildMedianCutPalette(frames, colorLimit)
        val actualColorCount = paletteColors.size.coerceIn(1, 256)
        val palR = IntArray(256)
        val palG = IntArray(256)
        val palB = IntArray(256)
        val paletteBytes = ByteArray(256 * 3)
        for (i in 0 until 256) {
            val c = if (i < actualColorCount) paletteColors[i] else 0
            val r = (c shr 16) and 0xFF
            val g = (c shr 8) and 0xFF
            val b = c and 0xFF
            palR[i] = r; palG[i] = g; palB[i] = b
            paletteBytes[i * 3] = r.toByte()
            paletteBytes[i * 3 + 1] = g.toByte()
            paletteBytes[i * 3 + 2] = b.toByte()
        }

        // Header + Logical Screen Descriptor
        out.write("GIF89a".toByteArray(Charsets.US_ASCII))
        val lsd = ByteBuffer.allocate(7).order(ByteOrder.LITTLE_ENDIAN).apply {
            putShort(w.toShort())
            putShort(h.toShort())
            put(0xF7.toByte()) // Global palette, 8-bit, 256 colors
            put(0)             // Background index
            put(0)             // Aspect ratio
        }
        out.write(lsd.array())
        out.write(paletteBytes)

        if (frames.size > 1) {
            // Netscape 2.0 looping block (infinite loop)
            out.write(byteArrayOf(
                0x21, 0xFF.toByte(), 0x0B,
                'N'.code.toByte(), 'E'.code.toByte(), 'T'.code.toByte(), 'S'.code.toByte(),
                'C'.code.toByte(), 'A'.code.toByte(), 'P'.code.toByte(), 'E'.code.toByte(),
                '2'.code.toByte(), '.'.code.toByte(), '0'.code.toByte(),
                0x03, 0x01, 0x00, 0x00, 0x00
            ))
        }

        val pixels = IntArray(w * h)
        val indexed = ByteArray(w * h)
        val lut = IntArray(32768) { -1 } // 5-5-5 RGB -> nearest palette index cache

        var curErrR = if (enableDither) IntArray(w + 2) else IntArray(0)
        var curErrG = if (enableDither) IntArray(w + 2) else IntArray(0)
        var curErrB = if (enableDither) IntArray(w + 2) else IntArray(0)
        var nxtErrR = if (enableDither) IntArray(w + 2) else IntArray(0)
        var nxtErrG = if (enableDither) IntArray(w + 2) else IntArray(0)
        var nxtErrB = if (enableDither) IntArray(w + 2) else IntArray(0)

        for ((frameIdx, bmp) in frames.withIndex()) {
            val frameBmp = if (bmp.width != w || bmp.height != h) {
                Bitmap.createScaledBitmap(bmp, w, h, true)
            } else bmp

            frameBmp.getPixels(pixels, 0, w, 0, 0, w, h)
            if (frameBmp != bmp) frameBmp.recycle()

            if (!enableDither) {
                for (i in pixels.indices) {
                    val c = pixels[i]
                    val r = (c shr 16) and 0xFF
                    val g = (c shr 8) and 0xFF
                    val b = c and 0xFF
                    indexed[i] = findNearestColor(r, g, b, palR, palG, palB, actualColorCount, lut).toByte()
                }
            } else {
                curErrR.fill(0); curErrG.fill(0); curErrB.fill(0)
                for (y in 0 until h) {
                    nxtErrR.fill(0); nxtErrG.fill(0); nxtErrB.fill(0)
                    val rowOff = y * w
                    for (x in 0 until w) {
                        val c = pixels[rowOff + x]
                        val r = (((c shr 16) and 0xFF) + (curErrR[x + 1] shr 4)).coerceIn(0, 255)
                        val g = (((c shr 8) and 0xFF) + (curErrG[x + 1] shr 4)).coerceIn(0, 255)
                        val b = ((c and 0xFF) + (curErrB[x + 1] shr 4)).coerceIn(0, 255)
                        val idx = findNearestColor(r, g, b, palR, palG, palB, actualColorCount, lut)
                        indexed[rowOff + x] = idx.toByte()

                        val er = (r - palR[idx]).coerceIn(-64, 64)
                        val eg = (g - palG[idx]).coerceIn(-64, 64)
                        val eb = (b - palB[idx]).coerceIn(-64, 64)

                        // Floyd-Steinberg diffusion (scaled by 16)
                        curErrR[x + 2] += er * 7; curErrG[x + 2] += eg * 7; curErrB[x + 2] += eb * 7
                        nxtErrR[x] += er * 3;     nxtErrG[x] += eg * 3;     nxtErrB[x] += eb * 3
                        nxtErrR[x + 1] += er * 5; nxtErrG[x + 1] += eg * 5; nxtErrB[x + 1] += eb * 5
                        nxtErrR[x + 2] += er;     nxtErrG[x + 2] += eg;     nxtErrB[x + 2] += eb
                    }
                    val tmpR = curErrR; curErrR = nxtErrR; nxtErrR = tmpR
                    val tmpG = curErrG; curErrG = nxtErrG; nxtErrG = tmpG
                    val tmpB = curErrB; curErrB = nxtErrB; nxtErrB = tmpB
                }
            }

            if (frames.size > 1) {
                val gce = ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN).apply {
                    put(0x21); put(0xF9.toByte()); put(0x04)
                    put(0x04) // Dispose: do not dispose
                    putShort(delayCs.toShort())
                    put(0); put(0)
                }
                out.write(gce.array())
            }

            val imgDesc = ByteBuffer.allocate(10).order(ByteOrder.LITTLE_ENDIAN).apply {
                put(0x2C)
                putShort(0); putShort(0)
                putShort(w.toShort()); putShort(h.toShort())
                put(0)
            }
            out.write(imgDesc.array())
            writeGifLzw(indexed, out)
            onEncodeProgress?.invoke((frameIdx + 1).toFloat() / frames.size)
        }
        out.write(0x3B) // GIF Trailer
    }

    private fun findNearestColor(
        r: Int, g: Int, b: Int,
        palR: IntArray, palG: IntArray, palB: IntArray,
        colorCount: Int,
        lut: IntArray
    ): Int {
        val key = ((r shr 3) shl 10) or ((g shr 3) shl 5) or (b shr 3)
        val cached = lut[key]
        if (cached >= 0) return cached
        var bestIdx = 0
        var bestDist = Int.MAX_VALUE
        for (i in 0 until colorCount) {
            val dr = r - palR[i]
            val dg = g - palG[i]
            val db = b - palB[i]
            val dist = dr * dr + dg * dg + db * db
            if (dist < bestDist) {
                bestDist = dist
                bestIdx = i
                if (dist == 0) break
            }
        }
        lut[key] = bestIdx
        return bestIdx
    }

    private fun buildMedianCutPalette(frames: List<Bitmap>, maxColors: Int): IntArray {
        val first = frames.first()
        val w = first.width
        val h = first.height
        val totalPixels = frames.size.toLong() * w * h
        val targetSamples = 24_000
        val step = max(1, (totalPixels / targetSamples).toInt())

        val sampleList = ArrayList<Int>(min(targetSamples + 512, totalPixels.toInt().coerceAtLeast(1)))
        val rowBuf = IntArray(w * h)
        var globalIdx = 0
        for (bmp in frames) {
            val bw = min(w, bmp.width)
            val bh = min(h, bmp.height)
            bmp.getPixels(rowBuf, 0, bw, 0, 0, bw, bh)
            val count = bw * bh
            var i = 0
            while (i < count) {
                if (globalIdx % step == 0) {
                    sampleList.add(rowBuf[i] and 0x00FFFFFF)
                }
                globalIdx++
                i++
            }
        }
        if (sampleList.isEmpty()) return IntArray(1) { 0 }

        val samples = sampleList.toIntArray()
        data class ColorBox(val start: Int, val end: Int) {
            var minR = 255; var maxR = 0
            var minG = 255; var maxG = 0
            var minB = 255; var maxB = 0
            init {
                for (i in start until end) {
                    val c = samples[i]
                    val r = (c shr 16) and 0xFF
                    val g = (c shr 8) and 0xFF
                    val b = c and 0xFF
                    if (r < minR) minR = r; if (r > maxR) maxR = r
                    if (g < minG) minG = g; if (g > maxG) maxG = g
                    if (b < minB) minB = b; if (b > maxB) maxB = b
                }
            }
            fun longestAxis(): Int {
                val rr = maxR - minR
                val gg = maxG - minG
                val bb = maxB - minB
                return when {
                    rr >= gg && rr >= bb -> 0
                    gg >= rr && gg >= bb -> 1
                    else -> 2
                }
            }
            fun maxRange(): Int = max(maxR - minR, max(maxG - minG, maxB - minB))
        }

        val boxes = ArrayList<ColorBox>(maxColors)
        boxes.add(ColorBox(0, samples.size))

        while (boxes.size < maxColors) {
            var splitIdx = -1
            var bestScore = 0
            for (i in boxes.indices) {
                val box = boxes[i]
                if (box.end - box.start > 1) {
                    val range = box.maxRange()
                    if (range > bestScore) {
                        bestScore = range
                        splitIdx = i
                    }
                }
            }
            if (splitIdx < 0 || bestScore == 0) break

            val box = boxes.removeAt(splitIdx)
            val axis = box.longestAxis()
            val slice = samples.copyOfRange(box.start, box.end).toTypedArray()
            slice.sortWith { a, b ->
                val va = when (axis) {
                    0 -> (a shr 16) and 0xFF
                    1 -> (a shr 8) and 0xFF
                    else -> a and 0xFF
                }
                val vb = when (axis) {
                    0 -> (b shr 16) and 0xFF
                    1 -> (b shr 8) and 0xFF
                    else -> b and 0xFF
                }
                va.compareTo(vb)
            }
            for (k in slice.indices) {
                samples[box.start + k] = slice[k]
            }
            val mid = (box.start + box.end) / 2
            boxes.add(ColorBox(box.start, mid))
            boxes.add(ColorBox(mid, box.end))
        }

        return IntArray(boxes.size) { idx ->
            val box = boxes[idx]
            var sumR = 0L; var sumG = 0L; var sumB = 0L
            val cnt = max(1, box.end - box.start)
            for (i in box.start until box.end) {
                val c = samples[i]
                sumR += (c shr 16) and 0xFF
                sumG += (c shr 8) and 0xFF
                sumB += c and 0xFF
            }
            ((sumR / cnt).toInt() shl 16) or ((sumG / cnt).toInt() shl 8) or (sumB / cnt).toInt()
        }
    }

    private fun writeGifLzw(indexed: ByteArray, out: OutputStream) {
        val minCodeSize = 8
        out.write(minCodeSize)

        val clearCode = 256
        val eofCode = 257
        var nextCode = 258
        var codeSize = 9
        val dict = HashMap<Int, Int>(4096)

        val blockBuf = ByteArray(256)
        var blockLen = 0
        var bitAccum = 0
        var bitCount = 0

        fun emitBits(code: Int, size: Int) {
            bitAccum = bitAccum or (code shl bitCount)
            bitCount += size
            while (bitCount >= 8) {
                blockBuf[blockLen++] = (bitAccum and 0xFF).toByte()
                bitAccum = bitAccum ushr 8
                bitCount -= 8
                if (blockLen == 255) {
                    out.write(255)
                    out.write(blockBuf, 0, 255)
                    blockLen = 0
                }
            }
        }

        emitBits(clearCode, codeSize)
        var prefix = indexed[0].toInt() and 0xFF

        for (i in 1 until indexed.size) {
            val k = indexed[i].toInt() and 0xFF
            val key = (prefix shl 8) or k
            val existing = dict[key]
            if (existing != null) {
                prefix = existing
            } else {
                emitBits(prefix, codeSize)
                if (nextCode < 4096) {
                    dict[key] = nextCode++
                    if (nextCode > (1 shl codeSize) && codeSize < 12) {
                        codeSize++
                    }
                } else {
                    emitBits(clearCode, codeSize)
                    dict.clear()
                    nextCode = 258
                    codeSize = 9
                }
                prefix = k
            }
        }
        emitBits(prefix, codeSize)
        emitBits(eofCode, codeSize)

        if (bitCount > 0) {
            blockBuf[blockLen++] = (bitAccum and 0xFF).toByte()
        }
        if (blockLen > 0) {
            out.write(blockLen)
            out.write(blockBuf, 0, blockLen)
        }
        out.write(0) // Block terminator
    }

    // ==================== VIDEO ENGINE ====================

    @OptIn(UnstableApi::class)
    private suspend fun convertVideoWithMedia3(
        context: Context,
        uri: Uri,
        target: TargetFormat,
        outFile: File,
        maxHeight: Int,
        onProgress: (Float) -> Unit
    ) {
        val videoMime = when (target) {
            TargetFormat.VID_MP4_HEVC -> MimeTypes.VIDEO_H265
            else -> MimeTypes.VIDEO_H264
        }

        val deferred = CompletableDeferred<Unit>()
        val transformer = withContext(Dispatchers.Main) {
            val effects = if (maxHeight > 0) {
                Effects(emptyList(), listOf(Presentation.createForHeight(maxHeight)))
            } else {
                Effects.EMPTY
            }
            val edited = EditedMediaItem.Builder(MediaItem.fromUri(uri))
                .setEffects(effects)
                .build()

            val t = Transformer.Builder(context)
                .setVideoMimeType(videoMime)
                .setAudioMimeType(MimeTypes.AUDIO_AAC)
                .addListener(object : Transformer.Listener {
                    override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                        deferred.complete(Unit)
                    }

                    override fun onError(
                        composition: Composition,
                        exportResult: ExportResult,
                        exportException: ExportException
                    ) {
                        deferred.completeExceptionally(exportException)
                    }
                })
                .build()
            t.start(edited, outFile.absolutePath)
            t
        }

        try {
            withContext(Dispatchers.Main) {
                val holder = ProgressHolder()
                while (!deferred.isCompleted && coroutineContext.isActive) {
                    val state = transformer.getProgress(holder)
                    if (state == Transformer.PROGRESS_STATE_AVAILABLE) {
                        onProgress((holder.progress / 100f).coerceIn(0.02f, 0.99f))
                    }
                    delay(120)
                }
            }
            deferred.await()
            onProgress(1f)
        } catch (t: Throwable) {
            withContext(Dispatchers.Main) {
                runCatching { transformer.cancel() }
            }
            throw t
        }
    }

    private suspend fun convertVideoToGif(
        context: Context,
        uri: Uri,
        outFile: File,
        maxDimension: Int,
        aspectRatio: String,
        fps: Int,
        quality: String,
        startSec: Float,
        durationSec: Int,
        speed: Float,
        onProgress: (Float) -> Unit
    ) = withContext(Dispatchers.IO) {
        val mmr = MediaMetadataRetriever()
        val frames = mutableListOf<Bitmap>()
        try {
            mmr.setDataSource(context, uri)
            val durMs = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 5000L
            val safeStartMs = (startSec * 1000f).toLong().coerceIn(0L, max(0L, durMs - 300L))
            val remainingMs = max(300L, durMs - safeStartMs)
            val safeSpeed = speed.coerceIn(0.25f, 4.0f)
            val targetOutMs = min(remainingMs / safeSpeed, durationSec.coerceIn(1, 30) * 1000f).toLong().coerceAtLeast(300L)
            val safeFps = fps.coerceIn(5, 24)
            val outStepMs = 1000f / safeFps
            val totalFrames = max(1, (targetOutMs / outStepMs).roundToInt()).coerceAtMost(240)
            val targetMaxDim = if (maxDimension > 0) maxDimension.coerceIn(160, 960) else 960

            val targetRatio: Float? = when (aspectRatio) {
                "1:1" -> 1f
                "16:9" -> 16f / 9f
                "9:16" -> 9f / 16f
                "4:3" -> 4f / 3f
                "3:4" -> 3f / 4f
                else -> null
            }

            for (i in 0 until totalFrames) {
                if (!coroutineContext.isActive) break
                val timeUs = (safeStartMs + (i * outStepMs * safeSpeed).toLong()) * 1000L
                val raw = mmr.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST)
                    ?: mmr.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                if (raw != null) {
                    val cropped = if (targetRatio != null) {
                        val srcRatio = raw.width.toFloat() / raw.height.toFloat()
                        val cropW: Int
                        val cropH: Int
                        if (srcRatio > targetRatio) {
                            cropH = raw.height
                            cropW = max(1, (cropH * targetRatio).roundToInt())
                        } else {
                            cropW = raw.width
                            cropH = max(1, (cropW / targetRatio).roundToInt())
                        }
                        val x = max(0, (raw.width - cropW) / 2)
                        val y = max(0, (raw.height - cropH) / 2)
                        val c = Bitmap.createBitmap(raw, x, y, cropW, cropH)
                        if (c != raw) raw.recycle()
                        c
                    } else raw

                    val scale = min(targetMaxDim.toFloat() / cropped.width, targetMaxDim.toFloat() / cropped.height).coerceAtMost(1f)
                    val w = max(1, (cropped.width * scale).roundToInt())
                    val h = max(1, (cropped.height * scale).roundToInt())
                    val resized = if (w != cropped.width || h != cropped.height) {
                        val r = Bitmap.createScaledBitmap(cropped, w, h, true)
                        if (r != cropped) cropped.recycle()
                        r
                    } else cropped
                    frames.add(resized)
                }
                onProgress(((i + 1).toFloat() / totalFrames) * 0.65f)
            }
            if (frames.isEmpty()) throw IllegalStateException("无法从视频中提取画面")
            val (colors, dither) = when (quality) {
                "low" -> 64 to false
                "medium" -> 128 to true
                else -> 256 to true
            }
            val delayCs = (100f / safeFps).roundToInt().coerceAtLeast(2)
            FileOutputStream(outFile).use { fos ->
                writeGif89a(frames, delayCs, fos, maxColors = colors, enableDither = dither) { encP ->
                    onProgress(0.65f + encP * 0.35f)
                }
            }
            onProgress(1f)
        } finally {
            frames.forEach { if (!it.isRecycled) it.recycle() }
            runCatching { mmr.release() }
        }
    }

    // ==================== AUDIO ENGINE ====================

    private suspend fun convertAudio(
        context: Context,
        uri: Uri,
        target: TargetFormat,
        outFile: File,
        bitrateKbps: Int,
        onProgress: (Float) -> Unit
    ) = withContext(Dispatchers.IO) {
        if (target == TargetFormat.AUD_OGG && Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            throw IllegalStateException("OGG (Opus) 编码需要 Android 10 及以上系统")
        }

        val extractor = MediaExtractor()
        var decoder: MediaCodec? = null
        var encoder: MediaCodec? = null
        var muxer: MediaMuxer? = null

        try {
            extractor.setDataSource(context, uri, null)
            var audioTrackIndex = -1
            var inputFormat: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME).orEmpty()
                if (mime.startsWith("audio/")) {
                    audioTrackIndex = i
                    inputFormat = fmt
                    break
                }
            }
            if (audioTrackIndex < 0 || inputFormat == null) {
                throw IllegalStateException("未在文件中找到有效音轨")
            }
            extractor.selectTrack(audioTrackIndex)
            val inputMime = inputFormat.getString(MediaFormat.KEY_MIME)!!
            val durationUs = if (inputFormat.containsKey(MediaFormat.KEY_DURATION)) {
                inputFormat.getLong(MediaFormat.KEY_DURATION)
            } else 0L

            var sampleRate = inputFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            var channelCount = inputFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT)

            // Decode entire audio to a temp PCM file first (streaming, zero OOM)
            val tempPcm = File(outFile.parentFile, "tmp_${System.nanoTime()}.pcm")
            decoder = MediaCodec.createDecoderByType(inputMime)
            decoder.configure(inputFormat, null, null, 0)
            decoder.start()

            val info = MediaCodec.BufferInfo()
            var inputDone = false
            var decodeDone = false

            FileOutputStream(tempPcm).use { pcmOut ->
                while (!decodeDone && coroutineContext.isActive) {
                    if (!inputDone) {
                        val inIdx = decoder.dequeueInputBuffer(10_000)
                        if (inIdx >= 0) {
                            val buf = decoder.getInputBuffer(inIdx)!!
                            val sampleSize = extractor.readSampleData(buf, 0)
                            if (sampleSize < 0) {
                                decoder.queueInputBuffer(inIdx, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                inputDone = true
                            } else {
                                val pts = extractor.sampleTime
                                decoder.queueInputBuffer(inIdx, 0, sampleSize, pts, 0)
                                extractor.advance()
                                if (durationUs > 0) {
                                    onProgress((pts.toFloat() / durationUs * 0.45f).coerceIn(0.02f, 0.45f))
                                }
                            }
                        }
                    }

                    val outIdx = decoder.dequeueOutputBuffer(info, 10_000)
                    when {
                        outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            val outFmt = decoder.outputFormat
                            if (outFmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                                sampleRate = outFmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                            }
                            if (outFmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                                channelCount = outFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                            }
                        }
                        outIdx >= 0 -> {
                            if (info.size > 0) {
                                val outBuf = decoder.getOutputBuffer(outIdx)!!
                                val bytes = ByteArray(info.size)
                                outBuf.position(info.offset)
                                outBuf.get(bytes)
                                pcmOut.write(bytes)
                            }
                            decoder.releaseOutputBuffer(outIdx, false)
                            if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                                decodeDone = true
                            }
                        }
                    }
                }
            }

            decoder.stop(); decoder.release(); decoder = null
            extractor.release()

            val pcmSize = tempPcm.length()
            if (pcmSize == 0L) throw IllegalStateException("音频解码结果为空")
            onProgress(0.5f)

            when (target) {
                TargetFormat.AUD_PCM -> {
                    tempPcm.copyTo(outFile, overwrite = true)
                }
                TargetFormat.AUD_WAV -> {
                    FileOutputStream(outFile).use { fos ->
                        fos.write(buildWavHeader(pcmSize, sampleRate, channelCount))
                        tempPcm.inputStream().use { it.copyTo(fos) }
                    }
                }
                TargetFormat.AUD_AIFF -> {
                    FileOutputStream(outFile).use { fos ->
                        fos.write(buildAiffHeader(pcmSize, sampleRate, channelCount))
                        val buf = ByteArray(8192)
                        tempPcm.inputStream().use { fis ->
                            while (true) {
                                val read = fis.read(buf)
                                if (read <= 0) break
                                // Swap 16-bit LE -> BE
                                var i = 0
                                while (i + 1 < read) {
                                    val tmp = buf[i]
                                    buf[i] = buf[i + 1]
                                    buf[i + 1] = tmp
                                    i += 2
                                }
                                fos.write(buf, 0, read)
                            }
                        }
                    }
                }
                TargetFormat.AUD_M4A, TargetFormat.AUD_AAC, TargetFormat.AUD_OGG, TargetFormat.AUD_3GP -> {
                    encodePcmWithMediaCodec(
                        pcmFile = tempPcm,
                        sampleRate = sampleRate,
                        channelCount = channelCount,
                        target = target,
                        outFile = outFile,
                        bitrateKbps = bitrateKbps,
                        onProgress = { encP -> onProgress(0.5f + encP * 0.5f) }
                    )
                }
                else -> throw IllegalArgumentException("不支持的音频目标格式")
            }

            tempPcm.delete()
            onProgress(1f)
        } finally {
            runCatching { decoder?.stop(); decoder?.release() }
            runCatching { encoder?.stop(); encoder?.release() }
            runCatching { muxer?.stop(); muxer?.release() }
            runCatching { extractor.release() }
        }
    }

    private suspend fun encodePcmWithMediaCodec(
        pcmFile: File,
        sampleRate: Int,
        channelCount: Int,
        target: TargetFormat,
        outFile: File,
        bitrateKbps: Int,
        onProgress: (Float) -> Unit
    ) {
        val (encMime, muxerFormat, useRawAdts) = when (target) {
            TargetFormat.AUD_M4A -> Triple(MediaFormat.MIMETYPE_AUDIO_AAC, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4, false)
            TargetFormat.AUD_AAC -> Triple(MediaFormat.MIMETYPE_AUDIO_AAC, -1, true)
            TargetFormat.AUD_OGG -> Triple(MediaFormat.MIMETYPE_AUDIO_OPUS, MediaMuxer.OutputFormat.MUXER_OUTPUT_OGG, false)
            TargetFormat.AUD_3GP -> Triple(MediaFormat.MIMETYPE_AUDIO_AMR_WB, MediaMuxer.OutputFormat.MUXER_OUTPUT_3GPP, false)
            else -> throw IllegalArgumentException("不支持的编码格式")
        }

        // Normalize sample rate/channels if target codec has strict constraints
        val targetRate = when (target) {
            TargetFormat.AUD_3GP -> 16000
            TargetFormat.AUD_OGG -> 48000
            else -> sampleRate
        }
        val targetChannels = if (target == TargetFormat.AUD_3GP) 1 else channelCount.coerceIn(1, 2)

        val preparedPcm = if (targetRate != sampleRate || targetChannels != channelCount) {
            val resampled = File(pcmFile.parentFile, "resamp_${System.nanoTime()}.pcm")
            resampleLinear16Bit(pcmFile, sampleRate, channelCount, resampled, targetRate, targetChannels)
            resampled
        } else pcmFile

        val encoder = MediaCodec.createEncoderByType(encMime)
        val encFormat = MediaFormat.createAudioFormat(encMime, targetRate, targetChannels).apply {
            setInteger(MediaFormat.KEY_BIT_RATE, if (target == TargetFormat.AUD_3GP) 23850 else bitrateKbps * 1000)
            if (encMime == MediaFormat.MIMETYPE_AUDIO_AAC) {
                setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
            }
            setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16384)
        }
        encoder.configure(encFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        encoder.start()

        val muxer = if (!useRawAdts) MediaMuxer(outFile.absolutePath, muxerFormat) else null
        val adtsOut = if (useRawAdts) FileOutputStream(outFile) else null
        var muxerTrack = -1
        var muxerStarted = false

        val totalBytes = preparedPcm.length().coerceAtLeast(1L)
        var bytesReadTotal = 0L
        val bytesPerSec = targetRate * targetChannels * 2L
        val readBuf = ByteArray(4096)
        val info = MediaCodec.BufferInfo()
        var inputDone = false
        var encodeDone = false

        try {
            preparedPcm.inputStream().use { fis ->
                while (!encodeDone && coroutineContext.isActive) {
                    if (!inputDone) {
                        val inIdx = encoder.dequeueInputBuffer(10_000)
                        if (inIdx >= 0) {
                            val buf = encoder.getInputBuffer(inIdx)!!
                            buf.clear()
                            val maxRead = min(readBuf.size, buf.remaining())
                            val read = fis.read(readBuf, 0, maxRead)
                            if (read < 0) {
                                val ptsUs = bytesReadTotal * 1_000_000L / bytesPerSec
                                encoder.queueInputBuffer(inIdx, 0, 0, ptsUs, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                inputDone = true
                            } else {
                                val ptsUs = bytesReadTotal * 1_000_000L / bytesPerSec
                                buf.put(readBuf, 0, read)
                                encoder.queueInputBuffer(inIdx, 0, read, ptsUs, 0)
                                bytesReadTotal += read
                                onProgress((bytesReadTotal.toFloat() / totalBytes).coerceIn(0f, 0.98f))
                            }
                        }
                    }

                    val outIdx = encoder.dequeueOutputBuffer(info, 10_000)
                    when {
                        outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            if (muxer != null && !muxerStarted) {
                                muxerTrack = muxer.addTrack(encoder.outputFormat)
                                muxer.start()
                                muxerStarted = true
                            }
                        }
                        outIdx >= 0 -> {
                            val outBuf = encoder.getOutputBuffer(outIdx)!!
                            val isConfig = (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0
                            if (!isConfig && info.size > 0) {
                                outBuf.position(info.offset)
                                outBuf.limit(info.offset + info.size)
                                if (useRawAdts && adtsOut != null) {
                                    val packet = ByteArray(info.size)
                                    outBuf.get(packet)
                                    adtsOut.write(buildAdtsHeader(info.size, targetRate, targetChannels))
                                    adtsOut.write(packet)
                                } else if (muxer != null && muxerStarted) {
                                    muxer.writeSampleData(muxerTrack, outBuf, info)
                                }
                            }
                            encoder.releaseOutputBuffer(outIdx, false)
                            if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                                encodeDone = true
                            }
                        }
                    }
                }
            }
        } finally {
            runCatching { adtsOut?.close() }
            runCatching { encoder.stop(); encoder.release() }
            runCatching { if (muxerStarted) muxer?.stop(); muxer?.release() }
            if (preparedPcm != pcmFile) preparedPcm.delete()
        }
    }

    private fun resampleLinear16Bit(
        srcFile: File,
        srcRate: Int,
        srcCh: Int,
        dstFile: File,
        dstRate: Int,
        dstCh: Int
    ) {
        val raw = srcFile.readBytes()
        val srcSamples = raw.size / (2 * srcCh)
        if (srcSamples <= 0) return
        val bb = ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN)
        val srcFloats = ShortArray(srcSamples * srcCh)
        for (i in srcFloats.indices) srcFloats[i] = bb.short

        val dstSamples = max(1, (srcSamples.toLong() * dstRate / srcRate).toInt())
        val outBuf = ByteBuffer.allocate(dstSamples * dstCh * 2).order(ByteOrder.LITTLE_ENDIAN)

        for (i in 0 until dstSamples) {
            val srcPos = i.toDouble() * srcRate / dstRate
            val idx0 = srcPos.toInt().coerceIn(0, srcSamples - 1)
            val idx1 = (idx0 + 1).coerceIn(0, srcSamples - 1)
            val frac = srcPos - idx0
            for (c in 0 until dstCh) {
                val sc = if (srcCh == 1) 0 else min(c, srcCh - 1)
                val v0 = if (dstCh == 1 && srcCh == 2) {
                    (srcFloats[idx0 * 2] + srcFloats[idx0 * 2 + 1]) * 0.5
                } else {
                    srcFloats[idx0 * srcCh + sc].toDouble()
                }
                val v1 = if (dstCh == 1 && srcCh == 2) {
                    (srcFloats[idx1 * 2] + srcFloats[idx1 * 2 + 1]) * 0.5
                } else {
                    srcFloats[idx1 * srcCh + sc].toDouble()
                }
                val sample = (v0 + (v1 - v0) * frac).roundToInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                outBuf.putShort(sample.toShort())
            }
        }
        FileOutputStream(dstFile).use { it.write(outBuf.array()) }
    }

    private fun buildWavHeader(pcmBytes: Long, sampleRate: Int, channels: Int): ByteArray {
        val byteRate = sampleRate * channels * 2
        val blockAlign = channels * 2
        return ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray(Charsets.US_ASCII))
            putInt((36 + pcmBytes).toInt())
            put("WAVEfmt ".toByteArray(Charsets.US_ASCII))
            putInt(16)
            putShort(1) // PCM
            putShort(channels.toShort())
            putInt(sampleRate)
            putInt(byteRate)
            putShort(blockAlign.toShort())
            putShort(16)
            put("data".toByteArray(Charsets.US_ASCII))
            putInt(pcmBytes.toInt())
        }.array()
    }

    private fun buildAiffHeader(pcmBytes: Long, sampleRate: Int, channels: Int): ByteArray {
        val numFrames = (pcmBytes / (channels * 2)).toInt()
        return ByteBuffer.allocate(54).order(ByteOrder.BIG_ENDIAN).apply {
            put("FORM".toByteArray(Charsets.US_ASCII))
            putInt((46 + pcmBytes).toInt())
            put("AIFF".toByteArray(Charsets.US_ASCII))
            put("COMM".toByteArray(Charsets.US_ASCII))
            putInt(18)
            putShort(channels.toShort())
            putInt(numFrames)
            putShort(16)
            // 80-bit IEEE 754 extended float for sampleRate
            put(encodeIeee80(sampleRate))
            put("SSND".toByteArray(Charsets.US_ASCII))
            putInt((8 + pcmBytes).toInt())
            putInt(0)
            putInt(0)
        }.array()
    }

    private fun encodeIeee80(rate: Int): ByteArray {
        val out = ByteArray(10)
        if (rate <= 0) return out
        var exp = 16383 + 31
        var mantissa = rate.toLong()
        while ((mantissa and 0x80000000L) == 0L) {
            mantissa = mantissa shl 1
            exp--
        }
        out[0] = ((exp shr 8) and 0x7F).toByte()
        out[1] = (exp and 0xFF).toByte()
        out[2] = ((mantissa shr 24) and 0xFF).toByte()
        out[3] = ((mantissa shr 16) and 0xFF).toByte()
        out[4] = ((mantissa shr 8) and 0xFF).toByte()
        out[5] = (mantissa and 0xFF).toByte()
        return out
    }

    private fun buildAdtsHeader(packetLen: Int, sampleRate: Int, channels: Int): ByteArray {
        val freqIdx = when (sampleRate) {
            96000 -> 0; 88200 -> 1; 64000 -> 2; 48000 -> 3; 44100 -> 4; 32000 -> 5
            24000 -> 6; 22050 -> 7; 16000 -> 8; 12000 -> 9; 11025 -> 10; 8000 -> 11
            else -> 4
        }
        val frameLen = packetLen + 7
        return byteArrayOf(
            0xFF.toByte(),
            0xF9.toByte(),
            (((2 - 1) shl 6) + (freqIdx shl 2) + (channels shr 2)).toByte(),
            (((channels and 3) shl 6) + (frameLen shr 11)).toByte(),
            ((frameLen and 0x7FF) shr 3).toByte(),
            (((frameLen and 7) shl 5) + 0x1F).toByte(),
            0xFC.toByte()
        )
    }
}
