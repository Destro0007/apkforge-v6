package com.apkforge.v6.ui.apkmanager

import android.content.Intent
import android.os.Environment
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavController
import com.apkforge.v6.data.model.ApkRecord
import com.apkforge.v6.data.model.Project
import com.apkforge.v6.domain.build.ApkVerifier
import com.apkforge.v6.ui.AppViewModel
import com.apkforge.v6.ui.common.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ApkManagerScreen(projectId: Long, vm: AppViewModel, navController: NavController) {
    val context = LocalContext.current
    val apks by vm.repo.observeApks(projectId).collectAsState(initial = emptyList())
    var project by remember { mutableStateOf<Project?>(null) }
    var verifyResult by remember { mutableStateOf<ApkVerifier.VerificationResult?>(null) }
    var verifyTarget by remember { mutableStateOf("") }
    var deleteTarget by remember { mutableStateOf<ApkRecord?>(null) }

    LaunchedEffect(projectId) { project = vm.repo.getProject(projectId) }

    deleteTarget?.let { apk ->
        ConfirmDialog(
            title = "Delete APK?",
            message = "The APK file will be removed from storage.",
            confirmLabel = "Delete",
            onConfirm = {
                vm.viewModelScope.launch {
                    File(apk.localPath).delete()
                    vm.repo.deleteApk(apk)
                }
                deleteTarget = null
            },
            onDismiss = { deleteTarget = null }
        )
    }

    verifyResult?.let { result ->
        AlertDialog(
            onDismissRequest = { verifyResult = null },
            title = { Text("Signature Verification") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (result.isVerified) {
                        Row(verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Default.CheckCircle, null,
                                tint = MaterialTheme.colorScheme.primary)
                            Text("Signature verified", fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary)
                        }
                        HorizontalDivider()
                        InfoRow("Package", result.packageName)
                        InfoRow("Version", "${result.versionName} (${result.versionCode})")
                        InfoRow("Min SDK", result.minSdk.toString())
                        InfoRow("Cert type", if (result.isDebugSigned) "⚠ Debug certificate" else "✓ Release certificate")
                        result.certificateInfo?.let { cert ->
                            InfoRow("Subject", cert.subject.take(80))
                            InfoRow("Valid until", cert.validUntil.take(24))
                            InfoRow("SHA-256", cert.sha256Fingerprint.take(32) + "…")
                        }
                    } else {
                        Row(verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Default.Error, null, tint = MaterialTheme.colorScheme.error)
                            Text("Verification failed", fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.error)
                        }
                        Text(result.error ?: "Unknown error",
                            style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { verifyResult = null }) { Text("Close") }
            }
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(project?.name?.let { "APKs – $it" } ?: "APK Manager") },
                navigationIcon = {
                    IconButton(onClick = { navController.popBackStack() }) {
                        Icon(Icons.Default.ArrowBack, "Back")
                    }
                }
            )
        }
    ) { padding ->
        if (apks.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                EmptyState(
                    icon = Icons.Default.InstallMobile,
                    message = "No APKs yet. Build your project to generate one."
                ) {
                    Button(onClick = { navController.navigate("build/$projectId") }) {
                        Text("Go to Build")
                    }
                }
            }
        } else {
            LazyColumn(
                Modifier.fillMaxSize().padding(padding),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(apks, key = { it.id }) { apk ->
                    ApkCard(
                        apk = apk,
                        onInstall = {
                            val file = File(apk.localPath)
                            if (!file.exists()) { vm.showMessage("APK file not found on device."); return@ApkCard }
                            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                            val intent = Intent(Intent.ACTION_VIEW).apply {
                                setDataAndType(uri, "application/vnd.android.package-archive")
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                            }
                            context.startActivity(intent)
                        },
                        onShare = {
                            val file = File(apk.localPath)
                            if (!file.exists()) { vm.showMessage("APK file not found."); return@ApkCard }
                            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                            val intent = Intent(Intent.ACTION_SEND).apply {
                                type = "application/vnd.android.package-archive"
                                putExtra(Intent.EXTRA_STREAM, uri)
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }
                            context.startActivity(Intent.createChooser(intent, "Share APK"))
                        },
                        onVerify = {
                            val file = File(apk.localPath)
                            if (!file.exists()) { vm.showMessage("APK file not found."); return@ApkCard }
                            verifyTarget = apk.localPath
                            vm.viewModelScope.launch(Dispatchers.IO) {
                                verifyResult = ApkVerifier.verify(context, file)
                            }
                        },
                        onDelete = { deleteTarget = apk }
                    )
                }
            }
        }
    }
}

@Composable
fun ApkCard(
    apk: ApkRecord,
    onInstall: () -> Unit,
    onShare: () -> Unit,
    onVerify: () -> Unit,
    onDelete: () -> Unit
) {
    val dateStr = remember(apk.downloadedAt) {
        SimpleDateFormat("dd MMM yyyy HH:mm", Locale.getDefault()).format(Date(apk.downloadedAt))
    }
    val fileExists = remember(apk.localPath) { File(apk.localPath).exists() }

    Card(shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.InstallMobile, null,
                    tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(28.dp))
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(apk.packageName.substringAfterLast("."),
                        style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text("v${apk.versionName} (${apk.versionCode})",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (apk.isDebugSigned) {
                    SuggestionChip(onClick = {}, label = { Text("DEBUG", style = MaterialTheme.typography.labelSmall) })
                } else {
                    SuggestionChip(onClick = {}, label = { Text("RELEASE", style = MaterialTheme.typography.labelSmall) })
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Text("${apk.sizeBytes / 1024} KB",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(dateStr,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (!fileExists) {
                    Text("⚠ File missing",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error)
                }
            }

            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onInstall,
                    enabled = fileExists,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.InstallMobile, null, Modifier.size(14.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Install", style = MaterialTheme.typography.labelMedium)
                }
                OutlinedButton(
                    onClick = onVerify,
                    enabled = fileExists,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.VerifiedUser, null, Modifier.size(14.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Verify", style = MaterialTheme.typography.labelMedium)
                }
                IconButton(onClick = onShare, enabled = fileExists) {
                    Icon(Icons.Default.Share, "Share")
                }
                IconButton(onClick = onDelete) {
                    Icon(Icons.Default.Delete, "Delete", tint = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}

@Composable
fun InfoRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Medium)
    }
}
