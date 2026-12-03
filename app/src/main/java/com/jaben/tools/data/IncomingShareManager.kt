package com.jaben.tools.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import androidx.compose.runtime.mutableStateOf
import java.io.File
import java.util.UUID

data class IncomingShareItem(
    val uris: List<Uri>,
    val primaryName: String,
    val totalSize: Long
)

object IncomingShareManager {
    val pendingShare = mutableStateOf<IncomingShareItem?>(null)
    private val routedUris = mutableMapOf<String, List<Uri>>()

    fun handleIntent(context: Context, intent: Intent?) {
        if (intent == null) return
        val action = intent.action ?: return
        val rawUris = mutableListOf<Uri>()

        when (action) {
            Intent.ACTION_SEND -> {
                val uri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(Intent.EXTRA_STREAM)
                }
                if (uri != null) rawUris.add(uri)
            }
            Intent.ACTION_SEND_MULTIPLE -> {
                val list = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM)
                }
                if (list != null) rawUris.addAll(list)
            }
            Intent.ACTION_VIEW -> {
                val data = intent.data
                if (data != null && (data.scheme == "content" || data.scheme == "file")) {
                    rawUris.add(data)
                }
            }
            else -> return
        }

        if (rawUris.isEmpty()) return

        val shareBase = File(context.cacheDir, "incoming_share")
        val now = System.currentTimeMillis()
        val active = activeTempPaths()
        shareBase.listFiles()?.forEach { sub ->
            val subPath = sub.absolutePath
            val isUsed = active.any { it == subPath || it.startsWith("$subPath/") }
            if (!isUsed && now - sub.lastModified() > 60L * 60L * 1000L) {
                runCatching { sub.deleteRecursively() }
            }
        }
        val inboxRoot = File(shareBase, UUID.randomUUID().toString())
        inboxRoot.mkdirs()

        val copiedUris = mutableListOf<Uri>()
        var firstName = "已分享文件"
        var totalSize = 0L

        rawUris.forEachIndexed { index, uri ->
            val name = queryDisplayName(context, uri) ?: "shared_file_$index"
            if (index == 0) firstName = name
            val dest = File(inboxRoot, name)
            val ok = runCatching {
                context.contentResolver.openInputStream(uri)?.use { input ->
                    dest.outputStream().use { output ->
                        input.copyTo(output)
                    }
                }
                dest.exists() && dest.length() >= 0L
            }.getOrDefault(false)
            if (ok) {
                copiedUris.add(Uri.fromFile(dest))
                totalSize += dest.length()
            }
        }

        if (copiedUris.isNotEmpty()) {
            val label = if (copiedUris.size > 1) "$firstName 等 ${copiedUris.size} 个文件" else firstName
            pendingShare.value = IncomingShareItem(
                uris = copiedUris,
                primaryName = label,
                totalSize = totalSize
            )
        }
    }

    fun routeTo(route: String) {
        val item = pendingShare.value ?: return
        routedUris[route] = item.uris
        pendingShare.value = null
    }

    fun dismiss() {
        val current = pendingShare.value
        pendingShare.value = null
        current?.uris?.forEach { uri ->
            if (uri.scheme == "file") {
                uri.path?.let { p ->
                    val f = File(p)
                    if (f.absolutePath.contains("incoming_share")) {
                        runCatching { f.delete() }
                        f.parentFile?.let { parent ->
                            if (parent.name != "incoming_share" && (parent.listFiles()?.isEmpty() == true)) {
                                runCatching { parent.delete() }
                            }
                        }
                    }
                }
            }
        }
    }

    fun activeTempPaths(): Set<String> {
        val out = mutableSetOf<String>()
        pendingShare.value?.uris?.forEach { u ->
            if (u.scheme == "file") u.path?.let { out.add(it) }
        }
        routedUris.values.flatten().forEach { u ->
            if (u.scheme == "file") u.path?.let { out.add(it) }
        }
        return out
    }

    fun consumeUris(route: String): List<Uri>? = routedUris.remove(route)

    private fun queryDisplayName(context: Context, uri: Uri): String? {
        if (uri.scheme == "file") return uri.lastPathSegment
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        }.getOrNull() ?: uri.lastPathSegment
    }
}
