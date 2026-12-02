package com.apkforge.v6.ui.settings

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavController
import com.apkforge.v6.domain.ai.*
import com.apkforge.v6.domain.github.GitHubAuth
import com.apkforge.v6.ui.AppViewModel
import com.apkforge.v6.ui.common.SectionHeader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(vm: AppViewModel, navController: NavController) {
    val scrollState = rememberScrollState()

    // Prefs state
    val githubUser by vm.githubUser.collectAsState()
    val aiProvider by vm.aiProvider.collectAsState()
    val aiModel by vm.aiModel.collectAsState()
    val autoFix by vm.prefs.autoFix.collectAsState(initial = true)
    val maxRetries by vm.prefs.maxFixRetries.collectAsState(initial = 3)
    val theme by vm.prefs.theme.collectAsState(initial = "system")
    val defaultRepo by vm.prefs.defaultRepo.collectAsState(initial = "")
    val defaultMinSdk by vm.prefs.defaultMinSdk.collectAsState(initial = 24)
    val defaultTargetSdk by vm.prefs.defaultTargetSdk.collectAsState(initial = 34)

    // UI state
    var showGitHubSection by remember { mutableStateOf(true) }
    var showAiSection by remember { mutableStateOf(true) }
    var showBuildSection by remember { mutableStateOf(false) }

    // GitHub Device Flow state (saveable so it survives rotation / the app being recreated while you're in the browser)
    var deviceCode by rememberSaveable { mutableStateOf("") }
    var userCode by rememberSaveable { mutableStateOf("") }
    var verificationUrl by rememberSaveable { mutableStateOf("") }
    var deviceInterval by rememberSaveable { mutableStateOf(5) }
    var deviceExpiresAt by rememberSaveable { mutableStateOf(0L) }
    var activeClientId by rememberSaveable { mutableStateOf("") }
    var deviceFlowStatus by rememberSaveable { mutableStateOf("") }
    var deviceFlowBusy by remember { mutableStateOf(false) }
    var deviceFlowError by remember { mutableStateOf("") }
    var resumeNow by remember { mutableStateOf(false) }
    var patMode by remember { mutableStateOf(false) }
    var showOtherProviders by rememberSaveable { mutableStateOf(false) }
    var showManualKey by rememberSaveable { mutableStateOf(false) }
    var patInput by remember { mutableStateOf("") }
    var patVisible by remember { mutableStateOf(false) }
    var clientId by remember { mutableStateOf("") }
    val uriHandler = LocalUriHandler.current
    val clipboard = LocalClipboardManager.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val resetDeviceFlow = { deviceCode = ""; userCode = ""; deviceFlowStatus = "" }

    // Check GitHub immediately when the user comes back from the browser
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) resumeNow = true }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Poll for the token while a device code is active. Network errors never end the wait.
    LaunchedEffect(deviceCode) {
        if (deviceCode.isBlank()) return@LaunchedEffect
        var interval = deviceInterval.toLong().coerceAtLeast(5)
        var lastPoll = 0L
        var pendingToken: String? = null
        while (isActive && deviceCode.isNotBlank()) {
            val now = System.currentTimeMillis()
            if (now > deviceExpiresAt) {
                deviceFlowError = "The code expired. Tap \"Sign in with GitHub\" to get a new one."
                resetDeviceFlow(); break
            }
            if (resumeNow || now - lastPoll >= interval * 1000) {
                resumeNow = false; lastPoll = now
                try {
                    if (pendingToken == null) {
                        when (val r = withContext(Dispatchers.IO) { GitHubAuth.pollForToken(activeClientId, deviceCode) }) {
                            is GitHubAuth.PollResult.Success -> pendingToken = r.token
                            is GitHubAuth.PollResult.SlowDown -> interval += 5
                            is GitHubAuth.PollResult.Pending -> deviceFlowStatus = "Waiting for you to approve on GitHub\u2026"
                            is GitHubAuth.PollResult.Error -> { deviceFlowError = r.message; resetDeviceFlow(); break }
                        }
                    }
                    val token = pendingToken
                    if (token != null) {
                        deviceFlowStatus = "Approved \u2014 finishing sign-in\u2026"
                        val login = withContext(Dispatchers.IO) { GitHubAuth.verifyToken(token) }
                        withContext(Dispatchers.IO) {
                            vm.secure.storeGithubToken(token)
                            vm.prefs.setGithubUser(login)
                        }
                        deviceFlowError = ""
                        resetDeviceFlow(); break
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: java.io.IOException) {
                    deviceFlowStatus = "No connection to GitHub \u2014 will keep trying\u2026"
                } catch (e: Exception) {
                    deviceFlowError = e.message ?: "Sign-in failed"
                    resetDeviceFlow(); break
                }
            }
            delay(1000)
        }
    }

    // Load stored client ID
    LaunchedEffect(Unit) {
        clientId = vm.secure.getGithubClientId()?.takeIf { it != GitHubAuth.DEFAULT_CLIENT_ID } ?: ""
    }

    // AI key state
    var openRouterKey by remember { mutableStateOf("") }
    var geminiKey by remember { mutableStateOf("") }
    var groqKey by remember { mutableStateOf("") }
    var openRouterVisible by remember { mutableStateOf(false) }
    var geminiVisible by remember { mutableStateOf(false) }
    var groqVisible by remember { mutableStateOf(false) }
    var modelList by remember { mutableStateOf<List<AiModel>>(emptyList()) }
    var modelLoading by remember { mutableStateOf(false) }
    var modelError by remember { mutableStateOf("") }

    // Load stored API keys (masked)
    LaunchedEffect(Unit) {
        openRouterKey = vm.secure.getOpenRouterKey()?.let { "•".repeat(minOf(it.length, 20)) } ?: ""
        geminiKey     = vm.secure.getGeminiKey()?.let    { "•".repeat(minOf(it.length, 20)) } ?: ""
        groqKey       = vm.secure.getGroqKey()?.let      { "•".repeat(minOf(it.length, 20)) } ?: ""
    }

    // Load models when provider or key changes
    LaunchedEffect(aiProvider) {
        if (aiProvider.isBlank()) return@LaunchedEffect
        modelLoading = true; modelError = ""
        try {
            modelList = vm.buildAiProvider()?.listModels() ?: emptyList()
        } catch (e: Exception) {
            modelError = e.message ?: "Failed to load models"
        } finally {
            modelLoading = false
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Settings") },
                navigationIcon = {
                    IconButton(onClick = { navController.popBackStack() }) {
                        Icon(Icons.Default.ArrowBack, "Back")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(scrollState)
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {

            // ── GitHub ────────────────────────────────────────────────────
            SectionCard(
                title = "GitHub",
                icon = Icons.Default.Code,
                expanded = showGitHubSection,
                onToggle = { showGitHubSection = !showGitHubSection }
            ) {
                if (githubUser.isNotBlank()) {
                    // Connected state
                    Row(verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Default.CheckCircle, null, tint = MaterialTheme.colorScheme.primary)
                        Column(Modifier.weight(1f)) {
                            Text("Connected as @$githubUser", fontWeight = FontWeight.SemiBold)
                            Text("GitHub is linked", style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        OutlinedButton(onClick = {
                            vm.viewModelScope.launch {
                                vm.secure.clearGithubToken()
                                vm.prefs.setGithubUser("")
                            }
                        }, colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = MaterialTheme.colorScheme.error)) {
                            Text("Disconnect")
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    OutlinedTextField(
                        value = defaultRepo,
                        onValueChange = { vm.viewModelScope.launch { vm.prefs.setDefaultRepo(it) } },
                        label = { Text("Default repository name") },
                        placeholder = { Text("my-android-app") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        supportingText = { Text("APK builds will use this GitHub repo") }
                    )
                } else {
                    // Not connected
                    if (!patMode) {
                        // GitHub sign-in (OAuth Device Flow, no client secret needed)
                        Spacer(Modifier.height(8.dp))
                        if (userCode.isBlank()) {
                            Text(
                                "Connect GitHub to build your apps in the cloud.",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        if (deviceFlowError.isNotBlank()) {
                            Text(deviceFlowError, color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodySmall)
                        }
                        if (userCode.isNotBlank()) {
                            Card(colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.primaryContainer)) {
                                Column(Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text("1. GitHub is opening in your browser (tap the button if it did not).",
                                        style = MaterialTheme.typography.bodySmall)
                                    Text("2. Paste or type this code, then tap Authorize:",
                                        style = MaterialTheme.typography.bodySmall)
                                    Text(userCode, style = MaterialTheme.typography.headlineMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary)
                                    Text("The code is already copied.", style = MaterialTheme.typography.labelSmall)
                                    Button(onClick = {
                                        clipboard.setText(AnnotatedString(userCode))
                                        try { uriHandler.openUri(verificationUrl) } catch (_: Exception) {}
                                    }) {
                                        Icon(Icons.Default.OpenInBrowser, null, Modifier.size(14.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Copy code & open GitHub")
                                    }
                                    Row(verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 2.dp)
                                        Text(deviceFlowStatus.ifBlank { "Waiting for you to approve on GitHub\u2026" },
                                            style = MaterialTheme.typography.labelSmall)
                                    }
                                    TextButton(onClick = { deviceFlowError = ""; resetDeviceFlow() }) { Text("Cancel") }
                                }
                            }
                        } else {
                            Button(
                                onClick = {
                                    val id = clientId.trim().ifBlank { GitHubAuth.DEFAULT_CLIENT_ID }
                                    deviceFlowBusy = true; deviceFlowError = ""
                                    vm.viewModelScope.launch {
                                        try {
                                            val resp = withContext(Dispatchers.IO) {
                                                if (id != GitHubAuth.DEFAULT_CLIENT_ID) vm.secure.storeGithubClientId(id)
                                                GitHubAuth.requestDeviceCode(id)
                                            }
                                            activeClientId = id
                                            deviceInterval = resp.interval
                                            deviceExpiresAt = System.currentTimeMillis() + resp.expiresIn * 1000L
                                            verificationUrl = resp.verificationUri
                                            userCode = resp.userCode
                                            deviceFlowStatus = "Waiting for you to approve on GitHub\u2026"
                                            clipboard.setText(AnnotatedString(resp.userCode))
                                            deviceCode = resp.deviceCode   // starts polling
                                            try { uriHandler.openUri(resp.verificationUri) } catch (_: Exception) {}
                                        } catch (e: java.io.IOException) {
                                            deviceFlowError = "Can't reach GitHub. Check your internet connection and try again."
                                        } catch (e: Exception) {
                                            deviceFlowError = e.message ?: "Sign-in failed"
                                        } finally {
                                            deviceFlowBusy = false
                                        }
                                    }
                                },
                                enabled = !deviceFlowBusy,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                if (deviceFlowBusy) {
                                    CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.onPrimary)
                                    Spacer(Modifier.width(8.dp))
                                }
                                Text("Connect GitHub")
                            }
                        }
                        if (userCode.isBlank()) {
                            TextButton(onClick = { patMode = true }) {
                                Text("Advanced options", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    } else {
                        // Advanced: personal token / own OAuth app
                        Spacer(Modifier.height(8.dp))
                        TextButton(onClick = { patMode = false }) { Text("\u2190 Back to simple sign-in") }
                        OutlinedTextField(
                            value = clientId,
                            onValueChange = { clientId = it },
                            label = { Text("Your own OAuth App Client ID (optional)") },
                            placeholder = { Text("Using APKForge's GitHub app") },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true
                        )
                        OutlinedTextField(
                            value = patInput,
                            onValueChange = { patInput = it },
                            label = { Text("Personal Access Token") },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            visualTransformation = if (patVisible) VisualTransformation.None else PasswordVisualTransformation(),
                            trailingIcon = {
                                IconButton(onClick = { patVisible = !patVisible }) {
                                    Icon(if (patVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility, null)
                                }
                            },
                            supportingText = { Text("Needs: repo, workflow scopes") }
                        )
                        Button(
                            onClick = {
                                if (patInput.isBlank()) return@Button
                                deviceFlowBusy = true; deviceFlowError = ""
                                vm.viewModelScope.launch(Dispatchers.IO) {
                                    try {
                                        val login = GitHubAuth.verifyToken(patInput)
                                        vm.secure.storeGithubToken(patInput)
                                        vm.prefs.setGithubUser(login)
                                        patInput = ""
                                    } catch (e: Exception) {
                                        deviceFlowError = e.message ?: "Invalid token"
                                    } finally {
                                        deviceFlowBusy = false
                                    }
                                }
                            },
                            enabled = !deviceFlowBusy && patInput.isNotBlank(),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            if (deviceFlowBusy) {
                                CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary)
                                Spacer(Modifier.width(8.dp))
                            }
                            Text("Connect with Token")
                        }
                        if (deviceFlowError.isNotBlank()) {
                            Text(deviceFlowError, color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }

            // ── AI Provider ───────────────────────────────────────────────
            SectionCard(
                title = "AI Provider",
                icon = Icons.Default.AutoAwesome,
                expanded = showAiSection,
                onToggle = { showAiSection = !showAiSection }
            ) {
                // Provider selector (hidden until asked for: OpenRouter is the simple default)
                val providersVisible = showOtherProviders || aiProvider != AiProviderName.OPENROUTER
                if (!providersVisible) {
                    TextButton(onClick = { showOtherProviders = true }) {
                        Text("Use Gemini or Groq instead", style = MaterialTheme.typography.labelSmall)
                    }
                }
                if (providersVisible) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        AiProviderName.OPENROUTER to "OpenRouter",
                        AiProviderName.GEMINI to "Gemini",
                        AiProviderName.GROQ to "Groq"
                    ).forEach { (id, label) ->
                        FilterChip(
                            selected = aiProvider == id,
                            onClick = { vm.viewModelScope.launch { vm.prefs.setAiProvider(id) } },
                            label = { Text(label, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }

                Spacer(Modifier.height(4.dp))

                // Key input for selected provider
                when (aiProvider) {
                    AiProviderName.OPENROUTER -> {
                        val saveKey: (String) -> Unit = { key ->
                            vm.viewModelScope.launch {
                                vm.secure.storeOpenRouterKey(key)
                                openRouterKey = "•".repeat(minOf(key.length, 20))
                                openRouterVisible = false
                                // Reload models
                                modelLoading = true; modelError = ""
                                try { modelList = OpenRouterProvider(key).listModels() }
                                catch (e: Exception) { modelError = e.message ?: "Error" }
                                finally { modelLoading = false }
                            }
                        }
                        val orSaved = openRouterKey.startsWith("•")
                        if (!orSaved) {
                            OpenRouterSignIn(onKey = saveKey)
                            TextButton(onClick = { showManualKey = !showManualKey }) {
                                Text(if (showManualKey) "Hide key entry" else "Paste a key instead",
                                    style = MaterialTheme.typography.labelSmall)
                            }
                        }
                        if (orSaved || showManualKey) ApiKeyField(
                            label = "OpenRouter API Key",
                            value = openRouterKey,
                            visible = openRouterVisible,
                            onToggleVisibility = { openRouterVisible = !openRouterVisible },
                            onSave = saveKey,
                            helpText = "Free at openrouter.ai — many free models available",
                            getKeyUrl = "https://openrouter.ai/keys",
                            keyPattern = Regex("sk-or-[A-Za-z0-9_\\-]{16,}")
                        )
                    }
                    AiProviderName.GEMINI -> ApiKeyField(
                        label = "Google Gemini API Key",
                        value = geminiKey,
                        visible = geminiVisible,
                        onToggleVisibility = { geminiVisible = !geminiVisible },
                        onSave = { key ->
                            vm.viewModelScope.launch {
                                vm.secure.storeGeminiKey(key)
                                geminiKey = "•".repeat(minOf(key.length, 20))
                                geminiVisible = false
                                modelLoading = true; modelError = ""
                                try { modelList = GeminiProvider(key).listModels() }
                                catch (e: Exception) { modelError = e.message ?: "Error" }
                                finally { modelLoading = false }
                            }
                        },
                        helpText = "Free quota at aistudio.google.com",
                        getKeyUrl = "https://aistudio.google.com/apikey",
                        keyPattern = Regex("AIza[0-9A-Za-z_\\-]{35}")
                    )
                    AiProviderName.GROQ -> ApiKeyField(
                        label = "Groq API Key",
                        value = groqKey,
                        visible = groqVisible,
                        onToggleVisibility = { groqVisible = !groqVisible },
                        onSave = { key ->
                            vm.viewModelScope.launch {
                                vm.secure.storeGroqKey(key)
                                groqKey = "•".repeat(minOf(key.length, 20))
                                groqVisible = false
                                modelLoading = true; modelError = ""
                                try { modelList = GroqProvider(key).listModels() }
                                catch (e: Exception) { modelError = e.message ?: "Error" }
                                finally { modelLoading = false }
                            }
                        },
                        helpText = "Free at console.groq.com",
                        getKeyUrl = "https://console.groq.com/keys",
                        keyPattern = Regex("gsk_[A-Za-z0-9]{20,}")
                    )
                }

                Spacer(Modifier.height(4.dp))

                // Model selector
                Text("Model", style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)

                if (modelLoading) {
                    Row(verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 2.dp)
                        Text("Loading models…", style = MaterialTheme.typography.bodySmall)
                    }
                } else if (modelError.isNotBlank()) {
                    Text(modelError, color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall)
                } else if (modelList.isEmpty()) {
                    Text("Enter an API key above to load models",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    var expanded by remember { mutableStateOf(false) }
                    val selectedModel = modelList.find { it.id == aiModel } ?: modelList.firstOrNull()

                    ExposedDropdownMenuBox(
                        expanded = expanded,
                        onExpandedChange = { expanded = it }
                    ) {
                        OutlinedTextField(
                            value = selectedModel?.displayName ?: "Select model",
                            onValueChange = {},
                            readOnly = true,
                            modifier = Modifier.fillMaxWidth().menuAnchor(),
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded) },
                            supportingText = selectedModel?.contextLength?.let {
                                { Text("Context: ${it / 1000}K tokens") }
                            }
                        )
                        ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                            modelList.forEach { model ->
                                DropdownMenuItem(
                                    text = {
                                        Column {
                                            Text(model.displayName, style = MaterialTheme.typography.bodyMedium)
                                            Text(model.id, style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    },
                                    onClick = {
                                        vm.viewModelScope.launch { vm.prefs.setAiModel(model.id) }
                                        expanded = false
                                    }
                                )
                            }
                        }
                    }
                }

                // Reload models button
                OutlinedButton(
                    onClick = {
                        modelLoading = true; modelError = ""
                        vm.viewModelScope.launch(Dispatchers.IO) {
                            try { modelList = vm.buildAiProvider()?.listModels() ?: emptyList() }
                            catch (e: Exception) { modelError = e.message ?: "Error" }
                            finally { modelLoading = false }
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !modelLoading
                ) {
                    Icon(Icons.Default.Refresh, null, Modifier.size(14.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Refresh Model List")
                }
            }

            // ── Build Settings ────────────────────────────────────────────
            SectionCard(
                title = "Build & AI Fix",
                icon = Icons.Default.Build,
                expanded = showBuildSection,
                onToggle = { showBuildSection = !showBuildSection }
            ) {
                // Auto-fix toggle
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Auto-fix on build failure",
                            style = MaterialTheme.typography.bodyMedium)
                        Text("AI automatically attempts to fix compile errors",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(
                        checked = autoFix,
                        onCheckedChange = { vm.viewModelScope.launch { vm.prefs.setAutoFix(it) } }
                    )
                }

                // Max retries
                if (autoFix) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Max fix retries", style = MaterialTheme.typography.bodyMedium)
                        Row(verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            IconButton(
                                onClick = { if (maxRetries > 1) vm.viewModelScope.launch { vm.prefs.setMaxFixRetries(maxRetries - 1) } },
                                modifier = Modifier.size(32.dp)
                            ) { Icon(Icons.Default.Remove, null, Modifier.size(16.dp)) }
                            Text("$maxRetries", style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold)
                            IconButton(
                                onClick = { if (maxRetries < 10) vm.viewModelScope.launch { vm.prefs.setMaxFixRetries(maxRetries + 1) } },
                                modifier = Modifier.size(32.dp)
                            ) { Icon(Icons.Default.Add, null, Modifier.size(16.dp)) }
                        }
                    }
                }

                HorizontalDivider()

                // Default SDK versions
                Text("Default SDK Versions", style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        value = defaultMinSdk.toString(),
                        onValueChange = { it.toIntOrNull()?.let { v -> vm.viewModelScope.launch { vm.prefs.setDefaultMinSdk(v) } } },
                        label = { Text("Min SDK") },
                        modifier = Modifier.weight(1f),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = defaultTargetSdk.toString(),
                        onValueChange = { it.toIntOrNull()?.let { v -> vm.viewModelScope.launch { vm.prefs.setDefaultTargetSdk(v) } } },
                        label = { Text("Target SDK") },
                        modifier = Modifier.weight(1f),
                        singleLine = true
                    )
                }
            }

            // ── Appearance ────────────────────────────────────────────────
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Default.Palette, null, tint = MaterialTheme.colorScheme.primary)
                        Text("Appearance", style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold)
                    }
                    Text("Theme", style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("system" to "System", "light" to "Light", "dark" to "Dark")
                            .forEach { (id, label) ->
                                FilterChip(
                                    selected = theme == id,
                                    onClick = { vm.viewModelScope.launch { vm.prefs.setTheme(id) } },
                                    label = { Text(label, style = MaterialTheme.typography.labelSmall) }
                                )
                            }
                    }
                }
            }

            // App version footer
            Spacer(Modifier.height(8.dp))
            Text("APKForge v2.0  •  Build your apps from your phone",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.align(Alignment.CenterHorizontally))
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
fun SectionCard(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    expanded: Boolean,
    onToggle: () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(icon, null, tint = MaterialTheme.colorScheme.primary)
                Text(title, style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                IconButton(onClick = onToggle, modifier = Modifier.size(28.dp)) {
                    Icon(
                        if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        null, Modifier.size(18.dp)
                    )
                }
            }
            if (expanded) {
                content()
            }
        }
    }
}

@Composable
fun ApiKeyField(
    label: String,
    value: String,
    visible: Boolean,
    onToggleVisibility: () -> Unit,
    onSave: (String) -> Unit,
    helpText: String,
    getKeyUrl: String? = null,
    keyPattern: Regex? = null
) {
    var editValue by remember { mutableStateOf("") }
    var editing by remember { mutableStateOf(false) }
    var detected by remember { mutableStateOf(false) }
    val clipboard = LocalClipboardManager.current
    val uriHandler = LocalUriHandler.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val savedAndLocked = value.startsWith("\u2022") && !editing

    // After the user copies a key on the provider's website and returns, fill it in for them.
    DisposableEffect(lifecycleOwner, keyPattern, savedAndLocked) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME && keyPattern != null && !savedAndLocked && editValue.isBlank()) {
                val clip = clipboard.getText()?.text.orEmpty().trim()
                if (keyPattern.matches(clip)) { editValue = clip; detected = true }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    if (!editing && value.startsWith("\u2022")) {
        // Show saved indicator + change button
        Row(verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Default.CheckCircle, null, tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(16.dp))
            Text("API key saved", style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.weight(1f))
            TextButton(onClick = { editValue = ""; editing = true }) { Text("Change") }
        }
    } else {
        // Always editable: the old version ignored input until a key had already been saved.
        OutlinedTextField(
            value = editValue,
            onValueChange = { editValue = it.filterNot { c -> c.isWhitespace() } },
            label = { Text(label) },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrect = false),
            visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
            trailingIcon = {
                IconButton(onClick = onToggleVisibility) {
                    Icon(if (visible) Icons.Default.VisibilityOff else Icons.Default.Visibility, null)
                }
            },
            supportingText = { Text(helpText) }
        )
        if (detected && editValue.isNotBlank()) {
            Text("Key found on your clipboard \u2014 tap Save Key.", style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary)
        }
        if (getKeyUrl != null) {
            OutlinedButton(onClick = { try { uriHandler.openUri(getKeyUrl) } catch (_: Exception) {} }) {
                Text("Get a free key")
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = {
                val pasted = clipboard.getText()?.text.orEmpty().filterNot { it.isWhitespace() }
                if (pasted.isNotEmpty()) editValue = pasted
            }) { Text("Paste") }
            Button(
                onClick = { onSave(editValue); editValue = ""; editing = false; detected = false },
                enabled = editValue.isNotBlank()
            ) { Text("Save Key") }
            if (editing) {
                TextButton(onClick = { editing = false; editValue = "" }) { Text("Cancel") }
            }
        }
    }
}
