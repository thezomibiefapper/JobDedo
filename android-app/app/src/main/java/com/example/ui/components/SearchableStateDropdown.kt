package com.example.ui.components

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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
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
import com.example.data.model.SectorTaxonomy
import com.example.ui.theme.LocalExamHallColors
import com.example.ui.theme.MonoFont

/**
 * Tactile Exam Hall searchable dropdown for selecting any of India's 36 States & Union Territories
 * (or All India) without long horizontal scrolling.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchableStateDropdown(
    selectedStateCode: String?,
    onSelectStateCode: (String?) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "All India (Any State / UT)",
    testTagPrefix: String = "state_picker"
) {
    val colors = LocalExamHallColors.current
    val borderCol = if (colors.isNight) colors.ruleStrong else colors.ink
    var sheetOpen by remember { mutableStateOf(false) }

    val selectedLabel = remember(selectedStateCode) {
        if (selectedStateCode.isNullOrBlank()) {
            placeholder
        } else {
            val name = SectorTaxonomy.stateName(selectedStateCode) ?: selectedStateCode
            "$name (${selectedStateCode.uppercase()})"
        }
    }

    // Trigger field styled as a tactile Exam Hall dropdown box
    Row(
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 48.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (selectedStateCode != null) colors.paperElevated else colors.paper)
            .border(
                width = 1.4.dp,
                color = if (selectedStateCode != null) colors.omr else borderCol,
                shape = RoundedCornerShape(10.dp)
            )
            .clickable { sheetOpen = true }
            .testTag("${testTagPrefix}_trigger")
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.LocationOn,
                contentDescription = null,
                tint = if (selectedStateCode != null) colors.omr else colors.inkSoft,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = selectedLabel,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (selectedStateCode != null) FontWeight.Bold else FontWeight.Medium,
                color = if (selectedStateCode != null) colors.ink else colors.inkSoft,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            if (selectedStateCode != null) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .clickable { onSelectStateCode(null) }
                        .testTag("${testTagPrefix}_clear"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = "Clear state selection",
                        tint = colors.inkSoft,
                        modifier = Modifier.size(16.dp)
                    )
                }
                Spacer(Modifier.width(2.dp))
            }
            Icon(
                imageVector = Icons.Filled.KeyboardArrowDown,
                contentDescription = "Open state search dropdown",
                tint = colors.ink,
                modifier = Modifier.size(20.dp)
            )
        }
    }

    if (sheetOpen) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        var query by remember { mutableStateOf("") }

        val filteredStates = remember(query) {
            val q = query.trim().lowercase()
            if (q.isEmpty()) {
                SectorTaxonomy.ALL_STATES_AND_UTS
            } else {
                SectorTaxonomy.ALL_STATES_AND_UTS.filter { st ->
                    st.label.lowercase().contains(q) || st.code.lowercase().contains(q)
                }
            }
        }

        ModalBottomSheet(
            onDismissRequest = { sheetOpen = false },
            sheetState = sheetState,
            containerColor = colors.paperElevated,
            contentColor = colors.ink,
            shape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Select State / UT",
                        style = MaterialTheme.typography.titleLarge,
                        color = colors.ink
                    )
                    IconButton(onClick = { sheetOpen = false }) {
                        Icon(Icons.Filled.Close, contentDescription = "Close state picker", tint = colors.inkSoft)
                    }
                }

                Spacer(Modifier.height(6.dp))

                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Type state or code (e.g. Haryana, UP, WB)…") },
                    leadingIcon = {
                        Icon(Icons.Filled.Search, contentDescription = null, tint = colors.inkSoft)
                    },
                    trailingIcon = {
                        if (query.isNotEmpty()) {
                            IconButton(onClick = { query = "" }) {
                                Icon(Icons.Filled.Close, contentDescription = "Clear search", tint = colors.inkSoft)
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = colors.omr,
                        unfocusedBorderColor = borderCol,
                        focusedContainerColor = colors.paper,
                        unfocusedContainerColor = colors.paper
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("${testTagPrefix}_search_input")
                )

                Spacer(Modifier.height(10.dp))

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 420.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    if (query.isBlank() || "all india".contains(query.trim().lowercase())) {
                        item(key = "state_all_india") {
                            StateOptionRow(
                                code = "IN",
                                label = placeholder,
                                selected = selectedStateCode == null,
                                onClick = {
                                    onSelectStateCode(null)
                                    sheetOpen = false
                                }
                            )
                            HorizontalDivider(thickness = 1.dp, color = colors.rule)
                        }
                    }

                    if (filteredStates.isEmpty()) {
                        item(key = "state_empty") {
                            Text(
                                text = "No matching State or Union Territory for \"$query\".",
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.inkSoft,
                                modifier = Modifier.padding(vertical = 20.dp)
                            )
                        }
                    } else {
                        items(filteredStates, key = { it.code }) { st ->
                            StateOptionRow(
                                code = st.code,
                                label = st.label,
                                selected = selectedStateCode.equals(st.code, ignoreCase = true),
                                onClick = {
                                    onSelectStateCode(st.code)
                                    sheetOpen = false
                                }
                            )
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))
            }
        }
    }
}

@Composable
private fun StateOptionRow(
    code: String,
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val colors = LocalExamHallColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 48.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(if (selected) colors.omr.copy(alpha = 0.12f) else androidx.compose.ui.graphics.Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.weight(1f)
        ) {
            Box(
                modifier = Modifier
                    .width(34.dp)
                    .clip(RoundedCornerShape(5.dp))
                    .background(if (selected) colors.omr else colors.surfaceSubtle)
                    .border(
                        1.dp,
                        if (selected) colors.omr else colors.rule,
                        RoundedCornerShape(5.dp)
                    )
                    .padding(vertical = 3.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = code,
                    fontFamily = MonoFont,
                    fontWeight = FontWeight.Bold,
                    fontSize = 10.5.sp,
                    color = if (selected) androidx.compose.ui.graphics.Color.White else colors.inkSoft
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = colors.ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        if (selected) {
            Icon(
                imageVector = Icons.Filled.Check,
                contentDescription = "Selected",
                tint = colors.omr,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}
