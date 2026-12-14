package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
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
import com.example.data.ai.AiStrategistRequest
import com.example.data.ingest.ExamNormalizer
import com.example.data.model.DeadlineRowUi
import com.example.data.model.ExamIntelligenceCatalog
import com.example.data.model.ExamOverlapEngine
import com.example.data.model.ExamSkillDomain
import com.example.data.model.FamilySummaryUi
import com.example.data.model.NoticeDetailUi
import com.example.data.model.SectorTaxonomy
import com.example.data.model.StageLabels
import com.example.data.model.StudentProfile
import com.example.notify.AdmitCardRenderer
import com.example.notify.AdmitCardSharePayload
import com.example.notify.IcsExporter
import com.example.notify.IstTime
import com.example.ui.components.BarcodeGraphic
import com.example.ui.components.EligibilityGlyph
import com.example.ui.components.ExamSheetTarget
import com.example.ui.components.InkPrimaryButton
import com.example.ui.components.InkSecondaryButton
import com.example.ui.components.InlineOverlapStrip
import com.example.ui.components.InteractiveOmrBubbleStrip
import com.example.ui.components.PaperCard
import com.example.ui.components.PerforatedDivider
import com.example.ui.components.ReminderSheetRequest
import com.example.ui.components.RoleEmblemBadge
import com.example.ui.components.RubberStamp
import com.example.ui.components.SourceDomainChip
import com.example.ui.components.StampVariant
import com.example.ui.components.SyllabusGlyph
import com.example.ui.theme.LocalExamHallColors
import com.example.ui.theme.MonoFont

@Composable
fun NoticeDetailScreen(
    detail: NoticeDetailUi?,
    deadlines: List<DeadlineRowUi>,
    families: List<FamilySummaryUi>,
    studentProfile: StudentProfile,
    studiedDomains: Set<ExamSkillDomain> = emptySet(),
    onBack: () -> Unit,
    onOpenFamily: (String) -> Unit,
    onToggleBookmark: (ReminderSheetRequest) -> Unit,
    onOpenReminderSheet: (ReminderSheetRequest) -> Unit,
    onOpenEligibilitySheet: (ExamSheetTarget) -> Unit,
    onOpenSyllabusSheet: (ExamSheetTarget) -> Unit,
    onOpenAiStrategist: (AiStrategistRequest) -> Unit,
    onToast: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalExamHallColors.current
    val context = LocalContext.current

    if (detail == null) {
        Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Notice not found.", style = MaterialTheme.typography.titleMedium, color = colors.ink)
                Spacer(Modifier.height(12.dp))
                InkSecondaryButton(onClick = onBack) { Text("Back") }
            }
        }
        return
    }

    val notice = detail.notice
    val hasDirectOfficialUrl = !notice.officialUrl.isNullOrBlank()
    val officialUrl = notice.officialUrl?.takeIf { it.isNotBlank() }
        ?: detail.org.homepage.takeIf { it.isNotBlank() }
        ?: notice.canonicalUrl
    val domain = ExamNormalizer.extractHost(officialUrl).ifBlank { notice.sourceId }
    val archetype = ExamIntelligenceCatalog.archetypeFor(notice.familyId, notice.title)
    val nextUpcomingDate = remember(detail.dates) {
        detail.dates.firstOrNull { IstTime.daysUntil(it.eventDate) > 0 }
    }
    val nextDaysLeft = remember(nextUpcomingDate) {
        nextUpcomingDate?.let { IstTime.daysUntil(it.eventDate) }
    }
    val topOverlaps = remember(notice.familyId, deadlines, families, studentProfile, studiedDomains) {
        ExamOverlapEngine.buildOverlapRadar(
            targetFamilyId = notice.familyId,
            deadlines = deadlines,
            families = families,
            profile = studentProfile,
            studiedDomains = studiedDomains,
            limit = 3
        )
    }

    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 92.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier.fillMaxSize()
    ) {
        // Back bar
        item(key = "back_bar") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 760.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("notice_detail_back")) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back),
                            tint = colors.ink
                        )
                    }
                    Text(
                        text = "${detail.org.abbreviation} · ${StageLabels.kindDisplay(notice.kind).uppercase()}",
                        fontFamily = MonoFont,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        color = colors.inkSoft
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clickable { onOpenFamily(detail.family.id) }
                        .testTag("notice_to_family_link")
                        .padding(8.dp)
                ) {
                    Text(
                        text = detail.family.name,
                        fontFamily = MonoFont,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        color = colors.omr
                    )
                    Spacer(Modifier.width(4.dp))
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowForward,
                        contentDescription = null,
                        tint = colors.omr,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        }

        // Admit Card Header with Role Emblem + Eligibility & Syllabus
        item(key = "header_card") {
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
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        RoleEmblemBadge(
                            archetype = archetype,
                            size = 48.dp,
                            familyId = notice.familyId,
                            title = notice.title
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "CYCLE ${notice.cycleLabel} · ${notice.publishedAt ?: "LIVE"}",
                                fontFamily = MonoFont,
                                fontSize = 10.5.sp,
                                color = colors.inkMuted
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = notice.title,
                                style = MaterialTheme.typography.titleLarge,
                                color = colors.ink
                            )
                        }
                    }
                    Spacer(Modifier.width(8.dp))
                    Column(horizontalAlignment = Alignment.End) {
                        BarcodeGraphic(seed = notice.id)
                        Spacer(Modifier.height(6.dp))
                        RubberStamp(
                            text = if (notice.isSample) "SAMPLE" else notice.status,
                            variant = when {
                                notice.isSample -> StampVariant.SAMPLE
                                notice.status == "verified" -> StampVariant.VERIFIED
                                notice.status == "cancelled" -> StampVariant.CANCELLED
                                notice.status == "changed" -> StampVariant.CHANGED
                                else -> StampVariant.REPORTED
                            }
                        )
                    }
                }

                Spacer(Modifier.height(10.dp))
                Text(
                    text = notice.summary,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.inkSoft
                )

                // Structured Recruitment & Exam Metadata Tag Strip
                val effectiveSector = notice.sector ?: detail.family.sector
                val effectiveState = notice.stateCode ?: detail.family.stateCode ?: detail.org.stateCode
                Spacer(Modifier.height(10.dp))
                @OptIn(ExperimentalLayoutApi::class)
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    MetadataChip(
                        text = SectorTaxonomy.sectorLabel(effectiveSector),
                        tint = when (effectiveSector) {
                            "private" -> colors.iris
                            "psu" -> colors.amber
                            "law_judiciary" -> colors.omr
                            "medical" -> colors.verified
                            else -> colors.inkSoft
                        },
                        bg = when (effectiveSector) {
                            "private" -> colors.iris.copy(alpha = 0.12f)
                            "psu" -> colors.amber.copy(alpha = 0.13f)
                            "law_judiciary" -> colors.omr.copy(alpha = 0.12f)
                            "medical" -> colors.verified.copy(alpha = 0.12f)
                            else -> colors.surfaceSubtle
                        }
                    )
                    if (!effectiveState.isNullOrBlank()) {
                        MetadataChip(
                            text = SectorTaxonomy.stateName(effectiveState) ?: effectiveState,
                            tint = colors.inkSoft,
                            bg = colors.surfaceSubtle
                        )
                    }
                    if (!notice.vacancies.isNullOrBlank()) {
                        MetadataChip(
                            text = notice.vacancies,
                            tint = colors.verified,
                            bg = colors.verified.copy(alpha = 0.12f)
                        )
                    }
                    if (!notice.qualification.isNullOrBlank()) {
                        MetadataChip(
                            text = notice.qualification,
                            tint = colors.inkSoft,
                            bg = colors.surfaceSubtle
                        )
                    }
                    if (!notice.advtNo.isNullOrBlank()) {
                        MetadataChip(
                            text = notice.advtNo,
                            tint = colors.inkMuted,
                            bg = colors.surfaceSubtle
                        )
                    }
                    if (!notice.location.isNullOrBlank()) {
                        MetadataChip(
                            text = notice.location,
                            tint = colors.inkMuted,
                            bg = colors.surfaceSubtle
                        )
                    }
                }

                // Structured Recruitment Spec Strip (Application Mode · Pay Scale · Age Limit)
                val specModeLabel = when (notice.applicationMode) {
                    "offline" -> "Offline Form (Low Comp)"
                    "walkin" -> "Walk-In Interview"
                    "online" -> "Online Application"
                    else -> null
                }
                if (specModeLabel != null || !notice.salaryHint.isNullOrBlank() || !notice.ageLimitHint.isNullOrBlank()) {
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, colors.ruleStrong, RoundedCornerShape(6.dp))
                            .background(colors.paper, RoundedCornerShape(6.dp))
                            .padding(horizontal = 10.dp, vertical = 8.dp)
                            .testTag("notice_spec_strip"),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (specModeLabel != null) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "MODE",
                                    fontFamily = MonoFont,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 9.sp,
                                    letterSpacing = 0.6.sp,
                                    color = colors.inkMuted
                                )
                                Text(
                                    text = specModeLabel,
                                    fontFamily = MonoFont,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 11.5.sp,
                                    color = if (notice.applicationMode == "offline" || notice.applicationMode == "walkin") {
                                        colors.amber
                                    } else {
                                        colors.ink
                                    },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        if (!notice.salaryHint.isNullOrBlank()) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "PAY SCALE",
                                    fontFamily = MonoFont,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 9.sp,
                                    letterSpacing = 0.6.sp,
                                    color = colors.inkMuted
                                )
                                Text(
                                    text = notice.salaryHint,
                                    fontFamily = MonoFont,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 11.5.sp,
                                    color = colors.verified,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        if (!notice.ageLimitHint.isNullOrBlank()) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "AGE LIMIT",
                                    fontFamily = MonoFont,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 9.sp,
                                    letterSpacing = 0.6.sp,
                                    color = colors.inkMuted
                                )
                                Text(
                                    text = notice.ageLimitHint,
                                    fontFamily = MonoFont,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 11.5.sp,
                                    color = colors.ink,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SourceDomainChip(domain = domain)
                    if (!notice.verifiedBy.isNullOrBlank()) {
                        Text(
                            text = "· Verified by ${notice.verifiedBy}",
                            fontFamily = MonoFont,
                            fontSize = 11.sp,
                            color = colors.verified
                        )
                    }
                }

                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    InkSecondaryButton(
                        onClick = {
                            onOpenEligibilitySheet(ExamSheetTarget(notice.familyId, notice.title, officialUrl))
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("notice_eligibility_button")
                    ) {
                        EligibilityGlyph(tint = colors.verified, size = 15.dp)
                        Spacer(Modifier.width(6.dp))
                        Text("Eligibility", style = MaterialTheme.typography.labelLarge)
                    }
                    InkSecondaryButton(
                        onClick = {
                            onOpenSyllabusSheet(ExamSheetTarget(notice.familyId, notice.title, officialUrl))
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("notice_syllabus_button")
                    ) {
                        SyllabusGlyph(tint = colors.iris, size = 15.dp)
                        Spacer(Modifier.width(6.dp))
                        Text("Syllabus", style = MaterialTheme.typography.labelLarge)
                    }
                }

                Spacer(Modifier.height(8.dp))
                InkSecondaryButton(
                    onClick = {
                        onOpenAiStrategist(
                            AiStrategistRequest(
                                familyId = notice.familyId,
                                examTitle = notice.title,
                                noticeSummary = notice.summary,
                                officialUrl = officialUrl,
                                daysLeft = nextDaysLeft,
                                stageLabel = nextUpcomingDate?.let { StageLabels.stageDisplay(it.stage) }
                            )
                        )
                    },
                    highlighted = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("notice_ai_strategist_button")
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

                Spacer(Modifier.height(14.dp))
                PerforatedDivider()
                Spacer(Modifier.height(14.dp))

                InkPrimaryButton(
                    onClick = { openExternalUrl(context, officialUrl) },
                    modifier = Modifier.testTag("notice_open_official_button")
                ) {
                    Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (hasDirectOfficialUrl) {
                            stringResource(R.string.action_open_official)
                        } else {
                            "Verify on ${detail.org.abbreviation} Official Portal"
                        },
                        style = MaterialTheme.typography.labelLarge
                    )
                }

                Spacer(Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val primaryDate = detail.dates.firstOrNull { IstTime.daysUntil(it.eventDate) > 0 }
                    val isBookmarked = detail.activeWatch != null
                    val bookmarkReq = ReminderSheetRequest(
                        familyId = notice.familyId,
                        noticeId = notice.id,
                        title = notice.title,
                        stageLabel = primaryDate?.let { StageLabels.stageDisplay(it.stage) },
                        targetDateIso = primaryDate?.eventDate,
                        initialDaysBefore = detail.activeWatch?.daysBefore?.takeIf { it > 0 } ?: 10
                    )
                    InkSecondaryButton(
                        onClick = { onToggleBookmark(bookmarkReq) },
                        highlighted = isBookmarked,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("notice_bookmark_button")
                    ) {
                        Icon(
                            imageVector = if (isBookmarked) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder,
                            contentDescription = null,
                            tint = if (isBookmarked) colors.omr else colors.ink,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (isBookmarked) "Bookmarked" else "Bookmark",
                            style = MaterialTheme.typography.labelLarge
                        )
                    }

                    InkSecondaryButton(
                        onClick = {
                            val payload = AdmitCardSharePayload(
                                rollNo = notice.slug.take(22),
                                title = notice.title,
                                orgName = detail.org.name,
                                stampText = if (notice.isSample) "SAMPLE" else notice.status,
                                stampVerified = notice.status == "verified" && !notice.isSample,
                                dates = detail.dates.map { StageLabels.stageDisplay(it.stage) to IstTime.formatHumanDate(it.eventDate) },
                                sourceDomain = domain,
                                note = notice.summary
                            )
                            val ok = AdmitCardRenderer.shareAdmitCardSnapshot(context, payload)
                            if (!ok) onToast("Could not share admit card image")
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("notice_share_card_button")
                    ) {
                        Icon(Icons.Filled.Share, contentDescription = stringResource(R.string.cd_share_admit_card), modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Share card", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }

        // Same Prep Unlocks (Multi-Exam Syllabus Overlap Strip)
        if (topOverlaps.isNotEmpty()) {
            item(key = "overlap_strip") {
                InlineOverlapStrip(
                    overlaps = topOverlaps,
                    onOpenFamily = onOpenFamily,
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 760.dp)
                )
            }
        }

        // Milestone Dates with OMR Strip
        item(key = "dates_hdr") {
            Text(
                text = "Key Dates (${detail.dates.size})",
                style = MaterialTheme.typography.headlineMedium,
                color = colors.ink,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 760.dp)
            )
        }

        if (detail.dates.isEmpty()) {
            item(key = "no_dates") {
                PaperCard(modifier = Modifier.fillMaxWidth().widthIn(max = 760.dp)) {
                    Text(
                        text = "No structured dates extracted yet. Check the official portal link above for the PDF schedule.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.inkSoft
                    )
                }
            }
        } else {
            items(detail.dates, key = { it.id }) { d ->
                val daysLeft = IstTime.daysUntil(d.eventDate)
                val human = IstTime.formatHumanDate(d.eventDate)
                val stageLabel = StageLabels.stageDisplay(d.stage)

                PaperCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 760.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(stageLabel, style = MaterialTheme.typography.titleMedium, color = colors.ink)
                            Text(
                                text = "$human · ${if (daysLeft >= 0) "${daysLeft}d left" else "past"}",
                                fontFamily = MonoFont,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 13.sp,
                                color = if (daysLeft in 0..14) colors.omrDeep else colors.inkSoft
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            RubberStamp(
                                text = d.confidence,
                                variant = if (d.confidence == "official") StampVariant.OFFICIAL else StampVariant.REPORTED
                            )
                            Spacer(Modifier.width(6.dp))
                            IconButton(
                                onClick = {
                                    val row = DeadlineRowUi(
                                        dateId = d.id,
                                        noticeId = notice.id,
                                        slug = notice.slug,
                                        familyId = notice.familyId,
                                        familyName = detail.family.name,
                                        title = notice.title,
                                        orgAbbr = detail.org.abbreviation,
                                        sector = notice.sector ?: detail.family.sector,
                                        stateCode = notice.stateCode ?: detail.family.stateCode ?: detail.org.stateCode,
                                        kind = notice.kind,
                                        stage = d.stage,
                                        stageLabel = stageLabel,
                                        eventDateIso = d.eventDate,
                                        eventDateHuman = human,
                                        daysLeft = daysLeft,
                                        confidence = d.confidence,
                                        isSample = notice.isSample,
                                        sourceDomain = domain,
                                        officialUrl = d.officialUrl ?: officialUrl,
                                        note = d.note.orEmpty(),
                                        vacancies = notice.vacancies,
                                        qualification = notice.qualification,
                                        advtNo = notice.advtNo,
                                        location = notice.location
                                    )
                                    IcsExporter.openAddToAndroidCalendar(context, row)
                                },
                                modifier = Modifier.testTag("add_cal_${d.id}")
                            ) {
                                Icon(Icons.Filled.CalendarMonth, contentDescription = "Add to Calendar", tint = colors.ink)
                            }
                        }
                    }

                    if (!d.note.isNullOrBlank()) {
                        Spacer(Modifier.height(6.dp))
                        Text(d.note, style = MaterialTheme.typography.bodyMedium, color = colors.inkSoft)
                    }

                    if (daysLeft > 0) {
                        Spacer(Modifier.height(10.dp))
                        InteractiveOmrBubbleStrip(
                            noticeId = notice.id,
                            eventDateIso = d.eventDate,
                            eventDateHuman = human,
                            daysLeft = daysLeft,
                            pickedDaysBefore = detail.activeWatch?.daysBefore?.takeIf { it > 0 },
                            onBubblePicked = { picked ->
                                onOpenReminderSheet(
                                    ReminderSheetRequest(
                                        familyId = notice.familyId,
                                        noticeId = notice.id,
                                        title = notice.title,
                                        stageLabel = stageLabel,
                                        targetDateIso = d.eventDate,
                                        initialDaysBefore = picked
                                    )
                                )
                            },
                            onSyncCalendar = {
                                val row = DeadlineRowUi(
                                    dateId = d.id,
                                    noticeId = notice.id,
                                    slug = notice.slug,
                                    familyId = notice.familyId,
                                    familyName = detail.family.name,
                                    title = notice.title,
                                    orgAbbr = detail.org.abbreviation,
                                    sector = notice.sector ?: detail.family.sector,
                                    stateCode = notice.stateCode ?: detail.family.stateCode ?: detail.org.stateCode,
                                    kind = notice.kind,
                                    stage = d.stage,
                                    stageLabel = stageLabel,
                                    eventDateIso = d.eventDate,
                                    eventDateHuman = human,
                                    daysLeft = daysLeft,
                                    confidence = d.confidence,
                                    isSample = notice.isSample,
                                    sourceDomain = domain,
                                    officialUrl = d.officialUrl ?: officialUrl,
                                    note = d.note.orEmpty(),
                                    vacancies = notice.vacancies,
                                    qualification = notice.qualification,
                                    advtNo = notice.advtNo,
                                    location = notice.location
                                )
                                IcsExporter.openAddToAndroidCalendar(context, row)
                            }
                        )
                    }
                }
            }
        }

        // Source Attribution
        if (detail.sources.isNotEmpty()) {
            item(key = "sources_box") {
                PaperCard(modifier = Modifier.fillMaxWidth().widthIn(max = 760.dp)) {
                    Text("Source Attribution", style = MaterialTheme.typography.titleLarge, color = colors.ink)
                    Spacer(Modifier.height(8.dp))
                    detail.sources.forEach { src ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 5.dp)
                                .border(1.dp, colors.rule, RoundedCornerShape(4.dp))
                                .background(colors.paper, RoundedCornerShape(4.dp))
                                .clickable { openExternalUrl(context, src.url) }
                                .padding(10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(src.sourceId.uppercase(), fontFamily = MonoFont, fontWeight = FontWeight.Bold, fontSize = 11.sp, color = colors.omrDeep)
                                Text(src.url, fontFamily = MonoFont, fontSize = 11.sp, color = colors.inkSoft, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = "Open source URL", tint = colors.ink, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
        }

        // Revision History
        if (detail.revisions.isNotEmpty()) {
            item(key = "revisions_box") {
                PaperCard(modifier = Modifier.fillMaxWidth().widthIn(max = 760.dp)) {
                    Text("Revision History", style = MaterialTheme.typography.titleLarge, color = colors.ink)
                    Spacer(Modifier.height(8.dp))
                    detail.revisions.forEach { rev ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp)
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
    }
}
