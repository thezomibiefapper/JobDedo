package com.example.data.ai

import android.util.Log
import com.example.data.local.JobAlertDao
import com.example.data.model.AiBriefCacheEntity
import com.example.data.model.ExamIntelligenceCatalog
import com.example.data.model.OverlapCandidateUi
import com.example.data.model.StudentProfile
import com.example.notify.IstTime
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject

private const val TAG = "ExamStrategistAI"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

data class StudySprintPhase(
    val windowLabel: String,
    val focusTitle: String,
    val actionPlan: String
)

data class ExamStrategistBrief(
    val familyId: String,
    val examTitle: String,
    val eligibilityVerdict: String,
    val hiddenTraps: List<String>,
    val multiExamLeverage: String,
    val sprintPhases: List<StudySprintPhase>,
    val modelUsed: String,
    val generatedAtLabel: String,
    val fromCache: Boolean
)

data class AiStrategistRequest(
    val familyId: String,
    val examTitle: String,
    val noticeSummary: String,
    val officialUrl: String,
    val daysLeft: Int?,
    val stageLabel: String?
)

/**
 * Zero-billing Spark-plan Firebase AI Logic strategist (English only).
 * - Uses gemini-4-hydrogen (ThinkingLevel.LOW) with automatic failover to gemini-3.5-flash-lite (MINIMAL).
 * - Streams structured JSON via Schema.obj and caches results in local Room so repeat views consume 0 tokens.
 */
class ExamStrategistAiService(
    private val dao: JobAlertDao
) {
    private val briefSchema = Schema.obj(
        properties = mapOf(
            "eligibilityVerdict" to Schema.string(
                description = "2-3 crisp plain-English sentences assessing the student's eligibility, age relaxation, and qualification fit."
            ),
            "hiddenTraps" to Schema.array(
                items = Schema.string(),
                description = "2 to 3 specific traps or rules aspirants commonly miss (cutoff date, final-year rules, physical/medical, typing, negative marking)."
            ),
            "multiExamLeverage" to Schema.string(
                description = "1-2 concise sentences explaining how preparing for this exam unlocks overlapping exams in their radar."
            ),
            "sprintPhases" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "windowLabel" to Schema.string(description = "Short phase timing calibrated to exact days left, e.g. 'Days 1-10' or 'Weeks 1-3'"),
                        "focusTitle" to Schema.string(description = "3-5 word phase headline"),
                        "actionPlan" to Schema.string(description = "1-2 actionable sentences telling the student exactly what to drill")
                    )
                ),
                description = "Exactly 3 study sprint phases calibrated to the days remaining."
            )
        )
    )

    private val strategistSystemInstruction = content {
        text(
            """
            You are a sharp, no-nonsense Indian government & competitive exam strategist inside the JobDedo app.
            Write strictly in clear, direct English. Never use fluff, hype, emojis, or generic motivational speeches.
            Ground every claim in today's IST date, the provided eligibility spec, syllabus, student profile, bookmarked exams, and exact stage (Application Last Date vs Exam Date).
            If the upcoming milestone is an Application Last Date, make Phase 1 focus on form documents, category certificates, photo/signature specs, and fee payment before diving into syllabus preparation.
            Always remind the student to confirm final notification clauses on the official portal when rules are nuanced.
            """.trimIndent()
        )
    }

    private fun strategistConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = briefSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryModel: GenerativeModel by lazy {
        // gemini-4-hydrogen defaults to HIGH and rejects MINIMAL with HTTP 400; LOW keeps latency crisp
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = strategistConfig(ThinkingLevel.LOW),
            systemInstruction = strategistSystemInstruction
        )
    }

    private val fallbackModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = strategistConfig(ThinkingLevel.MINIMAL),
            systemInstruction = strategistSystemInstruction
        )
    }

    fun buildCacheKey(
        familyId: String,
        profile: StudentProfile,
        daysLeft: Int?
    ): String {
        val profileSig = if (profile.isConfigured) {
            "${profile.dobIso.take(7)}_${profile.qualification.name}_${profile.category.code}_${profile.homeStateCode ?: "IN"}"
        } else {
            "anon"
        }
        val daysBucket = when {
            daysLeft == null -> "open"
            daysLeft <= 10 -> "u10"
            daysLeft <= 30 -> "u30"
            daysLeft <= 90 -> "u90"
            else -> "90p"
        }
        return "${familyId.lowercase()}__${profileSig}__${daysBucket}"
    }

    suspend fun loadCachedBrief(
        familyId: String,
        profile: StudentProfile,
        daysLeft: Int?
    ): ExamStrategistBrief? {
        val key = buildCacheKey(familyId, profile, daysLeft)
        val cached = dao.getAiBriefByKey(key) ?: return null
        return cached.toDomain(fromCache = true)
    }

    suspend fun getOrGenerateBrief(
        request: AiStrategistRequest,
        profile: StudentProfile,
        topOverlaps: List<OverlapCandidateUi>,
        savedExamTitles: List<String> = emptyList(),
        forceRefresh: Boolean = false,
        onStreamingProgress: (String) -> Unit = {}
    ): ExamStrategistBrief {
        val cacheKey = buildCacheKey(request.familyId, profile, request.daysLeft)
        if (!forceRefresh) {
            dao.getAiBriefByKey(cacheKey)?.let { cached ->
                return cached.toDomain(fromCache = true)
            }
        }

        val prompt = buildPrompt(request, profile, topOverlaps, savedExamTitles)
        val (jsonString, usedModel) = runStreamWithFailover(prompt, onStreamingProgress)

        if (jsonString.isBlank()) {
            throw IllegalStateException("AI returned an empty brief. Please try again.")
        }

        // Parse raw structured JSON directly without regex or fence stripping
        val root = JSONObject(jsonString)
        val eligibilityVerdict = root.getString("eligibilityVerdict").trim()

        val trapsArr = root.getJSONArray("hiddenTraps")
        val traps = (0 until trapsArr.length()).mapNotNull { i ->
            trapsArr.optString(i).trim().takeIf { it.isNotBlank() }
        }

        val multiExamLeverage = root.getString("multiExamLeverage").trim()

        val phasesArr = root.getJSONArray("sprintPhases")
        val phases = (0 until phasesArr.length()).map { i ->
            val obj = phasesArr.getJSONObject(i)
            StudySprintPhase(
                windowLabel = obj.getString("windowLabel").trim(),
                focusTitle = obj.getString("focusTitle").trim(),
                actionPlan = obj.getString("actionPlan").trim()
            )
        }

        val timestampLabel = "${IstTime.formatHumanDate(IstTime.today())} · ${IstTime.formatScanTime()}"
        val entity = AiBriefCacheEntity(
            cacheKey = cacheKey,
            familyId = request.familyId,
            examTitle = request.examTitle,
            eligibilityVerdict = eligibilityVerdict,
            hiddenTrapsJson = JSONArray(traps).toString(),
            multiExamLeverage = multiExamLeverage,
            sprintPhasesJson = JSONArray().apply {
                phases.forEach { p ->
                    put(
                        JSONObject().apply {
                            put("windowLabel", p.windowLabel)
                            put("focusTitle", p.focusTitle)
                            put("actionPlan", p.actionPlan)
                        }
                    )
                }
            }.toString(),
            modelUsed = usedModel,
            generatedAtLabel = timestampLabel,
            createdAtMillis = System.currentTimeMillis()
        )
        dao.upsertAiBrief(entity)
        return entity.toDomain(fromCache = false)
    }

    private fun buildPrompt(
        request: AiStrategistRequest,
        profile: StudentProfile,
        topOverlaps: List<OverlapCandidateUi>,
        savedExamTitles: List<String> = emptyList()
    ): String {
        val intel = ExamIntelligenceCatalog.get(request.familyId, request.examTitle)
        val eval = ExamIntelligenceCatalog.evaluateEligibility(profile, intel)

        val profileSection = if (profile.isConfigured) {
            "DOB: ${profile.dobIso} (Exact age today: ${eval.ageYearsMonthsDays ?: "unknown"}), " +
                "Qualification: ${profile.qualification.label}, " +
                "Category: ${profile.category.label} (+${profile.category.standardAgeRelaxationYears}y standard DoPT relaxation), " +
                "Home State: ${profile.homeStateCode ?: "All India"}, " +
                "Deterministic Check: ${eval.badgeText} (${eval.reasons.joinToString(" ")})"
        } else {
            "Student has not configured age/qualification yet. Summarize general eligibility criteria clearly and invite them to set their 10-second profile for personalized age-relaxation math."
        }

        val overlapSection = if (topOverlaps.isNotEmpty()) {
            topOverlaps.take(3).joinToString("; ") { cand ->
                "${cand.familyName} (${cand.overlapPercent}% overlap; shared: ${cand.sharedDomains.joinToString(", ")}; extra: ${cand.extraDomains.joinToString(", ").ifBlank { "minimal" }})"
            }
        } else {
            "Focus on core high-yield syllabus overlap within the same exam sector."
        }

        val timelineSection = if (request.daysLeft != null) {
            "${request.daysLeft} days left until ${request.stageLabel ?: "target date"}."
        } else {
            "Upcoming exam cycle (assume a 60-day preparation runway)."
        }

        return buildString {
            appendLine("TODAY'S DATE (IST): ${IstTime.today()}")
            appendLine("EXAM: ${request.examTitle} (${request.familyId})")
            appendLine("ROLE & PAY: ${intel.roleTagline} | ${intel.payScaleHint}")
            appendLine("TIMELINE: $timelineSection")
            if (request.noticeSummary.isNotBlank()) {
                appendLine("NOTICE SUMMARY: ${request.noticeSummary}")
            }
            if (savedExamTitles.isNotEmpty()) {
                appendLine("STUDENT'S BOOKMARKED EXAMS IN JOBDEDO: ${savedExamTitles.take(6).joinToString(", ")}")
            }
            appendLine("OFFICIAL ELIGIBILITY SPEC:")
            appendLine("- Qualification: ${intel.eligibility.qualificationSummary}")
            appendLine("- Age: ${intel.eligibility.minAge} to ${intel.eligibility.maxAgeGeneral?.toString() ?: "No upper limit"} (General) | Cutoff rule: ${intel.eligibility.ageCutoffRule}")
            appendLine("- Attempts: ${intel.eligibility.attemptsGeneral} | Fee: ${intel.eligibility.applicationFee}")
            if (intel.eligibility.specialRequirements.isNotEmpty()) {
                appendLine("- Special Requirements: ${intel.eligibility.specialRequirements.joinToString(" ; ")}")
            }
            appendLine("EXAM PATTERN: ${intel.pattern.joinToString(" | ") { "${it.name}: ${it.marks}, ${it.negativeMarking}" }}")
            appendLine("SYLLABUS UNITS: ${intel.syllabusUnits.joinToString(" | ") { "${it.title} (${it.weightageHint})" }}")
            appendLine("STUDENT PROFILE: $profileSection")
            appendLine("TOP OVERLAPPING ELIGIBLE EXAMS: $overlapSection")
            appendLine("Generate the structured English JSON brief now.")
        }
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun runStreamWithFailover(
        prompt: String,
        onStreamingProgress: (String) -> Unit
    ): Pair<String, String> {
        try {
            val primaryResult = withTimeout(PRIMARY_TIMEOUT_MS) {
                streamModel(primaryModel, prompt, onStreamingProgress)
            }
            return primaryResult to "gemini-4-hydrogen"
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; failing over to flash-lite", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient availability issue; failing over to flash-lite", e)
        }

        val fallbackResult = withTimeout(FALLBACK_TIMEOUT_MS) {
            streamModel(fallbackModel, prompt, onStreamingProgress)
        }
        return fallbackResult to "gemini-3.5-flash-lite"
    }

    private suspend fun streamModel(
        model: GenerativeModel,
        prompt: String,
        onStreamingProgress: (String) -> Unit
    ): String {
        val buffer = StringBuilder()
        model.generateContentStream(prompt).collect { chunk ->
            val delta = chunk.text
            if (!delta.isNullOrEmpty()) {
                buffer.append(delta)
                onStreamingProgress(buffer.toString())
            }
        }
        return buffer.toString()
    }

    private fun AiBriefCacheEntity.toDomain(fromCache: Boolean): ExamStrategistBrief {
        val traps = runCatching {
            val arr = JSONArray(hiddenTrapsJson)
            (0 until arr.length()).map { arr.getString(it) }
        }.getOrDefault(emptyList())

        val phases = runCatching {
            val arr = JSONArray(sprintPhasesJson)
            (0 until arr.length()).map { i ->
                val obj = arr.getJSONObject(i)
                StudySprintPhase(
                    windowLabel = obj.optString("windowLabel"),
                    focusTitle = obj.optString("focusTitle"),
                    actionPlan = obj.optString("actionPlan")
                )
            }
        }.getOrDefault(emptyList())

        return ExamStrategistBrief(
            familyId = familyId,
            examTitle = examTitle,
            eligibilityVerdict = eligibilityVerdict,
            hiddenTraps = traps,
            multiExamLeverage = multiExamLeverage,
            sprintPhases = phases,
            modelUsed = modelUsed,
            generatedAtLabel = generatedAtLabel,
            fromCache = fromCache
        )
    }
}
