package com.apkforge.v6

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@Composable
fun CloudBuildScreen() {
    val ctx = LocalContext.current
    val prefs = remember { ctx.getSharedPreferences("apkforge_cloud", Context.MODE_PRIVATE) }
    val scope = rememberCoroutineScope()

    var token by remember { mutableStateOf(prefs.getString("token", "") ?: "") }
    var repo by remember { mutableStateOf(prefs.getString("repo", "") ?: "") }
    var appName by remember { mutableStateOf("My App") }
    var pkg by remember { mutableStateOf("com.example.myapp") }
    var idea by remember { mutableStateOf("") }
    var pasted by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var apk by remember { mutableStateOf<File?>(null) }
    var testIt by remember { mutableStateOf(true) }
    var testResult by remember { mutableStateOf("") }

    fun run(block: suspend () -> Unit) {
        if (busy) return
        busy = true
        scope.launch {
            try { block() } catch (e: Exception) { status = "Problem: ${e.message}" }
            busy = false
        }
    }
    fun say(s: String) { status = s }

    Column(Modifier.fillMaxWidth().padding(top = 22.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Cloud Build", fontSize = 28.sp)
        Text("Paste AI-written app code, build the APK on GitHub for free, install it here.", fontSize = 13.sp)

        Text("1. Connect GitHub", fontSize = 16.sp)
        Text("Create a token at github.com → Settings → Developer settings → Personal access tokens (classic) with 'repo' and 'workflow' ticked. It stays on this phone.", fontSize = 12.sp)
        OutlinedTextField(token, { token = it.trim() }, label = { Text("GitHub token") },
            visualTransformation = PasswordVisualTransformation(), singleLine = true, modifier = Modifier.fillMaxWidth())
        Button(enabled = !busy && token.isNotBlank(), onClick = {
            run {
                val b = CloudBuilder(ctx, token)
                val full = withContext(Dispatchers.IO) {
                    val user = b.login()
                    b.setup(user, "apkforge-cloud") { p -> status = p }
                }
                repo = full
                prefs.edit().putString("token", token).putString("repo", full).apply()
                say("Connected. Builder repo: $full")
            }
        }) { Text(if (repo.isEmpty()) "Connect and set up builder" else "Reconnect / update builder") }

        Text("2. Describe your app", fontSize = 16.sp)
        OutlinedTextField(idea, { idea = it }, label = { Text("What should the app do?") }, modifier = Modifier.fillMaxWidth())
        OutlinedButton(onClick = {
            val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText("prompt", CloudBuilder.AI_PROMPT + idea + "\nThe package name is $pkg."))
            say("Prompt copied. Paste it into any AI chat, then paste its answer below.")
        }) { Text("Copy AI prompt") }
        OutlinedTextField(appName, { appName = it }, label = { Text("App name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(pkg, { pkg = it.trim() }, label = { Text("Package name") }, singleLine = true, modifier = Modifier.fillMaxWidth())

        Text("3. Paste the AI's answer", fontSize = 16.sp)
        OutlinedTextField(pasted, { pasted = it }, label = { Text("=== FILE: … === blocks") },
            modifier = Modifier.fillMaxWidth().heightIn(min = 140.dp))

        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            Switch(checked = testIt, onCheckedChange = { testIt = it })
            Spacer(Modifier.width(10.dp))
            Text("Test in an emulator first (adds about 5 minutes)", fontSize = 13.sp)
        }
        Button(enabled = !busy && repo.isNotEmpty() && pasted.isNotBlank(), onClick = {
            run {
                val files = CloudBuilder.parseFiles(pasted)
                if (files.keys.none { it.endsWith("AndroidManifest.xml") }) throw IllegalStateException("No AndroidManifest.xml found. Check the paste has '=== FILE: path ===' lines.")
                if (!Regex("[a-z][a-z0-9_]*(\\.[a-z][a-z0-9_]*)+").matches(pkg)) throw IllegalStateException("Package name must look like com.example.app (lowercase).")
                val id = "p" + System.currentTimeMillis()
                val b = CloudBuilder(ctx, token)
                val file = withContext(Dispatchers.IO) {
                    b.sendProject(repo, id, pkg, appName, files) { p -> status = p }
                    b.dispatch(repo, id, testIt)
                    b.waitForApk(repo, id, testIt) { p -> status = p }
                }
                apk = file.first
                testResult = file.second
                say("Done! APK ready (${file.first.length() / 1024} KB). Tap Install.")
            }
        }) { Text("4. Build APK") }

        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        if (status.isNotEmpty()) Text(status, fontSize = 13.sp)

        if (testResult.isNotEmpty()) Text("Emulator test: $testResult", fontSize = 14.sp)
        apk?.let { f ->
            Button(onClick = {
                val uri: Uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", f)
                val i = Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                ctx.startActivity(i)
            }) { Text("Install APK") }
        }
        Spacer(Modifier.height(24.dp))
    }
}
