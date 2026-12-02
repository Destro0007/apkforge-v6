package com.apkforge.v6.ui.buildconsole

import androidx.compose.animation.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import com.apkforge.v6.data.model.BuildStatus
import com.apkforge.v6.data.model.Project
import com.apkforge.v6.domain.sandbox.BuildOrchestrator
import com.apkforge.v6.domain.sandbox.SandboxEngine
import com.apkforge.v6.ui.AppViewModel
import com.apkforge.v6.ui.common.ConfirmDialog
import com.apkforge.v6.ui.common.LogView
import com.apkforge.v6.ui.common.StatusChip
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BuildConsoleScreen(projectId: Long, vm: AppViewModel, navController: NavController) {
    val buildVm: BuildViewModel = viewModel()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var project by remember { mutableStateOf<Project?>(null) }
    var buildType by remember { mutableStateOf("debug") }
    var selectedTab by remember { mutableStateOf(0) }  // 0=Console, 1=Errors, 2=History
    var showExportConfirm by remember { mutableStateOf(false) }

    // Observe state
    val status by buildVm.status.collectAsState()
    val log by buildVm.log.collectAsState()
    val stage by buildVm.stage.collectAsState()
    val progress by buildVm.progress.collectAsState()
    val apkFile by buildVm.apkFile.collectAsState()
    val error by buildVm.error.collectAsState()
    val fixAttempt by buildVm.fixAttempt.collectAsState()
    val fixStatus by buildVm.fixStatus.collectAsState()
    val fixHistory by buildVm.fixHistory.collectAsState()
    val parsedErrors by buildVm.parsedErrors.collectAsState()

    val autoFix by vm.prefs.autoFix.collectAsState(initial = true)
    val maxRetries by vm.prefs.maxFixRetries.collectAsState(initial = 5)
    val aiModel by vm.aiModel.collectAsState()

    // Log auto-scroll
    val logScrollState = rememberScrollState()
    LaunchedEffect(log.length) {
        logScrollState.animateScrollTo(logScrollState.maxValue)
    }

    LaunchedEffect(projectId) { project = vm.repo.getProject(projectId) }

    val isRunning = status == BuildStatus.RUNNING || status == BuildStatus.QUEUED || progress

    // Switch to Errors tab automatically when errors are found during a build
    LaunchedEffect(parsedErrors.size) {
        if (parsedErrors.isNotEmpty() && isRunning) selectedTab = 1
    }

    if (showExportConfirm) {
        ConfirmDialog(
            title = "Export Log?",
            message = "Save the build log to your Downloads folder.",
            confirmLabel = "Export",
            onConfirm = {
                val f = buildVm.exportLog(context)
                vm.showMessage(if (f != null) "Log saved to ${f.name}" else "Export failed")
                showExportConfirm = false
            },
            onDismiss = { showExportConfirm = false }
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(project?.name?.let { "Build — $it" } ?: "Build Console") },
                navigationIcon = {
                    IconButton(onClick = { navController.popBackStack() }) {
                        Icon(Icons.Default.ArrowBack, "Back")
                    }
                },
                actions = {
                    StatusChip(status)
                    Spacer(Modifier.width(4.dp))
                    // v6: Version history
                    IconButton(onClick = { navController.navigate("history/$projectId") }) {
                        Icon(Icons.Default.History, "Version history")
                    }
                    if (log.isNotBlank()) {
                        IconButton(onClick = { showExportConfirm = true }) {
                            Icon(Icons.Default.Download, "Export log")
                        }
                    }
                }
            )
        }
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {

            // ── Top controls ───────────────────────────────────────────────
            Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)) {

                // Build type + action buttons
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    // Build type chips
                    listOf("debug", "release").forEach { type ->
                        FilterChip(
                            selected = buildType == type,
                            onClick = { if (!isRunning) buildType = type },
                            label = { Text(type.replaceFirstChar { it.uppercase() },
                                style = MaterialTheme.typography.labelSmall) },
                            enabled = !isRunning
                        )
                    }
                    Spacer(Modifier.weight(1f))
                    if (autoFix) {
                        Icon(Icons.Default.AutoFixHigh, null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp))
                        Text("Auto-fix on", style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary)
                    }
                }

                // Stage indicator
                AnimatedVisibility(visible = stage.isNotBlank()) {
                    Row(verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (isRunning) {
                            CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.primary)
                        } else {
                            Icon(
                                when {
                                    status == BuildStatus.SUCCESS -> Icons.Default.CheckCircle
                                    status == BuildStatus.FAILED -> Icons.Default.Error
                                    status == BuildStatus.CANCELLED -> Icons.Default.Cancel
                                    else -> Icons.Default.Build
                                },
                                null,
                                Modifier.size(14.dp),
                                tint = when {
                                    status == BuildStatus.SUCCESS -> MaterialTheme.colorScheme.primary
                                    status == BuildStatus.FAILED -> MaterialTheme.colorScheme.error
                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }
                        Text(stage, style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary)
                    }
                }

                // AI Fix status banner
                AnimatedVisibility(visible = fixStatus.isNotBlank()) {
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Default.AutoFixHigh, null,
                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.size(16.dp))
                            Text(fixStatus, style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.weight(1f))
                            if (fixAttempt > 0) {
                                Text("$fixAttempt/$maxRetries",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                // Build / Cancel / Install buttons
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (!isRunning) {
                        Button(
                            onClick = {
                                val p = project
                                if (p == null) {
                                    vm.showMessage("No project open. Go to Templates or Create, make an app, then tap Build.")
                                    return@Button
                                }
                                scope.launch {
                                    val sourceFiles = vm.repo.getFiles(projectId)
                                    if (sourceFiles.isEmpty()) {
                                        vm.showMessage("This project has no files yet.")
                                        return@launch
                                    }
                                    val github = vm.buildGitHubClient()
                                    if (github == null) {
                                        vm.showMessage("Connect GitHub first: Settings → Connect GitHub.")
                                        return@launch
                                    }
                                    if (autoFix && vm.buildAiProvider() == null) {
                                        vm.showMessage("Auto-fix needs an AI key (Settings). Building without it.")
                                    }
                                    buildVm.startBuild(
                                        repo = vm.repo,
                                        project = p,
                                        files = sourceFiles,
                                        buildType = buildType,
                                        github = github,
                                        aiProvider = if (autoFix) vm.buildAiProvider() else null,
                                        aiModel = aiModel,
                                        autoFix = autoFix,
                                        maxRetries = maxRetries
                                    )
                                }
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Build, null, Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Build APK")
                        }
                    } else {
                        OutlinedButton(
                            onClick = { buildVm.cancelBuild() },
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = MaterialTheme.colorScheme.error)
                        ) {
                            Icon(Icons.Default.Stop, null, Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Cancel")
                        }
                    }

                    apkFile?.let { apk ->
                        if (apk.exists()) {
                            Button(
                                onClick = { buildVm.installApk(context, apk) },
                                modifier = Modifier.weight(1f),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.secondary)
                            ) {
                                Icon(Icons.Default.InstallMobile, null, Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Install APK")
                            }
                        }
                    }
                }

                // Success card
                apkFile?.let { apk ->
                    if (apk.exists()) {
                        Card(
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.primaryContainer),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Icon(Icons.Default.CheckCircle, null,
                                    tint = MaterialTheme.colorScheme.primary)
                                Column(Modifier.weight(1f)) {
                                    Text("APK ready!", fontWeight = FontWeight.Bold,
                                        style = MaterialTheme.typography.bodyMedium)
                                    Text("${apk.name} · ${apk.length() / 1024} KB",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer)
                                    if (fixHistory.isNotEmpty()) {
                                        Text("Fixed in ${fixHistory.size} AI iteration(s)",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary)
                                    }
                                }
                                TextButton(onClick = { navController.navigate("apks/$projectId") }) {
                                    Text("Manage")
                                }
                            }
                        }
                    }
                }

                // Error card
                error?.let { err ->
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Default.Error, null, tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(18.dp))
                            Column(Modifier.weight(1f)) {
                                Text(err, style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer)
                                Spacer(Modifier.height(4.dp))
                                OutlinedButton(
                                    onClick = { navController.navigate("aistudio/$projectId") },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(Icons.Default.AutoAwesome, null, Modifier.size(14.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Open AI Studio to fix manually")
                                }
                            }
                        }
                    }
                }
            }

            // ── Tabs: Console | Errors | Fix History ──────────────────────
            TabRow(selectedTabIndex = selectedTab) {
                Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 },
                    text = { Text("Console") },
                    icon = { Icon(Icons.Default.Terminal, null, Modifier.size(16.dp)) })
                Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 },
                    text = {
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            Text("Errors")
                            if (parsedErrors.isNotEmpty()) {
                                Surface(color = MaterialTheme.colorScheme.error, shape = CircleShape) {
                                    Text("${parsedErrors.size}",
                                        Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onError)
                                }
                            }
                        }
                    },
                    icon = { Icon(Icons.Default.BugReport, null, Modifier.size(16.dp)) })
                Tab(selected = selectedTab == 2, onClick = { selectedTab = 2 },
                    text = {
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            Text("AI Fixes")
                            if (fixHistory.isNotEmpty()) {
                                Surface(color = MaterialTheme.colorScheme.primary, shape = CircleShape) {
                                    Text("${fixHistory.size}",
                                        Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onPrimary)
                                }
                            }
                        }
                    },
                    icon = { Icon(Icons.Default.AutoFixHigh, null, Modifier.size(16.dp)) })
            }

            // ── Tab content ────────────────────────────────────────────────
            Box(Modifier.fillMaxSize()) {
                when (selectedTab) {
                    0 -> ConsoleTab(log, logScrollState)
                    1 -> ErrorsTab(parsedErrors, navController, projectId)
                    2 -> FixHistoryTab(fixHistory)
                }
            }
        }
    }
}

// ── Console Tab ───────────────────────────────────────────────────────────────

@Composable
fun ConsoleTab(log: String, scrollState: androidx.compose.foundation.ScrollState) {
    Box(
        Modifier.fillMaxSize()
            .background(Color(0xFF0D1117))
    ) {
        if (log.isBlank()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Default.Terminal, null,
                        tint = Color(0xFF30363D), modifier = Modifier.size(48.dp))
                    Text("Build output will appear here",
                        color = Color(0xFF8B949E),
                        style = MaterialTheme.typography.bodyMedium)
                }
            }
        } else {
            Text(
                text = log,
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(scrollState)
                    .padding(12.dp),
                fontFamily = FontFamily.Monospace,
                fontSize = 11.sp,
                lineHeight = 16.sp,
                color = Color(0xFFE6EDF3)
            )
        }
    }
}

// ── Errors Tab ────────────────────────────────────────────────────────────────

@Composable
fun ErrorsTab(
    errors: List<SandboxEngine.CompileError>,
    navController: NavController,
    projectId: Long
) {
    if (errors.isEmpty()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.CheckCircle, null,
                    tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(48.dp))
                Text("No errors detected", style = MaterialTheme.typography.bodyMedium)
                Text("Errors will appear here during a build failure",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        return
    }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.Error, null, tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(16.dp))
                Text("${errors.size} compile error(s) detected",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.weight(1f))
                OutlinedButton(
                    onClick = { navController.navigate("aistudio/$projectId") },
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Icon(Icons.Default.AutoAwesome, null, Modifier.size(13.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Fix in AI Studio", style = MaterialTheme.typography.labelSmall)
                }
            }
        }
        items(errors, key = { "${it.file}:${it.line}:${it.message}" }) { err ->
            ErrorCard(err)
        }
    }
}

@Composable
fun ErrorCard(error: SandboxEngine.CompileError) {
    Card(
        shape = RoundedCornerShape(8.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.5f))
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Default.Error, null, tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(14.dp))
                Text(
                    "${error.file}:${error.line}${if (error.column > 0) ":${error.column}" else ""}",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.error
                )
            }
            Text(
                error.message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onErrorContainer
            )
            if (error.context.isNotBlank()) {
                Surface(
                    color = Color(0xFF161B22),
                    shape = RoundedCornerShape(4.dp)
                ) {
                    Text(
                        error.context.trim().take(400),
                        modifier = Modifier.padding(8.dp),
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.sp,
                        color = Color(0xFFE6EDF3)
                    )
                }
            }
        }
    }
}

// ── Fix History Tab ───────────────────────────────────────────────────────────

@Composable
fun FixHistoryTab(history: List<BuildOrchestrator.FixHistoryEntry>) {
    if (history.isEmpty()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.AutoFixHigh, null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                    modifier = Modifier.size(48.dp))
                Text("No AI fixes yet", style = MaterialTheme.typography.bodyMedium)
                Text("When auto-fix runs, each attempt is recorded here",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        return
    }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        items(history, key = { it.attempt }) { entry ->
            FixHistoryCard(entry)
        }
    }
}

@Composable
fun FixHistoryCard(entry: BuildOrchestrator.FixHistoryEntry) {
    val outcomeColor = when (entry.buildOutcome) {
        "succeeded" -> MaterialTheme.colorScheme.primaryContainer
        "failed" -> MaterialTheme.colorScheme.errorContainer
        else -> MaterialTheme.colorScheme.surfaceVariant
    }
    val outcomeIcon = when (entry.buildOutcome) {
        "succeeded" -> Icons.Default.CheckCircle
        "failed" -> Icons.Default.Cancel
        else -> Icons.Default.Refresh
    }

    Card(
        shape = RoundedCornerShape(10.dp),
        colors = CardDefaults.cardColors(containerColor = outcomeColor)
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.AutoFixHigh, null,
                    tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                Text("AI Fix — Attempt ${entry.attempt}",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                Icon(outcomeIcon, null, modifier = Modifier.size(18.dp))
            }

            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                StatPill("${entry.errorsFound} errors", Icons.Default.BugReport)
                StatPill("${entry.filesFixed.size} files fixed", Icons.Default.Edit)
            }

            if (entry.filesFixed.isNotEmpty()) {
                Text("Changed files:", style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                entry.filesFixed.forEach { path ->
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("•", style = MaterialTheme.typography.labelSmall)
                        Text(path, style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace)
                    }
                }
            }

            if (entry.explanation.isNotBlank()) {
                HorizontalDivider()
                Text(entry.explanation.take(300),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }

            Text(
                when (entry.buildOutcome) {
                    "succeeded" -> "✅ Build succeeded after this fix"
                    "failed" -> "❌ Build still failed after this fix"
                    else -> "🔄 Retrying build…"
                },
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
fun StatPill(text: String, icon: androidx.compose.ui.graphics.vector.ImageVector) {
    Surface(
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.6f),
        shape = RoundedCornerShape(20.dp)
    ) {
        Row(Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, Modifier.size(12.dp))
            Text(text, style = MaterialTheme.typography.labelSmall)
        }
    }
}
