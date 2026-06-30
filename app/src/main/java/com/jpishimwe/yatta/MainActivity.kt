package com.jpishimwe.yatta

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import com.jpishimwe.yatta.ui.navigation.YattaNavHost
import com.jpishimwe.yatta.ui.theme.YattaTheme
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            YattaTheme {
                // Exposes Modifier.testTag values as accessibility resource-ids so the
                // :baselineprofile module's UiAutomator-driven journey can find them.
                Box(modifier = Modifier.fillMaxSize().semantics { testTagsAsResourceId = true }) {
                    YattaNavHost()
                }
            }
        }
    }
}
