package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.CareerCounselorCatalog
import com.example.data.model.CounselorTrack
import com.example.data.model.DegreeSpecialisation
import com.example.data.model.DeadlineRowUi
import com.example.data.model.EligibilityExamRowUi
import com.example.data.model.ExamOverlapEngine
import com.example.data.model.ExamSkillDomain
import com.example.data.model.FamilySummaryUi
import com.example.data.model.OverlapCandidateUi
import com.example.data.model.QualificationLevel
import com.example.data.model.ReservationCategory
import com.example.data.model.SectorTaxonomy
import com.example.data.model.StudentProfile
import com.example.notify.IstTime
import com.example.ui.components.FilterPaperTab
import com.example.ui.components.InkPrimaryButton
import com.example.ui.components.InkSecondaryButton
import com.example.ui.components.OverlapRadarPanel
import com.example.ui.components.PaperCard
import com.example.ui.components.PerforatedDivider
import com.example.ui.components.ReminderSheetRequest
import com.example.ui.components.CareerPlanExport
import com.example.ui.components.RoleEmblemBadge
import com.example.ui.components.rememberTactileFeedback
import com.example.ui.components.RubberStamp
import com.example.ui.components.SearchableStateDropdown
import com.example.ui.components.StampVariant
import com.example.ui.theme.LocalExamHallColors
import com.example.ui.theme.MonoFont
import java.time.Period
import java.util.Locale

private data class MarkingScheme(
    val id: String,
    val label: String,
    val rightMarks: Double,
    val wrongPenalty: Double
)

private val MARKING_SCHEMES = listOf(
    MarkingScheme("ssc", "SSC (+2 / -0.5)", 2.0, 0.5),
    MarkingScheme("upsc", "UPSC (+2 / -0.66)", 2.0, 0.6667),
    MarkingScheme("bank", "IBPS/SBI (+1 / -0.25)", 1.0, 0.25),
    MarkingScheme("rrb", "RRB (+1 / -0.33)", 1.0, 0.3333),
    MarkingScheme("net", "UGC NET (+2 / 0)", 2.0, 0.0)
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StudentToolsScreen(
    profile: StudentProfile,
    deadlines: List<DeadlineRowUi>,
    families: List<FamilySummaryUi>,
    primaryTargetFamilyId: String?,
    studiedDomains: Set<ExamSkillDomain>,
    savedFamilyIds: Set<String>,
    onToggleStudiedDomain: (ExamSkillDomain) -> Unit,
    onApplyExamPreset: (String) -> Unit,
    onClearStudied: () -> Unit,
    onSelectTargetFamily: (String) -> Unit,
    onOpenFamily: (String) -> Unit,
    onOpenNotice: (String) -> Unit,
    onToggleBookmark: (ReminderSheetRequest) -> Unit,
    onOpenReminderSheet: (ReminderSheetRequest) -> Unit,
    onSaveProfile: (StudentProfile) -> Unit,
    onOpenAskAi: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val colors = LocalExamHallColors.current
    val toolsListState = rememberLazyListState()
    val toolsScope = rememberCoroutineScope()
    val resolvedTargetFamily = remember(primaryTargetFamilyId, profile, deadlines) {
        primaryTargetFamilyId?.takeIf { it.isNotBlank() }
            ?: ExamOverlapEngine.suggestDefaultTarget(profile, deadlines)
    }

    // Collapsible states: top Eligibility dropdown starts open only if user hasn't set DOB yet
    var eligibilityExpanded by remember(profile.isConfigured) { mutableStateOf(!profile.isConfigured) }
    var showEligibleOnlyInMatrix by remember { mutableStateOf(false) }
    var scoreCalcExpanded by remember { mutableStateOf(false) }
    var counselorExpanded by remember { mutableStateOf(true) }
    var selectedCounselorTrack by remember { mutableStateOf(CounselorTrack.ALL) }
    val uriHandler = LocalUriHandler.current
    val context = LocalContext.current
    val tactile = rememberTactileFeedback()

    // Profile & Age calculator state (default cutoff = next 1 August dynamically; DOB starts empty until entered)
    val defaultCutoffIso = remember {
        val today = IstTime.today()
        val year = if (today.monthValue < 8 || (today.monthValue == 8 && today.dayOfMonth <= 1)) today.year else today.year + 1
        "$year-08-01"
    }
    var dobText by remember(profile.dobIso) { mutableStateOf(profile.dobIso) }
    var cutoffText by remember(defaultCutoffIso) { mutableStateOf(defaultCutoffIso) }
    var selectedQual by remember(profile.qualification) { mutableStateOf(profile.qualification) }
    var selectedDegree by remember(profile.qualification, profile.degreeCode) {
        mutableStateOf(DegreeSpecialisation.fromCode(profile.degreeCode) ?: DegreeSpecialisation.defaultFor(profile.qualification))
    }
    var selectedCat by remember(profile.category) { mutableStateOf(profile.category) }
    var selectedHomeState by remember(profile.homeStateCode) { mutableStateOf(profile.homeStateCode) }

    // CBT Score Calculator state
    var correctInput by remember { mutableStateOf("68") }
    var wrongInput by remember { mutableStateOf("14") }
    var selectedScheme by remember { mutableStateOf(MARKING_SCHEMES[0]) }

    val dobDate = remember(dobText) { IstTime.parseIsoDate(dobText.trim()) }
    val cutoffDate = remember(cutoffText) { IstTime.parseIsoDate(cutoffText.trim()) ?: IstTime.today() }
    val exactPeriod = remember(dobDate, cutoffDate) {
        if (dobDate != null && !dobDate.isAfter(cutoffDate)) Period.between(dobDate, cutoffDate) else null
    }

    val liveProfile = remember(dobText, selectedQual, selectedCat, selectedHomeState, selectedDegree) {
        StudentProfile(
            dobIso = dobText.trim(),
            qualification = selectedQual,
            category = selectedCat,
            homeStateCode = selectedHomeState,
            degreeCode = selectedDegree.code
        )
    }

    val eligibilityMatrix = remember(liveProfile, cutoffDate, deadlines, families) {
        ExamOverlapEngine.buildEligibilityMatrix(
            profile = liveProfile,
            cutoffDate = cutoffDate,
            deadlines = deadlines,
            families = families
        )
    }
    val eligibleCount = remember(eligibilityMatrix) { eligibilityMatrix.count { it.isEligible } }

    LazyColumn(
        state = toolsListState,
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier.fillMaxSize()
    ) {
        // Editorial Header
        item(key = "tools_hdr") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 760.dp)
            ) {
                Text(
                    text = "ELIGIBILITY, CAREER & AI TOOLS",
                    fontFamily = MonoFont,
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.sp,
                    letterSpacing = 0.8.sp,
                    color = colors.omr
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Exam Tools",
                    style = MaterialTheme.typography.displayMedium,
                    color = colors.ink
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Eligibility & age margin, Career Compass, syllabus overlap, CBT score calculator, and Gemini Ask AI.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.inkSoft
                )
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterPaperTab(
                        label = "Eligibility",
                        selected = true,
                        onClick = { toolsScope.launch { toolsListState.animateScrollToItem(1) } },
                        modifier = Modifier.testTag("tools_jump_eligibility")
                    )
                    FilterPaperTab(
                        label = "Overlap Radar",
                        selected = false,
                        onClick = { toolsScope.launch { toolsListState.animateScrollToItem(2) } },
                        modifier = Modifier.testTag("tools_jump_overlap")
                    )
                    FilterPaperTab(
                        label = "Score Calc",
                        selected = false,
                        onClick = {
                            scoreCalcExpanded = true
                            toolsScope.launch { toolsListState.animateScrollToItem(3) }
                        },
                        modifier = Modifier.testTag("tools_jump_score")
                    )
                    FilterPaperTab(
                        label = "Career Compass",
                        selected = false,
                        onClick = {
                            counselorExpanded = true
                            toolsScope.launch { toolsListState.animateScrollToItem(4) }
                        },
                        modifier = Modifier.testTag("tools_jump_career")
                    )
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .defaultMinSize(minHeight = 36.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(colors.iris.copy(alpha = 0.14f))
                            .border(1.dp, colors.iris, RoundedCornerShape(999.dp))
                            .clickable { onOpenAskAi() }
                            .testTag("tools_open_ask_ai")
                            .padding(horizontal = 14.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = "Ask AI",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.5.sp,
                            color = colors.iris
                        )
                    }
                }
            }
        }

        // 1. TOP DROPDOWN: My Eligibility Profile & Live Exam Margin Matrix
        item(key = "eligibility_dropdown") {
            PaperCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 760.dp),
                contentPadding = PaddingValues(0.dp)
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    // Always-visible compact dropdown header (>= 48dp accessible touch target)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 56.dp)
                            .clickable { eligibilityExpanded = !eligibilityExpanded }
                            .testTag("eligibility_profile_dropdown")
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.VerifiedUser,
                                contentDescription = null,
                                tint = colors.verified,
                                modifier = Modifier.size(20.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = "My Eligibility",
                                        style = MaterialTheme.typography.titleLarge,
                                        color = colors.ink
                                    )
                                    if (eligibilityMatrix.isNotEmpty() && exactPeriod != null) {
                                        RubberStamp(
                                            text = "$eligibleCount/${eligibilityMatrix.size} FIT",
                                            variant = if (eligibleCount > 0) StampVariant.VERIFIED else StampVariant.CANCELLED
                                        )
                                    }
                                }
                                Spacer(Modifier.height(4.dp))
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    ProfileSummaryPill(
                                        text = if (exactPeriod != null) "${exactPeriod.years}y ${exactPeriod.months}m" else "Set DOB",
                                        highlighted = exactPeriod != null
                                    )
                                    ProfileSummaryPill(
                                        text = if (selectedCat.standardAgeRelaxationYears > 0) {
                                            "${selectedCat.code} +${selectedCat.standardAgeRelaxationYears}y"
                                        } else {
                                            selectedCat.code
                                        },
                                        highlighted = false
                                    )
                                    ProfileSummaryPill(
                                        text = selectedQual.shortLabel,
                                        highlighted = false
                                    )
                                    selectedHomeState?.takeIf { it.isNotBlank() }?.let { code ->
                                        ProfileSummaryPill(
                                            text = SectorTaxonomy.stateName(code) ?: code,
                                            highlighted = false
                                        )
                                    }
                                }
                            }
                        }

                        Icon(
                            imageVector = if (eligibilityExpanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                            contentDescription = if (eligibilityExpanded) "Collapse eligibility profile" else "Expand eligibility profile",
                            tint = colors.ink,
                            modifier = Modifier.size(24.dp)
                        )
                    }

                    AnimatedVisibility(visible = eligibilityExpanded) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 16.dp, end = 16.dp, bottom = 16.dp)
                        ) {
                            PerforatedDivider()
                            Spacer(Modifier.height(12.dp))

                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = dobText,
                                    onValueChange = { dobText = it },
                                    label = { Text("DOB (YYYY-MM-DD)") },
                                    singleLine = true,
                                    shape = RoundedCornerShape(10.dp),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = colors.omr,
                                        unfocusedBorderColor = colors.ruleStrong
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("tools_dob_input")
                                )
                                OutlinedTextField(
                                    value = cutoffText,
                                    onValueChange = { cutoffText = it },
                                    label = { Text("Age Cutoff Date") },
                                    singleLine = true,
                                    shape = RoundedCornerShape(10.dp),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = colors.omr,
                                        unfocusedBorderColor = colors.ruleStrong
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("tools_cutoff_input")
                                )
                            }

                            Spacer(Modifier.height(10.dp))
                            Text("Category (DoPT Age Relaxation)", fontFamily = MonoFont, fontSize = 11.sp, color = colors.inkSoft)
                            Spacer(Modifier.height(6.dp))
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                ReservationCategory.entries.forEach { cat ->
                                    FilterPaperTab(
                                        label = if (cat.standardAgeRelaxationYears > 0) "${cat.code} +${cat.standardAgeRelaxationYears}y" else cat.code,
                                        selected = selectedCat == cat,
                                        onClick = { selectedCat = cat },
                                        modifier = Modifier.testTag("tools_cat_${cat.code}")
                                    )
                                }
                            }

                            Spacer(Modifier.height(10.dp))
                            Text("Highest Qualification", fontFamily = MonoFont, fontSize = 11.sp, color = colors.inkSoft)
                            Spacer(Modifier.height(6.dp))
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                QualificationLevel.entries.forEach { q ->
                                    FilterPaperTab(
                                        label = q.shortLabel,
                                        selected = selectedQual == q,
                                        onClick = {
                                            selectedQual = q
                                            selectedDegree = DegreeSpecialisation.defaultFor(q)
                                        },
                                        modifier = Modifier.testTag("tools_qual_${q.name}")
                                    )
                                }
                            }

                            Spacer(Modifier.height(10.dp))
                            Text("Specify your exact degree", fontFamily = MonoFont, fontSize = 11.sp, color = colors.inkSoft)
                            Spacer(Modifier.height(6.dp))
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                DegreeSpecialisation.forLevel(selectedQual).forEach { degree ->
                                    FilterPaperTab(
                                        label = degree.shortLabel,
                                        selected = selectedDegree == degree,
                                        onClick = { selectedDegree = degree },
                                        modifier = Modifier.testTag("tools_degree_${degree.code}")
                                    )
                                }
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "Selected: ${selectedDegree.label} · ${selectedDegree.stream} stream",
                                fontFamily = MonoFont,
                                fontSize = 10.sp,
                                color = colors.verified
                            )

                            Spacer(Modifier.height(10.dp))
                            Text("Home State / UT (Optional)", fontFamily = MonoFont, fontSize = 11.sp, color = colors.inkSoft)
                            Spacer(Modifier.height(6.dp))
                            SearchableStateDropdown(
                                selectedStateCode = selectedHomeState,
                                onSelectStateCode = { selectedHomeState = it },
                                placeholder = "All India (tap to search state)",
                                testTagPrefix = "tools_state_picker"
                            )

                            if (exactPeriod != null) {
                                Spacer(Modifier.height(12.dp))
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(colors.surfaceSubtle)
                                        .border(0.75.dp, colors.rule, RoundedCornerShape(10.dp))
                                        .padding(12.dp)
                                ) {
                                    Text(
                                        text = "AGE ON ${IstTime.formatHumanDate(cutoffDate).uppercase()}",
                                        fontFamily = MonoFont,
                                        fontSize = 10.sp,
                                        color = colors.inkMuted
                                    )
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        text = "${exactPeriod.years} Years · ${exactPeriod.months} Months · ${exactPeriod.days} Days",
                                        style = MaterialTheme.typography.titleLarge,
                                        color = colors.highlighter
                                    )

                                    if (eligibilityMatrix.isNotEmpty()) {
                                        Spacer(Modifier.height(10.dp))
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = "EXAM ELIGIBILITY & AGE MARGIN",
                                                fontFamily = MonoFont,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 10.sp,
                                                color = colors.inkMuted
                                            )
                                            FilterPaperTab(
                                                label = if (showEligibleOnlyInMatrix) "Eligible ($eligibleCount) ✓" else "Show Eligible Only",
                                                selected = showEligibleOnlyInMatrix,
                                                onClick = { showEligibleOnlyInMatrix = !showEligibleOnlyInMatrix },
                                                modifier = Modifier.testTag("matrix_eligible_filter")
                                            )
                                        }
                                        Spacer(Modifier.height(8.dp))

                                        val shownRows = if (showEligibleOnlyInMatrix) {
                                            eligibilityMatrix.filter { it.isEligible }
                                        } else {
                                            eligibilityMatrix
                                        }

                                        Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                                            shownRows.forEach { row ->
                                                EligibilityMatrixRow(
                                                    row = row,
                                                    onClick = {
                                                        if (!row.slug.isNullOrBlank()) onOpenNotice(row.slug)
                                                        else onOpenFamily(row.familyId)
                                                    }
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            Spacer(Modifier.height(12.dp))
                            InkPrimaryButton(
                                onClick = {
                                    onSaveProfile(liveProfile)
                                    eligibilityExpanded = false
                                },
                                modifier = Modifier.testTag("tools_save_profile_button")
                            ) {
                                Text("Save Eligibility Profile", style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }
                }
            }
        }

        // 2. "What I've Studied" + Exact Normalized Syllabus Readiness & Overlap
        item(key = "overlap_radar") {
            OverlapRadarPanel(
                targetFamilyId = resolvedTargetFamily,
                deadlines = deadlines,
                families = families,
                profile = liveProfile,
                studiedDomains = studiedDomains,
                savedFamilyIds = savedFamilyIds,
                onToggleStudiedDomain = onToggleStudiedDomain,
                onApplyExamPreset = onApplyExamPreset,
                onClearStudied = onClearStudied,
                onSelectTarget = onSelectTargetFamily,
                onOpenFamily = onOpenFamily,
                onOpenNotice = onOpenNotice,
                onToggleBookmark = { cand -> onToggleBookmark(cand.toBookmarkRequest()) },
                onArmReminder = onOpenReminderSheet,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 760.dp)
            )
        }

        // 3. Clean Collapsible Utility: CBT Negative-Marking Score Calculator
        item(key = "score_calc") {
            val c = correctInput.toIntOrNull() ?: 0
            val w = wrongInput.toIntOrNull() ?: 0
            val positive = c * selectedScheme.rightMarks
            val penalty = w * selectedScheme.wrongPenalty
            val rawScore = positive - penalty
            val accuracy = if (c + w > 0) (c * 100.0 / (c + w)) else 0.0

            PaperCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 760.dp),
                contentPadding = PaddingValues(0.dp)
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 52.dp)
                            .clickable { scoreCalcExpanded = !scoreCalcExpanded }
                            .testTag("score_calc_dropdown")
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Filled.Calculate, contentDescription = null, tint = colors.iris, modifier = Modifier.size(19.dp))
                            Column {
                                Text("CBT Negative-Marking Calculator", style = MaterialTheme.typography.titleMedium, color = colors.ink)
                                Text(
                                    text = "${selectedScheme.label} · Score ${String.format(Locale.US, "%.2f", rawScore)} (${String.format(Locale.US, "%.0f%%", accuracy)})",
                                    fontFamily = MonoFont,
                                    fontSize = 11.sp,
                                    color = colors.inkSoft
                                )
                            }
                        }
                        Icon(
                            imageVector = if (scoreCalcExpanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                            contentDescription = "Toggle score calculator",
                            tint = colors.ink
                        )
                    }

                    AnimatedVisibility(visible = scoreCalcExpanded) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 16.dp, end = 16.dp, bottom = 16.dp)
                        ) {
                            PerforatedDivider()
                            Spacer(Modifier.height(10.dp))

                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                MARKING_SCHEMES.forEach { scheme ->
                                    FilterPaperTab(
                                        label = scheme.label,
                                        selected = selectedScheme.id == scheme.id,
                                        onClick = { selectedScheme = scheme },
                                        modifier = Modifier.testTag("score_scheme_${scheme.id}")
                                    )
                                }
                            }

                            Spacer(Modifier.height(10.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = correctInput,
                                    onValueChange = { correctInput = it.filter { ch -> ch.isDigit() } },
                                    label = { Text("Correct Answers") },
                                    singleLine = true,
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.weight(1f).testTag("score_correct_input")
                                )
                                OutlinedTextField(
                                    value = wrongInput,
                                    onValueChange = { wrongInput = it.filter { ch -> ch.isDigit() } },
                                    label = { Text("Wrong Answers") },
                                    singleLine = true,
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.weight(1f).testTag("score_wrong_input")
                                )
                            }

                            Spacer(Modifier.height(12.dp))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(colors.surfaceSubtle)
                                    .border(0.75.dp, colors.rule, RoundedCornerShape(10.dp))
                                    .padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column {
                                    Text("RAW SCORE", fontFamily = MonoFont, fontSize = 10.sp, color = colors.inkMuted)
                                    Text(
                                        text = String.format(Locale.US, "%.2f", rawScore),
                                        style = MaterialTheme.typography.headlineMedium,
                                        color = colors.verified
                                    )
                                }
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text("ACCURACY", fontFamily = MonoFont, fontSize = 10.sp, color = colors.inkMuted)
                                    Text(
                                        text = String.format(Locale.US, "%.1f%%", accuracy),
                                        style = MaterialTheme.typography.titleLarge,
                                        color = colors.ink
                                    )
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text("NEG. LOST", fontFamily = MonoFont, fontSize = 10.sp, color = colors.inkMuted)
                                    Text(
                                        text = String.format(Locale.US, "-%.2f", penalty),
                                        style = MaterialTheme.typography.titleLarge,
                                        color = colors.stampRed
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // What Next? · $0 Career & Degree Counselor (IGNOU, DU SOL, NATS/NAPS, SWAYAM)
        item(key = "career_counselor_card") {
            val matchedPaths = remember(selectedQual, selectedCounselorTrack) {
                CareerCounselorCatalog.matchFor(selectedQual, selectedCounselorTrack)
            }
            PaperCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 760.dp)
                    .testTag("career_counselor_card"),
                contentPadding = PaddingValues(16.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            tactile.tick()
                            counselorExpanded = !counselorExpanded
                        },
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(colors.iris.copy(alpha = 0.12f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Filled.Explore, contentDescription = null, tint = colors.iris)
                        }
                        Column {
                            Text(
                                text = "What Next? Career Counselor",
                                style = MaterialTheme.typography.titleMedium,
                                color = colors.ink
                            )
                            Text(
                                text = "IGNOU · DU SOL · NATS/NAPS · Free Govt Skills (${matchedPaths.size} matches)",
                                fontFamily = MonoFont,
                                fontSize = 10.5.sp,
                                color = colors.inkMuted
                            )
                        }
                    }
                    Icon(
                        imageVector = if (counselorExpanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                        contentDescription = null,
                        tint = colors.inkSoft
                    )
                }

                AnimatedVisibility(visible = counselorExpanded) {
                    Column(
                        modifier = Modifier.padding(top = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            CounselorTrack.entries.forEach { tr ->
                                FilterPaperTab(
                                    label = tr.label,
                                    selected = selectedCounselorTrack == tr,
                                    onClick = {
                                        tactile.tick()
                                        selectedCounselorTrack = tr
                                    }
                                )
                            }
                        }

                        matchedPaths.forEach { path ->
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(colors.surfaceSubtle)
                                    .border(0.75.dp, colors.rule, RoundedCornerShape(10.dp))
                                    .clickable {
                                        tactile.tick()
                                        runCatching { uriHandler.openUri(path.officialUrl) }
                                    }
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = path.badge,
                                    fontFamily = MonoFont,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 10.sp,
                                    color = colors.verified
                                )
                                Text(
                                    text = path.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.ink
                                )
                                Text(
                                    text = path.summary,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.inkSoft
                                )
                                Text(
                                    text = "${path.meta} · Tap to open official portal ↗",
                                    fontFamily = MonoFont,
                                    fontSize = 10.sp,
                                    color = colors.omr
                                )
                            }
                        }

                        InkSecondaryButton(
                            onClick = {
                                tactile.stamp()
                                CareerPlanExport.sharePlan(context, liveProfile)
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Export Career Plan (.txt)", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }
        }

        // Independence disclaimer footer
        item(key = "independence_footer") {
            Text(
                text = "JobDedo is an independent student utility and is not affiliated with UPSC, SSC, NTA, IBPS, RRB, or any government body. Always confirm final dates and relaxations on the official notification.",
                fontFamily = MonoFont,
                fontSize = 10.5.sp,
                color = colors.inkMuted,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 760.dp)
                    .padding(horizontal = 4.dp, vertical = 4.dp)
            )
        }
    }
}

@Composable
private fun ProfileSummaryPill(
    text: String,
    highlighted: Boolean
) {
    val colors = LocalExamHallColors.current
    Text(
        text = text,
        fontFamily = MonoFont,
        fontWeight = FontWeight.SemiBold,
        fontSize = 10.5.sp,
        color = if (highlighted) colors.omr else colors.inkSoft,
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(if (highlighted) colors.omr.copy(alpha = 0.11f) else colors.surfaceSubtle)
            .border(0.8.dp, if (highlighted) colors.omr else colors.rule, RoundedCornerShape(6.dp))
            .padding(horizontal = 7.dp, vertical = 3.dp)
    )
}

@Composable
private fun EligibilityMatrixRow(
    row: EligibilityExamRowUi,
    onClick: () -> Unit
) {
    val colors = LocalExamHallColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 48.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(colors.paper)
            .border(0.8.dp, colors.rule, RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.weight(1f)
        ) {
            RoleEmblemBadge(
                archetype = row.archetype,
                size = 28.dp,
                familyId = row.familyId,
                title = row.familyName
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = row.familyName,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = buildString {
                        append(row.orgAbbr)
                        if (row.daysLeft != null) append(" · ${row.daysLeft}d left")
                    },
                    fontFamily = MonoFont,
                    fontSize = 10.sp,
                    color = colors.inkMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        Text(
            text = row.marginLabel,
            fontFamily = MonoFont,
            fontWeight = FontWeight.Bold,
            fontSize = 10.5.sp,
            color = if (row.isEligible) colors.verified else colors.stampRed,
            modifier = Modifier
                .clip(RoundedCornerShape(5.dp))
                .background(
                    if (row.isEligible) colors.verified.copy(alpha = 0.11f)
                    else colors.stampRed.copy(alpha = 0.10f)
                )
                .padding(horizontal = 7.dp, vertical = 3.dp)
        )
    }
}

private fun OverlapCandidateUi.toBookmarkRequest(): ReminderSheetRequest = ReminderSheetRequest(
    familyId = familyId,
    noticeId = noticeId,
    title = familyName,
    stageLabel = stageLabel,
    targetDateIso = eventDateIso,
    initialDaysBefore = if (daysLeft != null && daysLeft > 0) minOf(10, daysLeft) else 7
)
