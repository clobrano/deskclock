package com.clobrano.deskclock.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

object DeskColors {
    val Background = Color.Black
    val Clock = Color(0xFFE8EAED)
    val Primary = Color(0xFFDADCE0)
    val Secondary = Color(0xFF9AA0A6)
    val Dim = Color(0xFF5F6368)
    val Now = Color(0xFFFFB74D)
    val Next = Color(0xFF4DD0E1)
    val Overdue = Color(0xFFEF9A9A)
    val Divider = Color(0xFF2A2D31)
    // Night mode: low contrast on black, so the room stays dark.
    val NightClock = Color(0xFF4A4D52)
    val NightDate = Color(0xFF2E3034)
}

@Composable
fun DeskClockTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            background = DeskColors.Background,
            surface = Color(0xFF121212),
            primary = DeskColors.Next,
            onBackground = DeskColors.Primary,
            onSurface = DeskColors.Primary,
        ),
        content = content,
    )
}
