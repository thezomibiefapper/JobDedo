package com.example.data.local

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.BuildConfig
import com.example.data.ingest.AndroidFeedContract
import com.example.data.model.ExamSkillDomain
import com.example.data.model.QualificationLevel
import com.example.data.model.ReservationCategory
import com.example.data.model.StudentProfile
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONObject

private val Context.dataStore by preferencesDataStore(name = "jobalert_prefs")

class ThemePreferences(private val context: Context) {
    private val keyNightMode = booleanPreferencesKey("night_mode_v3")
    private val keyLastScanLabel = stringPreferencesKey("last_scan_label")
    private val keyDobIso = stringPreferencesKey("student_dob_iso")
    private val keyQual = stringPreferencesKey("student_qualification")
    private val keyCategory = stringPreferencesKey("student_category")
    private val keyDegree = stringPreferencesKey("student_degree_code")
    private val keyHomeState = stringPreferencesKey("student_home_state")
    private val keyCompletedSyllabus = stringSetPreferencesKey("completed_syllabus_units")
    private val keyRemoteCatalogUrl = stringPreferencesKey("remote_json_catalog_url")
    private val keyFeedEtagCacheJson = stringPreferencesKey("feed_etag_cache_json")
    private val keyLastRemoteGeneratedAt = stringPreferencesKey("last_remote_generated_at")
    private val keyLastDirectScanMillis = longPreferencesKey("last_direct_scan_epoch_ms")
    private val keyOperatorMode = booleanPreferencesKey("operator_desk_mode")
    private val keyOnboardingDone = booleanPreferencesKey("onboarding_done_v2")
    private val keyLoginPromptSkipped = booleanPreferencesKey("login_prompt_skipped_v1")
    private val keyPrimaryTargetFamily = stringPreferencesKey("primary_target_family_id")
    private val keyStudiedDomains = stringSetPreferencesKey("studied_skill_domains")

    // Default to authentic Exam Hall Paper (false); 1-tap toggle to Night Before Desk Lamp (true)
    val isNightMode: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[keyNightMode] ?: false
    }

    val lastScanLabel: Flow<String> = context.dataStore.data.map { prefs ->
        prefs[keyLastScanLabel] ?: "Ready · tap refresh"
    }

    val studentProfile: Flow<StudentProfile> = context.dataStore.data.map { prefs ->
        val qual = prefs[keyQual]?.let { name ->
            QualificationLevel.entries.firstOrNull { it.name == name }
        } ?: QualificationLevel.GRADUATE
        val cat = prefs[keyCategory]?.let { name ->
            ReservationCategory.entries.firstOrNull { it.name == name }
        } ?: ReservationCategory.GENERAL
        StudentProfile(
            dobIso = prefs[keyDobIso].orEmpty(),
            qualification = qual,
            category = cat,
            homeStateCode = prefs[keyHomeState]?.takeIf { it.isNotBlank() },
            degreeCode = prefs[keyDegree].orEmpty()
        )
    }

    val completedSyllabusUnits: Flow<Set<String>> = context.dataStore.data.map { prefs ->
        prefs[keyCompletedSyllabus] ?: emptySet()
    }

    val remoteCatalogUrl: Flow<String> = context.dataStore.data.map { prefs ->
        if (prefs.contains(keyRemoteCatalogUrl)) {
            prefs[keyRemoteCatalogUrl].orEmpty()
        } else {
            DEFAULT_REMOTE_CATALOG_URL
        }
    }

    val isOperatorMode: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[keyOperatorMode] ?: false
    }

    val hasCompletedOnboarding: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[keyOnboardingDone] ?: false
    }

    val hasSkippedLoginPrompt: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[keyLoginPromptSkipped] ?: false
    }

    val primaryTargetFamilyId: Flow<String?> = context.dataStore.data.map { prefs ->
        prefs[keyPrimaryTargetFamily]?.takeIf { it.isNotBlank() }
    }

    val studiedDomains: Flow<Set<ExamSkillDomain>> = context.dataStore.data.map { prefs ->
        (prefs[keyStudiedDomains] ?: emptySet())
            .mapNotNull { name -> ExamSkillDomain.entries.firstOrNull { it.name == name } }
            .toSet()
    }

    suspend fun getRemoteCatalogUrlOnce(): String {
        val prefs = context.dataStore.data.first()
        return if (prefs.contains(keyRemoteCatalogUrl)) {
            prefs[keyRemoteCatalogUrl].orEmpty()
        } else {
            DEFAULT_REMOTE_CATALOG_URL
        }
    }

    suspend fun setNightMode(enabled: Boolean) {
        context.dataStore.edit { it[keyNightMode] = enabled }
    }

    suspend fun setLastScanLabel(label: String) {
        context.dataStore.edit { it[keyLastScanLabel] = label }
    }

    suspend fun saveStudentProfile(profile: StudentProfile) {
        context.dataStore.edit { prefs ->
            prefs[keyDobIso] = profile.dobIso.trim()
            prefs[keyQual] = profile.qualification.name
            prefs[keyCategory] = profile.category.name
            prefs[keyHomeState] = profile.homeStateCode.orEmpty()
            prefs[keyDegree] = profile.degreeCode
            prefs[keyOnboardingDone] = true
        }
    }

    suspend fun setOnboardingCompleted(done: Boolean) {
        context.dataStore.edit { it[keyOnboardingDone] = done }
    }

    suspend fun setLoginPromptSkipped(skipped: Boolean) {
        context.dataStore.edit { it[keyLoginPromptSkipped] = skipped }
    }

    suspend fun resetForFirstTimeUser() {
        context.dataStore.edit { prefs ->
            prefs[keyOnboardingDone] = false
            prefs[keyLoginPromptSkipped] = false
            prefs.remove(keyDobIso)
            prefs.remove(keyQual)
            prefs.remove(keyCategory)
            prefs.remove(keyHomeState)
            prefs.remove(keyPrimaryTargetFamily)
        }
    }

    suspend fun setPrimaryTargetFamilyId(familyId: String?) {
        context.dataStore.edit { it[keyPrimaryTargetFamily] = familyId.orEmpty() }
    }

    suspend fun toggleStudiedDomain(domain: ExamSkillDomain) {
        context.dataStore.edit { prefs ->
            val current = prefs[keyStudiedDomains] ?: emptySet()
            prefs[keyStudiedDomains] = if (domain.name in current) current - domain.name else current + domain.name
        }
    }

    suspend fun setStudiedDomains(domains: Set<ExamSkillDomain>) {
        context.dataStore.edit { prefs ->
            prefs[keyStudiedDomains] = domains.map { it.name }.toSet()
        }
    }

    suspend fun toggleSyllabusUnit(unitId: String) {
        context.dataStore.edit { prefs ->
            val current = prefs[keyCompletedSyllabus] ?: emptySet()
            prefs[keyCompletedSyllabus] = if (unitId in current) current - unitId else current + unitId
        }
    }

    suspend fun setRemoteCatalogUrl(url: String) {
        context.dataStore.edit { it[keyRemoteCatalogUrl] = url.trim() }
    }

    suspend fun getLastRemoteGeneratedAt(): String? =
        context.dataStore.data.first()[keyLastRemoteGeneratedAt]?.takeIf { it.isNotBlank() }

    suspend fun setLastRemoteGeneratedAt(generatedAt: String?) {
        context.dataStore.edit { prefs ->
            val clean = generatedAt?.trim().orEmpty()
            if (clean.isEmpty()) prefs.remove(keyLastRemoteGeneratedAt) else prefs[keyLastRemoteGeneratedAt] = clean
        }
    }

    suspend fun getLastDirectScanMillis(): Long =
        context.dataStore.data.first()[keyLastDirectScanMillis] ?: 0L

    suspend fun setLastDirectScanMillis(epochMs: Long) {
        context.dataStore.edit { it[keyLastDirectScanMillis] = epochMs }
    }

    suspend fun getFeedCache(url: String): Pair<String?, String?> {
        val raw = context.dataStore.data.first()[keyFeedEtagCacheJson].orEmpty()
        if (raw.isBlank()) return null to null
        return runCatching {
            val root = JSONObject(raw)
            val entry = root.optJSONObject(url) ?: return@runCatching null to null
            val etag = AndroidFeedContract.cleanEtag(entry.optString("etag"))
            val checkedAt = entry.optString("checkedAt").takeIf { it.isNotBlank() && it != "null" }
            etag to checkedAt
        }.getOrElse {
            context.dataStore.edit { prefs -> prefs.remove(keyFeedEtagCacheJson) }
            null to null
        }
    }

    suspend fun putFeedCache(url: String, etag: String?, checkedAt: String?) {
        val cleanUrl = url.trim()
        if (cleanUrl.isEmpty()) return
        context.dataStore.edit { prefs ->
            val root = runCatching {
                val raw = prefs[keyFeedEtagCacheJson].orEmpty()
                if (raw.isBlank()) JSONObject() else JSONObject(raw)
            }.getOrElse { JSONObject() }

            val entry = JSONObject()
            AndroidFeedContract.cleanEtag(etag)?.let { entry.put("etag", it) }
            checkedAt?.takeIf { it.isNotBlank() }?.let { entry.put("checkedAt", it) }
            root.remove(cleanUrl)
            root.put(cleanUrl, entry)

            val keys = mutableListOf<String>()
            val iter = root.keys()
            while (iter.hasNext()) keys.add(iter.next())
            while (keys.size > AndroidFeedContract.MAX_CACHE_ENTRIES) {
                val oldest = keys.removeAt(0)
                root.remove(oldest)
            }
            prefs[keyFeedEtagCacheJson] = root.toString()
        }
    }

    suspend fun setOperatorMode(enabled: Boolean) {
        context.dataStore.edit { it[keyOperatorMode] = enabled }
    }

    companion object {
        val DEFAULT_REMOTE_CATALOG_URL: String
            get() = BuildConfig.FEED_URL

        val DEFAULT_FALLBACK_CATALOG_URL: String
            get() = BuildConfig.FEED_FALLBACK_URL
    }
}
