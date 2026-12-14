package com.example.data.ai

import android.util.Log
import com.example.data.local.JobAlertDao
import com.example.data.model.AiCycleForecastCacheEntity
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
import java.time.LocalDate

private const val CYCLE_TAG = "ExamCycleForecastAI"
private const val CYCLE_PRIMARY_TIMEOUT_MS = 25_000L
private const val CYCLE_FALLBACK_TIMEOUT_MS = 35_000L

private val CYCLE_TRANSIENT_HTTP_REGEX = Regex("\\b(?:429|503|504)\\b")
private val CYCLE_NON_TRANSIENT_HTTP_REGEX = Regex("\\b(?:400|401|403)\\b")
private val CYCLE_TRANSIENT_PHRASES = listOf(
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

data class ExamCycleForecastRequest(
    val familyId: String,
    val examName: String,
    val orgAbbr: String,
    val officialUrl: String,
    val description: String,
    val hasActiveNotice: Boolean
)

data class ExamCycleForecast(
    val familyId: String,
    val examName: String,
    val lastNotificationSummary: String,
    val typicalReleaseMonths: String,
    val cycleFrequency: String,
    val nextExpectedWindow: String,
    val nextExpectedDateIso: String,
    val historicalNotes: List<String>,
    val officialPortalHint: String,
    val modelUsed: String,
    val generatedAtLabel: String,
    val fromCache: Boolean
)

/**
 * Spark-plan Firebase AI Logic service that analyzes any Indian exam's last notification
 * and historical release calendar so students can schedule a pre-notification alert
 * (e.g., 1 month before the expected release window) even when no live notice is currently open.
 */
class ExamCycleForecastAiService(
    private val dao: JobAlertDao
) {
    private val forecastSchema = Schema.obj(
        properties = mapOf(
            "lastNotificationSummary" to Schema.string(
                description = "1-2 clear English sentences describing the most recent official notification cycle and approximate release date/month."
            ),
            "typicalReleaseMonths" to Schema.string(
                description = "Short clear summary of the months when the conducting body normally releases notifications (e.g. 'April-May (June cycle) and Sep-Oct (Dec cycle)')."
            ),
            "cycleFrequency" to Schema.string(
                description = "Short 2-4 word frequency label (e.g. 'Annual', 'Twice a Year', 'Periodic / Vacancy-based')."
            ),
            "nextExpectedWindow" to Schema.string(
                description = "Human-readable next expected notification window strictly after today's date (e.g. 'Late April 2027 (June 2027 cycle)')."
            ),
            "nextExpectedDateIso" to Schema.string(
                description = "Estimated next notification release date in strict YYYY-MM-DD format strictly in the future relative to today's date (at least 15 days after today), so a 1-month pre-release reminder can be scheduled."
            ),
            "historicalNotes" to Schema.array(
                items = Schema.string(),
                description = "2 to 3 crisp bullet notes on typical application window duration, exam gap after notification, or official calendar patterns."
            ),
            "officialPortalHint" to Schema.string(
                description = "1 short sentence telling the student which official portal to verify when the alert fires."
            )
        )
    )

    private val forecastSystemInstruction = content {
        text(
            """
            You are an Indian government & competitive exam calendar analyst inside the JobDedo app.
            Analyze the requested Indian exam or recruitment body's historical notification cycle.
            Write strictly in crisp, factual English with zero fluff, emojis, or hype.
            Never fabricate an exact official notification as "released today" - clearly distinguish
            historical last-cycle release timing from the estimated next expected release window.
            Always ensure nextExpectedDateIso is a realistic YYYY-MM-DD date strictly AFTER today's date.
            """.trimIndent()
        )
    }

    private fun forecastConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = forecastSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryModel: GenerativeModel by lazy {
        // gemini-4-hydrogen requires ThinkingLevel.LOW (MINIMAL throws HTTP 400)
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = forecastConfig(ThinkingLevel.LOW),
            systemInstruction = forecastSystemInstruction
        )
    }

    private val fallbackModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = forecastConfig(ThinkingLevel.MINIMAL),
            systemInstruction = forecastSystemInstruction
        )
    }

    fun buildCacheKey(familyId: String, examName: String): String {
        val today = IstTime.today()
        val slug = familyId.ifBlank { examName.lowercase().replace(Regex("[^a-z0-9]+"), "-") }
        return "cycle__${slug.lowercase()}__${today.year}_${today.monthValue}"
    }

    suspend fun getOrGenerateForecast(
        request: ExamCycleForecastRequest,
        forceRefresh: Boolean = false,
        onStreamingProgress: (String) -> Unit = {}
    ): ExamCycleForecast {
        val cacheKey = buildCacheKey(request.familyId, request.examName)
        if (!forceRefresh) {
            dao.getAiCycleForecastByKey(cacheKey)?.let { cached ->
                val normalizedIso = ensureFutureIsoDate(cached.nextExpectedDateIso)
                return cached.copy(nextExpectedDateIso = normalizedIso).toDomain(fromCache = true)
            }
        }

        val recentDbNotices = if (request.familyId.isNotBlank() && !request.familyId.startsWith("custom:")) {
            dao.getRecentNoticesForFamily(request.familyId).take(5)
        } else {
            emptyList()
        }

        val prompt = buildPrompt(request, recentDbNotices)
        val (jsonString, usedModel) = runStreamWithFailover(prompt, onStreamingProgress)

        if (jsonString.isBlank()) {
            throw IllegalStateException("AI returned an empty cycle forecast. Please try again.")
        }

        val root = JSONObject(jsonString)
        val lastSummary = root.getString("lastNotificationSummary").trim()
        val typicalMonths = root.getString("typicalReleaseMonths").trim()
        val cycleFrequency = root.getString("cycleFrequency").trim()
        val nextWindow = root.getString("nextExpectedWindow").trim()
        val nextDateIso = ensureFutureIsoDate(root.getString("nextExpectedDateIso").trim())

        val notesArr = root.getJSONArray("historicalNotes")
        val notes = (0 until notesArr.length()).mapNotNull { i ->
            notesArr.optString(i).trim().takeIf { it.isNotBlank() }
        }
        val portalHint = root.getString("officialPortalHint").trim()

        val timestampLabel = "${IstTime.formatHumanDate(IstTime.today())} · ${IstTime.formatScanTime()}"
        val entity = AiCycleForecastCacheEntity(
            cacheKey = cacheKey,
            familyId = request.familyId,
            examName = request.examName,
            lastNotificationSummary = lastSummary,
            typicalReleaseMonths = typicalMonths,
            cycleFrequency = cycleFrequency,
            nextExpectedWindow = nextWindow,
            nextExpectedDateIso = nextDateIso,
            historicalNotesJson = JSONArray(notes).toString(),
            officialPortalHint = portalHint,
            modelUsed = usedModel,
            generatedAtLabel = timestampLabel,
            createdAtMillis = System.currentTimeMillis()
        )
        dao.upsertAiCycleForecast(entity)
        return entity.toDomain(fromCache = false)
    }

    private fun buildPrompt(
        request: ExamCycleForecastRequest,
        recentDbNotices: List<com.example.data.model.NoticeEntity>
    ): String {
        val today = IstTime.today()
        return buildString {
            appendLine("TODAY'S DATE (IST): $today")
            appendLine("EXAM / RECRUITMENT: ${request.examName}")
            if (request.orgAbbr.isNotBlank()) {
                appendLine("CONDUCTING BODY: ${request.orgAbbr}")
            }
            if (request.officialUrl.isNotBlank()) {
                appendLine("OFFICIAL PORTAL: ${request.officialUrl}")
            }
            if (request.description.isNotBlank()) {
                appendLine("DESCRIPTION: ${request.description}")
            }
            appendLine("ACTIVE LIVE NOTICE IN APP RIGHT NOW: ${if (request.hasActiveNotice) "Yes" else "None currently active"}")
            if (recentDbNotices.isNotEmpty()) {
                appendLine("KNOWN OFFICIAL NOTICES IN LOCAL DATABASE:")
                recentDbNotices.forEach { n ->
                    appendLine("- ${n.title} | Cycle: ${n.cycleLabel} | Published: ${n.publishedAt ?: "unknown"} | Summary: ${n.summary.take(180)}")
                }
            }
            appendLine(
                "Analyze this exam's last notification and typical historical notification release months. " +
                    "Estimate the next upcoming notification window strictly after $today so the student can set a 1-month pre-release alert."
            )
        }
    }

    /**
     * Guarantees nextExpectedDateIso is a valid YYYY-MM-DD strictly in the future so
     * AlarmManager 1-month/15-day/7-day pre-notification reminders always schedule cleanly.
     */
    private fun ensureFutureIsoDate(rawIso: String): String {
        val today = IstTime.today()
        var parsed = runCatching { LocalDate.parse(rawIso.take(10)) }.getOrNull()
            ?: today.plusMonths(4)
        while (!parsed.isAfter(today.plusDays(14))) {
            parsed = parsed.plusYears(1)
        }
        return parsed.toString()
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || CYCLE_NON_TRANSIENT_HTTP_REGEX.containsMatchIn(message)) {
                return false
            }
            return CYCLE_TRANSIENT_HTTP_REGEX.containsMatchIn(message) ||
                CYCLE_TRANSIENT_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun runStreamWithFailover(
        prompt: String,
        onStreamingProgress: (String) -> Unit
    ): Pair<String, String> {
        try {
            val primaryResult = withTimeout(CYCLE_PRIMARY_TIMEOUT_MS) {
                streamModel(primaryModel, prompt, onStreamingProgress)
            }
            return primaryResult to "gemini-4-hydrogen"
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(CYCLE_TAG, "Primary model timed out; failing over to flash-lite", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(CYCLE_TAG, "Primary model transient error; failing over to flash-lite", e)
        }

        val fallbackResult = withTimeout(CYCLE_FALLBACK_TIMEOUT_MS) {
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

    private fun AiCycleForecastCacheEntity.toDomain(fromCache: Boolean): ExamCycleForecast {
        val notes = runCatching {
            val arr = JSONArray(historicalNotesJson)
            (0 until arr.length()).map { arr.getString(it) }
        }.getOrDefault(emptyList())

        return ExamCycleForecast(
            familyId = familyId,
            examName = examName,
            lastNotificationSummary = lastNotificationSummary,
            typicalReleaseMonths = typicalReleaseMonths,
            cycleFrequency = cycleFrequency,
            nextExpectedWindow = nextExpectedWindow,
            nextExpectedDateIso = nextExpectedDateIso,
            historicalNotes = notes,
            officialPortalHint = officialPortalHint,
            modelUsed = modelUsed,
            generatedAtLabel = generatedAtLabel,
            fromCache = fromCache
        )
    }
}
