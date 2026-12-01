package com.apkforge.v6.ui.projects

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavController
import com.apkforge.v6.data.model.Project
import com.apkforge.v6.data.repository.PreferencesRepository
import com.apkforge.v6.ui.AppViewModel
import com.apkforge.v6.ui.common.*
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProjectsScreen(vm: AppViewModel, navController: NavController) {
    val projects by vm.projects.collectAsState()
    var showNew by remember { mutableStateOf(false) }
    var deleteTarget by remember { mutableStateOf<Project?>(null) }

    if (showNew) {
        NewProjectDialog(
            onDismiss = { showNew = false },
            onCreate = { p ->
                showNew = false
                navController.navigate("editor/${p.id}")
            },
            vm = vm
        )
    }
    deleteTarget?.let { p ->
        ConfirmDialog(
            title = "Delete \"${p.name}\"?",
            message = "All source files, builds and backups will be permanently deleted.",
            confirmLabel = "Delete",
            onConfirm = {
                vm.viewModelScope.launch { vm.deleteProject(p) }
                deleteTarget = null
            },
            onDismiss = { deleteTarget = null }
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(title = { Text("Projects") },
                actions = {
                    IconButton(onClick = { showNew = true }) { Icon(Icons.Default.Add, "New project") }
                })
        }
    ) { paddingValues ->
        if (projects.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(paddingValues), contentAlignment = Alignment.Center) {
                EmptyState(
                    icon = Icons.Default.FolderOpen,
                    message = "No projects yet. Create one to get started."
                ) {
                    Button(onClick = { showNew = true }) { Text("Create Project") }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(paddingValues),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(projects, key = { it.id }) { project ->
                    ProjectCard(
                        project = project,
                        onEdit = { navController.navigate("editor/${project.id}") },
                        onAiStudio = { navController.navigate("aistudio/${project.id}") },
                        onBuild = { navController.navigate("build/${project.id}") },
                        onApks = { navController.navigate("apks/${project.id}") },
                        onDelete = { deleteTarget = project }
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ProjectCard(
    project: Project,
    onEdit: () -> Unit,
    onAiStudio: () -> Unit,
    onBuild: () -> Unit,
    onApks: () -> Unit,
    onDelete: () -> Unit
) {
    var expanded by remember { mutableStateOf(false) }

    Card(
        modifier = Modifier.fillMaxWidth().combinedClickable(onClick = onEdit, onLongClick = { expanded = true }),
        shape = RoundedCornerShape(12.dp)
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Android, null,
                    tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(28.dp))
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(project.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text(project.applicationId, style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Box {
                    IconButton(onClick = { expanded = true }) { Icon(Icons.Default.MoreVert, "More") }
                    DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                        DropdownMenuItem(text = { Text("Open Editor") }, onClick = { expanded = false; onEdit() },
                            leadingIcon = { Icon(Icons.Default.Code, null) })
                        DropdownMenuItem(text = { Text("AI Studio") }, onClick = { expanded = false; onAiStudio() },
                            leadingIcon = { Icon(Icons.Default.AutoAwesome, null) })
                        DropdownMenuItem(text = { Text("Build") }, onClick = { expanded = false; onBuild() },
                            leadingIcon = { Icon(Icons.Default.Build, null) })
                        DropdownMenuItem(text = { Text("APKs") }, onClick = { expanded = false; onApks() },
                            leadingIcon = { Icon(Icons.Default.InstallMobile, null) })
                        Divider()
                        DropdownMenuItem(text = { Text("Delete", color = MaterialTheme.colorScheme.error) },
                            onClick = { expanded = false; onDelete() },
                            leadingIcon = { Icon(Icons.Default.Delete, null, tint = MaterialTheme.colorScheme.error) })
                    }
                }
            }

            if (project.description.isNotBlank()) {
                Text(project.description, style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SuggestionChip(onClick = onEdit,
                    label = { Text("Edit", style = MaterialTheme.typography.labelSmall) },
                    icon = { Icon(Icons.Default.Code, null, Modifier.size(14.dp)) })
                SuggestionChip(onClick = onBuild,
                    label = { Text("Build", style = MaterialTheme.typography.labelSmall) },
                    icon = { Icon(Icons.Default.Build, null, Modifier.size(14.dp)) })
                SuggestionChip(onClick = onAiStudio,
                    label = { Text("AI", style = MaterialTheme.typography.labelSmall) },
                    icon = { Icon(Icons.Default.AutoAwesome, null, Modifier.size(14.dp)) })
            }
        }
    }
}

@Composable
fun NewProjectDialog(onDismiss: () -> Unit, onCreate: (Project) -> Unit, vm: AppViewModel) {
    var name by remember { mutableStateOf("") }
    var appId by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var language by remember { mutableStateOf("Kotlin") }
    var nameError by remember { mutableStateOf("") }
    val minSdk by vm.prefs.defaultMinSdk.collectAsState(initial = 24)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("New Project") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name, onValueChange = { name = it; nameError = "" },
                    label = { Text("App Name *") }, isError = nameError.isNotBlank(),
                    supportingText = if (nameError.isNotBlank()) {{ Text(nameError) }} else null,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = appId,
                    onValueChange = { appId = it.lowercase().replace(" ", "") },
                    label = { Text("Package Name (e.g. com.example.app)") },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = description, onValueChange = { description = it },
                    label = { Text("Description (optional)") },
                    modifier = Modifier.fillMaxWidth(), maxLines = 3
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("Kotlin", "Java").forEach { lang ->
                        FilterChip(
                            selected = language == lang,
                            onClick = { language = lang },
                            label = { Text(lang) }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                if (name.isBlank()) { nameError = "Name is required"; return@Button }
                val finalId = appId.ifBlank {
                    "com.example.${name.lowercase().replace(Regex("[^a-z0-9]"), "")}"
                }
                vm.viewModelScope.launch {
                    val project = Project(
                        name = name.trim(),
                        applicationId = finalId,
                        description = description.trim(),
                        language = language,
                        minSdk = minSdk
                    )
                    val id = vm.repo.createProject(project)
                    onCreate(project.copy(id = id))
                }
            }) { Text("Create") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
