package com.neon.gomoku

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.neon.gomoku.ui.screens.GameScreen
import com.neon.gomoku.ui.theme.GomokuNeonTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge() // 全面屏沉浸式
        setContent {
            GomokuNeonTheme {
                GameScreen()
            }
        }
    }
}
