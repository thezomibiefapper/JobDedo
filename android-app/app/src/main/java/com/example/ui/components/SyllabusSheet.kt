package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.ExamIntelligenceCatalog
import com.example.ui.screens.openExternalUrl
import com.example.ui.theme.LocalExamHallColors
import com.example.ui.theme.MonoFont

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SyllabusSheet(
    target: ExamSheetTarget,
    completedUnits: Set<String>,
    onToggleUnit: (String) -> Unit,
    onOpenEligibility: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = LocalExamHallColors.current
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val intel = remember(target.familyId, target.title) {
        ExamIntelligenceCatalog.get(target.familyId, target.title)
    }

    val doneCount = intel.syllabusUnits.count { it.id in completedUnits }
    val totalCount = intel.syllabusUnits.size.coerceAtLeast(1)
    val progress = doneCount.toFloat() / totalCount.toFloat()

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
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SyllabusGlyph(tint = colors.iris, size = 18.dp)
                    Text(
                        text = "SYLLABUS & EXAM PATTERN",
                        fontFamily = MonoFont,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.5.sp,
                        letterSpacing = 0.8.sp,
                        color = colors.inkSoft
                    )
                }
                IconButton(onClick = onDismiss, modifier = Modifier.testTag("syllabus_sheet_close")) {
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
                // Header + Progress
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    RoleEmblemBadge(
                        archetype = intel.archetype,
                        size = 46.dp,
                        familyId = target.familyId,
                        title = target.title
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(target.title, style = MaterialTheme.typography.titleLarge, color = colors.ink)
                        Text(
                            text = "Prep checklist: $doneCount of ${intel.syllabusUnits.size} units complete (${(progress * 100).toInt()}%)",
                            fontFamily = MonoFont,
                            fontSize = 11.5.sp,
                            color = colors.iris
                        )
                    }
                }

                LinearProgressIndicator(
                    progress = { progress },
                    color = colors.iris,
                    trackColor = colors.surfaceSubtle,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(999.dp))
                )

                // Exam Pattern Stages
                Text(
                    text = "EXAM PATTERN & NEGATIVE MARKING",
                    fontFamily = MonoFont,
                    fontWeight = FontWeight.Bold,
                    fontSize = 10.5.sp,
                    color = colors.inkMuted
                )

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    intel.pattern.forEach { stage ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(colors.paper)
                                .border(0.75.dp, colors.rule, RoundedCornerShape(10.dp))
                                .padding(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(stage.name, style = MaterialTheme.typography.labelLarge, color = colors.ink, modifier = Modifier.weight(1f))
                                Text(
                                    text = stage.marks,
                                    fontFamily = MonoFont,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 11.5.sp,
                                    color = colors.omr
                                )
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "${stage.mode} · ${stage.duration} · Negative: ${stage.negativeMarking}",
                                fontFamily = MonoFont,
                                fontSize = 11.sp,
                                color = colors.inkSoft
                            )
                        }
                    }
                }

                // Interactive Checkable Syllabus Units
                Text(
                    text = "INTERACTIVE SYLLABUS CHECKLIST (TAP TO TICK)",
                    fontFamily = MonoFont,
                    fontWeight = FontWeight.Bold,
                    fontSize = 10.5.sp,
                    color = colors.inkMuted
                )

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    intel.syllabusUnits.forEach { unit ->
                        val checked = unit.id in completedUnits
                        Row(
                            verticalAlignment = Alignment.Top,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    if (checked) colors.verified.copy(alpha = if (colors.isNight) 0.10f else 0.08f)
                                    else colors.surfaceSubtle
                                )
                                .border(
                                    width = 0.8.dp,
                                    color = if (checked) colors.verified.copy(alpha = 0.45f) else colors.rule,
                                    shape = RoundedCornerShape(10.dp)
                                )
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onToggleUnit(unit.id)
                                }
                                .testTag("syllabus_unit_${unit.id}")
                                .padding(12.dp)
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .padding(top = 2.dp)
                                    .size(22.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(if (checked) colors.verified else Color.Transparent)
                                    .border(1.2.dp, if (checked) colors.verified else colors.ruleStrong, RoundedCornerShape(6.dp))
                            ) {
                                if (checked) {
                                    Icon(Icons.Filled.Check, contentDescription = "Completed", tint = Color.White, modifier = Modifier.size(14.dp))
                                }
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = unit.title,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = colors.ink,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = unit.weightageHint,
                                        fontFamily = MonoFont,
                                        fontSize = 10.5.sp,
                                        color = colors.iris
                                    )
                                }
                                Spacer(Modifier.height(3.dp))
                                Text(unit.subtopics, style = MaterialTheme.typography.bodyMedium, color = colors.inkSoft)
                            }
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
                        onOpenEligibility()
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    EligibilityGlyph(tint = colors.verified, size = 15.dp)
                    Spacer(Modifier.width(6.dp))
                    Text("Eligibility", style = MaterialTheme.typography.labelLarge)
                }
                InkSecondaryButton(
                    onClick = { openExternalUrl(context, intel.officialSyllabusUrl) },
                    highlighted = true,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Official PDF", style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}
