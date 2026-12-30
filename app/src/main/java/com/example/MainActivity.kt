package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import com.example.domain.AppTab
import com.example.service.AutoRunnerForegroundService
import com.example.ui.MainScreen
import com.example.ui.MainViewModel
import com.example.ui.theme.PRWorkTheme

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleTabIntent(intent)
        setContent {
            PRWorkTheme {
                MainScreen(viewModel = viewModel)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleTabIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshPermissions()
    }

    private fun handleTabIntent(intent: Intent?) {
        val tabIndex = intent?.getIntExtra(AutoRunnerForegroundService.EXTRA_TAB_INDEX, -1) ?: -1
        val tab = AppTab.entries.firstOrNull { it.index == tabIndex } ?: return
        viewModel.selectTab(tab)
    }
}
