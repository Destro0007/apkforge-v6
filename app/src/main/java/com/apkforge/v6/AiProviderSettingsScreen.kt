
package com.apkforge.v6

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalContext
import android.content.Intent
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun AiProviderSettingsScreen(
    settingsStore: AiSettingsStore
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var apiKey by remember { mutableStateOf("") }
    var configured by remember {
        mutableStateOf(settingsStore.hasOpenRouterApiKey())
    }
    var message by remember {
        mutableStateOf(
            if (configured) "OpenRouter key is saved securely."
            else "Add your OpenRouter API key to enable AI generation."
        )
    }

    val incoming = AuthInbox.code
    LaunchedEffect(incoming) {
        val code = incoming ?: return@LaunchedEffect
        message = "Finishing the connection…"
        try {
            val key = withContext(Dispatchers.IO) { OpenRouterConnect.exchange(context, code) }
            settingsStore.saveOpenRouterApiKey(key)
            configured = true
            message = "Connected to OpenRouter. Your key is saved securely on this phone."
        } catch (error: Exception) {
            message = error.message ?: "Could not connect."
        } finally {
            AuthInbox.code = null
        }
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                "AI Provider Manager",
                style = MaterialTheme.typography.titleLarge
            )

            Text(
                "Primary gateway: OpenRouter",
                style = MaterialTheme.typography.bodyMedium
            )

            Text(
                if (configured) "API key: Configured"
                else "API key: Not configured",
                color = if (configured) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.error
                }
            )

            Button(
                onClick = {
                    message = "Opening openrouter.ai… sign in and tap Authorize, then you come back here."
                    context.startActivity(
                        Intent(Intent.ACTION_VIEW, Uri.parse(OpenRouterConnect.startUrl(context)))
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    )
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(if (configured) "Reconnect with OpenRouter (opens a web page)" else "Connect with OpenRouter (opens a web page)")
            }

            Text(
                "One tap: a web page opens, you sign in to your OpenRouter account and approve. " +
                    "You then get Claude, ChatGPT and Gemini models plus free models, billed to your own " +
                    "OpenRouter credits. APKForge never sees your password.",
                style = MaterialTheme.typography.bodySmall
            )

            Text(
                "Why not a direct Claude or ChatGPT login? Claude and ChatGPT subscriptions cannot be shared with " +
                    "other apps (ChatGPT only for approved apps), and Gemini sign-in is billed through a Google Cloud " +
                    "project. OpenRouter is the one that works for everyone.",
                style = MaterialTheme.typography.bodySmall
            )

            OutlinedTextField(
                value = apiKey,
                onValueChange = { apiKey = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Or paste an OpenRouter API key") },
                placeholder = { Text("Paste your key here") },
                visualTransformation = PasswordVisualTransformation(),
                singleLine = true
            )

            Button(
                onClick = {
                    try {
                        settingsStore.saveOpenRouterApiKey(apiKey)
                        apiKey = ""
                        configured = true
                        message = "OpenRouter API key saved securely."
                    } catch (error: Exception) {
                        message = error.message
                            ?: "Could not save API key."
                    }
                },
                enabled = apiKey.isNotBlank(),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Save API key")
            }

            OutlinedButton(
                onClick = {
                    settingsStore.clearOpenRouterApiKey()
                    apiKey = ""
                    configured = false
                    message = "OpenRouter API key removed."
                },
                enabled = configured,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Remove saved key")
            }

            Text(
                message,
                style = MaterialTheme.typography.bodySmall
            )

            Text(
                "Only configure models you are allowed to use. " +
                    "Automatic fallback will use free models unless " +
                    "you later enable paid models.",
                style = MaterialTheme.typography.bodySmall
            )
        }
    }
}
