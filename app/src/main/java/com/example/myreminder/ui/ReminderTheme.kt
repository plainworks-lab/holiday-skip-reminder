package com.example.myreminder.ui

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

private val LightColors = lightColorScheme(
    primary = Color(0xFF356A60), onPrimary = Color.White,
    primaryContainer = Color(0xFFB8EDE0), onPrimaryContainer = Color(0xFF00201B),
    secondary = Color(0xFF4D635D), surface = Color(0xFFF5FBF7),
    background = Color(0xFFF5FBF7)
)
private val DarkColors = darkColorScheme(
    primary = Color(0xFF9ED3C7), onPrimary = Color(0xFF00382F),
    primaryContainer = Color(0xFF195046), onPrimaryContainer = Color(0xFFB8EDE0),
    secondary = Color(0xFFB4CCC3), surface = Color(0xFF101512),
    background = Color(0xFF101512)
)
@Composable
fun ReminderTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val context = LocalContext.current
    val colors = if (Build.VERSION.SDK_INT >= 31) {
        if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    } else if (dark) DarkColors else LightColors
    MaterialTheme(colorScheme = colors, typography = Typography(), content = content)
}
