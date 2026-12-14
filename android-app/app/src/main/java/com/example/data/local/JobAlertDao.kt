package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.example.data.model.ExamFamilyEntity
import com.example.data.model.NoticeDateEntity
import com.example.data.model.NoticeEntity
import com.example.data.model.NoticeSourceEntity
import com.example.data.model.OrganisationEntity
import com.example.data.model.RevisionEntity
import com.example.data.model.ScanRunEntity
import com.example.data.model.SourceEntity
import com.example.data.model.WatchEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface JobAlertDao {
    // --- Organisations & Families ---
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertOrganisations(orgs: List<OrganisationEntity>)

    @Update
    suspend fun updateOrganisations(orgs: List<OrganisationEntity>)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertFamilies(families: List<ExamFamilyEntity>)

    @Update
    suspend fun updateFamilies(families: List<ExamFamilyEntity>)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertSources(sources: List<SourceEntity>)

    @Query("SELECT COUNT(*) FROM exam_families")
    suspend fun countFamilies(): Int

    @Query("SELECT * FROM organisations ORDER BY name ASC")
    fun observeOrganisations(): Flow<List<OrganisationEntity>>

    @Query("SELECT * FROM organisations WHERE id = :orgId LIMIT 1")
    suspend fun getOrganisationById(orgId: String): OrganisationEntity?

    @Query("SELECT * FROM exam_families WHERE active = 1 ORDER BY name ASC")
    fun observeFamilies(): Flow<List<ExamFamilyEntity>>

    @Query("SELECT * FROM exam_families WHERE id = :id OR slug = :id LIMIT 1")
    suspend fun getFamilyByIdOrSlug(id: String): ExamFamilyEntity?

    @Query("SELECT * FROM exam_families WHERE orgId = :orgId AND id != :excludeId AND active = 1 ORDER BY name ASC LIMIT 6")
    suspend fun getRelatedFamilies(orgId: String, excludeId: String): List<ExamFamilyEntity>

    // --- Notices & Dates ---
    @Query("SELECT COUNT(*) FROM notices")
    suspend fun countNotices(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertNotice(notice: NoticeEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertNotices(notices: List<NoticeEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertNoticeDate(date: NoticeDateEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertNoticeDates(dates: List<NoticeDateEntity>)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertNoticeSource(source: NoticeSourceEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertNoticeSources(sources: List<NoticeSourceEntity>)

    @Insert
    suspend fun insertRevision(revision: RevisionEntity)

    @Query("SELECT * FROM notices ORDER BY COALESCE(publishedAt, firstSeenAt) DESC")
    fun observeAllNotices(): Flow<List<NoticeEntity>>

    @Query("SELECT * FROM notices WHERE familyId = :familyId ORDER BY COALESCE(publishedAt, firstSeenAt) DESC")
    fun observeNoticesByFamily(familyId: String): Flow<List<NoticeEntity>>

    @Query("SELECT * FROM notices WHERE slug = :slug OR id = :slug LIMIT 1")
    suspend fun getNoticeBySlugOrId(slug: String): NoticeEntity?

    @Query("SELECT * FROM notices WHERE canonicalUrl = :canonicalUrl LIMIT 1")
    suspend fun findNoticeByCanonicalUrl(canonicalUrl: String): NoticeEntity?

    @Query("SELECT * FROM notices WHERE familyId = :familyId ORDER BY firstSeenAt DESC LIMIT 40")
    suspend fun getRecentNoticesForFamily(familyId: String): List<NoticeEntity>

    @Query("SELECT * FROM notice_dates ORDER BY eventDate ASC")
    fun observeAllDates(): Flow<List<NoticeDateEntity>>

    @Query("SELECT * FROM notice_dates WHERE noticeId = :noticeId ORDER BY eventDate ASC")
    fun observeDatesForNotice(noticeId: String): Flow<List<NoticeDateEntity>>

    @Query("SELECT * FROM notice_dates WHERE noticeId = :noticeId ORDER BY eventDate ASC")
    suspend fun getDatesForNotice(noticeId: String): List<NoticeDateEntity>

    @Query("SELECT * FROM notice_dates WHERE id = :dateId LIMIT 1")
    suspend fun getNoticeDateById(dateId: String): NoticeDateEntity?

    @Query("SELECT * FROM notice_sources WHERE noticeId = :noticeId ORDER BY seenAt DESC")
    fun observeSourcesForNotice(noticeId: String): Flow<List<NoticeSourceEntity>>

    @Query("SELECT * FROM notice_sources")
    fun observeAllNoticeSources(): Flow<List<NoticeSourceEntity>>

    @Query("SELECT * FROM revisions ORDER BY id DESC LIMIT 40")
    fun observeRecentRevisions(): Flow<List<RevisionEntity>>

    @Query("SELECT * FROM revisions WHERE familyId = :familyId ORDER BY id DESC LIMIT 30")
    fun observeRevisionsForFamily(familyId: String): Flow<List<RevisionEntity>>

    @Query("SELECT * FROM revisions WHERE noticeId = :noticeId ORDER BY id DESC LIMIT 30")
    fun observeRevisionsForNotice(noticeId: String): Flow<List<RevisionEntity>>

    @Query("DELETE FROM notices WHERE id = :noticeId")
    suspend fun deleteNoticeById(noticeId: String)

    @Query("DELETE FROM notices WHERE isSample = 1")
    suspend fun deleteSampleNotices()

    @Query("SELECT * FROM notices WHERE status = 'reported'")
    suspend fun getReportedNotices(): List<NoticeEntity>

    @Query("DELETE FROM notices WHERE id IN (:ids)")
    suspend fun deleteNoticesByIds(ids: List<String>)

    @Query("DELETE FROM notice_dates WHERE confidence = 'reported' AND stage = 'notification'")
    suspend fun deleteUnverifiedNotificationDates()

    @Query("UPDATE notice_dates SET noticeId = :targetNoticeId WHERE noticeId = :duplicateNoticeId")
    suspend fun moveDatesToTarget(duplicateNoticeId: String, targetNoticeId: String)

    @Query("UPDATE notice_sources SET noticeId = :targetNoticeId WHERE noticeId = :duplicateNoticeId")
    suspend fun moveSourcesToTarget(duplicateNoticeId: String, targetNoticeId: String)

    @Transaction
    suspend fun mergeDuplicateNotice(duplicateId: String, targetId: String) {
        val dupDates = getDatesForNotice(duplicateId)
        val targetDates = getDatesForNotice(targetId)
        for (d in dupDates) {
            val conflict = targetDates.any { it.stage == d.stage && it.eventDate == d.eventDate }
            if (!conflict) {
                upsertNoticeDate(d.copy(noticeId = targetId))
            }
        }
        deleteNoticeById(duplicateId)
    }

    // --- Sources & Scan Runs ---
    @Query("SELECT * FROM sources ORDER BY tier ASC, enabled DESC, name ASC")
    fun observeSources(): Flow<List<SourceEntity>>

    @Query("SELECT * FROM sources WHERE enabled = 1 AND parser = 'rss' AND feedUrl IS NOT NULL ORDER BY tier ASC, id ASC")
    suspend fun getEnabledRssSources(): List<SourceEntity>

    @Query("SELECT * FROM sources WHERE enabled = 1 AND id IN (:ids) ORDER BY tier ASC, id ASC")
    suspend fun getEnabledHtmlSources(ids: List<String>): List<SourceEntity>

    @Update
    suspend fun updateSource(source: SourceEntity)

    @Insert
    suspend fun insertScanRun(run: ScanRunEntity)

    @Query("SELECT * FROM scan_runs ORDER BY id DESC LIMIT 30")
    fun observeRecentScanRuns(): Flow<List<ScanRunEntity>>

    // --- Watches & OMR Bubble Picks ---
    @Query("SELECT * FROM watches ORDER BY active DESC, updatedAtMillis DESC")
    fun observeWatches(): Flow<List<WatchEntity>>

    @Query("SELECT * FROM watches")
    suspend fun getAllWatchesOnce(): List<WatchEntity>

    @Query("SELECT * FROM watches WHERE id = :id LIMIT 1")
    suspend fun getWatchById(id: String): WatchEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertWatch(watch: WatchEntity)

    @Query("DELETE FROM watches WHERE id = :id")
    suspend fun deleteWatchById(id: String)

    // --- Cached AI Exam Strategist Briefs ($0/mo quota saver) ---
    @Query("SELECT * FROM ai_brief_cache WHERE cacheKey = :cacheKey LIMIT 1")
    suspend fun getAiBriefByKey(cacheKey: String): com.example.data.model.AiBriefCacheEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAiBrief(brief: com.example.data.model.AiBriefCacheEntity)

    @Query("DELETE FROM ai_brief_cache WHERE cacheKey = :cacheKey")
    suspend fun deleteAiBriefByKey(cacheKey: String)

    // --- Cached AI Notification Cycle Forecasts ($0/mo quota saver) ---
    @Query("SELECT * FROM ai_cycle_forecast_cache WHERE cacheKey = :cacheKey LIMIT 1")
    suspend fun getAiCycleForecastByKey(cacheKey: String): com.example.data.model.AiCycleForecastCacheEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAiCycleForecast(forecast: com.example.data.model.AiCycleForecastCacheEntity)

    @Query("DELETE FROM ai_cycle_forecast_cache WHERE cacheKey = :cacheKey")
    suspend fun deleteAiCycleForecastByKey(cacheKey: String)
}
