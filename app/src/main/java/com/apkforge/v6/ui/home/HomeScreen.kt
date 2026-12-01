package com.apkforge.v6.ui.home

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import com.apkforge.v6.data.model.Project
import com.apkforge.v6.ui.AppViewModel

/**
 * HomeScreen v4 — Dead-simple home screen.
 * Big "Create App" button is the ONLY thing that matters.
 * Recent projects shown below.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    vm: AppViewModel,
    onCreateApp: () -> Unit,
    onOpenProject: (Long) -> Unit,
    onOpenSettings: () -> Unit
) {
    val projects by vm.projects.collectAsState()
    val githubUser by vm.githubUser.collectAsState()
    val isConnected = githubUser.isNotBlank()
    val isAiReady = vm.isAiConfigured()

    Box(
        Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xFF0F0A1E), Color(0xFF0D1B4B), Color(0xFF111827))))
    ) {
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 100.dp)
        ) {
            // ── Header ──────────────────────────────────────────────────────────
            item {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                listOf(Color(0xFF4C1D95).copy(.4f), Color.Transparent)
                            )
                        )
                        .padding(horizontal = 20.dp, vertical = 20.dp)
                ) {
                    Column {
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text("APKForge", style = MaterialTheme.typography.headlineMedium,
                                    color = Color.White, fontWeight = FontWeight.ExtraBold)
                                Text("AI App Builder", style = MaterialTheme.typography.bodyMedium,
                                    color = Color(0xFFBB86FC))
                            }
                            IconButton(
                                onClick = onOpenSettings,
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .background(Color.White.copy(.1f))
                            ) {
                                Icon(Icons.Default.Settings, "Settings", tint = Color.White)
                            }
                        }

                        Spacer(Modifier.height(16.dp))

                        // Status pills
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            StatusPill(
                                label = if (isConnected) "GitHub: @$githubUser" else "GitHub: Not connected",
                                ok = isConnected,
                                onClick = onOpenSettings
                            )
                            StatusPill(
                                label = if (isAiReady) "AI: Ready ✓" else "AI: Tap to set up",
                                ok = isAiReady,
                                onClick = onOpenSettings
                            )
                        }
                    }
                }
            }

            // ── BIG Create Button ────────────────────────────────────────────────
            item {
                Column(Modifier.padding(horizontal = 20.dp)) {
                    // Warning if not set up
                    if (!isConnected || !isAiReady) {
                        Surface(
                            onClick = onOpenSettings,
                            shape = RoundedCornerShape(16.dp),
                            color = Color(0xFFF59E0B).copy(.12f),
                            border = BorderStroke(1.dp, Color(0xFFF59E0B).copy(.3f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text("⚠️", fontSize = 20.sp)
                                Spacer(Modifier.width(10.dp))
                                Column(Modifier.weight(1f)) {
                                    Text("Quick Setup Needed", color = Color(0xFFF59E0B),
                                        fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium)
                                    Text(
                                        buildString {
                                            if (!isConnected) append("• Connect GitHub to build APKs\n")
                                            if (!isAiReady) append("• Add a free AI key to generate code")
                                        }.trimEnd(),
                                        color = Color.White.copy(.65f),
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                                Icon(Icons.Default.ArrowForward, null, tint = Color(0xFFF59E0B),
                                    modifier = Modifier.size(16.dp))
                            }
                        }
                        Spacer(Modifier.height(16.dp))
                    }

                    // THE main button
                    Button(
                        onClick = onCreateApp,
                        modifier = Modifier.fillMaxWidth().height(80.dp),
                        shape = RoundedCornerShape(24.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF7C3AED)),
                        elevation = ButtonDefaults.buttonElevation(8.dp)
                    ) {
                        Box(
                            Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.horizontalGradient(
                                        listOf(Color(0xFF7C3AED), Color(0xFF4F46E5))
                                    ),
                                    RoundedCornerShape(24.dp)
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("✨", fontSize = 28.sp)
                                Spacer(Modifier.width(12.dp))
                                Column {
                                    Text("Create New App",
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.ExtraBold, color = Color.White)
                                    Text("Describe it → AI builds it",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color.White.copy(.75f))
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(8.dp))
                    Text("Free • No coding needed • Builds in ~2 min",
                        color = Color.White.copy(.3f), style = MaterialTheme.typography.labelSmall,
                        textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                }
            }

            // ── Recent projects ──────────────────────────────────────────────────
            if (projects.isNotEmpty()) {
                item {
                    Spacer(Modifier.height(28.dp))
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("My Apps", color = Color.White, fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.titleMedium)
                        Text("${projects.size} app${if (projects.size != 1) "s" else ""}",
                            color = Color.White.copy(.4f), style = MaterialTheme.typography.bodySmall)
                    }
                    Spacer(Modifier.height(10.dp))
                }

                items(projects.take(10)) { project ->
                    ProjectCard(
                        project = project,
                        onClick = { onOpenProject(project.id) },
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp)
                    )
                }
            } else {
                item {
                    // Empty state
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 48.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text("🎯", fontSize = 56.sp)
                        Spacer(Modifier.height(16.dp))
                        Text("No apps yet!", color = Color.White,
                            style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(8.dp))
                        Text("Tap \"Create New App\" above and\ndescribe your first app idea!",
                            color = Color.White.copy(.5f), style = MaterialTheme.typography.bodyMedium,
                            textAlign = TextAlign.Center)
                    }
                }
            }
        }
    }
}

@Composable
private fun StatusPill(label: String, ok: Boolean, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = if (ok) Color(0xFF10B981).copy(.15f) else Color(0xFFF59E0B).copy(.15f),
        border = BorderStroke(
            1.dp,
            if (ok) Color(0xFF10B981).copy(.4f) else Color(0xFFF59E0B).copy(.4f)
        )
    ) {
        Text(
            label,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            color = if (ok) Color(0xFF10B981) else Color(0xFFF59E0B),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Medium
        )
    }
}

@Composable
private fun ProjectCard(project: Project, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = Color.White.copy(.07f),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            // Icon/avatar
            Box(
                Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(
                        Brush.linearGradient(
                            listOf(Color(0xFF7C3AED), Color(0xFF4F46E5))
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    project.name.take(1).uppercase(),
                    color = Color.White,
                    fontWeight = FontWeight.ExtraBold,
                    style = MaterialTheme.typography.titleLarge
                )
            }

            Spacer(Modifier.width(12.dp))

            Column(Modifier.weight(1f)) {
                Text(project.name, color = Color.White, fontWeight = FontWeight.SemiBold,
                    style = MaterialTheme.typography.bodyLarge, maxLines = 1)
                Text(project.applicationId, color = Color.White.copy(.4f),
                    style = MaterialTheme.typography.bodySmall, maxLines = 1)
                if (project.description.isNotBlank()) {
                    Text(project.description, color = Color.White.copy(.55f),
                        style = MaterialTheme.typography.labelSmall, maxLines = 1)
                }
            }

            Icon(Icons.Default.ChevronRight, null, tint = Color.White.copy(.3f))
        }
    }
}
