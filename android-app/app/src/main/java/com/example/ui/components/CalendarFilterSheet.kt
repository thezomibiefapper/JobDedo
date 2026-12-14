package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.SectorTaxonomy
import com.example.ui.theme.LocalExamHallColors
import com.example.ui.theme.MonoFont

enum class CalendarStageMode(val label: String) {
    KEY_DATES("All Key"),
    LAST_DATES("Last Dates"),
    EXAM_DATES("Exam Dates")
}

fun isLastDateStage(stage: String): Boolean =
    stage == "application_end" || stage == "correction_end"

fun isExamDateStage(stage: String): Boolean =
    stage == "exam" || stage == "interview"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CalendarFilterSheet(
    selectedSector: String?,
    selectedStateCode: String?,
    selectedFamilyId: String?,
    includeOtherStages: Boolean,
    familyOptions: List<Pair<String, String>>,
    onSelectSector: (String?) -> Unit,
    onSelectState: (String?) -> Unit,
    onSelectFamily: (String?) -> Unit,
    onToggleIncludeOtherStages: (Boolean) -> Unit,
    onResetAll: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = LocalExamHallColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var stateQuery by remember { mutableStateOf("") }

    val filteredStates = remember(stateQuery) {
        val q = stateQuery.trim().lowercase()
        if (q.isEmpty()) SectorTaxonomy.ALL_STATES_AND_UTS
        else SectorTaxonomy.ALL_STATES_AND_UTS.filter {
            it.label.lowercase().contains(q) || it.code.lowercase().contains(q)
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.paperElevated,
        contentColor = colors.ink
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 6.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "CALENDAR FILTERS",
                        fontFamily = MonoFont,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                        color = colors.omrDeep
                    )
                    Text(
                        text = "Refine Date Sheet",
                        style = MaterialTheme.typography.headlineSmall,
                        color = colors.ink
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("cal_filter_sheet_close")
                ) {
                    Icon(Icons.Filled.Close, contentDescription = "Close calendar filters", tint = colors.ink)
                }
            }

            // Include Other Stages Toggle
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(colors.surfaceSubtle)
                    .border(1.dp, colors.rule, RoundedCornerShape(10.dp))
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                    Text(
                        text = "Include Notification & Opening Dates",
                        style = MaterialTheme.typography.labelLarge,
                        color = colors.ink
                    )
                    Text(
                        text = "Off by default so the grid highlights only submission deadlines and exam days.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.inkSoft
                    )
                }
                Switch(
                    checked = includeOtherStages,
                    onCheckedChange = onToggleIncludeOtherStages,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = colors.paperElevated,
                        checkedTrackColor = colors.omrDeep
                    ),
                    modifier = Modifier.testTag("cal_filter_include_other_switch")
                )
            }

            // Sector Chips
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "SECTOR",
                    fontFamily = MonoFont,
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.sp,
                    color = colors.inkSoft
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterPaperTab(
                        label = "All Sectors",
                        selected = selectedSector == null,
                        onClick = { onSelectSector(null) },
                        modifier = Modifier.testTag("cal_sector_all")
                    )
                    SectorTaxonomy.SECTORS.forEach { sector ->
                        FilterPaperTab(
                            label = sector.label,
                            selected = selectedSector == sector.code,
                            onClick = {
                                onSelectSector(if (selectedSector == sector.code) null else sector.code)
                            },
                            modifier = Modifier.testTag("cal_sector_${sector.code}")
                        )
                    }
                }
            }

            // Exam Family Chips
            if (familyOptions.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "EXAM / RECRUITMENT",
                        fontFamily = MonoFont,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                        color = colors.inkSoft
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterPaperTab(
                            label = "All Exams",
                            selected = selectedFamilyId == null,
                            onClick = { onSelectFamily(null) },
                            modifier = Modifier.testTag("cal_family_all")
                        )
                        familyOptions.forEach { (id, name) ->
                            FilterPaperTab(
                                label = name,
                                selected = selectedFamilyId == id,
                                onClick = {
                                    onSelectFamily(if (selectedFamilyId == id) null else id)
                                },
                                modifier = Modifier.testTag("cal_family_$id")
                            )
                        }
                    }
                }
            }

            // Searchable State / UT Filter
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "STATE / UNION TERRITORY",
                        fontFamily = MonoFont,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                        color = colors.inkSoft
                    )
                    if (selectedStateCode != null) {
                        Text(
                            text = "${SectorTaxonomy.stateName(selectedStateCode)} (Clear)",
                            fontFamily = MonoFont,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp,
                            color = colors.omrDeep,
                            modifier = Modifier
                                .clickable { onSelectState(null) }
                                .padding(horizontal = 4.dp, vertical = 2.dp)
                        )
                    }
                }
                OutlinedTextField(
                    value = stateQuery,
                    onValueChange = { stateQuery = it },
                    placeholder = { Text("Search state (e.g., UP, Maharashtra, Delhi)…", fontSize = 13.sp) },
                    leadingIcon = {
                        Icon(Icons.Filled.Search, contentDescription = null, modifier = Modifier.size(18.dp), tint = colors.inkSoft)
                    },
                    trailingIcon = {
                        if (stateQuery.isNotEmpty()) {
                            IconButton(onClick = { stateQuery = "" }) {
                                Icon(Icons.Filled.Close, contentDescription = "Clear state search", modifier = Modifier.size(16.dp))
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = colors.omrDeep,
                        unfocusedBorderColor = colors.ruleStrong,
                        focusedTextColor = colors.ink,
                        unfocusedTextColor = colors.ink
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("cal_state_search_input")
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 172.dp)
                        .verticalScroll(rememberScrollState())
                        .clip(RoundedCornerShape(10.dp))
                        .border(1.dp, colors.rule, RoundedCornerShape(10.dp))
                        .background(colors.paper)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelectState(null) }
                            .background(if (selectedStateCode == null) colors.omr.copy(alpha = 0.12f) else colors.paper)
                            .padding(horizontal = 14.dp, vertical = 11.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "All India (Central + All States)",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = if (selectedStateCode == null) FontWeight.Bold else FontWeight.Normal,
                            color = colors.ink
                        )
                        if (selectedStateCode == null) {
                            Text("SELECTED", fontFamily = MonoFont, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = colors.omrDeep)
                        }
                    }
                    filteredStates.forEach { st ->
                        val picked = selectedStateCode == st.code
                        Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(colors.rule))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelectState(if (picked) null else st.code) }
                                .background(if (picked) colors.omr.copy(alpha = 0.12f) else colors.paper)
                                .padding(horizontal = 14.dp, vertical = 11.dp)
                                .testTag("cal_state_opt_${st.code}"),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${st.label} (${st.code})",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = if (picked) FontWeight.Bold else FontWeight.Normal,
                                color = colors.ink
                            )
                            if (picked) {
                                Text("SELECTED", fontFamily = MonoFont, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = colors.omrDeep)
                            }
                        }
                    }
                }
            }

            // Bottom Actions
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                InkSecondaryButton(
                    onClick = {
                        onResetAll()
                        onDismiss()
                    },
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("cal_filter_reset_btn")
                ) {
                    Text("Reset All", style = MaterialTheme.typography.labelLarge)
                }
                InkPrimaryButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .weight(1.4f)
                        .height(48.dp)
                        .testTag("cal_filter_apply_btn")
                ) {
                    Text("Apply Filters", style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}
