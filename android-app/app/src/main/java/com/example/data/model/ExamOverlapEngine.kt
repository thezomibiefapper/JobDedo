package com.example.data.model

import com.example.notify.IstTime
import com.example.ui.components.ExamRoleArchetype
import java.time.LocalDate
import java.time.Period
import kotlin.math.min

enum class ExamSkillDomain(val shortLabel: String) {
    QUANT("Quant & Math"),
    REASONING("Reasoning"),
    ENGLISH("English & RC"),
    POLITY("Polity"),
    HISTORY_GEO("History & Geo"),
    ECONOMY("Economy & Banking"),
    SCIENCE("Science & Tech"),
    CURRENT_AFFAIRS("Current Affairs"),
    ENG_CORE("Core Engineering"),
    DESCRIPTIVE("Essay & Writing"),
    COMPUTER("Computer & Typing"),
    SPECIAL("Domain / State GK")
}

data class DomainWeightBreakdown(
    val domain: ExamSkillDomain,
    val label: String,
    val weightPercent: Int
)

data class SyllabusOverlapScore(
    val overlapPercent: Int,
    val sharedDomains: List<String>,
    val extraDomains: List<String>,
    val coveredBreakdown: List<DomainWeightBreakdown> = emptyList(),
    val gapBreakdown: List<DomainWeightBreakdown> = emptyList(),
    val isPersonalCoverage: Boolean = false
)

enum class OverlapRadarMode {
    PERSONAL_COVERAGE,
    EXAM_COMPARISON
}

data class OverlapCandidateUi(
    val familyId: String,
    val familyName: String,
    val orgAbbr: String,
    val slug: String?,
    val noticeId: String?,
    val eventDateIso: String?,
    val eventDateHuman: String?,
    val stageLabel: String?,
    val daysLeft: Int?,
    val overlapPercent: Int,
    val sharedDomains: List<String>,
    val extraDomains: List<String>,
    val coveredBreakdown: List<DomainWeightBreakdown>,
    val gapBreakdown: List<DomainWeightBreakdown>,
    val isPersonalMode: Boolean,
    val archetype: ExamRoleArchetype,
    val eligibilityStatus: EligibilityStatus,
    val eligibilitySummary: String,
    val isEligible: Boolean
)

data class EligibilityExamRowUi(
    val familyId: String,
    val familyName: String,
    val orgAbbr: String,
    val archetype: ExamRoleArchetype,
    val status: EligibilityStatus,
    val isEligible: Boolean,
    val minAge: Int,
    val effectiveMaxAge: Int?,
    val yearsMarginLeft: Int?,
    val marginLabel: String,
    val detailReason: String,
    val slug: String?,
    val daysLeft: Int?,
    val eventDateHuman: String?
)

/**
 * Deterministic, 100% offline Multi-Exam Syllabus Coverage & Overlap Engine.
 *
 * Every exam syllabus vector is strictly normalized to sum to 100%, ensuring every breakdown
 * is mathematically exact and self-consistent:
 *  - Personal Coverage Mode (when the user selects what they are studying):
 *      coverage% = sum of weights of studied subjects in target exam E
 *      sum(covered) + sum(missing) == coverage% + (100 - coverage%) == 100%
 *  - Exam-to-Exam Comparison Mode (comparing exam A vs exam B):
 *      overlap% = sum over all subjects d of min(W_A[d], W_B[d])
 *      sum(shared) + sum(extra needed for B) == overlap% + (100 - overlap%) == 100%
 */
object ExamOverlapEngine {

    private val specificVectors: Map<String, Map<ExamSkillDomain, Int>> = mapOf(
        "upsc-cse" to mapOf(
            ExamSkillDomain.POLITY to 22,
            ExamSkillDomain.HISTORY_GEO to 24,
            ExamSkillDomain.ECONOMY to 16,
            ExamSkillDomain.SCIENCE to 10,
            ExamSkillDomain.CURRENT_AFFAIRS to 14,
            ExamSkillDomain.DESCRIPTIVE to 8,
            ExamSkillDomain.REASONING to 4,
            ExamSkillDomain.ENGLISH to 2
        ),
        "upsc-capf" to mapOf(
            ExamSkillDomain.POLITY to 20,
            ExamSkillDomain.HISTORY_GEO to 22,
            ExamSkillDomain.SCIENCE to 18,
            ExamSkillDomain.CURRENT_AFFAIRS to 12,
            ExamSkillDomain.ECONOMY to 8,
            ExamSkillDomain.DESCRIPTIVE to 14,
            ExamSkillDomain.REASONING to 6
        ),
        "uppsc" to mapOf(
            ExamSkillDomain.POLITY to 20,
            ExamSkillDomain.HISTORY_GEO to 22,
            ExamSkillDomain.ECONOMY to 14,
            ExamSkillDomain.SCIENCE to 10,
            ExamSkillDomain.CURRENT_AFFAIRS to 14,
            ExamSkillDomain.DESCRIPTIVE to 8,
            ExamSkillDomain.SPECIAL to 12
        ),
        "bpsc" to mapOf(
            ExamSkillDomain.POLITY to 18,
            ExamSkillDomain.HISTORY_GEO to 24,
            ExamSkillDomain.SCIENCE to 14,
            ExamSkillDomain.ECONOMY to 12,
            ExamSkillDomain.CURRENT_AFFAIRS to 16,
            ExamSkillDomain.SPECIAL to 16
        ),
        "upsc-cds" to mapOf(
            ExamSkillDomain.ENGLISH to 30,
            ExamSkillDomain.QUANT to 24,
            ExamSkillDomain.POLITY to 12,
            ExamSkillDomain.HISTORY_GEO to 14,
            ExamSkillDomain.SCIENCE to 12,
            ExamSkillDomain.CURRENT_AFFAIRS to 8
        ),
        "upsc-nda" to mapOf(
            ExamSkillDomain.QUANT to 34,
            ExamSkillDomain.ENGLISH to 22,
            ExamSkillDomain.SCIENCE to 20,
            ExamSkillDomain.HISTORY_GEO to 14,
            ExamSkillDomain.POLITY to 5,
            ExamSkillDomain.CURRENT_AFFAIRS to 5
        ),
        "afcat" to mapOf(
            ExamSkillDomain.QUANT to 26,
            ExamSkillDomain.ENGLISH to 28,
            ExamSkillDomain.REASONING to 26,
            ExamSkillDomain.CURRENT_AFFAIRS to 12,
            ExamSkillDomain.SCIENCE to 8
        ),
        "ibps-po" to mapOf(
            ExamSkillDomain.REASONING to 28,
            ExamSkillDomain.QUANT to 26,
            ExamSkillDomain.ENGLISH to 22,
            ExamSkillDomain.ECONOMY to 14,
            ExamSkillDomain.CURRENT_AFFAIRS to 6,
            ExamSkillDomain.DESCRIPTIVE to 4
        ),
        "ibps-clerk" to mapOf(
            ExamSkillDomain.REASONING to 30,
            ExamSkillDomain.QUANT to 28,
            ExamSkillDomain.ENGLISH to 22,
            ExamSkillDomain.ECONOMY to 12,
            ExamSkillDomain.CURRENT_AFFAIRS to 6,
            ExamSkillDomain.COMPUTER to 2
        ),
        "ibps-rrb" to mapOf(
            ExamSkillDomain.REASONING to 30,
            ExamSkillDomain.QUANT to 30,
            ExamSkillDomain.ENGLISH to 16,
            ExamSkillDomain.ECONOMY to 10,
            ExamSkillDomain.CURRENT_AFFAIRS to 6,
            ExamSkillDomain.COMPUTER to 8
        ),
        "sbi-po" to mapOf(
            ExamSkillDomain.REASONING to 28,
            ExamSkillDomain.QUANT to 26,
            ExamSkillDomain.ENGLISH to 22,
            ExamSkillDomain.ECONOMY to 14,
            ExamSkillDomain.CURRENT_AFFAIRS to 6,
            ExamSkillDomain.DESCRIPTIVE to 4
        ),
        "sbi-clerk" to mapOf(
            ExamSkillDomain.REASONING to 30,
            ExamSkillDomain.QUANT to 28,
            ExamSkillDomain.ENGLISH to 22,
            ExamSkillDomain.ECONOMY to 12,
            ExamSkillDomain.CURRENT_AFFAIRS to 8
        ),
        "rbi-grade-b" to mapOf(
            ExamSkillDomain.ECONOMY to 34,
            ExamSkillDomain.CURRENT_AFFAIRS to 18,
            ExamSkillDomain.DESCRIPTIVE to 16,
            ExamSkillDomain.REASONING to 14,
            ExamSkillDomain.QUANT to 10,
            ExamSkillDomain.ENGLISH to 8
        ),
        "ssc-cgl" to mapOf(
            ExamSkillDomain.QUANT to 26,
            ExamSkillDomain.ENGLISH to 28,
            ExamSkillDomain.REASONING to 22,
            ExamSkillDomain.POLITY to 6,
            ExamSkillDomain.HISTORY_GEO to 6,
            ExamSkillDomain.SCIENCE to 4,
            ExamSkillDomain.CURRENT_AFFAIRS to 4,
            ExamSkillDomain.COMPUTER to 4
        ),
        "ssc-chsl" to mapOf(
            ExamSkillDomain.QUANT to 24,
            ExamSkillDomain.ENGLISH to 28,
            ExamSkillDomain.REASONING to 24,
            ExamSkillDomain.HISTORY_GEO to 6,
            ExamSkillDomain.POLITY to 6,
            ExamSkillDomain.CURRENT_AFFAIRS to 6,
            ExamSkillDomain.COMPUTER to 6
        ),
        "ssc-gd" to mapOf(
            ExamSkillDomain.REASONING to 25,
            ExamSkillDomain.QUANT to 25,
            ExamSkillDomain.ENGLISH to 25,
            ExamSkillDomain.HISTORY_GEO to 9,
            ExamSkillDomain.POLITY to 8,
            ExamSkillDomain.CURRENT_AFFAIRS to 8
        ),
        "ssc-cpo" to mapOf(
            ExamSkillDomain.ENGLISH to 34,
            ExamSkillDomain.REASONING to 22,
            ExamSkillDomain.QUANT to 22,
            ExamSkillDomain.HISTORY_GEO to 8,
            ExamSkillDomain.POLITY to 7,
            ExamSkillDomain.CURRENT_AFFAIRS to 7
        ),
        "ssc-je" to mapOf(
            ExamSkillDomain.ENG_CORE to 58,
            ExamSkillDomain.REASONING to 20,
            ExamSkillDomain.SCIENCE to 10,
            ExamSkillDomain.CURRENT_AFFAIRS to 12
        ),
        "rrb-ntpc" to mapOf(
            ExamSkillDomain.QUANT to 30,
            ExamSkillDomain.REASONING to 28,
            ExamSkillDomain.SCIENCE to 14,
            ExamSkillDomain.HISTORY_GEO to 10,
            ExamSkillDomain.POLITY to 8,
            ExamSkillDomain.CURRENT_AFFAIRS to 10
        ),
        "rrb-alp" to mapOf(
            ExamSkillDomain.ENG_CORE to 32,
            ExamSkillDomain.QUANT to 24,
            ExamSkillDomain.REASONING to 22,
            ExamSkillDomain.SCIENCE to 16,
            ExamSkillDomain.CURRENT_AFFAIRS to 6
        ),
        "gate" to mapOf(
            ExamSkillDomain.ENG_CORE to 70,
            ExamSkillDomain.QUANT to 14,
            ExamSkillDomain.REASONING to 8,
            ExamSkillDomain.ENGLISH to 8
        ),
        "upsc-ese" to mapOf(
            ExamSkillDomain.ENG_CORE to 64,
            ExamSkillDomain.SCIENCE to 14,
            ExamSkillDomain.QUANT to 10,
            ExamSkillDomain.CURRENT_AFFAIRS to 8,
            ExamSkillDomain.DESCRIPTIVE to 4
        ),
        "isro" to mapOf(
            ExamSkillDomain.ENG_CORE to 78,
            ExamSkillDomain.QUANT to 12,
            ExamSkillDomain.REASONING to 10
        ),
        "drdo" to mapOf(
            ExamSkillDomain.ENG_CORE to 72,
            ExamSkillDomain.QUANT to 14,
            ExamSkillDomain.REASONING to 14
        ),
        "jee-main" to mapOf(
            ExamSkillDomain.ENG_CORE to 34,
            ExamSkillDomain.SCIENCE to 44,
            ExamSkillDomain.QUANT to 22
        ),
        "neet-ug" to mapOf(
            ExamSkillDomain.SCIENCE to 100
        ),
        "ugc-net" to mapOf(
            ExamSkillDomain.SPECIAL to 66,
            ExamSkillDomain.REASONING to 10,
            ExamSkillDomain.QUANT to 8,
            ExamSkillDomain.ENGLISH to 8,
            ExamSkillDomain.CURRENT_AFFAIRS to 8
        ),
        "ctet" to mapOf(
            ExamSkillDomain.SPECIAL to 44,
            ExamSkillDomain.ENGLISH to 24,
            ExamSkillDomain.QUANT to 16,
            ExamSkillDomain.SCIENCE to 16
        ),
        "cuet-ug" to mapOf(
            ExamSkillDomain.SPECIAL to 50,
            ExamSkillDomain.ENGLISH to 24,
            ExamSkillDomain.QUANT to 14,
            ExamSkillDomain.REASONING to 12
        ),
        "cuet-pg" to mapOf(
            ExamSkillDomain.SPECIAL to 65,
            ExamSkillDomain.ENGLISH to 15,
            ExamSkillDomain.QUANT to 10,
            ExamSkillDomain.REASONING to 10
        )
    )

    private fun rawVectorFor(familyId: String, title: String = ""): Map<ExamSkillDomain, Int> {
        specificVectors[familyId.lowercase()]?.let { return it }
        return when (ExamIntelligenceCatalog.archetypeFor(familyId, title)) {
            ExamRoleArchetype.OFFICER -> mapOf(
                ExamSkillDomain.POLITY to 20,
                ExamSkillDomain.HISTORY_GEO to 22,
                ExamSkillDomain.ECONOMY to 14,
                ExamSkillDomain.SCIENCE to 10,
                ExamSkillDomain.CURRENT_AFFAIRS to 14,
                ExamSkillDomain.DESCRIPTIVE to 8,
                ExamSkillDomain.SPECIAL to 12
            )
            ExamRoleArchetype.POLICE -> mapOf(
                ExamSkillDomain.REASONING to 26,
                ExamSkillDomain.QUANT to 24,
                ExamSkillDomain.ENGLISH to 20,
                ExamSkillDomain.POLITY to 10,
                ExamSkillDomain.HISTORY_GEO to 10,
                ExamSkillDomain.CURRENT_AFFAIRS to 10
            )
            ExamRoleArchetype.DEFENCE -> mapOf(
                ExamSkillDomain.QUANT to 28,
                ExamSkillDomain.ENGLISH to 26,
                ExamSkillDomain.SCIENCE to 16,
                ExamSkillDomain.HISTORY_GEO to 12,
                ExamSkillDomain.POLITY to 10,
                ExamSkillDomain.CURRENT_AFFAIRS to 8
            )
            ExamRoleArchetype.BANKING -> mapOf(
                ExamSkillDomain.REASONING to 28,
                ExamSkillDomain.QUANT to 28,
                ExamSkillDomain.ENGLISH to 22,
                ExamSkillDomain.ECONOMY to 14,
                ExamSkillDomain.CURRENT_AFFAIRS to 6,
                ExamSkillDomain.COMPUTER to 2
            )
            ExamRoleArchetype.RAILWAY -> mapOf(
                ExamSkillDomain.QUANT to 28,
                ExamSkillDomain.REASONING to 28,
                ExamSkillDomain.SCIENCE to 18,
                ExamSkillDomain.HISTORY_GEO to 10,
                ExamSkillDomain.POLITY to 8,
                ExamSkillDomain.CURRENT_AFFAIRS to 8
            )
            ExamRoleArchetype.ENGINEERING, ExamRoleArchetype.PSU_ENERGY -> mapOf(
                ExamSkillDomain.ENG_CORE to 66,
                ExamSkillDomain.QUANT to 14,
                ExamSkillDomain.REASONING to 10,
                ExamSkillDomain.ENGLISH to 6,
                ExamSkillDomain.SCIENCE to 4
            )
            ExamRoleArchetype.ACADEMIA -> mapOf(
                ExamSkillDomain.SPECIAL to 62,
                ExamSkillDomain.REASONING to 12,
                ExamSkillDomain.ENGLISH to 10,
                ExamSkillDomain.QUANT to 8,
                ExamSkillDomain.CURRENT_AFFAIRS to 8
            )
            ExamRoleArchetype.MEDICAL -> mapOf(
                ExamSkillDomain.SCIENCE to 45,
                ExamSkillDomain.SPECIAL to 55
            )
            ExamRoleArchetype.LAW_JUDICIARY -> mapOf(
                ExamSkillDomain.SPECIAL to 50,
                ExamSkillDomain.POLITY to 22,
                ExamSkillDomain.ENGLISH to 14,
                ExamSkillDomain.CURRENT_AFFAIRS to 14
            )
            ExamRoleArchetype.PRIVATE_TECH -> mapOf(
                ExamSkillDomain.ENG_CORE to 46,
                ExamSkillDomain.QUANT to 22,
                ExamSkillDomain.REASONING to 18,
                ExamSkillDomain.ENGLISH to 14
            )
            ExamRoleArchetype.CENTRAL_STAFF -> mapOf(
                ExamSkillDomain.QUANT to 26,
                ExamSkillDomain.ENGLISH to 26,
                ExamSkillDomain.REASONING to 24,
                ExamSkillDomain.POLITY to 8,
                ExamSkillDomain.HISTORY_GEO to 6,
                ExamSkillDomain.CURRENT_AFFAIRS to 6,
                ExamSkillDomain.COMPUTER to 4
            )
        }
    }

    /**
     * Strictly normalizes every exam syllabus vector so its integer domain weights sum to 100.
     */
    fun skillVectorFor(familyId: String, title: String = ""): Map<ExamSkillDomain, Int> {
        val raw = rawVectorFor(familyId, title).filterValues { it > 0 }
        val total = raw.values.sum()
        if (total == 100 || total <= 0) return raw

        val scaled = raw.mapValues { (_, v) -> (v * 100.0 / total) }
        val floored = scaled.mapValues { (_, d) -> d.toInt() }.toMutableMap()
        var remainder = 100 - floored.values.sum()
        val byFraction = scaled.entries.sortedByDescending { it.value - it.value.toInt() }
        var idx = 0
        while (remainder > 0 && byFraction.isNotEmpty()) {
            val key = byFraction[idx % byFraction.size].key
            floored[key] = (floored[key] ?: 0) + 1
            remainder--
            idx++
        }
        return floored
    }

    /**
     * Returns the core domains (>= 10% weightage, or top 4) for quick "I'm preparing for X" preset selection.
     */
    fun coreDomainsForExam(familyId: String, title: String = ""): Set<ExamSkillDomain> {
        val vec = skillVectorFor(familyId, title)
        val core = vec.filterValues { it >= 10 }.keys
        return if (core.isNotEmpty()) core else vec.entries.sortedByDescending { it.value }.take(4).map { it.key }.toSet()
    }

    /**
     * Computes exact personal syllabus readiness against [studiedDomains] for a single exam.
     * sum(coveredBreakdown) == overlapPercent
     * sum(gapBreakdown) == 100 - overlapPercent
     */
    fun computePersonalCoverage(
        studiedDomains: Set<ExamSkillDomain>,
        candidateFamilyId: String,
        candidateTitle: String = ""
    ): SyllabusOverlapScore {
        val vec = skillVectorFor(candidateFamilyId, candidateTitle)
        val covered = mutableListOf<DomainWeightBreakdown>()
        val gap = mutableListOf<DomainWeightBreakdown>()

        vec.entries
            .sortedByDescending { it.value }
            .forEach { (domain, weight) ->
                val row = DomainWeightBreakdown(
                    domain = domain,
                    label = domain.shortLabel,
                    weightPercent = weight
                )
                if (domain in studiedDomains) {
                    covered += row
                } else {
                    gap += row
                }
            }

        val coveragePct = covered.sumOf { it.weightPercent }.coerceIn(0, 100)
        return SyllabusOverlapScore(
            overlapPercent = coveragePct,
            sharedDomains = covered.map { "${it.label} ${it.weightPercent}%" },
            extraDomains = gap.map { "${it.label} ${it.weightPercent}%" },
            coveredBreakdown = covered,
            gapBreakdown = gap,
            isPersonalCoverage = true
        )
    }

    /**
     * Computes exact normalized syllabus overlap between [targetFamilyId] and [candidateFamilyId].
     * Uses exact histogram intersection: overlap% = sum(min(W_A[d], W_B[d])).
     * Both coveredBreakdown (sum == overlap%) and gapBreakdown (sum == 100 - overlap%) add up to 100%.
     */
    fun computeOverlap(
        targetFamilyId: String,
        candidateFamilyId: String,
        targetTitle: String = "",
        candidateTitle: String = ""
    ): SyllabusOverlapScore {
        val vecB = skillVectorFor(candidateFamilyId, candidateTitle)
        if (targetFamilyId.equals(candidateFamilyId, ignoreCase = true)) {
            val all = vecB.entries
                .sortedByDescending { it.value }
                .map { DomainWeightBreakdown(it.key, it.key.shortLabel, it.value) }
            return SyllabusOverlapScore(
                overlapPercent = 100,
                sharedDomains = all.map { "${it.label} ${it.weightPercent}%" },
                extraDomains = emptyList(),
                coveredBreakdown = all,
                gapBreakdown = emptyList(),
                isPersonalCoverage = false
            )
        }
        val vecA = skillVectorFor(targetFamilyId, targetTitle)

        val shared = mutableListOf<DomainWeightBreakdown>()
        val extra = mutableListOf<DomainWeightBreakdown>()

        ExamSkillDomain.entries.forEach { domain ->
            val a = vecA[domain] ?: 0
            val b = vecB[domain] ?: 0
            val common = min(a, b)
            val neededExtra = (b - a).coerceAtLeast(0)
            if (common > 0) {
                shared += DomainWeightBreakdown(domain, domain.shortLabel, common)
            }
            if (neededExtra > 0) {
                extra += DomainWeightBreakdown(domain, domain.shortLabel, neededExtra)
            }
        }

        val sortedShared = shared.sortedByDescending { it.weightPercent }
        val sortedExtra = extra.sortedByDescending { it.weightPercent }
        val pct = sortedShared.sumOf { it.weightPercent }.coerceIn(0, 100)

        return SyllabusOverlapScore(
            overlapPercent = pct,
            sharedDomains = sortedShared.map { "${it.label} ${it.weightPercent}%" },
            extraDomains = sortedExtra.map { "${it.label} ${it.weightPercent}%" },
            coveredBreakdown = sortedShared,
            gapBreakdown = sortedExtra,
            isPersonalCoverage = false
        )
    }

    /**
     * Ranks exams either by:
     * - [OverlapRadarMode.PERSONAL_COVERAGE] when [studiedDomains] is non-empty and mode allows it
     * - [OverlapRadarMode.EXAM_COMPARISON] comparing against [targetFamilyId]
     */
    fun buildOverlapRadar(
        targetFamilyId: String,
        deadlines: List<DeadlineRowUi>,
        families: List<FamilySummaryUi>,
        profile: StudentProfile,
        studiedDomains: Set<ExamSkillDomain> = emptySet(),
        mode: OverlapRadarMode = if (studiedDomains.isNotEmpty()) OverlapRadarMode.PERSONAL_COVERAGE else OverlapRadarMode.EXAM_COMPARISON,
        eligibleOnly: Boolean = false,
        limit: Int = 10
    ): List<OverlapCandidateUi> {
        val validDeadlines = deadlines
            .filter { d ->
                !d.isSample &&
                    d.kind !in setOf("admit_card", "result", "answer_key") &&
                    d.stage !in setOf("admit_card", "result", "answer_key")
            }
            .groupBy { it.familyId }
            .mapValues { (_, list) -> list.minByOrNull { it.daysLeft }!! }

        val candidateIds = linkedSetOf<String>()
        validDeadlines.keys.forEach { candidateIds += it }
        listOf(
            "upsc-cse", "upsc-capf", "upsc-cds", "upsc-nda", "upsc-ese",
            "gate", "ibps-po", "ibps-clerk", "ibps-rrb", "sbi-po",
            "ssc-cgl", "ssc-chsl", "ssc-gd", "rrb-ntpc", "uppsc", "ugc-net", "ctet"
        ).forEach { id ->
            if (families.any { it.id == id }) candidateIds += id
        }

        val usePersonal = mode == OverlapRadarMode.PERSONAL_COVERAGE && studiedDomains.isNotEmpty()
        if (!usePersonal) {
            candidateIds.remove(targetFamilyId)
        }

        val familyMap = families.associateBy { it.id }

        val rows = candidateIds.mapNotNull { candId ->
            val dl = validDeadlines[candId]
            val fam = familyMap[candId]
            if (dl == null && fam == null) return@mapNotNull null

            val title = dl?.title ?: fam?.name.orEmpty()
            val cleanName = cleanExamLabel(dl?.familyName ?: fam?.name ?: candId)

            val intel = ExamIntelligenceCatalog.get(candId, title)
            val eval = ExamIntelligenceCatalog.evaluateEligibility(profile, intel)
            val isEligible = !profile.isConfigured || eval.status == EligibilityStatus.ELIGIBLE
            if (eligibleOnly && !isEligible) return@mapNotNull null

            val score = if (usePersonal) {
                computePersonalCoverage(studiedDomains, candId, title)
            } else {
                computeOverlap(targetFamilyId, candId, candidateTitle = title)
            }

            if (!usePersonal && score.overlapPercent < 20) return@mapNotNull null
            if (usePersonal && score.overlapPercent == 0) return@mapNotNull null

            val eligibilitySummary = when (eval.status) {
                EligibilityStatus.PROFILE_NOT_SET -> "Set DOB above"
                EligibilityStatus.ELIGIBLE -> {
                    val maxAge = eval.effectiveMaxAge
                    if (maxAge == null) "Eligible · No upper age"
                    else "Eligible · Max $maxAge yrs"
                }
                EligibilityStatus.CHECK_NOTES -> "Check notes"
                EligibilityStatus.INELIGIBLE -> eval.reasons.firstOrNull {
                    it.startsWith("Requires") || it.startsWith("Minimum") || it.startsWith("Upper")
                }?.substringBefore(" (")?.take(28) ?: "Not eligible"
            }

            OverlapCandidateUi(
                familyId = candId,
                familyName = cleanName,
                orgAbbr = dl?.orgAbbr ?: fam?.orgAbbr ?: candId.uppercase(),
                slug = dl?.slug,
                noticeId = dl?.noticeId,
                eventDateIso = dl?.eventDateIso,
                eventDateHuman = dl?.eventDateHuman,
                stageLabel = dl?.stageLabel,
                daysLeft = dl?.daysLeft,
                overlapPercent = score.overlapPercent,
                sharedDomains = score.sharedDomains,
                extraDomains = score.extraDomains,
                coveredBreakdown = score.coveredBreakdown,
                gapBreakdown = score.gapBreakdown,
                isPersonalMode = usePersonal,
                archetype = intel.archetype,
                eligibilityStatus = eval.status,
                eligibilitySummary = eligibilitySummary,
                isEligible = isEligible
            )
        }

        return rows.sortedWith(
            compareByDescending<OverlapCandidateUi> { it.isEligible }
                .thenByDescending { it.overlapPercent }
                .thenByDescending { it.daysLeft != null }
                .thenBy { it.daysLeft ?: Int.MAX_VALUE }
        ).take(limit)
    }

    /**
     * Full Eligibility & Age Margin Matrix across live upcoming exams + flagship benchmarks.
     */
    fun buildEligibilityMatrix(
        profile: StudentProfile,
        cutoffDate: LocalDate,
        deadlines: List<DeadlineRowUi>,
        families: List<FamilySummaryUi>
    ): List<EligibilityExamRowUi> {
        val validDeadlines = deadlines
            .filter { d ->
                !d.isSample &&
                    d.kind !in setOf("admit_card", "result", "answer_key") &&
                    d.stage !in setOf("admit_card", "result", "answer_key")
            }
            .groupBy { it.familyId }
            .mapValues { (_, list) -> list.minByOrNull { it.daysLeft }!! }

        val ids = linkedSetOf<String>()
        validDeadlines.keys.forEach { ids += it }
        listOf(
            "upsc-cse", "upsc-capf", "upsc-cds", "upsc-nda", "upsc-ese", "afcat",
            "ssc-cgl", "ssc-chsl", "ssc-gd", "ssc-cpo", "ssc-je",
            "ibps-po", "ibps-clerk", "ibps-rrb", "sbi-po", "sbi-clerk", "rbi-grade-b",
            "rrb-ntpc", "rrb-alp", "gate", "isro", "drdo", "jee-main", "neet-ug", "neet-pg", "aiims",
            "uppsc", "bpsc", "mppsc", "rpsc", "mpsc-mh", "wbpsc", "tnpsc",
            "ugc-net", "ctet", "cuet-ug", "cuet-pg"
        ).forEach { id ->
            if (families.any { it.id == id } || id in specificVectors) ids += id
        }

        val familyMap = families.associateBy { it.id }
        val dob = IstTime.parseIsoDate(profile.dobIso)
        val exactAgeYears = if (dob != null && !dob.isAfter(cutoffDate)) Period.between(dob, cutoffDate).years else null

        return ids.mapNotNull { famId ->
            val dl = validDeadlines[famId]
            val fam = familyMap[famId]
            val title = dl?.title ?: fam?.name ?: return@mapNotNull null
            val cleanName = cleanExamLabel(dl?.familyName ?: fam?.name ?: famId)
            val orgAbbr = dl?.orgAbbr ?: fam?.orgAbbr ?: famId.uppercase()

            val intel = ExamIntelligenceCatalog.get(famId, title)
            val eval = ExamIntelligenceCatalog.evaluateEligibility(profile, intel, cutoffDate)
            val maxAge = eval.effectiveMaxAge
            val yearsMargin = if (exactAgeYears != null && maxAge != null) maxAge - exactAgeYears else null

            val marginLabel = when {
                eval.status == EligibilityStatus.PROFILE_NOT_SET -> "Set DOB"
                eval.status == EligibilityStatus.CHECK_NOTES -> "Check DOB"
                eval.status == EligibilityStatus.INELIGIBLE -> {
                    when {
                        exactAgeYears != null && exactAgeYears < intel.eligibility.minAge ->
                            "Wait ${intel.eligibility.minAge - exactAgeYears}y (min ${intel.eligibility.minAge})"
                        yearsMargin != null && yearsMargin < 0 ->
                            "Over by ${-yearsMargin}y (max $maxAge)"
                        eval.reasons.any { it.startsWith("Requires ") && it.contains("degree") } -> {
                            val reqStream = intel.eligibility.allowedStreams?.firstOrNull()
                            if (reqStream != null) "Need ${ExamIntelligenceCatalog.streamDisplayName(reqStream)}"
                            else "Need ${intel.eligibility.minQualification.shortLabel}"
                        }
                        else -> "Need ${intel.eligibility.minQualification.shortLabel}"
                    }
                }
                maxAge == null -> "No upper age cap"
                yearsMargin != null && yearsMargin == 0 -> "Final year (max $maxAge)"
                yearsMargin != null -> "${yearsMargin}y left (max $maxAge)"
                else -> "Eligible"
            }

            EligibilityExamRowUi(
                familyId = famId,
                familyName = cleanName,
                orgAbbr = orgAbbr,
                archetype = intel.archetype,
                status = eval.status,
                isEligible = eval.status == EligibilityStatus.ELIGIBLE,
                minAge = intel.eligibility.minAge,
                effectiveMaxAge = maxAge,
                yearsMarginLeft = yearsMargin,
                marginLabel = marginLabel,
                detailReason = eval.reasons.firstOrNull { !it.startsWith("Qualification matched") }
                    ?: eval.reasons.firstOrNull().orEmpty(),
                slug = dl?.slug,
                daysLeft = dl?.daysLeft,
                eventDateHuman = dl?.eventDateHuman
            )
        }.sortedWith(
            compareByDescending<EligibilityExamRowUi> { it.isEligible }
                .thenByDescending { it.daysLeft != null }
                .thenBy { it.daysLeft ?: Int.MAX_VALUE }
                .thenBy { it.familyName }
        )
    }

    private fun cleanExamLabel(raw: String): String = raw
        .replace(Regex("\\s*\\([^)]*\\)"), "")
        .replace("Recruitment", "", ignoreCase = true)
        .replace("Examination", "", ignoreCase = true)
        .replace(Regex("\\s+"), " ")
        .trim()

    /**
     * Quick eligible exam count for onboarding and top Eligibility summary bar.
     */
    fun countEligibleUpcomingExams(
        profile: StudentProfile,
        deadlines: List<DeadlineRowUi>
    ): Int {
        val uniqueDeadlines = deadlines
            .filter { d ->
                !d.isSample &&
                    d.kind !in setOf("admit_card", "result", "answer_key") &&
                    d.stage !in setOf("admit_card", "result", "answer_key")
            }
            .distinctBy { it.familyId }

        return uniqueDeadlines.count { d ->
            val intel = ExamIntelligenceCatalog.get(d.familyId, d.title)
            ExamIntelligenceCatalog.evaluateEligibility(profile, intel).status == EligibilityStatus.ELIGIBLE
        }
    }

    /**
     * Suggests the best default primary target exam for a given StudentProfile.
     */
    fun suggestDefaultTarget(
        profile: StudentProfile,
        deadlines: List<DeadlineRowUi>
    ): String {
        val eligibleDeadlines = deadlines
            .filter { !it.isSample && it.kind !in setOf("admit_card", "result", "answer_key") }
            .distinctBy { it.familyId }
            .filter { d ->
                val intel = ExamIntelligenceCatalog.get(d.familyId, d.title)
                !profile.isConfigured || ExamIntelligenceCatalog.evaluateEligibility(profile, intel).status == EligibilityStatus.ELIGIBLE
            }

        return when (profile.qualification) {
            QualificationLevel.BTECH_SCIENCE ->
                eligibleDeadlines.firstOrNull { it.familyId in setOf("gate", "upsc-ese", "upsc-cse") }?.familyId
            QualificationLevel.POSTGRAD ->
                eligibleDeadlines.firstOrNull { it.familyId in setOf("ugc-net", "upsc-cse", "gate") }?.familyId
            QualificationLevel.TWELFTH, QualificationLevel.TENTH ->
                eligibleDeadlines.firstOrNull { it.familyId in setOf("upsc-nda", "jee-main", "ssc-gd", "rrb-ntpc") }?.familyId
            else ->
                eligibleDeadlines.firstOrNull { it.familyId in setOf("upsc-cse", "ibps-rrb", "ibps-clerk", "upsc-cds") }?.familyId
        } ?: eligibleDeadlines.firstOrNull()?.familyId ?: "upsc-cse"
    }
}
