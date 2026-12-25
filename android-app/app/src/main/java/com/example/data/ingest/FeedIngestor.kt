package com.example.data.ingest

import android.content.Context
import android.util.Xml
import com.example.BuildConfig
import com.example.data.local.JobAlertDao
import com.example.data.model.NoticeDateEntity
import com.example.data.model.NoticeEntity
import com.example.data.model.NoticeSourceEntity
import com.example.data.model.RevisionEntity
import com.example.data.model.ScanRunEntity
import com.example.data.model.SourceEntity
import com.example.notify.IstTime
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.xmlpull.v1.XmlPullParser
import java.io.IOException
import java.io.StringReader
import java.net.URI
import java.time.LocalDate
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID
import java.util.concurrent.TimeUnit

sealed class CatalogSyncResult {
    data class Updated(
        val seen: Int,
        val added: Int,
        val etag: String?,
        val checkedAt: String?,
        val generatedAt: String? = null
    ) : CatalogSyncResult()
    data class NotModified(val etag: String?, val checkedAt: String?) : CatalogSyncResult()
}

data class FeedCandidate(
    val title: String,
    val url: String,
    val publishedAt: LocalDate?,
    val summary: String,
    val categories: List<String>,
    val rawContent: String = "",
    val familyIdOverride: String? = null,
    val kindOverride: String? = null,
    val vacanciesOverride: String? = null,
    val qualificationOverride: String? = null,
    val advtNoOverride: String? = null,
    val locationOverride: String? = null,
    val applicationModeOverride: String? = null,
    val salaryHintOverride: String? = null,
    val ageLimitHintOverride: String? = null,
    val structuredDates: List<ExtractedDate> = emptyList(),
    val preVerifiedOfficial: Boolean = false
)

data class ScanSummary(
    val sourcesChecked: Int,
    val sourcesSucceeded: Int,
    val itemsSeen: Int,
    val itemsNew: Int,
    val completedAtIst: String
)

class FeedIngestor(private val dao: JobAlertDao) {
    private val client: OkHttpClient get() = sharedClient
    private val directClient: OkHttpClient get() = directScanClient

    private data class FetchTask(val source: SourceEntity, val isRss: Boolean)

    private sealed class FetchedSourceResult {
        abstract val source: SourceEntity
        abstract val startedAt: String

        data class NotModified(
            override val source: SourceEntity,
            override val startedAt: String,
            val finishedAt: String
        ) : FetchedSourceResult()

        data class Success(
            override val source: SourceEntity,
            override val startedAt: String,
            val finishedAt: String,
            val httpStatus: Int,
            val etag: String?,
            val lastModified: String?,
            val candidates: List<FeedCandidate>
        ) : FetchedSourceResult()

        data class Error(
            override val source: SourceEntity,
            override val startedAt: String,
            val finishedAt: String,
            val httpStatus: Int?,
            val error: String
        ) : FetchedSourceResult()
    }

    suspend fun purgeNonJobDiscoveryNotices() {
        val reported = dao.getReportedNotices()
        val noisyIds = reported.filter { notice ->
            ExamNormalizer.isNoisePortalTitle(notice.title) ||
                !ExamNormalizer.isRelevantJobOrExam(
                    title = notice.title,
                    summary = notice.summary,
                    categories = emptyList(),
                    classifiedKind = notice.kind
                )
        }.map { it.id }
        if (noisyIds.isNotEmpty()) {
            noisyIds.chunked(200).forEach { batch ->
                dao.deleteNoticesByIds(batch)
            }
        }
        dao.deleteUnverifiedNotificationDates()
        // Scrub any previously stored future publishedAt or UPPSC-style leading expiry-date title prefixes.
        val today = IstTime.today()
        val allNotices = dao.getAllNoticesOnce()
        for (notice in allNotices) {
            val cleanedTitle = ExamNormalizer.stripLeadingDatePrefix(notice.title)
            val parsedPub = notice.publishedAt?.let { runCatching { LocalDate.parse(it.take(10)) }.getOrNull() }
            val safePub = if (parsedPub != null && parsedPub.isAfter(today)) null else notice.publishedAt
            if (cleanedTitle != notice.title || safePub != notice.publishedAt) {
                dao.updateNoticeTitleAndPublishedAt(notice.id, cleanedTitle, safePub)
            }
        }
    }

    /**
     * Ingests the bundled android_feed.json (falling back to legacy news_feed.json) so Android
     * has official notices + verified news immediately on offline first launch.
     */
    suspend fun ingestBundledNewsFeed(context: Context): Pair<Int, Int> = withContext(Dispatchers.IO) {
        val androidFeedRaw = runCatching {
            context.assets.open("android_feed.json").bufferedReader().use { it.readText() }
        }.getOrNull()
        if (!androidFeedRaw.isNullOrBlank()) {
            return@withContext ingestJsonCatalogPayload(
                raw = androidFeedRaw,
                sourceId = "bundled-android-feed",
                sourceName = "Verified Exam Feed",
                sourceUrl = "https://jobdedo.app/android-feed.json",
                requireStrictEnvelope = true
            )
        }
        val legacyRaw = runCatching {
            context.assets.open("news_feed.json").bufferedReader().use { it.readText() }
        }.getOrNull() ?: return@withContext 0 to 0
        ingestJsonCatalogPayload(
            raw = legacyRaw,
            sourceId = "bundled-news-feed",
            sourceName = "Verified Exam Feed",
            sourceUrl = "https://jobdedo.app/news-feed.json",
            requireStrictEnvelope = false
        )
    }

    /**
     * Remote-only conditional GET for android-feed.json / Worker /v1/android-feed.
     * Validates schema and byte cap before ingesting or returning ETag so callers only persist
     * ETags for fully accepted payloads.
     */
    suspend fun syncRemoteCatalog(url: String, ifNoneMatch: String?): CatalogSyncResult =
        withContext(Dispatchers.IO) {
            val startedAt = IstTime.nowIsoUtc()
            val cleanInm = AndroidFeedContract.cleanEtag(ifNoneMatch)
            val reqBuilder = Request.Builder()
                .url(url)
                .header("Accept", "application/json")
                .header("User-Agent", "JobDedo-Android/${BuildConfig.VERSION_NAME}")
            cleanInm?.let { reqBuilder.header("If-None-Match", it) }

            var recordedError = false
            try {
                client.newCall(reqBuilder.build()).execute().use { response ->
                    val code = response.code
                    val finishedAt = IstTime.nowIsoUtc()
                    val responseEtag = AndroidFeedContract.cleanEtag(response.header("ETag"))
                    val checkedAt = AndroidFeedContract.validCheckedAt(response.header("X-JobDedo-Checked-At"))

                    if (code == 304) {
                        dao.insertScanRun(
                            ScanRunEntity(
                                sourceId = "android-feed",
                                startedAt = startedAt,
                                finishedAt = finishedAt,
                                status = "ok",
                                httpStatus = 304,
                                itemsSeen = 0,
                                itemsNew = 0,
                                error = null
                            )
                        )
                        return@withContext CatalogSyncResult.NotModified(
                            etag = responseEtag ?: cleanInm,
                            checkedAt = checkedAt
                        )
                    }
                    if (code !in 200..299) {
                        recordedError = true
                        dao.insertScanRun(
                            ScanRunEntity(
                                sourceId = "android-feed",
                                startedAt = startedAt,
                                finishedAt = finishedAt,
                                status = "error",
                                httpStatus = code,
                                itemsSeen = 0,
                                itemsNew = 0,
                                error = "HTTP $code"
                            )
                        )
                        throw IOException("HTTP $code")
                    }

                    val declaredLength = response.header("Content-Length")?.toLongOrNull() ?: 0L
                    if (declaredLength > AndroidFeedContract.MAX_FEED_BYTES) {
                        throw IOException("Feed response exceeded ${AndroidFeedContract.MAX_FEED_BYTES} bytes")
                    }
                    val bodyStream = response.body?.byteStream()
                        ?: throw IOException("Empty android feed response body")
                    val raw = AndroidFeedContract.readBoundedUtf8(bodyStream, AndroidFeedContract.MAX_FEED_BYTES)

                    // Validate root envelope before ingesting or returning ETag
                    val root = runCatching { org.json.JSONObject(raw) }.getOrNull()
                        ?: throw IOException("invalid android feed")
                    if (root.optInt("schemaVersion", -1) != AndroidFeedContract.SCHEMA_VERSION) {
                        throw IOException("invalid android feed")
                    }
                    val arr = root.optJSONArray("items") ?: throw IOException("invalid android feed")
                    if (arr.length() > AndroidFeedContract.MAX_FEED_ITEMS) {
                        throw IOException("invalid android feed")
                    }

                    val (seen, added) = ingestJsonCatalogPayload(
                        root = root,
                        sourceId = "android-feed",
                        sourceName = "Verified Exam Feed",
                        sourceUrl = url,
                        requireStrictEnvelope = true
                    )
                    dao.insertScanRun(
                        ScanRunEntity(
                            sourceId = "android-feed",
                            startedAt = startedAt,
                            finishedAt = finishedAt,
                            status = if (added > 0) "changed" else "ok",
                            httpStatus = code,
                            itemsSeen = seen,
                            itemsNew = added,
                            error = null
                        )
                    )
                    CatalogSyncResult.Updated(
                        seen = seen,
                        added = added,
                        etag = responseEtag,
                        checkedAt = checkedAt,
                        generatedAt = root.optCleanString("generatedAt")
                    )
                }
            } catch (e: IOException) {
                if (!recordedError) {
                    dao.insertScanRun(
                        ScanRunEntity(
                            sourceId = "android-feed",
                            startedAt = startedAt,
                            finishedAt = IstTime.nowIsoUtc(),
                            status = "error",
                            httpStatus = null,
                            itemsSeen = 0,
                            itemsNew = 0,
                            error = e.message?.take(140) ?: "Feed sync error"
                        )
                    )
                }
                throw e
            }
        }

    suspend fun scanEnabledFeeds(
        budgetMillis: Long = 90_000L,
        onProgress: (String) -> Unit = {}
    ): ScanSummary = withContext(Dispatchers.IO) {
        val scanStartMs = System.currentTimeMillis()
        val deadlineMs = scanStartMs + budgetMillis
        // Purge any legacy noisy Tier-2 rows (Sarkari Yojana, e-KYC, admit cards, results)
        runCatching { purgeNonJobDiscoveryNotices() }

        val rssSources = dao.getEnabledRssSources()
        val htmlPriorityIds = listOf(
            "gate", "ugcnet", "csirnet", "cuet", "ctet", "ibps", "rrb", "uppsc",
            "ongc", "pgcil", "hal", "sebi", "lic", "rbi", "isro", "indian-army",
            "kvs", "sci", "esic", "opsc", "mpsc-mh", "dsssb", "apprenticeshipindia",
            "drdo", "tnpsc", "ukpsc"
        )
        val allSources = dao.getEnabledHtmlSources(htmlPriorityIds)
        val orderedTasks = (
            rssSources.map { FetchTask(it, isRss = true) } +
                allSources.map { FetchTask(it, isRss = false) }
            ).sortedBy { it.source.tier }

        val semaphore = Semaphore(DIRECT_SCAN_CONCURRENCY)
        val fetchedResults = coroutineScope {
            orderedTasks.map { task ->
                async(Dispatchers.IO) {
                    semaphore.withPermit {
                        if (System.currentTimeMillis() >= deadlineMs) return@withPermit null
                        val source = task.source
                        if (task.isRss) {
                            val feedUrl = source.feedUrl ?: return@withPermit null
                            if (!feedUrl.startsWith("https://")) return@withPermit null
                            onProgress("Checking ${source.name}…")
                            fetchRssSource(source, feedUrl)
                        } else {
                            if (!source.homepage.startsWith("https://")) return@withPermit null
                            onProgress("Checking official portal ${source.name}…")
                            fetchHtmlSource(source)
                        }
                    }
                }
            }.awaitAll().filterNotNull()
        }

        var checked = 0
        var succeeded = 0
        var totalSeen = 0
        var totalNew = 0

        for (res in fetchedResults) {
            checked++
            when (res) {
                is FetchedSourceResult.NotModified -> {
                    succeeded++
                    dao.updateSource(
                        res.source.copy(
                            lastSuccessAt = res.finishedAt,
                            lastHttpStatus = 304,
                            lastError = null,
                            failureCount = 0
                        )
                    )
                    dao.insertScanRun(
                        ScanRunEntity(
                            sourceId = res.source.id,
                            startedAt = res.startedAt,
                            finishedAt = res.finishedAt,
                            status = "ok",
                            httpStatus = 304,
                            itemsSeen = 0,
                            itemsNew = 0,
                            error = null
                        )
                    )
                }
                is FetchedSourceResult.Success -> {
                    try {
                        var addedForSource = 0
                        for (c in res.candidates) {
                            if (ingestCandidate(res.source, c)) {
                                addedForSource++
                            }
                        }
                        succeeded++
                        totalSeen += res.candidates.size
                        totalNew += addedForSource

                        dao.updateSource(
                            res.source.copy(
                                etag = res.etag ?: res.source.etag,
                                lastModified = res.lastModified ?: res.source.lastModified,
                                lastSuccessAt = res.finishedAt,
                                lastHttpStatus = res.httpStatus,
                                lastError = null,
                                failureCount = 0,
                                itemsSeenLast = res.candidates.size
                            )
                        )
                        dao.insertScanRun(
                            ScanRunEntity(
                                sourceId = res.source.id,
                                startedAt = res.startedAt,
                                finishedAt = res.finishedAt,
                                status = if (addedForSource > 0) "changed" else "ok",
                                httpStatus = res.httpStatus,
                                itemsSeen = res.candidates.size,
                                itemsNew = addedForSource,
                                error = null
                            )
                        )
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        recordSourceError(
                            res.source,
                            res.startedAt,
                            IstTime.nowIsoUtc(),
                            res.httpStatus,
                            e.message?.take(140) ?: "Ingest error"
                        )
                    }
                }
                is FetchedSourceResult.Error -> {
                    recordSourceError(res.source, res.startedAt, res.finishedAt, res.httpStatus, res.error)
                }
            }
        }

        ScanSummary(
            sourcesChecked = checked,
            sourcesSucceeded = succeeded,
            itemsSeen = totalSeen,
            itemsNew = totalNew,
            completedAtIst = IstTime.formatScanTime()
        )
    }

    private fun fetchRssSource(source: SourceEntity, feedUrl: String): FetchedSourceResult {
        val startedAt = IstTime.nowIsoUtc()
        var responseCode: Int? = null
        return try {
            val reqBuilder = Request.Builder()
                .url(feedUrl)
                .header("User-Agent", "jobalert-android/2.0 (Independent Student Utility)")
                .header("Accept", "application/rss+xml, application/atom+xml, application/xml, text/xml")
            source.etag?.takeIf { it.isNotBlank() }?.let { reqBuilder.header("If-None-Match", it) }
            source.lastModified?.takeIf { it.isNotBlank() }?.let { reqBuilder.header("If-Modified-Since", it) }

            directClient.newCall(reqBuilder.build()).execute().use { response ->
                val code = response.code
                responseCode = code
                val finishedAt = IstTime.nowIsoUtc()
                when {
                    code == 304 -> FetchedSourceResult.NotModified(source, startedAt, finishedAt)
                    response.isSuccessful -> {
                        val stream = response.body?.byteStream()
                            ?: return FetchedSourceResult.Error(source, startedAt, finishedAt, code, "Empty response body")
                        val body = AndroidFeedContract.readBoundedUtf8(stream, 2 * 1024 * 1024)
                        val candidates = parseRssOrAtom(body).take(25)
                        FetchedSourceResult.Success(
                            source = source,
                            startedAt = startedAt,
                            finishedAt = finishedAt,
                            httpStatus = code,
                            etag = response.header("ETag"),
                            lastModified = response.header("Last-Modified"),
                            candidates = candidates
                        )
                    }
                    else -> FetchedSourceResult.Error(source, startedAt, finishedAt, code, "HTTP $code")
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            FetchedSourceResult.Error(
                source = source,
                startedAt = startedAt,
                finishedAt = IstTime.nowIsoUtc(),
                httpStatus = responseCode,
                error = e.message?.take(140) ?: "Network error"
            )
        }
    }

    private fun fetchHtmlSource(source: SourceEntity): FetchedSourceResult {
        val startedAt = IstTime.nowIsoUtc()
        var responseCode: Int? = null
        return try {
            val reqBuilder = Request.Builder()
                .url(source.homepage)
                .header("User-Agent", "jobalert-android/2.0 (Independent Student Utility)")
            source.etag?.takeIf { it.isNotBlank() }?.let { reqBuilder.header("If-None-Match", it) }
            source.lastModified?.takeIf { it.isNotBlank() }?.let { reqBuilder.header("If-Modified-Since", it) }

            directClient.newCall(reqBuilder.build()).execute().use { response ->
                val code = response.code
                responseCode = code
                val finishedAt = IstTime.nowIsoUtc()
                when {
                    code == 304 -> FetchedSourceResult.NotModified(source, startedAt, finishedAt)
                    response.isSuccessful -> {
                        val stream = response.body?.byteStream()
                            ?: return FetchedSourceResult.Error(source, startedAt, finishedAt, code, "Empty response body")
                        val html = AndroidFeedContract.readBoundedUtf8(stream, 2 * 1024 * 1024)
                        val candidates = extractOfficialHtmlNotices(html, source.homepage).take(15)
                        FetchedSourceResult.Success(
                            source = source,
                            startedAt = startedAt,
                            finishedAt = finishedAt,
                            httpStatus = code,
                            etag = response.header("ETag"),
                            lastModified = response.header("Last-Modified"),
                            candidates = candidates
                        )
                    }
                    else -> FetchedSourceResult.Error(source, startedAt, finishedAt, code, "HTTP $code")
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            FetchedSourceResult.Error(
                source = source,
                startedAt = startedAt,
                finishedAt = IstTime.nowIsoUtc(),
                httpStatus = responseCode,
                error = e.message?.take(120) ?: "Portal unreachable"
            )
        }
    }

    private suspend fun ingestJsonCatalogPayload(
        raw: String,
        sourceId: String,
        sourceName: String,
        sourceUrl: String,
        requireStrictEnvelope: Boolean = false
    ): Pair<Int, Int> {
        val root = runCatching { org.json.JSONObject(raw) }.getOrNull() ?: return 0 to 0
        return ingestJsonCatalogPayload(
            root = root,
            sourceId = sourceId,
            sourceName = sourceName,
            sourceUrl = sourceUrl,
            requireStrictEnvelope = requireStrictEnvelope
        )
    }

    private suspend fun ingestJsonCatalogPayload(
        root: org.json.JSONObject,
        sourceId: String,
        sourceName: String,
        sourceUrl: String,
        requireStrictEnvelope: Boolean = false
    ): Pair<Int, Int> {
        if (requireStrictEnvelope && root.optInt("schemaVersion", -1) != AndroidFeedContract.SCHEMA_VERSION) {
            throw IOException("invalid android feed")
        }
        val arr = if (requireStrictEnvelope) {
            root.optJSONArray("items") ?: throw IOException("invalid android feed")
        } else {
            root.optJSONArray("items") ?: root.optJSONArray("events") ?: return 0 to 0
        }
        if (requireStrictEnvelope && arr.length() > AndroidFeedContract.MAX_FEED_ITEMS) {
            throw IOException("invalid android feed")
        }
        val pseudoSource = SourceEntity(
            id = sourceId,
            name = sourceName,
            homepage = sourceUrl,
            feedUrl = sourceUrl,
            kind = "official",
            tier = 1,
            parser = "json-api",
            cadence = "6h",
            enabled = true,
            officialDomains = ALL_OFFICIAL_DOMAINS_CSV,
            notes = "Verified static JSON feed"
        )
        val validFamilies = dao.getAllFamilyIds().toSet()
        var added = 0
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val verificationStatus = obj.optCleanString("verificationStatus")
                ?: obj.optCleanString("verification_status")
            if (AndroidFeedContract.isHeldStatus(verificationStatus)) continue

            val title = obj.optCleanString("title") ?: continue
            val link = obj.optCleanString("official_url")
                ?: obj.optCleanString("officialUrl")
                ?: obj.optCleanString("url")
                ?: continue
            if (!AndroidFeedContract.isSafeHttpUrl(link)) continue

            val itemType = obj.optCleanString("item_type")
            val conductingBody = obj.optCleanString("conductingBody")
            val category = obj.optCleanString("category")
            val evidence = obj.optCleanString("googleEvidenceTitle")
            val summary = obj.optCleanString("summary") ?: buildString {
                if (!conductingBody.isNullOrBlank()) append(conductingBody)
                if (!category.isNullOrBlank()) {
                    if (isNotEmpty()) append(" · ")
                    append(category)
                }
                if (!verificationStatus.isNullOrBlank()) {
                    if (isNotEmpty()) append(" · ")
                    append(verificationStatus.replace('_', ' '))
                }
                if (!evidence.isNullOrBlank()) {
                    if (isNotEmpty()) append(" — ")
                    append(evidence)
                }
            }
            val pubRaw = obj.optCleanString("published_at")
                ?: obj.optCleanString("publishedAt")
                ?: obj.optCleanString("checkedAt")
                ?: ""
            val pub = parseFeedDate(pubRaw)
            val familyId = obj.optCleanString("family_id") ?: obj.optCleanString("familyId")
            val rawWireKind = obj.optCleanString("kind")
            val kind = if (rawWireKind != null) {
                AndroidFeedContract.mapWireKind(rawWireKind)
            } else if (itemType == "official_notice") {
                null
            } else {
                when {
                    category.equals("Notification", ignoreCase = true) -> "job"
                    !category.isNullOrBlank() -> "exam"
                    else -> null
                }
            }
            val vacancies = obj.optCleanString("vacancies")
            val qualification = obj.optCleanString("qualification")
            val advtNo = obj.optCleanString("advt_no")
            val location = obj.optCleanString("location")
            val applicationMode = obj.optCleanString("application_mode")
            val salaryHint = obj.optCleanString("salary_hint")
            val ageLimitHint = obj.optCleanString("age_limit_hint")

            val parsedDates = mutableListOf<ExtractedDate>()
            val datesArr = obj.optJSONArray("dates")
            if (datesArr != null) {
                for (j in 0 until datesArr.length()) {
                    val dObj = datesArr.optJSONObject(j) ?: continue
                    val stage = dObj.optCleanString("stage") ?: continue
                    val rawDate = dObj.optCleanString("event_date") ?: dObj.optCleanString("date") ?: continue
                    val eventDate = parseFeedDate(rawDate) ?: continue
                    val conf = AndroidFeedContract.normalizeConfidence(dObj.optCleanString("confidence"))
                    val note = dObj.optCleanString("note")
                    parsedDates += ExtractedDate(
                        stage = stage,
                        eventDate = eventDate,
                        note = note,
                        needsReview = conf != "official",
                        confidence = conf
                    )
                }
            }

            val isPreVerified = AndroidFeedContract.isPreVerifiedStatus(verificationStatus)

            val candidate = FeedCandidate(
                title = title,
                url = link,
                publishedAt = pub,
                summary = summary,
                categories = listOfNotNull(category),
                familyIdOverride = familyId,
                kindOverride = kind,
                vacanciesOverride = vacancies,
                qualificationOverride = qualification,
                advtNoOverride = advtNo,
                locationOverride = location,
                applicationModeOverride = applicationMode,
                salaryHintOverride = salaryHint,
                ageLimitHintOverride = ageLimitHint,
                structuredDates = parsedDates,
                preVerifiedOfficial = isPreVerified
            )
            val itemSourceId = obj.optCleanString("source_id")
                ?: obj.optCleanString("sourceId")
                ?: sourceId
            val itemSource = if (itemSourceId == sourceId) pseudoSource else pseudoSource.copy(id = itemSourceId)
            if (runCatching { ingestCandidate(itemSource, candidate, validFamilies) }.getOrDefault(false)) {
                added++
            }
        }
        return arr.length() to added
    }

    private fun org.json.JSONObject.optCleanString(key: String): String? =
        if (!has(key) || isNull(key)) {
            null
        } else {
            optString(key).trim().takeIf { it.isNotEmpty() && !it.equals("null", ignoreCase = true) }
        }

    private fun extractOfficialHtmlNotices(html: String, baseUrl: String): List<FeedCandidate> {
        // Strip navigation, header, footer, script, and style chrome before extracting notice links
        val cleanedHtml = BOILERPLATE_BLOCK_RE.replace(html, " ")
        val anchorRegex = Regex("""<a\s+[^>]*href=["']([^"'#]+)["'][^>]*>(.*?)</a>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
        val examKeywords = listOf("notification", "admit card", "result", "answer key", "schedule", "recruitment", "advt", "corrigendum", "scorecard", "vacancy", "vacancies")
        val blockedLinkText = listOf("login", "sign up", "privacy", "terms", "contact us", "about us", "sitemap", "feedback", "rti", "skip to main")
        val results = mutableListOf<FeedCandidate>()
        val seen = mutableSetOf<String>()

        for (m in anchorRegex.findAll(cleanedHtml)) {
            val rawHref = m.groupValues[1].trim()
            val text = ExamNormalizer.cleanText(m.groupValues[2], 160)
            if (text.length < 18) continue
            val lower = text.lowercase(Locale.ROOT)
            if (blockedLinkText.any { lower.contains(it) }) continue
            if (examKeywords.none { lower.contains(it) }) continue
            val resolved = runCatching {
                URI(baseUrl).resolve(rawHref).toString()
            }.getOrNull() ?: continue
            if (!AndroidFeedContract.isSafeHttpUrl(resolved)) continue
            if (seen.add("$resolved|$lower")) {
                results += FeedCandidate(
                    title = text,
                    url = resolved,
                    publishedAt = null,
                    summary = "Detected directly on official portal.",
                    categories = emptyList()
                )
            }
        }
        return results
    }

    private suspend fun recordSourceError(
        source: SourceEntity,
        startedAt: String,
        finishedAt: String,
        httpStatus: Int?,
        error: String
    ) {
        dao.updateSource(
            source.copy(
                lastHttpStatus = httpStatus,
                lastError = error,
                failureCount = source.failureCount + 1
            )
        )
        dao.insertScanRun(
            ScanRunEntity(
                sourceId = source.id,
                startedAt = startedAt,
                finishedAt = finishedAt,
                status = "error",
                httpStatus = httpStatus,
                itemsSeen = 0,
                itemsNew = 0,
                error = error
            )
        )
    }

    private suspend fun ingestCandidate(
        source: SourceEntity,
        candidate: FeedCandidate,
        validFamilies: Set<String>? = null
    ): Boolean {
        val cleanTitle = ExamNormalizer.stripLeadingDatePrefix(ExamNormalizer.cleanText(candidate.title, 180))
        if (cleanTitle.length < 6 || candidate.url.isBlank()) return false
        if (ExamNormalizer.isNoisePortalTitle(cleanTitle)) return false

        val rawFullHtml = buildString {
            append(candidate.summary)
            if (candidate.rawContent.isNotBlank()) {
                append(' ')
                append(candidate.rawContent)
            }
        }
        val cleanFullText = ExamNormalizer.cleanText(rawFullHtml, 4000)
        val cleanSummary = ExamNormalizer.cleanText(
            candidate.summary.ifBlank { candidate.rawContent },
            280
        )
        val canonicalUrl = ExamNormalizer.canonicalizeUrl(candidate.url)
        val kind = candidate.kindOverride ?: ExamNormalizer.classifyKind(cleanTitle, candidate.categories)
        val isOfficialSource = source.kind == "official" &&
            ExamNormalizer.urlMatchesOfficialDomains(canonicalUrl, source.officialDomains)

        // Tier-2 Discovery Firewall: strictly block Sarkari Yojana, e-KYC, school admissions, admit cards & results
        if (!isOfficialSource && !candidate.preVerifiedOfficial &&
            !ExamNormalizer.isRelevantJobOrExam(cleanTitle, cleanFullText, candidate.categories, kind)
        ) {
            return false
        }

        val (detectedFamilyId, paperTag) = ExamNormalizer.identifyFamilyAndPaper(cleanTitle, source.id)
        val rawFamilyId = candidate.familyIdOverride ?: detectedFamilyId
        val familyId = if (validFamilies != null && rawFamilyId !in validFamilies) {
            if ("unmatched" in validFamilies) "unmatched" else return false
        } else {
            rawFamilyId
        }

        // Check URL or Jaro-Winkler fuzzy match within the same family.
        // Avoid collapsing distinct notices that share a generic conducting-body homepage URL.
        val rawByUrl = dao.findNoticeByCanonicalUrl(canonicalUrl)
        val existingByUrl = rawByUrl?.takeIf { prev ->
            !isShallowPortalUrl(canonicalUrl) || ExamNormalizer.titleSimilarity(prev.title, cleanTitle) >= 0.72
        }
        val existing = existingByUrl ?: dao.getRecentNoticesForFamily(familyId).firstOrNull { prev ->
            ExamNormalizer.titleSimilarity(prev.title, cleanTitle) >= 0.92
        }

        val combinedText = "$cleanTitle. $cleanFullText"
        val extractedDates = candidate.structuredDates.ifEmpty {
            ExamNormalizer.extractDatesAndStages(combinedText, candidate.publishedAt)
        }
        val extractedOfficialUrl = if (isOfficialSource) {
            canonicalUrl
        } else {
            ExamNormalizer.extractOfficialPortalUrl(rawFullHtml)
        }
        val confidence = if (isOfficialSource) "official" else "reported"
        val nowIso = IstTime.nowIsoUtc()
        val nowIst = "${IstTime.formatHumanDate(IstTime.today())} · ${IstTime.formatScanTime()}"

        if (existing != null) {
            dao.insertNoticeSource(NoticeSourceEntity(existing.id, source.id, canonicalUrl, nowIso))
            val existingDates = dao.getDatesForNotice(existing.id)
            var dateChanged = false
            var conflictFound = existing.dateConflict

            for (ed in extractedDates) {
                val iso = ed.eventDate.toString()
                val dateConfidence = ed.confidence ?: confidence
                val dateNeedsReview = ed.needsReview || dateConfidence != "official" || !isOfficialSource
                val dateVerifiedAt = if (isOfficialSource && dateConfidence == "official") nowIso else null
                val sameStage = existingDates.firstOrNull { it.stage == ed.stage }
                if (sameStage == null) {
                    dao.upsertNoticeDate(
                        NoticeDateEntity(
                            id = UUID.randomUUID().toString(),
                            noticeId = existing.id,
                            stage = ed.stage,
                            eventDate = iso,
                            confidence = dateConfidence,
                            sourceId = source.id,
                            officialUrl = if (isOfficialSource) canonicalUrl else existing.officialUrl,
                            note = ed.note,
                            needsReview = dateNeedsReview,
                            verifiedAt = dateVerifiedAt
                        )
                    )
                } else if (sameStage.eventDate != iso) {
                    if (isOfficialSource) {
                        dao.upsertNoticeDate(
                            sameStage.copy(
                                eventDate = iso,
                                confidence = dateConfidence,
                                sourceId = source.id,
                                officialUrl = canonicalUrl,
                                note = ed.note ?: sameStage.note,
                                needsReview = dateNeedsReview,
                                verifiedAt = dateVerifiedAt
                            )
                        )
                        dao.insertRevision(
                            RevisionEntity(
                                entity = "notice_date",
                                entityId = sameStage.id,
                                noticeId = existing.id,
                                familyId = existing.familyId,
                                noticeTitle = existing.title,
                                noticeSlug = existing.slug,
                                field = ed.stage,
                                oldValue = sameStage.eventDate,
                                newValue = iso,
                                sourceId = source.id,
                                changedAt = nowIst
                            )
                        )
                        dateChanged = true
                    } else {
                        conflictFound = true
                        if (!existing.dateConflict) {
                            dao.insertRevision(
                                RevisionEntity(
                                    entity = "notice_date",
                                    entityId = sameStage.id,
                                    noticeId = existing.id,
                                    familyId = existing.familyId,
                                    noticeTitle = existing.title,
                                    noticeSlug = existing.slug,
                                    field = "${ed.stage} (reported conflict)",
                                    oldValue = sameStage.eventDate,
                                    newValue = iso,
                                    sourceId = source.id,
                                    changedAt = nowIst
                                )
                            )
                        }
                    }
                } else if (isOfficialSource && dateConfidence == "official" && sameStage.confidence != "official") {
                    dao.upsertNoticeDate(
                        sameStage.copy(confidence = "official", verifiedAt = nowIso, needsReview = false)
                    )
                }
            }

            val upgradedStatus = when {
                dateChanged -> "changed"
                isOfficialSource && existing.status == "reported" -> "verified"
                else -> existing.status
            }
            val enrichedMeta = ExamNormalizer.extractJobMetadata(cleanTitle, cleanFullText, candidate.categories, source.id)
            val resolvedOfficialUrl = when {
                isOfficialSource -> canonicalUrl
                !existing.officialUrl.isNullOrBlank() -> existing.officialUrl
                else -> extractedOfficialUrl
            }
            val resolvedMode = existing.applicationMode ?: enrichedMeta.applicationMode
            val resolvedSalary = existing.salaryHint ?: enrichedMeta.salaryHint
            val resolvedAge = existing.ageLimitHint ?: enrichedMeta.ageLimitHint
            val enrichedChanged = resolvedOfficialUrl != existing.officialUrl ||
                resolvedMode != existing.applicationMode ||
                resolvedSalary != existing.salaryHint ||
                resolvedAge != existing.ageLimitHint

            if (upgradedStatus != existing.status || conflictFound != existing.dateConflict || enrichedChanged) {
                dao.upsertNotice(
                    existing.copy(
                        status = upgradedStatus,
                        officialUrl = resolvedOfficialUrl,
                        lastVerifiedAt = if (isOfficialSource) nowIso else existing.lastVerifiedAt,
                        verifiedBy = if (isOfficialSource) "auto:official" else existing.verifiedBy,
                        dateConflict = conflictFound,
                        applicationMode = resolvedMode,
                        salaryHint = resolvedSalary,
                        ageLimitHint = resolvedAge
                    )
                )
            }
            return false
        }

        // Brand-new notice
        val noticeId = UUID.randomUUID().toString()
        val slugBase = ExamNormalizer.slugify(cleanTitle)
        val slug = "$slugBase-${noticeId.take(6)}"
        val status = if (isOfficialSource && (extractedDates.isNotEmpty() || candidate.preVerifiedOfficial)) "verified" else "reported"
        val yearLabel = (candidate.publishedAt?.year ?: IstTime.today().year).toString()

        val meta = ExamNormalizer.extractJobMetadata(cleanTitle, cleanFullText, candidate.categories, source.id)

        val notice = NoticeEntity(
            id = noticeId,
            familyId = familyId,
            slug = slug,
            title = cleanTitle,
            kind = kind,
            status = status,
            officialUrl = extractedOfficialUrl,
            summary = cleanSummary.ifBlank { "Discovered from ${source.name}. Verify directly on the official conducting body portal." },
            publishedAt = candidate.publishedAt?.toString() ?: IstTime.today().toString(),
            firstSeenAt = nowIso,
            lastVerifiedAt = if (status == "verified") nowIso else null,
            verifiedBy = if (status == "verified") "auto:official" else null,
            sourceId = source.id,
            contentHash = ExamNormalizer.contentHash("$cleanTitle|$cleanSummary"),
            canonicalUrl = canonicalUrl,
            cycleLabel = yearLabel,
            papers = paperTag,
            isSample = false,
            dateConflict = false,
            sector = meta.sector,
            stateCode = meta.stateCode,
            vacancies = candidate.vacanciesOverride ?: meta.vacancies,
            qualification = candidate.qualificationOverride ?: meta.qualification,
            advtNo = candidate.advtNoOverride ?: meta.advtNo,
            location = candidate.locationOverride ?: meta.stateCode?.let { com.example.data.model.SectorTaxonomy.stateName(it) },
            applicationMode = candidate.applicationModeOverride ?: meta.applicationMode,
            salaryHint = candidate.salaryHintOverride ?: meta.salaryHint,
            ageLimitHint = candidate.ageLimitHintOverride ?: meta.ageLimitHint
        )
        dao.upsertNotice(notice)
        dao.insertNoticeSource(NoticeSourceEntity(noticeId, source.id, canonicalUrl, nowIso))

        for (ed in extractedDates) {
            val dateConfidence = ed.confidence ?: confidence
            val dateNeedsReview = ed.needsReview || dateConfidence != "official" || !isOfficialSource
            val dateVerifiedAt = if (isOfficialSource && dateConfidence == "official") nowIso else null
            dao.upsertNoticeDate(
                NoticeDateEntity(
                    id = UUID.randomUUID().toString(),
                    noticeId = noticeId,
                    stage = ed.stage,
                    eventDate = ed.eventDate.toString(),
                    confidence = dateConfidence,
                    sourceId = source.id,
                    officialUrl = if (isOfficialSource) canonicalUrl else null,
                    note = ed.note,
                    needsReview = dateNeedsReview,
                    verifiedAt = dateVerifiedAt
                )
            )
        }
        return true
    }

    private fun parseRssOrAtom(xml: String): List<FeedCandidate> {
        if (xml.isBlank()) return emptyList()
        val results = mutableListOf<FeedCandidate>()
        val parser = Xml.newPullParser()
        parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
        parser.setInput(StringReader(xml))

        var inItem = false
        var title = ""
        var link = ""
        var desc = ""
        var fullContent = ""
        var pubDate = ""
        val categories = mutableListOf<String>()

        var eventType = parser.eventType
        while (eventType != XmlPullParser.END_DOCUMENT) {
            when (eventType) {
                XmlPullParser.START_TAG -> {
                    val tag = parser.name.lowercase(Locale.ROOT)
                    when (tag) {
                        "item", "entry" -> {
                            inItem = true
                            title = ""
                            link = ""
                            desc = ""
                            fullContent = ""
                            pubDate = ""
                            categories.clear()
                        }
                        "title" -> if (inItem) title = safeNextText(parser)
                        "link" -> if (inItem) {
                            val rel = parser.getAttributeValue(null, "rel").orEmpty()
                            val href = parser.getAttributeValue(null, "href")
                            val text = safeNextText(parser)
                            val chosen = (href ?: text).trim()
                            val isAlternate = rel.isBlank() || rel.equals("alternate", ignoreCase = true)
                            if (chosen.isNotBlank() && (link.isBlank() || isAlternate)) link = chosen
                        }
                        "description", "summary" -> if (inItem && desc.isBlank()) {
                            desc = safeNextText(parser)
                        }
                        "content", "content:encoded" -> if (inItem && fullContent.isBlank()) {
                            fullContent = safeNextText(parser)
                        }
                        "pubdate", "published", "updated", "dc:date" -> if (inItem && pubDate.isBlank()) {
                            pubDate = safeNextText(parser)
                        }
                        "category" -> if (inItem) {
                            val term = parser.getAttributeValue(null, "term")
                            val text = safeNextText(parser)
                            val cat = (term ?: text).trim()
                            if (cat.isNotBlank()) categories += cat
                        }
                    }
                }
                XmlPullParser.END_TAG -> {
                    val tag = parser.name.lowercase(Locale.ROOT)
                    if ((tag == "item" || tag == "entry") && inItem) {
                        inItem = false
                        if (title.isNotBlank() && link.isNotBlank()) {
                            results += FeedCandidate(
                                title = title,
                                url = link,
                                publishedAt = parseFeedDate(pubDate),
                                summary = desc.ifBlank { fullContent },
                                categories = categories.toList(),
                                rawContent = fullContent
                            )
                        }
                    }
                }
            }
            eventType = parser.next()
        }
        return results
    }

    private fun safeNextText(parser: XmlPullParser): String =
        runCatching { parser.nextText() }.getOrDefault("")

    private fun parseFeedDate(raw: String): LocalDate? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        val parsed = runCatching { ZonedDateTime.parse(trimmed, DateTimeFormatter.RFC_1123_DATE_TIME).toLocalDate() }.getOrNull()
            ?: runCatching { ZonedDateTime.parse(trimmed, DateTimeFormatter.ISO_DATE_TIME).toLocalDate() }.getOrNull()
            ?: runCatching { LocalDate.parse(trimmed.take(10)) }.getOrNull()
            ?: runCatching {
                val datePart = trimmed.substringBefore(",").trim()
                LocalDate.parse(datePart, IST_HUMAN_DATE_FMT)
            }.getOrNull()
        // Never accept a future publication date (e.g. expiry/"Visible upto" misread as release date).
        return parsed?.takeIf { !it.isAfter(IstTime.today()) }
    }

    private fun isShallowPortalUrl(canonicalUrl: String): Boolean = runCatching {
        val uri = URI(canonicalUrl)
        val path = uri.rawPath.orEmpty().trim('/')
        uri.rawQuery.isNullOrBlank() && (
            path.isEmpty() ||
                path.equals("careers", ignoreCase = true) ||
                path.equals("careers.html", ignoreCase = true) ||
                path.equals("web/careers", ignoreCase = true) ||
                path.equals("web/careers/current-openings", ignoreCase = true) ||
                path.equals("en/careers/recruitment", ignoreCase = true)
            )
    }.getOrDefault(false)

    companion object {
        private val sharedClient: OkHttpClient by lazy {
            OkHttpClient.Builder()
                .connectTimeout(10, TimeUnit.SECONDS)
                .readTimeout(15, TimeUnit.SECONDS)
                .callTimeout(20, TimeUnit.SECONDS)
                .followRedirects(true)
                .build()
        }

        private val directScanClient: OkHttpClient by lazy {
            sharedClient.newBuilder()
                .connectTimeout(8, TimeUnit.SECONDS)
                .readTimeout(10, TimeUnit.SECONDS)
                .callTimeout(12, TimeUnit.SECONDS)
                .build()
        }

        private const val DIRECT_SCAN_CONCURRENCY = 4

        private val IST_HUMAN_DATE_FMT: DateTimeFormatter =
            DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH)

        private val BOILERPLATE_BLOCK_RE = Regex(
            """<(script|style|nav|header|footer|aside|noscript)\b[^>]*>.*?</\1>""",
            setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
        )

        private const val ALL_OFFICIAL_DOMAINS_CSV =
            "gov.in,nic.in,ac.in,res.in,edu.in,org.in,ibps.in,rbi.org.in,sbi.bank.in,sbi.co.in,bank.sbi," +
                "nbe.edu.in,natboard.edu.in,licindia.in,nabard.org,cdac.in,ongcindia.com,iocl.com," +
                "ntpc.co.in,bhel.in,powergrid.in,bel-india.in,hal-india.co.in,gailonline.com," +
                "coalindia.in,sailcareers.com,nhpcindia.com,delhimetrorail.com,aai.aero," +
                "newindia.co.in,sidbi.in,uiic.co.in"
    }
}
