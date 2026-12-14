package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.notify.IstTime
import com.example.ui.theme.BodyFont
import com.example.ui.theme.LocalExamHallColors
import com.example.ui.theme.MonoFont
import kotlinx.coroutines.delay

/**
 * Compact crimson/amber editorial dot strip for Hero / Onboarding accents.
 */
@Composable
fun HeroOmrStrip(modifier: Modifier = Modifier) {
    val colors = LocalExamHallColors.current
    val highlightIndices = remember { listOf(6, 13, 18, 21) }
    var revealedCount by remember { mutableStateOf(0) }

    LaunchedEffect(Unit) {
        for (i in 1..highlightIndices.size) {
            delay(140L)
            revealedCount = i
        }
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val activeHighlights = highlightIndices.take(revealedCount).toSet()
        for (i in 0 until 22) {
            val isToday = i == 0
            val isOn = i in activeHighlights
            val bg by animateColorAsState(
                targetValue = when {
                    isToday -> colors.highlighter
                    isOn -> colors.omr
                    else -> colors.paperElevated
                },
                label = "hero_dot_$i"
            )
            Box(
                modifier = Modifier
                    .size(12.dp)
                    .clip(CircleShape)
                    .background(bg)
                    .border(
                        width = if (isToday) 1.5.dp else 1.dp,
                        color = if (isToday || isOn) colors.ink.copy(alpha = 0.85f) else colors.ruleStrong,
                        shape = CircleShape
                    )
            )
        }
    }
}

/**
 * Refined Editorial Alert & OMR Strip:
 * - At rest, matches the sleek reference bar:
 *     [Gold Bell Dot] [Crimson Flame Dot] | "Tap any dot to inspect & set alert"   [Remind] [Bookmark]
 * - Tapping the dots or prompt smoothly expands the full day-by-day OMR bubble timeline
 *   to inspect any lead time and arm an exact-day alert or sync to Calendar.
 */
@Composable
fun InteractiveOmrBubbleStrip(
    noticeId: String,
    eventDateIso: String,
    eventDateHuman: String,
    daysLeft: Int,
    pickedDaysBefore: Int?,
    onBubblePicked: (daysBefore: Int) -> Unit,
    onSyncCalendar: (() -> Unit)? = null,
    isBookmarked: Boolean? = null,
    onToggleBookmark: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val colors = LocalExamHallColors.current
    val haptic = LocalHapticFeedback.current
    val targetDate = remember(eventDateIso) { IstTime.parseIsoDate(eventDateIso) }
    val canRemind = daysLeft > 1
    val bubbleCount = remember(daysLeft) { daysLeft.coerceIn(1, 30) + 1 }

    var dotsExpanded by remember(noticeId) { mutableStateOf(false) }
    var inspectedDays by remember(noticeId, pickedDaysBefore) { mutableStateOf<Int?>(null) }
    val activeDays = inspectedDays ?: pickedDaysBefore

    val readoutText = remember(activeDays, inspectedDays, pickedDaysBefore, targetDate, eventDateHuman, canRemind) {
        when {
            !canRemind -> if (daysLeft <= 0) "Closes today · apply directly" else "Closes tomorrow · apply directly"
            inspectedDays != null && targetDate != null -> {
                val d = inspectedDays!!
                val rem = targetDate.minusDays(d.toLong())
                if (d == 0) "Closes · $eventDateHuman"
                else "${d}d before · ${IstTime.formatHumanDate(rem)}"
            }
            pickedDaysBefore != null && targetDate != null -> {
                val rem = targetDate.minusDays(pickedDaysBefore.toLong())
                "Alert ${pickedDaysBefore}d before · ${IstTime.formatHumanDate(rem)}"
            }
            else -> "Tap any dot to inspect & set alert"
        }
    }

    val chosenLead = (inspectedDays?.takeIf { it > 1 })
        ?: (pickedDaysBefore ?: 7.coerceAtMost(daysLeft.coerceAtLeast(2)))
    val isPreviewing = inspectedDays != null && inspectedDays!! > 0
    val isArmed = pickedDaysBefore != null && !isPreviewing

    Column(modifier = modifier.fillMaxWidth()) {
        // Primary sleek editorial footer row
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            // Left: Two tactile signal dots + vertical hairline + clickable prompt
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .weight(1f)
                    .defaultMinSize(minHeight = 36.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(enabled = canRemind) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        dotsExpanded = !dotsExpanded
                    }
                    .padding(end = 6.dp, top = 2.dp, bottom = 2.dp)
            ) {
                // Amber-gold reminder dot
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(colors.highlighter)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Notifications,
                        contentDescription = "Inspect reminder dots",
                        tint = Color.White,
                        modifier = Modifier.size(12.dp)
                    )
                }
                Spacer(Modifier.width(6.dp))
                // Crimson urgent / deadline flame dot
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(colors.omr)
                ) {
                    Icon(
                        imageVector = Icons.Filled.LocalFireDepartment,
                        contentDescription = "Deadline urgency dot",
                        tint = Color.White,
                        modifier = Modifier.size(13.dp)
                    )
                }

                Spacer(Modifier.width(9.dp))
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .height(18.dp)
                        .background(colors.ruleStrong)
                )
                Spacer(Modifier.width(9.dp))

                Text(
                    text = readoutText,
                    fontFamily = BodyFont,
                    fontSize = 11.5.sp,
                    fontWeight = if (activeDays != null) FontWeight.SemiBold else FontWeight.Normal,
                    color = when {
                        activeDays == 0 -> colors.omr
                        activeDays != null -> colors.ink
                        else -> colors.inkSoft
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Right: Sleek [Remind] button + [Bookmark] (or [Calendar]) icon button
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val btnBg = when {
                    isPreviewing -> colors.omr
                    isArmed -> colors.omr.copy(alpha = 0.12f)
                    else -> colors.paperElevated
                }
                val btnBorder = when {
                    isPreviewing || isArmed -> colors.omr
                    else -> colors.ruleStrong
                }
                val btnInk = when {
                    isPreviewing -> Color.White
                    isArmed -> colors.omr
                    else -> colors.ink
                }

                if (canRemind) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        modifier = Modifier
                            .defaultMinSize(minHeight = 36.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(btnBg)
                            .border(1.dp, btnBorder, RoundedCornerShape(10.dp))
                            .clickable { onBubblePicked(chosenLead) }
                            .testTag("omr_arm_alarm_$noticeId")
                            .padding(horizontal = 11.dp, vertical = 6.dp)
                    ) {
                        Icon(
                            imageVector = if (isArmed || isPreviewing) Icons.Filled.Notifications else Icons.Outlined.Notifications,
                            contentDescription = "Set mobile reminder",
                            tint = btnInk,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = when {
                                isPreviewing -> "Set ${inspectedDays}d"
                                isArmed -> "${pickedDaysBefore}d on"
                                else -> "Remind"
                            },
                            fontFamily = BodyFont,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 12.sp,
                            color = btnInk
                        )
                    }
                }

                if (onToggleBookmark != null && isBookmarked != null) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(36.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (isBookmarked) colors.omr.copy(alpha = 0.10f) else colors.paperElevated)
                            .border(
                                1.dp,
                                if (isBookmarked) colors.omr else colors.ruleStrong,
                                RoundedCornerShape(10.dp)
                            )
                            .clickable(onClick = onToggleBookmark)
                            .testTag("omr_bookmark_$noticeId")
                    ) {
                        Icon(
                            imageVector = if (isBookmarked) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder,
                            contentDescription = if (isBookmarked) "Remove bookmark" else "Bookmark exam",
                            tint = if (isBookmarked) colors.omr else colors.ink,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                } else if (onSyncCalendar != null) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(36.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(colors.paperElevated)
                            .border(1.dp, colors.ruleStrong, RoundedCornerShape(10.dp))
                            .clickable(onClick = onSyncCalendar)
                            .testTag("omr_sync_cal_$noticeId")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.CalendarMonth,
                            contentDescription = "Sync to calendar",
                            tint = colors.ink,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }

        // Expandable Interactive Day-by-Day OMR Dots
        AnimatedVisibility(visible = canRemind && dotsExpanded) {
            Column(modifier = Modifier.fillMaxWidth().padding(top = 10.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(vertical = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val maxLead = bubbleCount - 1
                    for (idx in 0 until bubbleCount) {
                        val leadDays = maxLead - idx
                        val isToday = idx == 0 && daysLeft <= 30
                        val isDeadline = leadDays == 0
                        val isSaved = !isDeadline && pickedDaysBefore == leadDays
                        val isInspected = inspectedDays == leadDays
                        val isActive = isInspected || (inspectedDays == null && isSaved)

                        val fillColor by animateColorAsState(
                            targetValue = when {
                                isDeadline -> colors.omr
                                isActive -> colors.ink
                                isToday -> colors.highlighter
                                else -> colors.paper
                            },
                            label = "omr_fill_${noticeId}_$leadDays"
                        )
                        val scale by animateFloatAsState(
                            targetValue = if (isActive || isDeadline) 1.1f else 1f,
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioMediumBouncy,
                                stiffness = Spring.StiffnessMedium
                            ),
                            label = "omr_scale_${noticeId}_$leadDays"
                        )

                        val remLabel = remember(targetDate, leadDays, eventDateHuman) {
                            if (isDeadline) "Target date: $eventDateHuman"
                            else {
                                val remDateStr = targetDate?.minusDays(leadDays.toLong())
                                    ?.let { IstTime.formatHumanDate(it) } ?: ""
                                "$leadDays days before ($remDateStr)"
                            }
                        }

                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(28.dp)
                                .testTag("omr_bubble_${noticeId}_$leadDays")
                                .semantics { contentDescription = remLabel }
                                .clickable(role = Role.RadioButton) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    if (isDeadline) {
                                        inspectedDays = 0
                                    } else if (inspectedDays == leadDays) {
                                        onBubblePicked(leadDays)
                                    } else {
                                        inspectedDays = leadDays
                                    }
                                }
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(22.dp)
                                    .scale(scale)
                                    .clip(CircleShape)
                                    .background(fillColor)
                                    .border(
                                        width = if (isActive || isDeadline || isToday) 1.5.dp else 1.dp,
                                        color = when {
                                            isDeadline -> colors.omrDeep
                                            isActive -> colors.omr
                                            isToday -> colors.ink
                                            else -> colors.ruleStrong
                                        },
                                        shape = CircleShape
                                    )
                            ) {
                                when {
                                    isDeadline -> {
                                        Box(
                                            modifier = Modifier
                                                .size(6.dp)
                                                .clip(CircleShape)
                                                .background(Color.White)
                                        )
                                    }
                                    isActive -> {
                                        Text(
                                            text = "$leadDays",
                                            fontFamily = MonoFont,
                                            fontSize = 8.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = colors.paperElevated
                                        )
                                    }
                                    isToday -> {
                                        Text(
                                            text = "T",
                                            fontFamily = MonoFont,
                                            fontSize = 8.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = colors.highlighterInk
                                        )
                                    }
                                    leadDays in setOf(30, 21, 14, 10, 7, 3, 1) -> {
                                        Text(
                                            text = "$leadDays",
                                            fontFamily = MonoFont,
                                            fontSize = 8.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = colors.inkSoft
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                if (onSyncCalendar != null) {
                    Spacer(Modifier.height(6.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = onSyncCalendar)
                            .padding(horizontal = 4.dp, vertical = 4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.CalendarMonth,
                            contentDescription = "Add to device calendar",
                            tint = colors.omr,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "Add $eventDateHuman to device calendar",
                            fontFamily = MonoFont,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.omr
                        )
                    }
                }
            }
        }
    }
}
