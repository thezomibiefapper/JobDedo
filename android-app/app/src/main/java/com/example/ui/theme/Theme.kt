package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val ExamHallShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Composable
fun ExamHallTheme(
    nightMode: Boolean,
    content: @Composable () -> Unit
) {
    val tokens = if (nightMode) NightDeskColors else DayPaperColors
    val colorScheme = if (nightMode) {
        darkColorScheme(
            primary = tokens.omr,
            onPrimary = Color.White,
            primaryContainer = tokens.surfaceSubtle,
            onPrimaryContainer = tokens.ink,
            secondary = tokens.verified,
            onSecondary = tokens.paper,
            tertiary = tokens.highlighter,
            background = tokens.paper,
            onBackground = tokens.ink,
            surface = tokens.paperElevated,
            onSurface = tokens.ink,
            surfaceVariant = tokens.surfaceSubtle,
            onSurfaceVariant = tokens.inkSoft,
            outline = tokens.ruleStrong,
            outlineVariant = tokens.rule,
            error = tokens.stampRed
        )
    } else {
        lightColorScheme(
            primary = tokens.omrDeep,
            onPrimary = Color.White,
            primaryContainer = tokens.surfaceSubtle,
            onPrimaryContainer = tokens.ink,
            secondary = tokens.verified,
            onSecondary = Color.White,
            tertiary = tokens.highlighter,
            background = tokens.paper,
            onBackground = tokens.ink,
            surface = tokens.paperElevated,
            onSurface = tokens.ink,
            surfaceVariant = tokens.surfaceSubtle,
            onSurfaceVariant = tokens.inkSoft,
            outline = tokens.ruleStrong,
            outlineVariant = tokens.rule,
            error = tokens.stampRed
        )
    }

    CompositionLocalProvider(LocalExamHallColors provides tokens) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = ExamHallTypography,
            shapes = ExamHallShapes,
            content = content
        )
    }
}
