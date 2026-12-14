package com.example.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.LocalExamHallColors
import com.example.ui.theme.MonoFont
import android.provider.Settings
import kotlinx.coroutines.delay
import kotlin.math.sin
import kotlin.random.Random

/**
 * JobDedo office frog — six slow, independent motions on ONE portrait.
 *
 * The supplied artwork is rendered exactly once (never duplicated or masked),
 * so the face can never ghost into a "third eye". The life comes from:
 *  1. idle bob       2. lazy sway        3. breathing shoulders
 *  4. uneven blink   5. ringing phone    6. orbiting stationery + sparks
 *
 * Set [animate] to false (e.g. when the system prefers reduced motion) and the
 * portrait stands completely still while keeping every visual layer intact.
 */
@Composable
fun LivelyMascotPortrait(
    modifier: Modifier = Modifier,
    width: Dp = 152.dp,
    badge: String = "",
    animate: Boolean = true
) {
    val colors = LocalExamHallColors.current
    val arch = RoundedCornerShape(
        topStart = 68.dp,
        topEnd = 68.dp,
        bottomStart = 18.dp,
        bottomEnd = 18.dp
    )

    val transition = rememberInfiniteTransition(label = "mascot")
    val bob by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 6400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "mascotBob"
    )
    val sway by transition.animateFloat(
        initialValue = -1f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 8800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "mascotSway"
    )
    val breath by transition.animateFloat(
        initialValue = 0.995f,
        targetValue = 1.012f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 5200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "mascotBreath"
    )
    val ring by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 7600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "mascotRing"
    )
    val orbit by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 26000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "mascotOrbit"
    )
    val spark by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 7200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "mascotSpark"
    )

    // Deliberately uneven blink rhythm: one blink, a long rest, occasionally a
    // quick double blink. Never a metronome.
    val lid = remember { Animatable(0f) }
    LaunchedEffect(animate) {
        if (!animate) return@LaunchedEffect
        while (true) {
            delay(2400L + Random.nextLong(0L, 3600L))
            lid.animateTo(1f, tween(90, easing = FastOutSlowInEasing))
            lid.animateTo(0f, tween(120, easing = FastOutSlowInEasing))
            if (Random.nextInt(100) > 72) {
                delay(150)
                lid.animateTo(1f, tween(80))
                lid.animateTo(0f, tween(100))
            }
        }
    }

    Box(
        modifier = modifier
            .width(width)
            .aspectRatio(1f / 1.08f)
            .clip(arch)
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        colors.paperElevated,
                        colors.highlighter.copy(alpha = if (colors.isNight) 0.16f else 0.30f),
                        colors.omr.copy(alpha = if (colors.isNight) 0.22f else 0.11f)
                    )
                )
            )
            .border(1.dp, if (colors.isNight) colors.ruleStrong else colors.ink, arch)
            .testTag("mascot_portrait"),
        contentAlignment = Alignment.BottomCenter
    ) {
        // Motion 3b: a soft halo that breathes with the portrait.
        Canvas(Modifier.fillMaxSize()) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        colors.highlighter.copy(alpha = if (animate) 0.30f + 0.10f * breath else 0.28f),
                        Color.Transparent
                    ),
                    center = Offset(size.width * 0.46f, size.height * 0.36f),
                    radius = size.minDimension * 0.62f
                )
            )
        }

        // Motions 1–3: the single portrait bobs, sways and breathes.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val phase = bob * 2f * Math.PI.toFloat()
                    translationY = if (animate) sin(phase) * 5f else 0f
                    rotationZ = if (animate) sway * 1.15f else 0f
                    scaleX = if (animate) breath else 1f
                    scaleY = if (animate) 1f + (breath - 1f) * 1.7f else 1f
                    transformOrigin = TransformOrigin(0.5f, 0.94f)
                }
        ) {
            // THE single portrait. No duplicate, no mask.
            Image(
                painter = painterResource(id = R.drawable.img_jobdedo_mascot),
                contentDescription = "JobDedo mascot on a call",
                contentScale = ContentScale.Fit,
                alignment = Alignment.BottomCenter,
                modifier = Modifier.fillMaxSize()
            )

            // Motion 4: both eyelids + subtle eye glint glance aligned to the artwork.
            Canvas(Modifier.fillMaxSize()) {
                val eyes = listOf(0.262f, 0.642f)
                val eyeY = size.height * 0.248f
                val eyeRadius = size.width * 0.072f
                if (animate) {
                    val glintOffset = sway * size.width * 0.012f
                    eyes.forEach { ex ->
                        drawCircle(
                            color = Color.White.copy(alpha = 0.85f),
                            radius = size.width * 0.011f,
                            center = Offset(size.width * ex + glintOffset, eyeY - size.height * 0.008f)
                        )
                    }
                }
                if (lid.value > 0.01f) {
                    val lidHeight = size.height * 0.029f * lid.value
                    eyes.forEach { ex ->
                        val eyeX = size.width * ex
                        drawOval(
                            color = colors.verified,
                            topLeft = Offset(eyeX - eyeRadius, eyeY - lidHeight),
                            size = Size(eyeRadius * 2f, lidHeight * 2f)
                        )
                        drawLine(
                            color = colors.ink,
                            start = Offset(eyeX - eyeRadius, eyeY + lidHeight),
                            end = Offset(eyeX + eyeRadius, eyeY + lidHeight),
                            strokeWidth = 2f,
                            cap = StrokeCap.Round
                        )
                    }
                }
            }
        }

        // Motion 5: incoming-call rings and a live status dot around the phone.
        if (animate) {
            val ringPhase = (ring + 0.54f) % 1f
            if (ringPhase < 0.34f) {
                val progress = ringPhase / 0.34f
                Canvas(Modifier.fillMaxSize()) {
                    drawCircle(
                        color = colors.omr.copy(alpha = (1f - progress) * 0.55f),
                        radius = size.width * (0.05f + 0.075f * progress),
                        center = Offset(size.width * 0.855f, size.height * 0.31f),
                        style = Stroke(width = 2f)
                    )
                }
            }
            Canvas(Modifier.fillMaxSize()) {
                val dot = Offset(size.width * 0.882f, size.height * 0.298f)
                drawCircle(color = colors.verified, radius = size.width * 0.0125f, center = dot)
                drawCircle(
                    color = colors.paperElevated,
                    radius = size.width * 0.019f,
                    center = dot,
                    style = Stroke(width = 2f)
                )
            }

            // Motion 6a: a floating highlighter spark and a drifting ink dot.
            Canvas(Modifier.fillMaxSize()) {
                val sparkRadius = size.width * 0.011f + spark * size.width * 0.004f
                val sparkX = size.width * 0.14f
                val sparkY = size.height * 0.27f - spark * size.height * 0.035f
                val diamond = Path().apply {
                    moveTo(sparkX, sparkY - sparkRadius)
                    lineTo(sparkX + sparkRadius, sparkY)
                    lineTo(sparkX, sparkY + sparkRadius)
                    lineTo(sparkX - sparkRadius, sparkY)
                    close()
                }
                drawPath(diamond, colors.highlighter)
                drawPath(diamond, colors.ink.copy(alpha = 0.45f), style = Stroke(width = 1.2f))
                drawCircle(
                    color = colors.omr,
                    radius = size.width * 0.009f,
                    center = Offset(size.width * 0.20f, size.height * (0.46f + spark * 0.03f))
                )
            }

            // Motion 6b: a deadline dot and mini "JD" stamp orbiting slowly.
            Box(
                modifier = Modifier
                    .size(width * 0.27f)
                    .padding(start = width * 0.06f, bottom = width * 0.12f)
                    .graphicsLayer { rotationZ = orbit }
            ) {
                Box(
                    Modifier
                        .size(7.dp)
                        .align(Alignment.TopCenter)
                        .clip(CircleShape)
                        .background(colors.omr)
                        .border(1.dp, colors.ink, CircleShape)
                )
                Text(
                    text = "JD",
                    fontFamily = MonoFont,
                    fontWeight = FontWeight.Bold,
                    fontSize = 7.sp,
                    color = colors.highlighterInk,
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .graphicsLayer { rotationZ = -orbit - 9f }
                        .background(colors.highlighter, RoundedCornerShape(2.dp))
                        .border(1.dp, colors.ink, RoundedCornerShape(2.dp))
                        .padding(horizontal = 2.dp, vertical = 1.dp)
                )
            }
        }

        if (badge.isNotBlank()) {
            Text(
                text = badge,
                fontFamily = MonoFont,
                fontWeight = FontWeight.Bold,
                fontSize = 8.sp,
                color = colors.paperElevated,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(8.dp)
                    .background(colors.ink, RoundedCornerShape(99.dp))
                    .padding(horizontal = 6.dp, vertical = 3.dp)
            )
        }
    }
}


/**
 * Respects the system "Remove animations" / Animator duration scale setting,
 * so the mascot stands still for anyone who has asked for reduced motion.
 */
@Composable
fun rememberSystemMotionEnabled(): Boolean {
    val context = LocalContext.current
    return remember(context) {
        try {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f
            ) != 0f
        } catch (_: Exception) {
            true
        }
    }
}
