package com.example.data.model

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "organisations",
    indices = [Index(value = ["sector", "stateCode"])]
)
data class OrganisationEntity(
    @PrimaryKey val id: String,
    val name: String,
    val abbreviation: String,
    val homepage: String,
    val kind: String, // central | state | psu | defence | aggregator | private
    val sector: String = "central", // central | state | psu | banking | railway | police_defence | teaching | engineering | medical | law_judiciary | private | aggregator
    val stateCode: String? = null
)

@Entity(
    tableName = "exam_families",
    foreignKeys = [
        ForeignKey(
            entity = OrganisationEntity::class,
            parentColumns = ["id"],
            childColumns = ["orgId"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [
        Index("orgId"),
        Index(value = ["slug"], unique = true),
        Index(value = ["sector", "active"]),
        Index(value = ["stateCode", "active"])
    ]
)
data class ExamFamilyEntity(
    @PrimaryKey val id: String,
    val slug: String,
    val name: String,
    val orgId: String,
    val category: String, // exam | job | both
    val description: String,
    val papersJson: String? = null,
    val active: Boolean = true,
    val sector: String = "central",
    val stateCode: String? = null,
    val qualificationLevel: String? = null
)

@Entity(
    tableName = "notices",
    foreignKeys = [
        ForeignKey(
            entity = ExamFamilyEntity::class,
            parentColumns = ["id"],
            childColumns = ["familyId"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [
        Index("familyId"),
        Index(value = ["slug"], unique = true),
        Index(value = ["sector", "status"]),
        Index(value = ["stateCode", "status"])
    ]
)
data class NoticeEntity(
    @PrimaryKey val id: String,
    val familyId: String,
    val slug: String,
    val title: String,
    val kind: String, // job | exam | admit_card | answer_key | result | corrigendum
    val status: String, // reported | verified | changed | cancelled
    val officialUrl: String?,
    val summary: String,
    val publishedAt: String?, // YYYY-MM-DD
    val firstSeenAt: String, // RFC3339 UTC
    val lastVerifiedAt: String?,
    val verifiedBy: String?,
    val sourceId: String,
    val contentHash: String,
    val canonicalUrl: String,
    val cycleLabel: String,
    val papers: String?, // comma-separated paper codes e.g. "XH,CS,M.Tech"
    val isSample: Boolean = false,
    val dateConflict: Boolean = false,
    val sector: String? = null,
    val stateCode: String? = null,
    val vacancies: String? = null,
    val qualification: String? = null,
    val advtNo: String? = null,
    val location: String? = null,
    val applicationMode: String? = null, // online | offline | walkin
    val salaryHint: String? = null,
    val ageLimitHint: String? = null
)

@Entity(
    tableName = "notice_dates",
    foreignKeys = [
        ForeignKey(
            entity = NoticeEntity::class,
            parentColumns = ["id"],
            childColumns = ["noticeId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("noticeId"), Index(value = ["noticeId", "stage", "eventDate"], unique = true)]
)
data class NoticeDateEntity(
    @PrimaryKey val id: String,
    val noticeId: String,
    val stage: String,
    val eventDate: String, // YYYY-MM-DD
    val precision: String = "day", // day | month | year
    val confidence: String, // official | reported | expected
    val sourceId: String,
    val officialUrl: String?,
    val note: String?,
    val needsReview: Boolean = false,
    val verifiedAt: String? = null
)

@Entity(
    tableName = "notice_sources",
    primaryKeys = ["noticeId", "sourceId", "url"],
    foreignKeys = [
        ForeignKey(
            entity = NoticeEntity::class,
            parentColumns = ["id"],
            childColumns = ["noticeId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("noticeId")]
)
data class NoticeSourceEntity(
    val noticeId: String,
    val sourceId: String,
    val url: String,
    val seenAt: String
)

@Entity(tableName = "revisions", indices = [Index("entityId")])
data class RevisionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val entity: String, // notice | notice_date
    val entityId: String,
    val noticeId: String,
    val familyId: String,
    val noticeTitle: String,
    val noticeSlug: String,
    val field: String,
    val oldValue: String?,
    val newValue: String?,
    val sourceId: String,
    val changedAt: String
)

@Entity(tableName = "sources")
data class SourceEntity(
    @PrimaryKey val id: String,
    val name: String,
    val homepage: String,
    val feedUrl: String?,
    val kind: String, // official | aggregator
    val tier: Int, // 1 = official, 2 = discovery
    val parser: String, // rss | html-list | ssc-api | json-api
    val cadence: String,
    val enabled: Boolean,
    val officialDomains: String, // comma-separated
    val notes: String,
    val etag: String? = null,
    val lastModified: String? = null,
    val lastSuccessAt: String? = null,
    val lastHttpStatus: Int? = null,
    val lastError: String? = null,
    val failureCount: Int = 0,
    val itemsSeenLast: Int = 0
)

@Entity(tableName = "scan_runs", indices = [Index("sourceId")])
data class ScanRunEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sourceId: String,
    val startedAt: String,
    val finishedAt: String,
    val status: String, // ok | changed | error | skipped
    val httpStatus: Int?,
    val itemsSeen: Int,
    val itemsNew: Int,
    val error: String?
)

@Entity(tableName = "watches", indices = [Index("familyId"), Index("noticeId")])
data class WatchEntity(
    @PrimaryKey val id: String,
    val familyId: String,
    val noticeId: String?,
    val noticeTitle: String,
    val targetDateIso: String?,
    val stageLabel: String?,
    val notifyNew: Boolean = true,
    val daysBefore: Int = 10,
    val active: Boolean = true,
    val syncedToCloud: Boolean = false,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis()
)

@Entity(tableName = "ai_brief_cache")
data class AiBriefCacheEntity(
    @PrimaryKey val cacheKey: String,
    val familyId: String,
    val examTitle: String,
    val eligibilityVerdict: String,
    val hiddenTrapsJson: String,
    val multiExamLeverage: String,
    val sprintPhasesJson: String,
    val modelUsed: String,
    val generatedAtLabel: String,
    val createdAtMillis: Long = System.currentTimeMillis()
)

@Entity(tableName = "ai_cycle_forecast_cache")
data class AiCycleForecastCacheEntity(
    @PrimaryKey val cacheKey: String,
    val familyId: String,
    val examName: String,
    val lastNotificationSummary: String,
    val typicalReleaseMonths: String,
    val cycleFrequency: String,
    val nextExpectedWindow: String,
    val nextExpectedDateIso: String,
    val historicalNotesJson: String,
    val officialPortalHint: String,
    val modelUsed: String,
    val generatedAtLabel: String,
    val createdAtMillis: Long = System.currentTimeMillis()
)

// --- Domain & UI Projection Models ---

data class GatePaper(val code: String, val name: String)

data class DeadlineRowUi(
    val dateId: String,
    val noticeId: String,
    val slug: String,
    val familyId: String,
    val familyName: String,
    val title: String,
    val orgAbbr: String,
    val sector: String = "central",
    val stateCode: String?,
    val kind: String,
    val stage: String,
    val stageLabel: String,
    val eventDateIso: String,
    val eventDateHuman: String,
    val daysLeft: Int,
    val confidence: String,
    val isSample: Boolean,
    val sourceDomain: String,
    val officialUrl: String,
    val note: String,
    val vacancies: String? = null,
    val qualification: String? = null,
    val advtNo: String? = null,
    val location: String? = null,
    val applicationMode: String? = null,
    val salaryHint: String? = null,
    val ageLimitHint: String? = null,
    val pickedDaysBefore: Int? = null
)

data class NoticeListItemUi(
    val noticeId: String,
    val slug: String,
    val familyId: String,
    val familyName: String,
    val title: String,
    val orgAbbr: String,
    val sector: String = "central",
    val stateCode: String? = null,
    val kind: String,
    val kindLabel: String,
    val status: String,
    val isSample: Boolean,
    val sourceDomain: String,
    val publishedAt: String?,
    val officialUrl: String,
    val vacancies: String? = null,
    val qualification: String? = null,
    val advtNo: String? = null,
    val location: String? = null,
    val applicationMode: String? = null,
    val salaryHint: String? = null,
    val ageLimitHint: String? = null
)

data class TickerItemUi(
    val noticeSlug: String,
    val noticeTitle: String,
    val summaryLine: String
)

data class ExamHubUi(
    val family: ExamFamilyEntity,
    val org: OrganisationEntity,
    val papers: List<GatePaper>,
    val currentNotices: List<NoticeWithDatesUi>,
    val previousCycles: List<NoticeWithDatesUi>,
    val revisions: List<RevisionEntity>,
    val relatedFamilies: List<FamilySummaryUi>,
    val isWatched: Boolean
)

data class NoticeWithDatesUi(
    val notice: NoticeEntity,
    val dates: List<NoticeDateEntity>,
    val sources: List<NoticeSourceEntity>
)

data class NoticeDetailUi(
    val notice: NoticeEntity,
    val family: ExamFamilyEntity,
    val org: OrganisationEntity,
    val dates: List<NoticeDateEntity>,
    val sources: List<NoticeSourceEntity>,
    val revisions: List<RevisionEntity>,
    val activeWatch: WatchEntity?
)

data class FamilySummaryUi(
    val id: String,
    val slug: String,
    val name: String,
    val orgAbbr: String,
    val category: String,
    val sector: String = "central",
    val stateCode: String? = null,
    val qualificationLevel: String? = null
)

data class ReviewNoticeItemUi(
    val notice: NoticeEntity,
    val dates: List<NoticeDateEntity>
)

data class FilterOption(val code: String, val label: String)

object SectorTaxonomy {
    val SECTORS: List<FilterOption> = listOf(
        FilterOption("central", "Central Govt"),
        FilterOption("state", "State Govt"),
        FilterOption("psu", "PSUs"),
        FilterOption("banking", "Banking"),
        FilterOption("railway", "Railways"),
        FilterOption("police_defence", "Police & Defence"),
        FilterOption("engineering", "Engineering"),
        FilterOption("teaching", "Teaching"),
        FilterOption("medical", "Medical"),
        FilterOption("law_judiciary", "Law & Courts"),
        FilterOption("private", "Private / Campus")
    )

    val QUALIFICATIONS: List<FilterOption> = listOf(
        FilterOption("10th", "10th Pass"),
        FilterOption("12th", "12th Pass"),
        FilterOption("iti_diploma", "ITI / Diploma"),
        FilterOption("graduate", "Graduate"),
        FilterOption("engineering", "B.E. / B.Tech"),
        FilterOption("postgrad", "Post Graduate"),
        FilterOption("medical", "MBBS / Nursing"),
        FilterOption("law", "Law / LLB")
    )

    val APPLICATION_MODES: List<FilterOption> = listOf(
        FilterOption("online", "Online"),
        FilterOption("offline", "Offline / Walk-In")
    )

    // All 28 Indian States + 8 Union Territories (36 total)
    val ALL_STATES_AND_UTS: List<FilterOption> = listOf(
        FilterOption("AN", "Andaman & Nicobar"),
        FilterOption("AP", "Andhra Pradesh"),
        FilterOption("AR", "Arunachal Pradesh"),
        FilterOption("AS", "Assam"),
        FilterOption("BR", "Bihar"),
        FilterOption("CH", "Chandigarh"),
        FilterOption("CG", "Chhattisgarh"),
        FilterOption("DN", "Dadra & Nagar Haveli / Daman & Diu"),
        FilterOption("DL", "Delhi (NCT)"),
        FilterOption("GA", "Goa"),
        FilterOption("GJ", "Gujarat"),
        FilterOption("HR", "Haryana"),
        FilterOption("HP", "Himachal Pradesh"),
        FilterOption("JK", "Jammu & Kashmir"),
        FilterOption("JH", "Jharkhand"),
        FilterOption("KA", "Karnataka"),
        FilterOption("KL", "Kerala"),
        FilterOption("LA", "Ladakh"),
        FilterOption("LD", "Lakshadweep"),
        FilterOption("MP", "Madhya Pradesh"),
        FilterOption("MH", "Maharashtra"),
        FilterOption("MN", "Manipur"),
        FilterOption("ML", "Meghalaya"),
        FilterOption("MZ", "Mizoram"),
        FilterOption("NL", "Nagaland"),
        FilterOption("OD", "Odisha"),
        FilterOption("PY", "Puducherry"),
        FilterOption("PB", "Punjab"),
        FilterOption("RJ", "Rajasthan"),
        FilterOption("SK", "Sikkim"),
        FilterOption("TN", "Tamil Nadu"),
        FilterOption("TS", "Telangana"),
        FilterOption("TR", "Tripura"),
        FilterOption("UP", "Uttar Pradesh"),
        FilterOption("UK", "Uttarakhand"),
        FilterOption("WB", "West Bengal")
    )

    fun sectorLabel(sector: String?): String = when (sector) {
        "central" -> "Central Govt"
        "state" -> "State Govt"
        "psu" -> "PSU"
        "banking" -> "Banking"
        "railway" -> "Railways"
        "police_defence" -> "Police & Defence"
        "teaching" -> "Teaching"
        "engineering" -> "Engineering"
        "medical" -> "Medical"
        "law_judiciary" -> "Law & Courts"
        "private" -> "Private / Campus"
        "aggregator" -> "Discovery"
        else -> "Central Govt"
    }

    fun stateName(code: String?): String? =
        if (code.isNullOrBlank()) null
        else ALL_STATES_AND_UTS.firstOrNull { it.code.equals(code, ignoreCase = true) }?.label ?: code
}

object StageLabels {
    fun stageDisplay(stage: String): String = when (stage) {
        "notification" -> "Notification"
        "application_start" -> "Application opens"
        "application_end" -> "Application closes"
        "correction_start" -> "Correction opens"
        "correction_end" -> "Correction closes"
        "admit_card" -> "Admit card"
        "exam" -> "Exam date"
        "answer_key" -> "Answer key"
        "result" -> "Result"
        "interview" -> "Interview"
        "counselling" -> "Counselling"
        else -> stage.replace('_', ' ').replaceFirstChar { it.uppercase() }
    }

    fun kindDisplay(kind: String): String = when (kind) {
        "job" -> "Recruitment"
        "exam" -> "Exam"
        "admit_card" -> "Admit Card"
        "answer_key" -> "Answer Key"
        "result" -> "Result"
        "corrigendum" -> "Corrigendum"
        else -> kind.replaceFirstChar { it.uppercase() }
    }
}
