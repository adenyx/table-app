package com.avramenko.tableapp.ui

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

/** Dynamic colours on Android 12+, the default Material 3 schemes otherwise. */
@Composable
fun TableAppTheme(content: @Composable () -> Unit) {
    val darkTheme = isSystemInDarkTheme()
    val colorScheme = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> darkColorScheme()
        else -> lightColorScheme()
    }

    MaterialTheme(colorScheme = colorScheme, content = content)
}

/** Fill and text colour of a selected (green) table cell. */
data class SelectedCellColors(val container: Color, val content: Color)

/**
 * Fixed greens, not theme colours: a selected cell stays green with any wallpaper-based palette.
 * Text contrast on the fill is 7:1 or better in both themes.
 */
@Composable
fun selectedCellColors(): SelectedCellColors =
    if (isSystemInDarkTheme()) {
        SelectedCellColors(container = Color(0xFF1B5E20), content = Color(0xFFE8F5E9))
    } else {
        SelectedCellColors(container = Color(0xFFC8E6C9), content = Color(0xFF0D3B12))
    }
