package com.baptiste.monedt

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext

fun schemeFor(seed: Color, dark: Boolean): ColorScheme {
    val w = Color.White
    val b = Color.Black
    return if (!dark) lightColorScheme(
        primary = seed, onPrimary = w,
        primaryContainer = lerp(seed, w, 0.85f), onPrimaryContainer = lerp(seed, b, 0.6f),
        secondary = lerp(seed, Color(0xFF666666), 0.5f), onSecondary = w,
        secondaryContainer = lerp(seed, w, 0.88f), onSecondaryContainer = lerp(seed, b, 0.6f),
        background = Color(0xFFF7F8FC), onBackground = Color(0xFF1D1B1E),
        surface = Color(0xFFF7F8FC), onSurface = Color(0xFF1D1B1E),
        surfaceVariant = lerp(seed, w, 0.9f), onSurfaceVariant = Color(0xFF4F4A4E),
        surfaceContainerLowest = w, surfaceContainerLow = Color(0xFFF3F3F9),
        surfaceContainer = Color(0xFFEFEFF6), surfaceContainerHigh = Color(0xFFEAE9F1),
        surfaceContainerHighest = Color(0xFFE5E3EC),
        outline = Color(0xFF7D767B), outlineVariant = Color(0xFFCAC5D0),
    ) else darkColorScheme(
        primary = lerp(seed, w, 0.5f), onPrimary = lerp(seed, b, 0.7f),
        primaryContainer = lerp(seed, b, 0.45f), onPrimaryContainer = lerp(seed, w, 0.85f),
        secondary = lerp(seed, w, 0.6f), onSecondary = lerp(seed, b, 0.7f),
        secondaryContainer = lerp(seed, b, 0.55f), onSecondaryContainer = lerp(seed, w, 0.85f),
        // Mode sombre comme l'ancienne app : fond bleu nuit neutre, cartes un cran plus claires
        // (la couleur choisie ne sert qu'aux accents et à l'en-tête).
        background = Color(0xFF12131A), onBackground = Color(0xFFE6E1E5),
        surface = Color(0xFF12131A), onSurface = Color(0xFFE6E1E5),
        surfaceVariant = Color(0xFF2B2D38), onSurfaceVariant = Color(0xFFC9C5CE),
        surfaceContainerLowest = Color(0xFF242630), surfaceContainerLow = Color(0xFF191B23),
        surfaceContainer = Color(0xFF1D1F28), surfaceContainerHigh = Color(0xFF272933),
        surfaceContainerHighest = Color(0xFF30323D),
        outline = Color(0xFF938F99), outlineVariant = Color(0xFF45464F),
    )
}

@Composable
fun AppTheme(content: @Composable () -> Unit) {
    val dark = when (Prefs.themeMode) {
        1 -> false
        2 -> true
        else -> isSystemInDarkTheme()
    }
    val ctx = LocalContext.current
    val scheme = if (Prefs.dynamic && Build.VERSION.SDK_INT >= 31) {
        if (dark) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
    } else schemeFor(Prefs.seed, dark)
    MaterialTheme(colorScheme = scheme, content = content)
}

/** Dégradé de l'en-tête, du plus clair au plus sombre. */
@Composable
fun headerBrush(): Brush {
    val p = if (Prefs.dynamic && Build.VERSION.SDK_INT >= 31) MaterialTheme.colorScheme.primary else Prefs.seed
    // En mode sombre l'en-tête est nettement plus sombre (comme l'ancienne app)
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    return if (dark) Brush.verticalGradient(listOf(lerp(p, Color.Black, 0.4f), lerp(p, Color.Black, 0.6f)))
    else Brush.verticalGradient(listOf(lerp(p, Color.White, 0.12f), lerp(p, Color.Black, 0.38f)))
}

/** Couleur d'un cours, stable pour une même matière (le préfixe CM / TD / TP est ignoré). */
private val courseColors = listOf(
    0xFF5B6B75, 0xFF8A9A4B, 0xFF4A8A5B, 0xFF3A78B0, 0xFF6A4BAF, 0xFF8C7236,
    0xFF2D8A80, 0xFFB0603E, 0xFF9A4A6A, 0xFF4E8FA6, 0xFF6F7F2E, 0xFF7B5EA8,
)

fun courseColor(name: String): Color {
    val key = name.replace(Regex("^(CM|TD|TP|PROJET|PROJ|DS|SAE)\\b\\.?\\s*"), "").trim().lowercase()
    return Color(courseColors[Math.floorMod(key.hashCode(), courseColors.size)])
}

/** Couleur d'accent de l'en-tête (celle du texte du jour sélectionné sur le cercle blanc). */
@Composable
fun accentColor(): Color = if (Prefs.dynamic && Build.VERSION.SDK_INT >= 31) MaterialTheme.colorScheme.primary else Prefs.seed
