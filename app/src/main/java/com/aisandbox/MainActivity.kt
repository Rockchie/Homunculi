package com.aisandbox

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
            onSecondaryContainer = Color(0
