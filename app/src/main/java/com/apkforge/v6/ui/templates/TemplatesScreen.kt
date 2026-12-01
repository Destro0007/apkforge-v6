package com.apkforge.v6.ui.templates

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavController
import com.apkforge.v6.data.model.Project
import com.apkforge.v6.data.model.SourceFile
import com.apkforge.v6.ui.AppViewModel
import kotlinx.coroutines.launch

data class AppTemplate(
    val name: String,
    val description: String,
    val icon: ImageVector,
    val defaultPackage: String,
    val starterCode: String,
    val category: String
)

val TEMPLATES: List<AppTemplate> get() = listOf(
    AppTemplate("Basic Android App", "Simple Hello World with MainActivity",
        Icons.Default.Android, "com.example.basic", BASIC_TEMPLATE, "Starter"),
    AppTemplate("To-Do List", "Task manager with add/complete/delete",
        Icons.Default.ChecklistRtl, "com.example.todo", TODO_TEMPLATE, "Productivity"),
    AppTemplate("Notes App", "Create and manage text notes",
        Icons.Default.Notes, "com.example.notes", NOTES_TEMPLATE, "Productivity"),
    AppTemplate("Calculator", "Basic arithmetic calculator",
        Icons.Default.Calculate, "com.example.calc", CALC_TEMPLATE, "Utility"),
    AppTemplate("Login Screen", "Login and registration with validation",
        Icons.Default.Lock, "com.example.login", LOGIN_TEMPLATE, "Auth"),
    AppTemplate("Chat UI", "Chat interface with message bubbles",
        Icons.Default.Chat, "com.example.chat", CHAT_TEMPLATE, "Social"),
    AppTemplate("Expense Tracker", "Track income and expenses with categories",
        Icons.Default.AccountBalance, "com.example.expenses", EXPENSE_TEMPLATE, "Finance"),
    AppTemplate("Weather App", "Weather display with API placeholder",
        Icons.Default.WbSunny, "com.example.weather", WEATHER_TEMPLATE, "Utility"),
    AppTemplate("QR Scanner", "QR code and barcode scanner",
        Icons.Default.QrCodeScanner, "com.example.scanner", QR_TEMPLATE, "Utility"),
    AppTemplate("Dashboard", "Business metrics dashboard",
        Icons.Default.Dashboard, "com.example.dashboard", DASHBOARD_TEMPLATE, "Business"),
    AppTemplate("Music Player", "Music player UI with controls",
        Icons.Default.MusicNote, "com.example.music", MUSIC_TEMPLATE, "Media"),
    AppTemplate("Settings Screen", "App settings with DataStore",
        Icons.Default.Settings, "com.example.settings", SETTINGS_TEMPLATE, "Utility"),
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TemplatesScreen(vm: AppViewModel, navController: NavController) {
    var selectedCategory by remember { mutableStateOf("All") }
    var selectedTemplate by remember { mutableStateOf<AppTemplate?>(null) }

    val categories = listOf("All") + TEMPLATES.map { it.category }.distinct()
    val displayed = if (selectedCategory == "All") TEMPLATES
    else TEMPLATES.filter { it.category == selectedCategory }

    selectedTemplate?.let { tmpl ->
        UseTemplateDialog(
            template = tmpl,
            onDismiss = { selectedTemplate = null },
            onUse = { name, pkg ->
                selectedTemplate = null
                vm.viewModelScope.launch {
                    val project = Project(
                        name = name,
                        applicationId = pkg,
                        description = tmpl.description
                    )
                    val id = vm.repo.createProject(project)
                    // Parse the template starter code into files
                    val files = com.apkforge.v6.domain.build.ProjectAssembler
                        .parseAiResponse(id, tmpl.starterCode)
                    for (f in files) vm.repo.saveFile(f)
                    navController.navigate("editor/$id")
                }
            }
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Templates") },
                actions = {
                    // v6: open the offline gallery (20 bundled templates, no AI needed)
                    IconButton(onClick = { navController.navigate("gallery") }) {
                        Icon(Icons.Default.CollectionsBookmark, "Offline Gallery")
                    }
                }
            )
        }
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            // Category filter
            Row(
                Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                categories.forEach { cat ->
                    FilterChip(
                        selected = selectedCategory == cat,
                        onClick = { selectedCategory = cat },
                        label = { Text(cat, style = MaterialTheme.typography.labelSmall) }
                    )
                }
            }

            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                contentPadding = PaddingValues(16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(displayed) { tmpl ->
                    TemplateCard(tmpl) { selectedTemplate = tmpl }
                }
            }
        }
    }
}

@Composable
fun TemplateCard(template: AppTemplate, onClick: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp)
    ) {
        Column(
            Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(template.icon, null,
                tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(32.dp))
            Text(template.name, style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Bold)
            Text(template.description, style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
            SuggestionChip(
                onClick = onClick,
                label = { Text("Use", style = MaterialTheme.typography.labelSmall) },
                icon = { Icon(Icons.Default.Add, null, Modifier.size(14.dp)) }
            )
        }
    }
}

@Composable
fun UseTemplateDialog(template: AppTemplate, onDismiss: () -> Unit, onUse: (String, String) -> Unit) {
    var name by remember { mutableStateOf(template.name) }
    var pkg by remember { mutableStateOf(template.defaultPackage) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Use \"${template.name}\"") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(template.description, style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                OutlinedTextField(value = name, onValueChange = { name = it },
                    label = { Text("App Name") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = pkg, onValueChange = { pkg = it },
                    label = { Text("Package Name") }, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            Button(onClick = { if (name.isNotBlank() && pkg.isNotBlank()) onUse(name, pkg) }) {
                Text("Create Project")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

// ── Starter code snippets (### FILE: format) ──────────────────

val BASIC_TEMPLATE = """
### FILE: java/com/example/basic/MainActivity.kt
package com.example.basic

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    Box(contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(16.dp)) {
                            Text("Hello, Android!", style = MaterialTheme.typography.headlineMedium)
                            Text("Built with APKForge v2", style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        }
    }
}
""".trimIndent()

val TODO_TEMPLATE = """
### FILE: java/com/example/todo/MainActivity.kt
package com.example.todo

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
        setContent { MaterialTheme { ToDoApp() } }
    }
}

data class Task(val id: Int, val title: String, val done: Boolean = false)

@Composable
fun ToDoApp() {
    var tasks by remember { mutableStateOf(listOf<Task>()) }
    var input by remember { mutableStateOf("") }
    var nextId by remember { mutableStateOf(1) }

    Scaffold(
        topBar = { TopAppBar(title = { Text("To-Do List") }) }
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = input, onValueChange = { input = it },
                    label = { Text("New task") }, modifier = Modifier.weight(1f), singleLine = true)
                IconButton(onClick = {
                    if (input.isNotBlank()) {
                        tasks = tasks + Task(nextId++, input.trim())
                        input = ""
                    }
                }) { Icon(Icons.Default.Add, "Add") }
            }
            Spacer(Modifier.height(8.dp))
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(tasks, key = { it.id }) { task ->
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = task.done, onCheckedChange = { checked ->
                                tasks = tasks.map { if (it.id == task.id) it.copy(done = checked) else it }
                            })
                            Text(task.title, modifier = Modifier.weight(1f),
                                textDecoration = if (task.done) TextDecoration.LineThrough else null)
                            IconButton(onClick = { tasks = tasks.filter { it.id != task.id } }) {
                                Icon(Icons.Default.Delete, "Delete")
                            }
                        }
                    }
                }
            }
        }
    }
}
""".trimIndent()

val NOTES_TEMPLATE = """
### FILE: java/com/example/notes/MainActivity.kt
package com.example.notes

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MaterialTheme { NotesApp() } }
    }
}

data class Note(val id: Int, val title: String, val body: String)

@Composable
fun NotesApp() {
    var notes by remember { mutableStateOf(listOf<Note>()) }
    var editNote by remember { mutableStateOf<Note?>(null) }
    var nextId by remember { mutableStateOf(1) }

    if (editNote != null) {
        NoteEditor(note = editNote!!,
            onSave = { n ->
                notes = if (notes.any { it.id == n.id }) notes.map { if (it.id == n.id) n else it }
                        else notes + n
                editNote = null
            },
            onDiscard = { editNote = null })
    } else {
        Scaffold(
            topBar = { TopAppBar(title = { Text("Notes") }) },
            floatingActionButton = {
                FloatingActionButton(onClick = { editNote = Note(nextId++, "", "") }) {
                    Icon(Icons.Default.Add, "New note")
                }
            }
        ) { padding ->
            LazyColumn(Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(notes, key = { it.id }) { note ->
                    Card(Modifier.fillMaxWidth().clickable { editNote = note }) {
                        Column(Modifier.padding(16.dp)) {
                            Text(note.title.ifBlank { "Untitled" }, style = MaterialTheme.typography.titleSmall)
                            if (note.body.isNotBlank())
                                Text(note.body, maxLines = 2, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun NoteEditor(note: Note, onSave: (Note) -> Unit, onDiscard: () -> Unit) {
    var title by remember { mutableStateOf(note.title) }
    var body by remember { mutableStateOf(note.body) }
    Scaffold(
        topBar = {
            TopAppBar(title = { Text("Edit Note") },
                navigationIcon = { IconButton(onClick = onDiscard) { Icon(Icons.Default.ArrowBack, "Back") } },
                actions = { IconButton(onClick = { onSave(note.copy(title = title, body = body)) }) { Icon(Icons.Default.Save, "Save") } })
        }
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Title") }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = body, onValueChange = { body = it }, label = { Text("Content") }, modifier = Modifier.fillMaxSize(), maxLines = 50)
        }
    }
}
""".trimIndent()

val CALC_TEMPLATE = """
### FILE: java/com/example/calc/MainActivity.kt
package com.example.calc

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

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MaterialTheme { Calculator() } }
    }
}

@Composable
fun Calculator() {
    var display by remember { mutableStateOf("0") }
    var operand1 by remember { mutableStateOf(0.0) }
    var operator by remember { mutableStateOf("") }
    var newInput by remember { mutableStateOf(true) }

    fun press(key: String) {
        when {
            key in "0123456789." -> {
                if (newInput) { display = key; newInput = false }
                else if (key == "." && "." in display) return
                else display += key
            }
            key in listOf("+", "-", "×", "÷") -> {
                operand1 = display.toDoubleOrNull() ?: 0.0
                operator = key; newInput = true
            }
            key == "=" -> {
                val op2 = display.toDoubleOrNull() ?: 0.0
                val result = when (operator) {
                    "+" -> operand1 + op2; "-" -> operand1 - op2
                    "×" -> operand1 * op2; "÷" -> if (op2 != 0.0) operand1 / op2 else Double.NaN
                    else -> op2
                }
                display = if (result == result.toLong().toDouble()) result.toLong().toString() else "%.8f".format(result).trimEnd('0').trimEnd('.')
                operator = ""; newInput = true
            }
            key == "C" -> { display = "0"; operand1 = 0.0; operator = ""; newInput = true }
        }
    }

    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Spacer(Modifier.weight(1f))
        Text(display, fontSize = 48.sp, modifier = Modifier.fillMaxWidth().padding(end = 16.dp),
            textAlign = androidx.compose.ui.text.style.TextAlign.End)
        Spacer(Modifier.height(8.dp))
        listOf(listOf("C", "±", "%", "÷"), listOf("7","8","9","×"), listOf("4","5","6","-"), listOf("1","2","3","+"), listOf("0",".","+/-","="))
            .forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { key ->
                        Button(onClick = { press(key) },
                            modifier = Modifier.weight(1f).height(64.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = when (key) {
                                    "C", "±", "%" -> MaterialTheme.colorScheme.secondaryContainer
                                    "÷", "×", "-", "+" -> MaterialTheme.colorScheme.primary
                                    "=" -> MaterialTheme.colorScheme.tertiary
                                    else -> MaterialTheme.colorScheme.surfaceVariant
                                }
                            )
                        ) { Text(key, fontSize = 20.sp) }
                    }
                }
            }
    }
}
""".trimIndent()

val LOGIN_TEMPLATE = """
### FILE: java/com/example/login/MainActivity.kt
package com.example.login

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MaterialTheme { LoginScreen() } }
    }
}

@Composable
fun LoginScreen() {
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var loggedIn by remember { mutableStateOf(false) }

    if (loggedIn) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("Welcome!", style = MaterialTheme.typography.headlineMedium)
        }
        return
    }

    Column(Modifier.fillMaxSize().padding(32.dp), verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(Icons.Default.AccountCircle, null, Modifier.size(72.dp), tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.height(24.dp))
        Text("Sign In", style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(24.dp))
        OutlinedTextField(value = email, onValueChange = { email = it },
            label = { Text("Email") }, modifier = Modifier.fillMaxWidth(),
            leadingIcon = { Icon(Icons.Default.Email, null) })
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(value = password, onValueChange = { password = it },
            label = { Text("Password") }, modifier = Modifier.fillMaxWidth(),
            visualTransformation = PasswordVisualTransformation(),
            leadingIcon = { Icon(Icons.Default.Lock, null) })
        Spacer(Modifier.height(24.dp))
        Button(onClick = { loggedIn = email.isNotBlank() && password.length >= 6 },
            modifier = Modifier.fillMaxWidth()) { Text("Sign In") }
    }
}
""".trimIndent()

val CHAT_TEMPLATE = """
### FILE: java/com/example/chat/MainActivity.kt
package com.example.chat

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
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
import androidx.compose.ui.unit.dp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MaterialTheme { ChatScreen() } }
    }
}

data class Message(val text: String, val isMe: Boolean)

@Composable
fun ChatScreen() {
    var messages by remember { mutableStateOf(listOf(Message("Hey there!", false), Message("Hello!", true))) }
    var input by remember { mutableStateOf("") }

    Scaffold(topBar = { TopAppBar(title = { Text("Chat") }) }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            LazyColumn(Modifier.weight(1f).padding(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(messages) { msg ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = if (msg.isMe) Arrangement.End else Arrangement.Start) {
                        Surface(color = if (msg.isMe) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(12.dp)) {
                            Text(msg.text, Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                color = if (msg.isMe) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
            Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = input, onValueChange = { input = it }, modifier = Modifier.weight(1f),
                    placeholder = { Text("Type a message…") }, singleLine = true)
                IconButton(onClick = { if (input.isNotBlank()) { messages = messages + Message(input, true); input = "" } }) {
                    Icon(Icons.Default.Send, "Send", tint = MaterialTheme.colorScheme.primary)
                }
            }
        }
    }
}
""".trimIndent()

val EXPENSE_TEMPLATE = """
### FILE: java/com/example/expenses/MainActivity.kt
package com.example.expenses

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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MaterialTheme { ExpenseApp() } }
    }
}

data class Expense(val id: Int, val title: String, val amount: Double, val category: String, val isIncome: Boolean)

@Composable
fun ExpenseApp() {
    var expenses by remember { mutableStateOf(listOf(
        Expense(1, "Salary", 50000.0, "Income", true),
        Expense(2, "Rent", 15000.0, "Housing", false),
        Expense(3, "Groceries", 3000.0, "Food", false)
    )) }
    var showAdd by remember { mutableStateOf(false) }
    var nextId by remember { mutableStateOf(4) }

    val total = expenses.sumOf { if (it.isIncome) it.amount else -it.amount }

    Scaffold(
        topBar = { TopAppBar(title = { Text("Expense Tracker") }) },
        floatingActionButton = { FloatingActionButton(onClick = { showAdd = true }) { Icon(Icons.Default.Add, "Add") } }
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            Card(Modifier.fillMaxWidth().padding(16.dp)) {
                Column(Modifier.padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Balance", style = MaterialTheme.typography.labelMedium)
                    Text("₹${'$'}{"%.2f".format(total)}", style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (total >= 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error)
                }
            }
            LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(expenses, key = { it.id }) { exp ->
                    Card(Modifier.fillMaxWidth()) {
                        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Icon(if (exp.isIncome) Icons.Default.TrendingUp else Icons.Default.TrendingDown, null,
                                tint = if (exp.isIncome) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error)
                            Column(Modifier.weight(1f)) {
                                Text(exp.title, fontWeight = FontWeight.SemiBold)
                                Text(exp.category, style = MaterialTheme.typography.labelSmall)
                            }
                            Text("${'$'}{if (exp.isIncome) "+" else "-"}₹${'$'}{"%.2f".format(exp.amount)}",
                                color = if (exp.isIncome) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                                fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}
""".trimIndent()

val WEATHER_TEMPLATE = """
### FILE: java/com/example/weather/MainActivity.kt
package com.example.weather

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MaterialTheme { WeatherApp() } }
    }
}

@Composable
fun WeatherApp() {
    var city by remember { mutableStateOf("") }
    var searched by remember { mutableStateOf("Mumbai") }

    Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text("Weather", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(value = city, onValueChange = { city = it }, label = { Text("City") },
                modifier = Modifier.weight(1f), singleLine = true)
            Button(onClick = { if (city.isNotBlank()) { searched = city; city = "" } }) {
                Icon(Icons.Default.Search, "Search")
            }
        }
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(searched, style = MaterialTheme.typography.titleLarge)
                Icon(Icons.Default.WbSunny, null, Modifier.size(64.dp), tint = MaterialTheme.colorScheme.primary)
                Text("28°C", fontSize = 48.sp, fontWeight = FontWeight.Bold)
                Text("Partly Cloudy", style = MaterialTheme.typography.bodyLarge)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) { Text("Humidity"); Text("72%") }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) { Text("Wind"); Text("12 km/h") }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) { Text("UV"); Text("5") }
                }
                Text("Note: Connect to a weather API for live data", style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
""".trimIndent()

val QR_TEMPLATE = """
### FILE: java/com/example/scanner/MainActivity.kt
package com.example.scanner

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MaterialTheme { ScannerPlaceholder() } }
    }
}

@Composable
fun ScannerPlaceholder() {
    Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(Icons.Default.QrCodeScanner, null, Modifier.size(96.dp), tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.height(16.dp))
        Text("QR Scanner", style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(8.dp))
        Text("Add ZXing or ML Kit to implement scanning.\nAsk AI Studio to add the camera integration.",
            style = MaterialTheme.typography.bodyMedium, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        Spacer(Modifier.height(24.dp))
        Button(onClick = {}) {
            Icon(Icons.Default.CameraAlt, null, Modifier.size(16.dp))
            Spacer(Modifier.width(8.dp))
            Text("Open Camera (needs implementation)")
        }
    }
}
""".trimIndent()

val DASHBOARD_TEMPLATE = """
### FILE: java/com/example/dashboard/MainActivity.kt
package com.example.dashboard

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MaterialTheme { DashboardApp() } }
    }
}

@Composable
fun DashboardApp() {
    Scaffold(topBar = { TopAppBar(title = { Text("Dashboard") }) }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text("Overview", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                MetricCard("Revenue", "₹1.2M", Icons.Default.TrendingUp, Modifier.weight(1f))
                MetricCard("Users", "8,432", Icons.Default.People, Modifier.weight(1f))
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                MetricCard("Orders", "342", Icons.Default.ShoppingCart, Modifier.weight(1f))
                MetricCard("Returns", "12", Icons.Default.AssignmentReturn, Modifier.weight(1f))
            }
            Text("Ask AI Studio to add charts and live data!", style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
fun MetricCard(label: String, value: String, icon: androidx.compose.ui.graphics.vector.ImageVector, modifier: Modifier) {
    Card(modifier = modifier) {
        Column(Modifier.padding(16.dp)) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.height(8.dp))
            Text(value, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
""".trimIndent()

val MUSIC_TEMPLATE = """
### FILE: java/com/example/music/MainActivity.kt
package com.example.music

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MaterialTheme { MusicPlayer() } }
    }
}

@Composable
fun MusicPlayer() {
    var isPlaying by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf(0.3f) }

    Column(Modifier.fillMaxSize().padding(32.dp), verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally) {
        Surface(Modifier.size(200.dp), shape = CircleShape, color = MaterialTheme.colorScheme.primaryContainer) {
            Box(contentAlignment = Alignment.Center) {
                Icon(Icons.Default.MusicNote, null, Modifier.size(80.dp), tint = MaterialTheme.colorScheme.primary)
            }
        }
        Spacer(Modifier.height(32.dp))
        Text("Song Title", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Text("Artist Name", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(24.dp))
        Slider(value = progress, onValueChange = { progress = it })
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("1:12"); Text("3:45")
        }
        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(24.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = {}) { Icon(Icons.Default.SkipPrevious, null, Modifier.size(36.dp)) }
            FloatingActionButton(onClick = { isPlaying = !isPlaying }) {
                Icon(if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow, null, Modifier.size(32.dp))
            }
            IconButton(onClick = {}) { Icon(Icons.Default.SkipNext, null, Modifier.size(36.dp)) }
        }
    }
}
""".trimIndent()

val SETTINGS_TEMPLATE = """
### FILE: java/com/example/settings/MainActivity.kt
package com.example.settings

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MaterialTheme { SettingsApp() } }
    }
}

@Composable
fun SettingsApp() {
    var darkMode by remember { mutableStateOf(false) }
    var notifications by remember { mutableStateOf(true) }
    var analytics by remember { mutableStateOf(false) }

    Scaffold(topBar = { TopAppBar(title = { Text("Settings") }) }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            SettingItem("Dark Mode", "Use dark theme", Icons.Default.DarkMode, darkMode) { darkMode = it }
            HorizontalDivider()
            SettingItem("Notifications", "Receive push notifications", Icons.Default.Notifications, notifications) { notifications = it }
            HorizontalDivider()
            SettingItem("Analytics", "Help improve the app", Icons.Default.Analytics, analytics) { analytics = it }
        }
    }
}

@Composable
fun SettingItem(title: String, subtitle: String, icon: androidx.compose.ui.graphics.vector.ImageVector, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium)
            Text(subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
""".trimIndent()
