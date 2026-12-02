package com.apkforge.v6.ui.wizard

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import androidx.lifecycle.viewModelScope
import com.apkforge.v6.data.model.Project
import com.apkforge.v6.domain.ai.*
import com.apkforge.v6.ui.AppViewModel
import kotlinx.coroutines.launch

enum class WizardStep { Describe, Clarify, Generating, Preview }

@Composable
fun WizardScreen(
    vm: AppViewModel,
    onNavigateToBuild: (Long) -> Unit,
    onBack: () -> Unit
) {
    var step by remember { mutableStateOf(WizardStep.Describe) }
    var description by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf("📝 Notes & Productivity") }
    var clarifyQuestions by remember { mutableStateOf<List<ClarifyingAgent.Question>>(emptyList()) }
    var clarifyAnswers by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var generationResult by remember { mutableStateOf<AppGeneratorAgent.GenerationResult?>(null) }
    var improveText by remember { mutableStateOf("") }
    var createdProjectId by remember { mutableStateOf(-1L) }

    val agentStatus by vm.generatorStatus.collectAsState()
    val streamedFiles by vm.streamedFiles.collectAsState()

    Box(
        Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xFF0A0A1A), Color(0xFF0D1B4B), Color(0xFF111827))))
    ) {
        AnimatedContent(targetState = step, label = "wizard") { currentStep ->
            when (currentStep) {
                WizardStep.Describe -> DescribeStep(
                    description = description,
                    onDescriptionChange = { description = it },
                    selectedCategory = selectedCategory,
                    onCategoryChange = { selectedCategory = it },
                    onBack = onBack,
                    onNext = { desc, cat ->
                        description = desc
                        selectedCategory = cat
                        step = WizardStep.Generating
                        vm.generateApp(desc, cat, emptyMap()) { res, projId ->
                            generationResult = res
                            createdProjectId = projId
                            step = WizardStep.Preview
                        }
                    }
                )

                WizardStep.Clarify -> ClarifyStep(
                    questions = clarifyQuestions,
                    answers = clarifyAnswers,
                    onAnswerChange = { id, ans -> clarifyAnswers = clarifyAnswers + (id to ans) },
                    onGenerate = { answers ->
                        clarifyAnswers = answers
                        step = WizardStep.Generating
                        vm.viewModelScope.launch {
                            vm.generateApp(description, selectedCategory, answers) { res, projId ->
                                generationResult = res
                                createdProjectId = projId
                                step = WizardStep.Preview
                            }
                        }
                    },
                    onSkip = {
                        step = WizardStep.Generating
                        vm.viewModelScope.launch {
                            vm.generateApp(description, selectedCategory, emptyMap()) { res, projId ->
                                generationResult = res
                                createdProjectId = projId
                                step = WizardStep.Preview
                            }
                        }
                    }
                )

                WizardStep.Generating -> GeneratingStep(
                    status = agentStatus,
                    streamedFiles = streamedFiles
                )

                WizardStep.Preview -> if (createdProjectId <= 0L || generationResult?.error != null || generationResult?.files.isNullOrEmpty()) {
                    FailedStep(
                        message = generationResult?.error ?: "Something went wrong.",
                        onRetry = { step = WizardStep.Describe },
                        onBack = onBack
                    )
                } else PreviewStep(
                    result = generationResult,
                    improveText = improveText,
                    onImproveChange = { improveText = it },
                    onImprove = {
                        val res = generationResult ?: return@PreviewStep
                        step = WizardStep.Generating
                        vm.viewModelScope.launch {
                            vm.improveApp(improveText, res.files, createdProjectId) { newRes ->
                                generationResult = newRes
                                improveText = ""
                                step = WizardStep.Preview
                            }
                        }
                    },
                    onRegenerate = {
                        step = WizardStep.Generating
                        vm.viewModelScope.launch {
                            vm.generateApp(description, selectedCategory, clarifyAnswers) { res, projId ->
                                generationResult = res
                                createdProjectId = projId
                                step = WizardStep.Preview
                            }
                        }
                    },
                    onBuild = { onNavigateToBuild(createdProjectId) }
                )
            }
        }
    }
}

// ── Step 1: Describe ─────────────────────────────────────────────────────────

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DescribeStep(
    description: String,
    onDescriptionChange: (String) -> Unit,
    selectedCategory: String,
    onCategoryChange: (String) -> Unit,
    onBack: () -> Unit,
    onNext: (String, String) -> Unit
) {
    val context = LocalContext.current
    var voice by remember { mutableStateOf<VoiceInputManager?>(null) }
    val voiceState by remember(voice) {
        voice?.state ?: kotlinx.coroutines.flow.MutableStateFlow(VoiceInputManager.VoiceState.Idle)
    }.collectAsState()
    val partialText by remember(voice) {
        voice?.partialText ?: kotlinx.coroutines.flow.MutableStateFlow("")
    }.collectAsState()

    val micPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            if (voice == null) voice = VoiceInputManager(context)
            voice?.start()
        }
    }

    // Apply partial voice text to description
    LaunchedEffect(voiceState) {
        if (voiceState is VoiceInputManager.VoiceState.Done) {
            onDescriptionChange((voiceState as VoiceInputManager.VoiceState.Done).text)
            voice?.destroy()
            voice = null
        }
    }

    DisposableEffect(Unit) {
        onDispose { voice?.destroy() }
    }

    val isListening = voiceState is VoiceInputManager.VoiceState.Listening
    val displayText = if (isListening && partialText.isNotBlank()) partialText else description

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp)
    ) {
        // Back button
        IconButton(onClick = onBack, Modifier.align(Alignment.Start)) {
            Icon(Icons.Default.ArrowBack, "Back", tint = Color.White)
        }

        Spacer(Modifier.height(8.dp))

        Text("Describe Your App", style = MaterialTheme.typography.headlineSmall,
            color = Color.White, fontWeight = FontWeight.ExtraBold)
        Text("Use plain words — no coding needed!",
            color = Color(0xFFBB86FC), style = MaterialTheme.typography.bodyMedium)

        Spacer(Modifier.height(24.dp))

        // Description box with voice button
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = Color.White.copy(.07f),
            border = BorderStroke(
                1.dp,
                if (isListening) Color(0xFF7C3AED) else Color.White.copy(.15f)
            ),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(Modifier.padding(4.dp)) {
                OutlinedTextField(
                    value = displayText,
                    onValueChange = onDescriptionChange,
                    placeholder = {
                        Text("e.g. A simple to-do list with colored categories and reminders",
                            color = Color.White.copy(.3f))
                    },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 130.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        focusedBorderColor = Color.Transparent,
                        unfocusedBorderColor = Color.Transparent
                    ),
                    maxLines = 8
                )

                // Voice button row
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("${displayText.length} chars",
                        color = Color.White.copy(.25f), style = MaterialTheme.typography.labelSmall)

                    if (isListening) {
                        // Animated listening indicator
                        TextButton(onClick = { voice?.stop() }) {
                            Icon(Icons.Default.Stop, null, tint = Color.Red, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Stop", color = Color.Red, style = MaterialTheme.typography.labelMedium)
                        }
                    } else {
                        TextButton(onClick = {
                            micPermission.launch(Manifest.permission.RECORD_AUDIO)
                        }) {
                            Icon(Icons.Default.Mic, null,
                                tint = Color(0xFFBB86FC), modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Speak", color = Color(0xFFBB86FC),
                                style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }
        }

        // Example chips
        Spacer(Modifier.height(16.dp))
        Text("💡 Examples", color = Color.White.copy(.5f),
            style = MaterialTheme.typography.labelMedium)
        Spacer(Modifier.height(8.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(AppGeneratorAgent.EXAMPLE_PROMPTS) { example ->
                SuggestionChip(
                    onClick = { onDescriptionChange(example) },
                    label = { Text(example, style = MaterialTheme.typography.labelSmall) },
                    colors = SuggestionChipDefaults.suggestionChipColors(
                        containerColor = Color.White.copy(.08f),
                        labelColor = Color.White.copy(.7f)
                    )
                )
            }
        }

        // Category grid
        Spacer(Modifier.height(24.dp))
        Text("📱 Category", color = Color.White.copy(.5f),
            style = MaterialTheme.typography.labelMedium)
        Spacer(Modifier.height(8.dp))

        val categories = AppGeneratorAgent.APP_CATEGORIES
        for (row in categories.chunked(3)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (cat in row) {
                    val selected = cat == selectedCategory
                    Surface(
                        onClick = { onCategoryChange(cat) },
                        shape = RoundedCornerShape(12.dp),
                        color = if (selected) Color(0xFF7C3AED).copy(.3f) else Color.White.copy(.06f),
                        border = BorderStroke(1.dp,
                            if (selected) Color(0xFF7C3AED) else Color.White.copy(.1f)),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(cat.take(2), modifier = Modifier.padding(10.dp).fillMaxWidth(),
                            textAlign = TextAlign.Center, fontSize = 20.sp)
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }

        Spacer(Modifier.height(24.dp))

        // Generate button
        Button(
            onClick = { if (description.length >= 10) onNext(description, selectedCategory) },
            enabled = description.length >= 10,
            modifier = Modifier.fillMaxWidth().height(60.dp),
            shape = RoundedCornerShape(18.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF7C3AED))
        ) {
            Text("Generate My App with AI ✨",
                style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        }

        if (description.length in 1..9) {
            Spacer(Modifier.height(6.dp))
            Text("Write a bit more (${10 - description.length} more chars)",
                color = Color(0xFFF59E0B), style = MaterialTheme.typography.labelSmall,
                modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
        }

        Spacer(Modifier.height(32.dp))
    }
}

// ── Step 2: Clarify ──────────────────────────────────────────────────────────

@Composable
private fun ClarifyStep(
    questions: List<ClarifyingAgent.Question>,
    answers: Map<String, String>,
    onAnswerChange: (String, String) -> Unit,
    onGenerate: (Map<String, String>) -> Unit,
    onSkip: () -> Unit
) {
    var localAnswers by remember { mutableStateOf(answers) }

    // Pre-fill defaults
    LaunchedEffect(questions) {
        val defaults = questions.associate { q -> q.id to (answers[q.id] ?: q.defaultOption) }
        localAnswers = defaults
        defaults.forEach { (id, ans) -> onAnswerChange(id, ans) }
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(24.dp)
    ) {
        Text("🤔 Quick Questions", style = MaterialTheme.typography.headlineSmall,
            color = Color.White, fontWeight = FontWeight.ExtraBold)
        Text("Your answers help the AI make exactly what you want!",
            color = Color(0xFFBB86FC), style = MaterialTheme.typography.bodyMedium)

        Spacer(Modifier.height(24.dp))

        questions.forEachIndexed { i, q ->
            Text("${i + 1}. ${q.text}", color = Color.White,
                style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(10.dp))

            if (q.options.isNotEmpty()) {
                q.options.forEach { option ->
                    val selected = localAnswers[q.id] == option
                    Surface(
                        onClick = {
                            localAnswers = localAnswers + (q.id to option)
                            onAnswerChange(q.id, option)
                        },
                        shape = RoundedCornerShape(12.dp),
                        color = if (selected) Color(0xFF7C3AED).copy(.25f) else Color.White.copy(.06f),
                        border = BorderStroke(1.dp,
                            if (selected) Color(0xFF7C3AED) else Color.White.copy(.1f)),
                        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)
                    ) {
                        Row(
                            Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = selected,
                                onClick = null,
                                colors = RadioButtonDefaults.colors(
                                    selectedColor = Color(0xFF7C3AED),
                                    unselectedColor = Color.White.copy(.4f)
                                )
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(option, color = Color.White,
                                style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            } else {
                OutlinedTextField(
                    value = localAnswers[q.id] ?: "",
                    onValueChange = { v ->
                        localAnswers = localAnswers + (q.id to v)
                        onAnswerChange(q.id, v)
                    },
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        focusedBorderColor = Color(0xFF7C3AED),
                        unfocusedBorderColor = Color.White.copy(.2f)
                    )
                )
            }
            Spacer(Modifier.height(20.dp))
        }

        Button(
            onClick = { onGenerate(localAnswers) },
            modifier = Modifier.fillMaxWidth().height(60.dp),
            shape = RoundedCornerShape(18.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF7C3AED))
        ) {
            Text("Generate with My Answers ✨",
                style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        }

        Spacer(Modifier.height(10.dp))

        TextButton(onClick = onSkip, Modifier.fillMaxWidth()) {
            Text("Skip questions, just generate",
                color = Color.White.copy(.4f), style = MaterialTheme.typography.bodyMedium)
        }
    }
}

// ── Step 3: Generating ───────────────────────────────────────────────────────

@Composable
private fun GeneratingStep(
    status: String,
    streamedFiles: List<String>
) {
    val funFacts = listOf(
        "🧠 AI writes ~200 lines of code per second",
        "📱 Your app will work on 95% of Android phones",
        "⚡ The build takes ~90 seconds on GitHub Actions",
        "🔧 Auto-fix can repair most errors automatically",
        "🌍 Android has 3 billion active devices worldwide",
        "✨ Jetpack Compose makes beautiful UIs easy to build"
    )
    var factIndex by remember { mutableStateOf(0) }

    LaunchedEffect(Unit) {
        while (true) {
            kotlinx.coroutines.delay(4000)
            factIndex = (factIndex + 1) % funFacts.size
        }
    }

    Column(
        Modifier.fillMaxSize().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        // Animated ring
        Box(
            Modifier
                .size(100.dp)
                .clip(CircleShape)
                .background(Brush.radialGradient(listOf(Color(0xFF7C3AED).copy(.3f), Color.Transparent))),
            contentAlignment = Alignment.Center
        ) {
            CircularProgressIndicator(
                color = Color(0xFF7C3AED),
                strokeWidth = 4.dp,
                modifier = Modifier.size(80.dp)
            )
            Text("🤖", fontSize = 36.sp)
        }

        Spacer(Modifier.height(24.dp))

        Text("Building Your App…", style = MaterialTheme.typography.headlineSmall,
            color = Color.White, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)

        Spacer(Modifier.height(12.dp))

        // Live status
        AnimatedContent(targetState = status, label = "status") { s ->
            Text(s, color = Color(0xFFBB86FC), style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        }

        // Live streamed files
        if (streamedFiles.isNotEmpty()) {
            Spacer(Modifier.height(20.dp))
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = Color.White.copy(.06f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(16.dp)) {
                    Text("📄 Generated files (${streamedFiles.size})",
                        color = Color.White.copy(.5f), style = MaterialTheme.typography.labelMedium)
                    Spacer(Modifier.height(8.dp))
                    streamedFiles.takeLast(5).forEach { file ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.CheckCircle, null,
                                tint = Color(0xFF10B981), modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(file.substringAfterLast("/"),
                                color = Color.White.copy(.7f),
                                style = MaterialTheme.typography.labelSmall)
                        }
                        Spacer(Modifier.height(3.dp))
                    }
                }
            }
        }

        Spacer(Modifier.height(32.dp))

        // Fun fact card
        AnimatedContent(targetState = factIndex, label = "fact",
            transitionSpec = { fadeIn() togetherWith fadeOut() }
        ) { idx ->
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = Color.White.copy(.05f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(funFacts[idx],
                    modifier = Modifier.padding(16.dp),
                    color = Color.White.copy(.5f),
                    style = MaterialTheme.typography.bodySmall,
                    textAlign = TextAlign.Center)
            }
        }
    }
}

// ── Step 4: Preview ──────────────────────────────────────────────────────────

@Composable
private fun PreviewStep(
    result: AppGeneratorAgent.GenerationResult?,
    improveText: String,
    onImproveChange: (String) -> Unit,
    onImprove: () -> Unit,
    onRegenerate: () -> Unit,
    onBuild: () -> Unit
) {
    if (result == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("Generation failed. Please try again.", color = Color.White)
        }
        return
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp)
    ) {
        // Success banner
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = Color(0xFF10B981).copy(.12f),
            border = BorderStroke(1.dp, Color(0xFF10B981).copy(.3f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(Modifier.padding(20.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("✅", fontSize = 28.sp)
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(result.projectName, color = Color.White,
                            fontWeight = FontWeight.ExtraBold,
                            style = MaterialTheme.typography.titleLarge)
                        Text(result.packageName, color = Color.White.copy(.5f),
                            style = MaterialTheme.typography.labelSmall)
                    }
                }
                if (result.description.isNotBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Text(result.description, color = Color.White.copy(.7f),
                        style = MaterialTheme.typography.bodySmall)
                }
            }
        }

        // Plan summary (if available)
        result.plan?.let { plan ->
            if (plan.screens.isNotEmpty() || plan.features.isNotEmpty()) {
                Spacer(Modifier.height(16.dp))
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color(0xFF4F46E5).copy(.1f),
                    border = BorderStroke(1.dp, Color(0xFF4F46E5).copy(.3f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.padding(16.dp)) {
                        Text("🧠 AI Plan", color = Color(0xFF818CF8),
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.labelLarge)
                        Spacer(Modifier.height(6.dp))
                        if (plan.screens.isNotEmpty())
                            Text("Screens: ${plan.screens.joinToString(", ")}",
                                color = Color.White.copy(.6f), style = MaterialTheme.typography.bodySmall)
                        if (plan.features.isNotEmpty())
                            Text("Features: ${plan.features.joinToString(", ")}",
                                color = Color.White.copy(.6f), style = MaterialTheme.typography.bodySmall)
                        if (plan.dataLayer.isNotBlank())
                            Text("Data: ${plan.dataLayer}",
                                color = Color.White.copy(.6f), style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }

        // File list
        Spacer(Modifier.height(16.dp))
        Text("📁 ${result.files.size} files generated",
            color = Color.White.copy(.5f), style = MaterialTheme.typography.labelMedium)
        Spacer(Modifier.height(8.dp))

        result.files.forEach { file ->
            val icon = when {
                file.path.endsWith(".kt") -> "📄"
                file.path.endsWith(".xml") -> "🗂️"
                file.path.endsWith(".kts") -> "⚙️"
                file.path.endsWith(".yml") -> "🔧"
                else -> "📋"
            }
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(icon, fontSize = 14.sp)
                Spacer(Modifier.width(8.dp))
                Text(file.path.substringAfterLast("/"),
                    color = Color.White.copy(.7f), style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.weight(1f))
                Text("${file.content.lines().size} lines",
                    color = Color.White.copy(.3f), style = MaterialTheme.typography.labelSmall)
            }
        }

        // Improve box
        Spacer(Modifier.height(24.dp))
        Text("✏️ Want to change something?", color = Color.White.copy(.5f),
            style = MaterialTheme.typography.labelMedium)
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = improveText,
            onValueChange = onImproveChange,
            placeholder = { Text("e.g. Add dark mode, change colors to blue",
                color = Color.White.copy(.25f)) },
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = Color.White,
                unfocusedTextColor = Color.White,
                focusedBorderColor = Color(0xFF7C3AED),
                unfocusedBorderColor = Color.White.copy(.2f)
            ),
            trailingIcon = {
                if (improveText.isNotBlank()) {
                    IconButton(onClick = onImprove) {
                        Icon(Icons.Default.Send, null, tint = Color(0xFF7C3AED))
                    }
                }
            }
        )

        Spacer(Modifier.height(24.dp))

        // Action buttons
        Button(
            onClick = onBuild,
            modifier = Modifier.fillMaxWidth().height(64.dp),
            shape = RoundedCornerShape(20.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF7C3AED))
        ) {
            Text("🚀 Build APK Now!", style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.ExtraBold)
        }

        Spacer(Modifier.height(10.dp))

        OutlinedButton(
            onClick = onRegenerate,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, Color.White.copy(.2f))
        ) {
            Icon(Icons.Default.Refresh, null, tint = Color.White.copy(.6f),
                modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(8.dp))
            Text("Regenerate from scratch", color = Color.White.copy(.6f))
        }

        Spacer(Modifier.height(32.dp))
    }
}


@Composable
private fun FailedStep(message: String, onRetry: () -> Unit, onBack: () -> Unit) {
    val needsKey = message.contains("No AI provider", true) || message.contains("key", true) || message.contains("401") || message.contains("403")
    Column(
        Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("😕", fontSize = 48.sp)
        Spacer(Modifier.height(12.dp))
        Text("Could not create the app", color = Color.White, fontWeight = FontWeight.Bold,
            style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(8.dp))
        Text(
            if (needsKey) "Add a free AI key first: Settings → OpenRouter → Sign in or paste key.\n\n$message" else message,
            color = Color.White.copy(.7f), style = MaterialTheme.typography.bodyMedium
        )
        Spacer(Modifier.height(20.dp))
        Button(onClick = onRetry, modifier = Modifier.fillMaxWidth()) { Text("Try again") }
        TextButton(onClick = onBack) { Text("Go back") }
    }
}
