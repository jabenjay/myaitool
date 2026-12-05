package com.jaben.tools.ui.components

import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.InsertDriveFile
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.InstallMobile
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

private object FilePreviewCache {
    val cache = LruCache<String, ImageBitmap>(128)
}

private val VIDEO_EXTS = setOf("mp4", "mkv", "mov", "avi", "ts", "webm", "m4v", "flv", "3gp", "m3u8")
private val IMAGE_EXTS = setOf("jpg", "jpeg", "png", "webp", "gif", "bmp", "heic", "heif")
private val AUDIO_EXTS = setOf("mp3", "aac", "flac", "wav", "m4a", "ogg", "opus", "wma")
private val TEXT_EXTS = setOf("txt", "md", "log", "json", "xml", "csv", "ini", "yaml", "yml", "conf", "sh", "py", "kt", "swift", "js", "html", "css")
private val ARCHIVE_EXTS = setOf("zip", "rar", "7z", "tar", "gz", "bz2", "xz", "tgz")
private val BOOK_EXTS = setOf("epub", "mobi", "azw3")

@Composable
fun FilePreviewThumbnail(
    fileName: String,
    localUri: String? = null,
    size: Dp = 40.dp,
    cornerRadius: Dp = 10.dp,
    showPlayBadgeForVideo: Boolean = true,
    isFailed: Boolean = false,
    isDeleted: Boolean = false,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val ext = fileName.substringAfterLast('.', "").lowercase(Locale.ROOT)
    val isVideo = ext in VIDEO_EXTS
    val isImage = ext in IMAGE_EXTS
    val isApk = ext == "apk"
    val canExtractThumb = !isDeleted && !isFailed && !localUri.isNullOrBlank() && (isVideo || isImage || isApk)
    val cacheKey = "${ext}|${localUri.orEmpty()}"

    val thumbBitmap by produceState<ImageBitmap?>(
        initialValue = if (canExtractThumb) FilePreviewCache.cache.get(cacheKey) else null,
        key1 = cacheKey,
        key2 = canExtractThumb
    ) {
        if (!canExtractThumb) {
            value = null
            return@produceState
        }
        FilePreviewCache.cache.get(cacheKey)?.let {
            value = it
            return@produceState
        }
        val loaded = withContext(Dispatchers.IO) {
            extractPreviewBitmap(context, ext, localUri!!)
        }
        if (loaded != null) {
            FilePreviewCache.cache.put(cacheKey, loaded)
        }
        value = loaded
    }

    val (icon, tint, bg) = resolveFileIconStyle(ext, isFailed, isDeleted)

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(cornerRadius))
            .background(bg)
    ) {
        val bmp = thumbBitmap
        if (bmp != null) {
            Image(
                bitmap = bmp,
                contentDescription = null,
                contentScale = if (isApk) ContentScale.Fit else ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            if (isVideo && showPlayBadgeForVideo) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(18.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.52f))
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(12.dp)
                    )
                }
            }
        } else {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size((size.value * 0.52f).dp)
            )
        }
    }
}

@Composable
private fun resolveFileIconStyle(ext: String, isFailed: Boolean, isDeleted: Boolean): Triple<ImageVector, Color, Color> {
    if (isFailed) {
        return Triple(Icons.Rounded.ErrorOutline, MaterialTheme.colorScheme.error, MaterialTheme.colorScheme.errorContainer)
    }
    if (isDeleted) {
        return Triple(
            Icons.AutoMirrored.Rounded.InsertDriveFile,
            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
        )
    }
    return when {
        ext in VIDEO_EXTS -> Triple(Icons.Rounded.Movie, Color(0xFF2563EB), Color(0xFF2563EB).copy(alpha = 0.14f))
        ext in AUDIO_EXTS -> Triple(Icons.Rounded.AudioFile, Color(0xFF9333EA), Color(0xFF9333EA).copy(alpha = 0.14f))
        ext in IMAGE_EXTS -> Triple(Icons.Rounded.Image, Color(0xFF0891B2), Color(0xFF0891B2).copy(alpha = 0.14f))
        ext == "apk" -> Triple(Icons.Rounded.Android, Color(0xFF16A34A), Color(0xFF16A34A).copy(alpha = 0.14f))
        ext == "ipa" -> Triple(Icons.Rounded.InstallMobile, Color(0xFF2563EB), Color(0xFF2563EB).copy(alpha = 0.14f))
        ext == "pdf" -> Triple(Icons.Rounded.PictureAsPdf, Color(0xFFDC2626), Color(0xFFDC2626).copy(alpha = 0.14f))
        ext in TEXT_EXTS -> Triple(Icons.Rounded.Description, Color(0xFF475569), Color(0xFF64748B).copy(alpha = 0.15f))
        ext in ARCHIVE_EXTS -> Triple(Icons.Rounded.FolderZip, Color(0xFFD97706), Color(0xFFF59E0B).copy(alpha = 0.16f))
        ext in BOOK_EXTS -> Triple(Icons.Rounded.MenuBook, Color(0xFF7C3AED), Color(0xFF7C3AED).copy(alpha = 0.14f))
        else -> Triple(Icons.AutoMirrored.Rounded.InsertDriveFile, MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f))
    }
}

private fun extractPreviewBitmap(context: Context, ext: String, uriStr: String): ImageBitmap? {
    return runCatching {
        val uri = Uri.parse(uriStr)
        val localFile = when {
            uriStr.startsWith("/") -> File(uriStr)
            uri.scheme == "file" && !uri.path.isNullOrBlank() -> File(uri.path!!)
            else -> null
        }

        if (ext == "apk") {
            val apkPath = if (localFile != null && localFile.exists()) {
                localFile.absolutePath
            } else {
                val tmp = File(context.cacheDir, "apk_icon_tmp_${uriStr.hashCode()}.apk")
                if (!tmp.exists()) {
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        tmp.outputStream().use { out -> input.copyTo(out) }
                    }
                }
                if (tmp.exists()) tmp.absolutePath else null
            } ?: return null

            val pm = context.packageManager
            @Suppress("DEPRECATION")
            val pkgInfo = pm.getPackageArchiveInfo(apkPath, PackageManager.GET_ACTIVITIES) ?: return null
            val appInfo = pkgInfo.applicationInfo ?: return null
            appInfo.sourceDir = apkPath
            appInfo.publicSourceDir = apkPath
            val drawable = appInfo.loadIcon(pm) ?: return null
            val bmp = if (drawable is BitmapDrawable && drawable.bitmap != null) {
                drawable.bitmap
            } else {
                val w = drawable.intrinsicWidth.coerceIn(48, 128)
                val h = drawable.intrinsicHeight.coerceIn(48, 128)
                Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { canvasBmp ->
                    val canvas = Canvas(canvasBmp)
                    drawable.setBounds(0, 0, canvas.width, canvas.height)
                    drawable.draw(canvas)
                }
            }
            return scaleDownBitmap(bmp, 128).asImageBitmap()
        }

        if (ext in IMAGE_EXTS) {
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            if (localFile != null && localFile.exists()) {
                BitmapFactory.decodeFile(localFile.absolutePath, opts)
            } else {
                context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
            }
            val maxDim = maxOf(opts.outWidth, opts.outHeight).coerceAtLeast(1)
            val sample = (maxDim / 144).coerceAtLeast(1)
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
            val bmp = if (localFile != null && localFile.exists()) {
                BitmapFactory.decodeFile(localFile.absolutePath, decodeOpts)
            } else {
                context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, decodeOpts) }
            } ?: return null
            return scaleDownBitmap(bmp, 144).asImageBitmap()
        }

        if (ext in VIDEO_EXTS) {
            val retriever = MediaMetadataRetriever()
            try {
                if (localFile != null && localFile.exists()) {
                    retriever.setDataSource(localFile.absolutePath)
                } else {
                    retriever.setDataSource(context, uri)
                }
                val frame = retriever.getFrameAtTime(1_000_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                    ?: retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                    ?: return null
                return scaleDownBitmap(frame, 144).asImageBitmap()
            } finally {
                runCatching { retriever.release() }
            }
        }
        null
    }.getOrNull()
}

private fun scaleDownBitmap(src: Bitmap, maxEdge: Int): Bitmap {
    val w = src.width
    val h = src.height
    if (w <= maxEdge && h <= maxEdge) return src
    val ratio = maxEdge.toFloat() / maxOf(w, h).toFloat()
    val nw = (w * ratio).toInt().coerceAtLeast(1)
    val nh = (h * ratio).toInt().coerceAtLeast(1)
    return Bitmap.createScaledBitmap(src, nw, nh, true)
}
