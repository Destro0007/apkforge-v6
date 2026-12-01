package com.apkforge.v6

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.*
import androidx.lifecycle.viewmodel.compose.viewModel
import com.apkforge.v6.ui.AppViewModel
import com.apkforge.v6.ui.NavGraph
import com.apkforge.v6.ui.common.APKForgeTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val vm: AppViewModel = viewModel()
            val theme by vm.prefs.theme.collectAsState(initial = "system")
            APKForgeTheme(themeMode = theme) {
                NavGraph.AppNavHost(vm = vm)
            }
        }
    }
}
