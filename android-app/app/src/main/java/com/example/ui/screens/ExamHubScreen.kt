package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.EventRepeat
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.ai.AiStrategistRequest
import com.example.data.ai.ExamCycleForecastRequest
import com.example.data.ingest.ExamNormalizer
import com.example.data.model.DeadlineRowUi
import com.example.data.model.ExamHubUi
import com.example.data.model.ExamIntelligenceCatalog
import com.example.data.model.ExamOverlapEngine
import com.example.data.model.ExamSkillDomain
import com.example.data.model.FamilySummaryUi
import com.example.data.model.StageLabels
import com.example.data.model.StudentProfile
import com.example.notify.AdmitCardRenderer
import com.example.notify.AdmitCardSharePayload
import com.example.notify.IcsExporter
import com.example.notify.IstTime
import com.example.ui.components.BarcodeGraphic
import com.example.ui.components.EligibilityGlyph
import com.example.ui.components.ExamSheetTarget
import com.example.ui.components.FilterPaperTab
import com.example.ui.components.InkPrimaryButton
import com.example.ui.components.InkSecondaryButton
import com.example.ui.components.InlineOverlapStrip
import com.example.ui.components.InteractiveOmrBubbleStrip
import com.example.ui.components.PaperCard
import com.example.ui.components.PerforatedDivider
import com.example.ui.components.ReminderSheetRequest
import com.example.ui.components.RoleEmblemBadge
import com.example.ui.components.RubberStamp
import com.example.ui.components.StampVariant
import com.example.ui.components.SyllabusGlyph
import com.example.ui.theme.LocalExamHallColors
import com.example.ui.theme.MonoFont

@Composable
fun ExamHubScreen(
    hub: ExamHubUi?,
    deadlines: List<DeadlineRowUi>,
    families: List<FamilySummaryUi>,
    studentProfile: StudentProfile,
    studiedDomains: Set<ExamSkillDomain> = emptySet(),
    onBack: () -> Unit,
    onOpenNotice: (String) -> Unit,
    onOpenRelatedFamily: (String) -> Unit,
    onOpenReminderSheet: (ReminderSheetRequest) -> Unit,
    onOpenEligibilitySheet: (ExamSheetTarget) -> Unit,
    onOpenSyllabusSheet: (ExamSheetTarget) -> Unit,
    onOpenAiStrategist: (AiStrategistRequest) -> Unit,
    onOpenCycleForecast: (ExamCycleForecastRequest) -> Unit,
    onToast: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalExamHallColors.current
    val context = LocalContext.current
    var selectedPaperCode by remember(hub?.family?.id) { mutableStateOf<String?>(null) }
    var showPreviousCycles by remember(hub?.family?.id) { mutableStateOf(false) }

    if (hub == null) {
        Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Exam hub not found.", style = MaterialTheme.typography.titleMedium, color = colors.ink)
                Spacer(Modifier.height(12.dp))
                InkSecondaryButton(onClick = onBack) { Text("Back to Board") }
            }
        }
        return
    }

    val intel = remember(hub.family.id, hub.family.name) {
        ExamIntelligenceCatalog.get(hub.family.id, hub.family.name)
    }
    val topOverlaps = remember(hub.family.id, deadlines, families, studentProfile, studiedDomains) {
        ExamOverlapEngine.buildOverlapRadar(
            targetFamilyId = hub.family.id,
            deadlines = deadlines,
            families = families,
            profile = studentProfile,
            studiedDomains = studiedDomains,
            limit = 3
        )
    }

    val filteredCurrent = remember(hub.currentNotices, selectedPaperCode) {
        if (selectedPaperCode == null) hub.currentNotices
        else hub.currentNotices.filter { nwd ->
            val p = nwd.notice.papers
            p.isNullOrBlank() || p.split(",").any { it.trim().equals(selectedPaperCode, ignoreCase = true) }
        }
    }

    val allHubDeadlines = remember(hub) {
        hub.currentNotices.flatMap { nwd ->
            nwd.dates.map { d ->
                DeadlineRowUi(
                    dateId = d.id,
                    noticeId = nwd.notice.id,
                    slug = nwd.notice.slug,
                    familyId = hub.family.id,
                    familyName = hub.family.name,
                    title = nwd.notice.title,
                    orgAbbr = hub.org.abbreviation,
                    stateCode = hub.org.stateCode,
                    kind = nwd.notice.kind,
                    stage = d.stage,
                    stageLabel = StageLabels.stageDisplay(d.stage),
                    eventDateIso = d.eventDate,
                    eventDateHuman = IstTime.formatHumanDate(d.eventDate),
                    daysLeft = IstTime.daysUntil(d.eventDate),
                    confidence = d.confidence,
                    isSample = nwd.notice.isSample,
                    sourceDomain = ExamNormalizer.extractHost(d.officialUrl ?: hub.org.homepage),
                    officialUrl = d.officialUrl ?: nwd.notice.officialUrl ?: hub.org.homepage,
                    note = d.note.orEmpty()
                )
            }
        }
    }

    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 92.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier.fillMaxSize()
    ) {
        // Back row
        item(key = "back_row") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 760.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack, modifier = Modifier.testTag("exam_hub_back")) {
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.cd_back),
                        tint = colors.ink
                    )
                }
                Text(
                    text = "EXAM HUB · ${hub.org.abbreviation}",
                    fontFamily = MonoFont,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                    color = colors.inkSoft
                )
            }
        }

        // Perforated Admit Card with Role Emblem + Eligibility & Syllabus Buttons
        item(key = "admit_card") {
            val hasVerified = hub.currentNotices.any { it.notice.status == "verified" && !it.notice.isSample }
            PaperCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 760.dp),
                contentPadding = PaddingValues(18.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        RoleEmblemBadge(
                            archetype = intel.archetype,
                            size = 50.dp,
                            familyId = hub.family.id,
                            title = hub.family.name
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${hub.family.id.uppercase()} · ${intel.archetype.label.uppercase()}",
                                fontFamily = MonoFont,
                                fontSize = 10.sp,
                                color = colors.inkMuted
                            )
                            Spacer(Modifier.height(3.dp))
                            Text(
                                text = hub.family.name,
                                style = MaterialTheme.typography.headlineMedium,
                                color = colors.ink
                            )
                            Spacer(Modifier.height(3.dp))
                            Text(
                                text = intel.payScaleHint,
                                fontFamily = MonoFont,
                                fontSize = 11.sp,
                                color = colors.highlighter
                            )
                        }
                    }
                    Spacer(Modifier.width(8.dp))
                    Column(horizontalAlignment = Alignment.End) {
                        BarcodeGraphic(seed = hub.family.id)
                        Spacer(Modifier.height(6.dp))
                        RubberStamp(
                            text = if (hasVerified) "OFFICIAL" else "TRACKED",
                            variant = if (hasVerified) StampVariant.OFFICIAL else StampVariant.REPORTED
                        )
                    }
                }

                Spacer(Modifier.height(10.dp))
                Text(
                    text = hub.family.description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.inkSoft
                )

                Spacer(Modifier.height(12.dp))

                // Prominent Eligibility + Syllabus Pills
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    InkSecondaryButton(
                        onClick = {
                            onOpenEligibilitySheet(ExamSheetTarget(hub.family.id, hub.family.name, hub.org.homepage))
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("hub_eligibility_button")
                    ) {
                        EligibilityGlyph(tint = colors.verified, size = 15.dp)
                        Spacer(Modifier.width(6.dp))
                        Text("Eligibility", style = MaterialTheme.typography.labelLarge)
                    }
                    InkSecondaryButton(
                        onClick = {
                            onOpenSyllabusSheet(ExamSheetTarget(hub.family.id, hub.family.name, hub.org.homepage))
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("hub_syllabus_button")
                    ) {
                        SyllabusGlyph(tint = colors.iris, size = 15.dp)
                        Spacer(Modifier.width(6.dp))
                        Text("Syllabus", style = MaterialTheme.typography.labelLarge)
                    }
                }

                Spacer(Modifier.height(8.dp))
                InkSecondaryButton(
                    onClick = {
                        val nextUpcoming = allHubDeadlines.firstOrNull { it.daysLeft > 0 }
                        onOpenAiStrategist(
                            AiStrategistRequest(
                                familyId = hub.family.id,
                                examTitle = hub.family.name,
                                noticeSummary = hub.family.description,
                                officialUrl = hub.org.homepage,
                                daysLeft = nextUpcoming?.daysLeft,
                                stageLabel = nextUpcoming?.stageLabel
                            )
                        )
                    },
                    highlighted = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("hub_ai_strategist_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.AutoAwesome,
                        contentDescription = null,
                        tint = colors.iris,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(7.dp))
                    Text("AI Exam Strategist · Decode Rules & Sprint", style = MaterialTheme.typography.labelLarge)
                }

                Spacer(Modifier.height(8.dp))
                InkSecondaryButton(
                    onClick = {
                        onOpenCycleForecast(
                            ExamCycleForecastRequest(
                                familyId = hub.family.id,
                                examName = hub.family.name,
                                orgAbbr = hub.org.abbreviation,
                                officialUrl = hub.org.homepage,
                                description = hub.family.description,
                                hasActiveNotice = hub.currentNotices.isNotEmpty()
                            )
                        )
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("hub_cycle_forecast_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.EventRepeat,
                        contentDescription = null,
                        tint = colors.omr,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(7.dp))
                    Text("AI Notification Cycle & 1-Month Pre-Alert", style = MaterialTheme.typography.labelLarge)
                }

                // GATE Paper Filter Tabs (XH / CS / EC / M.Tech etc.)
                if (hub.papers.isNotEmpty()) {
                    Spacer(Modifier.height(14.dp))
                    Text(
                        text = "FILTER BY PAPER / STREAM",
                        fontFamily = MonoFont,
                        fontWeight = FontWeight.Bold,
                        fontSize = 10.5.sp,
                        color = colors.inkMuted
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterPaperTab(
                            label = "All Papers",
                            selected = selectedPaperCode == null,
                            onClick = { selectedPaperCode = null },
                            modifier = Modifier.testTag("gate_paper_all")
                        )
                        hub.papers.forEach { paper ->
                            FilterPaperTab(
                                label = "${paper.code} · ${paper.name.take(18)}",
                                selected = selectedPaperCode == paper.code,
                                onClick = { selectedPaperCode = paper.code },
                                modifier = Modifier.testTag("gate_paper_${paper.code}")
                            )
                        }
                    }
                }

                Spacer(Modifier.height(14.dp))
                PerforatedDivider()
                Spacer(Modifier.height(14.dp))

                // Primary Watch / Remind CTA
                InkPrimaryButton(
                    onClick = {
                        val nextUpcoming = allHubDeadlines.firstOrNull { it.daysLeft > 0 }
                        onOpenReminderSheet(
                            ReminderSheetRequest(
                                familyId = hub.family.id,
                                noticeId = nextUpcoming?.noticeId,
                                title = nextUpcoming?.title ?: hub.family.name,
                                stageLabel = nextUpcoming?.stageLabel,
                                targetDateIso = nextUpcoming?.eventDateIso,
                                initialDaysBefore = 10
                            )
                        )
                    },
                    modifier = Modifier.testTag("exam_hub_watch_button")
                ) {
                    Icon(Icons.Filled.NotificationsActive, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (hub.isWatched) "Manage Watch & Reminders" else "Watch ${hub.family.name}",
                        style = MaterialTheme.typography.labelLarge
                    )
                }

                Spacer(Modifier.height(10.dp))

                // Secondary Admit Card Actions: Official site, .ics export, Share PNG
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    InkSecondaryButton(
                        onClick = { openExternalUrl(context, hub.org.homepage) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("exam_hub_official_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("Official", style = MaterialTheme.typography.labelLarge)
                    }
                    InkSecondaryButton(
                        onClick = {
                            val ok = IcsExporter.shareIcsFile(
                                context = context,
                                fileName = "${hub.family.slug}_dates.ics",
                                calendarName = "JobDedo · ${hub.family.name}",
                                deadlines = allHubDeadlines
                            )
                            if (!ok) onToast("Could not export .ics file")
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("exam_hub_ics_button")
                    ) {
                        Icon(Icons.Filled.Event, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(5.dp))
                        Text(".ics", style = MaterialTheme.typography.labelLarge)
                    }
                    InkSecondaryButton(
                        onClick = {
                            val payload = AdmitCardSharePayload(
                                rollNo = hub.family.id,
                                title = hub.family.name,
                                orgName = hub.org.name,
                                stampText = if (hasVerified) "OFFICIAL" else "TRACKED",
                                stampVerified = hasVerified,
                                dates = allHubDeadlines.take(5).map { it.stageLabel to it.eventDateHuman },
                                sourceDomain = ExamNormalizer.extractHost(hub.org.homepage),
                                note = hub.family.description
                            )
                            val ok = AdmitCardRenderer.shareAdmitCardSnapshot(context, payload)
                            if (!ok) onToast("Could not render admit card image")
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("exam_hub_share_button")
                    ) {
                        Icon(Icons.Filled.Share, contentDescription = stringResource(R.string.cd_share_admit_card), modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("Share", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }

        // Same Prep Unlocks (Multi-Exam Syllabus Overlap Strip)
        if (topOverlaps.isNotEmpty()) {
            item(key = "hub_overlap_strip") {
                InlineOverlapStrip(
                    overlaps = topOverlaps,
                    onOpenFamily = onOpenRelatedFamily,
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 760.dp)
                )
            }
        }

        // Current Cycle Timeline
        item(key = "current_hdr") {
            Text(
                text = "Current Cycle Schedule",
                style = MaterialTheme.typography.headlineMedium,
                color = colors.ink,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 760.dp)
            )
        }

        if (filteredCurrent.isEmpty()) {
            item(key = "no_current") {
                PaperCard(modifier = Modifier.fillMaxWidth().widthIn(max = 760.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AutoAwesome,
                            contentDescription = null,
                            tint = colors.iris,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "No active notification right now",
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.ink
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "Let AI analyze the last ${hub.family.name} notification and usual release months, then schedule a 1-month advance alert before forms usually open.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.inkSoft
                    )
                    Spacer(Modifier.height(12.dp))
                    InkPrimaryButton(
                        onClick = {
                            onOpenCycleForecast(
                                ExamCycleForecastRequest(
                                    familyId = hub.family.id,
                                    examName = hub.family.name,
                                    orgAbbr = hub.org.abbreviation,
                                    officialUrl = hub.org.homepage,
                                    description = hub.family.description,
                                    hasActiveNotice = false
                                )
                            )
                        },
                        modifier = Modifier.testTag("hub_empty_cycle_forecast_btn")
                    ) {
                        Icon(Icons.Filled.EventRepeat, contentDescription = null, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(7.dp))
                        Text("Analyze Last Cycle & Set Pre-Alert", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        } else {
            items(filteredCurrent, key = { it.notice.id }) { nwd ->
                PaperCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 760.dp)
                        .testTag("hub_notice_${nwd.notice.id}"),
                    onClick = { onOpenNotice(nwd.notice.slug) }
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${StageLabels.kindDisplay(nwd.notice.kind).uppercase()} · CYCLE ${nwd.notice.cycleLabel}",
                            fontFamily = MonoFont,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp,
                            color = colors.omrDeep
                        )
                        RubberStamp(
                            text = if (nwd.notice.isSample) "SAMPLE" else nwd.notice.status,
                            variant = when {
                                nwd.notice.isSample -> StampVariant.SAMPLE
                                nwd.notice.status == "verified" -> StampVariant.VERIFIED
                                nwd.notice.status == "cancelled" -> StampVariant.CANCELLED
                                else -> StampVariant.REPORTED
                            }
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(nwd.notice.title, style = MaterialTheme.typography.titleMedium, color = colors.ink)
                    Spacer(Modifier.height(4.dp))
                    Text(nwd.notice.summary, style = MaterialTheme.typography.bodyMedium, color = colors.inkSoft)

                    if (nwd.dates.isNotEmpty()) {
                        Spacer(Modifier.height(12.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            nwd.dates.forEach { d ->
                                val daysLeft = IstTime.daysUntil(d.eventDate)
                                val human = IstTime.formatHumanDate(d.eventDate)
                                val stageLabel = StageLabels.stageDisplay(d.stage)
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(colors.paper, RoundedCornerShape(4.dp))
                                        .border(1.dp, colors.rule, RoundedCornerShape(4.dp))
                                        .padding(10.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(stageLabel, style = MaterialTheme.typography.labelLarge, color = colors.ink)
                                            Text(
                                                text = "$human · ${if (daysLeft >= 0) "${daysLeft}d left" else "past"}",
                                                fontFamily = MonoFont,
                                                fontSize = 12.sp,
                                                color = if (daysLeft in 0..14) colors.omrDeep else colors.inkSoft
                                            )
                                        }
                                        IconButton(
                                            onClick = {
                                                val dl = DeadlineRowUi(
                                                    dateId = d.id,
                                                    noticeId = nwd.notice.id,
                                                    slug = nwd.notice.slug,
                                                    familyId = hub.family.id,
                                                    familyName = hub.family.name,
                                                    title = nwd.notice.title,
                                                    orgAbbr = hub.org.abbreviation,
                                                    stateCode = hub.org.stateCode,
                                                    kind = nwd.notice.kind,
                                                    stage = d.stage,
                                                    stageLabel = stageLabel,
                                                    eventDateIso = d.eventDate,
                                                    eventDateHuman = human,
                                                    daysLeft = daysLeft,
                                                    confidence = d.confidence,
                                                    isSample = nwd.notice.isSample,
                                                    sourceDomain = ExamNormalizer.extractHost(d.officialUrl ?: hub.org.homepage),
                                                    officialUrl = d.officialUrl ?: nwd.notice.officialUrl ?: hub.org.homepage,
                                                    note = d.note.orEmpty()
                                                )
                                                IcsExporter.openAddToAndroidCalendar(context, dl)
                                            }
                                        ) {
                                            Icon(
                                                Icons.Filled.CalendarMonth,
                                                contentDescription = "Add to Android Calendar",
                                                tint = colors.ink
                                            )
                                        }
                                    }
                                    if (daysLeft > 0) {
                                        Spacer(Modifier.height(6.dp))
                                        InteractiveOmrBubbleStrip(
                                            noticeId = nwd.notice.id,
                                            eventDateIso = d.eventDate,
                                            eventDateHuman = human,
                                            daysLeft = daysLeft,
                                            pickedDaysBefore = null,
                                            onBubblePicked = { picked ->
                                                onOpenReminderSheet(
                                                    ReminderSheetRequest(
                                                        familyId = hub.family.id,
                                                        noticeId = nwd.notice.id,
                                                        title = nwd.notice.title,
                                                        stageLabel = stageLabel,
                                                        targetDateIso = d.eventDate,
                                                        initialDaysBefore = picked
                                                    )
                                                )
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Change History Revisions
        if (hub.revisions.isNotEmpty()) {
            item(key = "revisions") {
                PaperCard(modifier = Modifier.fillMaxWidth().widthIn(max = 760.dp)) {
                    Text("Change History", style = MaterialTheme.typography.titleLarge, color = colors.ink)
                    Spacer(Modifier.height(8.dp))
                    hub.revisions.take(6).forEach { rev ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 6.dp)
                                .border(1.dp, colors.rule, RoundedCornerShape(4.dp))
                                .background(colors.paper, RoundedCornerShape(4.dp))
                                .padding(10.dp)
                        ) {
                            Text(
                                text = "${rev.field}: ${rev.oldValue ?: "—"} → ${rev.newValue ?: "—"}",
                                fontFamily = MonoFont,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 12.sp,
                                color = colors.ink
                            )
                            Text(
                                text = "${rev.sourceId} · ${rev.changedAt}",
                                fontFamily = MonoFont,
                                fontSize = 11.sp,
                                color = colors.inkSoft
                            )
                        }
                    }
                }
            }
        }

        // Collapsible Previous Cycles
        if (hub.previousCycles.isNotEmpty()) {
            item(key = "prev_cycles") {
                PaperCard(
                    modifier = Modifier.fillMaxWidth().widthIn(max = 760.dp),
                    onClick = { showPreviousCycles = !showPreviousCycles }
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Previous Cycles (${hub.previousCycles.size})",
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.ink
                        )
                        Icon(
                            imageVector = if (showPreviousCycles) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                            contentDescription = "Toggle previous cycles",
                            tint = colors.ink
                        )
                    }
                    if (showPreviousCycles) {
                        Spacer(Modifier.height(10.dp))
                        hub.previousCycles.forEach { prev ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onOpenNotice(prev.notice.slug) }
                                    .padding(vertical = 6.dp),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = prev.notice.title,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colors.ink,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = prev.notice.cycleLabel,
                                    fontFamily = MonoFont,
                                    fontSize = 11.sp,
                                    color = colors.inkSoft
                                )
                            }
                        }
                    }
                }
            }
        }

        // Related Exam Families
        if (hub.relatedFamilies.isNotEmpty()) {
            item(key = "related") {
                Column(modifier = Modifier.fillMaxWidth().widthIn(max = 760.dp)) {
                    Text("Related Exams", style = MaterialTheme.typography.titleLarge, color = colors.ink)
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        hub.relatedFamilies.forEach { rel ->
                            PaperCard(
                                shadowOffset = 2.dp,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                onClick = { onOpenRelatedFamily(rel.id) }
                            ) {
                                Text(rel.orgAbbr, fontFamily = MonoFont, fontSize = 10.sp, color = colors.omrDeep)
                                Text(rel.name, style = MaterialTheme.typography.labelLarge, color = colors.ink)
                            }
                        }
                    }
                }
            }
        }
    }
}
