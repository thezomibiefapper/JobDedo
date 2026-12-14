package com.example.ui.screens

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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.DeadlineRowUi
import com.example.data.model.EligibilityStatus
import com.example.data.model.ExamIntelligenceCatalog
import com.example.data.model.ExamOverlapEngine
import com.example.data.model.FamilySummaryUi
import com.example.data.model.QualificationLevel
import com.example.data.model.ReservationCategory
import com.example.data.model.SectorTaxonomy
import com.example.data.model.StudentProfile
import com.example.notify.IstTime
import com.example.ui.components.BrandMarkDot
import com.example.ui.components.ExamPaperBackground
import com.example.ui.components.FilterPaperTab
import com.example.ui.components.InkPrimaryButton
import com.example.ui.components.InkSecondaryButton
import com.example.ui.components.PaperCard
import com.example.ui.components.PerforatedDivider
import com.example.ui.components.SearchableStateDropdown
import com.example.ui.components.rememberTactileFeedback
import com.example.ui.theme.BrandLogoFont
import com.example.ui.theme.DisplayFont
import com.example.ui.theme.EditorialSerifFont
import com.example.ui.theme.LocalExamHallColors
import com.example.ui.theme.MonoFont

/**
 * 10-Second First-Open Candidate Slip Onboarding:
 * Tap Age, Qualification, Category & State to unlock instant eligibility math,
 * with optional 1-tap Google Sign-In for cloud sync.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OnboardingSetupScreen(
    deadlines: List<DeadlineRowUi>,
    families: List<FamilySummaryUi>,
    onComplete: (StudentProfile) -> Unit,
    onSkip: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalExamHallColors.current
    val tactile = rememberTactileFeedback()
    val todayYear = remember { IstTime.today().year }

    var ageYears by remember { mutableIntStateOf(23) }
    var useExactDob by remember { mutableStateOf(false) }
    var exactDobInput by remember { mutableStateOf("${todayYear - 23}-06-15") }
    var selectedQual by remember { mutableStateOf(QualificationLevel.GRADUATE) }
    var selectedCat by remember { mutableStateOf(ReservationCategory.GENERAL) }
    var selectedStateCode by remember { mutableStateOf<String?>(null) }

    val resolvedDobIso = remember(ageYears, useExactDob, exactDobInput, todayYear) {
        if (useExactDob && IstTime.parseIsoDate(exactDobInput.trim()) != null) {
            exactDobInput.trim()
        } else {
            "${(todayYear - ageYears).coerceIn(1970, todayYear - 15)}-06-15"
        }
    }

    val draftProfile = remember(resolvedDobIso, selectedQual, selectedCat, selectedStateCode) {
        StudentProfile(
            dobIso = resolvedDobIso,
            qualification = selectedQual,
            category = selectedCat,
            homeStateCode = selectedStateCode
        )
    }

    val borderCol = if (colors.isNight) colors.ruleStrong else colors.ink

    ExamPaperBackground(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 620.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Top Row: Brand mark
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Start,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    BrandMarkDot(size = 34.dp)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = buildAnnotatedString {
                            withStyle(SpanStyle(color = colors.ink)) {
                                append("Job")
                            }
                            withStyle(SpanStyle(color = colors.omr)) {
                                append("Dedo")
                            }
                        },
                        fontFamily = BrandLogoFont,
                        fontWeight = FontWeight.Bold,
                        fontSize = 25.sp,
                        letterSpacing = (-0.1).sp,
                        maxLines = 1
                    )
                }

                // Editorial Headline
                Column {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.LockOpen,
                            contentDescription = null,
                            tint = colors.verified,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "NO LOGIN · NO PHONE · 10-SECOND SETUP",
                            fontFamily = MonoFont,
                            fontWeight = FontWeight.Bold,
                            fontSize = 10.5.sp,
                            letterSpacing = 0.7.sp,
                            color = colors.verified
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = buildAnnotatedString {
                            append("Every exam you ")
                            withStyle(
                                SpanStyle(
                                    fontFamily = EditorialSerifFont,
                                    fontStyle = FontStyle.Italic,
                                    fontWeight = FontWeight.Normal,
                                    background = if (colors.isNight) Color.Transparent else colors.highlighter.copy(alpha = 0.65f),
                                    color = if (colors.isNight) colors.highlighter else colors.ink
                                )
                            ) {
                                append("actually")
                            }
                            append(" qualify for.")
                        },
                        style = MaterialTheme.typography.displayMedium,
                        fontSize = 31.sp,
                        lineHeight = 35.sp,
                        color = colors.ink
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Stored only on your device. Unlock instant eligibility math and Multi-Exam Syllabus Overlap.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.inkSoft
                    )
                }

                // Candidate Slip Form Card
                PaperCard(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(16.dp)
                ) {
                    // 1. Age Quick Stepper (or Exact DOB toggle)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "1. YOUR AGE",
                            fontFamily = MonoFont,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp,
                            letterSpacing = 0.7.sp,
                            color = colors.inkMuted
                        )
                        Text(
                            text = if (useExactDob) "Use age slider" else "Enter exact DOB",
                            fontFamily = MonoFont,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp,
                            color = colors.omr,
                            modifier = Modifier
                                .clickable { useExactDob = !useExactDob }
                                .padding(horizontal = 4.dp, vertical = 4.dp)
                        )
                    }

                    Spacer(Modifier.height(8.dp))

                    if (!useExactDob) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(CircleShape)
                                        .background(colors.paper)
                                        .border(1.4.dp, borderCol, CircleShape)
                                        .clickable {
                                            if (ageYears > 16) {
                                                ageYears--
                                                exactDobInput = "${todayYear - ageYears}-06-15"
                                            }
                                        }
                                        .testTag("onboarding_age_minus"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Filled.Remove, contentDescription = "Decrease age", tint = colors.ink)
                                }

                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(
                                        text = "$ageYears",
                                        fontFamily = DisplayFont,
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 30.sp,
                                        lineHeight = 30.sp,
                                        color = colors.ink
                                    )
                                    Text(
                                        text = "YEARS OLD",
                                        fontFamily = MonoFont,
                                        fontSize = 9.sp,
                                        color = colors.inkMuted
                                    )
                                }

                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(CircleShape)
                                        .background(colors.paper)
                                        .border(1.4.dp, borderCol, CircleShape)
                                        .clickable {
                                            if (ageYears < 45) {
                                                ageYears++
                                                exactDobInput = "${todayYear - ageYears}-06-15"
                                            }
                                        }
                                        .testTag("onboarding_age_plus"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Filled.Add, contentDescription = "Increase age", tint = colors.ink)
                                }
                            }

                            // Fast-tap popular ages
                            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                listOf(19, 22, 25, 29).forEach { preset ->
                                    val selected = ageYears == preset
                                    Box(
                                        modifier = Modifier
                                            .defaultMinSize(minWidth = 36.dp, minHeight = 36.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(if (selected) colors.ink else colors.paper)
                                            .border(1.2.dp, borderCol, RoundedCornerShape(8.dp))
                                            .clickable {
                                                ageYears = preset
                                                exactDobInput = "${todayYear - preset}-06-15"
                                            }
                                            .padding(horizontal = 8.dp, vertical = 6.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = "$preset",
                                            fontFamily = MonoFont,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 11.5.sp,
                                            color = if (selected) colors.paperElevated else colors.ink
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                        OutlinedTextField(
                            value = exactDobInput,
                            onValueChange = { exactDobInput = it },
                            label = { Text("Date of Birth (YYYY-MM-DD)") },
                            singleLine = true,
                            shape = RoundedCornerShape(10.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = colors.omr,
                                unfocusedBorderColor = colors.ruleStrong
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("onboarding_dob_input")
                        )
                    }

                    Spacer(Modifier.height(14.dp))
                    PerforatedDivider()
                    Spacer(Modifier.height(12.dp))

                    // 2. Highest Qualification
                    Text(
                        text = "2. HIGHEST QUALIFICATION",
                        fontFamily = MonoFont,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                        letterSpacing = 0.7.sp,
                        color = colors.inkMuted
                    )
                    Spacer(Modifier.height(8.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        QualificationLevel.entries.forEach { q ->
                            FilterPaperTab(
                                label = q.shortLabel,
                                selected = selectedQual == q,
                                onClick = { selectedQual = q },
                                modifier = Modifier.testTag("onboarding_qual_${q.name}")
                            )
                        }
                    }

                    Spacer(Modifier.height(14.dp))
                    PerforatedDivider()
                    Spacer(Modifier.height(12.dp))

                    // 3. Category (DoPT Age Relaxation)
                    Text(
                        text = "3. CATEGORY (AGE RELAXATION)",
                        fontFamily = MonoFont,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                        letterSpacing = 0.7.sp,
                        color = colors.inkMuted
                    )
                    Spacer(Modifier.height(8.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        ReservationCategory.entries.forEach { cat ->
                            val label = if (cat.standardAgeRelaxationYears > 0) {
                                "${cat.code} +${cat.standardAgeRelaxationYears}y"
                            } else {
                                cat.code
                            }
                            FilterPaperTab(
                                label = label,
                                selected = selectedCat == cat,
                                onClick = { selectedCat = cat },
                                modifier = Modifier.testTag("onboarding_cat_${cat.code}")
                            )
                        }
                    }

                    Spacer(Modifier.height(14.dp))
                    PerforatedDivider()
                    Spacer(Modifier.height(12.dp))

                    // 4. Optional Home State (Searchable Dropdown)
                    Text(
                        text = "4. HOME STATE / UT (OPTIONAL)",
                        fontFamily = MonoFont,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                        letterSpacing = 0.7.sp,
                        color = colors.inkMuted
                    )
                    Spacer(Modifier.height(8.dp))
                    SearchableStateDropdown(
                        selectedStateCode = selectedStateCode,
                        onSelectStateCode = { selectedStateCode = it },
                        placeholder = "All India (tap to search state)",
                        testTagPrefix = "onboarding_state_picker"
                    )
                }

                // Live Eligibility & 1-Prep Overlap Preview Banner
                val liveMatchCount = remember(deadlines, draftProfile) {
                    deadlines.count { row ->
                        val stateOk = draftProfile.homeStateCode == null ||
                            row.stateCode == null ||
                            row.stateCode == draftProfile.homeStateCode
                        if (!stateOk) return@count false
                        val intel = ExamIntelligenceCatalog.get(row.familyId, row.title)
                        ExamIntelligenceCatalog.evaluateEligibility(draftProfile, intel).status == EligibilityStatus.ELIGIBLE
                    }
                }
                val smartTargetId = remember(selectedQual) {
                    when (selectedQual) {
                        QualificationLevel.BTECH_SCIENCE -> "gate"
                        QualificationLevel.TWELFTH -> "upsc-nda"
                        QualificationLevel.TENTH -> "ssc-mts"
                        QualificationLevel.POSTGRAD -> "ugc-net"
                        else -> "upsc-cse"
                    }
                }
                val topOverlap = remember(smartTargetId, families, deadlines, draftProfile) {
                    ExamOverlapEngine.computeOverlapList(
                        targetFamilyId = smartTargetId,
                        profile = draftProfile,
                        families = families,
                        deadlines = deadlines
                    ).firstOrNull { it.familyId != smartTargetId && it.overlapPercent >= 40 }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.verified.copy(alpha = if (colors.isNight) 0.14f else 0.08f))
                        .border(1.2.dp, colors.verified.copy(alpha = 0.55f), RoundedCornerShape(12.dp))
                        .padding(horizontal = 14.dp, vertical = 12.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(
                            text = if (deadlines.isNotEmpty()) {
                                "$liveMatchCount verified upcoming exams match you"
                            } else {
                                "Instant eligibility & age-relaxation math ready"
                            },
                            fontFamily = MonoFont,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            color = colors.verified
                        )
                        if (topOverlap != null) {
                            Text(
                                text = "1-Prep Radar: ${topOverlap.overlapPercent}% syllabus overlap unlocks ${topOverlap.familyName} too.",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.inkSoft
                            )
                        }
                    }
                }

                // Bottom Action Row: Large Skip button beside Open My Eligible Radar button
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    InkSecondaryButton(
                        onClick = onSkip,
                        modifier = Modifier
                            .weight(0.9f)
                            .defaultMinSize(minHeight = 52.dp)
                            .testTag("onboarding_skip_btn")
                    ) {
                        Text(
                            text = "Skip",
                            style = MaterialTheme.typography.labelLarge,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    InkPrimaryButton(
                        onClick = {
                            tactile.stamp()
                            onComplete(draftProfile)
                        },
                        modifier = Modifier
                            .weight(1.6f)
                            .defaultMinSize(minHeight = 52.dp)
                            .testTag("onboarding_submit_btn")
                    ) {
                        Text(
                            text = "Open My Eligible Radar",
                            style = MaterialTheme.typography.labelLarge,
                            fontSize = 14.5.sp
                        )
                        Spacer(Modifier.width(8.dp))
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                Spacer(Modifier.height(8.dp))
            }
        }
    }
}
