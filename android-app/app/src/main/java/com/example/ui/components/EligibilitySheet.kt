package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.EligibilityStatus
import com.example.data.model.ExamIntelligenceCatalog
import com.example.data.model.QualificationLevel
import com.example.data.model.ReservationCategory
import com.example.data.model.StudentProfile
import com.example.ui.screens.openExternalUrl
import com.example.ui.theme.LocalExamHallColors
import com.example.ui.theme.MonoFont

data class ExamSheetTarget(
    val familyId: String,
    val title: String,
    val officialUrl: String
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EligibilitySheet(
    target: ExamSheetTarget,
    profile: StudentProfile,
    onSaveProfile: (StudentProfile) -> Unit,
    onOpenSyllabus: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = LocalExamHallColors.current
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val intel = remember(target.familyId, target.title) {
        ExamIntelligenceCatalog.get(target.familyId, target.title)
    }

    var dobInput by remember(profile.dobIso) { mutableStateOf(profile.dobIso) }
    var selectedQual by remember(profile.qualification) { mutableStateOf(profile.qualification) }
    var selectedCat by remember(profile.category) { mutableStateOf(profile.category) }
    var showQuickEdit by remember(profile.isConfigured) { mutableStateOf(!profile.isConfigured) }

    val liveProfile = remember(dobInput, selectedQual, selectedCat, profile.homeStateCode, profile.degreeCode) {
        val keptDegree = if (selectedQual == profile.qualification && profile.degreeCode.isNotBlank()) {
            profile.degreeCode
        } else {
            com.example.data.model.DegreeSpecialisation.defaultFor(selectedQual).code
        }
        StudentProfile(dobInput, selectedQual, selectedCat, profile.homeStateCode, keptDegree)
    }
    val evaluation = remember(liveProfile, intel) {
        ExamIntelligenceCatalog.evaluateEligibility(liveProfile, intel)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.paperElevated,
        contentColor = colors.ink,
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
        dragHandle = null
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.88f)
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 16.dp)
        ) {
            // Top bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    EligibilityGlyph(tint = colors.verified, size = 18.dp)
                    Text(
                        text = "ELIGIBILITY & AGE CHECK",
                        fontFamily = MonoFont,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.5.sp,
                        letterSpacing = 0.8.sp,
                        color = colors.inkSoft
                    )
                }
                IconButton(onClick = onDismiss, modifier = Modifier.testTag("eligibility_sheet_close")) {
                    Icon(Icons.Filled.Close, contentDescription = "Close", tint = colors.inkSoft)
                }
            }

            Spacer(Modifier.height(6.dp))

            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Role Emblem + Exam Title
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    RoleEmblemBadge(
                        archetype = intel.archetype,
                        size = 48.dp,
                        familyId = target.familyId,
                        title = target.title
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(target.title, style = MaterialTheme.typography.titleLarge, color = colors.ink)
                        Text(intel.roleTagline, style = MaterialTheme.typography.bodyMedium, color = colors.inkSoft)
                        Text(
                            text = intel.payScaleHint,
                            fontFamily = MonoFont,
                            fontSize = 11.sp,
                            color = colors.highlighter
                        )
                    }
                }

                // Live Verdict Card
                val verdictColor = when (evaluation.status) {
                    EligibilityStatus.ELIGIBLE -> colors.verified
                    EligibilityStatus.INELIGIBLE -> colors.stampRed
                    else -> colors.amber
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(verdictColor.copy(alpha = if (colors.isNight) 0.12f else 0.09f))
                        .border(0.9.dp, verdictColor.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                        .padding(14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = evaluation.badgeText.uppercase(),
                            fontFamily = MonoFont,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            color = verdictColor
                        )
                        Text(
                            text = if (showQuickEdit) "Hide check" else "Edit DOB / Category",
                            fontFamily = MonoFont,
                            fontSize = 11.sp,
                            color = colors.ink,
                            modifier = Modifier
                                .clickable { showQuickEdit = !showQuickEdit }
                                .padding(4.dp)
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    evaluation.reasons.forEach { reason ->
                        Text("• $reason", style = MaterialTheme.typography.bodyMedium, color = colors.ink)
                    }
                }

                // Inline Quick Profile Check (saves locally - $0/month)
                if (showQuickEdit) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(colors.surfaceSubtle)
                            .border(0.75.dp, colors.rule, RoundedCornerShape(12.dp))
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "INSTANT PERSONAL CHECK (SAVED ON DEVICE)",
                            fontFamily = MonoFont,
                            fontWeight = FontWeight.Bold,
                            fontSize = 10.5.sp,
                            color = colors.inkSoft
                        )
                        OutlinedTextField(
                            value = dobInput,
                            onValueChange = { dobInput = it },
                            label = { Text("Date of Birth (YYYY-MM-DD, e.g. 2002-05-14)") },
                            singleLine = true,
                            shape = RoundedCornerShape(10.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = colors.omr,
                                unfocusedBorderColor = colors.ruleStrong
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("elig_dob_input")
                        )
                        Text("Category (auto DoPT age relaxation)", fontFamily = MonoFont, fontSize = 11.sp, color = colors.inkSoft)
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            ReservationCategory.entries.forEach { cat ->
                                FilterPaperTab(
                                    label = if (cat.standardAgeRelaxationYears > 0) "${cat.code} (+${cat.standardAgeRelaxationYears}y)" else cat.code,
                                    selected = selectedCat == cat,
                                    onClick = { selectedCat = cat }
                                )
                            }
                        }
                        Text("Highest Qualification", fontFamily = MonoFont, fontSize = 11.sp, color = colors.inkSoft)
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            QualificationLevel.entries.forEach { q ->
                                FilterPaperTab(
                                    label = q.shortLabel,
                                    selected = selectedQual == q,
                                    onClick = { selectedQual = q }
                                )
                            }
                        }
                        InkPrimaryButton(
                            onClick = {
                                onSaveProfile(liveProfile)
                                showQuickEdit = false
                            },
                            modifier = Modifier.testTag("elig_save_profile_btn")
                        ) {
                            Text("Save My Profile & Apply Across Board", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }

                // Official Criteria Breakdown
                EligibilityRowItem("Minimum Qualification", intel.eligibility.qualificationSummary)
                EligibilityRowItem(
                    label = "Age Limit (General)",
                    value = buildString {
                        if (intel.eligibility.maxAgeGeneral == null) {
                            append("${intel.eligibility.minAge}+ yrs (No upper age limit)")
                        } else {
                            append("${intel.eligibility.minAge} – ${intel.eligibility.maxAgeGeneral} yrs")
                            if (intel.eligibility.noCategoryRelaxation) {
                                append(" · no category relaxation")
                            } else {
                                append(" · OBC +3y · SC/ST +5y · PwBD +10y")
                            }
                        }
                        append("\n${intel.eligibility.ageCutoffRule}")
                    }
                )
                EligibilityRowItem("Attempts Allowed", intel.eligibility.attemptsGeneral)
                EligibilityRowItem("Application Fee", intel.eligibility.applicationFee)

                if (intel.eligibility.specialRequirements.isNotEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(colors.surfaceSubtle)
                            .border(0.75.dp, colors.rule, RoundedCornerShape(10.dp))
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "PHYSICAL / SPECIAL REQUIREMENTS",
                            fontFamily = MonoFont,
                            fontWeight = FontWeight.Bold,
                            fontSize = 10.5.sp,
                            color = colors.amber
                        )
                        intel.eligibility.specialRequirements.forEach { req ->
                            Text("• $req", style = MaterialTheme.typography.bodyMedium, color = colors.ink)
                        }
                    }
                }
            }

            Spacer(Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                InkSecondaryButton(
                    onClick = {
                        onDismiss()
                        onOpenSyllabus()
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    SyllabusGlyph(tint = colors.iris, size = 15.dp)
                    Spacer(Modifier.width(6.dp))
                    Text("Syllabus", style = MaterialTheme.typography.labelLarge)
                }
                InkSecondaryButton(
                    onClick = { openExternalUrl(context, target.officialUrl.ifBlank { intel.officialSyllabusUrl }) },
                    highlighted = true,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Official Notice", style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

@Composable
private fun EligibilityRowItem(label: String, value: String) {
    val colors = LocalExamHallColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(colors.paper)
            .border(0.75.dp, colors.rule, RoundedCornerShape(10.dp))
            .padding(horizontal = 13.dp, vertical = 10.dp)
    ) {
        Text(
            text = label.uppercase(),
            fontFamily = MonoFont,
            fontWeight = FontWeight.Bold,
            fontSize = 10.sp,
            color = colors.inkMuted
        )
        Spacer(Modifier.height(3.dp))
        Text(value, style = MaterialTheme.typography.bodyMedium, color = colors.ink)
    }
}
