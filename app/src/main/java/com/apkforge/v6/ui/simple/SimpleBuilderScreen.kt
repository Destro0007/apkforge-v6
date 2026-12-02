package com.apkforge.v6.ui.simple

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import com.apkforge.v6.data.model.BuildStatus
import com.apkforge.v6.data.model.Project
import com.apkforge.v6.data.model.SourceFile
import com.apkforge.v6.domain.build.ProjectAssembler
import com.apkforge.v6.ui.AppViewModel
import com.apkforge.v6.ui.buildconsole.BuildViewModel
import kotlinx.coroutines.launch

/** Package name derived from the app name. */
fun simplePackage(appName: String): String {
    val tail = appName.lowercase().filter { it.isLetterOrDigit() }.ifEmpty { "myapp" }
    val safe = if (tail.first().isDigit()) "app$tail" else tail
    return "com.apkforge.user.${safe.take(20)}"
}

/** The prompt the user pastes into any AI chat. */
fun simplePrompt(appName: String, description: String): String {
    val pkg = simplePackage(appName)
    return """
Write a complete Android app called "$appName".

What it does: $description

Strict rules:
- Kotlin + Jetpack Compose + Material 3 only. No extra libraries, no internet, no database.
- Put EVERYTHING in ONE file named MainActivity.kt.
- The first line must be: package $pkg
- Include class MainActivity : ComponentActivity() that calls setContent { }.
- Use only these libraries: androidx.activity.compose, androidx.compose.foundation, androidx.compose.material3, androidx.compose.runtime, androidx.compose.ui, androidx.compose.material.icons (core icons only).
- The code must be complete and compile as-is. No TODO, no placeholders.
- Keep it simple and good-looking. Support light and dark theme.

Reply with ONLY the code in a single code block. No explanation.
""".trim()
}

/** Turn what the user pasted into project files. */
fun simpleFiles(projectId: Long, pkg: String, main: String, extra: String): List<SourceFile> {
    fun clean(s: String) = s.lines().filterNot { it.trim().startsWith("```") }.joinToString("\n").trim()
    val dir = "java/" + pkg.replace('.', '/')
    val out = mutableListOf<SourceFile>()
    for ((text, fallback) in listOf(main to "MainActivity.kt", extra to "Extra.kt")) {
        val c = clean(text)
        if (c.isBlank()) continue
        if (Regex("(?im)^\\s*###\\s*FILE\\s*:").containsMatchIn(c)) {
            out += ProjectAssembler.parseAiResponse(projectId, c)
        } else {
            out += SourceFile(projectId = projectId, path = "$dir/$fallback", content = c)
        }
    }
    return out
}

private fun copyText(ctx: Context, label: String, text: String) {
    val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText(label, text))
}

private fun pasteText(ctx: Context): String {
    val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    return cm.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(ctx)?.toString().orEmpty()
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SimpleBuilderScreen(vm: AppViewModel, onOpenSettings: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val buildVm: BuildViewModel = viewModel()

    var tab by rememberSaveable { mutableIntStateOf(0) }
    var appName by rememberSaveable { mutableStateOf("") }
    var desc by rememberSaveable { mutableStateOf("") }
    var mainCode by rememberSaveable { mutableStateOf("") }
    var extraCode by rememberSaveable { mutableStateOf("") }
    var projectId by rememberSaveable { mutableLongStateOf(0L) }
    var note by remember { mutableStateOf("") }

    val status by buildVm.status.collectAsState()
    val stage by buildVm.stage.collectAsState()
    val running by buildVm.progress.collectAsState()
    val apk by buildVm.apkFile.collectAsState()
    val err by buildVm.error.collectAsState()
    val log by buildVm.log.collectAsState()

    Scaffold(topBar = { TopAppBar(title = { Text("APK Builder") }) }) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            TabRow(selectedTabIndex = tab) {
                listOf("1 Idea", "2 Code", "3 Build").forEachIndexed { i, t ->
                    Tab(selected = tab == i, onClick = { tab = i }, text = { Text(t) })
                }
            }
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                when (tab) {
                    0 -> {
                        OutlinedTextField(appName, { appName = it }, label = { Text("App name") },
                            singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(desc, { desc = it }, label = { Text("What should the app do?") },
                            minLines = 4, modifier = Modifier.fillMaxWidth())
                        val ready = appName.isNotBlank() && desc.isNotBlank()
                        Button(onClick = {
                            copyText(ctx, "prompt", simplePrompt(appName.trim(), desc.trim()))
                            note = "Prompt copied. Paste it into ChatGPT, Gemini or any AI, then copy its code."
                        }, enabled = ready, modifier = Modifier.fillMaxWidth()) { Text("Copy AI prompt") }
                        if (ready) {
                            Text("Preview", style = MaterialTheme.typography.labelMedium)
                            Text(simplePrompt(appName.trim(), desc.trim()), fontSize = 12.sp, fontFamily = FontFamily.Monospace)
                        }
                        if (note.isNotBlank()) Text(note, color = MaterialTheme.colorScheme.primary)
                        OutlinedButton(onClick = { tab = 1 }, enabled = ready, modifier = Modifier.fillMaxWidth()) { Text("Next: paste the code") }
                    }
                    1 -> {
                        Text("Paste the code the AI gave you.", fontWeight = FontWeight.SemiBold)
                        OutlinedTextField(mainCode, { mainCode = it }, label = { Text("Main code (MainActivity.kt)") },
                            minLines = 8, maxLines = 14, modifier = Modifier.fillMaxWidth(),
                            textStyle = androidx.compose.ui.text.TextStyle(fontFamily = FontFamily.Monospace, fontSize = 12.sp))
                        OutlinedButton(onClick = { mainCode = pasteText(ctx) }, modifier = Modifier.fillMaxWidth()) { Text("Paste from clipboard") }
                        OutlinedTextField(extraCode, { extraCode = it }, label = { Text("More code (optional)") },
                            minLines = 3, maxLines = 8, modifier = Modifier.fillMaxWidth(),
                            textStyle = androidx.compose.ui.text.TextStyle(fontFamily = FontFamily.Monospace, fontSize = 12.sp))
                        OutlinedButton(onClick = { extraCode = pasteText(ctx) }, modifier = Modifier.fillMaxWidth()) { Text("Paste from clipboard") }
                        Button(onClick = { tab = 2 }, enabled = mainCode.isNotBlank(), modifier = Modifier.fillMaxWidth()) { Text("Next: build") }
                    }
                    else -> {
                        val ready = appName.isNotBlank() && mainCode.isNotBlank()
                        if (!ready) Text("Fill in the app name (step 1) and paste the code (step 2) first.")
                        Button(onClick = {
                            scope.launch {
                                val github = vm.buildGitHubClient()
                                if (github == null) {
                                    vm.showMessage("Connect GitHub first: Settings → Connect GitHub.")
                                    onOpenSettings(); return@launch
                                }
                                val declared = Regex("(?m)^\\s*package\\s+([\\w.]+)").find(mainCode)?.groupValues?.get(1)
                                val pkg = declared ?: simplePackage(appName)
                                var p = if (projectId > 0) vm.repo.getProject(projectId) else null
                                if (p == null || p.applicationId != pkg) {
                                    val id = vm.repo.createProject(Project(name = appName.trim(), applicationId = pkg, description = desc))
                                    projectId = id
                                    p = vm.repo.getProject(id)!!
                                }
                                val files = simpleFiles(p.id, pkg, mainCode, extraCode)
                                if (files.isEmpty()) { vm.showMessage("No code found. Paste it in step 2."); return@launch }
                                vm.repo.replaceAllFiles(p.id, files)
                                buildVm.startBuild(repo = vm.repo, project = p, files = vm.repo.getFiles(p.id),
                                    buildType = "debug", github = github, aiProvider = null, aiModel = "",
                                    autoFix = false, maxRetries = 0)
                            }
                        }, enabled = ready && !running, modifier = Modifier.fillMaxWidth()) {
                            Text(if (running) "Building…" else "Build APK")
                        }
                        if (running) {
                            LinearProgressIndicator(Modifier.fillMaxWidth())
                            Text(stage.ifBlank { "Starting…" })
                            OutlinedButton(onClick = { buildVm.cancelBuild() }) { Text("Cancel") }
                        }
                        apk?.let { f ->
                            Text("✅ APK ready (${f.length() / 1024} KB)", fontWeight = FontWeight.Bold)
                            Button(onClick = { buildVm.installApk(ctx, f) }, modifier = Modifier.fillMaxWidth()) { Text("Install") }
                            OutlinedButton(onClick = {
                                val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", f)
                                val i = Intent(Intent.ACTION_SEND).apply {
                                    type = "application/vnd.android.package-archive"
                                    putExtra(Intent.EXTRA_STREAM, uri)
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                }
                                ctx.startActivity(Intent.createChooser(i, "Save or share APK").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                            }, modifier = Modifier.fillMaxWidth()) { Text("Save / share APK file") }
                        }
                        if (!running && apk == null && (status == BuildStatus.FAILED || err != null)) {
                            Text("Build failed", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
                            Text("Copy the error below, paste it to the AI and ask for fixed code, then paste again in step 2.")
                            val tail = (err ?: "") + "\n" + log.lines().takeLast(25).joinToString("\n")
                            Text(tail.trim(), fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                            OutlinedButton(onClick = { copyText(ctx, "error", tail.trim()) }, modifier = Modifier.fillMaxWidth()) { Text("Copy error") }
                        }
                    }
                }
            }
        }
    }
}
