package com.fox.subs

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.fox.subs.ui.FoxSubsNavHost
import com.fox.subs.ui.theme.SubsTheme
import com.fox.subs.vm.SubsViewModel

class MainActivity : ComponentActivity() {

    private val viewModel = SubsViewModel()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            SubsTheme {
                FoxSubsNavHost(viewModel = viewModel)
            }
        }
    }
}
