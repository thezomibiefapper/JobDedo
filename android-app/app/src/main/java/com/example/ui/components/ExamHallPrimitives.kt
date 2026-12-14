package com.example.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.LocalExamHallColors
import com.example.ui.theme.MonoFont

enum class StampVariant {
    VERIFIED, OFFICIAL, REPORTED, EXPECTED, CHANGED, CANCELLED, SAMPLE, REMINDER_SET
}

/**
 * Clean warm archival paper canvas with a subtle editorial warmth wash.
 */
@Composable
fun ExamPaperBackground(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val colors = LocalExamHallColors.current
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.paper)
            .drawBehind {
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            colors.omr.copy(alpha = if (colors.isNight) 0.06f else 0.045f),
                            Color.Transparent
                        ),
                        center = Offset(size.width * 0.92f, size.height * 0.08f),
                        radius = size.width * 0.72f
                    )
                )
            },
        content = content
    )
}

/**
 * Elevated warm-ivory editorial card with soft ambient shadow & crisp hairline rim.
 */
@Composable
fun PaperCard(
    modifier: Modifier = Modifier,
    shadowOffset: Dp = 2.dp,
    borderWidth: Dp = 1.dp,
    containerColor: Color? = null,
    contentPadding: PaddingValues = PaddingValues(16.dp),
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val colors = LocalExamHallColors.current
    val fill = containerColor ?: colors.paperElevated
    val borderCol = if (colors.isNight) colors.ruleStrong else colors.rule
    val shape = RoundedCornerShape(16.dp)
    val elevation = if (colors.isNight) 0.dp else shadowOffset.coerceAtLeast(1.5.dp)

    if (onClick != null) {
        Surface(
            onClick = onClick,
            modifier = modifier,
            shape = shape,
            color = fill,
            shadowElevation = elevation,
            tonalElevation = 0.dp,
            border = BorderStroke(borderWidth, borderCol)
        ) {
            Column(modifier = Modifier.padding(contentPadding), content = content)
        }
    } else {
        Surface(
            modifier = modifier,
            shape = shape,
            color = fill,
            shadowElevation = elevation,
            tonalElevation = 0.dp,
            border = BorderStroke(borderWidth, borderCol)
        ) {
            Column(modifier = Modifier.padding(contentPadding), content = content)
        }
    }
}

@Composable
fun InkPrimaryButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable RowScope.() -> Unit
) {
    val colors = LocalExamHallColors.current
    val shape = RoundedCornerShape(12.dp)
    Button(
        onClick = onClick,
        enabled = enabled,
        shape = shape,
        colors = ButtonDefaults.buttonColors(
            containerColor = colors.omr,
            contentColor = Color.White,
            disabledContainerColor = colors.surfaceSubtle,
            disabledContentColor = colors.inkMuted
        ),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        modifier = modifier
            .defaultMinSize(minHeight = 48.dp)
            .fillMaxWidth(),
        content = content
    )
}

@Composable
fun InkSecondaryButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    highlighted: Boolean = false,
    content: @Composable RowScope.() -> Unit
) {
    val colors = LocalExamHallColors.current
    val shape = RoundedCornerShape(12.dp)
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        shape = shape,
        border = BorderStroke(
            width = 1.dp,
            color = if (highlighted) colors.omr else colors.ruleStrong
        ),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = if (highlighted) colors.omr.copy(alpha = 0.08f) else colors.paperElevated,
            contentColor = if (highlighted) colors.omr else colors.ink
        ),
        contentPadding = PaddingValues(horizontal = 13.dp, vertical = 10.dp),
        modifier = modifier.defaultMinSize(minHeight = 44.dp),
        content = content
    )
}

/**
 * Refined status badge pill.
 */
@Composable
fun RubberStamp(
    text: String,
    variant: StampVariant,
    modifier: Modifier = Modifier,
    animateSlam: Boolean = false
) {
    val colors = LocalExamHallColors.current
    val stampColor = when (variant) {
        StampVariant.VERIFIED, StampVariant.OFFICIAL, StampVariant.REMINDER_SET -> colors.verified
        StampVariant.CANCELLED -> colors.stampRed
        StampVariant.CHANGED -> colors.omr
        StampVariant.REPORTED, StampVariant.EXPECTED, StampVariant.SAMPLE -> colors.amber
    }
    var landed by remember(animateSlam, text) { mutableStateOf(!animateSlam) }
    LaunchedEffect(animateSlam, text) {
        if (animateSlam) landed = true
    }
    val scale by animateFloatAsState(
        targetValue = if (landed) 1f else 1.18f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "stamp_slam"
    )

    Box(
        modifier = modifier
            .scale(scale)
            .clip(RoundedCornerShape(999.dp))
            .background(stampColor.copy(alpha = if (colors.isNight) 0.18f else 0.10f))
            .border(1.dp, stampColor.copy(alpha = 0.42f), RoundedCornerShape(999.dp))
            .padding(horizontal = 8.dp, vertical = 3.dp)
    ) {
        Text(
            text = text.uppercase(),
            fontFamily = MonoFont,
            fontWeight = FontWeight.Bold,
            fontSize = 10.sp,
            letterSpacing = 0.5.sp,
            color = stampColor,
            maxLines = 1
        )
    }
}

@Composable
fun SourceDomainChip(
    domain: String,
    modifier: Modifier = Modifier
) {
    val colors = LocalExamHallColors.current
    Text(
        text = domain.ifBlank { "official" },
        fontFamily = MonoFont,
        fontSize = 11.sp,
        color = colors.inkMuted,
        maxLines = 1,
        modifier = modifier
    )
}

/**
 * Pill capsule filter tab matching the refined crimson-selected / ivory-outlined chips.
 */
@Composable
fun FilterPaperTab(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalExamHallColors.current
    val shape = RoundedCornerShape(999.dp)
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .defaultMinSize(minHeight = 38.dp)
            .clip(shape)
            .background(if (selected) colors.omr else colors.paperElevated)
            .border(
                width = 1.dp,
                color = if (selected) colors.omr else colors.ruleStrong,
                shape = shape
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 7.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            fontSize = 13.sp,
            color = if (selected) Color.White else colors.ink,
            maxLines = 1
        )
    }
}

/**
 * Clean hairline horizontal divider inside cards.
 */
@Composable
fun PerforatedDivider(
    modifier: Modifier = Modifier
) {
    val colors = LocalExamHallColors.current
    HorizontalDivider(
        modifier = modifier.fillMaxWidth(),
        thickness = 1.dp,
        color = colors.rule
    )
}

/**
 * Deterministic Admit-Card decorative barcode drawn on Canvas.
 */
@Composable
fun BarcodeGraphic(
    seed: String,
    modifier: Modifier = Modifier
) {
    val colors = LocalExamHallColors.current
    Canvas(modifier = modifier.size(width = 76.dp, height = 24.dp)) {
        val hash = seed.hashCode()
        var x = 0f
        var idx = 0
        while (x < size.width - 3f) {
            val w = (((hash ushr (idx % 24)) and 3) + 1) * 1.15.dp.toPx()
            val gap = ((((hash ushr ((idx + 7) % 24)) and 2) + 1) * 1.35.dp.toPx())
            if (x + w <= size.width) {
                drawRect(
                    color = colors.inkSoft.copy(alpha = 0.72f),
                    topLeft = Offset(x, 0f),
                    size = Size(w, size.height)
                )
            }
            x += w + gap
            idx++
        }
    }
}

/**
 * Subtle crimson reading-progress rail on the left margin.
 */
@Composable
fun PencilScrollProgress(
    listState: LazyListState,
    modifier: Modifier = Modifier
) {
    val colors = LocalExamHallColors.current
    val progress by remember(listState) {
        derivedStateOf {
            val total = listState.layoutInfo.totalItemsCount
            if (total <= 1) 0f
            else (listState.firstVisibleItemIndex.toFloat() / (total - 1).coerceAtLeast(1)).coerceIn(0f, 1f)
        }
    }
    Box(
        modifier = modifier
            .width(2.5.dp)
            .fillMaxHeight()
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(progress.coerceAtLeast(0.04f))
                .background(colors.omr.copy(alpha = 0.75f))
        )
    }
}

/**
 * Pure black-and-white line-art outline emblem of the suited JobDedo mascot beside the masthead.
 */
@Composable
fun BrandMarkDot(
    modifier: Modifier = Modifier,
    size: Dp = 36.dp
) {
    val colors = LocalExamHallColors.current
    Canvas(
        modifier = modifier
            .size(size)
            .semantics { contentDescription = "JobDedo mascot mark" }
    ) {
        val w = this.size.width
        val h = this.size.height
        val lineCol = colors.ink
        val fillPaper = colors.paperElevated
        val strokeMain = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        val strokeFine = Stroke(width = 1.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        val strokeMicro = Stroke(width = 0.95.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)

        // Pure monochrome head silhouette matching the twin overlapping brow domes & wide cheeks
        val headOutline = Path().apply {
            moveTo(w * 0.16f, h * 0.37f)
            // Left brow dome rising to peak, sloping slightly to center bridge
            cubicTo(w * 0.17f, h * 0.22f, w * 0.35f, h * 0.16f, w * 0.45f, h * 0.24f)
            // Right brow dome tucked slightly higher/behind
            cubicTo(w * 0.54f, h * 0.14f, w * 0.74f, h * 0.16f, w * 0.78f, h * 0.31f)
            // Right temple & eye edge
            cubicTo(w * 0.85f, h * 0.38f, w * 0.85f, h * 0.56f, w * 0.75f, h * 0.66f)
            // Wide chin/jawline sweep
            cubicTo(w * 0.60f, h * 0.72f, w * 0.34f, h * 0.73f, w * 0.17f, h * 0.67f)
            // Wide rounded left frog cheek
            cubicTo(w * 0.06f, h * 0.61f, w * 0.06f, h * 0.46f, w * 0.13f, h * 0.41f)
            quadraticTo(w * 0.13f, h * 0.38f, w * 0.16f, h * 0.37f)
            close()
        }
        drawPath(path = headOutline, color = fillPaper)
        drawPath(path = headOutline, color = lineCol, style = strokeMain)

        // Subtle inner brow dome bridge & hooded brow ridge over the right eye
        drawPath(
            path = Path().apply {
                moveTo(w * 0.43f, h * 0.24f)
                quadraticTo(w * 0.47f, h * 0.26f, w * 0.50f, h * 0.29f)
            },
            color = lineCol,
            style = strokeMicro
        )
        drawPath(
            path = Path().apply {
                moveTo(w * 0.45f, h * 0.33f)
                quadraticTo(w * 0.63f, h * 0.29f, w * 0.80f, h * 0.33f)
            },
            color = lineCol,
            style = strokeFine
        )

        // Left eye: wide horizontal shape with pointed outer tip
        val leftEye = Path().apply {
            moveTo(w * 0.19f, h * 0.42f)
            cubicTo(w * 0.30f, h * 0.35f, w * 0.44f, h * 0.36f, w * 0.52f, h * 0.43f)
            cubicTo(w * 0.44f, h * 0.49f, w * 0.29f, h * 0.48f, w * 0.19f, h * 0.42f)
            close()
        }
        drawPath(leftEye, color = fillPaper)
        drawPath(leftEye, color = lineCol, style = strokeFine)

        // Right eye: heavy straighter upper lid + rounded lower lid
        val rightEye = Path().apply {
            moveTo(w * 0.51f, h * 0.39f)
            cubicTo(w * 0.62f, h * 0.36f, w * 0.74f, h * 0.36f, w * 0.82f, h * 0.38f)
            cubicTo(w * 0.84f, h * 0.44f, w * 0.77f, h * 0.50f, w * 0.66f, h * 0.50f)
            cubicTo(w * 0.57f, h * 0.50f, w * 0.51f, h * 0.46f, w * 0.51f, h * 0.39f)
            close()
        }
        drawPath(rightEye, color = fillPaper)
        drawPath(rightEye, color = lineCol, style = strokeFine)

        // Large bold side-eyeing black pupils + crisp white highlight glints
        val leftPupil = Offset(w * 0.415f, h * 0.425f)
        val rightPupil = Offset(w * 0.695f, h * 0.430f)
        drawOval(
            color = lineCol,
            topLeft = Offset(leftPupil.x - w * 0.068f, leftPupil.y - h * 0.056f),
            size = androidx.compose.ui.geometry.Size(w * 0.136f, h * 0.112f)
        )
        drawOval(
            color = lineCol,
            topLeft = Offset(rightPupil.x - w * 0.068f, rightPupil.y - h * 0.056f),
            size = androidx.compose.ui.geometry.Size(w * 0.136f, h * 0.112f)
        )
        // Primary & secondary catchlights matching the illustration
        drawCircle(
            color = fillPaper,
            radius = w * 0.021f,
            center = Offset(leftPupil.x - w * 0.022f, leftPupil.y - h * 0.016f)
        )
        drawCircle(
            color = fillPaper,
            radius = w * 0.010f,
            center = Offset(leftPupil.x + w * 0.018f, leftPupil.y + h * 0.018f)
        )
        drawCircle(
            color = fillPaper,
            radius = w * 0.021f,
            center = Offset(rightPupil.x - w * 0.022f, rightPupil.y - h * 0.016f)
        )
        drawCircle(
            color = fillPaper,
            radius = w * 0.010f,
            center = Offset(rightPupil.x + w * 0.018f, rightPupil.y + h * 0.018f)
        )

        // Short under-eye bag / crease lines
        drawPath(
            path = Path().apply {
                moveTo(w * 0.34f, h * 0.515f)
                quadraticTo(w * 0.43f, h * 0.51f, w * 0.50f, h * 0.50f)
            },
            color = lineCol,
            style = strokeMicro
        )
        drawPath(
            path = Path().apply {
                moveTo(w * 0.53f, h * 0.515f)
                quadraticTo(w * 0.61f, h * 0.525f, w * 0.68f, h * 0.515f)
            },
            color = lineCol,
            style = strokeMicro
        )

        // Signature wide wavy closed lip loop + horizontal parting wave
        val lipLoop = Path().apply {
            moveTo(w * 0.28f, h * 0.615f)
            cubicTo(w * 0.36f, h * 0.56f, w * 0.54f, h * 0.555f, w * 0.77f, h * 0.575f)
            cubicTo(w * 0.80f, h * 0.585f, w * 0.79f, h * 0.615f, w * 0.74f, h * 0.625f)
            cubicTo(w * 0.55f, h * 0.645f, w * 0.38f, h * 0.655f, w * 0.29f, h * 0.645f)
            cubicTo(w * 0.26f, h * 0.640f, w * 0.26f, h * 0.625f, w * 0.28f, h * 0.615f)
            close()
        }
        drawPath(lipLoop, color = fillPaper)
        drawPath(lipLoop, color = lineCol, style = strokeFine)
        drawPath(
            path = Path().apply {
                moveTo(w * 0.33f, h * 0.62f)
                cubicTo(w * 0.46f, h * 0.61f, w * 0.58f, h * 0.585f, w * 0.75f, h * 0.595f)
            },
            color = lineCol,
            style = strokeMicro
        )

        // Open shirt collar V + solid monochrome tie in pure black & white
        val collarFill = Path().apply {
            moveTo(w * 0.14f, h * 0.72f)
            lineTo(w * 0.46f, h * 0.72f)
            lineTo(w * 0.37f, h * 0.85f)
            close()
        }
        val rightCollarFill = Path().apply {
            moveTo(w * 0.54f, h * 0.72f)
            lineTo(w * 0.74f, h * 0.72f)
            lineTo(w * 0.62f, h * 0.83f)
            close()
        }
        drawPath(collarFill, color = fillPaper)
        drawPath(collarFill, color = lineCol, style = strokeFine)
        drawPath(rightCollarFill, color = fillPaper)
        drawPath(rightCollarFill, color = lineCol, style = strokeFine)

        val tieKnot = Path().apply {
            moveTo(w * 0.45f, h * 0.73f)
            lineTo(w * 0.55f, h * 0.73f)
            lineTo(w * 0.525f, h * 0.82f)
            lineTo(w * 0.475f, h * 0.82f)
            close()
        }
        val tieBlade = Path().apply {
            moveTo(w * 0.475f, h * 0.82f)
            lineTo(w * 0.525f, h * 0.82f)
            lineTo(w * 0.555f, h * 0.96f)
            lineTo(w * 0.50f, h * 0.99f)
            lineTo(w * 0.445f, h * 0.96f)
            close()
        }
        drawPath(tieKnot, color = lineCol)
        drawPath(tieBlade, color = lineCol)
    }
}
