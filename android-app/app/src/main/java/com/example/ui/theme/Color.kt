package com.example.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

@Immutable
data class ExamHallColors(
    val paper: Color,          // Primary warm archival ivory canvas
    val paperElevated: Color,  // Crisp elevated ivory card / bar surface
    val surfaceSubtle: Color,  // Warm muted pill / chip well
    val ink: Color,            // Deep editorial charcoal ink
    val inkSoft: Color,        // Secondary slate ink copy
    val inkMuted: Color,       // Subtle metadata & hints
    val rule: Color,           // Hairline warm-stone divider
    val ruleStrong: Color,     // Soft crisp card / pill rim
    val dotGrid: Color,        // Whisper-light subtle texture
    val omr: Color,            // Editorial Crimson-Maroon signature accent (#981B2B)
    val omrDeep: Color,        // Deeper crimson pressed / CTA fill (#7B1422)
    val highlighter: Color,    // Warm amber-gold bell & highlight (#F3C144)
    val highlighterInk: Color, // Deep ink on amber highlight
    val verified: Color,       // Editorial emerald (#147A57)
    val stampRed: Color,       // Urgent crimson-flame (#B3242E)
    val amber: Color,          // Warm ochre (#9E5D08)
    val cobalt: Color,         // Deep sapphire (#2855B8)
    val iris: Color,           // Indigo syllabus accent (#5B42B5)
    val focus: Color,
    val shadow: Color,         // Soft ambient card shadow
    val isNight: Boolean
)

/**
 * Editorial Stationery & Crimson Press (Day):
 * Warm ivory paper (#F6F2EA), elevated crisp card sheets (#FCFBF8),
 * deep charcoal ink (#1A1B24), and signature Editorial Crimson (#981B2B).
 */
val DayPaperColors = ExamHallColors(
    paper = Color(0xFFF6F2EA),
    paperElevated = Color(0xFFFCFBF8),
    surfaceSubtle = Color(0xFFEFE9DE),
    ink = Color(0xFF1A1B24),
    inkSoft = Color(0xFF565763),
    inkMuted = Color(0xFF81818E),
    rule = Color(0xFFE5DDD0),
    ruleStrong = Color(0xFFD6CCBC),
    dotGrid = Color(0x081A1B24),
    omr = Color(0xFF981B2B),
    omrDeep = Color(0xFF7B1422),
    highlighter = Color(0xFFF3C144),
    highlighterInk = Color(0xFF1A1B24),
    verified = Color(0xFF147A57),
    stampRed = Color(0xFFB3242E),
    amber = Color(0xFF9E5D08),
    cobalt = Color(0xFF2855B8),
    iris = Color(0xFF5B42B5),
    focus = Color(0xFF981B2B),
    shadow = Color(0x1F1A1B24),
    isNight = false
)

/**
 * Night Desk Lamp (Dark):
 * Deep obsidian-ink study desk, elevated warm slate cards,
 * cream parchment ink, and luminous editorial crimson-rose accents.
 */
val NightDeskColors = ExamHallColors(
    paper = Color(0xFF111420),
    paperElevated = Color(0xFF191D2D),
    surfaceSubtle = Color(0xFF23283D),
    ink = Color(0xFFF4F0E8),
    inkSoft = Color(0xFFB8BBCB),
    inkMuted = Color(0xFF8388A0),
    rule = Color(0xFF2C324A),
    ruleStrong = Color(0xFF3E4666),
    dotGrid = Color(0x0CF4F0E8),
    omr = Color(0xFFE24A5C),
    omrDeep = Color(0xFFBA2D3E),
    highlighter = Color(0xFFF3C144),
    highlighterInk = Color(0xFF1A1B24),
    verified = Color(0xFF3FD09E),
    stampRed = Color(0xFFFF7A74),
    amber = Color(0xFFF3B844),
    cobalt = Color(0xFF7EA2FF),
    iris = Color(0xFFB19BFF),
    focus = Color(0xFFE24A5C),
    shadow = Color(0x6605070E),
    isNight = true
)

val LocalExamHallColors = staticCompositionLocalOf { DayPaperColors }
