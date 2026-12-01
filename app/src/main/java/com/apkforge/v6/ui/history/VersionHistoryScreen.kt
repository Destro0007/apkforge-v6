package com.apkforge.v6.ui.history

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.apkforge.v6.data.model.ApkRecord
import com.apkforge.v6.domain.history.VersionHistoryManager

/**
 * VersionHistoryScreen — timeline of all APK builds for a project.
 *
 * Shows each build as a timeline entry. User can:
 *   - Install the APK from any entry
 *   - Rollback source files to any previous version (triggers rebuild dialog)
 *   - Delete old build records + APK files
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VersionHistoryScreen(
    projectName: String,
    records: List<ApkRecord>,
    onInstall: (ApkRecord) -> Unit,
    onRollback: (ApkRecord) -> Unit,
    onDelete: (ApkRecord) -> Unit,
    onBack: () -> Unit
) {
    var confirmRollback by remember { mutableStateOf<ApkRecord?>(null) }
    var confirmDelete   by remember { mutableStateOf<ApkRecord?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Version History") },
                subtitle = { Text(projectName, style = MaterialTheme.typography.labelMedium) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Default.ArrowBack, "Back")
                    }
                }
            )
        }
    ) { pad ->
        if (records.isEmpty()) {
            Box(
                Modifier
                    .fillMaxSize()
                    .padding(pad),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        Icons.Default.History, null,
                        Modifier.size(64.dp),
                        tint = MaterialTheme.colorScheme.outlineVariant
                    )
                    Spacer(Modifier.height(12.dp))
                    Text("No builds yet", style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.outline)
                    Text("Build your app to start tracking history",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.outlineVariant)
                }
            }
        } else {
            LazyColumn(
                Modifier
                    .fillMaxSize()
                    .padding(pad),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(0.dp)
            ) {
                items(records, key = { it.id }) { record ->
                    TimelineEntry(
                        record = record,
                        isLatest = record == records.first(),
                        onInstall = { onInstall(record) },
                        onRollback = { confirmRollback = record },
                        onDelete = { confirmDelete = record }
                    )
                }
                item { Spacer(Modifier.height(80.dp)) }
            }
        }
    }

    // Rollback confirmation dialog
    confirmRollback?.let { rec ->
        AlertDialog(
            onDismissRequest = { confirmRollback = null },
            icon = { Icon(Icons.Default.RestorePage, null) },
            title = { Text("Roll back to this version?") },
            text = {
                Text(
                    "Your current source files will be replaced with the files from:\n\n" +
                    "  ${VersionHistoryManager.buildLabel(rec)}\n\n" +
                    "A new build will be needed to get a fresh APK. The current files will be lost."
                )
            },
            confirmButton = {
                Button(onClick = { confirmRollback = null; onRollback(rec) }) {
                    Text("Roll Back")
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmRollback = null }) { Text("Cancel") }
            }
        )
    }

    // Delete confirmation dialog
    confirmDelete?.let { rec ->
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            icon = { Icon(Icons.Default.DeleteForever, null, tint = MaterialTheme.colorScheme.error) },
            title = { Text("Delete this build record?") },
            text = {
                Text(
                    "This will remove the build record and delete the APK file from your device.\n\n" +
                    "${VersionHistoryManager.buildLabel(rec)}"
                )
            },
            confirmButton = {
                Button(
                    onClick = { confirmDelete = null; onDelete(rec) },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = null }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun TimelineEntry(
    record: ApkRecord,
    isLatest: Boolean,
    onInstall: () -> Unit,
    onRollback: () -> Unit,
    onDelete: () -> Unit
) {
    var expanded by remember { mutableStateOf(isLatest) }

    Row(Modifier.fillMaxWidth()) {
        // Timeline spine
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                Modifier
                    .size(16.dp)
                    .clip(CircleShape)
                    .background(
                        if (isLatest) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.outlineVariant
                    )
            )
            if (!isLatest) {
                Box(
                    Modifier
                        .width(2.dp)
                        .height(60.dp)
                        .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                )
            }
        }

        Spacer(Modifier.width(12.dp))

        // Card
        Card(
            onClick = { expanded = !expanded },
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 4.dp),
            shape = RoundedCornerShape(12.dp),
            colors = CardDefaults.cardColors(
                containerColor = if (isLatest)
                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f)
                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
            ),
            elevation = CardDefaults.cardElevation(0.dp)
        ) {
            Column(Modifier.padding(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (isLatest) {
                                Surface(
                                    shape = RoundedCornerShape(4.dp),
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(end = 6.dp)
                                ) {
                                    Text("LATEST", Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                        fontSize = 9.sp, fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onPrimary)
                                }
                            }
                            val typeColor = if (record.buildType == "release")
                                Color(0xFF10B981) else Color(0xFF7C3AED)
                            Surface(
                                shape = RoundedCornerShape(4.dp),
                                color = typeColor.copy(alpha = 0.15f)
                            ) {
                                Text(
                                    record.buildType.uppercase(),
                                    Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                    fontSize = 9.sp, fontWeight = FontWeight.Bold,
                                    color = typeColor
                                )
                            }
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            VersionHistoryManager.buildLabel(record),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = if (isLatest) FontWeight.SemiBold else FontWeight.Normal
                        )
                    }
                    Icon(
                        if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        null,
                        tint = MaterialTheme.colorScheme.outline
                    )
                }

                AnimatedVisibility(expanded) {
                    Column(Modifier.padding(top = 10.dp)) {
                        HorizontalDivider(Modifier.padding(bottom = 10.dp))
                        InfoRow("Version", "${record.versionName} (${record.versionCode})")
                        if (record.apkSizeBytes > 0) {
                            InfoRow("APK size", "${record.apkSizeBytes / 1024} KB")
                        }
                        if (record.githubRunId > 0) {
                            InfoRow("Run ID", "#${record.githubRunId}")
                        }
                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            // Install (only if APK file exists)
                            if (record.apkPath.isNotBlank()) {
                                OutlinedButton(onClick = onInstall, modifier = Modifier.weight(1f)) {
                                    Icon(Icons.Default.InstallMobile, null, Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Install")
                                }
                            }
                            // Rollback
                            if (!isLatest) {
                                Button(onClick = onRollback, modifier = Modifier.weight(1f)) {
                                    Icon(Icons.Default.RestorePage, null, Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Restore")
                                }
                            }
                            // Delete
                            IconButton(onClick = onDelete) {
                                Icon(Icons.Default.Delete, "Delete",
                                    tint = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(Modifier.padding(vertical = 2.dp)) {
        Text(label, Modifier.width(80.dp),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.outline)
        Text(value, style = MaterialTheme.typography.bodySmall)
    }
}

// Compose doesn't have TopAppBar subtitle in M3, so we wrap it
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TopAppBar(
    title: @Composable () -> Unit,
    subtitle: @Composable () -> Unit,
    navigationIcon: @Composable () -> Unit
) {
    TopAppBar(
        title = {
            Column {
                title()
                subtitle()
            }
        },
        navigationIcon = navigationIcon
    )
}
