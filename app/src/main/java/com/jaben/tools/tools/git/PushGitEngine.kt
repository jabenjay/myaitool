package com.jaben.tools.tools.git

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Base64
import androidx.documentfile.provider.DocumentFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import java.util.UUID
import java.util.zip.ZipInputStream

data class SavedGitToken(
    val id: String,
    val username: String,
    val token: String
)

data class PushFileEntry(
    val relativePath: String,
    val bytes: ByteArray
) {
    val sizeBytes: Long get() = bytes.size.toLong()
}

data class GitDiffSummary(
    val headSha: String,
    val baseTreeSha: String,
    val addedFiles: List<PushFileEntry>,
    val modifiedFiles: List<PushFileEntry>,
    val deletedPaths: List<String>,
    val unchangedCount: Int
) {
    val uploadFiles: List<PushFileEntry> get() = addedFiles + modifiedFiles
    val hasChanges: Boolean get() = addedFiles.isNotEmpty() || modifiedFiles.isNotEmpty() || deletedPaths.isNotEmpty()
}

data class PushGitResult(
    val commitSha: String,
    val fileCount: Int,
    val commitUrl: String
)

data class WorkflowInfo(
    val id: Long,
    val name: String,
    val path: String
)

data class WorkflowInputField(
    val key: String,
    val description: String,
    val required: Boolean,
    val defaultValue: String,
    val options: List<String> = emptyList()
)

data class LatestReleaseStatus(
    val tagName: String,
    val versionName: String,
    val hasApk: Boolean,
    val hasIpa: Boolean
) {
    val isPartial: Boolean get() = hasApk != hasIpa
    val defaultBuildAndroid: Boolean get() = if (isPartial) !hasApk else true
    val defaultBuildIos: Boolean get() = if (isPartial) !hasIpa else true
}

data class RepoContentItem(
    val name: String,
    val path: String,
    val type: String,
    val sha: String,
    val size: Long
)

data class WorkflowArtifactInfo(
    val id: Long,
    val name: String,
    val sizeBytes: Long,
    val archiveDownloadUrl: String,
    val expired: Boolean
)

data class WorkflowRunInfo(
    val id: Long,
    val runNumber: Int,
    val name: String,
    val status: String,
    val conclusion: String,
    val branch: String,
    val createdAt: String,
    val htmlUrl: String,
    val runStartedAt: String = "",
    val updatedAt: String = "",
    val repoFullName: String = ""
)

class PushGitEngine(private val context: Context) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun loadSavedToken(): String = prefs.getString(KEY_PAT, "").orEmpty()
    fun loadSavedRepo(): String = prefs.getString(KEY_REPO, "jabenjay/myaitool").orEmpty()
    fun loadSavedBranch(): String = prefs.getString(KEY_BRANCH, "main").orEmpty()
    fun loadSavedMessage(): String = prefs.getString(KEY_MSG, "Sync project files via PushGit").orEmpty()
    fun loadLastPickerMode(): String = prefs.getString(KEY_PICKER_MODE, "zip").orEmpty().ifBlank { "zip" }
    fun saveLastPickerMode(mode: String) {
        prefs.edit().putString(KEY_PICKER_MODE, mode).apply()
    }

    fun saveConfig(pat: String, repo: String, branch: String, message: String) {
        prefs.edit()
            .putString(KEY_PAT, pat.trim())
            .putString(KEY_REPO, repo.trim())
            .putString(KEY_BRANCH, branch.trim())
            .putString(KEY_MSG, message.trim())
            .apply()
    }

    fun getSavedTokens(): List<SavedGitToken> {
        val raw = prefs.getString(KEY_SAVED_TOKENS, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val token = obj.optString("token").trim()
                    if (token.isNotEmpty()) {
                        add(
                            SavedGitToken(
                                id = obj.optString("id").ifBlank { UUID.randomUUID().toString() },
                                username = obj.optString("username").ifBlank { "GitHub User" },
                                token = token
                            )
                        )
                    }
                }
            }
        }.getOrElse { emptyList() }
    }

    fun saveTokenEntry(username: String, token: String): List<SavedGitToken> {
        val cleanToken = token.trim()
        if (cleanToken.isEmpty()) return getSavedTokens()
        val existing = getSavedTokens().filterNot { it.token == cleanToken }
        val updated = listOf(
            SavedGitToken(
                id = UUID.randomUUID().toString(),
                username = username.trim().ifBlank { "GitHub User" },
                token = cleanToken
            )
        ) + existing
        persistTokens(updated)
        return updated
    }

    fun deleteTokenEntry(id: String): List<SavedGitToken> {
        val updated = getSavedTokens().filterNot { it.id == id }
        persistTokens(updated)
        return updated
    }

    private fun persistTokens(list: List<SavedGitToken>) {
        val arr = JSONArray()
        list.forEach { item ->
            arr.put(
                JSONObject().apply {
                    put("id", item.id)
                    put("username", item.username)
                    put("token", item.token)
                }
            )
        }
        prefs.edit().putString(KEY_SAVED_TOKENS, arr.toString()).apply()
    }

    fun parseOwnerRepo(input: String): String {
        val clean = input.trim()
            .removePrefix("https://github.com/")
            .removePrefix("http://github.com/")
            .removeSuffix(".git")
            .trim('/')
        val parts = clean.split('/').filter { it.isNotBlank() }
        return if (parts.size >= 2) "${parts[0]}/${parts[1]}" else clean
    }

    suspend fun verifyToken(pat: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val resp = apiRequest("GET", "https://api.github.com/user", pat, null)
            val json = JSONObject(resp)
            json.optString("login").takeIf { it.isNotBlank() }
                ?: throw IllegalStateException("无法获取用户名")
        }
    }

    suspend fun listRepos(pat: String): Result<List<String>> = withContext(Dispatchers.IO) {
        runCatching {
            val resp = apiRequest(
                "GET",
                "https://api.github.com/user/repos?affiliation=owner,collaborator,organization_member&per_page=100&sort=updated",
                pat,
                null
            )
            val arr = JSONArray(resp)
            buildList {
                for (i in 0 until arr.length()) {
                    val fullName = arr.optJSONObject(i)?.optString("full_name").orEmpty()
                    if (fullName.isNotBlank()) add(fullName)
                }
            }
        }
    }

    suspend fun createRepo(
        pat: String,
        name: String,
        description: String,
        isPrivate: Boolean,
        autoInit: Boolean = true
    ): Result<Pair<String, String>> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanName = name.trim()
            require(cleanName.isNotEmpty()) { "请输入仓库名称" }
            val body = JSONObject().apply {
                put("name", cleanName)
                if (description.trim().isNotEmpty()) {
                    put("description", description.trim())
                }
                put("private", isPrivate)
                put("auto_init", autoInit)
            }
            val resp = apiRequest("POST", "https://api.github.com/user/repos", pat, body.toString())
            val obj = JSONObject(resp)
            val fullName = obj.optString("full_name").trim()
            require(fullName.isNotEmpty()) { "创建仓库失败：未返回仓库名称" }
            val defaultBranch = obj.optString("default_branch").trim().ifBlank { "main" }
            fullName to defaultBranch
        }
    }

    suspend fun listBranches(pat: String, ownerRepo: String): Result<List<String>> = withContext(Dispatchers.IO) {
        runCatching {
            val repo = parseOwnerRepo(ownerRepo)
            val resp = apiRequest("GET", "https://api.github.com/repos/$repo/branches?per_page=100", pat, null)
            val arr = JSONArray(resp)
            buildList {
                for (i in 0 until arr.length()) {
                    val name = arr.optJSONObject(i)?.optString("name").orEmpty()
                    if (name.isNotBlank()) add(name)
                }
            }
        }
    }

    suspend fun readZipUri(uri: Uri): Result<List<PushFileEntry>> = withContext(Dispatchers.IO) {
        runCatching {
            val list = ArrayList<PushFileEntry>()
            context.contentResolver.openInputStream(uri)?.use { raw ->
                ZipInputStream(raw).use { zis ->
                    var entry = zis.nextEntry
                    while (entry != null) {
                        val name = entry.name.trimStart('/')
                        if (!entry.isDirectory && name.isNotBlank() &&
                            !name.startsWith("__MACOSX/") &&
                            !name.endsWith(".DS_Store") &&
                            !name.startsWith(".git/")
                        ) {
                            val baos = ByteArrayOutputStream()
                            val buf = ByteArray(8192)
                            var len: Int
                            while (zis.read(buf).also { len = it } != -1) {
                                baos.write(buf, 0, len)
                            }
                            list.add(PushFileEntry(name, baos.toByteArray()))
                        }
                        zis.closeEntry()
                        entry = zis.nextEntry
                    }
                }
            } ?: throw IllegalStateException("无法读取压缩包")
            list
        }
    }

    suspend fun readFolderUri(treeUri: Uri): Result<List<PushFileEntry>> = withContext(Dispatchers.IO) {
        runCatching {
            val root = DocumentFile.fromTreeUri(context, treeUri)
                ?: throw IllegalStateException("无法访问所选文件夹")
            val list = ArrayList<PushFileEntry>()
            collectFolder(root, "", list)
            list
        }
    }

    private fun collectFolder(dir: DocumentFile, prefix: String, out: MutableList<PushFileEntry>) {
        for (child in dir.listFiles()) {
            val name = child.name ?: continue
            if (name == ".git" || name == ".gradle" || name == "build" || name == ".DS_Store") continue
            val rel = if (prefix.isEmpty()) name else "$prefix/$name"
            if (child.isDirectory) {
                collectFolder(child, rel, out)
            } else if (child.isFile) {
                context.contentResolver.openInputStream(child.uri)?.use { ins ->
                    out.add(PushFileEntry(rel, ins.readBytes()))
                }
            }
        }
    }

    suspend fun readFileUris(uris: List<Uri>, targetPrefix: String): Result<List<PushFileEntry>> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanPrefix = targetPrefix.trim().trim('/')
            uris.mapNotNull { uri ->
                val name = resolveFileName(uri) ?: return@mapNotNull null
                val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                    ?: return@mapNotNull null
                val rel = if (cleanPrefix.isEmpty()) name else "$cleanPrefix/$name"
                PushFileEntry(rel, bytes)
            }
        }
    }

    private fun resolveFileName(uri: Uri): String? {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) {
                val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) return c.getString(idx)
            }
        }
        return DocumentFile.fromSingleUri(context, uri)?.name ?: uri.lastPathSegment
    }

    suspend fun inspectChanges(
        pat: String,
        ownerRepoInput: String,
        branchInput: String,
        localFiles: List<PushFileEntry>
    ): Result<GitDiffSummary> = withContext(Dispatchers.IO) {
        runCatching {
            val repo = parseOwnerRepo(ownerRepoInput)
            val branch = branchInput.trim().ifBlank { "main" }
            require(repo.contains("/")) { "仓库格式应为 owner/repo" }
            require(pat.isNotBlank()) { "请填写 GitHub Token" }
            require(localFiles.isNotEmpty()) { "请先选择要上传的文件" }

            val refResp = apiRequest("GET", "https://api.github.com/repos/$repo/git/ref/heads/$branch", pat, null)
            val headSha = JSONObject(refResp).getJSONObject("object").getString("sha")

            val commitResp = apiRequest("GET", "https://api.github.com/repos/$repo/git/commits/$headSha", pat, null)
            val baseTreeSha = JSONObject(commitResp).getJSONObject("tree").getString("sha")

            val treeResp = apiRequest("GET", "https://api.github.com/repos/$repo/git/trees/$baseTreeSha?recursive=1", pat, null)
            val treeArr = JSONObject(treeResp).optJSONArray("tree") ?: JSONArray()
            val remoteBlobs = HashMap<String, String>(treeArr.length())
            for (i in 0 until treeArr.length()) {
                val item = treeArr.optJSONObject(i) ?: continue
                if (item.optString("type") == "blob") {
                    remoteBlobs[item.optString("path")] = item.optString("sha")
                }
            }

            val added = ArrayList<PushFileEntry>()
            val modified = ArrayList<PushFileEntry>()
            var unchanged = 0
            val localPaths = HashSet<String>(localFiles.size)

            for (file in localFiles) {
                localPaths.add(file.relativePath)
                val remoteSha = remoteBlobs[file.relativePath]
                if (remoteSha == null) {
                    added.add(file)
                } else {
                    val localSha = computeGitBlobSha1(file.bytes)
                    if (localSha != remoteSha) {
                        modified.add(file)
                    } else {
                        unchanged++
                    }
                }
            }

            val deleted = remoteBlobs.keys.filter { it !in localPaths }.sorted()
            GitDiffSummary(
                headSha = headSha,
                baseTreeSha = baseTreeSha,
                addedFiles = added,
                modifiedFiles = modified,
                deletedPaths = deleted,
                unchangedCount = unchanged
            )
        }
    }

    suspend fun pushDiff(
        pat: String,
        ownerRepoInput: String,
        branchInput: String,
        commitMessageInput: String,
        diff: GitDiffSummary,
        syncDeletions: Boolean,
        overrideFiles: List<PushFileEntry>? = null,
        onProgress: (done: Int, total: Int, currentPath: String) -> Unit
    ): Result<PushGitResult> = withContext(Dispatchers.IO) {
        runCatching {
            val repo = parseOwnerRepo(ownerRepoInput)
            val branch = branchInput.trim().ifBlank { "main" }
            val message = commitMessageInput.trim().ifBlank { "Sync project files via PushGit" }
            val filesToUpload = overrideFiles ?: diff.uploadFiles
            require(filesToUpload.isNotEmpty() || (syncDeletions && diff.deletedPaths.isNotEmpty())) {
                "没有需要推送的变动文件"
            }

            val treeArray = JSONArray()
            val total = filesToUpload.size
            filesToUpload.forEachIndexed { idx, file ->
                onProgress(idx, total, file.relativePath)
                val b64 = Base64.encodeToString(file.bytes, Base64.NO_WRAP)
                val blobBody = JSONObject().apply {
                    put("content", b64)
                    put("encoding", "base64")
                }.toString()
                val blobResp = apiRequest("POST", "https://api.github.com/repos/$repo/git/blobs", pat, blobBody)
                val blobSha = JSONObject(blobResp).getString("sha")

                treeArray.put(
                    JSONObject().apply {
                        put("path", file.relativePath)
                        put("mode", "100644")
                        put("type", "blob")
                        put("sha", blobSha)
                    }
                )
            }

            if (syncDeletions) {
                diff.deletedPaths.forEach { delPath ->
                    treeArray.put(
                        JSONObject().apply {
                            put("path", delPath)
                            put("mode", "100644")
                            put("type", "blob")
                            put("sha", JSONObject.NULL)
                        }
                    )
                }
            }

            onProgress(total, total, "正在提交...")

            val treeBody = JSONObject().apply {
                put("base_tree", diff.baseTreeSha)
                put("tree", treeArray)
            }.toString()
            val newTreeResp = apiRequest("POST", "https://api.github.com/repos/$repo/git/trees", pat, treeBody)
            val newTreeSha = JSONObject(newTreeResp).getString("sha")

            val commitBody = JSONObject().apply {
                put("message", message)
                put("tree", newTreeSha)
                put("parents", JSONArray().put(diff.headSha))
            }.toString()
            val newCommitResp = apiRequest("POST", "https://api.github.com/repos/$repo/git/commits", pat, commitBody)
            val newCommitSha = JSONObject(newCommitResp).getString("sha")

            val patchBody = JSONObject().apply {
                put("sha", newCommitSha)
                put("force", false)
            }.toString()
            apiRequest("PATCH", "https://api.github.com/repos/$repo/git/refs/heads/$branch", pat, patchBody)

            PushGitResult(
                commitSha = newCommitSha,
                fileCount = filesToUpload.size + if (syncDeletions) diff.deletedPaths.size else 0,
                commitUrl = "https://github.com/$repo/commit/$newCommitSha"
            )
        }
    }

    suspend fun listWorkflows(pat: String, ownerRepoInput: String): Result<List<WorkflowInfo>> = withContext(Dispatchers.IO) {
        runCatching {
            val repo = parseOwnerRepo(ownerRepoInput)
            val resp = apiRequest("GET", "https://api.github.com/repos/$repo/actions/workflows", pat, null)
            val arr = JSONObject(resp).optJSONArray("workflows") ?: JSONArray()
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    if (obj.optString("state") == "active") {
                        add(
                            WorkflowInfo(
                                id = obj.optLong("id"),
                                name = obj.optString("name"),
                                path = obj.optString("path")
                            )
                        )
                    }
                }
            }
        }
    }

    suspend fun fetchWorkflowInputs(
        pat: String,
        ownerRepoInput: String,
        workflowPath: String,
        branch: String
    ): Result<List<WorkflowInputField>> = withContext(Dispatchers.IO) {
        runCatching {
            val repo = parseOwnerRepo(ownerRepoInput)
            val resp = apiRequest("GET", "https://api.github.com/repos/$repo/contents/$workflowPath?ref=${branch.trim()}", pat, null)
            val b64 = JSONObject(resp).optString("content").replace("\n", "")
            val yamlText = String(Base64.decode(b64, Base64.DEFAULT), Charsets.UTF_8)
            parseWorkflowDispatchInputs(yamlText)
        }
    }

    private fun parseWorkflowDispatchInputs(yamlText: String): List<WorkflowInputField> {
        val lines = yamlText.lines()
        val result = ArrayList<WorkflowInputField>()
        var inDispatch = false
        var inInputs = false
        var inputsIndent = -1
        var currentKey: String? = null
        var keyIndent = -1
        var desc = ""
        var req = false
        var defVal = ""
        val opts = ArrayList<String>()
        var inOptions = false
        var optionsIndent = -1

        fun flushCurrent() {
            val k = currentKey ?: return
            result.add(WorkflowInputField(k, desc, req, defVal, opts.toList()))
            currentKey = null
            desc = ""
            req = false
            defVal = ""
            opts.clear()
            inOptions = false
            optionsIndent = -1
        }

        for (raw in lines) {
            val trimmed = raw.trim()
            if (trimmed.isEmpty() || trimmed.startsWith("#")) continue
            val indent = raw.indexOfFirst { !it.isWhitespace() }.let { if (it < 0) 0 else it }

            if (trimmed.startsWith("workflow_dispatch:")) {
                inDispatch = true
                inInputs = false
                continue
            }
            if (!inDispatch) continue

            if (trimmed.startsWith("inputs:") && !inInputs) {
                inInputs = true
                inputsIndent = indent
                continue
            }
            if (inInputs && indent <= inputsIndent) {
                flushCurrent()
                break
            }
            if (!inInputs) continue

            if (keyIndent == -1 || indent == keyIndent) {
                if (trimmed.endsWith(":")) {
                    flushCurrent()
                    keyIndent = indent
                    currentKey = trimmed.removeSuffix(":").trim()
                }
            } else if (indent > keyIndent && currentKey != null) {
                if (inOptions) {
                    if (indent > optionsIndent && trimmed.startsWith("-")) {
                        val opt = trimmed.removePrefix("-").trim().trim('\'', '"')
                        if (opt.isNotEmpty()) opts.add(opt)
                        continue
                    } else {
                        inOptions = false
                    }
                }
                when {
                    trimmed.startsWith("description:") -> {
                        desc = trimmed.removePrefix("description:").trim().trim('\'', '"')
                    }
                    trimmed.startsWith("required:") -> {
                        req = trimmed.removePrefix("required:").trim().equals("true", ignoreCase = true)
                    }
                    trimmed.startsWith("default:") -> {
                        defVal = trimmed.removePrefix("default:").trim().trim('\'', '"')
                    }
                    trimmed.startsWith("options:") -> {
                        val inline = trimmed.removePrefix("options:").trim()
                        if (inline.startsWith("[") && inline.endsWith("]")) {
                            inline.removeSurrounding("[", "]")
                                .split(",")
                                .map { it.trim().trim('\'', '"') }
                                .filter { it.isNotEmpty() }
                                .forEach { opts.add(it) }
                            inOptions = false
                        } else {
                            inOptions = true
                            optionsIndent = indent
                        }
                    }
                }
            }
        }
        flushCurrent()
        return result
    }

    suspend fun dispatchWorkflow(
        pat: String,
        ownerRepoInput: String,
        workflowId: Long,
        branch: String,
        inputs: Map<String, String>
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val repo = parseOwnerRepo(ownerRepoInput)
            val inputsJson = JSONObject()
            inputs.forEach { (k, v) -> inputsJson.put(k, v) }
            val body = JSONObject().apply {
                put("ref", branch.trim().ifBlank { "main" })
                put("inputs", inputsJson)
            }.toString()
            apiRequest(
                "POST",
                "https://api.github.com/repos/$repo/actions/workflows/$workflowId/dispatches",
                pat,
                body
            )
            Unit
        }
    }

    suspend fun fetchChangelogContent(
        pat: String,
        ownerRepoInput: String,
        branch: String,
        fileName: String = "CHANGELOG_ANDROID.md"
    ): String? = withContext(Dispatchers.IO) {
        runCatching {
            val repo = parseOwnerRepo(ownerRepoInput)
            val resp = apiRequest("GET", "https://api.github.com/repos/$repo/contents/$fileName?ref=${branch.trim()}", pat, null)
            val b64 = JSONObject(resp).optString("content").replace("\n", "")
            val raw = String(Base64.decode(b64, Base64.DEFAULT), Charsets.UTF_8)
            raw.lines()
                .dropWhile { val t = it.trim(); t.isEmpty() || t.startsWith("# ") }
                .joinToString("\n")
                .trim()
                .ifBlank { null }
        }.getOrNull()
    }

    private fun normalizeVersionName(tag: String): String? {
        val clean = tag.trim().removePrefix("v").removePrefix("V").substringBefore("-")
        val parts = clean.split(".").mapNotNull { it.toIntOrNull() }.toMutableList()
        if (parts.isEmpty()) return null
        while (parts.size < 3) parts.add(0)
        return parts.joinToString(".")
    }

    private fun incrementPatchVersion(versionName: String): String {
        val parts = versionName.split(".").mapNotNull { it.toIntOrNull() }.toMutableList()
        if (parts.isEmpty()) return versionName
        while (parts.size < 3) parts.add(0)
        parts[parts.lastIndex] = parts.last() + 1
        return parts.joinToString(".")
    }

    suspend fun fetchLatestReleaseStatus(pat: String, ownerRepoInput: String): LatestReleaseStatus? = withContext(Dispatchers.IO) {
        runCatching {
            val repo = parseOwnerRepo(ownerRepoInput)
            val releaseObj = runCatching {
                val resp = apiRequest("GET", "https://api.github.com/repos/$repo/releases/latest", pat, null)
                JSONObject(resp)
            }.getOrNull()
            if (releaseObj != null) {
                val tag = releaseObj.optString("tag_name")
                val ver = normalizeVersionName(tag) ?: return@runCatching null
                val assets = releaseObj.optJSONArray("assets") ?: JSONArray()
                var hasApk = false
                var hasIpa = false
                for (i in 0 until assets.length()) {
                    val name = assets.optJSONObject(i)?.optString("name").orEmpty().lowercase()
                    if (name.endsWith(".apk")) hasApk = true
                    if (name.endsWith(".ipa")) hasIpa = true
                }
                return@runCatching LatestReleaseStatus(tag, ver, hasApk, hasIpa)
            }
            val tagsResp = apiRequest("GET", "https://api.github.com/repos/$repo/tags?per_page=1", pat, null)
            val latestTag = JSONArray(tagsResp).optJSONObject(0)?.optString("name").orEmpty()
            val ver = normalizeVersionName(latestTag) ?: return@runCatching null
            LatestReleaseStatus(latestTag, ver, hasApk = false, hasIpa = false)
        }.getOrNull()
    }

    suspend fun fetchNextReleaseVersion(pat: String, ownerRepoInput: String): String? = withContext(Dispatchers.IO) {
        val status = fetchLatestReleaseStatus(pat, ownerRepoInput) ?: return@withContext null
        if (status.isPartial) status.versionName else incrementPatchVersion(status.versionName)
    }

    suspend fun cancelWorkflowRun(
        pat: String,
        ownerRepoInput: String,
        runId: Long
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val repo = parseOwnerRepo(ownerRepoInput)
            apiRequest("POST", "https://api.github.com/repos/$repo/actions/runs/$runId/cancel", pat, "{}")
            Unit
        }
    }

    suspend fun listWorkflowRuns(
        pat: String,
        ownerRepoInput: String,
        page: Int = 1,
        perPage: Int = 15
    ): Result<List<WorkflowRunInfo>> = withContext(Dispatchers.IO) {
        runCatching {
            val repo = parseOwnerRepo(ownerRepoInput)
            val resp = apiRequest("GET", "https://api.github.com/repos/$repo/actions/runs?per_page=$perPage&page=$page&_t=${System.currentTimeMillis()}", pat, null)
            val arr = JSONObject(resp).optJSONArray("workflow_runs") ?: JSONArray()
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    add(
                        WorkflowRunInfo(
                            id = obj.optLong("id"),
                            runNumber = obj.optInt("run_number"),
                            name = obj.optString("name"),
                            status = obj.optString("status"),
                            conclusion = obj.optString("conclusion"),
                            branch = obj.optString("head_branch"),
                            createdAt = obj.optString("created_at"),
                            htmlUrl = obj.optString("html_url"),
                            runStartedAt = obj.optString("run_started_at"),
                            updatedAt = obj.optString("updated_at"),
                            repoFullName = repo
                        )
                    )
                }
            }
        }
    }

    suspend fun listAllReposWorkflowRuns(
        pat: String,
        repos: List<String>,
        page: Int = 1,
        perRepo: Int = 8
    ): Result<List<WorkflowRunInfo>> = withContext(Dispatchers.IO) {
        runCatching {
            val targets = repos.map { it.trim() }.filter { it.isNotBlank() }.distinct()
            if (targets.isEmpty()) return@runCatching emptyList()
            val lists = kotlinx.coroutines.coroutineScope {
                val deferreds = targets.map { r ->
                    kotlinx.coroutines.async {
                        listWorkflowRuns(pat, r, page = page, perPage = perRepo).getOrDefault(emptyList())
                    }
                }
                deferreds.map { it.await() }
            }
            lists.flatten().distinctBy { it.id }.sortedWith(
                compareByDescending<WorkflowRunInfo> { it.status != "completed" }
                    .thenByDescending { it.createdAt }
            )
        }
    }

    suspend fun getWorkflowRun(
        pat: String,
        ownerRepoInput: String,
        runId: Long
    ): Result<WorkflowRunInfo> = withContext(Dispatchers.IO) {
        runCatching {
            val repo = parseOwnerRepo(ownerRepoInput)
            val resp = apiRequest(
                "GET",
                "https://api.github.com/repos/$repo/actions/runs/$runId?_t=${System.currentTimeMillis()}",
                pat,
                null
            )
            val obj = JSONObject(resp)
            WorkflowRunInfo(
                id = obj.optLong("id"),
                runNumber = obj.optInt("run_number"),
                name = obj.optString("name"),
                status = obj.optString("status"),
                conclusion = obj.optString("conclusion"),
                branch = obj.optString("head_branch"),
                createdAt = obj.optString("created_at"),
                htmlUrl = obj.optString("html_url"),
                runStartedAt = obj.optString("run_started_at"),
                updatedAt = obj.optString("updated_at"),
                repoFullName = repo
            )
        }
    }

    suspend fun listRunArtifacts(
        pat: String,
        ownerRepoInput: String,
        runId: Long
    ): Result<List<WorkflowArtifactInfo>> = withContext(Dispatchers.IO) {
        runCatching {
            val repo = parseOwnerRepo(ownerRepoInput)
            val resp = apiRequest(
                "GET",
                "https://api.github.com/repos/$repo/actions/runs/$runId/artifacts?per_page=50&_t=${System.currentTimeMillis()}",
                pat,
                null
            )
            val arr = JSONObject(resp).optJSONArray("artifacts") ?: JSONArray()
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val expired = obj.optBoolean("expired", false)
                    val dlUrl = obj.optString("archive_download_url")
                    if (!expired && dlUrl.isNotBlank()) {
                        add(
                            WorkflowArtifactInfo(
                                id = obj.optLong("id"),
                                name = obj.optString("name").ifBlank { "artifact_${obj.optLong("id")}" },
                                sizeBytes = obj.optLong("size_in_bytes", 0L),
                                archiveDownloadUrl = dlUrl,
                                expired = expired
                            )
                        )
                    }
                }
            }
        }
    }

    suspend fun resolveArtifactDownloadUrl(
        pat: String,
        archiveDownloadUrl: String
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val conn = (URL(archiveDownloadUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 15000
                readTimeout = 15000
                instanceFollowRedirects = false
                setRequestProperty("Authorization", "Bearer ${pat.trim()}")
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
                setRequestProperty("User-Agent", "Jools-PushGit/1.0")
            }
            try {
                val code = conn.responseCode
                val loc = conn.getHeaderField("Location")
                if (code in 300..399 && !loc.isNullOrBlank()) {
                    loc
                } else {
                    throw IllegalStateException("获取产物直链失败 (HTTP $code)")
                }
            } finally {
                conn.disconnect()
            }
        }
    }

    suspend fun downloadRunLogsZip(
        pat: String,
        ownerRepoInput: String,
        runId: Long
    ): Result<ByteArray> = withContext(Dispatchers.IO) {
        runCatching {
            val repo = parseOwnerRepo(ownerRepoInput)
            val conn = (URL("https://api.github.com/repos/$repo/actions/runs/$runId/logs").openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 20000
                readTimeout = 60000
                instanceFollowRedirects = false
                setRequestProperty("Authorization", "Bearer ${pat.trim()}")
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
                setRequestProperty("User-Agent", "Jools-PushGit/1.0")
            }
            val code = conn.responseCode
            val redirectUrl = if (code in 300..399) conn.getHeaderField("Location") else null
            if (!redirectUrl.isNullOrBlank()) {
                conn.disconnect()
                val dlConn = (URL(redirectUrl).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 20000
                    readTimeout = 60000
                    instanceFollowRedirects = true
                }
                return@runCatching try {
                    val dlCode = dlConn.responseCode
                    if (dlCode !in 200..299) throw IllegalStateException("下载日志失败 (HTTP $dlCode)")
                    dlConn.inputStream.use { it.readBytes() }
                } finally {
                    dlConn.disconnect()
                }
            }
            try {
                if (code == 404 || code == 410) {
                    throw IllegalStateException("日志暂未生成或已过期")
                }
                if (code !in 200..299) {
                    val errText = conn.errorStream?.bufferedReader()?.readText().orEmpty()
                    throw IllegalStateException("获取日志失败 (HTTP $code) ${errText.take(120)}")
                }
                conn.inputStream.use { it.readBytes() }
            } finally {
                conn.disconnect()
            }
        }
    }

    private fun fetchSingleJobLog(repo: String, pat: String, jobId: Long): String? {
        // GitHub returns 302 redirect to a pre-signed Azure blob URL (must not send Authorization header to Azure)
        val conn = (URL("https://api.github.com/repos/$repo/actions/jobs/$jobId/logs").openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            instanceFollowRedirects = false
            connectTimeout = 15000
            readTimeout = 45000
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("Authorization", "Bearer ${pat.trim()}")
            setRequestProperty("User-Agent", "Jools-PushGit/1.0")
        }
        return try {
            val code = conn.responseCode
            when (code) {
                in 300..399 -> {
                    val redirectUrl = conn.getHeaderField("Location")
                        ?: throw IllegalStateException("日志重定向地址为空")
                    val blobConn = (URL(redirectUrl).openConnection() as HttpURLConnection).apply {
                        connectTimeout = 15000
                        readTimeout = 120000
                    }
                    try {
                        val blobCode = blobConn.responseCode
                        if (blobCode in 200..299) {
                            blobConn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                        } else if (blobCode == 404 || blobCode == 410) {
                            null
                        } else {
                            throw IllegalStateException("下载日志失败: HTTP $blobCode")
                        }
                    } finally {
                        blobConn.disconnect()
                    }
                }
                in 200..299 -> conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                404, 410 -> null
                else -> throw IllegalStateException("获取日志失败: HTTP $code")
            }
        } finally {
            conn.disconnect()
        }
    }

    suspend fun fetchFailedRunLog(
        pat: String,
        ownerRepoInput: String,
        runId: Long
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val repo = parseOwnerRepo(ownerRepoInput)
            val allJobs = mutableListOf<JSONObject>()
            var page = 1
            while (true) {
                val jobsResp = apiRequest("GET", "https://api.github.com/repos/$repo/actions/runs/$runId/jobs?per_page=100&page=$page", pat, null)
                val jobsArr = JSONObject(jobsResp).optJSONArray("jobs") ?: JSONArray()
                for (i in 0 until jobsArr.length()) {
                    jobsArr.optJSONObject(i)?.let { allJobs.add(it) }
                }
                if (jobsArr.length() < 100) break
                page++
            }
            require(allJobs.isNotEmpty()) { "未找到任何任务日志" }

            val semaphore = Semaphore(4)
            val totalJobs = allJobs.size
            val sections = coroutineScope {
                allJobs.mapIndexed { idx, job ->
                    async(Dispatchers.IO) {
                        val jobId = job.optLong("id")
                        val jobName = job.optString("name").ifBlank { "Job ${idx + 1}" }
                        val rawStatus = job.optString("status", "")
                        val rawConclusion = job.optString("conclusion", "")
                        val stateLabel = when {
                            rawConclusion.isNotBlank() && rawConclusion != "null" -> rawConclusion
                            rawStatus.isNotBlank() && rawStatus != "null" -> rawStatus
                            else -> "unknown"
                        }
                        val header = "==================== [${idx + 1}/$totalJobs] $jobName ($stateLabel) ===================="
                        if (jobId <= 0L) {
                            "$header\n(无效的任务 ID)"
                        } else {
                            val body = semaphore.withPermit {
                                runCatching { fetchSingleJobLog(repo, pat, jobId) }
                                    .getOrElse { err -> "(拉取该任务日志失败: ${err.message})" }
                            }
                            if (body.isNullOrBlank()) {
                                "$header\n(暂无日志，状态: $stateLabel)"
                            } else {
                                "$header\n$body"
                            }
                        }
                    }
                }.awaitAll()
            }
            sections.joinToString("\n\n")
        }
    }


    private fun encodeGitHubPath(path: String): String {
        return path.trim('/').split('/').filter { it.isNotEmpty() }.joinToString("/") { seg ->
            URLEncoder.encode(seg, "UTF-8").replace("+", "%20")
        }
    }

    suspend fun listRepoContents(
        pat: String,
        ownerRepoInput: String,
        branch: String,
        path: String
    ): Result<List<RepoContentItem>> = withContext(Dispatchers.IO) {
        runCatching {
            val repo = parseOwnerRepo(ownerRepoInput)
            val encodedPath = encodeGitHubPath(path)
            val ref = URLEncoder.encode(branch.trim().ifBlank { "main" }, "UTF-8")
            val url = if (encodedPath.isEmpty()) {
                "https://api.github.com/repos/$repo/contents?ref=$ref"
            } else {
                "https://api.github.com/repos/$repo/contents/$encodedPath?ref=$ref"
            }
            val resp = apiRequest("GET", url, pat, null)
            val arr = JSONArray(resp)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    add(
                        RepoContentItem(
                            name = obj.optString("name"),
                            path = obj.optString("path"),
                            type = obj.optString("type"),
                            sha = obj.optString("sha"),
                            size = obj.optLong("size")
                        )
                    )
                }
            }.sortedWith(compareBy<RepoContentItem> { it.type != "dir" }.thenBy { it.name.lowercase() })
        }
    }


    suspend fun fetchDirectoryLastModifiedMap(
        pat: String,
        ownerRepoInput: String,
        branch: String,
        paths: List<String>
    ): Map<String, String> = withContext(Dispatchers.IO) {
        if (paths.isEmpty()) return@withContext emptyMap()
        val repo = parseOwnerRepo(ownerRepoInput)
        val ref = URLEncoder.encode(branch.trim().ifBlank { "main" }, "UTF-8")
        val sem = Semaphore(6)
        val parser = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        val formatter = SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()).apply { timeZone = TimeZone.getDefault() }
        coroutineScope {
            paths.map { itemPath ->
                async {
                    sem.withPermit {
                        val dateStr = runCatching {
                            val encoded = URLEncoder.encode(itemPath, "UTF-8")
                            val resp = apiRequest(
                                "GET",
                                "https://api.github.com/repos/$repo/commits?sha=$ref&path=$encoded&per_page=1",
                                pat,
                                null
                            )
                            val arr = JSONArray(resp)
                            val iso = arr.optJSONObject(0)
                                ?.optJSONObject("commit")
                                ?.optJSONObject("committer")
                                ?.optString("date")
                                .orEmpty()
                            if (iso.isNotBlank()) {
                                val parsed = synchronized(parser) { parser.parse(iso) }
                                if (parsed != null) synchronized(formatter) { formatter.format(parsed) } else ""
                            } else ""
                        }.getOrDefault("")
                        itemPath to dateStr
                    }
                }
            }.awaitAll().filter { it.second.isNotBlank() }.toMap()
        }
    }

    fun buildRawFileUrl(
        ownerRepoInput: String,
        branch: String,
        path: String
    ): String {
        val repo = runCatching { parseOwnerRepo(ownerRepoInput) }.getOrElse { ownerRepoInput.trim() }
        val cleanBranch = URLEncoder.encode(branch.trim().ifBlank { "main" }, "UTF-8").replace("+", "%20")
        val encodedPath = encodeGitHubPath(path)
        return "https://raw.githubusercontent.com/$repo/$cleanBranch/$encodedPath"
    }

    suspend fun fetchRepoFileText(
        pat: String,
        ownerRepoInput: String,
        branch: String,
        path: String
    ): Result<Pair<String, String>> = withContext(Dispatchers.IO) {
        runCatching {
            val repo = parseOwnerRepo(ownerRepoInput)
            val encodedPath = encodeGitHubPath(path)
            val ref = URLEncoder.encode(branch.trim().ifBlank { "main" }, "UTF-8")
            val resp = apiRequest("GET", "https://api.github.com/repos/$repo/contents/$encodedPath?ref=$ref", pat, null)
            val obj = JSONObject(resp)
            val size = obj.optLong("size")
            require(size <= 100L * 1024L * 1024L) { "文件超过 GitHub 单文件上限 (100MB)，暂不支持在线编辑" }
            val sha = obj.optString("sha")
            var b64 = obj.optString("content").replace("\n", "").trim()
            if (b64.isBlank() && sha.isNotBlank()) {
                // 超过 1MB 时 GitHub Contents API 不直接返回 content，改用 Git Blobs API 拉取
                val blobResp = apiRequest("GET", "https://api.github.com/repos/$repo/git/blobs/$sha", pat, null)
                b64 = JSONObject(blobResp).optString("content").replace("\n", "").trim()
            }
            val text = String(Base64.decode(b64, Base64.DEFAULT), Charsets.UTF_8)
            sha to text
        }
    }

    suspend fun uploadRepoFileBytes(
        pat: String,
        ownerRepoInput: String,
        branch: String,
        path: String,
        bytes: ByteArray,
        knownSha: String? = null,
        message: String = ""
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val repo = parseOwnerRepo(ownerRepoInput)
            val cleanBranch = branch.trim().ifBlank { "main" }
            val encodedPath = encodeGitHubPath(path)
            val resolvedSha = knownSha?.takeIf { it.isNotBlank() } ?: runCatching {
                val metaResp = apiRequest(
                    "GET",
                    "https://api.github.com/repos/$repo/contents/$encodedPath?ref=${java.net.URLEncoder.encode(cleanBranch, "UTF-8")}",
                    pat,
                    null
                )
                JSONObject(metaResp).optString("sha").takeIf { it.isNotBlank() }
            }.getOrNull()
            val encodedContent = Base64.encodeToString(bytes, Base64.NO_WRAP)
            val body = JSONObject().apply {
                put("message", message.trim().ifBlank { "Upload $path via PushGit" })
                put("content", encodedContent)
                put("branch", cleanBranch)
                if (!resolvedSha.isNullOrBlank()) put("sha", resolvedSha)
            }.toString()
            val resp = apiRequest("PUT", "https://api.github.com/repos/$repo/contents/$encodedPath", pat, body)
            JSONObject(resp).optJSONObject("commit")?.optString("sha").orEmpty().ifBlank { "committed" }
        }
    }

    suspend fun updateRepoFile(
        pat: String,
        ownerRepoInput: String,
        branch: String,
        path: String,
        sha: String?,
        content: String,
        message: String
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val repo = parseOwnerRepo(ownerRepoInput)
            val encodedPath = encodeGitHubPath(path)
            val encodedContent = Base64.encodeToString(content.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
            val body = JSONObject().apply {
                put("message", message.trim().ifBlank { "Update $path via PushGit" })
                put("content", encodedContent)
                put("branch", branch.trim().ifBlank { "main" })
                if (!sha.isNullOrBlank()) put("sha", sha)
            }.toString()
            val resp = apiRequest("PUT", "https://api.github.com/repos/$repo/contents/$encodedPath", pat, body)
            JSONObject(resp).optJSONObject("commit")?.optString("sha").orEmpty().ifBlank { "committed" }
        }
    }

    suspend fun downloadRepoDirectoryZip(
        pat: String,
        ownerRepoInput: String,
        branch: String,
        dirPath: String
    ): Result<Pair<String, ByteArray>> = withContext(Dispatchers.IO) {
        runCatching {
            val repo = parseOwnerRepo(ownerRepoInput)
            val cleanBranch = branch.trim().ifBlank { "main" }
            val encodedBranch = java.net.URLEncoder.encode(cleanBranch, "UTF-8").replace("+", "%20")
            var currentUrl = "https://api.github.com/repos/$repo/zipball/$encodedBranch"
            var rawZipBytes: ByteArray? = null
            for (hop in 0 until 6) {
                val u = URL(currentUrl)
                val conn = (u.openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    instanceFollowRedirects = false
                    connectTimeout = 20000
                    readTimeout = 120000
                    setRequestProperty("User-Agent", "Jools-PushGit/1.0")
                    val host = u.host.lowercase()
                    if (host.endsWith("github.com") && !host.contains("codeload")) {
                        setRequestProperty("Accept", "application/vnd.github+json")
                        setRequestProperty("Authorization", "Bearer ${pat.trim()}")
                    }
                }
                try {
                    val code = conn.responseCode
                    if (code in 300..399) {
                        val loc = conn.getHeaderField("Location")
                            ?: throw IllegalStateException("下载重定向地址缺失")
                        currentUrl = URL(u, loc).toString()
                        continue
                    }
                    if (code !in 200..299) {
                        val err = conn.errorStream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
                        throw IllegalStateException("下载压缩包失败 (HTTP $code): ${err.take(120)}")
                    }
                    rawZipBytes = conn.inputStream.use { it.readBytes() }
                    break
                } finally {
                    conn.disconnect()
                }
            }
            val zipData = rawZipBytes ?: throw IllegalStateException("下载重定向次数过多")

            val cleanDir = dirPath.trim().trim('/')
            val targetPrefix = if (cleanDir.isEmpty()) "" else "$cleanDir/"
            val outBaos = java.io.ByteArrayOutputStream()
            var fileCount = 0
            java.util.zip.ZipOutputStream(outBaos).use { zos ->
                ZipInputStream(java.io.ByteArrayInputStream(zipData)).use { zis ->
                    val buf = ByteArray(16384)
                    while (true) {
                        val entry = zis.nextEntry ?: break
                        if (entry.isDirectory) {
                            zis.closeEntry()
                            continue
                        }
                        val fullName = entry.name.replace("\\", "/")
                        val slashIdx = fullName.indexOf('/')
                        if (slashIdx < 0 || slashIdx + 1 >= fullName.length) {
                            zis.closeEntry()
                            continue
                        }
                        val relFromRepo = fullName.substring(slashIdx + 1)
                        val relOut = if (targetPrefix.isEmpty()) {
                            relFromRepo
                        } else if (relFromRepo.startsWith(targetPrefix)) {
                            relFromRepo.removePrefix(targetPrefix)
                        } else {
                            zis.closeEntry()
                            continue
                        }
                        if (relOut.isBlank()) {
                            zis.closeEntry()
                            continue
                        }
                        zos.putNextEntry(java.util.zip.ZipEntry(relOut))
                        while (true) {
                            val r = zis.read(buf)
                            if (r <= 0) break
                            zos.write(buf, 0, r)
                        }
                        zos.closeEntry()
                        zis.closeEntry()
                        fileCount++
                    }
                }
            }
            if (fileCount == 0) {
                throw IllegalStateException("当前目录为空，无可打包文件")
            }
            val baseName = (if (cleanDir.isEmpty()) repo.substringAfter('/') else cleanDir.substringAfterLast('/'))
                .replace(Regex("[\\\\/:*?\"<>|]"), "_")
                .ifBlank { "repo" }
            val safeBranch = cleanBranch.replace(Regex("[\\\\/:*?\"<>|]"), "_")
            "${baseName}_${safeBranch}.zip" to outBaos.toByteArray()
        }
    }

    suspend fun renameRepoEntry(
        pat: String,
        ownerRepoInput: String,
        branch: String,
        oldPath: String,
        newPath: String,
        isDir: Boolean
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val repo = parseOwnerRepo(ownerRepoInput)
            val cleanBranch = branch.trim().ifBlank { "main" }
            val cleanOld = oldPath.trim().trim('/')
            val cleanNew = newPath.trim().trim('/')
            require(cleanOld.isNotBlank() && cleanNew.isNotBlank()) { "名称不能为空" }
            require(cleanOld != cleanNew) { "新名称与原名称相同" }

            val encodedBranch = java.net.URLEncoder.encode(cleanBranch, "UTF-8").replace("+", "%20")
            val refResp = JSONObject(apiRequest("GET", "https://api.github.com/repos/$repo/git/ref/heads/$encodedBranch", pat, null))
            val commitSha = refResp.getJSONObject("object").getString("sha")

            val commitResp = JSONObject(apiRequest("GET", "https://api.github.com/repos/$repo/git/commits/$commitSha", pat, null))
            val treeSha = commitResp.getJSONObject("tree").getString("sha")

            val treeResp = JSONObject(apiRequest("GET", "https://api.github.com/repos/$repo/git/trees/$treeSha?recursive=1", pat, null))
            val treeArr = treeResp.getJSONArray("tree")

            val changes = org.json.JSONArray()
            var movedCount = 0
            val oldPrefix = "$cleanOld/"
            val newPrefix = "$cleanNew/"

            for (i in 0 until treeArr.length()) {
                val entry = treeArr.getJSONObject(i)
                if (entry.optString("type") != "blob") continue
                val entryPath = entry.optString("path")
                if (entryPath == cleanNew || entryPath.startsWith(newPrefix)) {
                    throw IllegalStateException("目标路径已存在: $cleanNew")
                }
            }

            for (i in 0 until treeArr.length()) {
                val entry = treeArr.getJSONObject(i)
                if (entry.optString("type") != "blob") continue
                val entryPath = entry.optString("path")
                val mode = entry.optString("mode", "100644")
                val blobSha = entry.optString("sha")
                val matched = if (isDir) entryPath.startsWith(oldPrefix) else entryPath == cleanOld
                if (matched) {
                    val targetPath = if (isDir) newPrefix + entryPath.removePrefix(oldPrefix) else cleanNew
                    changes.put(JSONObject().apply {
                        put("path", targetPath)
                        put("mode", mode)
                        put("type", "blob")
                        put("sha", blobSha)
                    })
                    changes.put(JSONObject().apply {
                        put("path", entryPath)
                        put("mode", mode)
                        put("type", "blob")
                        put("sha", JSONObject.NULL)
                    })
                    movedCount++
                }
            }

            if (movedCount == 0) {
                throw IllegalStateException("未找到可重命名的内容")
            }

            val newTreeBody = JSONObject().apply {
                put("base_tree", treeSha)
                put("tree", changes)
            }.toString()
            val newTreeResp = JSONObject(apiRequest("POST", "https://api.github.com/repos/$repo/git/trees", pat, newTreeBody))
            val newTreeSha = newTreeResp.getString("sha")

            val newCommitBody = JSONObject().apply {
                put("message", "Rename $cleanOld to $cleanNew via PushGit")
                put("tree", newTreeSha)
                put("parents", org.json.JSONArray().put(commitSha))
            }.toString()
            val newCommitResp = JSONObject(apiRequest("POST", "https://api.github.com/repos/$repo/git/commits", pat, newCommitBody))
            val newCommitSha = newCommitResp.getString("sha")

            val updateRefBody = JSONObject().apply {
                put("sha", newCommitSha)
                put("force", false)
            }.toString()
            apiRequest("PATCH", "https://api.github.com/repos/$repo/git/refs/heads/$encodedBranch", pat, updateRefBody)
            newCommitSha
        }
    }

    suspend fun deleteRepoFile(
        pat: String,
        ownerRepoInput: String,
        branch: String,
        path: String,
        sha: String,
        message: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val repo = parseOwnerRepo(ownerRepoInput)
            val encodedPath = encodeGitHubPath(path)
            val body = JSONObject().apply {
                put("message", message.trim().ifBlank { "Delete $path via PushGit" })
                put("sha", sha)
                put("branch", branch.trim().ifBlank { "main" })
            }.toString()
            apiRequest("DELETE", "https://api.github.com/repos/$repo/contents/$encodedPath", pat, body)
            Unit
        }
    }

    private fun computeGitBlobSha1(bytes: ByteArray): String {
        val header = "blob ${bytes.size}\u0000".toByteArray(Charsets.UTF_8)
        val md = MessageDigest.getInstance("SHA-1")
        md.update(header)
        md.update(bytes)
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    private fun apiRequest(method: String, urlStr: String, pat: String, jsonBody: String?): String {
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            requestMethod = if (method == "PATCH") "POST" else method
            if (method == "PATCH") {
                setRequestProperty("X-HTTP-Method-Override", "PATCH")
            }
            useCaches = false
            connectTimeout = 15000
            readTimeout = 120000
            if (method == "GET") {
                setRequestProperty("Cache-Control", "no-cache, no-store, must-revalidate")
                setRequestProperty("Pragma", "no-cache")
            }
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("Authorization", "Bearer ${pat.trim()}")
            setRequestProperty("User-Agent", "Jools-PushGit/1.0")
            if (jsonBody != null) {
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
            }
        }
        try {
            if (jsonBody != null) {
                conn.outputStream.use { it.write(jsonBody.toByteArray(Charsets.UTF_8)) }
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            if (code !in 200..299) {
                val msg = runCatching { JSONObject(text).optString("message") }.getOrNull().orEmpty()
                throw IllegalStateException("GitHub API $code: ${msg.ifBlank { text.take(120) }}")
            }
            return text
        } finally {
            conn.disconnect()
        }
    }

    companion object {
        private const val PREFS_NAME = "jools_pushgit_prefs"
        private const val KEY_PAT = "pat"
        private const val KEY_REPO = "repo"
        private const val KEY_BRANCH = "branch"
        private const val KEY_MSG = "commit_msg"
        private const val KEY_SAVED_TOKENS = "saved_tokens"
        private const val KEY_PICKER_MODE = "last_picker_mode"
    }
}
