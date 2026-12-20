package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.DeadlineRowUi
import com.example.data.model.ExamOverlapEngine
import com.example.data.model.ExamSkillDomain
import com.example.data.model.FamilySummaryUi
import com.example.data.model.OverlapCandidateUi
import com.example.data.model.OverlapRadarMode
import com.example.data.model.StudentProfile
import com.example.ui.theme.DisplayFont
import com.example.ui.theme.LocalExamHallColors
import com.example.ui.theme.MonoFont

/**
 * Interactive Multi-Exam Syllabus Coverage & Overlap Panel.
 *
 * Supports two transparent, 100%-reconciled calculation modes:
 * 1. "My Studied Subjects": Computes exact personal readiness % per exam based on the subjects
 *    the student has marked as studied (sum(covered) + sum(missing) == 100%).
 * 2. "Compare 2 Exams": Computes exact normalized syllabus intersection between a selected
 *    target exam and every other exam (sum(shared) + sum(extra needed) == 100%).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OverlapRadarPanel(
    targetFamilyId: String,
    deadlines: List<DeadlineRowUi>,
    families: List<FamilySummaryUi>,
    profile: StudentProfile,
    studiedDomains: Set<ExamSkillDomain>,
    savedFamilyIds: Set<String>,
    onToggleStudiedDomain: (ExamSkillDomain) -> Unit,
    onApplyExamPreset: (String) -> Unit,
    onClearStudied: () -> Unit,
    onSelectTarget: (String) -> Unit,
    onOpenFamily: (String) -> Unit,
    onOpenNotice: (String) -> Unit,
    onToggleBookmark: (OverlapCandidateUi) -> Unit,
    onArmReminder: (ReminderSheetRequest) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalExamHallColors.current
    val borderCol = if (colors.isNight) colors.ruleStrong else colors.ink

    var radarMode by remember(studiedDomains.isNotEmpty()) {
        mutableStateOf(
            if (studiedDomains.isNotEmpty()) OverlapRadarMode.PERSONAL_COVERAGE
            else OverlapRadarMode.EXAM_COMPARISON
        )
    }
    var eligibleOnly by remember { mutableStateOf(false) }
    var presetMenuExpanded by remember { mutableStateOf(false) }
    var targetMenuExpanded by remember { mutableStateOf(false) }

    val targetChoices = remember(deadlines, families) {
        val famMap = families.associateBy { it.id }
        val ids = linkedSetOf<String>()
        deadlines
            .filter { !it.isSample && it.kind !in setOf("admit_card", "result", "answer_key") }
            .forEach { ids += it.familyId }
        listOf(
            "upsc-cse", "ssc-cgl", "ibps-po", "gate",
            "rrb-ntpc", "upsc-cds", "ugc-net", "uppsc", "ctet"
        ).forEach {
            if (famMap.containsKey(it)) ids += it
        }
        ids.mapNotNull { id ->
            famMap[id]?.let { f ->
                val short = f.name
                    .replace(Regex("\\s*\\([^)]*\\)"), "")
                    .replace("Recruitment", "", ignoreCase = true)
                    .replace("Examination", "", ignoreCase = true)
                    .replace("Civil Services", "CSE", ignoreCase = true)
                    .replace(Regex("\\s+"), " ")
                    .trim()
                id to short
            }
        }
    }

    val targetLabel = remember(targetFamilyId, targetChoices) {
        targetChoices.firstOrNull { it.first == targetFamilyId }?.second ?: targetFamilyId.uppercase()
    }

    val effectiveMode = if (radarMode == OverlapRadarMode.PERSONAL_COVERAGE && studiedDomains.isEmpty()) {
        OverlapRadarMode.EXAM_COMPARISON
    } else {
        radarMode
    }

    val candidates = remember(targetFamilyId, deadlines, families, profile, studiedDomains, effectiveMode, eligibleOnly) {
        ExamOverlapEngine.buildOverlapRadar(
            targetFamilyId = targetFamilyId,
            deadlines = deadlines,
            families = families,
            profile = profile,
            studiedDomains = studiedDomains,
            mode = effectiveMode,
            eligibleOnly = eligibleOnly,
            limit = 10
        )
    }

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Card A: What You're Studying (Interactive Subject Selector)
        PaperCard(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.MenuBook,
                        contentDescription = null,
                        tint = colors.iris,
                        modifier = Modifier.size(19.dp)
                    )
                    Column {
                        Text(
                            text = "MY PREPARATION INPUT",
                            fontFamily = MonoFont,
                            fontWeight = FontWeight.Bold,
                            fontSize = 10.sp,
                            letterSpacing = 0.7.sp,
                            color = colors.iris
                        )
                        Text(
                            text = "What I've Studied",
                            style = MaterialTheme.typography.titleLarge,
                            color = colors.ink
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier
                                .defaultMinSize(minHeight = 40.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(colors.surfaceSubtle)
                                .border(1.dp, colors.ruleStrong, RoundedCornerShape(8.dp))
                                .clickable { presetMenuExpanded = true }
                                .testTag("studied_prefill_dropdown")
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = "Pre-fill",
                                fontFamily = MonoFont,
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp,
                                color = colors.ink
                            )
                            Icon(
                                imageVector = Icons.Filled.ExpandMore,
                                contentDescription = "Pre-fill subjects from an exam",
                                tint = colors.inkSoft,
                                modifier = Modifier.size(16.dp)
                            )
                        }

                        DropdownMenu(
                            expanded = presetMenuExpanded,
                            onDismissRequest = { presetMenuExpanded = false }
                        ) {
                            targetChoices.take(10).forEach { (id, label) ->
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = "Load $label core subjects",
                                            style = MaterialTheme.typography.bodyMedium
                                        )
                                    },
                                    onClick = {
                                        presetMenuExpanded = false
                                        onApplyExamPreset(id)
                                        radarMode = OverlapRadarMode.PERSONAL_COVERAGE
                                    }
                                )
                            }
                        }
                    }

                    if (studiedDomains.isNotEmpty()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                            modifier = Modifier
                                .defaultMinSize(minHeight = 40.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .border(1.dp, colors.rule, RoundedCornerShape(8.dp))
                                .clickable { onClearStudied() }
                                .testTag("studied_clear_btn")
                                .padding(horizontal = 8.dp, vertical = 6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = "Clear studied subjects",
                                tint = colors.inkSoft,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = "Clear",
                                fontFamily = MonoFont,
                                fontSize = 11.sp,
                                color = colors.inkSoft
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(6.dp))
            Text(
                text = if (studiedDomains.isEmpty()) {
                    "Tap the subjects you've studied (or pre-fill from an exam) to calculate your exact readiness across every exam."
                } else {
                    "${studiedDomains.size} subject${if (studiedDomains.size == 1) "" else "s"} selected · tap to add or remove anytime."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = colors.inkSoft
            )

            Spacer(Modifier.height(10.dp))

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(7.dp),
                verticalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                ExamSkillDomain.entries.forEach { domain ->
                    val selected = domain in studiedDomains
                    val bg = if (selected) colors.verified.copy(alpha = 0.14f) else colors.paper
                    val border = if (selected) colors.verified else colors.ruleStrong
                    val textColor = if (selected) colors.verified else colors.ink

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        modifier = Modifier
                            .defaultMinSize(minHeight = 40.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(bg)
                            .border(1.25.dp, border, RoundedCornerShape(8.dp))
                            .clickable {
                                onToggleStudiedDomain(domain)
                                if (!selected) radarMode = OverlapRadarMode.PERSONAL_COVERAGE
                            }
                            .testTag("studied_domain_${domain.name}")
                            .padding(horizontal = 10.dp, vertical = 7.dp)
                    ) {
                        if (selected) {
                            Icon(
                                imageVector = Icons.Filled.Check,
                                contentDescription = null,
                                tint = colors.verified,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                        Text(
                            text = domain.shortLabel,
                            fontFamily = MonoFont,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            fontSize = 11.5.sp,
                            color = textColor
                        )
                    }
                }
            }
        }

        // Card B: Syllabus Coverage & Overlap Results (Exact Normalized Math)
        PaperCard(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Radar,
                        contentDescription = null,
                        tint = colors.omr,
                        modifier = Modifier.size(20.dp)
                    )
                    Column {
                        Text(
                            text = if (effectiveMode == OverlapRadarMode.PERSONAL_COVERAGE) {
                                "EXACT PERSONAL READINESS"
                            } else {
                                "1-PREP · EXAM OVERLAP"
                            },
                            fontFamily = MonoFont,
                            fontWeight = FontWeight.Bold,
                            fontSize = 10.sp,
                            letterSpacing = 0.7.sp,
                            color = colors.omr
                        )
                        Text(
                            text = if (effectiveMode == OverlapRadarMode.PERSONAL_COVERAGE) {
                                "Exams Matching Your Study"
                            } else {
                                "Syllabus Overlap Radar"
                            },
                            style = MaterialTheme.typography.titleLarge,
                            color = colors.ink
                        )
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            // Mode Switcher + Eligible Only Filter
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilterPaperTab(
                    label = "My Studied (${studiedDomains.size})",
                    selected = effectiveMode == OverlapRadarMode.PERSONAL_COVERAGE,
                    onClick = {
                        if (studiedDomains.isNotEmpty()) {
                            radarMode = OverlapRadarMode.PERSONAL_COVERAGE
                        }
                    },
                    modifier = Modifier.testTag("radar_mode_personal")
                )
                FilterPaperTab(
                    label = "Compare 2 Exams",
                    selected = effectiveMode == OverlapRadarMode.EXAM_COMPARISON,
                    onClick = { radarMode = OverlapRadarMode.EXAM_COMPARISON },
                    modifier = Modifier.testTag("radar_mode_compare")
                )
                if (profile.isConfigured) {
                    FilterPaperTab(
                        label = if (eligibleOnly) "Eligible Only ✓" else "All Exams",
                        selected = eligibleOnly,
                        onClick = { eligibleOnly = !eligibleOnly },
                        modifier = Modifier.testTag("radar_eligible_only_toggle")
                    )
                }
            }

            // Target Exam Dropdown (visible in Compare 2 Exams mode)
            if (effectiveMode == OverlapRadarMode.EXAM_COMPARISON) {
                Spacer(Modifier.height(10.dp))
                Box(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(colors.paper)
                            .border(1.25.dp, borderCol, RoundedCornerShape(10.dp))
                            .clickable { targetMenuExpanded = true }
                            .testTag("radar_target_dropdown")
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "BASE EXAM TO COMPARE AGAINST",
                                fontFamily = MonoFont,
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = colors.inkMuted
                            )
                            Text(
                                text = targetLabel,
                                style = MaterialTheme.typography.titleMedium,
                                color = colors.ink,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Icon(
                            imageVector = Icons.Filled.ExpandMore,
                            contentDescription = "Choose base exam",
                            tint = colors.ink
                        )
                    }

                    DropdownMenu(
                        expanded = targetMenuExpanded,
                        onDismissRequest = { targetMenuExpanded = false }
                    ) {
                        targetChoices.forEach { (id, label) ->
                            DropdownMenuItem(
                                text = { Text(label, style = MaterialTheme.typography.bodyMedium) },
                                onClick = {
                                    targetMenuExpanded = false
                                    onSelectTarget(id)
                                }
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(10.dp))
            Text(
                text = if (effectiveMode == OverlapRadarMode.PERSONAL_COVERAGE) {
                    "Exact 100% scale: ✓ Covered weights sum to your Readiness %; + Remaining weights equal 100 − Readiness %."
                } else {
                    "Exact 100% scale: ✓ Shared minimum weights with $targetLabel sum to Match %; + Extra weights make up the rest."
                },
                fontFamily = MonoFont,
                fontSize = 10.5.sp,
                color = colors.inkMuted
            )

            Spacer(Modifier.height(12.dp))
            PerforatedDivider()
            Spacer(Modifier.height(12.dp))

            if (candidates.isEmpty()) {
                Text(
                    text = if (eligibleOnly) {
                        "No eligible exams match your current subjects. Turn off 'Eligible Only' or add more studied subjects above."
                    } else {
                        "Select at least 1 subject above or choose a base exam to view syllabus matches."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.inkSoft
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    candidates.forEach { cand ->
                        OverlapCandidateRow(
                            candidate = cand,
                            isBookmarked = cand.familyId in savedFamilyIds,
                            borderColor = borderCol,
                            onOpen = {
                                if (!cand.slug.isNullOrBlank()) onOpenNotice(cand.slug)
                                else onOpenFamily(cand.familyId)
                            },
                            onToggleBookmark = { onToggleBookmark(cand) },
                            onArmAlert = if (cand.eventDateIso != null && cand.daysLeft != null && cand.daysLeft > 0) {
                                {
                                    onArmReminder(
                                        ReminderSheetRequest(
                                            familyId = cand.familyId,
                                            noticeId = cand.noticeId,
                                            title = cand.familyName,
                                            stageLabel = cand.stageLabel,
                                            targetDateIso = cand.eventDateIso,
                                            initialDaysBefore = minOf(10, cand.daysLeft)
                                        )
                                    )
                                }
                            } else null
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OverlapCandidateRow(
    candidate: OverlapCandidateUi,
    isBookmarked: Boolean,
    borderColor: androidx.compose.ui.graphics.Color,
    onOpen: () -> Unit,
    onToggleBookmark: () -> Unit,
    onArmAlert: (() -> Unit)?
) {
    val colors = LocalExamHallColors.current
    val fillFraction = (candidate.overlapPercent / 100f).coerceIn(0.04f, 1f)
    val accent = when {
        candidate.overlapPercent >= 70 -> colors.verified
        candidate.overlapPercent >= 45 -> colors.iris
        else -> colors.amber
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(colors.paper)
            .border(1.25.dp, borderColor, RoundedCornerShape(10.dp))
            .clickable(onClick = onOpen)
            .testTag("radar_card_${candidate.familyId}")
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(9.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            RoleEmblemBadge(
                archetype = candidate.archetype,
                size = 40.dp,
                familyId = candidate.familyId,
                title = candidate.familyName
            )
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = candidate.familyName,
                    fontFamily = DisplayFont,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 16.sp,
                    color = colors.ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val subLine = buildString {
                    if (candidate.daysLeft != null) append("${candidate.daysLeft}d left")
                    else append(candidate.orgAbbr)
                    append(" · ")
                    append(candidate.eligibilitySummary)
                }
                Text(
                    text = subLine,
                    fontFamily = MonoFont,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (candidate.isEligible) colors.verified else colors.stampRed,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(Modifier.width(8.dp))
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = "${candidate.overlapPercent}%",
                    fontFamily = DisplayFont,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 24.sp,
                    lineHeight = 24.sp,
                    color = accent
                )
                Text(
                    text = if (candidate.isPersonalMode) "READY" else "OVERLAP",
                    fontFamily = MonoFont,
                    fontWeight = FontWeight.Bold,
                    fontSize = 8.5.sp,
                    letterSpacing = 0.5.sp,
                    color = colors.inkMuted
                )
            }
        }

        // Exact proportional progress bar (covered % vs remaining %)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(7.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(colors.rule)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(fillFraction)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(999.dp))
                    .background(accent)
            )
        }

        // Full additive breakdown: every covered & gap domain shown with exact %
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            candidate.coveredBreakdown.forEach { item ->
                Text(
                    text = "✓ ${item.label} ${item.weightPercent}%",
                    fontFamily = MonoFont,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.verified,
                    modifier = Modifier
                        .clip(RoundedCornerShape(5.dp))
                        .background(colors.verified.copy(alpha = 0.11f))
                        .padding(horizontal = 6.dp, vertical = 3.dp)
                )
            }
            candidate.gapBreakdown.forEach { gap ->
                Text(
                    text = "+ ${gap.label} ${gap.weightPercent}%",
                    fontFamily = MonoFont,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium,
                    color = colors.inkSoft,
                    modifier = Modifier
                        .clip(RoundedCornerShape(5.dp))
                        .background(colors.surfaceSubtle)
                        .border(0.8.dp, colors.rule, RoundedCornerShape(5.dp))
                        .padding(horizontal = 6.dp, vertical = 3.dp)
                )
            }
        }

        // Action strip with >= 48dp accessible touch height
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier
                    .defaultMinSize(minHeight = 40.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (isBookmarked) colors.omr.copy(alpha = 0.14f) else colors.surfaceSubtle)
                    .border(1.dp, if (isBookmarked) colors.omr else colors.ruleStrong, RoundedCornerShape(8.dp))
                    .clickable(onClick = onToggleBookmark)
                    .testTag("radar_bookmark_${candidate.familyId}")
                    .padding(horizontal = 10.dp, vertical = 6.dp)
            ) {
                Icon(
                    imageVector = if (isBookmarked) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder,
                    contentDescription = if (isBookmarked) "Remove bookmark" else "Bookmark exam",
                    tint = if (isBookmarked) colors.omr else colors.ink,
                    modifier = Modifier.size(15.dp)
                )
                Text(
                    text = if (isBookmarked) "Saved" else "Bookmark",
                    fontFamily = MonoFont,
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.sp,
                    color = if (isBookmarked) colors.omr else colors.ink
                )
            }

            if (onArmAlert != null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier
                        .defaultMinSize(minHeight = 40.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(colors.omr.copy(alpha = 0.12f))
                        .border(1.dp, colors.omr, RoundedCornerShape(8.dp))
                        .clickable(onClick = onArmAlert)
                        .testTag("radar_alert_${candidate.familyId}")
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.NotificationsActive,
                        contentDescription = "Set reminder",
                        tint = colors.omr,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = "Alert",
                        fontFamily = MonoFont,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                        color = colors.omr
                    )
                }
            }

            Spacer(Modifier.weight(1f))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp),
                modifier = Modifier.padding(horizontal = 4.dp)
            ) {
                Text(
                    text = "Details",
                    fontFamily = MonoFont,
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.sp,
                    color = colors.inkSoft
                )
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = null,
                    tint = colors.inkSoft,
                    modifier = Modifier.size(13.dp)
                )
            }
        }
    }
}

/**
 * Compact "Same Prep Unlocks" strip embedded inside NoticeDetailScreen & ExamHubScreen.
 */
@Composable
fun InlineOverlapStrip(
    overlaps: List<OverlapCandidateUi>,
    onOpenFamily: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    if (overlaps.isEmpty()) return
    val colors = LocalExamHallColors.current
    val borderCol = if (colors.isNight) colors.ruleStrong else colors.ink

    PaperCard(
        modifier = modifier,
        contentPadding = PaddingValues(14.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(Icons.Filled.Radar, contentDescription = null, tint = colors.omr, modifier = Modifier.size(16.dp))
            Text(
                text = if (overlaps.first().isPersonalMode) "EXAMS MATCHING YOUR STUDY" else "SAME PREP UNLOCKS",
                fontFamily = MonoFont,
                fontWeight = FontWeight.Bold,
                fontSize = 10.5.sp,
                letterSpacing = 0.7.sp,
                color = colors.omr
            )
        }
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            overlaps.take(3).forEach { cand ->
                Column(
                    modifier = Modifier
                        .width(176.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(colors.paper)
                        .border(1.2.dp, borderCol, RoundedCornerShape(10.dp))
                        .clickable { onOpenFamily(cand.familyId) }
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (cand.isPersonalMode) "${cand.overlapPercent}% ready" else "${cand.overlapPercent}% match",
                            fontFamily = MonoFont,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp,
                            color = colors.verified
                        )
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = null,
                            tint = colors.inkSoft,
                            modifier = Modifier.size(13.dp)
                        )
                    }
                    Text(
                        text = cand.familyName,
                        fontFamily = DisplayFont,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        color = colors.ink,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = cand.sharedDomains.take(2).joinToString(" · ").ifBlank { cand.orgAbbr },
                        fontFamily = MonoFont,
                        fontSize = 10.sp,
                        color = colors.inkSoft,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
