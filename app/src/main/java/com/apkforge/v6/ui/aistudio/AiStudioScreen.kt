package com.apkforge.v6.ui.aistudio

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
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
import com.apkforge.v6.data.model.AiMessage
import com.apkforge.v6.data.model.Project
import com.apkforge.v6.domain.ai.*
import com.apkforge.v6.domain.build.ProjectAssembler
import com.apkforge.v6.ui.AppViewModel
import com.apkforge.v6.ui.common.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AiStudioScreen(projectId: Long, vm: AppViewModel, navController: NavController) {
    val messages by vm.repo.observeAiMessages(projectId).collectAsState(initial = emptyList())
    var project by remember { mutableStateOf<Project?>(null) }
    var inputText by remember { mutableStateOf("") }
    var isBusy by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf("") }
    var selectedMode by remember { mutableStateOf("chat") }   // "chat" | "generate" | "review"
    val listState = rememberLazyListState()
    val aiProvider by vm.aiProvider.collectAsState()
    val aiModel by vm.aiModel.collectAsState()

    LaunchedEffect(projectId) { project = vm.repo.getProject(projectId) }
    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) listState.animateScrollToItem(messages.size - 1)
    }

    fun sendMessage(prompt: String) {
        val provider = vm.buildAiProvider()
        if (provider == null) {
            errorMsg = "No AI key set. Go to Settings."
            return
        }
        val model = aiModel.ifBlank {
            when (aiProvider) {
                AiProviderName.OPENROUTER -> OpenRouterProvider.FALLBACK_FREE_MODELS.firstOrNull()?.id ?: ""
                AiProviderName.GEMINI     -> GeminiProvider.KNOWN_MODELS.firstOrNull()?.id ?: ""
                AiProviderName.GROQ       -> GroqProvider.KNOWN_MODELS.firstOrNull()?.id ?: ""
                else -> ""
            }
        }
        if (model.isBlank()) { errorMsg = "No model selected. Set one in Settings."; return }

        isBusy = true
        errorMsg = ""
        vm.viewModelScope.launch(Dispatchers.IO) {
            vm.repo.addAiMessage(AiMessage(projectId = projectId, role = "user", content = prompt,
                provider = aiProvider, model = model))

            try {
                val files = vm.repo.getFiles(projectId)
                val bundle = ProjectAssembler.bundle(files)

                val system = when (selectedMode) {
                    "generate" -> AiPrompts.GENERATE_APP_SYSTEM
                    "review"   -> AiPrompts.REVIEW_SYSTEM
                    else       -> AiPrompts.CODE_FIX_SYSTEM
                }

                val history = messages.takeLast(10).map { ChatMessage(it.role, it.content) }
                val userContent = when (selectedMode) {
                    "generate" -> prompt
                    "review"   -> AiPrompts.reviewUser(bundle) + "\n\nFocus on: $prompt"
                    else       -> "$prompt\n\nCurrent project:\n$bundle"
                }

                val reply = provider.chat(model, system, history + listOf(ChatMessage.user(userContent)))

                vm.repo.addAiMessage(AiMessage(projectId = projectId, role = "assistant", content = reply,
                    provider = aiProvider, model = model))

                // If the reply has file markers, offer to apply it
            } catch (e: Exception) {
                errorMsg = e.message ?: "AI error"
            } finally {
                isBusy = false
            }
        }
    }

    fun applyLastReply() {
        val lastAi = messages.lastOrNull { it.role == "assistant" } ?: return
        val parsed = ProjectAssembler.parseAiResponse(projectId, lastAi.content)
        if (parsed.isEmpty()) { vm.showMessage("No file blocks found in the last AI reply."); return }
        vm.viewModelScope.launch {
            vm.repo.createBackup(projectId, "Before AI apply")
            val current = vm.repo.getFiles(projectId).associateBy { it.path }.toMutableMap()
            for (f in parsed) current[f.path] = f
            vm.repo.replaceAllFiles(projectId, current.values.toList())
            vm.showMessage("Applied ${parsed.size} file(s). Backup saved.")
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(project?.name?.let { "AI Studio – $it" } ?: "AI Studio") },
                navigationIcon = {
                    IconButton(onClick = { navController.popBackStack() }) {
                        Icon(Icons.Default.ArrowBack, "Back")
                    }
                },
                actions = {
                    IconButton(onClick = {
                        vm.viewModelScope.launch { vm.repo.clearAiHistory(projectId) }
                    }) { Icon(Icons.Default.DeleteSweep, "Clear history") }
                }
            )
        }
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            // Mode selector
            Row(
                Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceVariant).padding(8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf("chat" to "Chat", "generate" to "Generate", "review" to "Review").forEach { (mode, label) ->
                    FilterChip(
                        selected = selectedMode == mode,
                        onClick = { selectedMode = mode },
                        label = { Text(label, style = MaterialTheme.typography.labelSmall) }
                    )
                }
                Spacer(Modifier.weight(1f))
                Text(
                    when (aiProvider) {
                        AiProviderName.OPENROUTER -> "OpenRouter"
                        AiProviderName.GEMINI     -> "Gemini"
                        AiProviderName.GROQ       -> "Groq"
                        else -> ""
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.align(Alignment.CenterVertically)
                )
            }

            // Messages list
            LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f).padding(horizontal = 12.dp),
                contentPadding = PaddingValues(vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (messages.isEmpty()) {
                    item {
                        EmptyState(
                            icon = Icons.Default.AutoAwesome,
                            message = when (selectedMode) {
                                "generate" -> "Describe an app and I'll generate all the source files."
                                "review"   -> "I'll review your project for errors and security issues."
                                else       -> "Ask me anything about your code. I can fix errors, explain code, refactor, and more."
                            }
                        )
                    }
                }
                items(messages, key = { it.id }) { msg ->
                    MessageBubble(msg)
                }
                if (isBusy) {
                    item {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                            CircularProgressIndicator(modifier = Modifier.size(24.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Thinking…", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }

            // Error
            if (errorMsg.isNotBlank()) {
                Text(errorMsg, color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(horizontal = 16.dp))
            }

            // Apply button
            if (messages.any { it.role == "assistant" && it.content.contains("### FILE:") }) {
                OutlinedButton(
                    onClick = { applyLastReply() },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp)
                ) {
                    Icon(Icons.Default.PlayArrow, null, Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Apply last AI changes to project")
                }
            }

            // Input
            Row(
                Modifier.fillMaxWidth().padding(12.dp),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = inputText,
                    onValueChange = { inputText = it },
                    placeholder = { Text(when (selectedMode) {
                        "generate" -> "Describe the app to generate…"
                        "review"   -> "Optionally focus the review (or leave blank)…"
                        else       -> "Ask a question or describe a problem…"
                    }) },
                    modifier = Modifier.weight(1f),
                    maxLines = 5,
                    enabled = !isBusy
                )
                IconButton(
                    onClick = {
                        val prompt = inputText.trim()
                        if (prompt.isNotBlank()) {
                            inputText = ""
                            sendMessage(prompt)
                        }
                    },
                    enabled = inputText.isNotBlank() && !isBusy,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(Icons.Default.Send, "Send", tint = MaterialTheme.colorScheme.primary)
                }
            }
        }
    }
}

@Composable
fun MessageBubble(msg: AiMessage) {
    val isUser = msg.role == "user"
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start
    ) {
        Surface(
            color = if (isUser) MaterialTheme.colorScheme.primaryContainer
            else MaterialTheme.colorScheme.surfaceVariant,
            shape = RoundedCornerShape(
                topStart = if (isUser) 16.dp else 4.dp,
                topEnd = if (isUser) 4.dp else 16.dp,
                bottomStart = 16.dp, bottomEnd = 16.dp
            ),
            modifier = Modifier.widthIn(max = 320.dp)
        ) {
            Text(
                text = msg.content,
                modifier = Modifier.padding(12.dp),
                style = MaterialTheme.typography.bodySmall,
                color = if (isUser) MaterialTheme.colorScheme.onPrimaryContainer
                else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
