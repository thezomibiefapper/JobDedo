package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.model.ExamIntelligenceCatalog
import com.example.data.model.WatchEntity
import com.example.notify.IstTime
import com.example.ui.components.GoogleSignInButton
import com.example.ui.components.InkSecondaryButton
import com.example.ui.components.PaperCard
import com.example.ui.components.PerforatedDivider
import com.example.ui.components.RoleEmblemBadge
import com.example.ui.theme.LocalExamHallColors
import com.example.ui.theme.MonoFont
import com.example.ui.viewmodel.CloudSyncUiState

@Composable
fun WatchesScreen(
    watches: List<WatchEntity>,
    cloudSyncState: CloudSyncUiState,
    isSigningIn: Boolean,
    onSignInWithGoogle: () -> Unit,
    onSignOutGoogle: () -> Unit,
    onOpenAccountSheet: () -> Unit,
    onSyncCloudNow: () -> Unit,
    onToggleWatchActive: (WatchEntity) -> Unit,
    onDeleteWatch: (String) -> Unit,
    onPreviewNotification: (WatchEntity) -> Unit,
    onOpenFamily: (String) -> Unit,
    onOpenCalendar: () -> Unit,
    onOpenBoard: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalExamHallColors.current
    val initials = remember(cloudSyncState.userName, cloudSyncState.userEmail) {
        val src = cloudSyncState.userName?.takeIf { it.isNotBlank() }
            ?: cloudSyncState.userEmail?.substringBefore('@')
            ?: "U"
        src.trim().split(" ").filter { it.isNotBlank() }.take(2)
            .joinToString("") { it.first().uppercase() }
            .ifBlank { "U" }
    }

    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 92.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier.fillMaxSize()
    ) {
        // Header
        item(key = "watches_hdr") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 760.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "BOOKMARKS & REMINDERS",
                        fontFamily = MonoFont,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                        color = colors.omrDeep
                    )
                    Text(
                        text = "Saved Exams",
                        style = MaterialTheme.typography.displayMedium,
                        color = colors.ink
                    )
                }
                if (watches.isNotEmpty()) {
                    InkSecondaryButton(
                        onClick = onOpenCalendar,
                        highlighted = true,
                        modifier = Modifier.testTag("watches_view_calendar_button")
                    ) {
                        Icon(Icons.Filled.CalendarMonth, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("Calendar", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }

        // Clean Account Sync Banner (purpose-driven for Bookmarks & Calendar)
        item(key = "cloud_sync_card") {
            if (cloudSyncState.isSignedIn) {
                Surface(
                    onClick = onOpenAccountSheet,
                    shape = RoundedCornerShape(16.dp),
                    color = colors.paperElevated,
                    border = BorderStroke(1.dp, colors.ruleStrong),
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 760.dp)
                        .testTag("manage_google_account_button")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(colors.ink)
                                .border(1.5.dp, colors.verified, CircleShape)
                        ) {
                            Text(
                                text = initials,
                                fontFamily = MonoFont,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                color = colors.paper
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = cloudSyncState.userName?.ifBlank { "Google Account" } ?: "Google Account",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = colors.ink,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                val statusIcon = when {
                                    cloudSyncState.isSyncing -> Icons.Filled.Sync
                                    cloudSyncState.lastError != null -> Icons.Filled.CloudOff
                                    else -> Icons.Filled.CloudDone
                                }
                                val statusTint = when {
                                    cloudSyncState.lastError != null -> colors.stampRed
                                    cloudSyncState.isSyncing -> colors.omr
                                    else -> colors.verified
                                }
                                Icon(
                                    imageVector = statusIcon,
                                    contentDescription = null,
                                    tint = statusTint,
                                    modifier = Modifier.size(13.dp)
                                )
                                Text(
                                    text = cloudSyncState.userEmail ?: cloudSyncState.statusText,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.inkSoft,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = "Manage account",
                            tint = colors.inkSoft
                        )
                    }
                }
            } else {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = colors.paperElevated,
                    border = BorderStroke(1.dp, colors.ruleStrong),
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 760.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                contentAlignment = Alignment.BottomCenter,
                                modifier = Modifier
                                    .size(50.dp)
                                    .clip(CircleShape)
                                    .background(colors.omr.copy(alpha = 0.12f))
                                    .border(1.dp, colors.ruleStrong, CircleShape)
                            ) {
                                Image(
                                    painter = painterResource(id = R.drawable.img_jobdedo_mascot),
                                    contentDescription = "JobDedo mascot",
                                    contentScale = ContentScale.Crop,
                                    alignment = Alignment.TopCenter,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Sync your bookmarks & calendar",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.ink
                                )
                                Text(
                                    text = "Sign in with Google so the jobs and exams you bookmark appear on your Calendar and stay backed up.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.inkSoft
                                )
                            }
                        }
                        GoogleSignInButton(
                            onClick = onSignInWithGoogle,
                            isLoading = isSigningIn,
                            label = "Continue with Google",
                            modifier = Modifier.testTag("sign_in_google_button")
                        )
                    }
                }
            }
        }

        item(key = "watches_divider") {
            Box(modifier = Modifier.fillMaxWidth().widthIn(max = 760.dp)) {
                PerforatedDivider()
            }
        }

        // Active Watches / Bookmarks List
        if (watches.isEmpty()) {
            item(key = "empty_watches") {
                PaperCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 760.dp),
                    contentPadding = PaddingValues(20.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "No saved jobs or exams yet",
                                style = MaterialTheme.typography.titleLarge,
                                color = colors.ink
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = "Tap the bookmark icon on any job or exam on the Board - it will appear here and under \"Saved\" on your Calendar.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.inkSoft
                            )
                        }
                        val archShape = RoundedCornerShape(
                            topStart = 43.dp,
                            topEnd = 43.dp,
                            bottomStart = 14.dp,
                            bottomEnd = 14.dp
                        )
                        Box(
                            contentAlignment = Alignment.BottomStart,
                            modifier = Modifier
                                .size(width = 86.dp, height = 94.dp)
                                .clip(archShape)
                                .background(colors.omr.copy(alpha = if (colors.isNight) 0.20f else 0.09f))
                                .border(1.dp, colors.ruleStrong, archShape)
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.img_jobdedo_mascot),
                                contentDescription = "JobDedo mascot",
                                contentScale = ContentScale.Fit,
                                alignment = Alignment.BottomStart,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    InkSecondaryButton(
                        onClick = onOpenBoard,
                        highlighted = true,
                        modifier = Modifier.testTag("watches_go_to_board_button")
                    ) {
                        Text("Explore Jobs & Exams", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        } else {
            items(watches, key = { it.id }) { watch ->
                PaperCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 760.dp)
                        .testTag("watch_card_${watch.id}"),
                    contentPadding = PaddingValues(16.dp),
                    onClick = { onOpenFamily(watch.familyId) }
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        RoleEmblemBadge(
                            archetype = ExamIntelligenceCatalog.get(watch.familyId, watch.noticeTitle).archetype,
                            size = 40.dp,
                            familyId = watch.familyId,
                            title = watch.noticeTitle
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = watch.familyId.uppercase(),
                                    fontFamily = MonoFont,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 11.sp,
                                    color = colors.omr
                                )
                                if (watch.syncedToCloud) {
                                    Box(
                                        modifier = Modifier
                                            .border(0.75.dp, colors.verified.copy(alpha = 0.5f), RoundedCornerShape(6.dp))
                                            .background(colors.verified.copy(alpha = 0.12f), RoundedCornerShape(6.dp))
                                            .padding(horizontal = 6.dp, vertical = 1.dp)
                                    ) {
                                        Text(
                                            text = "SYNCED",
                                            fontFamily = MonoFont,
                                            fontSize = 9.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = colors.verified
                                        )
                                    }
                                }
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = watch.noticeTitle,
                                style = MaterialTheme.typography.titleMedium,
                                color = colors.ink
                            )
                        }

                        Switch(
                            checked = watch.active,
                            onCheckedChange = { onToggleWatchActive(watch) },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = colors.paperElevated,
                                checkedTrackColor = colors.verified
                            ),
                            modifier = Modifier.testTag("watch_toggle_${watch.id}")
                        )
                    }

                    Spacer(Modifier.height(10.dp))

                    val scheduleInfo = if (!watch.targetDateIso.isNullOrBlank() && watch.daysBefore > 0) {
                        val targetHuman = IstTime.formatHumanDate(watch.targetDateIso)
                        val fireLabel = IstTime.reminderDateLabel(watch.targetDateIso, watch.daysBefore)
                        "${watch.stageLabel ?: "Deadline"}: $targetHuman · ${watch.daysBefore}d before ($fireLabel)"
                    } else {
                        "Bookmarked · appears in your Saved Calendar filter"
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(colors.surfaceSubtle, RoundedCornerShape(10.dp))
                            .border(0.75.dp, colors.rule, RoundedCornerShape(10.dp))
                            .padding(horizontal = 12.dp, vertical = 9.dp)
                    ) {
                        Text(
                            text = if (watch.active) scheduleInfo else "Paused · $scheduleInfo",
                            fontFamily = MonoFont,
                            fontSize = 11.5.sp,
                            color = if (watch.active) colors.ink else colors.inkSoft
                        )
                    }

                    Spacer(Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        InkSecondaryButton(
                            onClick = { onPreviewNotification(watch) },
                            modifier = Modifier.testTag("watch_preview_notif_${watch.id}")
                        ) {
                            Icon(Icons.Filled.NotificationsActive, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("Test alert", style = MaterialTheme.typography.labelLarge)
                        }

                        IconButton(
                            onClick = { onDeleteWatch(watch.id) },
                            modifier = Modifier.testTag("watch_delete_${watch.id}")
                        ) {
                            Icon(
                                Icons.Filled.Delete,
                                contentDescription = stringResource(R.string.cd_delete_watch),
                                tint = colors.stampRed
                            )
                        }
                    }
                }
            }
        }
    }
}
