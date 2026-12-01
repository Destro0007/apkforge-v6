package com.apkforge.v6.ui.explain

import androidx.compose.animation.*
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.apkforge.v6.domain.ai.ExplainerAgent

/**
 * ExplainFileScreen — the "Explain My App" tutor screen (v6).
 *
 * Shows:
 *   - The source code with syntax-aware styling
 *   - A button to ask the AI to explain it
 *   - The explanation: summary, how-it-works bullets, key concepts, connections
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExplainFileScreen(
    filePath: String,
    fileContent: String,
    explanation: ExplainerAgent.Explanation?,
    isLoading: Boolean,
    onExplain: () -> Unit,
    onBack: () -> Unit
) {
    val fileName = filePath.substringAfterLast("/")

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Explain File", style = MaterialTheme.typography.titleMedium)
                        Text(fileName, style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.outline)
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Default.ArrowBack, "Back")
                    }
                },
                actions = {
                    if (!isLoading) {
                        TextButton(
                            onClick = onExplain,
                            enabled = !isLoading
                        ) {
                            Icon(Icons.Default.AutoAwesome, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Explain")
                        }
                    }
                }
            )
        }
    ) { pad ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(pad)
                .verticalScroll(rememberScrollState())
        ) {
            // ── Source code viewer ────────────────────────────────────────────
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                tonalElevation = 2.dp
            ) {
                Column(Modifier.padding(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Code, null, Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(6.dp))
                        Text(fileName, style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.weight(1f))
                        Text("${fileContent.lines().size} lines",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.outline)
                    }
                    Spacer(Modifier.height(8.dp))
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(max = 220.dp)
                            .horizontalScroll(rememberScrollState())
                    ) {
                        Text(
                            fileContent.lines().take(50).joinToString("\n"),
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f),
                            lineHeight = 18.sp
                        )
                    }
                    if (fileContent.lines().size > 50) {
                        Text("… ${fileContent.lines().size - 50} more lines",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.outline,
                            modifier = Modifier.padding(top = 4.dp))
                    }
                }
            }

            // ── Explain button (shown when no explanation yet) ────────────────
            if (explanation == null && !isLoading) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("🎓", fontSize = 48.sp)
                        Spacer(Modifier.height(12.dp))
                        Text("Tap the button below to get a plain-English\nexplanation of this file",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.outline,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                        Spacer(Modifier.height(20.dp))
                        Button(onClick = onExplain, modifier = Modifier.fillMaxWidth(0.7f)) {
                            Icon(Icons.Default.AutoAwesome, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Explain This File")
                        }
                    }
                }
            }

            // ── Loading state ─────────────────────────────────────────────────
            AnimatedVisibility(isLoading) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    CircularProgressIndicator()
                    Spacer(Modifier.height(12.dp))
                    Text("🤔 AI is reading your code…",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.outline)
                }
            }

            // ── Explanation content ───────────────────────────────────────────
            AnimatedVisibility(explanation != null && !isLoading) {
                explanation?.let { exp ->
                    Column(Modifier.padding(horizontal = 16.dp)) {

                        if (exp.error != null) {
                            ErrorCard(exp.error)
                        } else {
                            // Summary
                            if (exp.summary.isNotBlank()) {
                                ExplainSection(title = "📖 What This File Does", icon = null) {
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f)
                                    ) {
                                        Text(
                                            exp.summary,
                                            Modifier.padding(16.dp),
                                            style = MaterialTheme.typography.bodyLarge,
                                            fontWeight = FontWeight.Medium
                                        )
                                    }
                                }
                            }

                            // How it works
                            if (exp.howItWorks.isNotEmpty()) {
                                ExplainSection(title = "⚙️ How It Works") {
                                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        exp.howItWorks.forEachIndexed { i, bullet ->
                                            Row(verticalAlignment = Alignment.Top) {
                                                Surface(
                                                    shape = RoundedCornerShape(50),
                                                    color = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(22.dp)
                                                ) {
                                                    Box(contentAlignment = Alignment.Center) {
                                                        Text("${i + 1}", fontSize = 10.sp,
                                                            fontWeight = FontWeight.Bold,
                                                            color = MaterialTheme.colorScheme.onPrimary)
                                                    }
                                                }
                                                Spacer(Modifier.width(10.dp))
                                                Text(bullet, style = MaterialTheme.typography.bodyMedium,
                                                    modifier = Modifier.weight(1f))
                                            }
                                        }
                                    }
                                }
                            }

                            // Key concepts
                            if (exp.keyConcepts.isNotEmpty()) {
                                ExplainSection(title = "💡 Key Concepts") {
                                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        exp.keyConcepts.forEach { concept ->
                                            Row(
                                                Modifier
                                                    .fillMaxWidth()
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                                                    .padding(12.dp)
                                            ) {
                                                Text(concept.term,
                                                    Modifier.width(120.dp),
                                                    fontWeight = FontWeight.SemiBold,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.primary)
                                                Text(concept.definition,
                                                    Modifier.weight(1f),
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            }
                                        }
                                    }
                                }
                            }

                            // Connections
                            if (exp.connections.isNotEmpty()) {
                                ExplainSection(title = "🔗 How It Connects") {
                                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        exp.connections.forEach { conn ->
                                            Row(verticalAlignment = Alignment.Top) {
                                                Icon(Icons.Default.ArrowForward, null,
                                                    Modifier.size(16.dp).padding(top = 2.dp),
                                                    tint = MaterialTheme.colorScheme.secondary)
                                                Spacer(Modifier.width(8.dp))
                                                Text(conn, style = MaterialTheme.typography.bodySmall)
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // Re-explain button
                        OutlinedButton(
                            onClick = onExplain,
                            modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp)
                        ) {
                            Icon(Icons.Default.Refresh, null, Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Explain Again")
                        }
                    }
                }
            }

            Spacer(Modifier.height(80.dp))
        }
    }
}

@Composable
private fun ExplainSection(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    content: @Composable () -> Unit
) {
    Column(Modifier.padding(vertical = 10.dp)) {
        Text(title, style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(bottom = 10.dp))
        content()
    }
}

@Composable
private fun ErrorCard(error: String) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.4f),
        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.Top) {
            Icon(Icons.Default.Warning, null, tint = MaterialTheme.colorScheme.error)
            Spacer(Modifier.width(10.dp))
            Text(error, style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onErrorContainer)
        }
    }
}
