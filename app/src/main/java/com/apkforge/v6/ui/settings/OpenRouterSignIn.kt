package com.apkforge.v6.ui.settings

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.apkforge.v6.domain.ai.OpenRouterAuth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * One-tap "Sign in with OpenRouter". The user signs in on OpenRouter (Google or GitHub there),
 * taps Authorize, copies the code, and returns; the app picks the copied code up automatically.
 */
@Composable
fun OpenRouterSignIn(onKey: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    val uriHandler = LocalUriHandler.current
    val clipboard = LocalClipboardManager.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var verifier by rememberSaveable { mutableStateOf("") }
    var startClip by rememberSaveable { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    val waiting = verifier.isNotBlank()

    fun finish(rawCode: String) {
        val code = rawCode.trim()
        if (code.isEmpty() || busy || verifier.isBlank()) return
        busy = true; error = ""
        scope.launch {
            try {
                val key = withContext(Dispatchers.IO) { OpenRouterAuth.exchange(code, verifier) }
                verifier = ""
                onKey(key)
            } catch (e: CancellationException) {
                throw e
            } catch (e: java.io.IOException) {
                error = "Can't reach OpenRouter. Check your connection, then tap Paste code."
            } catch (e: Exception) {
                error = e.message ?: "Sign-in failed"
            } finally {
                busy = false
            }
        }
    }

    // On returning from the browser, use a freshly copied code automatically.
    DisposableEffect(lifecycleOwner, waiting) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME && waiting) {
                val clip = clipboard.getText()?.text.orEmpty().trim()
                if (clip.isNotEmpty() && clip != startClip && clip.length in 8..300 && clip.none { it.isWhitespace() }) {
                    finish(clip)
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (!waiting) {
            Button(
                onClick = {
                    val v = OpenRouterAuth.newVerifier()
                    startClip = clipboard.getText()?.text.orEmpty().trim()
                    verifier = v
                    error = ""
                    try {
                        uriHandler.openUri(OpenRouterAuth.authUrl(OpenRouterAuth.challenge(v)))
                    } catch (_: Exception) {
                        error = "Couldn't open the browser."
                        verifier = ""
                    }
                },
                modifier = Modifier.fillMaxWidth()
            ) { Text("Sign in with OpenRouter") }
            Text(
                "Opens OpenRouter in your browser. Sign in with Google or GitHub there, tap Authorize, copy the code it shows, and come back. Free models included, and OpenAI (ChatGPT) models are available there too.",
                style = MaterialTheme.typography.bodySmall
            )
        } else {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("1. Sign in on OpenRouter and tap Authorize.", style = MaterialTheme.typography.bodySmall)
                    Text("2. Copy the code it shows, then come back here. APKForge picks it up automatically.",
                        style = MaterialTheme.typography.bodySmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedButton(
                            onClick = { finish(clipboard.getText()?.text.orEmpty()) },
                            enabled = !busy
                        ) { Text("Paste code") }
                        TextButton(onClick = { verifier = ""; error = "" }) { Text("Cancel") }
                    }
                    if (busy) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 2.dp)
                            Text("Getting your key…", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
        }
        if (error.isNotBlank()) {
            Text(error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        }
    }
}
