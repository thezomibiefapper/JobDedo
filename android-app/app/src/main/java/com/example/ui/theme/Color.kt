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
    paper = Color(0xFFF8FAFC),
    paperElevated = Color(0xFFFFFFFF),
    surfaceSubtle = Color(0xFFF1F5F9),
    ink = Color(0xFF0F172A),
    inkSoft = Color(0xFF334155),
    inkMuted = Color(0xFF64748B),
    rule = Color(0xFFE2E8F0),
    ruleStrong = Color(0xFFCBD5E1),
    dotGrid = Color(0x080F172A),
    omr = Color(0xFF2563EB),
    omrDeep = Color(0xFF1D4ED8),
    highlighter = Color(0xFFFACC15),
    highlighterInk = Color(0xFF0F172A),
    verified = Color(0xFF059669),
    stampRed = Color(0xFFE11D48),
    amber = Color(0xFFD97706),
    cobalt = Color(0xFF2563EB),
    iris = Color(0xFF7C3AED),
    focus = Color(0xFF2563EB),
    shadow = Color(0x140F172A),
    isNight = false
)

/**
 * Night Desk Lamp (Dark):
 * Deep obsidian-ink study desk, elevated warm slate cards,
 * cream parchment ink, and luminous editorial crimson-rose accents.
 */
val NightDeskColors = ExamHallColors(
    paper = Color(0xFF0B1120),
    paperElevated = Color(0xFF111827),
    surfaceSubtle = Color(0xFF1E293B),
    ink = Color(0xFFF8FAFC),
    inkSoft = Color(0xFFCBD5E1),
    inkMuted = Color(0xFF94A3B8),
    rule = Color(0xFF1E293B),
    ruleStrong = Color(0xFF334155),
    dotGrid = Color(0x0CF8FAFC),
    omr = Color(0xFF60A5FA),
    omrDeep = Color(0xFF3B82F6),
    highlighter = Color(0xFFFACC15),
    highlighterInk = Color(0xFF0F172A),
    verified = Color(0xFF34D399),
    stampRed = Color(0xFFFB7185),
    amber = Color(0xFFFBBF24),
    cobalt = Color(0xFF60A5FA),
    iris = Color(0xFFA78BFA),
    focus = Color(0xFF60A5FA),
    shadow = Color(0x6605070E),
    isNight = true
)

val LocalExamHallColors = staticCompositionLocalOf { DayPaperColors }
