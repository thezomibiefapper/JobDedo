package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MergeType
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.RssFeed
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.model.FamilySummaryUi
import com.example.data.model.NoticeDateEntity
import com.example.data.model.NoticeListItemUi
import com.example.data.model.ReviewNoticeItemUi
import com.example.data.model.SourceEntity
import com.example.data.model.StageLabels
import com.example.notify.IstTime
import com.example.ui.components.FilterPaperTab
import com.example.ui.components.InkPrimaryButton
import com.example.ui.components.InkSecondaryButton
import com.example.ui.components.PaperCard
import com.example.ui.components.PerforatedDivider
import com.example.ui.components.RubberStamp
import com.example.ui.components.StampVariant
import com.example.ui.theme.LocalExamHallColors
import com.example.ui.theme.MonoFont

@Composable
fun SourcesDeskScreen(
    initialTab: Int,
    isOperatorMode: Boolean,
    sources: List<SourceEntity>,
    reviewQueue: List<ReviewNoticeItemUi>,
    recentNotices: List<NoticeListItemUi>,
    families: List<FamilySummaryUi>,
    isScanning: Boolean,
    scanProgressMessage: String?,
    lastScanLabel: String,
    remoteCatalogUrl: String = "",
    onSaveRemoteCatalogUrl: (String) -> Unit = {},
    onRunLiveScan: () -> Unit,
    onOpenNotice: (String) -> Unit,
    onApproveNotice: (noticeId: String, familyId: String, officialUrl: String) -> Unit,
    onEditNoticeDate: (dateId: String, newIsoDate: String, newStage: String, newConfidence: String) -> Unit,
    onCancelNotice: (noticeId: String) -> Unit,
    onRejectNotice: (noticeId: String) -> Unit,
    onMergeDuplicate: (duplicateId: String, targetId: String) -> Unit,
    onAddManualNotice: (familyId: String, title: String, kind: String, url: String, summary: String, stage: String, dateIso: String) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalExamHallColors.current
    val context = LocalContext.current
    val showOperatorTab = isOperatorMode || initialTab == 1
    var activeTab by remember(initialTab, showOperatorTab) {
        mutableIntStateOf(if (showOperatorTab) initialTab.coerceIn(0, 1) else 0)
    }
    var newsCategory by remember { mutableStateOf("all") }
    var healthExpanded by remember { mutableStateOf(false) }

    // Manual notice form state
    var showManualForm by remember { mutableStateOf(false) }
    var manualFamilyId by remember { mutableStateOf("gate") }
    var manualTitle by remember { mutableStateOf("") }
    var manualKind by remember { mutableStateOf("exam") }
    var manualUrl by remember { mutableStateOf("https://gate2027.iitd.ac.in/") }
    var manualSummary by remember { mutableStateOf("") }
    var manualStage by remember { mutableStateOf("application_end") }
    var manualDateIso by remember { mutableStateOf(IstTime.today().plusDays(21).toString()) }

    // Edit date modal state
    var editingDate by remember { mutableStateOf<NoticeDateEntity?>(null) }

    // Merge dialog state
    var mergingNoticeId by remember { mutableStateOf<String?>(null) }

    val enabledCount = sources.count { it.enabled }
    val officialCount = sources.count { it.tier == 1 }
    val discoveryCount = sources.count { it.tier == 2 }
    val degradedCount = sources.count { it.failureCount > 0 }
    val conflictQueue = remember(reviewQueue) { reviewQueue.filter { it.notice.dateConflict } }
    val filteredNews = remember(recentNotices, newsCategory) {
        recentNotices.filter { n ->
            when (newsCategory) {
                "official" -> n.status == "official"
                "jobs" -> n.kind == "job" || n.kind == "exam"
                "admit_card" -> n.kind == "admit_card"
                "result" -> n.kind == "result"
                "answer_key" -> n.kind == "answer_key"
                else -> true
            }
        }.take(80)
    }

    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 92.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier.fillMaxSize()
    ) {
        // Header + Segmented Switch
        item(key = "desk_hdr") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 760.dp)
            ) {
                Text(
                    text = if (showOperatorTab) "NEWS FEED & OPERATOR VERIFICATION" else "NEWS FEED · TRIPLE-CHECKED",
                    fontFamily = MonoFont,
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.sp,
                    color = colors.omr
                )
                Text(
                    text = if (activeTab == 0) "Exam News Feed" else "Verification Desk",
                    style = MaterialTheme.typography.displayMedium,
                    color = colors.ink
                )
                if (showOperatorTab) {
                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterPaperTab(
                            label = "News Feed (${sources.size}) · NEW",
                            selected = activeTab == 0,
                            onClick = { activeTab = 0 },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("tab_sources_directory")
                        )
                        FilterPaperTab(
                            label = "Verification Desk (${reviewQueue.size})",
                            selected = activeTab == 1,
                            onClick = { activeTab = 1 },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("tab_verification_desk")
                        )
                    }
                }
            }
        }

        if (activeTab == 0) {
            // --- TAB 0: LIVE NEWS FEED + COLLAPSIBLE SOURCES & HEALTH ---
            item(key = "news_filters") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 760.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(
                            "all" to "All (${recentNotices.size})",
                            "official" to "Official",
                            "jobs" to "Jobs & Exams",
                            "admit_card" to "Admit Card",
                            "result" to "Result",
                            "answer_key" to "Answer Key"
                        ).forEach { (key, label) ->
                            FilterPaperTab(
                                label = label,
                                selected = newsCategory == key,
                                onClick = { newsCategory = key },
                                modifier = Modifier.testTag("news_filter_$key")
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${filteredNews.size} live notices · $lastScanLabel",
                            fontFamily = MonoFont,
                            fontSize = 11.sp,
                            color = colors.inkSoft
                        )
                        TextButton(
                            onClick = onRunLiveScan,
                            enabled = !isScanning,
                            modifier = Modifier.testTag("news_refresh_btn")
                        ) {
                            Icon(Icons.Filled.RssFeed, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(if (isScanning) "Syncing…" else "Refresh", fontFamily = MonoFont, fontSize = 11.sp)
                        }
                    }
                }
            }

            if (filteredNews.isEmpty()) {
                item(key = "news_empty") {
                    PaperCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 760.dp),
                        contentPadding = PaddingValues(16.dp)
                    ) {
                        Text(
                            text = "No notices in this category yet. Tap Refresh to pull the latest 5-minute edge feed.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.inkSoft
                        )
                    }
                }
            } else {
                items(filteredNews, key = { "news_${it.noticeId}" }) { item ->
                    PaperCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 760.dp)
                            .testTag("news_item_${item.noticeId}"),
                        shadowOffset = 2.dp,
                        contentPadding = PaddingValues(14.dp),
                        onClick = { onOpenNotice(item.slug) }
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${item.familyName} · ${item.kindLabel}".uppercase(),
                                fontFamily = MonoFont,
                                fontWeight = FontWeight.Bold,
                                fontSize = 10.sp,
                                color = colors.omr,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(Modifier.width(8.dp))
                            RubberStamp(
                                text = if (item.status == "official") "OFFICIAL" else "REPORTED",
                                variant = if (item.status == "official") StampVariant.VERIFIED else StampVariant.REPORTED
                            )
                        }
                        Spacer(Modifier.height(5.dp))
                        Text(
                            text = item.title,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = colors.ink,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = buildString {
                                append(item.sourceDomain)
                                if (!item.publishedAt.isNullOrBlank()) {
                                    append(" · ")
                                    append(item.publishedAt.take(10))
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
            }

            item(key = "health_toggle") {
                PaperCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 760.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                    onClick = { healthExpanded = !healthExpanded }
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Sources & Live Sync Health",
                                style = MaterialTheme.typography.titleMedium,
                                color = colors.ink
                            )
                            Text(
                                text = "$enabledCount enabled · $officialCount official portals · $discoveryCount discovery feeds",
                                fontFamily = MonoFont,
                                fontSize = 10.5.sp,
                                color = colors.inkSoft
                            )
                        }
                        Icon(
                            imageVector = if (healthExpanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                            contentDescription = "Toggle source health",
                            tint = colors.ink
                        )
                    }
                }
            }

            if (healthExpanded) {
            item(key = "health_summary") {
                PaperCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 760.dp),
                    contentPadding = PaddingValues(16.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("LIVE RSS INGESTOR", fontFamily = MonoFont, fontWeight = FontWeight.Bold, fontSize = 11.sp, color = colors.inkSoft)
                            Text(lastScanLabel, style = MaterialTheme.typography.titleMedium, color = colors.ink)
                        }
                        RubberStamp(
                            text = if (degradedCount > 0) "$degradedCount DEGRADED" else "HEALTHY",
                            variant = if (degradedCount > 0) StampVariant.REPORTED else StampVariant.VERIFIED
                        )
                    }

                    Spacer(Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        StatPaperTile("Enabled", "$enabledCount", Modifier.weight(1f))
                        StatPaperTile("Tier 1 Official", "$officialCount", Modifier.weight(1f))
                        StatPaperTile("Tier 2 Feeds", "$discoveryCount", Modifier.weight(1f))
                    }

                    if (!scanProgressMessage.isNullOrBlank()) {
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = scanProgressMessage,
                            fontFamily = MonoFont,
                            fontSize = 11.5.sp,
                            color = colors.verified
                        )
                    }

                    Spacer(Modifier.height(12.dp))
                    InkPrimaryButton(
                        onClick = onRunLiveScan,
                        enabled = !isScanning,
                        modifier = Modifier.testTag("sources_scan_now_button")
                    ) {
                        Icon(Icons.Filled.RssFeed, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (isScanning) "Scanning official & discovery feeds…" else stringResource(R.string.action_scan_now),
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
            }

            // Tier-0 Android Feed Sync (schemaVersion: 1 android-feed.json)
            item(key = "remote_catalog_sync") {
                val effectiveCatalogUrl = remember(remoteCatalogUrl) {
                    remoteCatalogUrl.trim().takeUnless {
                        it.isBlank() ||
                            it.contains("REPLACE_ME", ignoreCase = true) ||
                            it.contains("YOUR_WORKER", ignoreCase = true)
                    }.orEmpty()
                }
                var catalogDraft by remember(effectiveCatalogUrl) { mutableStateOf(effectiveCatalogUrl) }
                PaperCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 760.dp)
                        .testTag("remote_catalog_sync_card"),
                    contentPadding = PaddingValues(16.dp)
                ) {
                    Text(
                        text = "ANDROID INDEPENDENT FEED",
                        fontFamily = MonoFont,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                        color = colors.iris
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Primary sync runs directly on-device against 7 live RSS feeds & 26 official portals every 5 min while open and 15 min in background (Android OS floor). Optional: connect your dedicated 5-min android-app/feed-worker endpoint.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.inkSoft
                    )
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = catalogDraft,
                        onValueChange = { catalogDraft = it },
                        label = { Text("android-feed.json endpoint (HTTPS)") },
                        placeholder = { Text("https://your-host/android-feed.json") },
                        singleLine = true,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("remote_catalog_url_input")
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        InkSecondaryButton(
                            onClick = { onSaveRemoteCatalogUrl(catalogDraft.trim()) },
                            enabled = catalogDraft.trim() != effectiveCatalogUrl,
                            modifier = Modifier.testTag("save_remote_catalog_btn")
                        ) {
                            Text("Save Endpoint", style = MaterialTheme.typography.labelLarge)
                        }
                        if (effectiveCatalogUrl.isNotBlank()) {
                            InkSecondaryButton(
                                onClick = {
                                    catalogDraft = ""
                                    onSaveRemoteCatalogUrl("")
                                },
                                modifier = Modifier.testTag("disconnect_remote_catalog_btn")
                            ) {
                                Text("Disconnect", style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }
                }
            }

            items(sources, key = { it.id }) { src ->
                PaperCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 760.dp)
                        .testTag("source_row_${src.id}"),
                    shadowOffset = 2.dp,
                    contentPadding = PaddingValues(14.dp),
                    onClick = { openExternalUrl(context, src.homepage) }
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (src.tier == 1) "TIER 1 · OFFICIAL" else "TIER 2 · DISCOVERY",
                            fontFamily = MonoFont,
                            fontWeight = FontWeight.Bold,
                            fontSize = 10.5.sp,
                            color = if (src.tier == 1) colors.verified else colors.amber
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = when {
                                    src.failureCount > 0 -> "ERR (${src.failureCount})"
                                    src.lastHttpStatus != null -> "HTTP ${src.lastHttpStatus}"
                                    src.enabled -> "RSS LIVE"
                                    else -> "REFERENCE"
                                },
                                fontFamily = MonoFont,
                                fontSize = 10.5.sp,
                                color = if (src.failureCount > 0) colors.stampRed else colors.inkSoft
                            )
                            Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = "Open source homepage", tint = colors.ink, modifier = Modifier.size(14.dp))
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(src.name, style = MaterialTheme.typography.titleMedium, color = colors.ink)
                    Text(
                        text = "${src.homepage} · ${src.parser} · every ${src.cadence}",
                        fontFamily = MonoFont,
                        fontSize = 11.sp,
                        color = colors.inkSoft,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (!src.lastError.isNullOrBlank()) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Last error: ${src.lastError}",
                            fontFamily = MonoFont,
                            fontSize = 10.5.sp,
                            color = colors.stampRed,
                            maxLines = 2
                        )
                    }
                }
            }
            }
        } else {
            // --- TAB 1: VERIFICATION DESK ---
            item(key = "desk_toolbar") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 760.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    InkSecondaryButton(
                        onClick = { showManualForm = !showManualForm },
                        highlighted = showManualForm,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("desk_toggle_manual_form")
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(5.dp))
                        Text(if (showManualForm) "Close form" else "Add official notice", style = MaterialTheme.typography.labelLarge)
                    }
                    InkSecondaryButton(
                        onClick = onRunLiveScan,
                        enabled = !isScanning,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("desk_scan_button")
                    ) {
                        Icon(Icons.Filled.RssFeed, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(5.dp))
                        Text(if (isScanning) "Scanning…" else "Scan feeds", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }

            // Manual Official Notice Entry Form
            if (showManualForm) {
                item(key = "manual_form") {
                    var familyDropdown by remember { mutableStateOf(false) }
                    PaperCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 760.dp),
                        contentPadding = PaddingValues(16.dp)
                    ) {
                        Text("Publish Official Notice Manually", style = MaterialTheme.typography.titleLarge, color = colors.ink)
                        Spacer(Modifier.height(10.dp))

                        Box {
                            val selectedName = families.firstOrNull { it.id == manualFamilyId }?.name ?: manualFamilyId
                            InkSecondaryButton(
                                onClick = { familyDropdown = true },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Exam Family: $selectedName", style = MaterialTheme.typography.labelLarge)
                            }
                            DropdownMenu(expanded = familyDropdown, onDismissRequest = { familyDropdown = false }) {
                                families.forEach { fam ->
                                    DropdownMenuItem(
                                        text = { Text("${fam.orgAbbr} · ${fam.name}") },
                                        onClick = {
                                            manualFamilyId = fam.id
                                            familyDropdown = false
                                        }
                                    )
                                }
                            }
                        }

                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(
                            value = manualTitle,
                            onValueChange = { manualTitle = it },
                            label = { Text("Official Notice Title") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("manual_title_input")
                        )
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(
                            value = manualUrl,
                            onValueChange = { manualUrl = it },
                            label = { Text("Official Portal URL") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("manual_url_input")
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = manualStage,
                                onValueChange = { manualStage = it },
                                label = { Text("Stage (e.g. exam)") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = manualDateIso,
                                onValueChange = { manualDateIso = it },
                                label = { Text("Date YYYY-MM-DD") },
                                singleLine = true,
                                modifier = Modifier.weight(1f).testTag("manual_date_input")
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(
                            value = manualSummary,
                            onValueChange = { manualSummary = it },
                            label = { Text("Summary / Key notes") },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(Modifier.height(12.dp))
                        InkPrimaryButton(
                            onClick = {
                                onAddManualNotice(
                                    manualFamilyId,
                                    manualTitle,
                                    manualKind,
                                    manualUrl,
                                    manualSummary,
                                    manualStage.trim().ifBlank { "application_end" },
                                    manualDateIso.trim()
                                )
                                manualTitle = ""
                                manualSummary = ""
                                showManualForm = false
                            },
                            modifier = Modifier.testTag("manual_publish_button")
                        ) {
                            Text("Stamp & Publish Official Notice", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }

            // Conflicting Dates Banner
            if (conflictQueue.isNotEmpty()) {
                item(key = "conflicts_hdr") {
                    PaperCard(
                        modifier = Modifier.fillMaxWidth().widthIn(max = 760.dp),
                        containerColor = colors.highlighter.copy(alpha = 0.22f)
                    ) {
                        Text(
                            text = "CONFLICTING REPORTED DATES (${conflictQueue.size})",
                            fontFamily = MonoFont,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.5.sp,
                            color = colors.stampRed
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Multiple portals reported different dates for the same stage. Verify against the official conducting body site below.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.ink
                        )
                    }
                }
            }

            // Review Queue Cards
            if (reviewQueue.isEmpty()) {
                item(key = "queue_empty") {
                    PaperCard(modifier = Modifier.fillMaxWidth().widthIn(max = 760.dp)) {
                        Text("Verification queue is clear.", style = MaterialTheme.typography.titleMedium, color = colors.ink)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Every live notice is either verified or auto-published from a Tier-1 official portal. Run a feed scan or add a manual notice anytime.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.inkSoft
                        )
                    }
                }
            } else {
                items(reviewQueue, key = { "rev_${it.notice.id}" }) { item ->
                    val notice = item.notice
                    PaperCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 760.dp)
                            .testTag("desk_review_card_${notice.id}"),
                        contentPadding = PaddingValues(14.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${notice.familyId.uppercase()} · ${notice.sourceId}",
                                fontFamily = MonoFont,
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp,
                                color = colors.omrDeep
                            )
                            RubberStamp(
                                text = if (notice.dateConflict) "CONFLICT" else notice.status,
                                variant = if (notice.dateConflict) StampVariant.CANCELLED else StampVariant.REPORTED
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = notice.title,
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.ink,
                            modifier = Modifier.clickable { onOpenNotice(notice.slug) }
                        )
                        Spacer(Modifier.height(6.dp))

                        // Editable Dates inside review card
                        item.dates.forEach { d ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 3.dp)
                                    .background(colors.paper, RoundedCornerShape(4.dp))
                                    .border(1.dp, colors.rule, RoundedCornerShape(4.dp))
                                    .clickable { editingDate = d }
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${StageLabels.stageDisplay(d.stage)}: ${d.eventDate}",
                                        fontFamily = MonoFont,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 12.sp,
                                        color = colors.ink
                                    )
                                    Text(
                                        text = "${d.confidence.uppercase()} · tap to edit date",
                                        fontFamily = MonoFont,
                                        fontSize = 10.5.sp,
                                        color = colors.inkSoft
                                    )
                                }
                                Icon(Icons.Filled.Edit, contentDescription = "Edit date", tint = colors.omrDeep, modifier = Modifier.size(16.dp))
                            }
                        }

                        Spacer(Modifier.height(10.dp))

                        // Operator Actions: Approve, Cancel, Merge, Reject
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            InkSecondaryButton(
                                onClick = {
                                    onApproveNotice(
                                        notice.id,
                                        notice.familyId,
                                        notice.officialUrl ?: notice.canonicalUrl
                                    )
                                },
                                highlighted = true,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("desk_approve_${notice.id}")
                            ) {
                                Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Approve", style = MaterialTheme.typography.labelLarge)
                            }
                            InkSecondaryButton(
                                onClick = { onCancelNotice(notice.id) },
                                modifier = Modifier.testTag("desk_cancel_${notice.id}")
                            ) {
                                Icon(Icons.Filled.Cancel, contentDescription = "Mark cancelled", modifier = Modifier.size(15.dp))
                            }
                            InkSecondaryButton(
                                onClick = { mergingNoticeId = notice.id },
                                modifier = Modifier.testTag("desk_merge_${notice.id}")
                            ) {
                                Icon(Icons.AutoMirrored.Filled.MergeType, contentDescription = "Merge duplicate", modifier = Modifier.size(15.dp))
                            }
                            InkSecondaryButton(
                                onClick = { onRejectNotice(notice.id) },
                                modifier = Modifier.testTag("desk_reject_${notice.id}")
                            ) {
                                Icon(Icons.Filled.Delete, contentDescription = "Reject notice", tint = colors.stampRed, modifier = Modifier.size(15.dp))
                            }
                        }
                    }
                }
            }

            // Recently Auto-Verified List
            val verifiedNotices = recentNotices.filter { it.status == "verified" && !it.isSample }.take(6)
            if (verifiedNotices.isNotEmpty()) {
                item(key = "auto_verified_hdr") {
                    Column(modifier = Modifier.fillMaxWidth().widthIn(max = 760.dp)) {
                        PerforatedDivider()
                        Spacer(Modifier.height(8.dp))
                        Text("Recently Verified Official Notices", style = MaterialTheme.typography.titleLarge, color = colors.ink)
                    }
                }
                items(verifiedNotices, key = { "ver_${it.noticeId}" }) { n ->
                    PaperCard(
                        modifier = Modifier.fillMaxWidth().widthIn(max = 760.dp),
                        shadowOffset = 2.dp,
                        contentPadding = PaddingValues(12.dp),
                        onClick = { onOpenNotice(n.slug) }
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(n.title, style = MaterialTheme.typography.labelLarge, color = colors.ink, modifier = Modifier.weight(1f))
                            Spacer(Modifier.width(8.dp))
                            RubberStamp(text = "VERIFIED", variant = StampVariant.VERIFIED)
                        }
                    }
                }
            }
        }
    }

    // Inline Edit Date Dialog
    editingDate?.let { d ->
        var dateText by remember(d) { mutableStateOf(d.eventDate) }
        var stageText by remember(d) { mutableStateOf(d.stage) }
        var confText by remember(d) { mutableStateOf(d.confidence) }

        AlertDialog(
            onDismissRequest = { editingDate = null },
            title = { Text("Edit Milestone Date", style = MaterialTheme.typography.titleLarge) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = dateText,
                        onValueChange = { dateText = it },
                        label = { Text("ISO Date (YYYY-MM-DD)") },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = stageText,
                        onValueChange = { stageText = it },
                        label = { Text("Stage (exam / application_end / admit_card)") },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = confText,
                        onValueChange = { confText = it },
                        label = { Text("Confidence (official / reported / expected)") },
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onEditNoticeDate(d.id, dateText.trim(), stageText.trim(), confText.trim())
                        editingDate = null
                    }
                ) {
                    Text("Save & Log Revision")
                }
            },
            dismissButton = {
                TextButton(onClick = { editingDate = null }) { Text("Cancel") }
            }
        )
    }

    // Merge Duplicate Dialog
    mergingNoticeId?.let { dupId ->
        val candidates = recentNotices.filter { it.noticeId != dupId }.take(8)
        AlertDialog(
            onDismissRequest = { mergingNoticeId = null },
            title = { Text("Merge Duplicate Into Target", style = MaterialTheme.typography.titleLarge) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    candidates.forEach { target ->
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, colors.rule, RoundedCornerShape(4.dp))
                                .clickable {
                                    onMergeDuplicate(dupId, target.noticeId)
                                    mergingNoticeId = null
                                }
                                .padding(10.dp)
                        ) {
                            Text(
                                text = "${target.orgAbbr} · ${target.title}",
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 2
                            )
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { mergingNoticeId = null }) { Text("Close") }
            }
        )
    }
}

@Composable
private fun StatPaperTile(label: String, value: String, modifier: Modifier = Modifier) {
    val colors = LocalExamHallColors.current
    Column(
        modifier = modifier
            .background(colors.paper, RoundedCornerShape(4.dp))
            .border(1.dp, colors.rule, RoundedCornerShape(4.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp)
    ) {
        Text(value, fontFamily = MonoFont, fontWeight = FontWeight.Bold, fontSize = 18.sp, color = colors.ink)
        Text(label, fontFamily = MonoFont, fontSize = 10.sp, color = colors.inkSoft, maxLines = 1)
    }
}
