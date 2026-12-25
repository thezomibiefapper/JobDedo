package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.EventRepeat
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.ai.AiStrategistRequest
import com.example.data.ai.ExamCycleForecastRequest
import com.example.data.model.DeadlineRowUi
import com.example.data.model.FamilySummaryUi
import com.example.ui.theme.LocalExamHallColors
import com.example.ui.theme.MonoFont
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AskAiPickerSheet(
    families: List<FamilySummaryUi>,
    deadlines: List<DeadlineRowUi>,
    onRunStrategist: (AiStrategistRequest) -> Unit,
    onRunCycleForecast: (ExamCycleForecastRequest) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = LocalExamHallColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var query by remember { mutableStateOf("") }

    val q = query.trim().lowercase(Locale.ROOT)
    val nearestByFamily = remember(deadlines) {
        deadlines.groupBy { it.familyId }.mapValues { (_, list) -> list.minByOrNull { it.daysLeft } }
    }
    val realFamilies = remember(families) {
        families.filter { it.id != "unmatched" }
    }
    val matchedFamilies = remember(realFamilies, q) {
        if (q.isEmpty()) {
            val priority = listOf("upsc-cse", "ssc-cgl", "ibps-po", "sbi-po", "rrb-ntpc", "gate", "ugc-net", "ctet", "rbi-grade-b", "nda")
            realFamilies.sortedBy { fam ->
                val idx = priority.indexOfFirst { fam.id.contains(it) }
                if (idx >= 0) idx else 100
            }.take(16)
        } else {
            realFamilies.filter {
                it.name.lowercase(Locale.ROOT).contains(q) ||
                    it.id.lowercase(Locale.ROOT).contains(q) ||
                    it.orgAbbr.lowercase(Locale.ROOT).contains(q)
            }.take(20)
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
                .fillMaxHeight(0.86f)
                .navigationBarsPadding()
                .padding(horizontal = 18.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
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
                            text = "ASK AI · GEMINI STRATEGIST",
                            fontFamily = MonoFont,
                            fontWeight = FontWeight.Bold,
                            fontSize = 10.sp,
                            letterSpacing = 0.7.sp,
                            color = colors.iris
                        )
                        Text(
                            text = "Pick or type any exam",
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.ink
                        )
                    }
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Filled.Close, contentDescription = "Close Ask AI", tint = colors.inkSoft)
                }
            }

            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Search UPSC, SSC CGL, UIIC AO, MPPSC…") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, tint = colors.inkSoft) },
                trailingIcon = {
                    if (query.isNotBlank()) {
                        IconButton(onClick = { query = "" }) {
                            Icon(Icons.Filled.Close, contentDescription = "Clear", tint = colors.inkSoft)
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(10.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = colors.iris,
                    unfocusedBorderColor = colors.ruleStrong
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("ask_ai_picker_input")
            )

            // Custom exam instant action when typed query doesn't match top result
            if (query.trim().length >= 3) {
                val customTitle = query.trim()
                val customSlug = customTitle.lowercase(Locale.ROOT)
                    .replace(Regex("[^a-z0-9]+"), "-")
                    .trim('-')
                    .ifBlank { "custom-exam" }
                PaperCard(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(12.dp)
                ) {
                    Text(
                        text = "ASK ABOUT \"$customTitle\"",
                        fontFamily = MonoFont,
                        fontWeight = FontWeight.Bold,
                        fontSize = 10.sp,
                        color = colors.iris
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        InkPrimaryButton(
                            onClick = {
                                onDismiss()
                                onRunStrategist(
                                    AiStrategistRequest(
                                        familyId = "custom:$customSlug",
                                        examTitle = customTitle,
                                        noticeSummary = "Direct user query for $customTitle. Verify final notification details on the conducting body's official website.",
                                        officialUrl = "",
                                        daysLeft = null,
                                        stageLabel = "General Prep & Eligibility"
                                    )
                                )
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("AI Brief", style = MaterialTheme.typography.labelLarge)
                        }
                        InkSecondaryButton(
                            onClick = {
                                onDismiss()
                                onRunCycleForecast(
                                    ExamCycleForecastRequest(
                                        familyId = "custom:$customSlug",
                                        examName = customTitle,
                                        orgAbbr = "India Exam",
                                        officialUrl = "",
                                        description = "Direct user query for $customTitle. Verify final dates on the conducting body's official website.",
                                        hasActiveNotice = false
                                    )
                                )
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Filled.EventRepeat, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Next Cycle", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }

            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 16.dp)
            ) {
                items(matchedFamilies, key = { it.id }) { fam ->
                    val nearest = nearestByFamily[fam.id]
                    PaperCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("ask_ai_family_${fam.id}"),
                        shadowOffset = 2.dp,
                        contentPadding = PaddingValues(12.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = fam.name,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = colors.ink,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = buildString {
                                            append(fam.orgAbbr)
                                            if (nearest != null) {
                                                append(" · ${nearest.daysLeft}d left (${nearest.stageLabel})")
                                            } else if (!fam.qualificationLevel.isNullOrBlank()) {
                                                append(" · ${fam.qualificationLevel}")
                                            }
                                        },
                                        fontFamily = MonoFont,
                                        fontSize = 10.5.sp,
                                        color = colors.inkSoft,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(colors.iris.copy(alpha = 0.14f))
                                        .border(1.dp, colors.iris, RoundedCornerShape(8.dp))
                                        .clickable {
                                            onDismiss()
                                            onRunStrategist(
                                                AiStrategistRequest(
                                                    familyId = fam.id,
                                                    examTitle = nearest?.title ?: fam.name,
                                                    noticeSummary = fam.name,
                                                    officialUrl = nearest?.officialUrl.orEmpty(),
                                                    daysLeft = nearest?.daysLeft,
                                                    stageLabel = nearest?.stageLabel
                                                )
                                            )
                                        }
                                        .padding(vertical = 8.dp)
                                ) {
                                    Text(
                                        text = "AI Strategy Brief",
                                        fontFamily = MonoFont,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 11.sp,
                                        color = colors.iris
                                    )
                                }
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(colors.surfaceSubtle)
                                        .border(1.dp, colors.ruleStrong, RoundedCornerShape(8.dp))
                                        .clickable {
                                            onDismiss()
                                            onRunCycleForecast(
                                                ExamCycleForecastRequest(
                                                    familyId = fam.id,
                                                    examName = fam.name,
                                                    orgAbbr = fam.orgAbbr,
                                                    officialUrl = nearest?.officialUrl.orEmpty(),
                                                    description = fam.qualificationLevel?.let { "${fam.name} ($it)" } ?: fam.name,
                                                    hasActiveNotice = nearest != null
                                                )
                                            )
                                        }
                                        .padding(vertical = 8.dp)
                                ) {
                                    Text(
                                        text = "Predict Next Date",
                                        fontFamily = MonoFont,
                                        fontWeight = FontWeight.Medium,
                                        fontSize = 11.sp,
                                        color = colors.ink
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
