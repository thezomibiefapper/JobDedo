package com.example.ui.components

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.R
import com.example.notify.IstTime
import com.example.ui.theme.LocalExamHallColors
import com.example.ui.theme.MonoFont

data class ReminderSheetRequest(
    val familyId: String,
    val noticeId: String?,
    val title: String,
    val stageLabel: String?,
    val targetDateIso: String?,
    val initialDaysBefore: Int = 10
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReminderBottomSheet(
    request: ReminderSheetRequest,
    isSignedIn: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (daysBefore: Int, notifyNew: Boolean, onSaved: (String?) -> Unit) -> Unit
) {
    val colors = LocalExamHallColors.current
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val hasTargetDate = !request.targetDateIso.isNullOrBlank()
    var daysBefore by remember(request) {
        mutableIntStateOf(if (hasTargetDate) request.initialDaysBefore.coerceIn(1, 90) else 0)
    }
    var notifyNew by remember(request) { mutableStateOf(true) }
    var savedScheduleLabel by remember(request) { mutableStateOf<String?>(null) }
    var isSaved by remember(request) { mutableStateOf(false) }

    val hasNotifPermission = remember {
        mutableStateOf(
            Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
        )
    }

    val performSave = {
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        onConfirm(if (hasTargetDate) daysBefore else 0, notifyNew) { scheduleText ->
            savedScheduleLabel = scheduleText
            isSaved = true
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotifPermission.value = granted
        performSave()
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.paperElevated,
        contentColor = colors.ink,
        shape = RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp),
        dragHandle = null
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 18.dp)
        ) {
            // Header row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.NotificationsActive,
                        contentDescription = null,
                        tint = colors.omr,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = if (hasTargetDate) "OMR BUBBLE REMINDER" else "WATCH EXAM FAMILY",
                        fontFamily = MonoFont,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        letterSpacing = 0.8.sp,
                        color = colors.inkSoft
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("reminder_sheet_close")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = stringResource(R.string.cd_back),
                        tint = colors.ink
                    )
                }
            }

            Spacer(Modifier.height(6.dp))

            Text(
                text = request.title,
                style = MaterialTheme.typography.titleLarge,
                color = colors.ink
            )

            if (hasTargetDate && request.targetDateIso != null) {
                Spacer(Modifier.height(4.dp))
                val humanTarget = IstTime.formatHumanDate(request.targetDateIso)
                Text(
                    text = "${request.stageLabel ?: "Deadline"} · $humanTarget",
                    fontFamily = MonoFont,
                    fontSize = 13.sp,
                    color = colors.omrDeep,
                    fontWeight = FontWeight.SemiBold
                )
            }

            Spacer(Modifier.height(12.dp))
            PerforatedDivider()
            Spacer(Modifier.height(14.dp))

            if (!isSaved) {
                if (hasTargetDate && request.targetDateIso != null) {
                    Text(
                        text = "How many days before the deadline?",
                        style = MaterialTheme.typography.labelLarge,
                        color = colors.ink
                    )
                    Spacer(Modifier.height(10.dp))

                    // Quick OMR lead-time bubble presets
                    val presets = listOf(1, 3, 7, 10, 14, 30)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        presets.forEach { d ->
                            val selected = daysBefore == d
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                                    .clip(CircleShape)
                                    .background(if (selected) colors.highlighter else colors.paper)
                                    .border(
                                        width = if (selected) 2.dp else 1.5.dp,
                                        color = colors.ink,
                                        shape = CircleShape
                                    )
                                    .clickable {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        daysBefore = d
                                    }
                                    .testTag("reminder_preset_$d")
                                    .padding(horizontal = 10.dp)
                            ) {
                                Text(
                                    text = "${d}d",
                                    fontFamily = MonoFont,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                    color = if (selected) colors.highlighterInk else colors.ink
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(14.dp))

                    // Custom stepper 1..90
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.5.dp, colors.ink, RoundedCornerShape(4.dp))
                            .background(colors.paper, RoundedCornerShape(4.dp))
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = { if (daysBefore > 1) daysBefore-- },
                            modifier = Modifier.testTag("reminder_days_minus")
                        ) {
                            Icon(Icons.Filled.Remove, contentDescription = "Decrease days", tint = colors.ink)
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = "$daysBefore day${if (daysBefore == 1) "" else "s"} before",
                                fontFamily = MonoFont,
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp,
                                color = colors.ink
                            )
                            Text(
                                text = IstTime.reminderDateLabel(request.targetDateIso, daysBefore),
                                fontFamily = MonoFont,
                                fontSize = 11.5.sp,
                                color = colors.inkSoft
                            )
                        }
                        IconButton(
                            onClick = { if (daysBefore < 90) daysBefore++ },
                            modifier = Modifier.testTag("reminder_days_plus")
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = "Increase days", tint = colors.ink)
                        }
                    }

                    Spacer(Modifier.height(14.dp))
                }

                // Notify on new notices toggle
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, colors.rule, RoundedCornerShape(4.dp))
                        .background(colors.paper, RoundedCornerShape(4.dp))
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Alert on new official notices",
                            style = MaterialTheme.typography.labelLarge,
                            color = colors.ink
                        )
                        Text(
                            text = "Track corrigenda, admit cards & results for this exam.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.inkSoft
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Switch(
                        checked = notifyNew,
                        onCheckedChange = { notifyNew = it },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = colors.paperElevated,
                            checkedTrackColor = colors.verified
                        ),
                        modifier = Modifier.testTag("reminder_notify_new_switch")
                    )
                }

                Spacer(Modifier.height(12.dp))

                Text(
                    text = if (isSignedIn) {
                        "Saved locally for 09:00 IST notifications & synced to your Google account."
                    } else {
                        "Saved directly on your device for 09:00 IST alerts. Optional Google Cloud Sync available in Watches."
                    },
                    fontFamily = MonoFont,
                    fontSize = 11.sp,
                    color = colors.inkSoft
                )

                Spacer(Modifier.height(16.dp))

                InkPrimaryButton(
                    onClick = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotifPermission.value) {
                            permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            performSave()
                        }
                    },
                    modifier = Modifier.testTag("confirm_set_reminder_button")
                ) {
                    Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (hasTargetDate) "Fill bubble & set reminder" else "Start watching exam",
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            } else {
                // Animated stamp confirmation
                AnimatedVisibility(visible = isSaved) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        RubberStamp(
                            text = if (hasTargetDate) "REMINDER SET" else "EXAM WATCHED",
                            variant = StampVariant.REMINDER_SET,
                            animateSlam = true
                        )
                        Spacer(Modifier.height(14.dp))
                        Text(
                            text = savedScheduleLabel ?: "Active in your Watches desk",
                            fontFamily = MonoFont,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 14.sp,
                            color = colors.ink
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = if (!hasNotifPermission.value) {
                                "Saved to your list. Enable notification permission in system settings if you want lock-screen alerts."
                            } else {
                                "We'll tap you quietly at 09:00 IST. Zero ads, zero spam."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.inkSoft
                        )
                        Spacer(Modifier.height(18.dp))
                        InkPrimaryButton(
                            onClick = onDismiss,
                            modifier = Modifier.testTag("reminder_done_button")
                        ) {
                            Text("Back to Exam Hall", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }
        }
    }
}
