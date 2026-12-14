package com.fox.vpn

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.navigation.compose.rememberNavController
import com.fox.vpn.parser.ShareLinkParser
import com.fox.vpn.ui.FoxNavHost
import com.fox.vpn.ui.theme.FoxTheme
import com.fox.vpn.vm.MainViewModel

class MainActivity : ComponentActivity() {

    private val viewModel = MainViewModel()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val settings by viewModel.settings.collectAsState()
            FoxTheme(settings = settings) {
                val navController = rememberNavController()
                FoxNavHost(navController = navController, viewModel = viewModel)
            }
        }
        handleIntent(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        if (intent == null) return
        when (intent.action) {
            Intent.ACTION_SEND -> {
                val text = intent.getStringExtra(Intent.EXTRA_TEXT)
                if (text != null) viewModel.addFromText(text)
            }
            Intent.ACTION_VIEW -> {
                val uri = intent.data?.toString()
                if (uri != null && ShareLinkParser.parse(uri) != null) {
                    viewModel.addFromText(uri)
                }
            }
        }
    }
}
