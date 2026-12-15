package com.pianopro.app.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val Navy = Color(0xFF1B2A41)
val Gold = Color(0xFFC8963E)
val Ivory = Color(0xFFFAF8F3)
val OkGreen = Color(0xFF2E7D32)
val BadRed = Color(0xFFC62828)
val Amber = Color(0xFFEF8F00)

@Composable
fun PianoTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = lightColorScheme(
            primary = Navy, onPrimary = Color.White,
            secondary = Gold, onSecondary = Color.White,
            background = Ivory, surface = Color.White,
            surfaceVariant = Color(0xFFEFEBE2),
            primaryContainer = Color(0xFFDCE3EE), onPrimaryContainer = Navy,
            secondaryContainer = Color(0xFFF3E3C4), onSecondaryContainer = Color(0xFF4A3410),
        ),
        content = content,
    )
}

fun gradeColor(n: Double?): Color = when {
    n == null -> Color.Gray
    n >= 7 -> OkGreen
    n >= 5 -> Amber
    else -> BadRed
}

fun fmtGrade(n: Double): String {
    val s = if (n == Math.floor(n)) n.toInt().toString() else "%.2f".format(n).trimEnd('0').trimEnd(',', '.')
    return s.replace('.', ',')
}
