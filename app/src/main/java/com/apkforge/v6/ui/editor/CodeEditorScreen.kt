package com.apkforge.v6.ui.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavController
import com.apkforge.v6.data.model.Project
import com.apkforge.v6.data.model.SourceFile
import com.apkforge.v6.ui.AppViewModel
import com.apkforge.v6.ui.common.*
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CodeEditorScreen(projectId: Long, vm: AppViewModel, navController: NavController) {
    val files by vm.repo.observeFiles(projectId).collectAsState(initial = emptyList())
    var project by remember { mutableStateOf<Project?>(null) }
    var selectedFile by remember { mutableStateOf<SourceFile?>(null) }
    var editorContent by remember { mutableStateOf("") }
    var showNewFile by remember { mutableStateOf(false) }
    var showSearch by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var showPasteDialog by remember { mutableStateOf(false) }
    val clipboard = LocalClipboardManager.current

    LaunchedEffect(projectId) {
        project = vm.repo.getProject(projectId)
    }

    LaunchedEffect(selectedFile) {
        editorContent = selectedFile?.content ?: ""
    }

    // Auto-save when content changes
    LaunchedEffect(editorContent) {
        val f = selectedFile ?: return@LaunchedEffect
        if (editorContent != f.content) {
            vm.viewModelScope.launch {
                vm.repo.updateFile(f.copy(content = editorContent))
            }
        }
    }

    if (showNewFile) {
        NewFileDialog(
            onDismiss = { showNewFile = false },
            onCreate = { path, content ->
                showNewFile = false
                vm.viewModelScope.launch {
                    val id = vm.repo.saveFile(SourceFile(projectId = projectId, path = path, content = content))
                    selectedFile = SourceFile(id = id, projectId = projectId, path = path, content = content)
                }
            }
        )
    }

    if (showPasteDialog) {
        PasteCodeDialog(
            onDismiss = { showPasteDialog = false },
            onPaste = { raw ->
                showPasteDialog = false
                vm.viewModelScope.launch {
                    vm.repo.createBackup(projectId, "Before paste")
                    val parsed = com.apkforge.v6.domain.build.ProjectAssembler
                        .parseAiResponse(projectId, raw, ignorePreamble = true)
                    if (parsed.isEmpty()) {
                        // Single file — add as new file or update selected
                        val existing = selectedFile
                        if (existing != null) {
                            val updated = existing.copy(content = raw)
                            vm.repo.updateFile(updated)
                            selectedFile = updated
                        } else {
                            vm.showMessage("Add a file first to paste single-file content.")
                        }
                    } else {
                        // Multi-file paste: merge into project
                        for (pf in parsed) {
                            val existing = files.firstOrNull { it.path == pf.path }
                            if (existing != null) vm.repo.updateFile(existing.copy(content = pf.content))
                            else vm.repo.saveFile(pf)
                        }
                        vm.showMessage("Pasted ${parsed.size} file(s)")
                    }
                }
            }
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(project?.name ?: "Editor") },
                navigationIcon = {
                    IconButton(onClick = { navController.popBackStack() }) {
                        Icon(Icons.Default.ArrowBack, "Back")
                    }
                },
                actions = {
                    IconButton(onClick = { showSearch = !showSearch }) { Icon(Icons.Default.Search, "Search") }
                    IconButton(onClick = { showPasteDialog = true }) { Icon(Icons.Default.ContentPaste, "Paste code") }
                    // v6: Explain current file with AI tutor
                    if (selectedFile != null) {
                        val fileIndex = files.indexOf(selectedFile)
                        if (fileIndex >= 0) {
                            IconButton(onClick = {
                                navController.navigate("explain/$projectId/$fileIndex")
                            }) { Icon(Icons.Default.School, "Explain this file") }
                        }
                    }
                    IconButton(onClick = { navController.navigate("aistudio/$projectId") }) {
                        Icon(Icons.Default.AutoAwesome, "AI Studio")
                    }
                    IconButton(onClick = { navController.navigate("build/$projectId") }) {
                        Icon(Icons.Default.Build, "Build")
                    }
                }
            )
        }
    ) { padding ->
        Row(Modifier.fillMaxSize().padding(padding)) {
            // ── File tree ──────────────────────────────────────
            Column(
                Modifier
                    .width(180.dp)
                    .fillMaxHeight()
                    .background(MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Row(
                    Modifier.fillMaxWidth().padding(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("FILES", style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(1f))
                    IconButton(onClick = { showNewFile = true }, modifier = Modifier.size(28.dp)) {
                        Icon(Icons.Default.Add, "New file", Modifier.size(16.dp))
                    }
                }

                if (showSearch) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("Search files…", style = MaterialTheme.typography.labelSmall) },
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                        singleLine = true,
                        textStyle = MaterialTheme.typography.labelSmall
                    )
                }

                val displayFiles = if (searchQuery.isBlank()) files
                else files.filter { it.path.contains(searchQuery, ignoreCase = true) }

                LazyColumn {
                    items(displayFiles, key = { it.id }) { file ->
                        val isSelected = file.id == selectedFile?.id
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .background(
                                    if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)
                                    else MaterialTheme.colorScheme.surfaceVariant
                                )
                                .clickable { selectedFile = file }
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(fileIcon(file.path), null, Modifier.size(14.dp),
                                tint = if (isSelected) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(Modifier.width(4.dp))
                            Text(
                                file.path.substringAfterLast("/"),
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1,
                                color = if (isSelected) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // ── Code editor ────────────────────────────────────
            Column(Modifier.weight(1f).fillMaxHeight()) {
                if (selectedFile == null) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        EmptyState(
                            icon = Icons.Default.Code,
                            message = "Select a file to edit, or paste code with the clipboard button above."
                        ) {
                            Button(onClick = { showNewFile = true }) {
                                Icon(Icons.Default.Add, null, Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("New File")
                            }
                        }
                    }
                } else {
                    // Toolbar
                    Row(
                        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface).padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            selectedFile!!.path,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = {
                                clipboard.setText(AnnotatedString(editorContent))
                                vm.showMessage("Copied to clipboard")
                            },
                            modifier = Modifier.size(32.dp)
                        ) { Icon(Icons.Default.ContentCopy, "Copy", Modifier.size(16.dp)) }
                        IconButton(
                            onClick = {
                                vm.viewModelScope.launch {
                                    selectedFile?.let { vm.repo.deleteFile(it) }
                                    selectedFile = null
                                }
                            },
                            modifier = Modifier.size(32.dp)
                        ) { Icon(Icons.Default.Delete, "Delete", Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.error) }
                    }

                    // Editor area with horizontal scrolling
                    Box(
                        Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.background)
                    ) {
                        val scrollState = rememberScrollState()
                        val vertScrollState = rememberScrollState()
                        BasicTextField(
                            value = editorContent,
                            onValueChange = { editorContent = it },
                            modifier = Modifier
                                .fillMaxSize()
                                .horizontalScroll(scrollState)
                                .verticalScroll(vertScrollState)
                                .padding(12.dp),
                            textStyle = TextStyle(
                                fontFamily = FontFamily.Monospace,
                                fontSize = 13.sp,
                                lineHeight = 20.sp,
                                color = MaterialTheme.colorScheme.onBackground
                            ),
                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun fileIcon(path: String) = when {
    path.endsWith(".kt")  -> Icons.Default.Code
    path.endsWith(".java")-> Icons.Default.Code
    path.endsWith(".xml") -> Icons.Default.Description
    path.endsWith(".json")-> Icons.Default.DataObject
    path.endsWith(".gradle") || path.endsWith(".gradle.kts") -> Icons.Default.Build
    else                  -> Icons.Default.InsertDriveFile
}

@Composable
fun NewFileDialog(onDismiss: () -> Unit, onCreate: (String, String) -> Unit) {
    var path by remember { mutableStateOf("") }
    var content by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("New File") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = path, onValueChange = { path = it },
                    label = { Text("Path (e.g. java/com/example/MyActivity.kt)") },
                    modifier = Modifier.fillMaxWidth(),
                    supportingText = { Text("Relative to app/src/main/") }
                )
                OutlinedTextField(
                    value = content, onValueChange = { content = it },
                    label = { Text("Initial content (optional)") },
                    modifier = Modifier.fillMaxWidth().height(120.dp),
                    maxLines = 10
                )
            }
        },
        confirmButton = {
            Button(onClick = {
                if (path.isNotBlank()) onCreate(path.trim(), content)
            }) { Text("Create") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
fun PasteCodeDialog(onDismiss: () -> Unit, onPaste: (String) -> Unit) {
    var text by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Paste Code") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Paste code from ChatGPT or any source. Use ### FILE: path lines to separate multiple files.",
                    style = MaterialTheme.typography.bodySmall)
                OutlinedTextField(
                    value = text, onValueChange = { text = it },
                    label = { Text("Code") },
                    modifier = Modifier.fillMaxWidth().height(200.dp),
                    maxLines = 20
                )
            }
        },
        confirmButton = {
            Button(onClick = { if (text.isNotBlank()) onPaste(text) }) { Text("Paste") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
