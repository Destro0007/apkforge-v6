package com.apkforge.v6.ui.onboarding

import androidx.compose.animation.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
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
import androidx.lifecycle.viewModelScope
import com.apkforge.v6.ui.AppViewModel
import kotlinx.coroutines.launch

/**
 * OnboardingScreen — 3-step friendly setup.
 * Step 1: Welcome
 * Step 2: Connect GitHub (Device Flow — no client_secret)
 * Step 3: Connect AI (OpenRouter free — optional but recommended)
 *
 * Any child of class 5 can follow this.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OnboardingScreen(vm: AppViewModel, onDone: () -> Unit) {
    var step by remember { mutableStateOf(0) }
    val totalSteps = 3

    Box(
        Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF1A0533), Color(0xFF0D1B4B))
                )
            )
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(Modifier.height(32.dp))

            // Step dots
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(bottom = 32.dp)
            ) {
                repeat(totalSteps) { i ->
                    Box(
                        Modifier
                            .size(if (i == step) 24.dp else 8.dp, 8.dp)
                            .clip(CircleShape)
                            .background(if (i == step) Color(0xFF7C3AED) else Color.White.copy(.3f))
                    )
                }
            }

            AnimatedContent(
                targetState = step,
                transitionSpec = {
                    slideInHorizontally { it } + fadeIn() togetherWith
                            slideOutHorizontally { -it } + fadeOut()
                }
            ) { currentStep ->
                when (currentStep) {
                    0 -> WelcomeStep(onNext = { step++ })
                    1 -> GitHubStep(vm = vm, onNext = { step++ }, onSkip = { step++ })
                    2 -> AiStep(vm = vm, onDone = {
                        vm.viewModelScope.launch {
                            vm.prefs.setOnboarded(true)
                        }
                        onDone()
                    })
                }
            }
        }
    }
}

@Composable
private fun WelcomeStep(onNext: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        // Big emoji icon
        Box(
            Modifier
                .size(120.dp)
                .clip(CircleShape)
                .background(Color(0xFF7C3AED).copy(.2f)),
            contentAlignment = Alignment.Center
        ) {
            Text("🚀", fontSize = 56.sp)
        }

        Spacer(Modifier.height(32.dp))

        Text(
            "APKForge",
            style = MaterialTheme.typography.displaySmall,
            fontWeight = FontWeight.ExtraBold,
            color = Color.White
        )

        Text(
            "AI App Builder",
            style = MaterialTheme.typography.titleLarge,
            color = Color(0xFFBB86FC)
        )

        Spacer(Modifier.height(24.dp))

        Text(
            "Turn your idea into a real Android app — no coding needed!\n\nJust describe what you want and AI builds it for you. 🎉",
            style = MaterialTheme.typography.bodyLarge,
            color = Color.White.copy(.8f),
            textAlign = TextAlign.Center,
            lineHeight = 26.sp
        )

        Spacer(Modifier.height(32.dp))

        FeatureRow(icon = "✍️", text = "Describe your app in plain English")
        FeatureRow(icon = "🤖", text = "Free AI writes all the code")
        FeatureRow(icon = "🔨", text = "GitHub builds your APK automatically")
        FeatureRow(icon = "📱", text = "Install on your Android phone!")

        Spacer(Modifier.height(40.dp))

        Button(
            onClick = onNext,
            modifier = Modifier.fillMaxWidth().height(56.dp),
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF7C3AED))
        ) {
            Text("Let's Get Started! →", style = MaterialTheme.typography.titleMedium)
        }
    }
}

@Composable
private fun FeatureRow(icon: String, text: String) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(icon, fontSize = 24.sp)
        Spacer(Modifier.width(12.dp))
        Text(text, color = Color.White.copy(.85f), style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun GitHubStep(vm: AppViewModel, onNext: () -> Unit, onSkip: () -> Unit) {
    // Simplest approach: use a Personal Access Token (PAT) — no OAuth App needed
    var pat by remember { mutableStateOf("") }
    var state by remember { mutableStateOf<GitHubSetupState>(GitHubSetupState.Idle) }
    val scope = rememberCoroutineScope()

    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.size(80.dp).clip(CircleShape).background(Color(0xFF24292E)),
            contentAlignment = Alignment.Center
        ) { Text("🐱", fontSize = 40.sp) }

        Spacer(Modifier.height(24.dp))
        Text("Connect GitHub", style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold, color = Color.White)
        Spacer(Modifier.height(8.dp))
        Text(
            "GitHub builds your APK for FREE in the cloud.\nCreate a free token in 1 minute!",
            color = Color.White.copy(.75f), textAlign = TextAlign.Center,
            style = MaterialTheme.typography.bodyMedium
        )

        Spacer(Modifier.height(20.dp))

        // Step-by-step instructions card
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = Color.White.copy(.07f),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(Modifier.padding(16.dp)) {
                Text("How to get your free token:", color = Color(0xFFBB86FC),
                    fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.height(8.dp))
                listOf(
                    "1️⃣  Go to github.com and sign up (free)",
                    "2️⃣  Click your profile → Settings",
                    "3️⃣  Developer settings → Personal access tokens",
                    "4️⃣  Tokens (classic) → Generate new token",
                    "5️⃣  Select: repo ✅  workflow ✅  → Generate",
                    "6️⃣  Copy the token and paste below!"
                ).forEach {
                    Text(it, color = Color.White.copy(.8f), style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(vertical = 2.dp))
                }
            }
        }

        Spacer(Modifier.height(16.dp))

        OutlinedTextField(
            value = pat,
            onValueChange = { pat = it },
            label = { Text("GitHub Personal Access Token") },
            placeholder = { Text("ghp_xxxxxxxxxxxx", color = Color.White.copy(.3f)) },
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = Color(0xFF7C3AED),
                unfocusedBorderColor = Color.White.copy(.3f),
                focusedLabelColor = Color(0xFFBB86FC),
                unfocusedLabelColor = Color.White.copy(.5f),
                focusedTextColor = Color.White,
                unfocusedTextColor = Color.White
            ),
            singleLine = true
        )

        Spacer(Modifier.height(12.dp))

        when (val s = state) {
            is GitHubSetupState.Loading -> {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(20.dp), color = Color(0xFF7C3AED), strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp))
                    Text(s.message, color = Color.White.copy(.7f), style = MaterialTheme.typography.bodySmall)
                }
            }
            is GitHubSetupState.Done -> {
                Surface(shape = RoundedCornerShape(12.dp), color = Color(0xFF10B981).copy(.15f),
                    modifier = Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("✅", fontSize = 24.sp)
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text("Connected!", color = Color(0xFF10B981), fontWeight = FontWeight.Bold)
                            if (s.username.isNotBlank())
                                Text("@${s.username}", color = Color.White.copy(.6f),
                                    style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                Button(onClick = onNext, modifier = Modifier.fillMaxWidth().height(52.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF7C3AED))) {
                    Text("Continue →", style = MaterialTheme.typography.titleMedium)
                }
            }
            is GitHubSetupState.Error -> {
                Surface(shape = RoundedCornerShape(12.dp),
                    color = Color(0xFFEF4444).copy(.15f), modifier = Modifier.fillMaxWidth()) {
                    Text("❌ ${s.message}", Modifier.padding(12.dp),
                        color = Color(0xFFFC8181), style = MaterialTheme.typography.bodySmall)
                }
                Spacer(Modifier.height(8.dp))
            }
            else -> {}
        }

        if (state !is GitHubSetupState.Done) {
            Spacer(Modifier.height(4.dp))
            Button(
                onClick = {
                    scope.launch {
                        if (pat.isBlank()) { state = GitHubSetupState.Error("Please paste your token first"); return@launch }
                        state = GitHubSetupState.Loading("Verifying token…")
                        try {
                            val client = com.apkforge.v6.domain.github.GitHubClient(pat.trim())
                            val user = client.getAuthenticatedUser()
                            vm.secure.storeGithubToken(pat.trim())
                            if (user.isNotBlank()) vm.prefs.setGithubUser(user)
                            state = GitHubSetupState.Done(user)
                        } catch (e: Exception) {
                            state = GitHubSetupState.Error("Invalid token: ${e.message?.take(80)}")
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth().height(52.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (pat.isNotBlank()) Color(0xFF24292E) else Color(0xFF374151)
                )
            ) { Text("🐱  Connect GitHub", style = MaterialTheme.typography.titleMedium) }

            Spacer(Modifier.height(8.dp))
            TextButton(onClick = onSkip) {
                Text("Skip for now →", color = Color.White.copy(.4f))
            }
        }
    }
}

@Composable
private fun AiStep(vm: AppViewModel, onDone: () -> Unit) {
    var selectedProvider by remember { mutableStateOf("openrouter") }
    var apiKey by remember { mutableStateOf("") }
    var saved by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.size(80.dp).clip(CircleShape).background(Color(0xFF7C3AED).copy(.2f)),
            contentAlignment = Alignment.Center
        ) { Text("🤖", fontSize = 40.sp) }

        Spacer(Modifier.height(24.dp))
        Text("Connect Free AI", style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold, color = Color.White)
        Spacer(Modifier.height(8.dp))
        Text(
            "AI writes all the code for your app.\nUse free models — no payment needed!",
            color = Color.White.copy(.75f), textAlign = TextAlign.Center,
            style = MaterialTheme.typography.bodyMedium
        )

        Spacer(Modifier.height(20.dp))

        // Provider cards
        listOf(
            Triple("openrouter", "OpenRouter", "Best free models (Llama, Gemini, DeepSeek)\nopenrouter.ai → Free → Sign up"),
            Triple("gemini", "Google Gemini", "Google's AI, generous free tier\naistudio.google.com → Get API Key"),
            Triple("groq", "Groq", "Ultra-fast inference, free tier\nconsole.groq.com → API Keys")
        ).forEach { (id, name, desc) ->
            val selected = selectedProvider == id
            Surface(
                onClick = { selectedProvider = id },
                shape = RoundedCornerShape(12.dp),
                color = if (selected) Color(0xFF7C3AED).copy(.25f) else Color.White.copy(.06f),
                border = if (selected) BorderStroke(1.5.dp, Color(0xFF7C3AED))
                         else BorderStroke(1.dp, Color.White.copy(.1f)),
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
            ) {
                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(selected = selected, onClick = { selectedProvider = id },
                        colors = RadioButtonDefaults.colors(selectedColor = Color(0xFF7C3AED)))
                    Spacer(Modifier.width(8.dp))
                    Column {
                        Text(name, color = Color.White, fontWeight = FontWeight.SemiBold,
                            style = MaterialTheme.typography.bodyMedium)
                        Text(desc, color = Color.White.copy(.55f), style = MaterialTheme.typography.bodySmall,
                            lineHeight = 18.sp)
                    }
                }
            }
        }

        Spacer(Modifier.height(16.dp))

        OutlinedTextField(
            value = apiKey,
            onValueChange = { apiKey = it },
            label = { Text("Paste your free API key here") },
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = Color(0xFF7C3AED),
                unfocusedBorderColor = Color.White.copy(.3f),
                focusedLabelColor = Color(0xFFBB86FC),
                unfocusedLabelColor = Color.White.copy(.5f),
                focusedTextColor = Color.White,
                unfocusedTextColor = Color.White
            ),
            singleLine = true,
            trailingIcon = if (saved) {{ Icon(Icons.Default.Check, null, tint = Color(0xFF10B981)) }} else null
        )

        Spacer(Modifier.height(8.dp))

        Text(
            "💡 Get a FREE key: openrouter.ai → Sign up → Free models available!",
            color = Color(0xFFBB86FC),
            style = MaterialTheme.typography.bodySmall,
            textAlign = TextAlign.Center
        )

        Spacer(Modifier.height(20.dp))

        Button(
            onClick = {
                scope.launch {
                    if (apiKey.isNotBlank()) {
                        when (selectedProvider) {
                            "openrouter" -> vm.secure.storeOpenRouterKey(apiKey.trim())
                            "gemini"     -> vm.secure.storeGeminiKey(apiKey.trim())
                            "groq"       -> vm.secure.storeGroqKey(apiKey.trim())
                        }
                        vm.prefs.setAiProvider(selectedProvider)
                        saved = true
                    }
                    vm.prefs.setOnboarded(true)
                    onDone()
                }
            },
            modifier = Modifier.fillMaxWidth().height(56.dp),
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = if (apiKey.isNotBlank()) Color(0xFF7C3AED) else Color(0xFF374151)
            )
        ) {
            Text(
                if (apiKey.isNotBlank()) "🚀  Let's Build Apps!" else "Skip & Set Up Later →",
                style = MaterialTheme.typography.titleMedium
            )
        }
    }
}

sealed class GitHubSetupState {
    object Idle : GitHubSetupState()
    data class Loading(val message: String) : GitHubSetupState()
    data class WaitingForCode(val code: String, val url: String) : GitHubSetupState()
    data class Done(val username: String) : GitHubSetupState()
    data class Error(val message: String) : GitHubSetupState()
}
