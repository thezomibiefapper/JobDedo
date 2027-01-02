package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.filled.BookmarkAdded
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.components.BrandMarkDot
import com.example.ui.components.ExamPaperBackground
import com.example.ui.components.GoogleGLogo
import com.example.ui.components.GoogleSignInButton
import com.example.ui.components.InkSecondaryButton
import com.example.ui.theme.BrandLogoFont
import com.example.ui.theme.DisplayFont
import com.example.ui.theme.LocalExamHallColors
import com.example.ui.theme.MonoFont

/**
 * Semi-mandatory first-launch Google Sign-In screen.
 * Encourages signing in for cross-device sync while always offering a clear Skip option
 * so users can browse deadlines and set local reminders without an account.
 */
@Composable
fun LoginPromptScreen(
    isSigningIn: Boolean,
    authError: String?,
    onSignInWithGoogle: () -> Unit,
    onSkip: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalExamHallColors.current
    val context = LocalContext.current

    ExamPaperBackground(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 22.dp, vertical = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 520.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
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

                Surface(
                    shape = CircleShape,
                    color = if (colors.isNight) Color(0xFF1F2126) else Color.White,
                    border = BorderStroke(1.dp, colors.ruleStrong),
                    shadowElevation = if (colors.isNight) 0.dp else 2.dp,
                    modifier = Modifier.size(64.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        GoogleGLogo(size = 30.dp)
                    }
                }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "RECOMMENDED · OPTIONAL SYNC",
                        fontFamily = MonoFont,
                        fontWeight = FontWeight.Bold,
                        fontSize = 10.5.sp,
                        letterSpacing = 0.7.sp,
                        color = colors.omr
                    )
                    Text(
                        text = "Sign in to JobDedo",
                        fontFamily = DisplayFont,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 28.sp,
                        letterSpacing = (-0.5).sp,
                        textAlign = TextAlign.Center,
                        color = colors.ink
                    )
                    Text(
                        text = "Back up your saved exams, calendar dates, and reminders across devices — or skip and browse locally.",
                        style = MaterialTheme.typography.bodyMedium,
                        textAlign = TextAlign.Center,
                        color = colors.inkSoft,
                        modifier = Modifier.padding(horizontal = 6.dp)
                    )
                }

                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = colors.paperElevated,
                    border = BorderStroke(1.dp, colors.rule),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        LoginBenefitRow(
                            icon = Icons.Filled.BookmarkAdded,
                            tint = colors.omr,
                            title = "Save exams & jobs to your desk"
                        )
                        LoginBenefitRow(
                            icon = Icons.Filled.CalendarMonth,
                            tint = colors.cobalt,
                            title = "Filter Calendar to only your exams"
                        )
                        LoginBenefitRow(
                            icon = Icons.Filled.NotificationsActive,
                            tint = colors.verified,
                            title = "Keep reminders synced across phones"
                        )
                    }
                }

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    GoogleSignInButton(
                        onClick = onSignInWithGoogle,
                        isLoading = isSigningIn,
                        label = "Continue with Google",
                        modifier = Modifier.testTag("login_prompt_google_signin_btn")
                    )

                    if (!authError.isNullOrBlank()) {
                        Text(
                            text = authError,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.stampRed,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("login_prompt_error_text")
                        )
                    }

                    InkSecondaryButton(
                        onClick = onSkip,
                        enabled = !isSigningIn,
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 52.dp)
                            .testTag("login_prompt_skip_btn")
                    ) {
                        Text(
                            text = "Skip for now",
                            style = MaterialTheme.typography.labelLarge,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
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
                            text = "Syncs name, email, saved exams & eligibility profile.",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.inkMuted,
                            textAlign = TextAlign.Center
                        )
                    }
                    Text(
                        text = "Privacy Policy",
                        style = MaterialTheme.typography.bodySmall.copy(
                            textDecoration = TextDecoration.Underline
                        ),
                        color = colors.inkSoft,
                        modifier = Modifier
                            .clickable {
                                runCatching {
                                    context.startActivity(
                                        Intent(Intent.ACTION_VIEW, Uri.parse("https://jobdedo.pages.dev/#/privacy"))
                                    )
                                }
                            }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                            .testTag("login_prompt_privacy_link")
                    )
                }
            }
        }
    }
}

@Composable
private fun LoginBenefitRow(
    icon: ImageVector,
    tint: Color,
    title: String
) {
    val colors = LocalExamHallColors.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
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
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = colors.ink,
            modifier = Modifier.weight(1f)
        )
    }
}
