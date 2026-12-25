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
 * Original JobDedo editorial emblem: minimalist notice clipboard with alert bell & checkmark stamp.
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
            .semantics { contentDescription = "JobDedo emblem" }
    ) {
        val w = this.size.width
        val h = this.size.height
        val inkCol = if (colors.isNight) colors.ink else Color(0xFF184E3A)
        val goldCol = Color(0xFFE0A82E)
        val paperCol = colors.paperElevated
        val strokeMain = Stroke(width = 2.0.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        val strokeLine = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)

        // Clipboard body
        val board = Path().apply {
            moveTo(w * 0.34f, h * 0.22f)
            lineTo(w * 0.22f, h * 0.22f)
            quadraticTo(w * 0.16f, h * 0.22f, w * 0.16f, h * 0.29f)
            lineTo(w * 0.16f, h * 0.80f)
            quadraticTo(w * 0.16f, h * 0.87f, w * 0.23f, h * 0.87f)
            lineTo(w * 0.68f, h * 0.87f)
            quadraticTo(w * 0.75f, h * 0.87f, w * 0.75f, h * 0.80f)
            lineTo(w * 0.75f, h * 0.45f)
        }
        drawPath(board, color = inkCol, style = strokeMain)

        // Clip clasp
        val clasp = Path().apply {
            moveTo(w * 0.32f, h * 0.18f)
            lineTo(w * 0.41f, h * 0.18f)
            quadraticTo(w * 0.455f, h * 0.10f, w * 0.50f, h * 0.18f)
            lineTo(w * 0.59f, h * 0.18f)
            lineTo(w * 0.59f, h * 0.27f)
            lineTo(w * 0.32f, h * 0.27f)
            close()
        }
        drawPath(clasp, color = paperCol)
        drawPath(clasp, color = inkCol, style = strokeLine)

        // Notice lines
        drawLine(inkCol, Offset(w * 0.29f, h * 0.40f), Offset(w * 0.54f, h * 0.40f), strokeWidth = 1.6.dp.toPx(), cap = StrokeCap.Round)
        drawLine(inkCol, Offset(w * 0.29f, h * 0.49f), Offset(w * 0.49f, h * 0.49f), strokeWidth = 1.6.dp.toPx(), cap = StrokeCap.Round)

        // Gold verified checkmark stamp
        val stampCenter = Offset(w * 0.455f, h * 0.68f)
        drawCircle(color = goldCol, radius = w * 0.135f, center = stampCenter)
        val check = Path().apply {
            moveTo(w * 0.395f, h * 0.68f)
            lineTo(w * 0.44f, h * 0.725f)
            lineTo(w * 0.52f, h * 0.635f)
        }
        drawPath(check, color = Color.White, style = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))

        // Top-right alert bell
        val bell = Path().apply {
            moveTo(w * 0.76f, h * 0.16f)
            cubicTo(w * 0.65f, h * 0.16f, w * 0.64f, h * 0.28f, w * 0.64f, h * 0.31f)
            lineTo(w * 0.60f, h * 0.36f)
            lineTo(w * 0.92f, h * 0.36f)
            lineTo(w * 0.88f, h * 0.31f)
            cubicTo(w * 0.88f, h * 0.28f, w * 0.87f, h * 0.16f, w * 0.76f, h * 0.16f)
            close()
        }
        drawPath(bell, color = inkCol)
        drawCircle(color = inkCol, radius = w * 0.036f, center = Offset(w * 0.76f, h * 0.39f))
    }
}
