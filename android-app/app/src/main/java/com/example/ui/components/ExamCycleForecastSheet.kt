package com.example.ui.components

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.CalendarContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.EventRepeat
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.data.ai.ExamCycleForecast
import com.example.data.ai.ExamCycleForecastRequest
import com.example.data.model.ExamIntelligenceCatalog
import com.example.notify.IstTime
import com.example.ui.theme.DisplayFont
import com.example.ui.theme.LocalExamHallColors
import com.example.ui.theme.MonoFont
import com.example.ui.viewmodel.CycleForecastUiState
import java.time.LocalTime
import java.time.ZonedDateTime

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExamCycleForecastSheet(
    state: CycleForecastUiState,
    onRetry: (ExamCycleForecastRequest, Boolean) -> Unit,
    onSchedulePreAlert: (
        forecast: ExamCycleForecast,
        daysBefore: Int,
        onSaved: (String?) -> Unit
    ) -> Unit,
    onOpenExamHub: ((String) -> Unit)? = null,
    onDismiss: () -> Unit
) {
    if (state is CycleForecastUiState.Idle) return

    val colors = LocalExamHallColors.current
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val borderCol = if (colors.isNight) colors.ruleStrong else colors.ink

    val activeRequest = when (state) {
        is CycleForecastUiState.Loading -> state.request
        is CycleForecastUiState.Streaming -> state.request
        is CycleForecastUiState.Success -> state.request
        is CycleForecastUiState.Error -> state.request
        CycleForecastUiState.Idle -> return
    }

    val archetype = remember(activeRequest.familyId, activeRequest.examName) {
        ExamIntelligenceCatalog.archetypeFor(activeRequest.familyId, activeRequest.examName)
    }

    var selectedDaysBefore by remember(activeRequest.familyId) { mutableIntStateOf(30) }
    var alertSavedLabel by remember(activeRequest.familyId) { mutableStateOf<String?>(null) }
    var alertSaved by remember(activeRequest.familyId) { mutableStateOf(false) }

    val hasNotifPermission = remember {
        mutableStateOf(
            Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
        )
    }

    val pendingForecastForPerm = remember { mutableStateOf<ExamCycleForecast?>(null) }
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotifPermission.value = granted
        pendingForecastForPerm.value?.let { fc ->
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            onSchedulePreAlert(fc, selectedDaysBefore) { label ->
                alertSavedLabel = label
                alertSaved = true
            }
            pendingForecastForPerm.value = null
        }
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
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    RoleEmblemBadge(
                        archetype = archetype,
                        size = 38.dp,
                        familyId = activeRequest.familyId,
                        title = activeRequest.examName
                    )
                    Column {
                        Text(
                            text = "AI CYCLE FORECAST · PRE-RELEASE ALERT",
                            fontFamily = MonoFont,
                            fontWeight = FontWeight.Bold,
                            fontSize = 10.sp,
                            letterSpacing = 0.7.sp,
                            color = colors.iris
                        )
                        Text(
                            text = activeRequest.examName,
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
                    modifier = Modifier.testTag("cycle_forecast_close_btn")
                ) {
                    Icon(Icons.Filled.Close, contentDescription = "Close cycle forecast", tint = colors.inkSoft)
                }
            }

            // Status Banner when no active notice is currently open
            if (!activeRequest.hasActiveNotice) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(colors.amber.copy(alpha = if (colors.isNight) 0.16f else 0.11f))
                        .border(1.dp, colors.amber.copy(alpha = 0.6f), RoundedCornerShape(8.dp))
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Filled.Schedule,
                        contentDescription = null,
                        tint = colors.amber,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "No live notification is open right now — AI analyzed the last release and typical annual cycle below.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.ink
                    )
                }
            }

            when (state) {
                is CycleForecastUiState.Loading, is CycleForecastUiState.Streaming -> {
                    val chars = (state as? CycleForecastUiState.Streaming)?.receivedChars ?: 0
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(colors.paper)
                            .border(1.4.dp, borderCol, RoundedCornerShape(12.dp))
                            .padding(22.dp),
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
                                text = if (chars > 0) "Estimating cycle timeline ($chars chars)…"
                                else "Checking last notification & typical release months…",
                                style = MaterialTheme.typography.titleMedium,
                                color = colors.ink
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "JobDedo AI · Analyzing official release cycles",
                                fontFamily = MonoFont,
                                fontSize = 11.sp,
                                color = colors.inkMuted
                            )
                        }
                    }
                }

                is CycleForecastUiState.Error -> {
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
                                text = "Could not load cycle forecast",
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
                            modifier = Modifier.testTag("cycle_forecast_retry_btn")
                        ) {
                            Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Retry AI Cycle Analysis", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }

                is CycleForecastUiState.Success -> {
                    val forecast = state.forecast
                    val daysToExpected = remember(forecast.nextExpectedDateIso) {
                        IstTime.daysUntil(forecast.nextExpectedDateIso)
                    }

                    // 1. Last Official Notification
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(colors.paper)
                            .border(1.4.dp, borderCol, RoundedCornerShape(12.dp))
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "LAST NOTIFICATION",
                                fontFamily = MonoFont,
                                fontWeight = FontWeight.Bold,
                                fontSize = 10.5.sp,
                                letterSpacing = 0.7.sp,
                                color = colors.inkMuted
                            )
                            RubberStamp(
                                text = forecast.cycleFrequency.take(18),
                                variant = StampVariant.EXPECTED
                            )
                        }
                        Text(
                            text = forecast.lastNotificationSummary,
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.ink
                        )
                    }

                    // 2. Typical Release Months + Next Expected Window
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(colors.iris.copy(alpha = if (colors.isNight) 0.14f else 0.08f))
                            .border(1.4.dp, colors.iris, RoundedCornerShape(12.dp))
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.EventRepeat,
                                contentDescription = null,
                                tint = colors.iris,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "USUAL RELEASE MONTHS",
                                fontFamily = MonoFont,
                                fontWeight = FontWeight.Bold,
                                fontSize = 10.5.sp,
                                letterSpacing = 0.7.sp,
                                color = colors.iris
                            )
                        }
                        Text(
                            text = forecast.typicalReleaseMonths,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = colors.ink
                        )
                        PerforatedDivider()
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "NEXT EXPECTED NOTIFICATION",
                                    fontFamily = MonoFont,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 10.sp,
                                    color = colors.inkMuted
                                )
                                Text(
                                    text = forecast.nextExpectedWindow,
                                    fontFamily = DisplayFont,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 17.sp,
                                    color = colors.ink
                                )
                                Text(
                                    text = "Est. anchor: ${IstTime.formatHumanDate(forecast.nextExpectedDateIso)}",
                                    fontFamily = MonoFont,
                                    fontSize = 11.sp,
                                    color = colors.inkSoft
                                )
                            }
                            if (daysToExpected > 0) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(colors.paperElevated)
                                        .border(1.2.dp, borderCol, RoundedCornerShape(8.dp))
                                        .padding(horizontal = 10.dp, vertical = 6.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text(
                                            text = "~${daysToExpected}d",
                                            fontFamily = MonoFont,
                                            fontWeight = FontWeight.ExtraBold,
                                            fontSize = 16.sp,
                                            color = colors.omr
                                        )
                                        Text(
                                            text = "AWAY",
                                            fontFamily = MonoFont,
                                            fontSize = 9.sp,
                                            color = colors.inkMuted
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // 3. Pre-Notification Alert Box (1 Month Before / 15d / 7d / 1d)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(colors.omr.copy(alpha = if (colors.isNight) 0.14f else 0.08f))
                            .border(1.5.dp, colors.omr, RoundedCornerShape(12.dp))
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.NotificationsActive,
                                contentDescription = null,
                                tint = colors.omr,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "SET PRE-NOTIFICATION ALERT",
                                fontFamily = MonoFont,
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp,
                                letterSpacing = 0.7.sp,
                                color = colors.omr
                            )
                        }

                        if (!alertSaved) {
                            Text(
                                text = "Get tapped automatically before ${activeRequest.examName} usually releases so you never miss day-one form opening:",
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.ink
                            )

                            val leadOptions = listOf(
                                30 to "1 Month Before",
                                15 to "15 Days Before",
                                7 to "7 Days Before",
                                1 to "On Release"
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                leadOptions.forEach { (days, label) ->
                                    val selected = selectedDaysBefore == days
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .defaultMinSize(minHeight = 44.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(if (selected) colors.highlighter else colors.paperElevated)
                                            .border(
                                                width = if (selected) 1.8.dp else 1.2.dp,
                                                color = if (selected) colors.ink else borderCol,
                                                shape = RoundedCornerShape(8.dp)
                                            )
                                            .clickable {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                selectedDaysBefore = days
                                            }
                                            .testTag("cycle_alert_lead_$days")
                                            .padding(horizontal = 12.dp, vertical = 8.dp)
                                    ) {
                                        Text(
                                            text = label,
                                            fontFamily = MonoFont,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 11.5.sp,
                                            color = if (selected) colors.highlighterInk else colors.ink
                                        )
                                    }
                                }
                            }

                            val fireDatePreview = IstTime.reminderDateLabel(
                                forecast.nextExpectedDateIso,
                                selectedDaysBefore
                            )
                            Text(
                                text = "Alert fires on $fireDatePreview (plus live notice watch)",
                                fontFamily = MonoFont,
                                fontSize = 11.sp,
                                color = colors.inkSoft
                            )

                            InkPrimaryButton(
                                onClick = {
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotifPermission.value) {
                                        pendingForecastForPerm.value = forecast
                                        permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    } else {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        onSchedulePreAlert(forecast, selectedDaysBefore) { label ->
                                            alertSavedLabel = label
                                            alertSaved = true
                                        }
                                    }
                                },
                                modifier = Modifier.testTag("cycle_forecast_set_alert_btn")
                            ) {
                                Icon(Icons.Filled.NotificationsActive, contentDescription = null, modifier = Modifier.size(17.dp))
                                Spacer(Modifier.width(7.dp))
                                val ctaLabel = when (selectedDaysBefore) {
                                    30 -> "Alert Me 1 Month Before Release"
                                    1 -> "Alert Me On Release Window"
                                    else -> "Alert Me $selectedDaysBefore Days Before"
                                }
                                Text(ctaLabel, style = MaterialTheme.typography.labelLarge)
                            }

                            // Calendar + Open Hub quick actions
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                InkSecondaryButton(
                                    onClick = {
                                        openCycleCalendarIntent(context, forecast, selectedDaysBefore)
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("cycle_forecast_calendar_btn")
                                ) {
                                    Icon(Icons.Filled.CalendarMonth, contentDescription = null, modifier = Modifier.size(15.dp))
                                    Spacer(Modifier.width(5.dp))
                                    Text("Calendar", style = MaterialTheme.typography.labelLarge)
                                }
                                if (onOpenExamHub != null && !activeRequest.familyId.startsWith("custom:")) {
                                    InkSecondaryButton(
                                        onClick = {
                                            onDismiss()
                                            onOpenExamHub(activeRequest.familyId)
                                        },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("cycle_forecast_open_hub_btn")
                                    ) {
                                        Text("Exam Hub", style = MaterialTheme.typography.labelLarge)
                                        Spacer(Modifier.width(5.dp))
                                        Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, modifier = Modifier.size(15.dp))
                                    }
                                }
                            }
                        } else {
                            AnimatedVisibility(visible = alertSaved) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 8.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    RubberStamp(
                                        text = "PRE-ALERT SET",
                                        variant = StampVariant.REMINDER_SET,
                                        animateSlam = true
                                    )
                                    Text(
                                        text = alertSavedLabel ?: "Saved in your Alerts & Watches",
                                        fontFamily = MonoFont,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp,
                                        color = colors.ink
                                    )
                                    Text(
                                        text = "We will alert you at 09:00 IST before the expected notification window AND watch official feeds for early releases.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.inkSoft
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        InkSecondaryButton(
                                            onClick = { alertSaved = false },
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Text("Change Timing", style = MaterialTheme.typography.labelLarge)
                                        }
                                        InkSecondaryButton(
                                            onClick = {
                                                openCycleCalendarIntent(context, forecast, selectedDaysBefore)
                                            },
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(15.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Add to Cal", style = MaterialTheme.typography.labelLarge)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // 4. Historical Pattern Notes
                    if (forecast.historicalNotes.isNotEmpty()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(colors.paper)
                                .border(1.2.dp, borderCol, RoundedCornerShape(12.dp))
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(7.dp)
                        ) {
                            Text(
                                text = "HISTORICAL TIMELINE PATTERNS",
                                fontFamily = MonoFont,
                                fontWeight = FontWeight.Bold,
                                fontSize = 10.5.sp,
                                letterSpacing = 0.7.sp,
                                color = colors.inkMuted
                            )
                            forecast.historicalNotes.forEach { note ->
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .padding(top = 6.dp)
                                            .size(6.dp)
                                            .clip(CircleShape)
                                            .background(colors.iris)
                                    )
                                    Text(
                                        text = note,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = colors.ink
                                    )
                                }
                            }
                        }
                    }

                    // Portal Hint + Cache Footer
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (forecast.fromCache) {
                                "Cached offline · ${forecast.generatedAtLabel}"
                            } else {
                                "Generated now · ${forecast.generatedAtLabel}"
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
                                .testTag("cycle_forecast_refresh_btn")
                                .padding(horizontal = 8.dp, vertical = 6.dp)
                        ) {
                            Icon(Icons.Filled.Refresh, contentDescription = "Refresh cycle forecast", tint = colors.iris, modifier = Modifier.size(14.dp))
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
                        text = "${forecast.officialPortalHint} AI estimates are based on historical release cycles — always confirm exact dates on the official portal.",
                        fontFamily = MonoFont,
                        fontSize = 10.sp,
                        color = colors.inkMuted
                    )
                }

                CycleForecastUiState.Idle -> Unit
            }

            Spacer(Modifier.height(8.dp))
        }
    }
}

private fun openCycleCalendarIntent(
    context: android.content.Context,
    forecast: ExamCycleForecast,
    daysBefore: Int
) {
    val targetDate = IstTime.parseIsoDate(forecast.nextExpectedDateIso) ?: return
    val alertDate = targetDate.minusDays(daysBefore.toLong())
    val startMillis = ZonedDateTime.of(alertDate, LocalTime.of(9, 0), IstTime.ZONE).toInstant().toEpochMilli()
    val endMillis = startMillis + 30 * 60 * 1000L
    val intent = Intent(Intent.ACTION_INSERT).apply {
        data = CalendarContract.Events.CONTENT_URI
        putExtra(CalendarContract.Events.TITLE, "Pre-Alert: ${forecast.examName} Notification Expected")
        putExtra(
            CalendarContract.Events.DESCRIPTION,
            "Expected release window: ${forecast.nextExpectedWindow}.\n" +
                "Typical months: ${forecast.typicalReleaseMonths}.\n" +
                "${forecast.officialPortalHint}"
        )
        putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, startMillis)
        putExtra(CalendarContract.EXTRA_EVENT_END_TIME, endMillis)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching { context.startActivity(intent) }
}
