package com.pomodorostudy.app.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.pomodorostudy.app.core.Phase
import com.pomodorostudy.app.data.Cfg

val ShortColor = Color(0xFF52B788)
val LongColor = Color(0xFF4D9DE0)
val GoodColor = Color(0xFF52B788)
val BadColor = Color(0xFFE5655F)
val LocalDark = staticCompositionLocalOf { false }

fun phaseColor(p: Phase, accent: Color) = when (p) { Phase.STUDY -> accent; Phase.SHORT -> ShortColor; Phase.LONG -> LongColor }

@Composable
fun AppTheme(cfg: Cfg, content: @Composable () -> Unit) {
    val dark = when (cfg.theme) { "dark" -> true; "light" -> false; else -> isSystemInDarkTheme() }
    val accent = Color(cfg.accent)
    val scheme = if (dark) darkColorScheme(primary = accent, onPrimary = Color.White, background = Color(0xFF14161C), onBackground = Color(0xFFECEEF3),
        surface = Color(0xFF1D2027), onSurface = Color(0xFFECEEF3), surfaceVariant = Color(0xFF2B2F3A), onSurfaceVariant = Color(0xFF9AA1B1),
        outline = Color(0xFF3A3F4B), secondaryContainer = accent.copy(alpha = 0.22f), onSecondaryContainer = Color(0xFFECEEF3))
    else lightColorScheme(primary = accent, onPrimary = Color.White, background = Color(0xFFF4F5F9), onBackground = Color(0xFF1F2430),
        surface = Color.White, onSurface = Color(0xFF1F2430), surfaceVariant = Color(0xFFE9EBF2), onSurfaceVariant = Color(0xFF6B7280),
        outline = Color(0xFFD9DCE5), secondaryContainer = accent.copy(alpha = 0.14f), onSecondaryContainer = Color(0xFF1F2430))
    CompositionLocalProvider(LocalDark provides dark) { MaterialTheme(colorScheme = scheme, content = content) }
}
