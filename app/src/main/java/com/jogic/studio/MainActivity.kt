package com.jogic.studio

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.graphics.Color

internal val Ink = Color(0xFF111111)
internal val Panel = Color(0xFF222222)
internal val Muted = Color(0xFFB3B3B3)
internal val Lime = Color(0xFFD4FF4A)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(
                primary = Lime, onPrimary = Ink, background = Ink, surface = Ink,
                onSurface = Color(0xFFF7F7F5), surfaceVariant = Panel, onSurfaceVariant = Muted
            )) {
                TemplateStudio()
            }
        }
    }
}
