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
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.EventRepeat
import androidx.compose.material.icons.filled.LightMode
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.model.DeadlineRowUi
import com.example.data.model.ExamIntelligenceCatalog
import com.example.data.model.ExamSearchIndex
import com.example.data.model.FamilySummaryUi
import com.example.data.model.NoticeListItemUi
import com.example.data.model.SectorTaxonomy
import com.example.data.model.SourceEntity
import com.example.ui.theme.LocalExamHallColors
import com.example.ui.theme.MonoFont

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CommandSearchSheet(
    families: List<FamilySummaryUi>,
    notices: List<NoticeListItemUi>,
    deadlines: List<DeadlineRowUi>,
    sources: List<SourceEntity>,
    isNightMode: Boolean,
    onDismiss: () -> Unit,
    onOpenFamily: (String) -> Unit,
    onOpenNotice: (String) -> Unit,
    onOpenCycleForecast: (familyId: String, examName: String, orgAbbr: String, hasActiveNotice: Boolean) -> Unit,
    onRunLiveScan: () -> Unit,
    onOpenVerificationDesk: () -> Unit,
    onExportCalendarIcs: () -> Unit,
    onToggleNightMode: () -> Unit
) {
    val colors = LocalExamHallColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var query by remember { mutableStateOf("") }

    val q = query.trim().lowercase()
    val familyMap = remember(families) { families.associateBy { it.id } }
    val noticesByFamily = remember(notices) { notices.groupBy { it.familyId } }

    // Smart prefix autocomplete pills (e.g. "UP" -> UPSC, UPPSC, UPSSSC, UP Police; "UG" -> UGC NET, CSIR NET)
    val prefixSuggestions = remember(families, q) {
        if (q.isEmpty()) emptyList()
        else ExamSearchIndex.suggestQuickPills(q, families, limit = 8)
    }

    // Smart keyword + alias ranked exam families with live notice counts
    val matchedFamilies = remember(families, notices, deadlines, q) {
        ExamSearchIndex.rankFamilies(
            query = q,
            families = families,
            notices = notices,
            deadlines = deadlines,
            limit = 24
        )
    }

    val matchedNotices = remember(notices, q) {
        if (q.isEmpty()) notices.take(4)
        else notices.filter { n ->
            val secLabel = SectorTaxonomy.sectorLabel(n.sector).lowercase()
            val stName = SectorTaxonomy.stateName(n.stateCode)?.lowercase().orEmpty()
            val aliases = ExamSearchIndex.aliasesFor(n.familyId)
            n.title.lowercase().contains(q) ||
                n.familyName.lowercase().contains(q) ||
                n.orgAbbr.lowercase().contains(q) ||
                n.kindLabel.lowercase().contains(q) ||
                n.sector.lowercase().contains(q) ||
                secLabel.contains(q) ||
                (n.stateCode?.lowercase()?.contains(q) == true) ||
                stName.contains(q) ||
                (n.qualification?.lowercase()?.contains(q) == true) ||
                (n.vacancies?.lowercase()?.contains(q) == true) ||
                (n.advtNo?.lowercase()?.contains(q) == true) ||
                aliases.any { it.lowercase().contains(q) }
        }.take(12)
    }

    val matchedSources = remember(sources, q) {
        if (q.isEmpty()) emptyList()
        else sources.filter {
            it.name.lowercase().contains(q) ||
                it.homepage.lowercase().contains(q) ||
                it.id.lowercase().contains(q)
        }.take(5)
    }

    fun handleExamSelection(fam: FamilySummaryUi, hasActiveNotice: Boolean) {
        onDismiss()
        if (hasActiveNotice) {
            onOpenFamily(fam.id)
        } else {
            onOpenCycleForecast(fam.id, fam.name, fam.orgAbbr, false)
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.paperElevated,
        contentColor = colors.ink,
        shape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp),
        dragHandle = null
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.88f)
                .navigationBarsPadding()
                .padding(horizontal = 18.dp, vertical = 14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "SMART EXAM & JOB SEARCH",
                    fontFamily = MonoFont,
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.5.sp,
                    letterSpacing = 0.8.sp,
                    color = colors.inkSoft
                )
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("command_search_close")
                ) {
                    Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.cd_back), tint = colors.ink)
                }
            }

            Spacer(Modifier.height(6.dp))

            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = {
                    Text(
                        "Type UP, UG, SSC, RBI, GATE, or any exam…",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.inkSoft
                    )
                },
                leadingIcon = {
                    Icon(Icons.Filled.Search, contentDescription = null, tint = colors.omr)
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
                    unfocusedBorderColor = colors.rule,
                    focusedContainerColor = colors.paper,
                    unfocusedContainerColor = colors.paper,
                    focusedTextColor = colors.ink,
                    unfocusedTextColor = colors.ink,
                    cursorColor = colors.omr
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("command_search_input")
            )

            Spacer(Modifier.height(10.dp))

            // Instant Shortcut Chips (Zero-typing major exams when empty; Live prefix suggestions when typing)
            if (q.isEmpty()) {
                Text(
                    text = "MAJOR INDIA EXAMS · TAP INSTANTLY",
                    fontFamily = MonoFont,
                    fontWeight = FontWeight.Bold,
                    fontSize = 10.sp,
                    letterSpacing = 0.6.sp,
                    color = colors.inkMuted
                )
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    ExamSearchIndex.FEATURED_SHORTCUTS.forEach { shortcut ->
                        val fam = familyMap[shortcut.familyId]
                        val hasLive = (noticesByFamily[shortcut.familyId]?.size ?: 0) > 0
                        ShortcutExamChip(
                            label = shortcut.chipLabel,
                            hasLiveNotice = hasLive,
                            testTag = "search_shortcut_${shortcut.familyId}",
                            onClick = {
                                if (fam != null) {
                                    handleExamSelection(fam, hasLive)
                                } else {
                                    query = shortcut.chipLabel
                                }
                            }
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
            } else if (prefixSuggestions.isNotEmpty()) {
                Text(
                    text = "INSTANT MATCHES FOR \"${query.trim().uppercase()}\"",
                    fontFamily = MonoFont,
                    fontWeight = FontWeight.Bold,
                    fontSize = 10.sp,
                    letterSpacing = 0.6.sp,
                    color = colors.iris
                )
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    prefixSuggestions.forEach { (pillLabel, fam) ->
                        val hasLive = (noticesByFamily[fam.id]?.size ?: 0) > 0
                        ShortcutExamChip(
                            label = pillLabel,
                            hasLiveNotice = hasLive,
                            highlighted = true,
                            testTag = "search_suggest_${fam.id}",
                            onClick = { handleExamSelection(fam, hasLive) }
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
            }

            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (matchedFamilies.isNotEmpty()) {
                    item(key = "fam_hdr") {
                        SearchSectionLabel(
                            if (q.isEmpty()) "ALL EXAM & JOB HUBS (${families.size} TRACKED)"
                            else "MATCHING EXAMS (${matchedFamilies.size})"
                        )
                    }
                    items(matchedFamilies, key = { "fam_${it.family.id}" }) { match ->
                        val fam = match.family
                        val hasLive = match.activeNoticeCount > 0
                        val archetype = ExamIntelligenceCatalog.archetypeFor(fam.id, fam.name)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 58.dp)
                                .border(
                                    width = if (!hasLive && q.isNotEmpty()) 1.1.dp else 0.75.dp,
                                    color = if (!hasLive && q.isNotEmpty()) colors.iris.copy(alpha = 0.55f) else colors.rule,
                                    shape = RoundedCornerShape(10.dp)
                                )
                                .background(colors.paper, RoundedCornerShape(10.dp))
                                .clickable { handleExamSelection(fam, hasLive) }
                                .testTag("cmd_family_${fam.id}")
                                .padding(start = 12.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RoleEmblemBadge(
                                archetype = archetype,
                                size = 34.dp,
                                familyId = fam.id,
                                title = fam.name
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = fam.name,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = colors.ink,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                }
                                Spacer(Modifier.height(2.dp))
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = buildString {
                                            append(fam.orgAbbr)
                                            append(" · ")
                                            append(SectorTaxonomy.sectorLabel(fam.sector).uppercase())
                                            if (!fam.stateCode.isNullOrBlank()) append(" · ${fam.stateCode}")
                                        },
                                        fontFamily = MonoFont,
                                        fontSize = 10.sp,
                                        color = colors.inkSoft,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Spacer(Modifier.height(4.dp))
                                // Live vs AI Cycle Forecast status badge
                                if (hasLive) {
                                    val liveLabel = match.nearestDaysLeft?.let { d ->
                                        if (d == 0) "LIVE · TODAY" else "LIVE · ${d}d LEFT"
                                    } ?: "LIVE · ${match.activeNoticeCount} NOTICE${if (match.activeNoticeCount == 1) "" else "S"}"
                                    Text(
                                        text = liveLabel,
                                        fontFamily = MonoFont,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 9.5.sp,
                                        color = colors.verified,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(4.dp))
                                            .background(colors.verified.copy(alpha = 0.12f))
                                            .padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                } else {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(4.dp))
                                            .background(colors.iris.copy(alpha = if (colors.isNight) 0.18f else 0.10f))
                                            .padding(horizontal = 6.dp, vertical = 2.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.AutoAwesome,
                                            contentDescription = null,
                                            tint = colors.iris,
                                            modifier = Modifier.size(11.dp)
                                        )
                                        Text(
                                            text = "NO LIVE NOTICE · TAP FOR AI CYCLE & PRE-ALERT",
                                            fontFamily = MonoFont,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 9.sp,
                                            color = colors.iris,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }

                            // Direct 1-tap AI Cycle Forecast button on EVERY exam row (works even when active notice exists)
                            IconButton(
                                onClick = {
                                    onDismiss()
                                    onOpenCycleForecast(fam.id, fam.name, fam.orgAbbr, hasLive)
                                },
                                modifier = Modifier.testTag("cmd_forecast_${fam.id}")
                            ) {
                                Icon(
                                    imageVector = if (hasLive) Icons.Filled.EventRepeat else Icons.Filled.AutoAwesome,
                                    contentDescription = "AI Cycle Forecast for ${fam.name}",
                                    tint = colors.iris,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                        }
                    }
                }

                if (matchedNotices.isNotEmpty()) {
                    item(key = "not_hdr") {
                        SearchSectionLabel("LIVE NOTICES (${matchedNotices.size})")
                    }
                    items(matchedNotices, key = { "not_${it.noticeId}" }) { n ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 52.dp)
                                .border(1.dp, colors.rule, RoundedCornerShape(8.dp))
                                .background(colors.paper, RoundedCornerShape(8.dp))
                                .clickable {
                                    onDismiss()
                                    onOpenNotice(n.slug)
                                }
                                .testTag("cmd_notice_${n.noticeId}")
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = n.title,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = colors.ink,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${n.orgAbbr} · ${n.kindLabel} · ${n.sourceDomain}",
                                    fontFamily = MonoFont,
                                    fontSize = 11.sp,
                                    color = colors.inkSoft
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                contentDescription = null,
                                tint = colors.inkSoft,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }

                // Universal AI Cycle Forecast card for ANY typed exam (even if not in our 127 catalog families!)
                if (q.length >= 2) {
                    item(key = "custom_ai_forecast") {
                        val trimmed = query.trim()
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 58.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(colors.iris.copy(alpha = if (colors.isNight) 0.16f else 0.09f))
                                .border(1.3.dp, colors.iris, RoundedCornerShape(10.dp))
                                .clickable {
                                    onDismiss()
                                    val customSlug = "custom:${trimmed.lowercase().replace(Regex("[^a-z0-9]+"), "-")}"
                                    onOpenCycleForecast(customSlug, trimmed, "India Exam", false)
                                }
                                .testTag("cmd_custom_ai_forecast")
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Filled.AutoAwesome,
                                contentDescription = null,
                                tint = colors.iris,
                                modifier = Modifier.size(22.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Ask AI when \"$trimmed\" usually releases",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.ink
                                )
                                Text(
                                    text = "Check last notification timeline & set a 1-month pre-release alert",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.inkSoft
                                )
                            }
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                contentDescription = null,
                                tint = colors.iris,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                if (q.isEmpty()) {
                    item(key = "actions_hdr") {
                        SearchSectionLabel("QUICK ACTIONS")
                    }
                    item(key = "act_ics") {
                        CommandActionRow(
                            icon = Icons.Filled.Event,
                            title = "Export deadlines to Calendar (.ics)",
                            subtitle = "Add upcoming job & exam dates to Google or device Calendar",
                            testTag = "cmd_action_ics",
                            onClick = {
                                onDismiss()
                                onExportCalendarIcs()
                            }
                        )
                    }
                    item(key = "act_theme") {
                        CommandActionRow(
                            icon = if (isNightMode) Icons.Filled.LightMode else Icons.Filled.DarkMode,
                            title = if (isNightMode) "Switch to Light Exam Paper" else "Switch to Dark Studio",
                            subtitle = "Toggle light answer-sheet vs. obsidian dark theme",
                            testTag = "cmd_action_theme",
                            onClick = {
                                onDismiss()
                                onToggleNightMode()
                            }
                        )
                    }
                }

                if (matchedSources.isNotEmpty()) {
                    item(key = "src_hdr") {
                        SearchSectionLabel("OFFICIAL PORTALS (${matchedSources.size})")
                    }
                    items(matchedSources, key = { "src_${it.id}" }) { s ->
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, colors.rule, RoundedCornerShape(8.dp))
                                .background(colors.paper, RoundedCornerShape(8.dp))
                                .padding(horizontal = 12.dp, vertical = 10.dp)
                        ) {
                            Column {
                                Text(
                                    text = s.name,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = colors.ink
                                )
                                Text(
                                    text = "${if (s.tier == 1) "TIER 1 OFFICIAL" else "TIER 2 DISCOVERY"} · ${s.homepage}",
                                    fontFamily = MonoFont,
                                    fontSize = 11.sp,
                                    color = colors.inkSoft,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ShortcutExamChip(
    label: String,
    hasLiveNotice: Boolean,
    testTag: String,
    highlighted: Boolean = false,
    onClick: () -> Unit
) {
    val colors = LocalExamHallColors.current
    val borderCol = when {
        highlighted -> colors.iris
        hasLiveNotice -> colors.verified
        else -> if (colors.isNight) colors.ruleStrong else colors.ink
    }
    val bgCol = when {
        highlighted -> colors.iris.copy(alpha = if (colors.isNight) 0.18f else 0.10f)
        hasLiveNotice -> colors.verified.copy(alpha = if (colors.isNight) 0.15f else 0.08f)
        else -> colors.paper
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        modifier = Modifier
            .defaultMinSize(minHeight = 36.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(bgCol)
            .border(1.2.dp, borderCol, RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .testTag(testTag)
            .padding(horizontal = 10.dp, vertical = 6.dp)
    ) {
        if (hasLiveNotice) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(colors.verified)
            )
        }
        Text(
            text = label,
            fontFamily = MonoFont,
            fontWeight = FontWeight.Bold,
            fontSize = 11.5.sp,
            color = colors.ink,
            maxLines = 1
        )
    }
}

@Composable
private fun SearchSectionLabel(title: String) {
    val colors = LocalExamHallColors.current
    Text(
        text = title,
        fontFamily = MonoFont,
        fontWeight = FontWeight.Bold,
        fontSize = 11.sp,
        letterSpacing = 0.7.sp,
        color = colors.inkSoft,
        modifier = Modifier.padding(top = 8.dp, bottom = 2.dp)
    )
}

@Composable
private fun CommandActionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    testTag: String,
    onClick: () -> Unit
) {
    val colors = LocalExamHallColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 52.dp)
            .border(0.75.dp, colors.rule, RoundedCornerShape(10.dp))
            .background(colors.paper, RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .testTag(testTag)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = colors.omrDeep, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.labelLarge, color = colors.ink)
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = colors.inkSoft)
        }
        Icon(
            Icons.AutoMirrored.Filled.ArrowForward,
            contentDescription = null,
            tint = colors.ink,
            modifier = Modifier.size(16.dp)
        )
    }
}
