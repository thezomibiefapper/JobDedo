package com.example.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.ingest.ExamNormalizer
import com.example.data.model.DeadlineRowUi
import com.example.data.model.EligibilityStatus
import com.example.data.model.ExamIntelligenceCatalog
import com.example.data.model.ExamOverlapEngine
import com.example.data.model.FamilySummaryUi
import com.example.data.model.NoticeListItemUi
import com.example.data.model.SectorTaxonomy
import com.example.data.model.StudentProfile
import com.example.data.model.TickerItemUi
import com.example.notify.IcsExporter
import com.example.ui.components.ExamSheetTarget
import com.example.ui.components.FilterPaperTab
import com.example.ui.components.InkPrimaryButton
import com.example.ui.components.InkSecondaryButton
import com.example.ui.components.LivelyMascotPortrait
import com.example.ui.components.rememberSystemMotionEnabled
import com.example.ui.components.InteractiveOmrBubbleStrip
import com.example.ui.components.PaperCard
import com.example.ui.components.PencilScrollProgress
import com.example.ui.components.PerforatedDivider
import com.example.ui.components.ReminderSheetRequest
import com.example.ui.components.RoleEmblemBadge
import com.example.ui.components.SearchableStateDropdown
import com.example.ui.theme.BodyFont
import com.example.ui.theme.DisplayFont
import com.example.ui.theme.EditorialSerifFont
import com.example.ui.theme.LocalExamHallColors
import com.example.ui.theme.MonoFont

private val YEAR_REGEX = Regex("\\b(202[5-9]|203\\d)\\b")

/**
 * Clean, unambiguous display title for the main countdown board.
 */
private fun conciseDisplayName(row: DeadlineRowUi): String {
    val t = row.title
    return when {
        t.contains("Grade 'A'", ignoreCase = true) -> "RBI Grade 'A' (DR) 2026"
        t.contains("Rajbhasha Adhikari", ignoreCase = true) -> "SBI Rajbhasha Adhikari 2026"
        t.contains("Circle Defence", ignoreCase = true) || t.contains("CDBA", ignoreCase = true) -> "SBI Defence Advisor SCO 2026"
        t.contains("Officer Scale", ignoreCase = true) -> "IBPS RRB Officer Scale 2026"
        t.contains("Office Assistant", ignoreCase = true) -> "IBPS RRB Office Asst. 2027"
        t.contains("CSA-XVI", ignoreCase = true) -> "IBPS Clerk Mains 2026"
        t.contains("NDA", ignoreCase = true) && t.contains("(I)", ignoreCase = true) -> "UPSC NDA & NA (I) 2027"
        t.contains("NDA", ignoreCase = true) && t.contains("(II)", ignoreCase = true) -> "UPSC NDA & NA (II) 2027"
        t.contains("CDS", ignoreCase = true) && (t.contains("CDS I)", ignoreCase = true) || t.contains("(I)", ignoreCase = true)) -> "UPSC CDS (I) 2027"
        t.contains("CDS", ignoreCase = true) && (t.contains("CDS II)", ignoreCase = true) || t.contains("(II)", ignoreCase = true)) -> "UPSC CDS (II) 2027"
        t.contains("UGC NET", ignoreCase = true) -> "UGC NET Dec 2026"
        t.contains("GATE 2027", ignoreCase = true) -> "GATE 2027 (IITM)"
        t.contains("JEE (Main)", ignoreCase = true) -> "JEE Main 2027"
        else -> {
            val specific = ExamNormalizer.specificExamDisplayName(
                familyId = row.familyId,
                familyName = row.familyName,
                title = row.title,
                orgAbbr = row.orgAbbr
            )
            val cleanFamily = specific
                .replace(Regex("\\s*\\([^)]*\\)"), "")
                .replace("Recruitment", "", ignoreCase = true)
                .replace("Examination", "", ignoreCase = true)
                .replace("Civil Services", "CSE", ignoreCase = true)
                .replace(Regex("\\s+"), " ")
                .trim()
                .ifBlank { row.orgAbbr }
            val year = YEAR_REGEX.find(t)?.value
            if (year != null && !cleanFamily.contains(year)) "$cleanFamily $year" else cleanFamily
        }
    }
}

private fun quietStageLabel(stage: String): String = when (stage) {
    "application_end" -> "Apply closes"
    "application_start" -> "Apply opens"
    "exam" -> "Exam"
    "notification" -> "Notice"
    "correction_end" -> "Correction"
    "interview" -> "Interview"
    "counselling" -> "Counselling"
    else -> stage.replace('_', ' ').replaceFirstChar { it.uppercase() }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun BoardScreen(
    deadlines: List<DeadlineRowUi>,
    recentNotices: List<NoticeListItemUi>,
    families: List<FamilySummaryUi>,
    tickerItems: List<TickerItemUi>,
    studentProfile: StudentProfile,
    primaryTargetFamilyId: String?,
    savedNoticeIds: Set<String>,
    savedFamilyIds: Set<String>,
    eligibleOnly: Boolean,
    selectedCategory: String,
    selectedSector: String?,
    selectedStateCode: String?,
    selectedQualification: String?,
    selectedApplicationMode: String?,
    isScanning: Boolean,
    scanProgressMessage: String?,
    onSelectCategory: (String) -> Unit,
    onSelectSector: (String?) -> Unit,
    onSelectStateCode: (String?) -> Unit,
    onSelectQualification: (String?) -> Unit,
    onSelectApplicationMode: (String?) -> Unit,
    onResetFilters: () -> Unit,
    onToggleEligibleOnly: () -> Unit,
    onToggleBookmark: (DeadlineRowUi) -> Unit,
    onRunLiveScan: () -> Unit,
    onOpenSearch: () -> Unit,
    onOpenTools: () -> Unit,
    onOpenAskAi: () -> Unit = {},
    onOpenNewsFeed: () -> Unit = {},
    onOpenFamily: (String) -> Unit,
    onOpenNotice: (String) -> Unit,
    onOpenReminderSheet: (ReminderSheetRequest) -> Unit,
    onOpenEligibilitySheet: (ExamSheetTarget) -> Unit,
    onOpenSyllabusSheet: (ExamSheetTarget) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalExamHallColors.current
    val context = LocalContext.current
    val listState = rememberLazyListState()
    var filterSheetOpen by remember { mutableStateOf(false) }

    // Keep board strictly focused on genuine Jobs & Exams (zero Admit Cards, zero Results, zero Samples)
    val jobsAndExamsOnly = remember(deadlines) {
        deadlines
            .filter { d ->
                !d.isSample &&
                    d.kind !in setOf("admit_card", "result", "answer_key") &&
                    d.stage !in setOf("admit_card", "result", "answer_key")
            }
            .groupBy { it.noticeId }
            .values
            .mapNotNull { list -> list.minByOrNull { it.daysLeft } }
            .sortedBy { it.daysLeft }
    }

    val normalizedCategory = if (selectedCategory in setOf("all", "exam", "job")) selectedCategory else "all"

    val activeFilterCount = listOfNotNull(
        selectedQualification,
        selectedSector,
        selectedStateCode,
        selectedApplicationMode
    ).size
    val hasAnyFilter = normalizedCategory != "all" || activeFilterCount > 0 || eligibleOnly

    val filteredDeadlines = remember(
        jobsAndExamsOnly,
        normalizedCategory,
        selectedSector,
        selectedStateCode,
        selectedQualification,
        selectedApplicationMode,
        eligibleOnly,
        studentProfile
    ) {
        jobsAndExamsOnly.filter { d ->
            val catOk = when (normalizedCategory) {
                "exam" -> d.kind == "exam"
                "job" -> d.kind == "job"
                else -> true
            }
            val sectorOk = selectedSector == null || d.sector.equals(selectedSector, ignoreCase = true)
            val stateOk = selectedStateCode == null || d.stateCode.equals(selectedStateCode, ignoreCase = true)
            val qualOk = if (selectedQualification == null) true else {
                val intel = ExamIntelligenceCatalog.get(d.familyId, d.title)
                val combinedQual = listOfNotNull(
                    d.qualification,
                    intel.eligibility.minQualification.shortLabel
                ).joinToString(" ")
                ExamNormalizer.qualificationMatches(combinedQual, selectedQualification)
            }
            val modeOk = when (selectedApplicationMode) {
                "offline" -> d.applicationMode == "offline" || d.applicationMode == "walkin"
                "online" -> d.applicationMode == null || d.applicationMode == "online"
                else -> true
            }
            val eligOk = if (!eligibleOnly || !studentProfile.isConfigured) true else {
                val intel = ExamIntelligenceCatalog.get(d.familyId, d.title)
                ExamIntelligenceCatalog.evaluateEligibility(studentProfile, intel).status == EligibilityStatus.ELIGIBLE
            }
            catOk && sectorOk && stateOk && qualOk && modeOk && eligOk
        }
    }

    val borderCol = if (colors.isNight) colors.ruleStrong else colors.ink

    Box(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 18.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.fillMaxSize()
        ) {
            // 1. Editorial Hero with Crimson Brush-Underlined "before" + Etched Briefcase Art
            item(key = "hero") {
                val heroText = remember {
                    buildAnnotatedString {
                        append("Know ")
                        withStyle(
                            SpanStyle(
                                fontFamily = EditorialSerifFont,
                                fontStyle = FontStyle.Italic,
                                fontWeight = FontWeight.Normal
                            )
                        ) {
                            append("before")
                        }
                        append("\nit closes.")
                    }
                }
                var textLayout by remember { mutableStateOf<TextLayoutResult?>(null) }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 720.dp),
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 8.dp, bottom = 10.dp)
                    ) {
                        Text(
                            text = heroText,
                            style = MaterialTheme.typography.displayMedium,
                            fontSize = 35.sp,
                            lineHeight = 39.sp,
                            color = colors.ink,
                            onTextLayout = { textLayout = it },
                            modifier = Modifier.drawBehind {
                                val layout = textLayout ?: return@drawBehind
                                val startBox = layout.getBoundingBox(5)
                                val endBox = layout.getBoundingBox(10)
                                val yBase = maxOf(startBox.bottom, endBox.bottom) - 1.dp.toPx()
                                val strokePath = Path().apply {
                                    moveTo(startBox.left - 2.dp.toPx(), yBase + 2.dp.toPx())
                                    quadraticTo(
                                        (startBox.left + endBox.right) * 0.5f,
                                        yBase - 2.5.dp.toPx(),
                                        endBox.right + 3.dp.toPx(),
                                        yBase + 1.5.dp.toPx()
                                    )
                                }
                                drawPath(
                                    path = strokePath,
                                    color = colors.omr,
                                    style = Stroke(
                                        width = 2.6.dp.toPx(),
                                        cap = StrokeCap.Round
                                    )
                                )
                            }
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "Get timely job updates, always.",
                            fontFamily = BodyFont,
                            fontSize = 14.sp,
                            color = colors.inkSoft
                        )
                    }

                    LivelyMascotPortrait(
                        width = 148.dp,
                        animate = rememberSystemMotionEnabled()
                    )
                }
            }

            // 2. Single-Row Pill Filter Controls: All · Exams · Jobs · Eligibility · Filters
            item(key = "controls") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 720.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        listOf("all" to "All", "exam" to "Exams", "job" to "Jobs").forEach { (key, label) ->
                            FilterPaperTab(
                                label = label,
                                selected = normalizedCategory == key,
                                onClick = { onSelectCategory(key) },
                                modifier = Modifier.testTag("filter_tab_$key")
                            )
                        }

                        val eligActive = eligibleOnly && studentProfile.isConfigured
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .defaultMinSize(minHeight = 38.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .background(if (eligActive) colors.verified else colors.paperElevated)
                                .border(
                                    width = 1.dp,
                                    color = if (eligActive) colors.verified else colors.ruleStrong,
                                    shape = RoundedCornerShape(999.dp)
                                )
                                .clickable {
                                    if (studentProfile.isConfigured) onToggleEligibleOnly()
                                    else onOpenTools()
                                }
                                .testTag("board_profile_eligibility_bar")
                                .padding(horizontal = 15.dp, vertical = 7.dp)
                        ) {
                            Text(
                                text = if (studentProfile.isConfigured && eligActive) "Eligible ✓" else "Eligibility",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = if (eligActive) FontWeight.Bold else FontWeight.Medium,
                                fontSize = 13.sp,
                                color = if (eligActive) Color.White else colors.ink
                            )
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            modifier = Modifier
                                .defaultMinSize(minHeight = 38.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .background(
                                    if (activeFilterCount > 0) colors.highlighter
                                    else colors.paperElevated
                                )
                                .border(
                                    width = 1.dp,
                                    color = if (activeFilterCount > 0) colors.ink else colors.ruleStrong,
                                    shape = RoundedCornerShape(999.dp)
                                )
                                .clickable { filterSheetOpen = true }
                                .testTag("board_open_filters_sheet")
                                .padding(horizontal = 14.dp, vertical = 7.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Tune,
                                contentDescription = "Filter by qualification, sector, or state",
                                tint = if (activeFilterCount > 0) colors.highlighterInk else colors.ink,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = if (activeFilterCount > 0) "Filters ($activeFilterCount)" else "Filters",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Medium,
                                fontSize = 13.sp,
                                color = if (activeFilterCount > 0) colors.highlighterInk else colors.ink
                            )
                        }

                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .defaultMinSize(minHeight = 38.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .background(colors.iris.copy(alpha = 0.14f))
                                .border(1.dp, colors.iris, RoundedCornerShape(999.dp))
                                .clickable { onOpenAskAi() }
                                .testTag("board_open_ask_ai")
                                .padding(horizontal = 14.dp, vertical = 7.dp)
                        ) {
                            Text(
                                text = "Ask AI",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                color = colors.iris
                            )
                        }

                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .defaultMinSize(minHeight = 38.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .background(colors.paperElevated)
                                .border(1.dp, colors.ruleStrong, RoundedCornerShape(999.dp))
                                .clickable { onOpenNewsFeed() }
                                .testTag("board_open_news_feed")
                                .padding(horizontal = 14.dp, vertical = 7.dp)
                        ) {
                            Text(
                                text = "News Feed",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Medium,
                                fontSize = 13.sp,
                                color = colors.ink
                            )
                        }
                    }

                    if (activeFilterCount > 0) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            selectedQualification?.let { qCode ->
                                val qLabel = SectorTaxonomy.QUALIFICATIONS.firstOrNull { it.code == qCode }?.label ?: qCode
                                RemovableFilterPill(label = qLabel, onRemove = { onSelectQualification(null) })
                            }
                            selectedSector?.let { sCode ->
                                RemovableFilterPill(label = SectorTaxonomy.sectorLabel(sCode), onRemove = { onSelectSector(null) })
                            }
                            selectedStateCode?.let { stCode ->
                                RemovableFilterPill(label = SectorTaxonomy.stateName(stCode) ?: stCode, onRemove = { onSelectStateCode(null) })
                            }
                            selectedApplicationMode?.let { mCode ->
                                val mLabel = SectorTaxonomy.APPLICATION_MODES.firstOrNull { it.code == mCode }?.label ?: mCode
                                RemovableFilterPill(label = mLabel, onRemove = { onSelectApplicationMode(null) })
                            }
                            Text(
                                text = "Clear",
                                fontFamily = MonoFont,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = colors.omr,
                                modifier = Modifier
                                    .clickable(onClick = onResetFilters)
                                    .padding(horizontal = 6.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }

            // 3. Elevated Exam Hall Tactile Countdown Cards
            if (filteredDeadlines.isEmpty()) {
                item(key = "empty_deadlines") {
                    PaperCard(modifier = Modifier.fillMaxWidth().widthIn(max = 720.dp)) {
                        Text(
                            text = "No verified jobs or exams match these filters.",
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.ink
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Reset filters or use Search to jump straight to any of the 127 boards.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.inkSoft
                        )
                        if (hasAnyFilter) {
                            Spacer(Modifier.height(12.dp))
                            InkSecondaryButton(
                                onClick = onResetFilters,
                                modifier = Modifier.testTag("empty_state_reset_filters")
                            ) {
                                Text("Reset filters", style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }
                }
            } else {
                items(filteredDeadlines, key = { it.dateId }) { row ->
                    val isBookmarked = row.noticeId in savedNoticeIds || row.familyId in savedFamilyIds
                    ExamHallCountdownCard(
                        row = row,
                        isBookmarked = isBookmarked,
                        studentProfile = studentProfile,
                        primaryTargetFamilyId = primaryTargetFamilyId,
                        onOpenDetail = { onOpenNotice(row.slug) },
                        onToggleBookmark = { onToggleBookmark(row) },
                        onSyncCalendar = { IcsExporter.openAddToAndroidCalendar(context, row) },
                        onArmReminder = { pickedDays ->
                            onOpenReminderSheet(
                                ReminderSheetRequest(
                                    familyId = row.familyId,
                                    noticeId = row.noticeId,
                                    title = conciseDisplayName(row),
                                    stageLabel = quietStageLabel(row.stage),
                                    targetDateIso = row.eventDateIso,
                                    initialDaysBefore = pickedDays
                                )
                            )
                        }
                    )
                }
            }

            // 4. Unobtrusive Play Store Non-Affiliation Footer
            item(key = "disclaimer") {
                Text(
                    text = "Official calendar schedules & live public feeds · Not affiliated with any government body.",
                    fontFamily = MonoFont,
                    fontSize = 10.sp,
                    color = colors.inkMuted,
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 720.dp)
                        .padding(top = 6.dp, bottom = 4.dp)
                )
            }
        }

        PencilScrollProgress(
            listState = listState,
            modifier = Modifier.align(Alignment.CenterStart)
        )
    }

    // Slide-Up Filter Sheet (Qualification · 11 Sectors · All 36 States/UTs)
    if (filterSheetOpen) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { filterSheetOpen = false },
            sheetState = sheetState,
            containerColor = colors.paperElevated,
            contentColor = colors.ink,
            shape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 8.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Filter Jobs & Exams",
                        style = MaterialTheme.typography.titleLarge,
                        color = colors.ink
                    )
                    if (activeFilterCount > 0) {
                        Text(
                            text = "Reset all",
                            fontFamily = MonoFont,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = colors.omr,
                            modifier = Modifier
                                .clickable {
                                    onSelectQualification(null)
                                    onSelectSector(null)
                                    onSelectStateCode(null)
                                    onSelectApplicationMode(null)
                                }
                                .padding(6.dp)
                        )
                    } else {
                        IconButton(onClick = { filterSheetOpen = false }) {
                            Icon(Icons.Filled.Close, contentDescription = "Close filters", tint = colors.inkSoft)
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "QUALIFICATION",
                        fontFamily = MonoFont,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                        letterSpacing = 0.8.sp,
                        color = colors.inkMuted
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                        verticalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        SheetChoiceChip(
                            label = "Any",
                            selected = selectedQualification == null,
                            onClick = { onSelectQualification(null) }
                        )
                        SectorTaxonomy.QUALIFICATIONS.forEach { qOpt ->
                            SheetChoiceChip(
                                label = qOpt.label,
                                selected = selectedQualification == qOpt.code,
                                onClick = {
                                    onSelectQualification(if (selectedQualification == qOpt.code) null else qOpt.code)
                                }
                            )
                        }
                    }
                }

                HorizontalDivider(thickness = 1.dp, color = colors.rule)

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "SECTOR",
                        fontFamily = MonoFont,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                        letterSpacing = 0.8.sp,
                        color = colors.inkMuted
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                        verticalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        SheetChoiceChip(
                            label = "All Sectors",
                            selected = selectedSector == null,
                            onClick = { onSelectSector(null) }
                        )
                        SectorTaxonomy.SECTORS.forEach { sec ->
                            SheetChoiceChip(
                                label = sec.label,
                                selected = selectedSector == sec.code,
                                onClick = {
                                    onSelectSector(if (selectedSector == sec.code) null else sec.code)
                                }
                            )
                        }
                    }
                }

                HorizontalDivider(thickness = 1.dp, color = colors.rule)

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "STATE / UNION TERRITORY (36)",
                        fontFamily = MonoFont,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                        letterSpacing = 0.8.sp,
                        color = colors.inkMuted
                    )
                    SearchableStateDropdown(
                        selectedStateCode = selectedStateCode,
                        onSelectStateCode = onSelectStateCode,
                        placeholder = "All India (search 36 states & UTs)",
                        testTagPrefix = "board_filter_state"
                    )
                }

                HorizontalDivider(thickness = 1.dp, color = colors.rule)

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "APPLICATION MODE",
                        fontFamily = MonoFont,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                        letterSpacing = 0.8.sp,
                        color = colors.inkMuted
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                        verticalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        SheetChoiceChip(
                            label = "All Modes",
                            selected = selectedApplicationMode == null,
                            onClick = { onSelectApplicationMode(null) }
                        )
                        SectorTaxonomy.APPLICATION_MODES.forEach { modeOpt ->
                            SheetChoiceChip(
                                label = modeOpt.label,
                                selected = selectedApplicationMode == modeOpt.code,
                                onClick = {
                                    onSelectApplicationMode(
                                        if (selectedApplicationMode == modeOpt.code) null else modeOpt.code
                                    )
                                }
                            )
                        }
                    }
                }

                Spacer(Modifier.height(4.dp))
                InkPrimaryButton(onClick = { filterSheetOpen = false }) {
                    Text(
                        text = "Show ${filteredDeadlines.size} result${if (filteredDeadlines.size == 1) "" else "s"}",
                        style = MaterialTheme.typography.labelLarge
                    )
                }
                Spacer(Modifier.height(10.dp))
            }
        }
    }
}

/**
 * JobDedo suited office mascot framed cleanly inside a warm-blush editorial arch portrait
 * so his suit & briefcase anchor to the frame edge with zero floating cutout appearance.
 */
@Composable
private fun HeroOfficeFrogIllustration(modifier: Modifier = Modifier) {
    val colors = LocalExamHallColors.current
    val archShape = RoundedCornerShape(
        topStart = 56.dp,
        topEnd = 56.dp,
        bottomStart = 20.dp,
        bottomEnd = 20.dp
    )
    val infiniteTransition = rememberInfiniteTransition(label = "pepe_living")
    val swayX by infiniteTransition.animateFloat(
        initialValue = -1.5f,
        targetValue = 2.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 4800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pepe_sway_x"
    )
    val bobY by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = -1.8f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pepe_bob_y"
    )
    Box(
        contentAlignment = Alignment.BottomCenter,
        modifier = modifier
            .clip(archShape)
            .background(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        colors.paperElevated,
                        colors.omr.copy(alpha = if (colors.isNight) 0.22f else 0.11f)
                    )
                )
            )
            .border(1.dp, colors.ruleStrong, archShape)
            .padding(start = 6.dp, end = 6.dp, top = 8.dp)
    ) {
        Image(
            painter = painterResource(id = R.drawable.img_jobdedo_mascot),
            contentDescription = "JobDedo suited office mascot",
            contentScale = ContentScale.Fit,
            alignment = Alignment.BottomCenter,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    translationX = swayX.dp.toPx()
                    translationY = bobY.dp.toPx()
                }
        )
    }
}

/**
 * Refined Editorial Countdown Card:
 * - Framed square Role Emblem on left
 * - Crisp title + Calendar date + optional Eligible badge
 * - Hairline vertical divider + bold Crimson Countdown numeral on right
 * - Hairline horizontal rule + sleek signal dots, Remind pill, & Bookmark icon
 */
@Composable
private fun ExamHallCountdownCard(
    row: DeadlineRowUi,
    isBookmarked: Boolean,
    studentProfile: StudentProfile,
    primaryTargetFamilyId: String?,
    onOpenDetail: () -> Unit,
    onToggleBookmark: () -> Unit,
    onSyncCalendar: () -> Unit,
    onArmReminder: (Int) -> Unit
) {
    val colors = LocalExamHallColors.current
    val intel = remember(row.familyId, row.title) {
        ExamIntelligenceCatalog.get(row.familyId, row.title)
    }
    val isEligible = remember(studentProfile, intel) {
        studentProfile.isConfigured &&
            ExamIntelligenceCatalog.evaluateEligibility(studentProfile, intel).status == EligibilityStatus.ELIGIBLE
    }
    val overlapPercent = remember(primaryTargetFamilyId, row.familyId, row.title) {
        if (primaryTargetFamilyId != null && !primaryTargetFamilyId.equals(row.familyId, ignoreCase = true)) {
            ExamOverlapEngine.computeOverlap(primaryTargetFamilyId, row.familyId, candidateTitle = row.title).overlapPercent
                .takeIf { it >= 60 }
        } else {
            null
        }
    }
    val displayTitle = remember(row.familyName, row.title, row.orgAbbr) { conciseDisplayName(row) }
    val stageWhisper = remember(row.stage, row.eventDateHuman, row.applicationMode) {
        val base = "${quietStageLabel(row.stage)} · ${row.eventDateHuman}"
        when (row.applicationMode) {
            "offline" -> "$base · Offline"
            "walkin" -> "$base · Walk-In"
            else -> base
        }
    }
    val isUrgent = row.daysLeft <= 10

    PaperCard(
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 720.dp)
            .testTag("deadline_card_${row.dateId}"),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        onClick = onOpenDetail
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            RoleEmblemBadge(
                archetype = intel.archetype,
                size = 56.dp,
                familyId = row.familyId,
                title = row.title
            )

            Spacer(Modifier.width(13.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = displayTitle,
                    fontFamily = DisplayFont,
                    fontWeight = FontWeight.Bold,
                    fontSize = 17.5.sp,
                    letterSpacing = (-0.3).sp,
                    color = colors.ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(4.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.CalendarMonth,
                        contentDescription = null,
                        tint = colors.inkSoft,
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = stageWhisper,
                        fontFamily = BodyFont,
                        fontSize = 12.5.sp,
                        color = colors.inkSoft,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (isEligible || overlapPercent != null) {
                    Spacer(Modifier.height(4.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        if (isEligible) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(colors.verified)
                            )
                            Text(
                                text = if (overlapPercent != null) "Eligible · $overlapPercent% fit" else "Eligible",
                                fontFamily = MonoFont,
                                fontWeight = FontWeight.Bold,
                                fontSize = 10.5.sp,
                                color = colors.verified,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        } else if (overlapPercent != null) {
                            Text(
                                text = "$overlapPercent% syllabus fit",
                                fontFamily = MonoFont,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 10.5.sp,
                                color = colors.iris,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.width(10.dp))

            Box(
                modifier = Modifier
                    .width(1.dp)
                    .height(44.dp)
                    .background(colors.rule)
            )

            Spacer(Modifier.width(12.dp))

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.widthIn(min = 56.dp)
            ) {
                Text(
                    text = if (row.daysLeft == 0) "NOW" else "${row.daysLeft}",
                    fontFamily = EditorialSerifFont,
                    fontWeight = FontWeight.Bold,
                    fontSize = if (row.daysLeft == 0) 20.sp else 31.sp,
                    lineHeight = 32.sp,
                    color = if (isUrgent) colors.omr else colors.ink
                )
                Text(
                    text = when (row.daysLeft) {
                        0 -> "Today"
                        1 -> "Day Left"
                        else -> "Days Left"
                    },
                    fontFamily = BodyFont,
                    fontWeight = FontWeight.Medium,
                    fontSize = 11.sp,
                    color = if (isUrgent) colors.omr else colors.inkSoft
                )
            }
        }

        Spacer(Modifier.height(12.dp))
        PerforatedDivider()
        Spacer(Modifier.height(10.dp))

        InteractiveOmrBubbleStrip(
            noticeId = row.noticeId,
            eventDateIso = row.eventDateIso,
            eventDateHuman = row.eventDateHuman,
            daysLeft = row.daysLeft,
            pickedDaysBefore = row.pickedDaysBefore,
            onBubblePicked = onArmReminder,
            onSyncCalendar = onSyncCalendar,
            isBookmarked = isBookmarked,
            onToggleBookmark = onToggleBookmark
        )
    }
}

@Composable
private fun RemovableFilterPill(
    label: String,
    onRemove: () -> Unit
) {
    val colors = LocalExamHallColors.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(colors.highlighter)
            .border(1.2.dp, colors.ink, RoundedCornerShape(999.dp))
            .clickable(onClick = onRemove)
            .padding(horizontal = 10.dp, vertical = 5.dp)
    ) {
        Text(
            text = label,
            fontFamily = MonoFont,
            fontWeight = FontWeight.Bold,
            fontSize = 11.sp,
            color = colors.highlighterInk
        )
        Icon(
            imageVector = Icons.Filled.Close,
            contentDescription = "Remove $label filter",
            tint = colors.highlighterInk,
            modifier = Modifier.size(12.dp)
        )
    }
}

@Composable
private fun SheetChoiceChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val colors = LocalExamHallColors.current
    val borderCol = if (colors.isNight) colors.ruleStrong else colors.ink
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .defaultMinSize(minHeight = 36.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(if (selected) colors.ink else colors.paper)
            .border(
                width = 1.25.dp,
                color = if (selected) colors.ink else borderCol,
                shape = RoundedCornerShape(8.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp)
    ) {
        Text(
            text = label,
            fontFamily = MonoFont,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            fontSize = 11.5.sp,
            color = if (selected) colors.paperElevated else colors.ink,
            maxLines = 1
        )
    }
}

@Composable
internal fun MetadataChip(
    text: String,
    tint: Color,
    bg: Color,
    modifier: Modifier = Modifier
) {
    val colors = LocalExamHallColors.current
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(bg)
            .border(1.dp, colors.rule, RoundedCornerShape(6.dp))
            .padding(horizontal = 7.dp, vertical = 3.dp)
    ) {
        Text(
            text = text,
            fontFamily = MonoFont,
            fontWeight = FontWeight.SemiBold,
            fontSize = 10.sp,
            color = tint,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

fun openExternalUrl(context: Context, url: String) {
    if (url.isBlank()) return
    runCatching {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }
}
