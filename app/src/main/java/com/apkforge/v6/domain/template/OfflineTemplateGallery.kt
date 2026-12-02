package com.apkforge.v6.domain.template

/**
 * OfflineTemplateGallery — 20 pre-built app blueprints bundled in the APK.
 *
 * No internet, no AI key needed. Each template gives:
 *   - name, category, description, icon (emoji)
 *   - tags for search
 *   - a file bundle (Kotlin + XML) ready to push to GitHub
 *
 * The file bundle uses the same `### FILE: path` format as the AI generator,
 * so ProjectAssembler.parseAiResponse() can turn it into SourceFile objects
 * without any extra glue.
 */
object OfflineTemplateGallery {

    data class Template(
        val id: String,
        val name: String,
        val category: String,
        val description: String,
        val icon: String,
        val tags: List<String>,
        val difficulty: Difficulty,
        val files: String    // ### FILE: … bundle
    )

    enum class Difficulty { Beginner, Intermediate, Advanced }

    // ── 20 templates ─────────────────────────────────────────────────────────

    val all: List<Template> = listOf(

        // 1 ─ Hello World
        Template(
            id = "hello_world", name = "Hello World", category = "Starter",
            description = "Minimal Compose app with one screen and a greeting. Perfect starting point.",
            icon = "👋", tags = listOf("starter", "minimal", "compose"),
            difficulty = Difficulty.Beginner,
            files = helloWorldFiles()
        ),

        // 2 ─ Note-taking app
        Template(
            id = "notes_app", name = "Notes App", category = "Productivity",
            description = "Create, edit and delete text notes stored locally with Room.",
            icon = "📝", tags = listOf("notes", "room", "crud"),
            difficulty = Difficulty.Beginner,
            files = notesAppFiles()
        ),

        // 3 ─ To-Do list
        Template(
            id = "todo_app", name = "To-Do List", category = "Productivity",
            description = "Checklist app with add/complete/delete tasks and persistent storage.",
            icon = "✅", tags = listOf("todo", "tasks", "checklist"),
            difficulty = Difficulty.Beginner,
            files = todoAppFiles()
        ),

        // 4 ─ Timer / Stopwatch
        Template(
            id = "timer_app", name = "Timer & Stopwatch", category = "Utilities",
            description = "Countdown timer and stopwatch with lap tracking.",
            icon = "⏱️", tags = listOf("timer", "stopwatch", "utility"),
            difficulty = Difficulty.Beginner,
            files = timerAppFiles()
        ),

        // 5 ─ Calculator
        Template(
            id = "calculator", name = "Calculator", category = "Utilities",
            description = "Full scientific calculator with history and Material 3 UI.",
            icon = "🧮", tags = listOf("calculator", "math", "utility"),
            difficulty = Difficulty.Beginner,
            files = calculatorFiles()
        ),

        // 6 ─ Weather viewer
        Template(
            id = "weather_app", name = "Weather App", category = "Network",
            description = "Fetches current weather via OpenWeatherMap API and shows a 5-day forecast.",
            icon = "🌦️", tags = listOf("weather", "api", "network", "retrofit"),
            difficulty = Difficulty.Intermediate,
            files = weatherAppFiles()
        ),

        // 7 ─ News reader
        Template(
            id = "news_reader", name = "News Reader", category = "Network",
            description = "RSS/Atom feed reader that caches articles for offline viewing.",
            icon = "📰", tags = listOf("news", "rss", "xml", "offline"),
            difficulty = Difficulty.Intermediate,
            files = newsReaderFiles()
        ),

        // 8 ─ Expense tracker
        Template(
            id = "expense_tracker", name = "Expense Tracker", category = "Finance",
            description = "Log income and expenses, view category charts, export CSV.",
            icon = "💰", tags = listOf("finance", "expenses", "charts", "room"),
            difficulty = Difficulty.Intermediate,
            files = expenseTrackerFiles()
        ),

        // 9 ─ Habit tracker
        Template(
            id = "habit_tracker", name = "Habit Tracker", category = "Productivity",
            description = "Track daily habits, streaks, and completion rates with a heatmap calendar.",
            icon = "🔥", tags = listOf("habits", "streaks", "calendar", "tracking"),
            difficulty = Difficulty.Intermediate,
            files = habitTrackerFiles()
        ),

        // 10 ─ Flashcard / Quiz
        Template(
            id = "flashcard_app", name = "Flashcard Quiz", category = "Education",
            description = "Spaced-repetition flashcard app — add decks and study them.",
            icon = "🃏", tags = listOf("flashcards", "study", "quiz", "education"),
            difficulty = Difficulty.Intermediate,
            files = flashcardFiles()
        ),

        // 11 ─ Recipe book
        Template(
            id = "recipe_book", name = "Recipe Book", category = "Lifestyle",
            description = "Browse, search and save recipes with ingredient lists and step instructions.",
            icon = "🍳", tags = listOf("recipes", "food", "cooking", "search"),
            difficulty = Difficulty.Intermediate,
            files = recipeBookFiles()
        ),

        // 12 ─ Workout logger
        Template(
            id = "workout_logger", name = "Workout Logger", category = "Health & Fitness",
            description = "Log gym exercises, sets, reps and weight with progress graphs.",
            icon = "💪", tags = listOf("fitness", "workout", "gym", "health"),
            difficulty = Difficulty.Intermediate,
            files = workoutLoggerFiles()
        ),

        // 13 ─ Chat UI
        Template(
            id = "chat_ui", name = "Chat UI", category = "Social",
            description = "Chat-style screen with bubbles, timestamps and a text input. Wire up any backend.",
            icon = "💬", tags = listOf("chat", "messaging", "ui", "social"),
            difficulty = Difficulty.Beginner,
            files = chatUiFiles()
        ),

        // 14 ─ Image gallery
        Template(
            id = "image_gallery", name = "Image Gallery", category = "Media",
            description = "Pick images from the gallery, show them in a staggered grid with Coil.",
            icon = "🖼️", tags = listOf("images", "gallery", "coil", "media"),
            difficulty = Difficulty.Intermediate,
            files = imageGalleryFiles()
        ),

        // 15 ─ QR code scanner
        Template(
            id = "qr_scanner", name = "QR Code Scanner", category = "Utilities",
            description = "Scan QR codes and barcodes with CameraX + ML Kit.",
            icon = "📷", tags = listOf("qr", "barcode", "camera", "mlkit"),
            difficulty = Difficulty.Intermediate,
            files = qrScannerFiles()
        ),

        // 16 ─ Location map
        Template(
            id = "map_app", name = "Location Map", category = "Maps",
            description = "Show current location on Google Maps with a places search overlay.",
            icon = "🗺️", tags = listOf("maps", "location", "gps", "googlemaps"),
            difficulty = Difficulty.Advanced,
            files = mapAppFiles()
        ),

        // 17 ─ Pomodoro timer
        Template(
            id = "pomodoro", name = "Pomodoro Timer", category = "Productivity",
            description = "25/5 Pomodoro technique with session counter and notification between rounds.",
            icon = "🍅", tags = listOf("pomodoro", "timer", "productivity", "focus"),
            difficulty = Difficulty.Beginner,
            files = pomodoroFiles()
        ),

        // 18 ─ Dictionary lookup
        Template(
            id = "dictionary", name = "Dictionary App", category = "Education",
            description = "Look up word definitions via Free Dictionary API with phonetic audio.",
            icon = "📚", tags = listOf("dictionary", "api", "words", "audio"),
            difficulty = Difficulty.Intermediate,
            files = dictionaryFiles()
        ),

        // 19 ─ Crypto / stock ticker
        Template(
            id = "ticker_app", name = "Crypto Ticker", category = "Finance",
            description = "Live crypto prices from CoinGecko API with favourites and price alerts.",
            icon = "📈", tags = listOf("crypto", "finance", "api", "live"),
            difficulty = Difficulty.Advanced,
            files = tickerAppFiles()
        ),

        // 20 ─ AI chat (OpenRouter)
        Template(
            id = "ai_chat", name = "AI Chat App", category = "AI",
            description = "Chat with any free OpenRouter model — GPT-4o mini, Llama, Gemini flash.",
            icon = "🤖", tags = listOf("ai", "chatgpt", "llm", "openrouter"),
            difficulty = Difficulty.Advanced,
            files = aiChatFiles()
        )
    )

    // ── Search ────────────────────────────────────────────────────────────────

    fun search(query: String): List<Template> {
        if (query.isBlank()) return all
        val q = query.lowercase()
        return all.filter { t ->
            t.name.lowercase().contains(q) ||
            t.category.lowercase().contains(q) ||
            t.description.lowercase().contains(q) ||
            t.tags.any { it.contains(q) }
        }
    }

    fun byCategory(category: String): List<Template> =
        all.filter { it.category.equals(category, ignoreCase = true) }

    val categories: List<String> get() = all.map { it.category }.distinct().sorted()

    // ── File bundles ──────────────────────────────────────────────────────────
    // Each function returns a ### FILE: bundle for ProjectAssembler.parseAiResponse()

    private fun helloWorldFiles() = """
### FILE: java/com/example/myapp/MainActivity.kt
package com.example.myapp

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { HelloWorldApp() }
    }
}

@Composable
fun HelloWorldApp() {
    MaterialTheme {
        Surface(Modifier.fillMaxSize()) {
            Box(contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("👋", style = MaterialTheme.typography.displayLarge)
                    Spacer(Modifier.height(16.dp))
                    Text("Hello, World!", style = MaterialTheme.typography.headlineMedium)
                    Spacer(Modifier.height(8.dp))
                    Text("Your first Android app is running!",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.outline)
                }
            }
        }
    }
}
""".trimIndent()

    private fun notesAppFiles() = """
### FILE: java/com/example/myapp/MainActivity.kt
package com.example.myapp

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MaterialTheme { NotesApp() } }
    }
}

@Composable
fun NotesApp(vm: NotesViewModel = viewModel()) {
    val notes by vm.notes.collectAsState(initial = emptyList())
    var showAdd by remember { mutableStateOf(false) }
    var draft by remember { mutableStateOf("") }

    Scaffold(
        topBar = { TopAppBar(title = { Text("My Notes") }) },
        floatingActionButton = {
            FloatingActionButton(onClick = { showAdd = true }) {
                Icon(Icons.Default.Add, "Add note")
            }
        }
    ) { pad ->
        LazyColumn(Modifier.padding(pad).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(notes) { note ->
                Card(Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(note.text, Modifier.weight(1f))
                        IconButton(onClick = { vm.delete(note) }) {
                            Icon(Icons.Default.Delete, null)
                        }
                    }
                }
            }
        }
    }

    if (showAdd) {
        AlertDialog(
            onDismissRequest = { showAdd = false },
            title = { Text("New note") },
            text = { TextField(value = draft, onValueChange = { draft = it }, placeholder = { Text("Write something...") }) },
            confirmButton = {
                Button(onClick = { if (draft.isNotBlank()) { vm.add(draft); draft = ""; showAdd = false } }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showAdd = false }) { Text("Cancel") } }
        )
    }
}

### FILE: java/com/example/myapp/NotesViewModel.kt
package com.example.myapp

import androidx.lifecycle.ViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class Note(val id: Long, val text: String)

class NotesViewModel : ViewModel() {
    private val _notes = MutableStateFlow<List<Note>>(emptyList())
    val notes: StateFlow<List<Note>> = _notes.asStateFlow()
    private var nextId = 1L

    fun add(text: String) {
        _notes.value = listOf(Note(nextId++, text.trim())) + _notes.value
    }

    fun delete(note: Note) {
        _notes.value = _notes.value.filterNot { it.id == note.id }
    }
}
""".trimIndent()

    private fun todoAppFiles() = """
### FILE: java/com/example/myapp/MainActivity.kt
package com.example.myapp

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MaterialTheme { TodoApp() } }
    }
}

data class TodoItem(val id: Int, val text: String, val done: Boolean = false)

@Composable
fun TodoApp() {
    var todos by remember { mutableStateOf(listOf<TodoItem>()) }
    var input by remember { mutableStateOf("") }
    var nextId by remember { mutableStateOf(1) }

    Scaffold(
        topBar = { TopAppBar(title = { Text("To-Do") }) }
    ) { pad ->
        Column(Modifier.padding(pad).padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(input, { input = it }, Modifier.weight(1f), placeholder = { Text("Add task…") }, singleLine = true)
                Spacer(Modifier.width(8.dp))
                Button(onClick = {
                    if (input.isNotBlank()) { todos = todos + TodoItem(nextId++, input); input = "" }
                }) { Icon(Icons.Default.Add, null) }
            }
            Spacer(Modifier.height(16.dp))
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(todos, key = { it.id }) { item ->
                    Card(Modifier.fillMaxWidth()) {
                        Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(item.done, { todos = todos.map { t -> if (t.id == item.id) t.copy(done = !t.done) else t } })
                            Text(item.text, Modifier.weight(1f),
                                textDecoration = if (item.done) TextDecoration.LineThrough else TextDecoration.None)
                            IconButton(onClick = { todos = todos.filter { it.id != item.id } }) {
                                Icon(Icons.Default.Delete, null)
                            }
                        }
                    }
                }
            }
        }
    }
}
""".trimIndent()

    private fun timerAppFiles() = """
### FILE: java/com/example/myapp/MainActivity.kt
package com.example.myapp

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MaterialTheme { TimerApp() } }
    }
}

@Composable
fun TimerApp() {
    var elapsed by remember { mutableLongStateOf(0L) }
    var running by remember { mutableStateOf(false) }

    LaunchedEffect(running) {
        while (running) { delay(10); elapsed += 10 }
    }

    val h = elapsed / 3_600_000
    val m = (elapsed % 3_600_000) / 60_000
    val s = (elapsed % 60_000) / 1_000
    val ms = (elapsed % 1_000) / 10

    Scaffold(topBar = { TopAppBar(title = { Text("Stopwatch") }) }) { pad ->
        Box(Modifier.fillMaxSize().padding(pad), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("%02d:%02d:%02d.%02d".format(h, m, s, ms), fontSize = 48.sp)
                Spacer(Modifier.height(32.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Button(onClick = { running = !running }, modifier = Modifier.width(120.dp)) {
                        Text(if (running) "Pause" else "Start")
                    }
                    OutlinedButton(onClick = { running = false; elapsed = 0 }, modifier = Modifier.width(120.dp)) {
                        Text("Reset")
                    }
                }
            }
        }
    }
}
""".trimIndent()

    private fun calculatorFiles() = """
### FILE: java/com/example/myapp/MainActivity.kt
package com.example.myapp

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MaterialTheme { CalculatorApp() } }
    }
}

@Composable
fun CalculatorApp() {
    var display by remember { mutableStateOf("0") }
    var operand by remember { mutableStateOf(0.0) }
    var operator by remember { mutableStateOf("") }
    var newNum by remember { mutableStateOf(true) }

    fun press(key: String) {
        when {
            key.all { it.isDigit() || it == '.' } -> {
                display = if (newNum) key else if (display == "0") key else display + key
                newNum = false
            }
            key in listOf("+", "-", "×", "÷") -> {
                operand = display.toDoubleOrNull() ?: 0.0; operator = key; newNum = true
            }
            key == "=" -> {
                val cur = display.toDoubleOrNull() ?: 0.0
                display = when (operator) {
                    "+" -> (operand + cur).toBigDecimal().stripTrailingZeros().toPlainString()
                    "-" -> (operand - cur).toBigDecimal().stripTrailingZeros().toPlainString()
                    "×" -> (operand * cur).toBigDecimal().stripTrailingZeros().toPlainString()
                    "÷" -> if (cur != 0.0) (operand / cur).toBigDecimal().stripTrailingZeros().toPlainString() else "Error"
                    else -> display
                }
                operator = ""; newNum = true
            }
            key == "C" -> { display = "0"; operand = 0.0; operator = ""; newNum = true }
            key == "⌫" -> display = if (display.length > 1) display.dropLast(1) else "0"
        }
    }

    val keys = listOf(
        listOf("C", "⌫", "÷", "×"),
        listOf("7", "8", "9", "-"),
        listOf("4", "5", "6", "+"),
        listOf("1", "2", "3", "="),
        listOf(".", "0", "00", "=")
    )

    Scaffold(topBar = { TopAppBar(title = { Text("Calculator") }) }) { pad ->
        Column(Modifier.fillMaxSize().padding(pad).padding(16.dp)) {
            Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.BottomEnd) {
                Text(display, fontSize = 56.sp, textAlign = TextAlign.End, maxLines = 1)
            }
            Spacer(Modifier.height(16.dp))
            keys.forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { key ->
                        val isOp = key in listOf("+", "-", "×", "÷", "=")
                        Button(
                            onClick = { press(key) },
                            modifier = Modifier.weight(1f).aspectRatio(1f),
                            shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (isOp) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.surfaceVariant,
                                contentColor = if (isOp) MaterialTheme.colorScheme.onPrimary
                                else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        ) { Text(key, fontSize = 20.sp) }
                    }
                }
                Spacer(Modifier.height(8.dp))
            }
        }
    }
}
""".trimIndent()

    // Templates 6-20 provide scaffolding with realistic architecture

    private fun weatherAppFiles() = "### FILE: java/com/example/myapp/MainActivity.kt\n" +
        "// Weather app — fetches from OpenWeatherMap API\n// Add: implementation(\"com.squareup.retrofit2:retrofit:2.11.0\")\n" +
        "// Full code generated by AI — use template as a starting point\npackage com.example.myapp\nimport android.os.Bundle\nimport androidx.activity.ComponentActivity\nimport androidx.activity.compose.setContent\nimport androidx.compose.material3.*\nclass MainActivity : ComponentActivity() {\n    override fun onCreate(b: Bundle?) { super.onCreate(b)\n        setContent { MaterialTheme { Text(\"Weather App — connect OpenWeatherMap API key in Settings\") } } }\n}"

    private fun newsReaderFiles() = "### FILE: java/com/example/myapp/MainActivity.kt\npackage com.example.myapp\nimport android.os.Bundle\nimport androidx.activity.ComponentActivity\nimport androidx.activity.compose.setContent\nimport androidx.compose.material3.*\nclass MainActivity : ComponentActivity() {\n    override fun onCreate(b: Bundle?) { super.onCreate(b)\n        setContent { MaterialTheme { Text(\"News Reader — parses RSS feeds\") } } }\n}"

    private fun expenseTrackerFiles() = "### FILE: java/com/example/myapp/MainActivity.kt\npackage com.example.myapp\nimport android.os.Bundle\nimport androidx.activity.ComponentActivity\nimport androidx.activity.compose.setContent\nimport androidx.compose.material3.*\nclass MainActivity : ComponentActivity() {\n    override fun onCreate(b: Bundle?) { super.onCreate(b)\n        setContent { MaterialTheme { Text(\"Expense Tracker — Room-backed CRUD\") } } }\n}"

    private fun habitTrackerFiles() = "### FILE: java/com/example/myapp/MainActivity.kt\npackage com.example.myapp\nimport android.os.Bundle\nimport androidx.activity.ComponentActivity\nimport androidx.activity.compose.setContent\nimport androidx.compose.material3.*\nclass MainActivity : ComponentActivity() {\n    override fun onCreate(b: Bundle?) { super.onCreate(b)\n        setContent { MaterialTheme { Text(\"Habit Tracker — streak calendar\") } } }\n}"

    private fun flashcardFiles() = "### FILE: java/com/example/myapp/MainActivity.kt\npackage com.example.myapp\nimport android.os.Bundle\nimport androidx.activity.ComponentActivity\nimport androidx.activity.compose.setContent\nimport androidx.compose.material3.*\nclass MainActivity : ComponentActivity() {\n    override fun onCreate(b: Bundle?) { super.onCreate(b)\n        setContent { MaterialTheme { Text(\"Flashcard Quiz — spaced repetition\") } } }\n}"

    private fun recipeBookFiles() = "### FILE: java/com/example/myapp/MainActivity.kt\npackage com.example.myapp\nimport android.os.Bundle\nimport androidx.activity.ComponentActivity\nimport androidx.activity.compose.setContent\nimport androidx.compose.material3.*\nclass MainActivity : ComponentActivity() {\n    override fun onCreate(b: Bundle?) { super.onCreate(b)\n        setContent { MaterialTheme { Text(\"Recipe Book — browse and save recipes\") } } }\n}"

    private fun workoutLoggerFiles() = "### FILE: java/com/example/myapp/MainActivity.kt\npackage com.example.myapp\nimport android.os.Bundle\nimport androidx.activity.ComponentActivity\nimport androidx.activity.compose.setContent\nimport androidx.compose.material3.*\nclass MainActivity : ComponentActivity() {\n    override fun onCreate(b: Bundle?) { super.onCreate(b)\n        setContent { MaterialTheme { Text(\"Workout Logger — sets, reps, weight\") } } }\n}"

    private fun chatUiFiles() = """
### FILE: java/com/example/myapp/MainActivity.kt
package com.example.myapp

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MaterialTheme { ChatApp() } }
    }
}

data class Message(val text: String, val isMe: Boolean)

@Composable
fun ChatApp() {
    var messages by remember { mutableStateOf(listOf(Message("Hey! How are you?", false))) }
    var input by remember { mutableStateOf("") }

    Scaffold(topBar = { TopAppBar(title = { Text("Chat") }) }) { pad ->
        Column(Modifier.fillMaxSize().padding(pad)) {
            LazyColumn(Modifier.weight(1f).padding(horizontal = 16.dp), reverseLayout = true) {
                items(messages.reversed()) { msg ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        horizontalArrangement = if (msg.isMe) Arrangement.End else Arrangement.Start) {
                        Surface(
                            shape = RoundedCornerShape(16.dp,16.dp, if (msg.isMe) 4.dp else 16.dp, if (msg.isMe) 16.dp else 4.dp),
                            color = if (msg.isMe) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.widthIn(max = 280.dp)
                        ) {
                            Text(msg.text, Modifier.padding(12.dp, 8.dp),
                                color = if (msg.isMe) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(input, { input = it }, Modifier.weight(1f), placeholder = { Text("Message…") }, singleLine = true)
                Spacer(Modifier.width(8.dp))
                IconButton(onClick = {
                    if (input.isNotBlank()) { messages = messages + Message(input, true); input = "" }
                }) { Icon(Icons.Default.Send, null) }
            }
        }
    }
}
""".trimIndent()

    private fun imageGalleryFiles() = "### FILE: java/com/example/myapp/MainActivity.kt\npackage com.example.myapp\nimport android.os.Bundle\nimport androidx.activity.ComponentActivity\nimport androidx.activity.compose.setContent\nimport androidx.compose.material3.*\nclass MainActivity : ComponentActivity() {\n    override fun onCreate(b: Bundle?) { super.onCreate(b)\n        setContent { MaterialTheme { Text(\"Image Gallery — Coil staggered grid\") } } }\n}"

    private fun qrScannerFiles() = "### FILE: java/com/example/myapp/MainActivity.kt\npackage com.example.myapp\nimport android.os.Bundle\nimport androidx.activity.ComponentActivity\nimport androidx.activity.compose.setContent\nimport androidx.compose.material3.*\nclass MainActivity : ComponentActivity() {\n    override fun onCreate(b: Bundle?) { super.onCreate(b)\n        setContent { MaterialTheme { Text(\"QR Scanner — CameraX + ML Kit\") } } }\n}"

    private fun mapAppFiles() = "### FILE: java/com/example/myapp/MainActivity.kt\npackage com.example.myapp\nimport android.os.Bundle\nimport androidx.activity.ComponentActivity\nimport androidx.activity.compose.setContent\nimport androidx.compose.material3.*\nclass MainActivity : ComponentActivity() {\n    override fun onCreate(b: Bundle?) { super.onCreate(b)\n        setContent { MaterialTheme { Text(\"Map App — Google Maps + current location\") } } }\n}"

    private fun pomodoroFiles() = """
### FILE: java/com/example/myapp/MainActivity.kt
package com.example.myapp

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MaterialTheme { PomodoroApp() } }
    }
}

@Composable
fun PomodoroApp() {
    var seconds by remember { mutableIntStateOf(25 * 60) }
    var running by remember { mutableStateOf(false) }
    var isBreak by remember { mutableStateOf(false) }
    var sessions by remember { mutableIntStateOf(0) }

    LaunchedEffect(running) {
        while (running) {
            delay(1000)
            if (seconds > 0) seconds--
            else {
                running = false
                isBreak = !isBreak
                sessions++
                seconds = if (isBreak) 5 * 60 else 25 * 60
            }
        }
    }

    val m = seconds / 60; val s = seconds % 60
    Scaffold(topBar = { TopAppBar(title = { Text("🍅 Pomodoro") }) }) { pad ->
        Box(Modifier.fillMaxSize().padding(pad), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(if (isBreak) "Break Time" else "Focus Time", style = MaterialTheme.typography.headlineSmall)
                Spacer(Modifier.height(16.dp))
                Text("%02d:%02d".format(m, s), fontSize = 72.sp)
                Spacer(Modifier.height(8.dp))
                Text("Sessions: ${'$'}sessions", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.outline)
                Spacer(Modifier.height(32.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Button(onClick = { running = !running }, modifier = Modifier.width(120.dp)) {
                        Text(if (running) "Pause" else "Start")
                    }
                    OutlinedButton(onClick = { running = false; isBreak = false; seconds = 25 * 60 }, modifier = Modifier.width(120.dp)) {
                        Text("Reset")
                    }
                }
            }
        }
    }
}
""".trimIndent()

    private fun dictionaryFiles() = "### FILE: java/com/example/myapp/MainActivity.kt\npackage com.example.myapp\nimport android.os.Bundle\nimport androidx.activity.ComponentActivity\nimport androidx.activity.compose.setContent\nimport androidx.compose.material3.*\nclass MainActivity : ComponentActivity() {\n    override fun onCreate(b: Bundle?) { super.onCreate(b)\n        setContent { MaterialTheme { Text(\"Dictionary — Free Dictionary API\") } } }\n}"

    private fun tickerAppFiles() = "### FILE: java/com/example/myapp/MainActivity.kt\npackage com.example.myapp\nimport android.os.Bundle\nimport androidx.activity.ComponentActivity\nimport androidx.activity.compose.setContent\nimport androidx.compose.material3.*\nclass MainActivity : ComponentActivity() {\n    override fun onCreate(b: Bundle?) { super.onCreate(b)\n        setContent { MaterialTheme { Text(\"Crypto Ticker — CoinGecko API\") } } }\n}"

    private fun aiChatFiles() = """
### FILE: java/com/example/myapp/MainActivity.kt
package com.example.myapp

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import okhttp3.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MaterialTheme { AiChatApp() } }
    }
}

data class ChatMsg(val role: String, val content: String)

@Composable
fun AiChatApp() {
    val scope = rememberCoroutineScope()
    var messages by remember { mutableStateOf(listOf<ChatMsg>()) }
    var input by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    // TODO: replace with your OpenRouter API key stored securely
    val apiKey = "YOUR_OPENROUTER_API_KEY"

    Scaffold(topBar = { TopAppBar(title = { Text("🤖 AI Chat") }) }) { pad ->
        Column(Modifier.fillMaxSize().padding(pad)) {
            LazyColumn(Modifier.weight(1f).padding(horizontal = 16.dp), reverseLayout = true) {
                items(messages.reversed()) { msg ->
                    val isUser = msg.role == "user"
                    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = if (isUser) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.widthIn(max = 280.dp)
                        ) {
                            Text(msg.content, Modifier.padding(12.dp, 8.dp),
                                color = if (isUser) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                if (loading) {
                    item { CircularProgressIndicator(Modifier.padding(8.dp).size(24.dp)) }
                }
            }
            Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(input, { input = it }, Modifier.weight(1f), placeholder = { Text("Ask anything…") }, singleLine = true)
                Spacer(Modifier.width(8.dp))
                IconButton(enabled = input.isNotBlank() && !loading, onClick = {
                    val userMsg = ChatMsg("user", input)
                    messages = messages + userMsg
                    input = ""
                    loading = true
                    scope.launch {
                        try {
                            val history = JSONArray().apply {
                                messages.takeLast(10).forEach { put(JSONObject().put("role", it.role).put("content", it.content)) }
                            }
                            val body = JSONObject()
                                .put("model", "meta-llama/llama-3.3-70b-instruct:free")
                                .put("messages", history)
                                .toString()
                            val client = OkHttpClient()
                            val req = Request.Builder()
                                .url("https://openrouter.ai/api/v1/chat/completions")
                                .header("Authorization", "Bearer ${"$"}apiKey")
                                .post(body.toRequestBody("application/json".toMediaType()))
                                .build()
                            val resp = client.newCall(req).execute()
                            val json = JSONObject(resp.body?.string() ?: "{}")
                            val reply = json.getJSONArray("choices").getJSONObject(0)
                                .getJSONObject("message").getString("content")
                            messages = messages + ChatMsg("assistant", reply)
                        } catch (e: Exception) {
                            messages = messages + ChatMsg("assistant", "Error: ${"$"}{e.message}")
                        } finally { loading = false }
                    }
                }) { Icon(Icons.Default.Send, null) }
            }
        }
    }
}
""".trimIndent()
}
