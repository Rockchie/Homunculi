package com.aisandbox

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.aisandbox.ui.AppNav

private val DarkBg = Color(0xFF0F0F10)
private val DarkSurface = Color(0xFF17181B)
private val DarkSurfaceVariant = Color(0xFF24262B)
private val Accent = Color(0xFF7C7CFF)
private val AccentContainer = Color(0xFF2A2A52)

@Composable
fun HomunculiTheme(darkTheme: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    val colors = if (darkTheme) {
        darkColorScheme(
            primary = Accent,
            onPrimary = Color.White,
            primaryContainer = AccentContainer,
            onPrimaryContainer = Color(0xFFE0E0FF),
            secondary = Accent,
            secondaryContainer = Color(0xFF2B2B36),
            onSecondaryContainer = Color(0xFFECECF5),
            background = DarkBg,
            onBackground = Color(0xFFECECF5),
            surface = DarkSurface,
            onSurface = Color(0xFFECECF5),
            surfaceVariant = DarkSurfaceVariant,
            onSurfaceVariant = Color(0xFFA8AAB2),
            outlineVariant = Color(0xFF3A3C43),
        )
    } else {
        lightColorScheme(
            primary = Color(0xFF5B5BD6),
            onPrimary = Color.White,
            primaryContainer = Color(0xFFE7E7FF),
            onPrimaryContainer = Color(0xFF1E1B4B),
            secondary = Color(0xFF6B6BE0),
            secondaryContainer = Color(0xFFEDEDF5),
            onSecondaryContainer = Color(0xFF1F1F28),
            background = Color(0xFFFAFAFB),
            onBackground = Color(0xFF1B1B20),
            surface = Color.White,
            onSurface = Color(0xFF1B1B20),
            surfaceVariant = Color(0xFFF0F0F3),
            onSurfaceVariant = Color(0xFF63646C),
            outlineVariant = Color(0xFFD6D7DD),
        )
    }
    MaterialTheme(colorScheme = colors, content = content)
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1001)
        }

        val container = (application as AiSandboxApp).container
        setContent {
            HomunculiTheme {
                Surface(Modifier.fillMaxSize()) { AppNav(container) }
            }
        }
    }
}
