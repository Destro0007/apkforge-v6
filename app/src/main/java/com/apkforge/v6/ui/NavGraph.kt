package com.apkforge.v6.ui

import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.apkforge.v6.ui.apkmanager.ApkManagerScreen
import com.apkforge.v6.ui.aistudio.AiStudioScreen
import com.apkforge.v6.ui.buildconsole.BuildConsoleScreen
import com.apkforge.v6.ui.editor.CodeEditorScreen
import com.apkforge.v6.ui.explain.ExplainFileScreen
import com.apkforge.v6.ui.history.VersionHistoryScreen
import com.apkforge.v6.ui.home.HomeScreen
import com.apkforge.v6.ui.onboarding.OnboardingScreen
import com.apkforge.v6.ui.projects.ProjectsScreen
import com.apkforge.v6.ui.settings.SettingsScreen
import com.apkforge.v6.ui.template.TemplateGalleryScreen
import com.apkforge.v6.ui.templates.TemplatesScreen
import com.apkforge.v6.ui.wizard.WizardScreen
import com.apkforge.v6.domain.template.OfflineTemplateGallery
import com.apkforge.v6.domain.history.VersionHistoryManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext

import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch

sealed class Screen(val route: String, val label: String, val icon: ImageVector) {
    object Simple       : Screen("simple",      "Build",    Icons.Default.Build)
    object Simple       : Screen("simple",      "Build",    Icons.Default.Build)
    object Home         : Screen("home",        "Home",     Icons.Default.Home)
    object Projects     : Screen("projects",    "Projects", Icons.Default.FolderOpen)
    object AiStudio     : Screen("aistudio/{projectId}", "AI Studio", Icons.Default.AutoAwesome)
    object Editor       : Screen("editor/{projectId}",   "Editor",   Icons.Default.Code)
    object BuildConsole : Screen("build/{projectId}",    "Build",    Icons.Default.Build)
    object ApkManager   : Screen("apks/{projectId}",     "APKs",     Icons.Default.InstallMobile)
    object Templates    : Screen("templates",   "Templates",Icons.Default.Dashboard)
    object Settings     : Screen("settings",    "Settings", Icons.Default.Settings)
    object Wizard       : Screen("wizard",      "Create",   Icons.Default.AutoAwesome)
    object Onboarding   : Screen("onboarding",  "Setup",    Icons.Default.Settings)
}

val bottomNavItems = listOf(
    Screen.Simple, Screen.Projects, Screen.Templates, Screen.Settings
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppNavHost(vm: AppViewModel) {
    val navController = rememberNavController()
    val snackbarState = remember { SnackbarHostState() }
    val snackMsg by vm.snackbar.collectAsState(initial = "")
    val onboarded by vm.prefs.onboarded.collectAsState(initial = true)

    LaunchedEffect(snackMsg) {
        if (snackMsg.isNotBlank()) snackbarState.showSnackbar(snackMsg)
    }

    // Decide start destination based on onboarding state
    val startDest = Screen.Simple.route

    // Hide bottom bar on onboarding and wizard screens
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route
    val showBottomBar = currentRoute !in listOf("onboarding", "wizard")

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarState) },
        bottomBar = { if (showBottomBar) BottomBar(navController) }
    ) { paddingValues ->
        NavHost(
            navController,
            startDestination = startDest,
            modifier = Modifier.padding(paddingValues)
        ) {
            composable(Screen.Onboarding.route) {
                OnboardingScreen(
                    vm = vm,
                    onDone = {
                        navController.navigate(Screen.Home.route) {
                            popUpTo(Screen.Onboarding.route) { inclusive = true }
                        }
                    }
                )
            }

            composable(Screen.Simple.route) {
                com.apkforge.v6.ui.simple.SimpleBuilderScreen(
                    vm = vm,
                    onOpenSettings = { navController.navigate(Screen.Settings.route) }
                )
            }

            composable(Screen.Home.route) {
                // Show onboarding if not done
                LaunchedEffect(onboarded) {
                    if (!onboarded) navController.navigate(Screen.Onboarding.route)
                }
                HomeScreen(
                    vm = vm,
                    onCreateApp = { navController.navigate(Screen.Wizard.route) },
                    onOpenProject = { projectId ->
                        navController.navigate("build/$projectId")
                    },
                    onOpenSettings = { navController.navigate(Screen.Settings.route) }
                )
            }

            composable(Screen.Wizard.route) {
                WizardScreen(
                    vm = vm,
                    onNavigateToBuild = { projectId ->
                        navController.navigate("build/$projectId") {
                            popUpTo(Screen.Wizard.route) { inclusive = true }
                        }
                    },
                    onBack = { navController.popBackStack() }
                )
            }

            composable(Screen.Projects.route) {
                ProjectsScreen(vm = vm, navController = navController)
            }
            composable("aistudio/{projectId}") { back ->
                AiStudioScreen(
                    projectId = back.arguments?.getString("projectId")?.toLongOrNull() ?: -1L,
                    vm = vm, navController = navController
                )
            }
            composable("editor/{projectId}") { back ->
                CodeEditorScreen(
                    projectId = back.arguments?.getString("projectId")?.toLongOrNull() ?: -1L,
                    vm = vm, navController = navController
                )
            }
            composable("build/{projectId}") { back ->
                BuildConsoleScreen(
                    projectId = back.arguments?.getString("projectId")?.toLongOrNull() ?: -1L,
                    vm = vm, navController = navController
                )
            }
            composable("apks/{projectId}") { back ->
                ApkManagerScreen(
                    projectId = back.arguments?.getString("projectId")?.toLongOrNull() ?: -1L,
                    vm = vm, navController = navController
                )
            }
            composable(Screen.Templates.route) {
                TemplatesScreen(vm = vm, navController = navController)
            }
            composable(Screen.Settings.route) {
                SettingsScreen(vm = vm, navController = navController)
            }

            // ── v6: Offline Template Gallery ──────────────────────────────────
            composable("gallery") {
                val scope = rememberCoroutineScope()
                TemplateGalleryScreen(
                    onUseTemplate = { template ->
                        scope.launch {
                            // Parse template files and create a project
                            val files = com.apkforge.v6.domain.build.ProjectAssembler
                                .parseAiResponse(0L, template.files, ignorePreamble = false)
                            val project = com.apkforge.v6.data.model.Project(
                                name = template.name,
                                applicationId = "com.example.${template.id.replace('_', '.')}",
                                description = template.description
                            )
                            val projectId = vm.repo.createProject(project)
                            files.forEach { vm.repo.saveFile(it.copy(projectId = projectId)) }
                            navController.navigate("build/$projectId") {
                                popUpTo("gallery") { inclusive = true }
                            }
                        }
                    },
                    onBack = { navController.popBackStack() }
                )
            }

            // ── v6: Version History ───────────────────────────────────────────
            composable("history/{projectId}") { back ->
                val projectId = back.arguments?.getString("projectId")?.toLongOrNull() ?: -1L
                val scope = rememberCoroutineScope()
                val project by produceState<com.apkforge.v6.data.model.Project?>(null, projectId) {
                    value = vm.repo.getProject(projectId)
                }
                val records by vm.repo.observeApkRecordsForProject(projectId)
                    .collectAsStateWithLifecycle(initialValue = emptyList())
                val context = LocalContext.current
                val historyMgr = remember { VersionHistoryManager(context, vm.repo) }

                VersionHistoryScreen(
                    projectName = project?.name ?: "Project",
                    records = records,
                    onInstall = { record ->
                        // Delegate to ApkManager for install intent
                        navController.navigate("apks/$projectId")
                    },
                    onRollback = { record ->
                        scope.launch {
                            historyMgr.rollback(record)
                            vm.showMessage("Rolled back to ${VersionHistoryManager.buildLabel(record)}")
                            navController.navigate("build/$projectId") {
                                popUpTo("history/$projectId") { inclusive = true }
                            }
                        }
                    },
                    onDelete = { record ->
                        scope.launch { historyMgr.deleteRecord(record) }
                    },
                    onBack = { navController.popBackStack() }
                )
            }

            // ── v6: Explain File (AI Tutor) ───────────────────────────────────
            composable("explain/{projectId}/{fileIndex}") { back ->
                val projectId  = back.arguments?.getString("projectId")?.toLongOrNull() ?: -1L
                val fileIndex  = back.arguments?.getString("fileIndex")?.toIntOrNull() ?: 0
                val scope = rememberCoroutineScope()

                val files by produceState<List<com.apkforge.v6.data.model.SourceFile>>(
                    emptyList(), projectId
                ) { value = vm.repo.getFiles(projectId) }

                val file = files.getOrNull(fileIndex)
                var explanation by remember { mutableStateOf<com.apkforge.v6.domain.ai.ExplainerAgent.Explanation?>(null) }
                var loading by remember { mutableStateOf(false) }

                if (file != null) {
                    ExplainFileScreen(
                        filePath = file.path,
                        fileContent = file.content,
                        explanation = explanation,
                        isLoading = loading,
                        onExplain = {
                            val provider = vm.buildAiProvider()
                            if (provider == null) {
                                vm.showMessage("Configure an AI key in Settings first")
                                return@ExplainFileScreen
                            }
                            scope.launch {
                                loading = true
                                val agent = com.apkforge.v6.domain.ai.ExplainerAgent(provider)
                                explanation = agent.explain(
                                    filePath = file.path,
                                    fileContent = file.content,
                                    otherFilePaths = files.map { it.path }
                                )
                                loading = false
                            }
                        },
                        onBack = { navController.popBackStack() }
                    )
                } else {
                    LaunchedEffect(Unit) { navController.popBackStack() }
                }
            }
        }
    }
}

@Composable
fun BottomBar(navController: NavHostController) {
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route

    NavigationBar {
        bottomNavItems.forEach { screen ->
            NavigationBarItem(
                icon = { Icon(screen.icon, contentDescription = screen.label) },
                label = { Text(screen.label) },
                selected = currentRoute == screen.route,
                onClick = {
                    navController.navigate(screen.route) {
                        popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                        launchSingleTop = true
                        restoreState = true
                    }
                }
            )
        }
    }
}
