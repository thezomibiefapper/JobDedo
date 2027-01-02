package com.example.ui.components

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.BookmarkAdded
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.TextButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.cloud.CloudUserProfileDoc
import com.example.data.cloud.GoogleSheetLeadSync
import com.example.ui.theme.DisplayFont
import com.example.ui.theme.LocalExamHallColors
import com.example.ui.theme.MonoFont
import com.example.ui.viewmodel.CloudSyncUiState

/**
 * Pixel-accurate 4-color Google "G" emblem rendered via official 24x24 vector curves.
 */
@Composable
fun GoogleGLogo(
    size: Dp = 20.dp,
    modifier: Modifier = Modifier
) {
    Canvas(
        modifier = modifier
            .size(size)
            .semantics { contentDescription = "Google" }
    ) {
        val sx = this.size.width / 24f
        val sy = this.size.height / 24f

        withTransform({ scale(scaleX = sx, scaleY = sy, pivot = androidx.compose.ui.geometry.Offset.Zero) }) {
            // Blue right petal & crossbar (#4285F4)
            val bluePath = Path().apply {
                moveTo(22.56f, 12.25f)
                cubicTo(22.56f, 11.47f, 22.49f, 10.72f, 22.36f, 10f)
                lineTo(12f, 10f)
                lineTo(12f, 14.26f)
                lineTo(17.92f, 14.26f)
                cubicTo(17.66f, 15.63f, 16.88f, 16.79f, 15.71f, 17.57f)
                lineTo(15.71f, 20.34f)
                lineTo(19.28f, 20.34f)
                cubicTo(21.36f, 18.42f, 22.56f, 15.60f, 22.56f, 12.25f)
                close()
            }
            drawPath(bluePath, color = Color(0xFF4285F4))

            // Green bottom curve (#34A853)
            val greenPath = Path().apply {
                moveTo(12f, 23f)
                cubicTo(14.97f, 23f, 17.46f, 22.02f, 19.28f, 20.34f)
                lineTo(15.71f, 17.57f)
                cubicTo(14.73f, 18.23f, 13.48f, 18.63f, 12f, 18.63f)
                cubicTo(9.14f, 18.63f, 6.71f, 16.70f, 5.84f, 14.10f)
                lineTo(2.18f, 14.10f)
                lineTo(2.18f, 16.94f)
                cubicTo(3.99f, 20.53f, 7.70f, 23f, 12f, 23f)
                close()
            }
            drawPath(greenPath, color = Color(0xFF34A853))

            // Yellow left curve (#FBBC05)
            val yellowPath = Path().apply {
                moveTo(5.84f, 14.10f)
                cubicTo(5.62f, 13.44f, 5.49f, 12.73f, 5.49f, 12f)
                cubicTo(5.49f, 11.27f, 5.62f, 10.56f, 5.84f, 9.90f)
                lineTo(5.84f, 7.06f)
                lineTo(2.18f, 7.06f)
                cubicTo(1.43f, 8.55f, 1f, 10.22f, 1f, 12f)
                cubicTo(1f, 13.78f, 1.43f, 15.45f, 2.18f, 16.94f)
                lineTo(5.84f, 14.10f)
                close()
            }
            drawPath(yellowPath, color = Color(0xFFFBBC05))

            // Red top curve (#EA4335)
            val redPath = Path().apply {
                moveTo(12f, 5.38f)
                cubicTo(13.62f, 5.38f, 15.06f, 5.94f, 16.21f, 7.02f)
                lineTo(19.36f, 3.87f)
                cubicTo(17.45f, 2.09f, 14.97f, 1f, 12f, 1f)
                cubicTo(7.70f, 1f, 3.99f, 3.47f, 2.18f, 7.06f)
                lineTo(5.84f, 9.90f)
                cubicTo(6.71f, 7.30f, 9.14f, 5.38f, 12f, 5.38f)
                close()
            }
            drawPath(redPath, color = Color(0xFFEA4335))
        }
    }
}

/**
 * Official-grade, clean pill-shaped "Continue with Google" CTA button.
 * Crisp white surface in day mode, refined dark slate surface in night mode,
 * smooth Material ripple, hairline Google border, and 52.dp ergonomic height.
 */
@Composable
fun GoogleSignInButton(
    onClick: () -> Unit,
    isLoading: Boolean = false,
    label: String = "Continue with Google",
    modifier: Modifier = Modifier
) {
    val colors = LocalExamHallColors.current
    val containerColor = if (colors.isNight) Color(0xFF1F2126) else Color.White
    val borderColor = if (colors.isNight) Color(0xFF44474E) else Color(0xFFDADCE0)
    val labelColor = if (colors.isNight) Color(0xFFE8EAED) else Color(0xFF1F1F1F)

    Surface(
        onClick = onClick,
        enabled = !isLoading,
        shape = RoundedCornerShape(999.dp),
        color = containerColor,
        contentColor = labelColor,
        border = BorderStroke(1.dp, borderColor),
        shadowElevation = if (colors.isNight) 0.dp else 1.5.dp,
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 52.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 14.dp)
        ) {
            if (isLoading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                    color = Color(0xFF4285F4)
                )
                Spacer(Modifier.width(12.dp))
                Text(
                    text = "Signing in…",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = labelColor
                )
            } else {
                GoogleGLogo(size = 20.dp)
                Spacer(Modifier.width(12.dp))
                Text(
                    text = label,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.1.sp,
                    color = labelColor
                )
            }
        }
    }
}

/**
 * Unobtrusive top-bar profile icon matching Search & Theme icon rhythm.
 * Shows a calm outlined account icon when guest (no noisy "Sign in" pill),
 * or a crisp circular monogram with a tiny verified dot when signed in.
 */
@Composable
fun TopBarAccountPill(
    cloudSyncState: CloudSyncUiState,
    onClick: () -> Unit,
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

    if (cloudSyncState.isSignedIn) {
        IconButton(
            onClick = onClick,
            modifier = modifier.semantics {
                contentDescription = "Google account and saved sync settings"
            }
        ) {
            Box(contentAlignment = Alignment.Center) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(colors.ink)
                        .border(1.5.dp, colors.verified, CircleShape)
                ) {
                    Text(
                        text = initials,
                        fontFamily = MonoFont,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                        color = colors.paper
                    )
                }
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .offset(x = 1.dp, y = 1.dp)
                        .size(9.dp)
                        .clip(CircleShape)
                        .background(colors.verified)
                        .border(1.5.dp, colors.paperElevated, CircleShape)
                )
            }
        }
    } else {
        IconButton(
            onClick = onClick,
            modifier = modifier.semantics {
                contentDescription = "Account and Google sign in"
            }
        ) {
            Icon(
                imageVector = Icons.Outlined.AccountCircle,
                contentDescription = null,
                tint = colors.inkSoft,
                modifier = Modifier.size(24.dp)
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GoogleAccountBottomSheet(
    cloudSyncState: CloudSyncUiState,
    isSigningIn: Boolean,
    savedExamCount: Int,
    pendingBookmarkTitle: String?,
    ownerWebhookUrl: String,
    ownerSheetEnabled: Boolean,
    registeredUsers: List<CloudUserProfileDoc>,
    isLoadingOwnerUsers: Boolean,
    isTestingSheet: Boolean,
    onSignInWithGoogle: () -> Unit,
    onContinueGuestBookmark: (() -> Unit)?,
    onSignOutGoogle: () -> Unit,
    onDeleteAccount: () -> Unit,
    onSyncWatchesNow: () -> Unit,
    onRefreshOwnerUsers: () -> Unit,
    onSaveAndTestSheetWebhook: (String) -> Unit,
    onBackfillAllUsersToSheet: () -> Unit,
    onToast: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = LocalExamHallColors.current
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val isOwner = GoogleSheetLeadSync.isOwnerAdmin(cloudSyncState.userEmail)

    var webhookInput by remember(ownerWebhookUrl) { mutableStateOf(ownerWebhookUrl) }
    var sheetSetupExpanded by remember(ownerWebhookUrl) { mutableStateOf(ownerWebhookUrl.isBlank()) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    LaunchedEffect(isOwner) {
        if (isOwner) onRefreshOwnerUsers()
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.paperElevated,
        contentColor = colors.ink,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 22.dp, vertical = 4.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (!cloudSyncState.isSignedIn) {
                // Clean, focused sign-in presentation centered around Bookmarks & Calendar sync
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("account_sheet_close_btn")
                    ) {
                        Icon(
                            Icons.Filled.Close,
                            contentDescription = "Close sign in",
                            tint = colors.inkSoft
                        )
                    }
                }

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    // Clean Google badge emblem
                    Surface(
                        shape = CircleShape,
                        color = if (colors.isNight) Color(0xFF1F2126) else Color.White,
                        border = BorderStroke(1.dp, colors.ruleStrong),
                        shadowElevation = if (colors.isNight) 0.dp else 2.dp,
                        modifier = Modifier.size(60.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            GoogleGLogo(size = 28.dp)
                        }
                    }

                    Spacer(Modifier.height(14.dp))

                    Text(
                        text = if (!pendingBookmarkTitle.isNullOrBlank()) {
                            "Save to your Calendar & Bookmarks"
                        } else {
                            "Sign in to JobDedo"
                        },
                        fontFamily = DisplayFont,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 22.sp,
                        letterSpacing = (-0.5).sp,
                        textAlign = TextAlign.Center,
                        color = colors.ink
                    )

                    Spacer(Modifier.height(6.dp))

                    Text(
                        text = if (!pendingBookmarkTitle.isNullOrBlank()) {
                            "Sign in with Google to bookmark \"$pendingBookmarkTitle\" and track its dates."
                        } else {
                            "Sync your saved exams, calendar, and reminders across devices."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        textAlign = TextAlign.Center,
                        color = colors.inkSoft,
                        modifier = Modifier.padding(horizontal = 8.dp)
                    )
                }

                // Compact 3-line benefit list
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = colors.paper,
                    border = BorderStroke(1.dp, colors.rule)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CleanBenefitRow(
                            icon = Icons.Filled.BookmarkAdded,
                            tint = colors.omr,
                            title = "Save exams & jobs to your desk",
                            subtitle = ""
                        )
                        CleanBenefitRow(
                            icon = Icons.Filled.CalendarMonth,
                            tint = colors.cobalt,
                            title = "Filter Calendar to only your exams",
                            subtitle = ""
                        )
                        CleanBenefitRow(
                            icon = Icons.Filled.NotificationsActive,
                            tint = colors.verified,
                            title = "Keep reminders synced across phones",
                            subtitle = ""
                        )
                    }
                }

                GoogleSignInButton(
                    onClick = onSignInWithGoogle,
                    isLoading = isSigningIn,
                    label = "Continue with Google",
                    modifier = Modifier.testTag("account_sheet_google_signin_btn")
                )

                if (!cloudSyncState.lastError.isNullOrBlank()) {
                    Text(
                        text = cloudSyncState.lastError,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.stampRed,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                if (onContinueGuestBookmark != null && !pendingBookmarkTitle.isNullOrBlank()) {
                    Box(
                        modifier = Modifier.fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        TextButton(
                            onClick = onContinueGuestBookmark,
                            modifier = Modifier.testTag("account_sheet_guest_bookmark_btn")
                        ) {
                            Text(
                                text = "Save on this device only (without signing in)",
                                style = MaterialTheme.typography.labelLarge,
                                color = colors.inkSoft
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Filled.Security,
                        contentDescription = null,
                        tint = colors.verified,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "Syncs name, email, saved exams & eligibility profile to your account.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.inkMuted
                    )
                }
            } else {
                // Signed-In Account Header
                val initials = (cloudSyncState.userName?.takeIf { it.isNotBlank() }
                    ?: cloudSyncState.userEmail?.substringBefore('@') ?: "U")
                    .split(" ").filter { it.isNotBlank() }.take(2)
                    .joinToString("") { it.first().uppercase() }.ifBlank { "U" }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Account",
                        fontFamily = DisplayFont,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 22.sp,
                        color = colors.ink
                    )
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("account_sheet_close_btn")
                    ) {
                        Icon(Icons.Filled.Close, contentDescription = "Close account sheet", tint = colors.inkSoft)
                    }
                }

                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = colors.paper,
                    border = BorderStroke(1.dp, colors.rule)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .background(colors.ink)
                                    .border(1.5.dp, colors.verified, CircleShape)
                            ) {
                                Text(
                                    text = initials,
                                    fontFamily = MonoFont,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 16.sp,
                                    color = colors.paper
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = cloudSyncState.userName?.ifBlank { "Google User" } ?: "Google User",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.ink,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = cloudSyncState.userEmail.orEmpty(),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.inkSoft,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = colors.verified.copy(alpha = 0.14f)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.CloudDone,
                                        contentDescription = null,
                                        tint = colors.verified,
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Text(
                                        text = "Synced",
                                        fontFamily = MonoFont,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 10.sp,
                                        color = colors.verified
                                    )
                                }
                            }
                        }

                        HorizontalDivider(color = colors.rule)

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "$savedExamCount saved exam${if (savedExamCount == 1) "" else "s"} synced to Calendar & Bookmarks",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.inkSoft
                            )
                        }

                        if (!cloudSyncState.lastError.isNullOrBlank()) {
                            Text(
                                text = cloudSyncState.lastError,
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.stampRed
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Surface(
                                onClick = onSyncWatchesNow,
                                shape = RoundedCornerShape(999.dp),
                                color = colors.paperElevated,
                                border = BorderStroke(1.dp, colors.ruleStrong),
                                modifier = Modifier
                                    .weight(1f)
                                    .defaultMinSize(minHeight = 44.dp)
                                    .testTag("account_sheet_sync_now_btn")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                                ) {
                                    Icon(Icons.Filled.Sync, contentDescription = null, tint = colors.ink, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Sync now", style = MaterialTheme.typography.labelLarge, color = colors.ink)
                                }
                            }
                            Surface(
                                onClick = {
                                    onSignOutGoogle()
                                    onDismiss()
                                },
                                shape = RoundedCornerShape(999.dp),
                                color = colors.paperElevated,
                                border = BorderStroke(1.dp, colors.ruleStrong),
                                modifier = Modifier
                                    .weight(1f)
                                    .defaultMinSize(minHeight = 44.dp)
                                    .testTag("account_sheet_signout_btn")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                                ) {
                                    Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, tint = colors.stampRed, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Sign out", style = MaterialTheme.typography.labelLarge, color = colors.stampRed)
                                }
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        Surface(
                            onClick = { showDeleteConfirm = true },
                            shape = RoundedCornerShape(999.dp),
                            color = colors.paperElevated,
                            border = BorderStroke(1.dp, colors.stampRed),
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("account_sheet_delete_account_btn")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 12.dp)
                            ) {
                                Icon(Icons.Filled.DeleteOutline, contentDescription = null, tint = colors.stampRed, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Delete my account & data", style = MaterialTheme.typography.labelLarge, color = colors.stampRed)
                            }
                        }
                    }
                }

                if (showDeleteConfirm) {
                    AlertDialog(
                        onDismissRequest = { showDeleteConfirm = false },
                        title = { Text("Delete account & cloud data?") },
                        text = {
                            Text("This permanently deletes your JobDedo account, your saved eligibility profile and your synced exam watches from our cloud. Google will ask you to confirm your account first. Your row in the sign-in log sheet is erased on request: use the web request page or email prabhatsingh1020@gmail.com. Exams and reminders stored only on this phone are not affected.")
                        },
                        confirmButton = {
                            TextButton(
                                onClick = {
                                    showDeleteConfirm = false
                                    onDeleteAccount()
                                    onDismiss()
                                }
                            ) {
                                Text("Delete permanently", color = colors.stampRed)
                            }
                        },
                        dismissButton = {
                            TextButton(onClick = { showDeleteConfirm = false }) {
                                Text("Cancel")
                            }
                        }
                    )
                }

                // Owner-Only Google Sheet Lead Sync Panel (prabhatsingh1020@gmail.com)
                if (isOwner) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = colors.paper,
                        border = BorderStroke(1.dp, colors.rule)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { sheetSetupExpanded = !sheetSetupExpanded },
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.TableChart,
                                        contentDescription = null,
                                        tint = colors.verified,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Column {
                                        Text(
                                            text = "Owner Google Sheet Sync",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = colors.ink
                                        )
                                        Text(
                                            text = "${registeredUsers.size} Gmail login${if (registeredUsers.size == 1) "" else "s"} recorded",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colors.inkSoft
                                        )
                                    }
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = if (ownerSheetEnabled && ownerWebhookUrl.isNotBlank()) {
                                            colors.verified.copy(alpha = 0.14f)
                                        } else {
                                            colors.amber.copy(alpha = 0.16f)
                                        }
                                    ) {
                                        Text(
                                            text = if (ownerSheetEnabled && ownerWebhookUrl.isNotBlank()) "LIVE" else "SETUP",
                                            fontFamily = MonoFont,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 10.sp,
                                            color = if (ownerSheetEnabled && ownerWebhookUrl.isNotBlank()) colors.verified else colors.amber,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                        )
                                    }
                                    Icon(
                                        imageVector = if (sheetSetupExpanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                                        contentDescription = "Toggle setup",
                                        tint = colors.inkSoft
                                    )
                                }
                            }

                            AnimatedVisibility(visible = sheetSetupExpanded) {
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Text(
                                        text = "1. Open a Google Sheet in your Drive → Extensions → Apps Script → paste the script below → Deploy as Web App (Execute as: Me, Access: Anyone).",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.inkSoft
                                    )
                                    Surface(
                                        onClick = {
                                            clipboard.setText(AnnotatedString(GoogleSheetLeadSync.APPS_SCRIPT_TEMPLATE))
                                            onToast("Apps Script copied! Paste in Google Sheet → Extensions → Apps Script")
                                        },
                                        shape = RoundedCornerShape(12.dp),
                                        color = colors.paperElevated,
                                        border = BorderStroke(1.dp, colors.ruleStrong),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .defaultMinSize(minHeight = 44.dp)
                                            .testTag("owner_copy_apps_script_btn")
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.Center,
                                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                                        ) {
                                            Icon(Icons.Filled.ContentCopy, contentDescription = null, tint = colors.ink, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(8.dp))
                                            Text("Copy Google Sheet Apps Script", style = MaterialTheme.typography.labelLarge, color = colors.ink)
                                        }
                                    }

                                    Text(
                                        text = "2. Paste your Web App URL:",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = colors.ink
                                    )
                                    OutlinedTextField(
                                        value = webhookInput,
                                        onValueChange = { webhookInput = it },
                                        placeholder = {
                                            Text("https://script.google.com/macros/s/.../exec", fontSize = 12.sp)
                                        },
                                        singleLine = true,
                                        shape = RoundedCornerShape(12.dp),
                                        colors = OutlinedTextFieldDefaults.colors(
                                            focusedBorderColor = colors.verified,
                                            unfocusedBorderColor = colors.ruleStrong,
                                            focusedTextColor = colors.ink,
                                            unfocusedTextColor = colors.ink
                                        ),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("owner_sheet_webhook_input")
                                    )
                                    InkPrimaryButton(
                                        onClick = { onSaveAndTestSheetWebhook(webhookInput.trim()) },
                                        enabled = !isTestingSheet && webhookInput.isNotBlank(),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(48.dp)
                                            .testTag("owner_save_test_sheet_btn")
                                    ) {
                                        Text(
                                            text = if (isTestingSheet) "Testing Google Sheet…" else "Save & Test Sheet Connection",
                                            style = MaterialTheme.typography.labelLarge
                                        )
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Surface(
                                    onClick = onBackfillAllUsersToSheet,
                                    enabled = !isTestingSheet && ownerWebhookUrl.isNotBlank() && registeredUsers.isNotEmpty(),
                                    shape = RoundedCornerShape(999.dp),
                                    color = colors.paperElevated,
                                    border = BorderStroke(1.dp, colors.ruleStrong),
                                    modifier = Modifier
                                        .weight(1f)
                                        .defaultMinSize(minHeight = 42.dp)
                                        .testTag("owner_backfill_sheet_btn")
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.Center,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp)
                                    ) {
                                        Icon(Icons.Filled.Sync, contentDescription = null, tint = colors.ink, modifier = Modifier.size(15.dp))
                                        Spacer(Modifier.width(5.dp))
                                        Text("Push All (${registeredUsers.size})", style = MaterialTheme.typography.labelMedium, color = colors.ink)
                                    }
                                }
                                Surface(
                                    onClick = {
                                        val ok = GoogleSheetLeadSync.shareUsersCsvFile(context, registeredUsers)
                                        if (!ok) onToast("Could not export CSV file")
                                    },
                                    enabled = registeredUsers.isNotEmpty(),
                                    shape = RoundedCornerShape(999.dp),
                                    color = colors.paperElevated,
                                    border = BorderStroke(1.dp, colors.ruleStrong),
                                    modifier = Modifier
                                        .weight(1f)
                                        .defaultMinSize(minHeight = 42.dp)
                                        .testTag("owner_export_csv_btn")
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.Center,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp)
                                    ) {
                                        Icon(Icons.Filled.Download, contentDescription = null, tint = colors.ink, modifier = Modifier.size(15.dp))
                                        Spacer(Modifier.width(5.dp))
                                        Text("Export CSV", style = MaterialTheme.typography.labelMedium, color = colors.ink)
                                    }
                                }
                            }

                            if (isLoadingOwnerUsers) {
                                Text("Loading registered users…", style = MaterialTheme.typography.bodySmall, color = colors.inkSoft)
                            } else if (registeredUsers.isNotEmpty()) {
                                HorizontalDivider(color = colors.rule)
                                Text(
                                    text = "RECENT GMAIL SIGN-INS",
                                    fontFamily = MonoFont,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 10.sp,
                                    color = colors.inkMuted
                                )
                                registeredUsers.take(5).forEach { u ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = u.displayName.ifBlank { "Google User" },
                                                style = MaterialTheme.typography.labelMedium,
                                                color = colors.ink,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = u.email,
                                                fontFamily = MonoFont,
                                                fontSize = 10.5.sp,
                                                color = colors.inkSoft,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Text(
                                            text = "${u.signInCount}×",
                                            fontFamily = MonoFont,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 10.5.sp,
                                            color = colors.verified
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                HorizontalDivider(color = colors.rule)
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = "Independent student utility · not affiliated with any government body.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.inkMuted
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(
                            onClick = {
                                runCatching {
                                    context.startActivity(
                                        Intent(Intent.ACTION_VIEW, Uri.parse("https://jobdedo.pages.dev/#/privacy"))
                                    )
                                }.onFailure {
                                    onToast("Could not open browser for Privacy Policy")
                                }
                            },
                            modifier = Modifier.testTag("account_sheet_privacy_policy_btn")
                        ) {
                            Text(
                                text = "Privacy Policy",
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.iris
                            )
                        }
                        TextButton(
                            onClick = {
                                runCatching {
                                    context.startActivity(
                                        Intent(Intent.ACTION_VIEW, Uri.parse("https://jobdedo.pages.dev/#/delete-account"))
                                    )
                                }.onFailure {
                                    onToast("Could not open browser for Account Deletion page")
                                }
                            },
                            modifier = Modifier.testTag("account_sheet_delete_page_btn")
                        ) {
                            Text(
                                text = "Delete account",
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.stampRed
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CleanBenefitRow(
    icon: ImageVector,
    tint: Color,
    title: String,
    subtitle: String
) {
    val colors = LocalExamHallColors.current
    Row(
        verticalAlignment = if (subtitle.isNotBlank()) Alignment.Top else Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(tint.copy(alpha = 0.12f))
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(18.dp)
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = colors.ink
            )
            if (subtitle.isNotBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.inkSoft
                )
            }
        }
    }
}
