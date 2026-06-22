package com.jpishimwe.yatta

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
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
                YattaNavHost()
            }
        }
    }
}
