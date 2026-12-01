package com.apkforge.v6.domain.github

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/** REST API calls against api.github.com. All calls are synchronous (call from a coroutine). */
class GitHubClient(private val token: String) {

    companion object {
        private val client = OkHttpClient.Builder()
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(120, TimeUnit.SECONDS)
            .writeTimeout(60, TimeUnit.SECONDS)
            .build()
        private val JSON_TYPE = "application/json; charset=utf-8".toMediaType()
        private const val API = "https://api.github.com"
    }

    private fun req(url: String) = Request.Builder()
        .url(url)
        .header("Authorization", "Bearer $token")
        .header("Accept", "application/vnd.github+json")
        .header("X-GitHub-Api-Version", "2022-11-28")

    private fun get(url: String): JSONObject {
        val resp = client.newCall(req(url).build()).execute()
        val body = resp.body?.string() ?: ""
        if (!resp.isSuccessful) handleError(resp.code, body, url)
        return JSONObject(body)
    }

    private fun getArray(url: String): JSONArray {
        val resp = client.newCall(req(url).build()).execute()
        val body = resp.body?.string() ?: ""
        if (!resp.isSuccessful) handleError(resp.code, body, url)
        return JSONArray(body)
    }

    private fun post(url: String, payload: JSONObject): JSONObject {
        val resp = client.newCall(
            req(url).post(payload.toString().toRequestBody(JSON_TYPE)).build()
        ).execute()
        val body = resp.body?.string() ?: ""
        if (!resp.isSuccessful) handleError(resp.code, body, url)
        return JSONObject(body)
    }

    private fun patch(url: String, payload: JSONObject): JSONObject {
        val resp = client.newCall(
            req(url).patch(payload.toString().toRequestBody(JSON_TYPE)).build()
        ).execute()
        val body = resp.body?.string() ?: ""
        if (!resp.isSuccessful) handleError(resp.code, body, url)
        return JSONObject(body)
    }

    private fun handleError(code: Int, body: String, url: String): Nothing {
        val msg = try { JSONObject(body).optString("message", "") } catch (e: Exception) { "" }
        throw ApiException(code, msg.ifBlank { "HTTP $code on $url" }, url)
    }

    // ── User ───────────────────────────────────────────────────
    fun whoAmI(): String = get("$API/user").getString("login")
    fun getAuthenticatedUser(): String = whoAmI()

    // ── Repos ──────────────────────────────────────────────────
    /** Create or verify a private repo. Returns "owner/repo". */
    fun ensureRepo(owner: String, repoName: String): String {
        try {
            get("$API/repos/$owner/$repoName")
            return "$owner/$repoName"
        } catch (e: ApiException) {
            if (e.code != 404) throw e
        }
        post("$API/user/repos", JSONObject()
            .put("name", repoName)
            .put("private", true)
            .put("auto_init", true)
            .put("description", "APKForge build repository")
        )
        return "$owner/$repoName"
    }

    fun listRepos(owner: String): List<RepoInfo> {
        val arr = getArray("$API/user/repos?per_page=100&sort=updated")
        return (0 until arr.length()).map { i ->
            val j = arr.getJSONObject(i)
            RepoInfo(
                fullName  = j.getString("full_name"),
                isPrivate = j.getBoolean("private"),
                updatedAt = j.optString("updated_at"),
                htmlUrl   = j.optString("html_url")
            )
        }
    }

    // ── Commits ────────────────────────────────────────────────
    /**
     * Commits a list of files to [repo] in a single commit.
     * Existing files not in [files] but matching [deletePrefix] are removed.
     */
    fun commitFiles(
        repo: String,
        branch: String,
        commitMessage: String,
        files: Map<String, String>,   // path -> content
        deletePrefix: String = ""
    ) {
        val baseTree: String
        val parentSha: String
        try {
            val refJ = get("$API/repos/$repo/git/refs/heads/$branch")
            parentSha = refJ.getJSONObject("object").getString("sha")
            val commitJ = get("$API/repos/$repo/git/commits/$parentSha")
            baseTree = commitJ.getJSONObject("tree").getString("sha")
        } catch (e: ApiException) {
            // Branch might not exist — initialize
            initRepo(repo, branch, files, commitMessage)
            return
        }

        // Compute deletions
        val deleteFiles = mutableListOf<JSONObject>()
        if (deletePrefix.isNotBlank()) {
            try {
                val treeJ = get("$API/repos/$repo/git/trees/$baseTree?recursive=1")
                val treeArr = treeJ.getJSONArray("tree")
                for (i in 0 until treeArr.length()) {
                    val entry = treeArr.getJSONObject(i)
                    val p = entry.optString("path", "")
                    if (p.startsWith(deletePrefix) && entry.optString("type") == "blob" && !files.containsKey(p)) {
                        deleteFiles.add(JSONObject().put("path", p).put("mode", "100644").put("type", "blob").putOpt("sha", null as Any?))
                    }
                }
            } catch (_: Exception) {}
        }

        // Create blobs
        val treeEntries = JSONArray()
        for ((path, content) in files) {
            val blobJ = post("$API/repos/$repo/git/blobs", JSONObject()
                .put("content", content)
                .put("encoding", "utf-8")
            )
            treeEntries.put(JSONObject()
                .put("path", path)
                .put("mode", "100644")
                .put("type", "blob")
                .put("sha", blobJ.getString("sha"))
            )
        }
        for (d in deleteFiles) treeEntries.put(d)

        val newTree = post("$API/repos/$repo/git/trees", JSONObject()
            .put("base_tree", baseTree)
            .put("tree", treeEntries)
        ).getString("sha")

        val newCommit = post("$API/repos/$repo/git/commits", JSONObject()
            .put("message", commitMessage)
            .put("tree", newTree)
            .put("parents", JSONArray().put(parentSha))
        ).getString("sha")

        patch("$API/repos/$repo/git/refs/heads/$branch", JSONObject()
            .put("sha", newCommit)
            .put("force", false)
        )
    }

    private fun initRepo(repo: String, branch: String, files: Map<String, String>, message: String) {
        // push README first to initialize, then commit all files
        try {
            val blobs = JSONArray()
            for ((path, content) in files) {
                val blobJ = post("$API/repos/$repo/git/blobs", JSONObject()
                    .put("content", content).put("encoding", "utf-8"))
                blobs.put(JSONObject().put("path", path).put("mode", "100644")
                    .put("type", "blob").put("sha", blobJ.getString("sha")))
            }
            val tree = post("$API/repos/$repo/git/trees", JSONObject().put("tree", blobs)).getString("sha")
            val commit = post("$API/repos/$repo/git/commits", JSONObject()
                .put("message", message).put("tree", tree).put("parents", JSONArray())
            ).getString("sha")
            post("$API/repos/$repo/git/refs", JSONObject()
                .put("ref", "refs/heads/$branch").put("sha", commit))
        } catch (e: Exception) {
            throw IllegalStateException("Failed to initialize repo: ${e.message}")
        }
    }

    // ── Actions / Workflow ─────────────────────────────────────
    fun dispatchWorkflow(repo: String, workflow: String, branch: String, inputs: Map<String, String> = emptyMap()) {
        val inputsJ = JSONObject()
        inputs.forEach { (k, v) -> inputsJ.put(k, v) }
        post("$API/repos/$repo/actions/workflows/$workflow/dispatches",
            JSONObject().put("ref", branch).put("inputs", inputsJ))
    }

    fun latestRun(repo: String, workflow: String? = null): WorkflowRun? {
        val url = buildString {
            append("$API/repos/$repo/actions/runs?per_page=5")
            if (workflow != null) append("&event=push")
        }
        val arr = get(url).optJSONArray("workflow_runs") ?: return null
        for (i in 0 until arr.length()) {
            val r = arr.getJSONObject(i)
            if (workflow == null || r.optString("name").contains(workflow, ignoreCase = true))
                return parseRun(r)
        }
        return null
    }

    fun getRun(repo: String, runId: Long): WorkflowRun {
        return parseRun(get("$API/repos/$repo/actions/runs/$runId"))
    }

    fun cancelRun(repo: String, runId: Long) {
        val resp = client.newCall(
            req("$API/repos/$repo/actions/runs/$runId/cancel").post("".toRequestBody()).build()
        ).execute()
        resp.body?.close()
    }

    fun downloadApkZip(repo: String, runId: Long, artifactName: String): ByteArray {
        // List artifacts
        val arts = get("$API/repos/$repo/actions/runs/$runId/artifacts")
            .getJSONArray("artifacts")
        var artId = -1L
        for (i in 0 until arts.length()) {
            val a = arts.getJSONObject(i)
            if (a.getString("name") == artifactName) { artId = a.getLong("id"); break }
        }
        if (artId < 0) throw IllegalStateException("Artifact '$artifactName' not found in run $runId.")

        // The download is a redirect — follow it
        val resp = client.newCall(
            req("$API/repos/$repo/actions/artifacts/$artId/zip").build()
        ).execute()
        resp.use {
            if (!it.isSuccessful) throw IllegalStateException("Artifact download failed: ${it.code}")
            return it.body?.bytes() ?: throw IllegalStateException("Empty artifact download.")
        }
    }

    /** Download any artifact by name (returns raw zip bytes). Alias for downloadApkZip. */
    fun downloadArtifactByName(repo: String, runId: Long, artifactName: String): ByteArray =
        downloadApkZip(repo, runId, artifactName)

    fun getRunLog(repo: String, runId: Long): String {
        val resp = client.newCall(req("$API/repos/$repo/actions/runs/$runId/logs").build()).execute()
        return resp.use { it.body?.string() ?: "" }
    }

    // ── Commits / History ──────────────────────────────────────
    fun listCommits(repo: String, branch: String = "main"): List<CommitInfo> {
        val arr = getArray("$API/repos/$repo/commits?sha=$branch&per_page=20")
        return (0 until arr.length()).map { i ->
            val j = arr.getJSONObject(i)
            val cm = j.getJSONObject("commit")
            CommitInfo(
                sha     = j.getString("sha").take(7),
                message = cm.getString("message").lines().first(),
                author  = cm.getJSONObject("author").optString("name"),
                date    = cm.getJSONObject("author").optString("date")
            )
        }
    }

    // ── Branches ───────────────────────────────────────────────
    fun listBranches(repo: String): List<String> {
        val arr = getArray("$API/repos/$repo/branches")
        return (0 until arr.length()).map { arr.getJSONObject(it).getString("name") }
    }

    // ── Helper parsers ─────────────────────────────────────────
    private fun parseRun(j: JSONObject) = WorkflowRun(
        id          = j.getLong("id"),
        runNumber   = j.optInt("run_number"),
        status      = j.optString("status"),        // queued|in_progress|completed
        conclusion  = j.optString("conclusion"),    // success|failure|cancelled|null
        name        = j.optString("name"),
        htmlUrl     = j.optString("html_url"),
        createdAt   = j.optString("created_at"),
        updatedAt   = j.optString("updated_at")
    )
}

// ── Data classes ───────────────────────────────────────────────
data class WorkflowRun(
    val id: Long,
    val runNumber: Int,
    val status: String,
    val conclusion: String,
    val name: String,
    val htmlUrl: String,
    val createdAt: String,
    val updatedAt: String
)

data class RepoInfo(val fullName: String, val isPrivate: Boolean, val updatedAt: String, val htmlUrl: String)
data class CommitInfo(val sha: String, val message: String, val author: String, val date: String)

class ApiException(val code: Int, message: String, val url: String = "") : Exception(message) {
    val friendly: String get() = when (code) {
        401 -> "GitHub token is invalid or expired."
        403 -> "Permission denied. Make sure your token has 'repo' and 'workflow' scopes."
        404 -> "Repository or resource not found."
        422 -> "GitHub rejected the request (${message})."
        429 -> "GitHub rate limit reached. Try again in a minute."
        else -> message ?: "HTTP $code"
    }
}
