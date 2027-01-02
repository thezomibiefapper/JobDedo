package com.example.data

import android.content.Context
import android.util.Log
import com.example.data.ai.ExamCycleForecastAiService
import com.example.data.ai.ExamCycleForecastRequest
import com.example.data.ai.ExamStrategistAiService
import com.example.data.cloud.CloudWatchDoc
import com.example.data.cloud.CloudWatchSyncRepository
import com.example.data.ingest.CatalogSyncResult
import com.example.data.ingest.ExamNormalizer
import com.example.data.ingest.FeedIngestor
import com.example.data.ingest.ScanSummary
import com.example.data.local.JobAlertDatabase
import com.example.data.local.SeedData
import com.example.data.local.ThemePreferences
import com.example.data.model.DeadlineRowUi
import com.example.data.model.ExamFamilyEntity
import com.example.data.model.ExamHubUi
import com.example.data.model.ExamSkillDomain
import com.example.data.model.FamilySummaryUi
import com.example.data.model.GatePaper
import com.example.data.model.NoticeDateEntity
import com.example.data.model.NoticeDetailUi
import com.example.data.model.NoticeEntity
import com.example.data.model.NoticeListItemUi
import com.example.data.model.NoticeSourceEntity
import com.example.data.model.NoticeWithDatesUi
import com.example.data.model.OrganisationEntity
import com.example.data.model.ReviewNoticeItemUi
import com.example.data.model.RevisionEntity
import com.example.data.model.SourceEntity
import com.example.data.model.StageLabels
import com.example.data.model.StudentProfile
import com.example.data.model.TickerItemUi
import com.example.data.model.WatchEntity
import com.example.notify.IstReminderScheduler
import com.example.notify.IstTime
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import java.io.IOException
import java.time.Duration
import java.time.Instant
import java.util.UUID

class JobAlertRepository(context: Context) {
    private val appContext = context.applicationContext
    private val db = JobAlertDatabase.getInstance(appContext)
    val dao = db.dao()
    val themePreferences = ThemePreferences(appContext)
    val reminderScheduler = IstReminderScheduler(appContext)
    val cloudSync = CloudWatchSyncRepository(appContext)
    val aiStrategist = ExamStrategistAiService(dao)
    val aiCycleForecast = ExamCycleForecastAiService(dao)
    private val ingestor = FeedIngestor(dao)

    suspend fun buildCycleForecastRequest(
        familyId: String,
        fallbackExamName: String,
        fallbackOrgAbbr: String,
        hasActiveNotice: Boolean
    ): ExamCycleForecastRequest {
        val fam = if (familyId.isNotBlank() && !familyId.startsWith("custom:")) {
            dao.getFamilyByIdOrSlug(familyId)
        } else null
        val org = fam?.let { dao.getOrganisationById(it.orgId) }
        return ExamCycleForecastRequest(
            familyId = fam?.id ?: familyId,
            examName = fam?.name ?: fallbackExamName,
            orgAbbr = org?.abbreviation ?: fallbackOrgAbbr,
            officialUrl = org?.homepage.orEmpty(),
            description = fam?.description.orEmpty(),
            hasActiveNotice = hasActiveNotice
        )
    }

    suspend fun ensureSeeded() {
        seedMutex.withLock {
            runCatching { SeedData.seedIfEmpty(appContext, dao) }
            val prefs = appContext.getSharedPreferences("jobdedo_seed", Context.MODE_PRIVATE)
            val bundledVersion = runCatching {
                appContext.assets.open("android_feed.json").bufferedReader().use { r ->
                    val root = org.json.JSONObject(r.readText())
                    root.optString("contentHash").ifBlank { root.optString("generatedAt") }
                }
            }.getOrNull()?.takeIf { it.isNotBlank() } ?: "v1"
            if (prefs.getString("bundled_feed_version", null) != bundledVersion) {
                val res = runCatching { ingestor.ingestBundledNewsFeed(appContext) }
                if (res.isSuccess) {
                    prefs.edit().putString("bundled_feed_version", bundledVersion).apply()
                }
            }
            runCatching { ingestor.purgeNonJobDiscoveryNotices() }
        }
    }

    val isNightMode: Flow<Boolean> = themePreferences.isNightMode
    val lastScanLabel: Flow<String> = themePreferences.lastScanLabel
    val studentProfile: Flow<StudentProfile> = themePreferences.studentProfile
    val completedSyllabusUnits: Flow<Set<String>> = themePreferences.completedSyllabusUnits
    val remoteCatalogUrl: Flow<String> = themePreferences.remoteCatalogUrl
    val isOperatorMode: Flow<Boolean> = themePreferences.isOperatorMode
    val hasCompletedOnboarding: Flow<Boolean> = themePreferences.hasCompletedOnboarding
    val hasSkippedLoginPrompt: Flow<Boolean> = themePreferences.hasSkippedLoginPrompt
    val primaryTargetFamilyId: Flow<String?> = themePreferences.primaryTargetFamilyId
    val studiedDomains: Flow<Set<ExamSkillDomain>> = themePreferences.studiedDomains

    suspend fun setNightMode(enabled: Boolean) = themePreferences.setNightMode(enabled)
    suspend fun saveStudentProfile(profile: StudentProfile) = themePreferences.saveStudentProfile(profile)
    suspend fun setOnboardingCompleted(done: Boolean) = themePreferences.setOnboardingCompleted(done)
    suspend fun setLoginPromptSkipped(skipped: Boolean) = themePreferences.setLoginPromptSkipped(skipped)
    suspend fun resetForFirstTimeUser() = themePreferences.resetForFirstTimeUser()
    suspend fun setPrimaryTargetFamilyId(familyId: String?) = themePreferences.setPrimaryTargetFamilyId(familyId)
    suspend fun toggleStudiedDomain(domain: ExamSkillDomain) = themePreferences.toggleStudiedDomain(domain)
    suspend fun setStudiedDomains(domains: Set<ExamSkillDomain>) = themePreferences.setStudiedDomains(domains)
    suspend fun toggleSyllabusUnit(unitId: String) = themePreferences.toggleSyllabusUnit(unitId)
    suspend fun setRemoteCatalogUrl(url: String) = themePreferences.setRemoteCatalogUrl(url)
    suspend fun setOperatorMode(enabled: Boolean) = themePreferences.setOperatorMode(enabled)

    fun observeSources(): Flow<List<SourceEntity>> = dao.observeSources()
    fun observeWatches(): Flow<List<WatchEntity>> = dao.observeWatches()
    fun observeRecentRevisions(): Flow<List<RevisionEntity>> = dao.observeRecentRevisions()

    fun observeFamilySummaries(): Flow<List<FamilySummaryUi>> = combine(
        dao.observeFamilies(),
        dao.observeOrganisations()
    ) { families, orgs ->
        val orgMap = orgs.associateBy { it.id }
        families.map { f ->
            val org = orgMap[f.orgId]
            FamilySummaryUi(
                id = f.id,
                slug = f.slug,
                name = f.name,
                orgAbbr = org?.abbreviation ?: f.orgId.uppercase(),
                category = f.category,
                sector = f.sector,
                stateCode = f.stateCode ?: org?.stateCode,
                qualificationLevel = f.qualificationLevel
            )
        }
    }

    fun observeUpcomingDeadlines(): Flow<List<DeadlineRowUi>> = combine(
        dao.observeAllNotices(),
        dao.observeAllDates(),
        dao.observeFamilies(),
        dao.observeOrganisations(),
        dao.observeWatches()
    ) { notices, dates, families, orgs, watches ->
        val noticeMap = notices.associateBy { it.id }
        val familyMap = families.associateBy { it.id }
        val orgMap = orgs.associateBy { it.id }
        val watchByNotice = watches.filter { it.active && it.noticeId != null }.associateBy { it.noticeId!! }
        val today = IstTime.today()

        dates.mapNotNull { d ->
            val notice = noticeMap[d.noticeId] ?: return@mapNotNull null
            if (notice.status == "cancelled" || notice.isSample) return@mapNotNull null
            val daysLeft = IstTime.daysUntil(d.eventDate, today)
            if (daysLeft < 0) return@mapNotNull null
            val family = familyMap[notice.familyId]
            val org = family?.let { orgMap[it.orgId] }
            val domain = ExamNormalizer.extractHost(d.officialUrl ?: notice.officialUrl ?: notice.canonicalUrl)
                .ifBlank { d.sourceId }
            val picked = watchByNotice[notice.id]?.daysBefore?.takeIf { it > 0 }
            val resolvedSector = notice.sector ?: family?.sector ?: org?.sector ?: "central"
            val resolvedState = notice.stateCode ?: family?.stateCode ?: org?.stateCode

            DeadlineRowUi(
                dateId = d.id,
                noticeId = notice.id,
                slug = notice.slug,
                familyId = notice.familyId,
                familyName = ExamNormalizer.specificExamDisplayName(
                    familyId = notice.familyId,
                    familyName = family?.name ?: notice.familyId,
                    title = notice.title,
                    orgAbbr = org?.abbreviation ?: notice.sourceId.uppercase()
                ),
                title = notice.title,
                orgAbbr = org?.abbreviation ?: notice.sourceId.uppercase(),
                sector = resolvedSector,
                stateCode = resolvedState,
                kind = notice.kind,
                stage = d.stage,
                stageLabel = StageLabels.stageDisplay(d.stage),
                eventDateIso = d.eventDate,
                eventDateHuman = IstTime.formatHumanDate(d.eventDate),
                daysLeft = daysLeft,
                confidence = d.confidence,
                isSample = notice.isSample,
                sourceDomain = domain,
                officialUrl = d.officialUrl ?: notice.officialUrl ?: notice.canonicalUrl,
                note = d.note.orEmpty(),
                vacancies = notice.vacancies,
                qualification = notice.qualification ?: family?.qualificationLevel,
                advtNo = notice.advtNo,
                location = notice.location,
                applicationMode = notice.applicationMode,
                salaryHint = notice.salaryHint,
                ageLimitHint = notice.ageLimitHint,
                pickedDaysBefore = picked
            )
        }.sortedWith(compareBy<DeadlineRowUi> { it.daysLeft }.thenBy { it.title })
    }

    fun observeRecentNotices(): Flow<List<NoticeListItemUi>> = combine(
        dao.observeAllNotices(),
        dao.observeFamilies(),
        dao.observeOrganisations()
    ) { notices, families, orgs ->
        val familyMap = families.associateBy { it.id }
        val orgMap = orgs.associateBy { it.id }
        notices.map { n ->
            val family = familyMap[n.familyId]
            val org = family?.let { orgMap[it.orgId] }
            val domain = ExamNormalizer.extractHost(n.officialUrl ?: n.canonicalUrl).ifBlank { n.sourceId }
            NoticeListItemUi(
                noticeId = n.id,
                slug = n.slug,
                familyId = n.familyId,
                familyName = ExamNormalizer.specificExamDisplayName(
                    familyId = n.familyId,
                    familyName = family?.name ?: n.familyId,
                    title = n.title,
                    orgAbbr = org?.abbreviation ?: n.sourceId.uppercase()
                ),
                title = n.title,
                orgAbbr = org?.abbreviation ?: n.sourceId.uppercase(),
                sector = n.sector ?: family?.sector ?: org?.sector ?: "central",
                stateCode = n.stateCode ?: family?.stateCode ?: org?.stateCode,
                kind = n.kind,
                kindLabel = StageLabels.kindDisplay(n.kind),
                status = n.status,
                isSample = n.isSample,
                sourceDomain = domain,
                publishedAt = n.publishedAt,
                officialUrl = n.officialUrl ?: n.canonicalUrl,
                vacancies = n.vacancies,
                qualification = n.qualification ?: family?.qualificationLevel,
                advtNo = n.advtNo,
                location = n.location,
                applicationMode = n.applicationMode,
                salaryHint = n.salaryHint,
                ageLimitHint = n.ageLimitHint
            )
        }
    }

    fun observeTickerItems(): Flow<List<TickerItemUi>> = dao.observeRecentRevisions().map { revisions ->
        revisions.take(4).map { r ->
            TickerItemUi(
                noticeSlug = r.noticeSlug,
                noticeTitle = r.noticeTitle,
                summaryLine = "${r.field}: ${r.oldValue ?: "-"} → ${r.newValue ?: "-"} · ${r.sourceId} · ${r.changedAt}"
            )
        }
    }

    fun observeExamHub(familyIdOrSlug: String): Flow<ExamHubUi?> = combine(
        dao.observeFamilies(),
        dao.observeOrganisations(),
        dao.observeAllNotices(),
        dao.observeAllDates(),
        dao.observeAllNoticeSources(),
        dao.observeRecentRevisions(),
        dao.observeWatches()
    ) { arr ->
        @Suppress("UNCHECKED_CAST")
        val families = arr[0] as List<ExamFamilyEntity>
        @Suppress("UNCHECKED_CAST")
        val orgs = arr[1] as List<OrganisationEntity>
        @Suppress("UNCHECKED_CAST")
        val notices = arr[2] as List<NoticeEntity>
        @Suppress("UNCHECKED_CAST")
        val dates = arr[3] as List<NoticeDateEntity>
        @Suppress("UNCHECKED_CAST")
        val noticeSources = arr[4] as List<NoticeSourceEntity>
        @Suppress("UNCHECKED_CAST")
        val revisions = arr[5] as List<RevisionEntity>
        @Suppress("UNCHECKED_CAST")
        val watches = arr[6] as List<WatchEntity>

        val family = families.firstOrNull { it.id == familyIdOrSlug || it.slug == familyIdOrSlug }
            ?: return@combine null
        val org = orgs.firstOrNull { it.id == family.orgId }
            ?: OrganisationEntity(family.orgId, family.orgId.uppercase(), family.orgId.uppercase(), "https://upsc.gov.in/", "central")

        val datesByNotice = dates.groupBy { it.noticeId }
        val sourcesByNotice = noticeSources.groupBy { it.noticeId }
        val familyNotices = notices.filter { it.familyId == family.id }.map { n ->
            NoticeWithDatesUi(
                notice = n,
                dates = (datesByNotice[n.id] ?: emptyList()).sortedBy { it.eventDate },
                sources = sourcesByNotice[n.id] ?: emptyList()
            )
        }

        val today = IstTime.today()
        val (current, previous) = familyNotices.partition { nwd ->
            nwd.dates.isEmpty() || nwd.dates.any { IstTime.daysUntil(it.eventDate, today) >= -15 }
        }

        val orgMap = orgs.associateBy { it.id }
        val related = families
            .filter { it.orgId == family.orgId && it.id != family.id }
            .take(5)
            .map { rf ->
                FamilySummaryUi(
                    id = rf.id,
                    slug = rf.slug,
                    name = rf.name,
                    orgAbbr = orgMap[rf.orgId]?.abbreviation ?: rf.orgId.uppercase(),
                    category = rf.category,
                    sector = rf.sector,
                    stateCode = rf.stateCode ?: orgMap[rf.orgId]?.stateCode,
                    qualificationLevel = rf.qualificationLevel
                )
            }

        ExamHubUi(
            family = family,
            org = org,
            papers = parseGatePapers(family.papersJson),
            currentNotices = current,
            previousCycles = previous,
            revisions = revisions.filter { it.familyId == family.id },
            relatedFamilies = related,
            isWatched = watches.any { it.familyId == family.id && it.active }
        )
    }

    fun observeNoticeDetail(slugOrId: String): Flow<NoticeDetailUi?> = combine(
        dao.observeAllNotices(),
        dao.observeFamilies(),
        dao.observeOrganisations(),
        dao.observeAllDates(),
        dao.observeAllNoticeSources(),
        dao.observeRecentRevisions(),
        dao.observeWatches()
    ) { arr ->
        @Suppress("UNCHECKED_CAST")
        val notices = arr[0] as List<NoticeEntity>
        @Suppress("UNCHECKED_CAST")
        val families = arr[1] as List<ExamFamilyEntity>
        @Suppress("UNCHECKED_CAST")
        val orgs = arr[2] as List<OrganisationEntity>
        @Suppress("UNCHECKED_CAST")
        val dates = arr[3] as List<NoticeDateEntity>
        @Suppress("UNCHECKED_CAST")
        val sources = arr[4] as List<NoticeSourceEntity>
        @Suppress("UNCHECKED_CAST")
        val revisions = arr[5] as List<RevisionEntity>
        @Suppress("UNCHECKED_CAST")
        val watches = arr[6] as List<WatchEntity>

        val notice = notices.firstOrNull { it.slug == slugOrId || it.id == slugOrId } ?: return@combine null
        val family = families.firstOrNull { it.id == notice.familyId }
            ?: ExamFamilyEntity(notice.familyId, notice.familyId, notice.familyId, "ncs", "both", "")
        val org = orgs.firstOrNull { it.id == family.orgId }
            ?: OrganisationEntity(family.orgId, family.orgId.uppercase(), family.orgId.uppercase(), notice.officialUrl ?: "", "central")

        NoticeDetailUi(
            notice = notice,
            family = family,
            org = org,
            dates = dates.filter { it.noticeId == notice.id }.sortedBy { it.eventDate },
            sources = sources.filter { it.noticeId == notice.id },
            revisions = revisions.filter { it.noticeId == notice.id },
            activeWatch = watches.firstOrNull { it.noticeId == notice.id && it.active }
        )
    }

    fun observeReviewQueue(): Flow<List<ReviewNoticeItemUi>> = combine(
        dao.observeAllNotices(),
        dao.observeAllDates()
    ) { notices, dates ->
        val datesByNotice = dates.groupBy { it.noticeId }
        notices
            .filter { n ->
                n.status == "reported" || n.dateConflict || (datesByNotice[n.id]?.any { it.needsReview } == true)
            }
            .map { n -> ReviewNoticeItemUi(n, (datesByNotice[n.id] ?: emptyList()).sortedBy { it.eventDate }) }
    }

    // --- Independent Android sync ---
    // 1. Dedicated Android Feed Worker (when JOBDEDO_FEED_URL or custom Sources Desk URL is set)
    // 2. Direct on-device sync: 7 live RSS + 26 official govt portals (5m foreground, 15m WorkManager background)
    // 3. Optional secondary fallback mirror (only if 1 & 2 are unavailable or stale)
    suspend fun runRemoteFeedSync(
        onProgress: (String) -> Unit = {},
        allowDirectFallback: Boolean = true,
        forceDirect: Boolean = false,
        foregroundPulse: Boolean = false
    ): ScanSummary {
        ensureSeeded()
        return remoteSyncMutex.withLock {
            val primary = themePreferences.getRemoteCatalogUrlOnce().trim().takeIf {
                it.startsWith("https://") &&
                    !it.contains("REPLACE_ME", ignoreCase = true) &&
                    !it.contains("YOUR_WORKER", ignoreCase = true)
            }
            val fallback = ThemePreferences.DEFAULT_FALLBACK_CATALOG_URL.trim().takeIf {
                it.startsWith("https://") &&
                    !it.contains("REPLACE_ME", ignoreCase = true) &&
                    !it.contains("YOUR_WORKER", ignoreCase = true) &&
                    it != primary
            }
            var lastError: Exception? = null
            var remoteSummary: ScanSummary? = null
            var remoteRespondedFresh = false
            var remoteGeneratedAt: String? = themePreferences.getLastRemoteGeneratedAt()

            // Try Android's own dedicated edge feed first if configured.
            if (primary != null) {
                onProgress("Syncing Android edge feed…")
                val (etag, _) = themePreferences.getFeedCache(primary)
                try {
                    when (val res = ingestor.syncRemoteCatalog(primary, etag)) {
                        is CatalogSyncResult.NotModified -> {
                            themePreferences.putFeedCache(primary, res.etag ?: etag, res.checkedAt)
                            remoteRespondedFresh = true
                            remoteSummary = ScanSummary(1, 1, 0, 0, IstTime.formatScanTime())
                        }
                        is CatalogSyncResult.Updated -> {
                            themePreferences.putFeedCache(primary, res.etag, res.checkedAt)
                            if (!res.generatedAt.isNullOrBlank()) {
                                remoteGeneratedAt = res.generatedAt
                                themePreferences.setLastRemoteGeneratedAt(res.generatedAt)
                            }
                            remoteRespondedFresh = true
                            remoteSummary = ScanSummary(1, 1, res.seen, res.added, IstTime.formatScanTime())
                        }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w("JobAlertRepository", "Dedicated Android edge feed failed: ${e.message?.take(120)}")
                    lastError = e
                }
            }

            val directFirst = primary == null || remoteSummary == null
            val nowMs = System.currentTimeMillis()
            val lastDirectMs = themePreferences.getLastDirectScanMillis()
            val remoteStale = primary != null && isRemoteFeedStale(remoteGeneratedAt)
            val directAgeMs = if (lastDirectMs > 0L) nowMs - lastDirectMs else Long.MAX_VALUE
            val shouldRunDirect = shouldRunDirectScan(
                allowDirectFallback = allowDirectFallback,
                remoteAvailable = remoteSummary != null,
                remoteStale = remoteStale,
                forceDirect = forceDirect,
                directAgeMs = directAgeMs,
                directFirst = directFirst,
                foregroundPulse = foregroundPulse
            )

            var directSucceeded = false
            if (shouldRunDirect) {
                onProgress("Checking official govt portals & RSS directly…")
                themePreferences.setLastDirectScanMillis(System.currentTimeMillis())
                val directResult = try {
                    ingestor.scanEnabledFeeds(
                        budgetMillis = if (forceDirect || foregroundPulse) MANUAL_DIRECT_BUDGET_MS else BACKGROUND_DIRECT_BUDGET_MS,
                        onProgress = onProgress
                    )
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w("JobAlertRepository", "Direct on-device scan failed: ${e.message?.take(120)}")
                    lastError = lastError ?: e
                    null
                }
                if (directResult != null && directResult.sourcesSucceeded > 0) {
                    directSucceeded = true
                    remoteSummary = ScanSummary(
                        sourcesChecked = (remoteSummary?.sourcesChecked ?: 0) + directResult.sourcesChecked,
                        sourcesSucceeded = (remoteSummary?.sourcesSucceeded ?: 0) + directResult.sourcesSucceeded,
                        itemsSeen = (remoteSummary?.itemsSeen ?: 0) + directResult.itemsSeen,
                        itemsNew = (remoteSummary?.itemsNew ?: 0) + directResult.itemsNew,
                        completedAtIst = IstTime.formatScanTime()
                    )
                }
            }

            // Secondary mirror only when no dedicated Android feed is active AND direct sync did not run/succeed
            // (or fallback cache is stale/unfetched for TLS/DNS-blocked portals).
            val fallbackAgeStale = isRemoteFeedStale(remoteGeneratedAt)
            if (fallback != null && (!remoteRespondedFresh && (!directSucceeded || fallbackAgeStale))) {
                onProgress("Checking backup mirror…")
                val (etag, _) = themePreferences.getFeedCache(fallback)
                try {
                    when (val res = ingestor.syncRemoteCatalog(fallback, etag)) {
                        is CatalogSyncResult.NotModified -> {
                            themePreferences.putFeedCache(fallback, res.etag ?: etag, res.checkedAt)
                            if (remoteSummary == null) {
                                remoteSummary = ScanSummary(1, 1, 0, 0, IstTime.formatScanTime())
                            }
                        }
                        is CatalogSyncResult.Updated -> {
                            themePreferences.putFeedCache(fallback, res.etag, res.checkedAt)
                            if (!res.generatedAt.isNullOrBlank()) {
                                remoteGeneratedAt = res.generatedAt
                                themePreferences.setLastRemoteGeneratedAt(res.generatedAt)
                            }
                            remoteSummary = ScanSummary(
                                sourcesChecked = (remoteSummary?.sourcesChecked ?: 0) + 1,
                                sourcesSucceeded = (remoteSummary?.sourcesSucceeded ?: 0) + 1,
                                itemsSeen = (remoteSummary?.itemsSeen ?: 0) + res.seen,
                                itemsNew = (remoteSummary?.itemsNew ?: 0) + res.added,
                                completedAtIst = IstTime.formatScanTime()
                            )
                        }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w("JobAlertRepository", "Backup mirror sync failed: ${e.message?.take(120)}")
                    lastError = lastError ?: e
                }
            }

            runCatching { dao.pruneScanRuns(); dao.pruneRevisions() }
            val finalSummary = remoteSummary
            if (finalSummary != null) {
                val label = when {
                    directSucceeded && primary == null -> "Direct sync · ${finalSummary.completedAtIst}"
                    directSucceeded -> "Live · ${finalSummary.completedAtIst}"
                    finalSummary.itemsSeen == 0 && finalSummary.itemsNew == 0 -> "Up to date · ${finalSummary.completedAtIst}"
                    else -> "Synced · ${finalSummary.completedAtIst}"
                }
                themePreferences.setLastScanLabel(label)
                return@withLock finalSummary
            }

            throw lastError ?: IOException("No feed URL configured and direct scan unavailable")
        }
    }

    private fun isRemoteFeedStale(generatedAt: String?): Boolean =
        isRemoteTimestampStale(generatedAt, Instant.now())

    // --- Watches & Hybrid Cloud Sync ---
    suspend fun saveWatch(
        familyId: String,
        noticeId: String?,
        noticeTitle: String,
        targetDateIso: String?,
        stageLabel: String?,
        notifyNew: Boolean,
        daysBefore: Int,
        syncToCloudIfSignedIn: Boolean
    ): Pair<WatchEntity, String?> {
        val existingList = dao.getAllWatchesOnce()
        val existing = existingList.firstOrNull {
            if (noticeId != null) it.noticeId == noticeId else (it.familyId == familyId && it.noticeId == null)
        }
        val watchId = existing?.id ?: "w_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        val now = System.currentTimeMillis()
        var watch = WatchEntity(
            id = watchId,
            familyId = familyId,
            noticeId = noticeId,
            noticeTitle = noticeTitle,
            targetDateIso = targetDateIso,
            stageLabel = stageLabel,
            notifyNew = notifyNew,
            daysBefore = daysBefore.coerceIn(0, 90),
            active = true,
            syncedToCloud = false,
            createdAtMillis = existing?.createdAtMillis ?: now,
            updatedAtMillis = now
        )
        dao.upsertWatch(watch)
        val scheduleLabel = reminderScheduler.scheduleForWatch(watch)

        if (syncToCloudIfSignedIn) {
            val res = cloudSync.upsertWatch(watch)
            if (res.isSuccess) {
                watch = watch.copy(syncedToCloud = true)
                dao.upsertWatch(watch)
            }
        }
        return watch to scheduleLabel
    }

    suspend fun toggleWatchActive(watch: WatchEntity, syncToCloudIfSignedIn: Boolean) {
        val updated = watch.copy(
            active = !watch.active,
            updatedAtMillis = System.currentTimeMillis(),
            syncedToCloud = false
        )
        dao.upsertWatch(updated)
        if (updated.active) {
            reminderScheduler.scheduleForWatch(updated)
        } else {
            reminderScheduler.cancelForWatch(updated.id)
        }
        if (syncToCloudIfSignedIn) {
            val res = cloudSync.upsertWatch(updated)
            if (res.isSuccess) {
                dao.upsertWatch(updated.copy(syncedToCloud = true))
            }
        }
    }

    suspend fun deleteWatch(watchId: String, syncToCloudIfSignedIn: Boolean) {
        reminderScheduler.cancelForWatch(watchId)
        dao.deleteWatchById(watchId)
        if (syncToCloudIfSignedIn) {
            cloudSync.deleteWatch(watchId)
        }
    }

    suspend fun mergeCloudWatchesIntoLocal(cloudDocs: List<CloudWatchDoc>) {
        val localMap = dao.getAllWatchesOnce().associateBy { it.id }
        for (doc in cloudDocs) {
            if (doc.id.isBlank()) continue
            val cloudUpdated = doc.updatedAt?.toDate()?.time ?: System.currentTimeMillis()
            val local = localMap[doc.id]
            if (local == null || cloudUpdated >= local.updatedAtMillis) {
                val merged = WatchEntity(
                    id = doc.id,
                    familyId = doc.familyId,
                    noticeId = doc.noticeId,
                    noticeTitle = doc.noticeTitle,
                    targetDateIso = doc.targetDateIso,
                    stageLabel = doc.stageLabel,
                    notifyNew = doc.notifyNew,
                    daysBefore = doc.daysBefore.toInt().coerceIn(0, 90),
                    active = doc.active,
                    syncedToCloud = true,
                    createdAtMillis = doc.createdAt?.toDate()?.time ?: cloudUpdated,
                    updatedAtMillis = cloudUpdated
                )
                dao.upsertWatch(merged)
                if (merged.active) reminderScheduler.scheduleForWatch(merged) else reminderScheduler.cancelForWatch(merged.id)
            }
        }
    }

    suspend fun pushUnsyncedLocalWatchesToCloud(): Result<Int> {
        val unsynced = dao.getAllWatchesOnce().filter { !it.syncedToCloud }
        var syncedCount = 0
        for (w in unsynced) {
            val res = cloudSync.upsertWatch(w)
            if (res.isSuccess) {
                dao.upsertWatch(w.copy(syncedToCloud = true))
                syncedCount++
            } else {
                return Result.failure(res.exceptionOrNull() ?: IllegalStateException("Sync failed"))
            }
        }
        return Result.success(syncedCount)
    }

    // --- Verification Desk Operator Mutations ---
    suspend fun approveNotice(noticeId: String, familyId: String, officialUrl: String) {
        val existing = dao.getNoticeBySlugOrId(noticeId) ?: return
        val nowIso = IstTime.nowIsoUtc()
        val nowIst = "${IstTime.formatHumanDate(IstTime.today())} · ${IstTime.formatScanTime()}"
        val cleanUrl = officialUrl.trim().ifBlank { existing.officialUrl ?: existing.canonicalUrl }

        dao.upsertNotice(
            existing.copy(
                familyId = familyId.ifBlank { existing.familyId },
                status = "verified",
                officialUrl = cleanUrl,
                isSample = false,
                dateConflict = false,
                lastVerifiedAt = nowIso,
                verifiedBy = "human:operator"
            )
        )
        val dates = dao.getDatesForNotice(existing.id)
        for (d in dates) {
            dao.upsertNoticeDate(
                d.copy(
                    confidence = "official",
                    officialUrl = cleanUrl,
                    needsReview = false,
                    verifiedAt = nowIso
                )
            )
        }
        dao.insertRevision(
            RevisionEntity(
                entity = "notice",
                entityId = existing.id,
                noticeId = existing.id,
                familyId = familyId.ifBlank { existing.familyId },
                noticeTitle = existing.title,
                noticeSlug = existing.slug,
                field = "verification",
                oldValue = existing.status,
                newValue = "verified (operator)",
                sourceId = "operator",
                changedAt = nowIst
            )
        )
    }

    suspend fun editNoticeDate(dateId: String, newIsoDate: String, newStage: String, newConfidence: String) {
        val existingDate = dao.getNoticeDateById(dateId) ?: return
        val notice = dao.getNoticeBySlugOrId(existingDate.noticeId) ?: return
        val nowIso = IstTime.nowIsoUtc()
        val nowIst = "${IstTime.formatHumanDate(IstTime.today())} · ${IstTime.formatScanTime()}"

        dao.upsertNoticeDate(
            existingDate.copy(
                eventDate = newIsoDate,
                stage = newStage,
                confidence = newConfidence,
                needsReview = false,
                verifiedAt = if (newConfidence == "official") nowIso else existingDate.verifiedAt
            )
        )
        if (existingDate.eventDate != newIsoDate || existingDate.stage != newStage) {
            dao.insertRevision(
                RevisionEntity(
                    entity = "notice_date",
                    entityId = dateId,
                    noticeId = notice.id,
                    familyId = notice.familyId,
                    noticeTitle = notice.title,
                    noticeSlug = notice.slug,
                    field = StageLabels.stageDisplay(newStage),
                    oldValue = existingDate.eventDate,
                    newValue = newIsoDate,
                    sourceId = "operator",
                    changedAt = nowIst
                )
            )
            dao.upsertNotice(notice.copy(status = "changed", dateConflict = false))
        }
    }

    suspend fun cancelNotice(noticeId: String) {
        val existing = dao.getNoticeBySlugOrId(noticeId) ?: return
        val nowIst = "${IstTime.formatHumanDate(IstTime.today())} · ${IstTime.formatScanTime()}"
        dao.upsertNotice(existing.copy(status = "cancelled", dateConflict = false))
        dao.insertRevision(
            RevisionEntity(
                entity = "notice",
                entityId = existing.id,
                noticeId = existing.id,
                familyId = existing.familyId,
                noticeTitle = existing.title,
                noticeSlug = existing.slug,
                field = "status",
                oldValue = existing.status,
                newValue = "cancelled",
                sourceId = "operator",
                changedAt = nowIst
            )
        )
    }

    suspend fun rejectNotice(noticeId: String) {
        dao.deleteNoticeById(noticeId)
    }

    suspend fun mergeDuplicate(duplicateId: String, targetId: String) {
        if (duplicateId == targetId) return
        dao.mergeDuplicateNotice(duplicateId, targetId)
    }

    suspend fun addManualOfficialNotice(
        familyId: String,
        title: String,
        kind: String,
        officialUrl: String,
        summary: String,
        stage: String,
        eventDateIso: String
    ) {
        val id = UUID.randomUUID().toString()
        val nowIso = IstTime.nowIsoUtc()
        val nowIst = "${IstTime.formatHumanDate(IstTime.today())} · ${IstTime.formatScanTime()}"
        val slug = "${ExamNormalizer.slugify(title)}-${id.take(6)}"
        val cleanUrl = ExamNormalizer.canonicalizeUrl(officialUrl.ifBlank { "https://upsc.gov.in/" })

        val notice = NoticeEntity(
            id = id,
            familyId = familyId,
            slug = slug,
            title = title.trim(),
            kind = kind,
            status = "verified",
            officialUrl = cleanUrl,
            summary = summary.trim().ifBlank { "Manually verified official notice." },
            publishedAt = IstTime.today().toString(),
            firstSeenAt = nowIso,
            lastVerifiedAt = nowIso,
            verifiedBy = "human:operator",
            sourceId = "manual",
            contentHash = ExamNormalizer.contentHash(title),
            canonicalUrl = cleanUrl,
            cycleLabel = IstTime.today().year.toString(),
            papers = null,
            isSample = false,
            dateConflict = false
        )
        dao.upsertNotice(notice)
        dao.insertNoticeSource(NoticeSourceEntity(id, "manual", cleanUrl, nowIso))

        if (IstTime.parseIsoDate(eventDateIso) != null) {
            dao.upsertNoticeDate(
                NoticeDateEntity(
                    id = UUID.randomUUID().toString(),
                    noticeId = id,
                    stage = stage,
                    eventDate = eventDateIso,
                    confidence = "official",
                    sourceId = "manual",
                    officialUrl = cleanUrl,
                    note = "Added via Verification Desk",
                    needsReview = false,
                    verifiedAt = nowIso
                )
            )
        }
        dao.insertRevision(
            RevisionEntity(
                entity = "notice",
                entityId = id,
                noticeId = id,
                familyId = familyId,
                noticeTitle = notice.title,
                noticeSlug = slug,
                field = "manual publish",
                oldValue = null,
                newValue = "verified ($eventDateIso)",
                sourceId = "operator",
                changedAt = nowIst
            )
        )
    }

    private fun parseGatePapers(json: String?): List<GatePaper> {
        if (json.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(json)
            (0 until arr.length()).map { i ->
                val obj = arr.getJSONObject(i)
                GatePaper(obj.getString("code"), obj.getString("name"))
            }
        }.getOrDefault(emptyList())
    }

    companion object {
        private val seedMutex = Mutex()
        private val remoteSyncMutex = Mutex()
        internal const val REMOTE_STALE_MINUTES = 45L
        internal const val DIRECT_SCAN_FOREGROUND_INTERVAL_MS = 5L * 60L * 1000L
        internal const val DIRECT_SCAN_INTERVAL_MS = 60L * 60L * 1000L
        internal const val DIRECT_SCAN_STALE_INTERVAL_MS = 15L * 60L * 1000L
        internal const val DIRECT_SCAN_MANUAL_INTERVAL_MS = 10L * 60L * 1000L
        private const val BACKGROUND_DIRECT_BUDGET_MS = 60_000L
        private const val MANUAL_DIRECT_BUDGET_MS = 90_000L

        internal fun isRemoteTimestampStale(generatedAt: String?, now: Instant): Boolean {
            if (generatedAt.isNullOrBlank()) return true
            val parsed = runCatching { Instant.parse(generatedAt.trim()) }.getOrNull() ?: return true
            return Duration.between(parsed, now).toMinutes() > REMOTE_STALE_MINUTES
        }

        internal fun shouldRunDirectScan(
            allowDirectFallback: Boolean,
            remoteAvailable: Boolean,
            remoteStale: Boolean,
            forceDirect: Boolean,
            directAgeMs: Long,
            directFirst: Boolean = false,
            foregroundPulse: Boolean = false
        ): Boolean = allowDirectFallback && (
            (directFirst && foregroundPulse && directAgeMs >= DIRECT_SCAN_FOREGROUND_INTERVAL_MS) ||
                (directFirst && directAgeMs >= DIRECT_SCAN_STALE_INTERVAL_MS) ||
                (!remoteAvailable && directAgeMs >= DIRECT_SCAN_MANUAL_INTERVAL_MS) ||
                (forceDirect && directAgeMs >= DIRECT_SCAN_FOREGROUND_INTERVAL_MS) ||
                (remoteStale && directAgeMs >= DIRECT_SCAN_STALE_INTERVAL_MS) ||
                directAgeMs >= DIRECT_SCAN_INTERVAL_MS
            )
    }
}
