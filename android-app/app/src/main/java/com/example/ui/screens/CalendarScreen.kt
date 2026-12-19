package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.DeadlineRowUi
import com.example.data.model.EligibilityStatus
import com.example.data.model.ExamIntelligenceCatalog
import com.example.data.model.StudentProfile
import com.example.data.model.WatchEntity
import com.example.notify.IcsExporter
import com.example.notify.IstTime
import com.example.ui.components.CalendarFilterSheet
import com.example.ui.components.CalendarStageMode
import com.example.ui.components.FilterPaperTab
import com.example.ui.components.GoogleSignInButton
import com.example.ui.components.InkPrimaryButton
import com.example.ui.components.InkSecondaryButton
import com.example.ui.components.PaperCard
import com.example.ui.components.PerforatedDivider
import com.example.ui.components.ReminderSheetRequest
import com.example.ui.components.RoleEmblemBadge
import com.example.ui.components.RubberStamp
import com.example.ui.components.StampVariant
import com.example.ui.components.isExamDateStage
import com.example.ui.components.isLastDateStage
import com.example.ui.theme.LocalExamHallColors
import com.example.ui.theme.MonoFont
import java.time.LocalDate
import java.time.YearMonth

private data class DayDotSummary(
    val hasLastDate: Boolean = false,
    val hasExamDate: Boolean = false,
    val hasOther: Boolean = false,
    val totalCount: Int = 0
)

@Composable
fun CalendarScreen(
    deadlines: List<DeadlineRowUi>,
    watches: List<WatchEntity>,
    studentProfile: StudentProfile,
    isSignedIn: Boolean,
    isSigningIn: Boolean,
    onSignInWithGoogle: () -> Unit,
    onToggleBookmark: (DeadlineRowUi) -> Unit,
    onOpenNotice: (String) -> Unit,
    onOpenReminderSheet: (ReminderSheetRequest) -> Unit,
    onOpenEligibilityTab: () -> Unit,
    onToast: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalExamHallColors.current
    val context = LocalContext.current
    val today = remember { IstTime.today() }
    val currentYearMonth = remember(today) { YearMonth.from(today) }

    var stageMode by remember { mutableStateOf(CalendarStageMode.KEY_DATES) }
    var savedOnly by remember { mutableStateOf(false) }
    var eligibleOnly by remember { mutableStateOf(false) }
    var officialOnly by remember { mutableStateOf(false) }
    var includeOtherStages by remember { mutableStateOf(false) }
    var selectedSector by remember { mutableStateOf<String?>(null) }
    var selectedStateCode by remember { mutableStateOf<String?>(null) }
    var selectedFamilyId by remember { mutableStateOf<String?>(null) }
    var showFilterSheet by remember { mutableStateOf(false) }

    var visibleMonth by remember { mutableStateOf(currentYearMonth) }
    var selectedDate by remember { mutableStateOf<LocalDate?>(null) }

    val activeWatchNoticeIds = remember(watches) {
        watches.filter { it.active && !it.noticeId.isNullOrBlank() }.mapNotNull { it.noticeId }.toSet()
    }
    val activeWatchFamilyIds = remember(watches) {
        watches.filter { it.active }.map { it.familyId }.toSet()
    }

    // Never allow sample rows on the calendar
    val realDeadlines = remember(deadlines) {
        deadlines.filter { !it.isSample }
    }

    val familyOptions = remember(realDeadlines) {
        realDeadlines.map { it.familyId to it.familyName }.distinctBy { it.first }.sortedBy { it.second }
    }

    val deepFilterCount = remember(selectedSector, selectedStateCode, selectedFamilyId, includeOtherStages) {
        listOfNotNull(selectedSector, selectedStateCode, selectedFamilyId).size + if (includeOtherStages) 1 else 0
    }
    val hasAnyActiveFilter = stageMode != CalendarStageMode.KEY_DATES ||
        savedOnly || eligibleOnly || officialOnly || deepFilterCount > 0

    val filteredDeadlines = remember(
        realDeadlines, stageMode, savedOnly, eligibleOnly, officialOnly,
        includeOtherStages, selectedSector, selectedStateCode, selectedFamilyId,
        activeWatchNoticeIds, activeWatchFamilyIds, studentProfile
    ) {
        realDeadlines.filter { row ->
            val stageMatches = when (stageMode) {
                CalendarStageMode.LAST_DATES -> isLastDateStage(row.stage)
                CalendarStageMode.EXAM_DATES -> isExamDateStage(row.stage)
                CalendarStageMode.KEY_DATES -> if (includeOtherStages) true else (isLastDateStage(row.stage) || isExamDateStage(row.stage))
            }
            if (!stageMatches) return@filter false

            if (savedOnly) {
                val isWatched = row.noticeId in activeWatchNoticeIds || row.familyId in activeWatchFamilyIds
                if (!isWatched) return@filter false
            }

            if (eligibleOnly && studentProfile.isConfigured) {
                val intel = ExamIntelligenceCatalog.get(row.familyId, row.title)
                if (ExamIntelligenceCatalog.evaluateEligibility(studentProfile, intel).status != EligibilityStatus.ELIGIBLE) {
                    return@filter false
                }
            }

            if (officialOnly && row.confidence != "official") return@filter false
            if (selectedSector != null && row.sector != selectedSector) return@filter false
            if (selectedStateCode != null && row.stateCode != null && !row.stateCode.equals(selectedStateCode, ignoreCase = true)) {
                return@filter false
            }
            if (selectedFamilyId != null && row.familyId != selectedFamilyId) return@filter false
            true
        }
    }

    val dayDotsMap = remember(filteredDeadlines) {
        val map = HashMap<LocalDate, DayDotSummary>()
        for (row in filteredDeadlines) {
            val dt = IstTime.parseIsoDate(row.eventDateIso) ?: continue
            val prev = map[dt] ?: DayDotSummary()
            map[dt] = DayDotSummary(
                hasLastDate = prev.hasLastDate || isLastDateStage(row.stage),
                hasExamDate = prev.hasExamDate || isExamDateStage(row.stage),
                hasOther = prev.hasOther || (!isLastDateStage(row.stage) && !isExamDateStage(row.stage)),
                totalCount = prev.totalCount + 1
            )
        }
        map
    }

    val nextUpcomingDate = remember(filteredDeadlines) {
        filteredDeadlines.firstOrNull()?.let { IstTime.parseIsoDate(it.eventDateIso) }
    }

    val agendaList = remember(filteredDeadlines, selectedDate, visibleMonth) {
        if (selectedDate != null) {
            filteredDeadlines.filter { IstTime.parseIsoDate(it.eventDateIso) == selectedDate }
        } else {
            filteredDeadlines.filter {
                val d = IstTime.parseIsoDate(it.eventDateIso)
                d != null && YearMonth.from(d) == visibleMonth
            }
        }
    }

    val monthLastDateCount = remember(filteredDeadlines, visibleMonth) {
        filteredDeadlines.count {
            val d = IstTime.parseIsoDate(it.eventDateIso)
            d != null && YearMonth.from(d) == visibleMonth && isLastDateStage(it.stage)
        }
    }
    val monthExamDateCount = remember(filteredDeadlines, visibleMonth) {
        filteredDeadlines.count {
            val d = IstTime.parseIsoDate(it.eventDateIso)
            d != null && YearMonth.from(d) == visibleMonth && isExamDateStage(it.stage)
        }
    }

    fun resetAllFilters() {
        stageMode = CalendarStageMode.KEY_DATES
        savedOnly = false
        eligibleOnly = false
        officialOnly = false
        includeOtherStages = false
        selectedSector = null
        selectedStateCode = null
        selectedFamilyId = null
        selectedDate = null
    }

    if (showFilterSheet) {
        CalendarFilterSheet(
            selectedSector = selectedSector,
            selectedStateCode = selectedStateCode,
            selectedFamilyId = selectedFamilyId,
            includeOtherStages = includeOtherStages,
            familyOptions = familyOptions,
            onSelectSector = {
                selectedSector = it
                selectedDate = null
            },
            onSelectState = {
                selectedStateCode = it
                selectedDate = null
            },
            onSelectFamily = {
                selectedFamilyId = it
                selectedDate = null
                if (it != null) {
                    val first = realDeadlines.firstOrNull { row -> row.familyId == it }
                        ?.let { row -> IstTime.parseIsoDate(row.eventDateIso) }
                    if (first != null) visibleMonth = YearMonth.from(first)
                }
            },
            onToggleIncludeOtherStages = { includeOtherStages = it },
            onResetAll = ::resetAllFilters,
            onDismiss = { showFilterSheet = false }
        )
    }

    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 92.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier.fillMaxSize()
    ) {
        // Header + .ics Export
        item(key = "cal_header") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 760.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "JOBDEDO DATE SHEET",
                        fontFamily = MonoFont,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                        color = colors.omrDeep
                    )
                    Text(
                        text = "Exam Calendar",
                        style = MaterialTheme.typography.displayMedium,
                        color = colors.ink
                    )
                }
                InkSecondaryButton(
                    onClick = {
                        val ok = IcsExporter.shareIcsFile(
                            context = context,
                            fileName = "jobdedo_deadlines.ics",
                            calendarName = "JobDedo Exam Deadlines",
                            deadlines = filteredDeadlines
                        )
                        if (!ok) onToast("Could not export .ics calendar")
                    },
                    highlighted = true,
                    modifier = Modifier.testTag("calendar_export_ics_button")
                ) {
                    Icon(Icons.Filled.Event, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(5.dp))
                    Text("Export .ics", style = MaterialTheme.typography.labelLarge)
                }
            }
        }

        // 3-Way Stage Type Segmented Switch: All Key | Last Dates | Exam Dates
        item(key = "stage_segmented_bar") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 760.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.surfaceSubtle)
                    .border(1.dp, colors.ruleStrong, RoundedCornerShape(12.dp))
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                CalendarStageMode.entries.forEach { mode ->
                    val selected = stageMode == mode
                    val dotColor = when (mode) {
                        CalendarStageMode.LAST_DATES -> colors.omr
                        CalendarStageMode.EXAM_DATES -> colors.cobalt
                        CalendarStageMode.KEY_DATES -> null
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 42.dp)
                            .clip(RoundedCornerShape(9.dp))
                            .background(if (selected) colors.paperElevated else Color.Transparent)
                            .then(
                                if (selected) Modifier.border(1.dp, colors.ink, RoundedCornerShape(9.dp))
                                else Modifier
                            )
                            .clickable {
                                stageMode = mode
                                selectedDate = null
                            }
                            .padding(horizontal = 6.dp, vertical = 8.dp)
                            .testTag("cal_stage_${mode.name.lowercase()}")
                    ) {
                        if (dotColor != null) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(dotColor)
                            )
                            Spacer(Modifier.width(5.dp))
                        }
                        Text(
                            text = mode.label,
                            fontFamily = MonoFont,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            fontSize = 11.5.sp,
                            color = if (selected) colors.ink else colors.inkSoft,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        // Personal & Verification Quick Filter Strip
        item(key = "scope_filter_strip") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 760.dp)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilterPaperTab(
                    label = "Saved",
                    selected = savedOnly,
                    onClick = {
                        savedOnly = !savedOnly
                        selectedDate = null
                    },
                    modifier = Modifier.testTag("cal_scope_saved")
                )
                FilterPaperTab(
                    label = "Eligible for Me",
                    selected = eligibleOnly,
                    onClick = {
                        if (!studentProfile.isConfigured) {
                            onToast("Set your DOB & qualification in Eligibility tab to filter eligible exams")
                            onOpenEligibilityTab()
                        } else {
                            eligibleOnly = !eligibleOnly
                            selectedDate = null
                        }
                    },
                    modifier = Modifier.testTag("cal_scope_eligible")
                )
                FilterPaperTab(
                    label = "Official Only",
                    selected = officialOnly,
                    onClick = {
                        officialOnly = !officialOnly
                        selectedDate = null
                    },
                    modifier = Modifier.testTag("cal_scope_official")
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    modifier = Modifier
                        .defaultMinSize(minHeight = 40.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (deepFilterCount > 0) colors.ink else colors.paperElevated)
                        .border(1.dp, if (deepFilterCount > 0) colors.ink else colors.ruleStrong, RoundedCornerShape(8.dp))
                        .clickable { showFilterSheet = true }
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                        .testTag("cal_more_filters_btn")
                ) {
                    Icon(
                        imageVector = Icons.Filled.FilterList,
                        contentDescription = "More calendar filters",
                        tint = if (deepFilterCount > 0) colors.paper else colors.ink,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = if (deepFilterCount > 0) "Filters ($deepFilterCount)" else "Filters",
                        fontFamily = MonoFont,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.5.sp,
                        color = if (deepFilterCount > 0) colors.paper else colors.ink
                    )
                }
                if (hasAnyActiveFilter) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .defaultMinSize(minHeight = 40.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { resetAllFilters() }
                            .padding(horizontal = 8.dp, vertical = 8.dp)
                            .testTag("cal_clear_filters_btn")
                    ) {
                        Icon(Icons.Filled.Close, contentDescription = "Reset filters", tint = colors.omrDeep, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(3.dp))
                        Text("Clear", fontFamily = MonoFont, fontWeight = FontWeight.Bold, fontSize = 11.5.sp, color = colors.omrDeep)
                    }
                }
            }
        }

        // Month Grid Paper Card with Persistent Dual-Color Legend
        item(key = "month_grid") {
            PaperCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 760.dp),
                contentPadding = PaddingValues(14.dp)
            ) {
                // Month navigation bar
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = {
                            visibleMonth = visibleMonth.minusMonths(1)
                            selectedDate = null
                        },
                        modifier = Modifier.testTag("cal_prev_month")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Previous month", tint = colors.ink)
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = IstTime.formatMonthYear(visibleMonth),
                                style = MaterialTheme.typography.titleLarge,
                                color = colors.ink
                            )
                            if (visibleMonth != currentYearMonth) {
                                Text(
                                    text = "TODAY",
                                    fontFamily = MonoFont,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 10.sp,
                                    color = colors.highlighterInk,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(colors.highlighter)
                                        .clickable {
                                            visibleMonth = currentYearMonth
                                            selectedDate = null
                                        }
                                        .padding(horizontal = 7.dp, vertical = 3.dp)
                                        .testTag("cal_jump_today")
                                )
                            }
                        }
                        Text(
                            text = "${monthLastDateCount} last date${if (monthLastDateCount == 1) "" else "s"} · ${monthExamDateCount} exam${if (monthExamDateCount == 1) "" else "s"}",
                            fontFamily = MonoFont,
                            fontSize = 10.5.sp,
                            color = colors.inkSoft
                        )
                    }
                    IconButton(
                        onClick = {
                            visibleMonth = visibleMonth.plusMonths(1)
                            selectedDate = null
                        },
                        modifier = Modifier.testTag("cal_next_month")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Next month", tint = colors.ink)
                    }
                }

                Spacer(Modifier.height(6.dp))

                // Persistent Dual-Dot Legend Strip
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(colors.surfaceSubtle.copy(alpha = 0.7f))
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    LegendDotItem(color = colors.omr, label = "Last Date")
                    LegendDotItem(color = colors.cobalt, label = "Exam Date")
                    if (includeOtherStages) {
                        LegendDotItem(color = colors.amber, label = "Other")
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(9.dp)
                                .border(1.5.dp, colors.highlighter, RoundedCornerShape(3.dp))
                        )
                        Text(
                            text = "Today",
                            fontFamily = MonoFont,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Medium,
                            color = colors.inkSoft
                        )
                    }
                }

                Spacer(Modifier.height(10.dp))

                // Weekday headers
                val daysOfWeek = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
                Row(modifier = Modifier.fillMaxWidth()) {
                    daysOfWeek.forEach { d ->
                        Text(
                            text = d.uppercase(),
                            fontFamily = MonoFont,
                            fontWeight = FontWeight.Bold,
                            fontSize = 10.5.sp,
                            color = colors.inkSoft,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                Spacer(Modifier.height(6.dp))

                val firstOfMonth = visibleMonth.atDay(1)
                val leadingBlanks = firstOfMonth.dayOfWeek.value - 1
                val totalDays = visibleMonth.lengthOfMonth()
                val totalCells = ((leadingBlanks + totalDays + 6) / 7) * 7

                for (rowIdx in 0 until (totalCells / 7)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        for (colIdx in 0 until 7) {
                            val cellIndex = rowIdx * 7 + colIdx
                            val dayNum = cellIndex - leadingBlanks + 1
                            if (dayNum in 1..totalDays) {
                                val cellDate = visibleMonth.atDay(dayNum)
                                val summary = dayDotsMap[cellDate]
                                val hasAnyEvent = summary != null && summary.totalCount > 0
                                val isSelected = selectedDate == cellDate
                                val isToday = cellDate == today

                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .weight(1f)
                                        .aspectRatio(1f)
                                        .padding(vertical = 2.dp)
                                        .clip(RoundedCornerShape(9.dp))
                                        .background(
                                            when {
                                                isSelected -> colors.ink
                                                isToday -> colors.highlighter.copy(alpha = 0.22f)
                                                else -> colors.paper.copy(alpha = 0.72f)
                                            }
                                        )
                                        .border(
                                            width = when {
                                                isSelected -> 1.5.dp
                                                isToday -> 1.5.dp
                                                hasAnyEvent -> 1.dp
                                                else -> 0.5.dp
                                            },
                                            color = when {
                                                isSelected -> colors.ink
                                                isToday -> colors.highlighter
                                                hasAnyEvent -> colors.ruleStrong
                                                else -> colors.rule.copy(alpha = 0.5f)
                                            },
                                            shape = RoundedCornerShape(9.dp)
                                        )
                                        .clickable {
                                            selectedDate = if (isSelected) null else cellDate
                                        }
                                        .testTag("cal_day_$cellDate")
                                ) {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.Center
                                    ) {
                                        Text(
                                            text = "$dayNum",
                                            fontFamily = MonoFont,
                                            fontWeight = if (hasAnyEvent || isToday || isSelected) FontWeight.Bold else FontWeight.Normal,
                                            fontSize = 12.sp,
                                            color = when {
                                                isSelected -> colors.paper
                                                hasAnyEvent || isToday -> colors.ink
                                                else -> colors.inkSoft
                                            }
                                        )
                                        Spacer(Modifier.height(3.dp))
                                        if (summary != null) {
                                            Row(
                                                horizontalArrangement = Arrangement.spacedBy(3.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                if (summary.hasLastDate) {
                                                    Box(
                                                        modifier = Modifier
                                                            .size(6.dp)
                                                            .clip(CircleShape)
                                                            .background(colors.omr)
                                                    )
                                                }
                                                if (summary.hasExamDate) {
                                                    Box(
                                                        modifier = Modifier
                                                            .size(6.dp)
                                                            .clip(CircleShape)
                                                            .background(colors.cobalt)
                                                    )
                                                }
                                                if (summary.hasOther && includeOtherStages) {
                                                    Box(
                                                        modifier = Modifier
                                                            .size(6.dp)
                                                            .clip(CircleShape)
                                                            .background(colors.amber)
                                                    )
                                                }
                                            }
                                        } else {
                                            Spacer(Modifier.height(6.dp))
                                        }
                                    }
                                }
                            } else {
                                Spacer(modifier = Modifier.weight(1f).aspectRatio(1f))
                            }
                        }
                    }
                }
            }
        }

        // Agenda Section Header
        item(key = "agenda_hdr") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 760.dp)
            ) {
                PerforatedDivider()
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val label = when {
                        selectedDate != null -> "On ${IstTime.formatHumanDate(selectedDate!!)}"
                        else -> "${IstTime.formatMonthYear(visibleMonth)} Schedule (${agendaList.size})"
                    }
                    Text(
                        text = label,
                        style = MaterialTheme.typography.headlineMedium,
                        color = colors.ink,
                        modifier = Modifier.weight(1f)
                    )
                    if (selectedDate != null) {
                        Text(
                            text = "SHOW MONTH",
                            fontFamily = MonoFont,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp,
                            color = colors.omrDeep,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .clickable { selectedDate = null }
                                .padding(horizontal = 8.dp, vertical = 6.dp)
                                .testTag("cal_clear_selected_day")
                        )
                    }
                }
            }
        }

        // Strict Empty State with 1-tap Jump to Next Deadline or Reset
        if (agendaList.isEmpty()) {
            item(key = "agenda_empty") {
                PaperCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 760.dp),
                    contentPadding = PaddingValues(18.dp)
                ) {
                    val emptyHeadline = when {
                        savedOnly && !isSignedIn && watches.isEmpty() -> "Sign in to track your saved exams here"
                        selectedDate != null -> "Nothing scheduled on ${IstTime.formatHumanDate(selectedDate!!)}"
                        savedOnly -> "No saved deadlines in ${IstTime.formatMonthYear(visibleMonth)}"
                        else -> "No matching deadlines in ${IstTime.formatMonthYear(visibleMonth)}"
                    }
                    Text(
                        text = emptyHeadline,
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.ink
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = if (savedOnly && !isSignedIn && watches.isEmpty()) {
                            "Sign in with Google to bookmark exams and jobs you care about - their Last Dates & Exam Dates will appear right here."
                        } else if (nextUpcomingDate != null && YearMonth.from(nextUpcomingDate) != visibleMonth) {
                            "Only real verified Last Dates and Exam Dates appear here. Jump directly to your next scheduled date."
                        } else if (hasAnyActiveFilter) {
                            "Try clearing one of your active filters to see all verified Indian exam and job dates."
                        } else {
                            "Switch months above or pull a live feed refresh from the Board."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.inkSoft
                    )
                    Spacer(Modifier.height(12.dp))
                    if (savedOnly && !isSignedIn && watches.isEmpty()) {
                        GoogleSignInButton(
                            onClick = onSignInWithGoogle,
                            isLoading = isSigningIn,
                            label = "Continue with Google",
                            modifier = Modifier.testTag("cal_saved_signin_btn")
                        )
                        Spacer(Modifier.height(8.dp))
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (nextUpcomingDate != null && (selectedDate != null || YearMonth.from(nextUpcomingDate) != visibleMonth)) {
                            InkPrimaryButton(
                                onClick = {
                                    visibleMonth = YearMonth.from(nextUpcomingDate)
                                    selectedDate = null
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("cal_jump_next_deadline_btn")
                            ) {
                                Text(
                                    text = "Jump to ${IstTime.formatHumanDate(nextUpcomingDate)}",
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }
                        }
                        if (hasAnyActiveFilter) {
                            InkSecondaryButton(
                                onClick = { resetAllFilters() },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("cal_empty_reset_filters_btn")
                            ) {
                                Text("Reset Filters", style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }
                }
            }
        } else {
            items(agendaList, key = { "ag_${it.dateId}" }) { row ->
                val isLastDate = isLastDateStage(row.stage)
                val isExam = isExamDateStage(row.stage)
                val stageAccent = when {
                    isLastDate -> colors.omr
                    isExam -> colors.cobalt
                    else -> colors.amber
                }
                val stageBadgeText = when {
                    row.stage == "application_end" -> "LAST DATE TO APPLY"
                    row.stage == "correction_end" -> "CORRECTION LAST DATE"
                    row.stage == "exam" -> "EXAM DATE"
                    row.stage == "interview" -> "INTERVIEW / WALK-IN"
                    else -> row.stageLabel.uppercase()
                }
                val isSaved = row.noticeId in activeWatchNoticeIds || row.familyId in activeWatchFamilyIds
                val countdownText = when (row.daysLeft) {
                    0 -> "TODAY"
                    1 -> "TOMORROW"
                    else -> "${row.daysLeft}d left"
                }

                PaperCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 760.dp),
                    shadowOffset = 2.dp,
                    contentPadding = PaddingValues(14.dp),
                    onClick = { onOpenNotice(row.slug) }
                ) {
                    // Unmistakable Stage Badge + Official Verification Stamp
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(stageAccent.copy(alpha = 0.14f))
                                .border(1.dp, stageAccent.copy(alpha = 0.45f), RoundedCornerShape(6.dp))
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(stageAccent)
                            )
                            Text(
                                text = stageBadgeText,
                                fontFamily = MonoFont,
                                fontWeight = FontWeight.Bold,
                                fontSize = 10.5.sp,
                                color = stageAccent
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            RubberStamp(
                                text = if (row.confidence == "official") "OFFICIAL" else "REPORTED",
                                variant = if (row.confidence == "official") StampVariant.OFFICIAL else StampVariant.REPORTED
                            )
                            IconButton(
                                onClick = { onToggleBookmark(row) },
                                modifier = Modifier.testTag("cal_bookmark_${row.dateId}")
                            ) {
                                Icon(
                                    imageVector = if (isSaved) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder,
                                    contentDescription = if (isSaved) "Remove bookmark" else "Bookmark exam",
                                    tint = if (isSaved) colors.omr else colors.inkSoft,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        RoleEmblemBadge(
                            archetype = ExamIntelligenceCatalog.get(row.familyId, row.title).archetype,
                            size = 40.dp,
                            familyId = row.familyId,
                            title = row.title
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${row.eventDateHuman} · $countdownText",
                                fontFamily = MonoFont,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                color = stageAccent
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(row.title, style = MaterialTheme.typography.titleMedium, color = colors.ink)
                            Spacer(Modifier.height(2.dp))
                            val metaLine = buildList {
                                add(row.orgAbbr)
                                row.qualification?.takeIf { it.isNotBlank() }?.let { add(it) }
                                row.vacancies?.takeIf { it.isNotBlank() }?.let { add(it) }
                            }.joinToString(" · ")
                            Text(
                                text = metaLine,
                                fontFamily = MonoFont,
                                fontSize = 11.sp,
                                color = colors.inkSoft
                            )
                            if (row.note.isNotBlank()) {
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = row.note,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.inkSoft,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        InkSecondaryButton(
                            onClick = {
                                onOpenReminderSheet(
                                    ReminderSheetRequest(
                                        familyId = row.familyId,
                                        noticeId = row.noticeId,
                                        title = row.title,
                                        stageLabel = row.stageLabel,
                                        targetDateIso = row.eventDateIso,
                                        initialDaysBefore = row.pickedDaysBefore ?: 10
                                    )
                                )
                            },
                            modifier = Modifier.testTag("cal_remind_${row.dateId}")
                        ) {
                            Icon(Icons.Filled.NotificationsActive, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("Remind", style = MaterialTheme.typography.labelLarge)
                        }
                        InkSecondaryButton(
                            onClick = { IcsExporter.openAddToAndroidCalendar(context, row) },
                            modifier = Modifier.testTag("cal_add_device_${row.dateId}")
                        ) {
                            Icon(Icons.Filled.CalendarMonth, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("Add to Calendar", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LegendDotItem(color: Color, label: String) {
    val colors = LocalExamHallColors.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color)
        )
        Text(
            text = label,
            fontFamily = MonoFont,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = colors.ink
        )
    }
}
