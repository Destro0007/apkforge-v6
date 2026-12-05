package com.apkforge.v6

import android.content.Context
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/** Talks to GitHub with a personal access token: sets up a builder repo, sends a project, builds it, fetches the APK. */
class CloudBuilder(private val context: Context, private val token: String) {

    private fun call(method: String, url: String, body: JSONObject? = null, auth: Boolean = true): Pair<Int, String> {
        val c = URL(url).openConnection() as HttpURLConnection
        c.requestMethod = method
        c.connectTimeout = 20000
        c.readTimeout = 60000
        c.instanceFollowRedirects = false
        c.setRequestProperty("Accept", "application/vnd.github+json")
        if (auth) c.setRequestProperty("Authorization", "Bearer $token")
        if (body != null) {
            c.doOutput = true
            c.setRequestProperty("Content-Type", "application/json")
            c.outputStream.use { it.write(body.toString().toByteArray()) }
        }
        val code = c.responseCode
        val text = (if (code < 400) c.inputStream else c.errorStream)?.bufferedReader()?.readText() ?: ""
        return code to text
    }

    private val api = "https://api.github.com"

    fun login(): String {
        val (code, text) = call("GET", "$api/user")
        if (code != 200) throw IllegalStateException("Token rejected ($code). Create a token with 'repo' and 'workflow' access.")
        return JSONObject(text).getString("login")
    }

    private fun putFile(repo: String, path: String, content: ByteArray, msg: String) {
        val (c0, t0) = call("GET", "$api/repos/$repo/contents/$path")
        val body = JSONObject()
            .put("message", msg)
            .put("content", Base64.encodeToString(content, Base64.NO_WRAP))
        if (c0 == 200) body.put("sha", JSONObject(t0).getString("sha"))
        val (c, t) = call("PUT", "$api/repos/$repo/contents/$path", body)
        if (c !in 200..201) throw IllegalStateException("Upload of $path failed ($c): ${t.take(160)}")
    }

    /** Creates the private builder repo if missing and uploads the skeleton + workflow. */
    fun setup(user: String, repoName: String, progress: (String) -> Unit): String {
        val full = "$user/$repoName"
        val (c, _) = call("GET", "$api/repos/$full")
        if (c == 404) {
            progress("Creating private repo $full…")
            val (cc, tt) = call("POST", "$api/user/repos", JSONObject().put("name", repoName).put("private", true).put("auto_init", true))
            if (cc !in 200..201) throw IllegalStateException("Could not create repo ($cc): ${tt.take(160)}")
            Thread.sleep(2500)
        }
        val assets = context.assets
        assets.open("builder/files.txt").bufferedReader().readLines().filter { it.isNotBlank() }.forEach { p ->
            progress("Uploading $p")
            putFile(full, p, assets.open("builder/$p").readBytes(), "Add builder $p")
        }
        progress("Uploading workflow")
        putFile(full, ".github/workflows/build.yml", assets.open("builder/workflow.yml").readBytes(), "Add build workflow")
        return full
    }

    fun sendProject(repo: String, id: String, pkg: String, label: String, files: Map<String, String>, progress: (String) -> Unit) {
        putFile(repo, "projects/$id/package.txt", pkg.toByteArray(), "Project $id")
        putFile(repo, "projects/$id/label.txt", label.toByteArray(), "Project $id")
        files.forEach { (p, text) ->
            progress("Sending $p")
            putFile(repo, "projects/$id/$p", text.toByteArray(), "Project $id: $p")
        }
    }

    fun dispatch(repo: String, id: String, test: Boolean = false) {
        val (c, t) = call("POST", "$api/repos/$repo/actions/workflows/build.yml/dispatches",
            JSONObject().put("ref", "main").put("inputs", JSONObject().put("id", id).put("smoke", if (test) "true" else "false")))
        if (c != 204) throw IllegalStateException("Could not start build ($c): ${t.take(160)}")
    }

    /** Polls for the release "b-<id>" created when the build finishes. Returns the APK file, or throws with the error notes. */
    fun waitForApk(repo: String, id: String, test: Boolean, progress: (String) -> Unit): Pair<File, String> {
        val started = System.currentTimeMillis()
        // an old release for this id would be deleted by the workflow; remember its id so we do not pick it up early
        val old = releaseId(repo, id)
        while (System.currentTimeMillis() - started < 20 * 60 * 1000) {
            Thread.sleep(10000)
            val secs = (System.currentTimeMillis() - started) / 1000
            progress("Building in the cloud… ${secs}s")
            val (c, t) = call("GET", "$api/repos/$repo/releases/tags/b-$id")
            if (c != 200) continue
            val rel = JSONObject(t)
            if (rel.getLong("id") == old) continue
            val assets: JSONArray = rel.getJSONArray("assets")
            if (assets.length() == 0) throw IllegalStateException(rel.optString("body", "Build failed"))
            progress("Downloading APK…")
            val apkAsset = (0 until assets.length()).map { assets.getJSONObject(it) }.first { it.getString("name").endsWith(".apk") }
            val apk = download(apkAsset.getString("url"), id)
            if (!test) return apk to ""
            return apk to waitForTest(repo, id, progress)
        }
        throw IllegalStateException("Timed out waiting for the build.")
    }

    /** Waits for the emulator test to add a line "TEST: ..." to the release notes. */
    private fun waitForTest(repo: String, id: String, progress: (String) -> Unit): String {
        val started = System.currentTimeMillis()
        while (System.currentTimeMillis() - started < 15 * 60 * 1000) {
            progress("APK ready. Testing it in an emulator… ${(System.currentTimeMillis() - started) / 1000}s")
            Thread.sleep(10000)
            val (c, t) = call("GET", "$api/repos/$repo/releases/tags/b-$id")
            if (c != 200) continue
            val body = JSONObject(t).optString("body", "")
            val line = body.lines().firstOrNull { it.startsWith("TEST:") }
            if (line != null) return line.removePrefix("TEST:").trim()
        }
        return "Test did not finish in time (the APK is still fine to try)"
    }

    private fun releaseId(repo: String, id: String): Long {
        val (c, t) = call("GET", "$api/repos/$repo/releases/tags/b-$id")
        return if (c == 200) JSONObject(t).getLong("id") else -1L
    }

    private fun download(assetUrl: String, id: String): File {
        // Asset API redirects to a signed storage URL; follow manually and drop the Authorization header there.
        val c = URL(assetUrl).openConnection() as HttpURLConnection
        c.instanceFollowRedirects = false
        c.setRequestProperty("Accept", "application/octet-stream")
        c.setRequestProperty("Authorization", "Bearer $token")
        var code = c.responseCode
        var conn: HttpURLConnection = c
        if (code in 300..399) {
            val loc = c.getHeaderField("Location")
            conn = URL(loc).openConnection() as HttpURLConnection
            code = conn.responseCode
        }
        if (code != 200) throw IllegalStateException("Download failed ($code)")
        val dir = File(context.cacheDir, "apks").apply { mkdirs() }
        val out = File(dir, "app-$id.apk")
        conn.inputStream.use { i -> out.outputStream().use { o -> i.copyTo(o) } }
        return out
    }

    companion object {
        /** Splits text using blocks like: === FILE: app/src/main/AndroidManifest.xml === */
        fun parseFiles(text: String): Map<String, String> {
            val re = Regex("^=== FILE: (.+?) ===\\s*$", RegexOption.MULTILINE)
            val ms = re.findAll(text).toList()
            val out = LinkedHashMap<String, String>()
            ms.forEachIndexed { i, m ->
                val path = m.groupValues[1].trim().trimStart('/')
                if (path.contains("..") ) return@forEachIndexed
                val end = if (i + 1 < ms.size) ms[i + 1].range.first else text.length
                var body = text.substring(m.range.last + 1, end).trim('\n', '\r')
                body = body.removePrefix("```").substringAfter("\n", body).let { b ->
                    if (body.startsWith("```")) b.removeSuffix("```").trimEnd() else body
                }
                out[path] = body
            }
            return out
        }

        const val AI_PROMPT = "Write a complete simple Android app for me. Rules: plain Java or Kotlin using only android.* classes (no extra libraries), build the whole UI in code, minSdk 24. " +
            "Output ONLY files, each one starting with a line exactly like === FILE: app/src/main/AndroidManifest.xml === followed by the file content. " +
            "Required: app/src/main/AndroidManifest.xml (use android:label=\"@string/app_name\", a launcher activity with android:exported=\"true\", the theme @android:style/Theme.Material.NoActionBar) and the source file(s) under app/src/main/java/<package path>/. " +
            "Do not output build.gradle or settings files; they are added for you. The app I want: "
    }
}
