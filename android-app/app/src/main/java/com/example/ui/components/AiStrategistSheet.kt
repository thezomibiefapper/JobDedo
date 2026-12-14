package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.ai.AiStrategistRequest
import com.example.ui.theme.DisplayFont
import com.example.ui.theme.LocalExamHallColors
import com.example.ui.theme.MonoFont
import com.example.ui.viewmodel.AiBriefUiState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AiStrategistSheet(
    state: AiBriefUiState,
    onRetry: (AiStrategistRequest, Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    if (state is AiBriefUiState.Idle) return

    val colors = LocalExamHallColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val borderCol = if (colors.isNight) colors.ruleStrong else colors.ink

    val activeRequest = when (state) {
        is AiBriefUiState.Loading -> state.request
        is AiBriefUiState.Streaming -> state.request
        is AiBriefUiState.Success -> state.request
        is AiBriefUiState.Error -> state.request
        AiBriefUiState.Idle -> return
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.paperElevated,
        contentColor = colors.ink,
        shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 6.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header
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
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(colors.iris.copy(alpha = 0.14f))
                            .border(1.2.dp, colors.iris, RoundedCornerShape(8.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AutoAwesome,
                            contentDescription = null,
                            tint = colors.iris,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Column {
                        Text(
                            text = "JOBDEDO AI STRATEGIST",
                            fontFamily = MonoFont,
                            fontWeight = FontWeight.Bold,
                            fontSize = 10.sp,
                            letterSpacing = 0.7.sp,
                            color = colors.iris
                        )
                        Text(
                            text = activeRequest.examTitle,
                            fontFamily = DisplayFont,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 18.sp,
                            color = colors.ink,
                            maxLines = 2
                        )
                    }
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("ai_sheet_close_btn")
                ) {
                    Icon(Icons.Filled.Close, contentDescription = "Close AI brief", tint = colors.inkSoft)
                }
            }

            when (state) {
                is AiBriefUiState.Loading, is AiBriefUiState.Streaming -> {
                    val chars = (state as? AiBriefUiState.Streaming)?.receivedChars ?: 0
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(colors.paper)
                            .border(1.4.dp, borderCol, RoundedCornerShape(12.dp))
                            .padding(20.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            CircularProgressIndicator(
                                color = colors.iris,
                                strokeWidth = 2.5.dp,
                                modifier = Modifier.size(28.dp)
                            )
                            Spacer(Modifier.height(12.dp))
                            Text(
                                text = if (chars > 0) "Drafting structured brief ($chars chars)…"
                                else "Analyzing rules, eligibility & days-left sprint…",
                                style = MaterialTheme.typography.titleMedium,
                                color = colors.ink
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "JobDedo AI · Personalized to your profile & saved exams",
                                fontFamily = MonoFont,
                                fontSize = 11.sp,
                                color = colors.inkMuted
                            )
                        }
                    }
                }

                is AiBriefUiState.Error -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(colors.stampRed.copy(alpha = 0.08f))
                            .border(1.4.dp, colors.stampRed, RoundedCornerShape(12.dp))
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Filled.WarningAmber, contentDescription = null, tint = colors.stampRed)
                            Text(
                                text = "Could not load AI brief",
                                style = MaterialTheme.typography.titleMedium,
                                color = colors.stampRed
                            )
                        }
                        Text(
                            text = state.message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.ink
                        )
                        InkPrimaryButton(
                            onClick = { onRetry(activeRequest, true) },
                            modifier = Modifier.testTag("ai_sheet_retry_btn")
                        ) {
                            Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Retry AI Analysis", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }

                is AiBriefUiState.Success -> {
                    val brief = state.brief

                    // 1. Plain-English Eligibility Verdict
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(colors.verified.copy(alpha = 0.08f))
                            .border(1.4.dp, colors.verified, RoundedCornerShape(12.dp))
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "ELIGIBILITY VERDICT",
                            fontFamily = MonoFont,
                            fontWeight = FontWeight.Bold,
                            fontSize = 10.5.sp,
                            letterSpacing = 0.7.sp,
                            color = colors.verified
                        )
                        Text(
                            text = brief.eligibilityVerdict,
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.ink
                        )
                    }

                    // 2. Hidden Rules & Traps
                    if (brief.hiddenTraps.isNotEmpty()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(colors.paper)
                                .border(1.4.dp, borderCol, RoundedCornerShape(12.dp))
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "HIDDEN RULES & TRAPS TO WATCH",
                                fontFamily = MonoFont,
                                fontWeight = FontWeight.Bold,
                                fontSize = 10.5.sp,
                                letterSpacing = 0.7.sp,
                                color = colors.omr
                            )
                            brief.hiddenTraps.forEach { trap ->
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .padding(top = 6.dp)
                                            .size(6.dp)
                                            .clip(CircleShape)
                                            .background(colors.omr)
                                    )
                                    Text(
                                        text = trap,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = colors.ink
                                    )
                                }
                            }
                        }
                    }

                    // 3. Multi-Exam Leverage
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(colors.iris.copy(alpha = 0.08f))
                            .border(1.4.dp, colors.iris, RoundedCornerShape(12.dp))
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Text(
                            text = "MULTI-EXAM LEVERAGE",
                            fontFamily = MonoFont,
                            fontWeight = FontWeight.Bold,
                            fontSize = 10.5.sp,
                            letterSpacing = 0.7.sp,
                            color = colors.iris
                        )
                        Text(
                            text = brief.multiExamLeverage,
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.ink
                        )
                    }

                    // 4. Days-Left Study Sprint
                    if (brief.sprintPhases.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = activeRequest.daysLeft?.let { "${it}-DAY STUDY SPRINT" } ?: "STUDY SPRINT ROADMAP",
                                fontFamily = MonoFont,
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp,
                                letterSpacing = 0.7.sp,
                                color = colors.inkMuted
                            )
                            brief.sprintPhases.forEachIndexed { idx, phase ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(colors.paper)
                                        .border(1.2.dp, borderCol, RoundedCornerShape(10.dp))
                                        .padding(12.dp),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(26.dp)
                                            .clip(CircleShape)
                                            .background(colors.ink),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = "${idx + 1}",
                                            fontFamily = MonoFont,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 12.sp,
                                            color = colors.paperElevated
                                        )
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = phase.windowLabel.uppercase(),
                                            fontFamily = MonoFont,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 10.sp,
                                            color = colors.omr
                                        )
                                        Text(
                                            text = phase.focusTitle,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = colors.ink
                                        )
                                        Spacer(Modifier.height(2.dp))
                                        Text(
                                            text = phase.actionPlan,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = colors.inkSoft
                                        )
                                    }
                                }
                            }
                        }
                    }

                    PerforatedDivider()

                    // Cache status + Refresh button + Official Disclaimer
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (brief.fromCache) {
                                "Cached offline · ${brief.generatedAtLabel}"
                            } else {
                                "Generated now · ${brief.generatedAtLabel}"
                            },
                            fontFamily = MonoFont,
                            fontSize = 10.5.sp,
                            color = colors.inkMuted
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .clickable { onRetry(activeRequest, true) }
                                .testTag("ai_sheet_refresh_btn")
                                .padding(horizontal = 8.dp, vertical = 6.dp)
                        ) {
                            Icon(Icons.Filled.Refresh, contentDescription = "Refresh AI brief", tint = colors.iris, modifier = Modifier.size(14.dp))
                            Text(
                                text = "Refresh",
                                fontFamily = MonoFont,
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.5.sp,
                                color = colors.iris
                            )
                        }
                    }

                    Text(
                        text = "AI summary for quick guidance only — always verify final clauses on the official notification portal.",
                        fontFamily = MonoFont,
                        fontSize = 10.sp,
                        color = colors.inkMuted
                    )
                }

                AiBriefUiState.Idle -> Unit
            }

            Spacer(Modifier.height(8.dp))
        }
    }
}
