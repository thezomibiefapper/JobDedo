package com.example.data.model

import com.example.notify.IstTime
import com.example.ui.components.ExamRoleArchetype
import java.time.LocalDate
import java.time.Period

enum class QualificationLevel(val rank: Int, val label: String, val shortLabel: String) {
    TENTH(1, "10th Pass (Matric)", "10th"),
    TWELFTH(2, "12th Pass (Higher Secondary)", "12th"),
    DIPLOMA(3, "Diploma / ITI", "Diploma"),
    GRADUATE(4, "Graduate (BA / BSc / BCom / Any)", "Graduate"),
    BTECH_SCIENCE(5, "B.Tech / BE / B.Sc (Hons)", "B.Tech/BE"),
    POSTGRAD(6, "Postgraduate (MA / MSc / MTech)", "Postgrad"),
    MEDICAL_MBBS(7, "MBBS / Medical Degree", "MBBS")
}

enum class ReservationCategory(val code: String, val label: String, val standardAgeRelaxationYears: Int) {
    GENERAL("GEN", "General / UR", 0),
    EWS("EWS", "EWS", 0),
    OBC("OBC", "OBC (NCL)", 3),
    SC("SC", "SC", 5),
    ST("ST", "ST", 5),
    PWBD("PwBD", "PwBD", 10)
}

/**
 * Exact degree / stream matching the website's 28-code degree model.
 */
enum class DegreeSpecialisation(
    val code: String,
    val label: String,
    val shortLabel: String,
    val level: QualificationLevel,
    val stream: String
) {
    BA("ba", "B.A. - Bachelor of Arts", "B.A.", QualificationLevel.GRADUATE, "arts"),
    BCOM("bcom", "B.Com. - Bachelor of Commerce", "B.Com.", QualificationLevel.GRADUATE, "commerce"),
    BSC("bsc", "B.Sc. - Bachelor of Science", "B.Sc.", QualificationLevel.GRADUATE, "science"),
    BCA("bca", "BCA - Computer Applications", "BCA", QualificationLevel.GRADUATE, "computer"),
    BBA("bba", "BBA / BMS - Management", "BBA", QualificationLevel.GRADUATE, "management"),
    BTECH("btech", "B.E. / B.Tech - Engineering", "B.Tech", QualificationLevel.BTECH_SCIENCE, "engineering"),
    MBBS("mbbs", "MBBS / BDS - Medicine", "MBBS", QualificationLevel.MEDICAL_MBBS, "medical"),
    NURSING("nursing", "B.Sc. Nursing / Allied Health", "Nursing", QualificationLevel.MEDICAL_MBBS, "medical"),
    LLB("llb", "LLB - Law", "LLB", QualificationLevel.GRADUATE, "law"),
    BED("bed", "B.Ed / D.El.Ed - Teaching", "B.Ed", QualificationLevel.GRADUATE, "teaching"),
    OTHER_UG("other-ug", "Other Bachelor's degree", "Other UG", QualificationLevel.GRADUATE, "any"),
    MA("ma", "M.A. - Master of Arts", "M.A.", QualificationLevel.POSTGRAD, "arts"),
    MCOM("mcom", "M.Com. - Master of Commerce", "M.Com.", QualificationLevel.POSTGRAD, "commerce"),
    MSC("msc", "M.Sc. - Master of Science", "M.Sc.", QualificationLevel.POSTGRAD, "science"),
    MBA("mba", "MBA / PGDM - Management", "MBA", QualificationLevel.POSTGRAD, "management"),
    MCA("mca", "MCA - Computer Applications", "MCA", QualificationLevel.POSTGRAD, "computer"),
    MTECH("mtech", "M.E. / M.Tech", "M.Tech", QualificationLevel.POSTGRAD, "engineering"),
    PG_MEDICAL("md", "MD / MS / PG Medical", "MD/MS", QualificationLevel.MEDICAL_MBBS, "medical"),
    LLM("llm", "LLM - Master of Law", "LLM", QualificationLevel.POSTGRAD, "law"),
    MED("med", "M.Ed - Master of Education", "M.Ed", QualificationLevel.POSTGRAD, "teaching"),
    PHD("phd", "Ph.D / Research", "Ph.D", QualificationLevel.POSTGRAD, "any"),
    OTHER_PG("other-pg", "Other Master's degree", "Other PG", QualificationLevel.POSTGRAD, "any"),
    TENTH_PASS("10th", "Class 10 (Matriculation)", "10th", QualificationLevel.TENTH, "general"),
    TWELFTH_ARTS("12th-arts", "Class 12 - Arts / Humanities", "12th Arts", QualificationLevel.TWELFTH, "arts"),
    TWELFTH_COMMERCE("12th-commerce", "Class 12 - Commerce", "12th Commerce", QualificationLevel.TWELFTH, "commerce"),
    TWELFTH_SCIENCE("12th-science", "Class 12 - Science", "12th Science", QualificationLevel.TWELFTH, "science"),
    ITI("iti", "ITI Trade Certificate", "ITI", QualificationLevel.DIPLOMA, "vocational"),
    POLYTECHNIC("diploma", "Polytechnic Diploma", "Diploma", QualificationLevel.DIPLOMA, "engineering");

    companion object {
        fun fromCode(code: String?): DegreeSpecialisation? =
            entries.firstOrNull { it.code.equals(code?.trim(), ignoreCase = true) }

        fun forLevel(level: QualificationLevel): List<DegreeSpecialisation> =
            entries.filter { it.level == level }

        fun defaultFor(level: QualificationLevel): DegreeSpecialisation =
            when (level) {
                QualificationLevel.TENTH -> TENTH_PASS
                QualificationLevel.TWELFTH -> TWELFTH_SCIENCE
                QualificationLevel.DIPLOMA -> POLYTECHNIC
                QualificationLevel.GRADUATE -> BA
                QualificationLevel.BTECH_SCIENCE -> BTECH
                QualificationLevel.POSTGRAD -> MA
                QualificationLevel.MEDICAL_MBBS -> MBBS
            }
    }
}

data class StudentProfile(
    val dobIso: String = "", // YYYY-MM-DD (empty if not configured)
    val qualification: QualificationLevel = QualificationLevel.GRADUATE,
    val category: ReservationCategory = ReservationCategory.GENERAL,
    val homeStateCode: String? = null,
    val degreeCode: String = ""
) {
    val isConfigured: Boolean get() = dobIso.isNotBlank() && IstTime.parseIsoDate(dobIso) != null

    val degree: DegreeSpecialisation get() = DegreeSpecialisation.fromCode(degreeCode)
        ?: DegreeSpecialisation.defaultFor(qualification)

    val stream: String get() = degree.stream
}

data class ExamStagePattern(
    val name: String,
    val mode: String,
    val marks: String,
    val duration: String,
    val negativeMarking: String
)

data class SyllabusUnit(
    val id: String,
    val title: String,
    val subtopics: String,
    val weightageHint: String
)

data class ExamEligibilitySpec(
    val minQualification: QualificationLevel,
    val qualificationSummary: String,
    val minAge: Int,
    val maxAgeGeneral: Int?, // null = no upper age limit
    val ageCutoffRule: String,
    val attemptsGeneral: String,
    val applicationFee: String,
    val specialRequirements: List<String>
)

data class ExamIntelligence(
    val familyId: String,
    val archetype: ExamRoleArchetype,
    val roleTagline: String,
    val payScaleHint: String,
    val eligibility: ExamEligibilitySpec,
    val pattern: List<ExamStagePattern>,
    val syllabusUnits: List<SyllabusUnit>,
    val officialSyllabusUrl: String
)

enum class EligibilityStatus { ELIGIBLE, CHECK_NOTES, INELIGIBLE, PROFILE_NOT_SET }

data class EligibilityEvaluation(
    val status: EligibilityStatus,
    val badgeText: String,
    val ageYearsMonthsDays: String?,
    val effectiveMaxAge: Int?,
    val reasons: List<String>
)

object ExamIntelligenceCatalog {

    fun archetypeFor(familyId: String, title: String = ""): ExamRoleArchetype {
        val id = familyId.lowercase()
        val t = title.lowercase()
        return when {
            id in setOf("tcs-nqt", "infosys-careers", "private-tech-corp", "apprentice-india") ||
                t.contains("tcs") || t.contains("infosys") || t.contains("off-campus") || t.contains("apprentice") ->
                ExamRoleArchetype.PRIVATE_TECH
            id in setOf("high-court-jobs") || t.contains("high court") || t.contains("supreme court") ||
                t.contains("judge") || t.contains("judicial") || t.contains("clat") || t.contains("llb") ->
                ExamRoleArchetype.LAW_JUDICIARY
            id in setOf("ongc", "iocl", "ntpc", "bhel", "pgcil", "bel", "hal", "gail", "hpcl-bpcl", "coal-india", "sail-nmdc", "nhpc-nlc", "barc-npcil", "psu-recruitments") ||
                t.contains("psu") || t.contains("ongc") || t.contains("iocl") || t.contains("bhel") || t.contains("bel ") || t.contains("ntpc ") || t.contains("powergrid") ->
                ExamRoleArchetype.PSU_ENERGY
            id in setOf("upsc-capf", "ssc-gd", "ssc-cpo", "capf-paramilitary", "up-police", "tnusrb", "wbprb", "rpf") ||
                t.contains("police") || t.contains("constable") || t.contains("sub-inspector") || t.contains("capf") || t.contains("cpo") || t.contains("crpf") || t.contains("bsf") ->
                ExamRoleArchetype.POLICE
            id in setOf("upsc-cds", "upsc-nda", "afcat", "coast-guard", "agniveer-army", "agniveer-navy", "agniveer-airforce") ||
                t.contains("army") || t.contains("navy") || t.contains("air force") || t.contains("coast guard") || t.contains("defence") || t.contains("agniveer") ->
                ExamRoleArchetype.DEFENCE
            id in setOf("gate", "jee-main", "upsc-ese", "isro", "drdo", "ssc-je", "nielit-cdac", "csir-net") ||
                t.contains("engineer") || t.contains("gate") || t.contains("scientist") || t.contains("isro") || t.contains("drdo") ->
                ExamRoleArchetype.ENGINEERING
            id in setOf("ibps-po", "ibps-clerk", "ibps-rrb", "ibps-so", "sbi-po", "sbi-clerk", "sbi-so", "rbi-grade-b", "rbi-assistant", "nabard", "sebi-rbi-reg", "lic-insurance", "bank-so-local", "private-banks") ||
                t.contains("bank") || t.contains("rbi") || t.contains("sbi") || t.contains("ibps") || t.contains("exim") || t.contains("sebi") || t.contains("lic") || t.contains("nabard") ->
                ExamRoleArchetype.BANKING
            id in setOf("rrb-ntpc", "rrb-group-d", "rrb-alp", "rrb-je", "metro-rail") ||
                t.contains("railway") || t.contains("rrb") || t.contains("loco") || t.contains("metro") ->
                ExamRoleArchetype.RAILWAY
            id in setOf("neet-ug", "neet-pg", "aiims", "nhm-esic-jipmer", "esic") ||
                t.contains("medical") || t.contains("nursing") || t.contains("neet") || t.contains("aiims") || t.contains("norcet") || t.contains("jipmer") || t.contains("esic") ->
                ExamRoleArchetype.MEDICAL
            id in setOf("ugc-net", "ctet", "cuet-ug", "cuet-pg", "kvs-nvs-emrs", "iit-nit-faculty", "state-tet") ||
                t.contains("teacher") || t.contains("net") || t.contains("cuet") || t.contains("professor") || t.contains("kvs") || t.contains("tet") ->
                ExamRoleArchetype.ACADEMIA
            id in setOf(
                "upsc-cse", "uppsc", "mppsc", "rpsc", "gpsc", "tnpsc", "appsc", "tgpsc", "keralapsc",
                "kpsc-ka", "mpsc-mh", "opsc", "wbpsc", "ppsc", "hpsc", "hppsc", "jpsc", "ukpsc", "bpsc",
                "cgpsc", "apsc-assam", "arpsc", "goapsc", "manipur-psc", "meghalayapsc", "mzpsc", "npsc", "spsc", "tpsc"
            ) || t.contains("civil service") || t.contains("pcs") || t.contains("ias") || t.contains("psc") ->
                ExamRoleArchetype.OFFICER
            else -> ExamRoleArchetype.CENTRAL_STAFF
        }
    }

    fun evaluateEligibility(
        profile: StudentProfile,
        intel: ExamIntelligence,
        referenceDate: LocalDate = IstTime.today()
    ): EligibilityEvaluation {
        if (!profile.isConfigured) {
            return EligibilityEvaluation(
                status = EligibilityStatus.PROFILE_NOT_SET,
                badgeText = "Check eligibility",
                ageYearsMonthsDays = null,
                effectiveMaxAge = intel.eligibility.maxAgeGeneral,
                reasons = listOf("Set your DOB, qualification & category in Tools for instant automatic eligibility badges.")
            )
        }

        val dob = IstTime.parseIsoDate(profile.dobIso) ?: return EligibilityEvaluation(
            EligibilityStatus.PROFILE_NOT_SET, "Check eligibility", null, intel.eligibility.maxAgeGeneral, emptyList()
        )
        val period = Period.between(dob, referenceDate)
        val exactAgeStr = "${period.years}y ${period.months}m ${period.days}d"
        val exactYears = period.years

        val reasons = mutableListOf<String>()
        var fail = false

        // 1. Qualification match
        val qualOk = when (intel.eligibility.minQualification) {
            QualificationLevel.MEDICAL_MBBS -> profile.qualification == QualificationLevel.MEDICAL_MBBS
            QualificationLevel.BTECH_SCIENCE -> profile.qualification.rank >= QualificationLevel.BTECH_SCIENCE.rank ||
                profile.qualification == QualificationLevel.GRADUATE
            else -> profile.qualification.rank >= intel.eligibility.minQualification.rank
        }
        if (!qualOk) {
            fail = true
            reasons += "Requires ${intel.eligibility.minQualification.label} (your profile: ${profile.qualification.shortLabel})."
        } else {
            reasons += "Qualification matched (${profile.qualification.shortLabel} meets ${intel.eligibility.minQualification.shortLabel})."
        }

        // 2. Age check with DoPT category relaxation
        val relaxation = if (intel.eligibility.maxAgeGeneral != null) profile.category.standardAgeRelaxationYears else 0
        val effectiveMax = intel.eligibility.maxAgeGeneral?.plus(relaxation)

        if (exactYears < intel.eligibility.minAge) {
            fail = true
            reasons += "Minimum age is ${intel.eligibility.minAge} yrs (you are $exactAgeStr)."
        } else if (effectiveMax != null && exactYears > effectiveMax) {
            fail = true
            reasons += "Upper age limit for ${profile.category.code} is $effectiveMax yrs (you are $exactAgeStr)."
        } else {
            val limitDesc = if (effectiveMax == null) "no upper age cap" else "within $effectiveMax yrs (${profile.category.code})"
            reasons += "Age eligible ($exactAgeStr · $limitDesc)."
        }

        return if (fail) {
            EligibilityEvaluation(
                status = EligibilityStatus.INELIGIBLE,
                badgeText = "Not eligible",
                ageYearsMonthsDays = exactAgeStr,
                effectiveMaxAge = effectiveMax,
                reasons = reasons
            )
        } else {
            val extraNote = intel.eligibility.specialRequirements.firstOrNull()
            val finalReasons = if (extraNote != null) reasons + "Note: $extraNote" else reasons
            EligibilityEvaluation(
                status = EligibilityStatus.ELIGIBLE,
                badgeText = "Eligible",
                ageYearsMonthsDays = exactAgeStr,
                effectiveMaxAge = effectiveMax,
                reasons = finalReasons
            )
        }
    }

    fun get(familyId: String, title: String = ""): ExamIntelligence {
        specificSpecs[familyId]?.let { return it }
        val archetype = archetypeFor(familyId, title)
        return fallbackForArchetype(familyId, archetype)
    }

    private val specificSpecs: Map<String, ExamIntelligence> = mapOf(
        "gate" to ExamIntelligence(
            familyId = "gate",
            archetype = ExamRoleArchetype.ENGINEERING,
            roleTagline = "M.Tech (IIT/NIT) · PSU Engineer · PhD Fellowship",
            payScaleHint = "PSU ₹60,000–1,80,000 · M.Tech ₹12,400/mo stipend",
            eligibility = ExamEligibilitySpec(
                minQualification = QualificationLevel.GRADUATE,
                qualificationSummary = "3rd-year or higher UG in Engineering, Technology, Science, Arts, Commerce or Humanities (GATE XH).",
                minAge = 18,
                maxAgeGeneral = null,
                ageCutoffRule = "No age limit (PSU recruitments usually cap at 26–28 yrs).",
                attemptsGeneral = "Unlimited",
                applicationFee = "₹1,800 (Gen/OBC) · ₹900 (Female / SC / ST / PwD)",
                specialRequirements = listOf(
                    "Up to two allowed paper combinations permitted.",
                    "GATE score remains valid for 3 years from result declaration."
                )
            ),
            pattern = listOf(
                ExamStagePattern("General Aptitude (GA)", "CBT (MCQ)", "15 Marks (10 Qs)", "Shared 180 min", "-1/3 (1m), -2/3 (2m)"),
                ExamStagePattern("Core Paper / XH Section", "CBT (MCQ + MSQ + NAT)", "85 Marks (55 Qs)", "Shared 180 min", "MCQ only; 0 on MSQ/NAT")
            ),
            syllabusUnits = listOf(
                SyllabusUnit("gate_ga", "General Aptitude (Verbal & Quantitative)", "Grammar, analogies, numerical computation, data interpretation, spatial aptitude", "15%"),
                SyllabusUnit("gate_math", "Engineering Mathematics / Reasoning (B1)", "Linear algebra, calculus, probability, discrete math or XH-B1 reasoning", "13–25%"),
                SyllabusUnit("gate_core1", "Core Subject Foundations", "Algorithms/DS (CS) · Networks/Signals (EC/EE) · Chosen XH Discipline (C1–C6)", "35%"),
                SyllabusUnit("gate_core2", "Systems, Design & Applied Theory", "OS/DBMS/CN (CS) · Control/Machines (EE) · Advanced Discipline Topics", "25%"),
                SyllabusUnit("gate_pyq", "10-Year PYQ & Virtual Calculator Drill", "NAT precision drills, MSQ multi-option traps, full 3-hour mocks", "High yield")
            ),
            officialSyllabusUrl = "https://gate2027.iitm.ac.in/"
        ),

        "upsc-cse" to ExamIntelligence(
            familyId = "upsc-cse",
            archetype = ExamRoleArchetype.OFFICER,
            roleTagline = "IAS · IPS · IFS · IRS (Group A Civil Services)",
            payScaleHint = "Pay Level 10 · ₹56,100–2,50,000 + Govt Allowances",
            eligibility = ExamEligibilitySpec(
                minQualification = QualificationLevel.GRADUATE,
                qualificationSummary = "Bachelor's degree in any discipline from a recognised university (final-year students may sit Prelims).",
                minAge = 21,
                maxAgeGeneral = 32,
                ageCutoffRule = "Age calculated as on 1 August of the exam year.",
                attemptsGeneral = "6 (Gen) · 9 (OBC / PwBD) · Unlimited till age limit (SC/ST)",
                applicationFee = "₹100 (Gen/OBC/EWS) · ₹0 (Female / SC / ST / PwBD)",
                specialRequirements = listOf(
                    "Indian citizen mandatory for IAS, IPS and IFS.",
                    "Physical & medical standards apply specifically for IPS & Railway services."
                )
            ),
            pattern = listOf(
                ExamStagePattern("Prelims GS Paper I", "OMR Objective", "200 Marks (100 Qs)", "120 min", "-1/3 (-0.66)"),
                ExamStagePattern("Prelims CSAT Paper II", "OMR Qualifying (33%)", "200 Marks (80 Qs)", "120 min", "-1/3 (-0.83)"),
                ExamStagePattern("Mains (9 Descriptive Papers)", "Written Pen-Paper", "1750 Marks (7 merit)", "3 hrs each", "None"),
                ExamStagePattern("Personality Test (Interview)", "UPSC Board", "275 Marks", "~35 min", "None")
            ),
            syllabusUnits = listOf(
                SyllabusUnit("upsc_polity", "Indian Polity & Governance", "Constitution, Parliament, Federalism, Judiciary, Constitutional Bodies, Laxmikanth", "18–22%"),
                SyllabusUnit("upsc_econ", "Indian Economy & Budget", "Monetary policy, RBI, fiscal deficit, inflation, Economic Survey, Agriculture", "15–18%"),
                SyllabusUnit("upsc_hist", "History, Art & Culture", "Ancient, Medieval, Modern Freedom Struggle (1857–1947), Architecture", "16%"),
                SyllabusUnit("upsc_geo", "Geography, Environment & Ecology", "Indian & World physical geography, climate change, biodiversity, mapping", "22%"),
                SyllabusUnit("upsc_sci", "Science, Tech & Current Affairs", "ISRO, biotech, AI policy, international relations, 12-month current events", "15%"),
                SyllabusUnit("upsc_csat", "CSAT Comprehension & Quant", "Reading comprehension, logical reasoning, basic numeracy (33% qualifying)", "Qualifying")
            ),
            officialSyllabusUrl = "https://upsc.gov.in/"
        ),

        "upsc-capf" to ExamIntelligence(
            familyId = "upsc-capf",
            archetype = ExamRoleArchetype.POLICE,
            roleTagline = "Assistant Commandant · BSF, CRPF, CISF, ITBP, SSB",
            payScaleHint = "Pay Level 10 · ₹56,100–1,77,500 (Gazetted Officer)",
            eligibility = ExamEligibilitySpec(
                minQualification = QualificationLevel.GRADUATE,
                qualificationSummary = "Bachelor's degree from a recognised university (both male & female candidates eligible).",
                minAge = 20,
                maxAgeGeneral = 25,
                ageCutoffRule = "Age as on 1 August of the exam year (OBC +3y, SC/ST +5y).",
                attemptsGeneral = "Unlimited within age limit",
                applicationFee = "₹200 (Gen/OBC) · ₹0 (Female / SC / ST)",
                specialRequirements = listOf(
                    "Height: 165 cm (Men), 157 cm (Women).",
                    "PET: 100m sprint (16s/18s), 800m run (3m45s/4m45s), Long Jump & Shot Put."
                )
            ),
            pattern = listOf(
                ExamStagePattern("Paper I: General Ability", "OMR Objective", "250 Marks (125 Qs)", "120 min", "-1/3"),
                ExamStagePattern("Paper II: Essays & Precis", "Descriptive Written", "200 Marks", "180 min", "None"),
                ExamStagePattern("PST / PET & Interview", "Physical + Board", "150 Marks (Interview)", "Multi-day", "Qualifying PET")
            ),
            syllabusUnits = listOf(
                SyllabusUnit("capf_polity", "Indian Polity & Internal Security", "Constitution, border security, paramilitary roles, governance", "22%"),
                SyllabusUnit("capf_sci", "General Science (NCERT 6–10)", "Physics, Chemistry, Biology conceptual questions", "20%"),
                SyllabusUnit("capf_hist", "History & Geography", "Modern Indian history, physical & Indian geography", "25%"),
                SyllabusUnit("capf_essay", "Paper II: Essays, Arguments & Reports", "Security issues, counter-argument writing, précis & grammar", "44% weight")
            ),
            officialSyllabusUrl = "https://upsc.gov.in/"
        ),

        "ssc-gd" to ExamIntelligence(
            familyId = "ssc-gd",
            archetype = ExamRoleArchetype.POLICE,
            roleTagline = "Constable (GD) · CAPFs, SSF & Assam Rifles",
            payScaleHint = "Pay Level 3 · ₹21,700–69,100",
            eligibility = ExamEligibilitySpec(
                minQualification = QualificationLevel.TENTH,
                qualificationSummary = "Matriculation (10th Pass) from any recognised board.",
                minAge = 18,
                maxAgeGeneral = 23,
                ageCutoffRule = "Age as on 1 January of exam cycle (OBC +3y, SC/ST +5y).",
                attemptsGeneral = "Unlimited within age limit",
                applicationFee = "₹100 (Gen/OBC/EWS) · ₹0 (Women / SC / ST / ESM)",
                specialRequirements = listOf(
                    "PST Height: 170 cm (Male), 157 cm (Female) with regional relaxations.",
                    "PET Race: 5 km in 24 min (Male) · 1.6 km in 8.5 min (Female)."
                )
            ),
            pattern = listOf(
                ExamStagePattern("Computer Based Exam (CBE)", "CBT Objective", "160 Marks (80 Qs)", "60 min", "-0.25"),
                ExamStagePattern("PST / PET & Medical (DME)", "Field Test", "Qualifying", "1 day", "None")
            ),
            syllabusUnits = listOf(
                SyllabusUnit("gd_reason", "General Intelligence & Reasoning", "Analogies, coding-decoding, series, mirror images, syllogism", "25%"),
                SyllabusUnit("gd_gk", "General Knowledge & Static GK", "Polity, history, geography, sports, awards, current affairs", "25%"),
                SyllabusUnit("gd_math", "Elementary Mathematics", "Percentage, ratio, profit & loss, SI/CI, time & work, mensuration", "25%"),
                SyllabusUnit("gd_lang", "English / Hindi Language", "Error spotting, fill in the blanks, synonyms, idioms, cloze test", "25%")
            ),
            officialSyllabusUrl = "https://ssc.gov.in/"
        ),

        "ssc-cgl" to ExamIntelligence(
            familyId = "ssc-cgl",
            archetype = ExamRoleArchetype.CENTRAL_STAFF,
            roleTagline = "ASO (MEA/CSS) · Income Tax Inspector · CBI / ED",
            payScaleHint = "Pay Level 4 to 8 · ₹25,500–1,51,100",
            eligibility = ExamEligibilitySpec(
                minQualification = QualificationLevel.GRADUATE,
                qualificationSummary = "Bachelor's degree from a recognised university (JSO requires 60% in 12th Maths or Stats).",
                minAge = 18,
                maxAgeGeneral = 30,
                ageCutoffRule = "18–27, 20–30 or 18–32 yrs depending on post (cutoff: 1 Aug).",
                attemptsGeneral = "Unlimited within age limit",
                applicationFee = "₹100 (Gen/OBC/EWS) · ₹0 (Women / SC / ST / PwBD / ESM)",
                specialRequirements = listOf(
                    "Computer Proficiency Test (DEST 2000 key depressions / 15 min) mandatory in Tier II.",
                    "Physical standards apply for Inspector (CBIC/CBN/CBI/NIA)."
                )
            ),
            pattern = listOf(
                ExamStagePattern("Tier I (Qualifying)", "CBT Objective", "200 Marks (100 Qs)", "60 min", "-0.50"),
                ExamStagePattern("Tier II Paper I (Merit)", "CBT + Computer + Typing", "390 Marks (130 Qs)", "135 min", "-1.00")
            ),
            syllabusUnits = listOf(
                SyllabusUnit("cgl_quant", "Quantitative Aptitude (Arithmetic + Advance)", "Trigonometry, geometry, algebra, mensuration, percentages, number system", "23%"),
                SyllabusUnit("cgl_eng", "English Comprehension & Grammar", "Active/passive, narration, vocab, idioms, RC passages, para jumbles", "35% (Tier II)"),
                SyllabusUnit("cgl_reason", "General Intelligence & Reasoning", "Syllogism, seating arrangement, number series, embedded figures", "23%"),
                SyllabusUnit("cgl_ga", "General Awareness & Current Affairs", "Static GK, Indian Constitution, modern history, economics, science", "19%"),
                SyllabusUnit("cgl_comp", "Computer Knowledge & Typing (DEST)", "CPU/Memory, MS Office, networking, cyber security + 27 WPM typing", "Qualifying")
            ),
            officialSyllabusUrl = "https://ssc.gov.in/"
        ),

        "ugc-net" to ExamIntelligence(
            familyId = "ugc-net",
            archetype = ExamRoleArchetype.ACADEMIA,
            roleTagline = "Junior Research Fellowship (JRF) · Assistant Professor · PhD",
            payScaleHint = "JRF ₹37,000–42,000/mo + HRA · Asst Prof Level 10",
            eligibility = ExamEligibilitySpec(
                minQualification = QualificationLevel.POSTGRAD,
                qualificationSummary = "Master's degree with 55% marks (50% for OBC-NCL/SC/ST/PwD) or 4-year UG (75% for PhD/JRF).",
                minAge = 21,
                maxAgeGeneral = 30,
                ageCutoffRule = "JRF max 30 yrs (+5y for Women/OBC/SC/ST/PwD). Assistant Professor & PhD: NO upper age limit.",
                attemptsGeneral = "Unlimited",
                applicationFee = "₹1,150 (Gen) · ₹600 (OBC/EWS) · ₹325 (SC/ST/PwD)",
                specialRequirements = listOf(
                    "No negative marking across Paper 1 and Paper 2.",
                    "Conducted twice a year (June & December cycles)."
                )
            ),
            pattern = listOf(
                ExamStagePattern("Paper I: Teaching & Research Aptitude", "CBT Objective", "100 Marks (50 Qs)", "Combined 180 min", "No negative marking"),
                ExamStagePattern("Paper II: Subject Specific (83 Subjects)", "CBT Objective", "200 Marks (100 Qs)", "Combined 180 min", "No negative marking")
            ),
            syllabusUnits = listOf(
                SyllabusUnit("net_teach", "Teaching & Research Aptitude", "Learning models, research ethics, thesis styles, sampling, ICT", "Paper I"),
                SyllabusUnit("net_di", "Data Interpretation & Logical Reasoning", "Indian logic (Pramanas), syllogisms, tables & percentage ratios", "Paper I"),
                SyllabusUnit("net_env", "People, Development & Higher Education", "NEP 2020, SDGs, environmental acts, ancient Indian universities", "Paper I"),
                SyllabusUnit("net_sub", "Paper II Core Subject (10 Units)", "Your chosen PG discipline (e.g. English, Economics, CS, Psychology, History)", "67% weight")
            ),
            officialSyllabusUrl = "https://ugcnet.nta.ac.in/"
        ),

        "ibps-po" to ExamIntelligence(
            familyId = "ibps-po",
            archetype = ExamRoleArchetype.BANKING,
            roleTagline = "Probationary Officer / Management Trainee · 11 Public Banks",
            payScaleHint = "Basic ₹48,480 · Gross ~₹76,000–82,000/month",
            eligibility = ExamEligibilitySpec(
                minQualification = QualificationLevel.GRADUATE,
                qualificationSummary = "Graduation in any discipline from a recognised university.",
                minAge = 20,
                maxAgeGeneral = 30,
                ageCutoffRule = "Age as on 1 August of exam year (OBC +3y, SC/ST +5y).",
                attemptsGeneral = "Unlimited within age limit",
                applicationFee = "₹850 (Gen/OBC/EWS) · ₹175 (SC/ST/PwBD)",
                specialRequirements = listOf(
                    "Clean CIBIL / credit history checked during bank joining verification."
                )
            ),
            pattern = listOf(
                ExamStagePattern("Prelims", "CBT Sectional Timed", "100 Marks (100 Qs)", "60 min", "-0.25"),
                ExamStagePattern("Mains (Obj + Descriptive)", "CBT + Typed Essay/Letter", "225 Marks", "210 min", "-0.25"),
                ExamStagePattern("Interview", "Panel (80:20 weightage)", "100 Marks", "~20 min", "None")
            ),
            syllabusUnits = listOf(
                SyllabusUnit("po_puzz", "Reasoning & High-Level Puzzles", "Floor/box/circular seating, input-output, critical reasoning", "Mains 60m"),
                SyllabusUnit("po_di", "Data Analysis & Interpretation", "Caselets, radar/funnel charts, probability & quadratic comparisons", "Mains 60m"),
                SyllabusUnit("po_eng", "English & Descriptive Writing", "RC inference, connectors, formal letter & banking essay", "Mains 65m"),
                SyllabusUnit("po_ga", "Banking, Economy & Financial Awareness", "RBI circulars, UPI/NPCI updates, Union Budget, 6-month finance news", "Mains 40m")
            ),
            officialSyllabusUrl = "https://www.ibps.in/"
        ),

        "rrb-ntpc" to ExamIntelligence(
            familyId = "rrb-ntpc",
            archetype = ExamRoleArchetype.RAILWAY,
            roleTagline = "Station Master · Goods Train Manager · Senior Clerk",
            payScaleHint = "Pay Level 2 to 6 · ₹19,900–1,12,400",
            eligibility = ExamEligibilitySpec(
                minQualification = QualificationLevel.TWELFTH,
                qualificationSummary = "12th Pass for Undergraduate posts (Level 2/3) · Graduate for Station Master / Level 5 & 6 posts.",
                minAge = 18,
                maxAgeGeneral = 33,
                ageCutoffRule = "18–30 yrs (12th posts) · 18–33 yrs (Graduate posts) as on 1 July.",
                attemptsGeneral = "Unlimited within age limit",
                applicationFee = "₹500 (₹400 refunded after CBT-1) · ₹250 (SC/ST/Female, full refund)",
                specialRequirements = listOf(
                    "CBAT (Psycho test) mandatory for Station Master.",
                    "Medical vision standards (A2/B2/C2) vary by post."
                )
            ),
            pattern = listOf(
                ExamStagePattern("CBT Stage 1 (Screening)", "CBT Objective", "100 Marks (100 Qs)", "90 min", "-1/3"),
                ExamStagePattern("CBT Stage 2 (Merit)", "CBT Objective", "120 Marks (120 Qs)", "90 min", "-1/3"),
                ExamStagePattern("CBAT / Typing Skill Test", "Post-Specific", "Qualifying / 30% SM", "Variable", "None")
            ),
            syllabusUnits = listOf(
                SyllabusUnit("rrb_ga", "General Awareness & Railway Static GK", "Indian history, polity, general science, transport, current events", "40–50 Qs"),
                SyllabusUnit("rrb_math", "Mathematics", "Number system, BODMAS, ratio, profit & loss, trigonometry, geometry", "30–35 Qs"),
                SyllabusUnit("rrb_reason", "General Intelligence & Reasoning", "Venn diagrams, puzzles, statement-conclusion, data sufficiency", "30–35 Qs")
            ),
            officialSyllabusUrl = "https://rrbapply.gov.in/"
        ),

        "upsc-cds" to ExamIntelligence(
            familyId = "upsc-cds",
            archetype = ExamRoleArchetype.DEFENCE,
            roleTagline = "Commissioned Officer · IMA, INA, Air Force Academy, OTA",
            payScaleHint = "Lieutenant Level 10 · ₹56,100 + ₹15,500 MSP",
            eligibility = ExamEligibilitySpec(
                minQualification = QualificationLevel.GRADUATE,
                qualificationSummary = "Graduate for IMA/OTA · Engineering degree for INA · Physics/Maths in 12th or B.Tech for AFA.",
                minAge = 19,
                maxAgeGeneral = 25,
                ageCutoffRule = "19–24 yrs (IMA/INA/AFA), 19–25 yrs (OTA). Unmarried required.",
                attemptsGeneral = "Unlimited within age bracket (2 cycles/year)",
                applicationFee = "₹200 (Male Gen/OBC) · ₹0 (Female / SC / ST)",
                specialRequirements = listOf(
                    "5-Day SSB Interview (Psychological tests, GTO tasks, Personal Interview).",
                    "Strict Armed Forces medical & visual acuity standards."
                )
            ),
            pattern = listOf(
                ExamStagePattern("English", "OMR Objective", "100 Marks (120 Qs)", "120 min", "-1/3"),
                ExamStagePattern("General Knowledge", "OMR Objective", "100 Marks (120 Qs)", "120 min", "-1/3"),
                ExamStagePattern("Elementary Mathematics (IMA/INA/AFA)", "OMR Objective", "100 Marks (100 Qs)", "120 min", "-1/3"),
                ExamStagePattern("SSB Interview", "5-Day Officer Assessment", "300 Marks (200 OTA)", "5 Days", "None")
            ),
            syllabusUnits = listOf(
                SyllabusUnit("cds_eng", "English Grammar & Usage", "Parts of speech, spotting errors, ordering of sentences, comprehension", "33%"),
                SyllabusUnit("cds_gk", "Defence GK, Polity, Science & Geography", "NCERT 9–10 science, Indian polity, defence exercises, current affairs", "33%"),
                SyllabusUnit("cds_math", "Elementary Mathematics (10th Level)", "Algebra, trigonometry, mensuration, geometry, statistics", "33% (non-OTA)")
            ),
            officialSyllabusUrl = "https://upsc.gov.in/"
        ),

        "uppsc" to ExamIntelligence(
            familyId = "uppsc",
            archetype = ExamRoleArchetype.OFFICER,
            roleTagline = "SDM · Deputy SP (DSP) · BDO · Treasury Officer (UP)",
            payScaleHint = "Pay Level 10 · ₹56,100–1,77,500 (State Civil Service)",
            eligibility = ExamEligibilitySpec(
                minQualification = QualificationLevel.GRADUATE,
                qualificationSummary = "Bachelor's degree from a recognised university (specific posts require Law/Commerce/PG).",
                minAge = 21,
                maxAgeGeneral = 40,
                ageCutoffRule = "Age as on 1 July of exam year (UP domicile SC/ST/OBC +5y).",
                attemptsGeneral = "Unlimited up to age limit",
                applicationFee = "₹125 (Gen/OBC/EWS) · ₹65 (SC/ST) · ₹25 (PwD)",
                specialRequirements = listOf(
                    "UP-specific GS Paper V & VI replaced optional subjects in Mains.",
                    "OTR (One Time Registration) mandatory on uppsc.up.nic.in."
                )
            ),
            pattern = listOf(
                ExamStagePattern("Prelims GS-I + CSAT", "OMR Objective", "200 + 200 Marks", "120 min each", "-1/3"),
                ExamStagePattern("Mains (Hindi, Essay, GS I–VI)", "Descriptive Written", "1500 Marks", "3 hrs each", "None"),
                ExamStagePattern("Personality Test", "UPPSC Board", "100 Marks", "~25 min", "None")
            ),
            syllabusUnits = listOf(
                SyllabusUnit("up_gs", "Core GS (Polity, History, Economy, Science)", "Standard UPSC-aligned foundation + factual UPPSC precision", "Prelims + Mains"),
                SyllabusUnit("up_spec", "Uttar Pradesh Special (Mains GS V & VI)", "UP history, culture, districts, economy, governance & schemes", "400 Marks"),
                SyllabusUnit("up_curr", "12-Month National & UP Current Affairs", "State budget, GI tags, rankings, appointments & summits", "High yield")
            ),
            officialSyllabusUrl = "https://uppsc.up.nic.in/"
        )
    )

    private fun fallbackForArchetype(familyId: String, archetype: ExamRoleArchetype): ExamIntelligence {
        return when (archetype) {
            ExamRoleArchetype.POLICE -> ExamIntelligence(
                familyId = familyId,
                archetype = archetype,
                roleTagline = "Police & Paramilitary Recruitment",
                payScaleHint = "Pay Level 3–7 · ₹21,700–1,42,400",
                eligibility = ExamEligibilitySpec(
                    minQualification = QualificationLevel.TWELFTH,
                    qualificationSummary = "10th / 12th / Graduate depending on Constable vs Sub-Inspector post.",
                    minAge = 18,
                    maxAgeGeneral = 25,
                    ageCutoffRule = "Standard DoPT relaxations apply (OBC +3y, SC/ST +5y).",
                    attemptsGeneral = "Unlimited within age limit",
                    applicationFee = "₹100–200 (Exempt for Women/SC/ST)",
                    specialRequirements = listOf("Physical Standard Test (Height/Chest) & Physical Efficiency Race required.")
                ),
                pattern = listOf(
                    ExamStagePattern("Written CBT / OMR", "Objective", "100–200 Marks", "90–120 min", "-0.25"),
                    ExamStagePattern("PST / PET & Medical", "Field Evaluation", "Qualifying", "1 day", "None")
                ),
                syllabusUnits = listOf(
                    SyllabusUnit("${familyId}_gk", "General Knowledge & Law/Polity", "Constitution, Indian history, current events, state facts", "30%"),
                    SyllabusUnit("${familyId}_quant", "Reasoning & Quantitative Aptitude", "Arithmetic, series, coding, seating arrangement", "45%"),
                    SyllabusUnit("${familyId}_lang", "Hindi / English Comprehension", "Grammar, vocabulary & passage reading", "25%")
                ),
                officialSyllabusUrl = "https://ssc.gov.in/"
            )

            ExamRoleArchetype.OFFICER -> ExamIntelligence(
                familyId = familyId,
                archetype = archetype,
                roleTagline = "State / Central Administrative & Police Officer",
                payScaleHint = "Pay Level 9–10 · ₹53,100–1,77,500",
                eligibility = ExamEligibilitySpec(
                    minQualification = QualificationLevel.GRADUATE,
                    qualificationSummary = "Bachelor's degree in any discipline from a recognised university.",
                    minAge = 21,
                    maxAgeGeneral = 37,
                    ageCutoffRule = "Calculated on commission cutoff date (State domicile relaxations apply).",
                    attemptsGeneral = "Unlimited within age limit",
                    applicationFee = "₹100–500 (Concessional for Reserved)",
                    specialRequirements = listOf("State-specific history, geography & regional language awareness recommended.")
                ),
                pattern = listOf(
                    ExamStagePattern("Prelims", "Objective Screening", "200–400 Marks", "2 hrs/paper", "-1/3 or None"),
                    ExamStagePattern("Mains", "Descriptive Written", "800–1500 Marks", "3 hrs/paper", "None"),
                    ExamStagePattern("Interview", "PSC Board", "100–200 Marks", "~25 min", "None")
                ),
                syllabusUnits = listOf(
                    SyllabusUnit("${familyId}_pol", "Indian Polity & Constitution", "Fundamental rights, Parliament, State Legislature, Panchayati Raj", "25%"),
                    SyllabusUnit("${familyId}_state", "State History, Geography & Schemes", "Regional culture, rivers, budget & welfare programmes", "30%"),
                    SyllabusUnit("${familyId}_econ", "Economy, Science & Current Affairs", "Union & State budgets, environment, national current events", "45%")
                ),
                officialSyllabusUrl = "https://upsc.gov.in/"
            )

            ExamRoleArchetype.BANKING -> ExamIntelligence(
                familyId = familyId,
                archetype = archetype,
                roleTagline = "Public Sector Bank Officer / Associate",
                payScaleHint = "₹24,050–85,000+ (12th Bipartite Settlement)",
                eligibility = ExamEligibilitySpec(
                    minQualification = QualificationLevel.GRADUATE,
                    qualificationSummary = "Graduation in any discipline with basic computer literacy.",
                    minAge = 20,
                    maxAgeGeneral = 28,
                    ageCutoffRule = "20–28 yrs (Clerk) or 20–30 yrs (PO/Grade B) + DoPT relaxation.",
                    attemptsGeneral = "Unlimited within age limit (SBI PO: 4 Gen)",
                    applicationFee = "₹750–850 (Gen/OBC) · ₹0–175 (SC/ST/PwBD)",
                    specialRequirements = listOf("Proficiency in local state language for clerical & RRB cadres.")
                ),
                pattern = listOf(
                    ExamStagePattern("Prelims", "CBT Sectional Timed", "100 Marks", "60 min", "-0.25"),
                    ExamStagePattern("Mains", "CBT Objective", "200 Marks", "160–180 min", "-0.25")
                ),
                syllabusUnits = listOf(
                    SyllabusUnit("${familyId}_re", "Reasoning & Puzzles", "Seating, syllogism, blood relations, inequalities", "30%"),
                    SyllabusUnit("${familyId}_qa", "Quantitative Aptitude & DI", "Simplification, arithmetic, charts & caselets", "30%"),
                    SyllabusUnit("${familyId}_en", "English & Banking Awareness", "RC, cloze test, RBI updates & financial news", "40%")
                ),
                officialSyllabusUrl = "https://www.ibps.in/"
            )

            ExamRoleArchetype.RAILWAY -> ExamIntelligence(
                familyId = familyId,
                archetype = archetype,
                roleTagline = "Indian Railways Technical & Operations Cadre",
                payScaleHint = "Pay Level 1–6 · ₹18,000–1,12,400",
                eligibility = ExamEligibilitySpec(
                    minQualification = QualificationLevel.TENTH,
                    qualificationSummary = "10th / ITI / Diploma / Graduate depending on ALP, Group D, or NTPC.",
                    minAge = 18,
                    maxAgeGeneral = 33,
                    ageCutoffRule = "18–30/33 yrs as on 1 July (OBC +3y, SC/ST +5y).",
                    attemptsGeneral = "Unlimited within age limit",
                    applicationFee = "₹500 (₹400 refunded after CBT) · ₹250 Reserved (Full refund)",
                    specialRequirements = listOf("Strict Railway Medical Vision Class (A1 for ALP, A2/B1 for Ops).")
                ),
                pattern = listOf(
                    ExamStagePattern("CBT Exam", "Objective Online", "75–100 Marks", "60–90 min", "-1/3"),
                    ExamStagePattern("Skill / PET / Medical", "Post Specific", "Qualifying", "1 day", "None")
                ),
                syllabusUnits = listOf(
                    SyllabusUnit("${familyId}_sci", "General Science (NCERT 10th)", "Physics, Chemistry & Life Sciences", "30%"),
                    SyllabusUnit("${familyId}_math", "Mathematics & Reasoning", "Arithmetic, mensuration, coding, analogies", "50%"),
                    SyllabusUnit("${familyId}_gk", "General Awareness & Current Affairs", "Railways, polity, awards & sports", "20%")
                ),
                officialSyllabusUrl = "https://rrbapply.gov.in/"
            )

            ExamRoleArchetype.DEFENCE -> ExamIntelligence(
                familyId = familyId,
                archetype = archetype,
                roleTagline = "Officer / Airman Entry · Indian Armed Forces",
                payScaleHint = "Level 10 · ₹56,100 + ₹15,500 Military Service Pay",
                eligibility = ExamEligibilitySpec(
                    minQualification = QualificationLevel.TWELFTH,
                    qualificationSummary = "12th (NDA) or Graduate / B.Tech (CDS / AFCAT).",
                    minAge = 16,
                    maxAgeGeneral = 24,
                    ageCutoffRule = "Strict birth-date window published per cycle; unmarried required.",
                    attemptsGeneral = "Unlimited inside birth-date window",
                    applicationFee = "₹0–550 depending on entry",
                    specialRequirements = listOf("5-day SSB / AFSB board + Service Medical Examination.")
                ),
                pattern = listOf(
                    ExamStagePattern("Written Exam", "OMR / CBT", "300–900 Marks", "120–300 min", "-1/3"),
                    ExamStagePattern("SSB / AFSB Interview", "5-Day Assessment", "Merit Linked", "5 Days", "None")
                ),
                syllabusUnits = listOf(
                    SyllabusUnit("${familyId}_math", "Mathematics & Numerical Ability", "Algebra, trigonometry, calculus/arithmetic", "35%"),
                    SyllabusUnit("${familyId}_eng", "English & Verbal Reasoning", "Comprehension, grammar, synonyms, military aptitude", "35%"),
                    SyllabusUnit("${familyId}_gk", "Defence Awareness & General Science", "Physics, geography, armed forces current affairs", "30%")
                ),
                officialSyllabusUrl = "https://joinindianarmy.nic.in/"
            )

            ExamRoleArchetype.ENGINEERING -> ExamIntelligence(
                familyId = familyId,
                archetype = archetype,
                roleTagline = "Scientist / Engineer / Junior Engineer Cadre",
                payScaleHint = "Pay Level 6–10 · ₹35,400–1,77,500",
                eligibility = ExamEligibilitySpec(
                    minQualification = QualificationLevel.DIPLOMA,
                    qualificationSummary = "Diploma / B.E. / B.Tech / M.Sc in relevant branch (65% or 6.84 CGPA for ISRO/DRDO).",
                    minAge = 18,
                    maxAgeGeneral = 30,
                    ageCutoffRule = "28–32 yrs depending on organisation + DoPT relaxation.",
                    attemptsGeneral = "Unlimited within age limit",
                    applicationFee = "₹100–250 (Exempt for Women/SC/ST/PwD)",
                    specialRequirements = listOf("Branch-specific technical syllabus (CS/EC/EE/ME/CE).")
                ),
                pattern = listOf(
                    ExamStagePattern("Technical Written / CBT", "Objective", "100–200 Marks", "90–120 min", "-1/3 or -0.25"),
                    ExamStagePattern("Technical Interview / Paper II", "Domain Depth", "Merit", "Variable", "None")
                ),
                syllabusUnits = listOf(
                    SyllabusUnit("${familyId}_core", "Core Engineering Branch Subjects", "Standard GATE / AICTE core discipline syllabus", "70%"),
                    SyllabusUnit("${familyId}_apt", "General Intelligence & Engineering Math", "Aptitude, reasoning & applied math", "30%")
                ),
                officialSyllabusUrl = "https://www.isro.gov.in/"
            )

            ExamRoleArchetype.MEDICAL -> ExamIntelligence(
                familyId = familyId,
                archetype = archetype,
                roleTagline = "Medical / PG Residency / Nursing Officer",
                payScaleHint = "Nursing Officer Level 7 ₹44,900 · Residency ₹80k–1.1L",
                eligibility = ExamEligibilitySpec(
                    minQualification = QualificationLevel.TWELFTH,
                    qualificationSummary = "12th PCB (NEET UG) · B.Sc Nursing (NORCET) · MBBS + Internship (NEET PG / INI-CET).",
                    minAge = 17,
                    maxAgeGeneral = null,
                    ageCutoffRule = "No upper age limit for NEET UG/PG; NORCET 18–30 yrs.",
                    attemptsGeneral = "Unlimited",
                    applicationFee = "₹1,700–3,500 (Concessional for Reserved)",
                    specialRequirements = listOf("NMC / INC registration mandatory for postgraduate & nursing posts.")
                ),
                pattern = listOf(
                    ExamStagePattern("CBT / OMR Medical Exam", "Clinical & Conceptual MCQ", "200–800 Marks", "180–210 min", "-1 per wrong")
                ),
                syllabusUnits = listOf(
                    SyllabusUnit("${familyId}_pre", "Pre-Clinical / Biology & Chemistry", "Anatomy, Physiology, Biochemistry or NCERT Class 11–12 PCB", "35%"),
                    SyllabusUnit("${familyId}_clin", "Clinical Subjects & Case Vignettes", "Medicine, Surgery, OBGYN, Pediatrics, Pathology & Pharmacology", "65%")
                ),
                officialSyllabusUrl = "https://nbe.edu.in/"
            )

            ExamRoleArchetype.ACADEMIA -> ExamIntelligence(
                familyId = familyId,
                archetype = archetype,
                roleTagline = "University Admission / Teaching Eligibility",
                payScaleHint = "PRT/TGT Level 6–7 · Central Univ Admissions",
                eligibility = ExamEligibilitySpec(
                    minQualification = QualificationLevel.TWELFTH,
                    qualificationSummary = "12th (CUET UG) · Graduate + B.Ed/D.El.Ed (CTET) · Graduate (CUET PG).",
                    minAge = 17,
                    maxAgeGeneral = null,
                    ageCutoffRule = "No upper age limit for CTET, CUET UG & CUET PG.",
                    attemptsGeneral = "Unlimited",
                    applicationFee = "₹1,000–1,400",
                    specialRequirements = listOf("CTET certificate holds lifetime validity.")
                ),
                pattern = listOf(
                    ExamStagePattern("Standardised CBT / OMR", "Domain + Aptitude", "150–300 Marks", "150 min", "0 (CTET) / -1 (CUET)")
                ),
                syllabusUnits = listOf(
                    SyllabusUnit("${familyId}_ped", "Child Pedagogy / General Aptitude", "Learning psychology, inclusive education or general test", "35%"),
                    SyllabusUnit("${familyId}_dom", "Domain Subject & Language", "NCERT core domain syllabus + language comprehension", "65%")
                ),
                officialSyllabusUrl = "https://exams.nta.ac.in/"
            )

            ExamRoleArchetype.PSU_ENERGY -> ExamIntelligence(
                familyId = familyId,
                archetype = archetype,
                roleTagline = "Maharatna / Navratna PSU Executive & Trainee Engineer",
                payScaleHint = "E1/E2 IDA Grade · ₹50,000–1,60,000 + Perks & PRP",
                eligibility = ExamEligibilitySpec(
                    minQualification = QualificationLevel.BTECH_SCIENCE,
                    qualificationSummary = "Full-time B.E./B.Tech / Diploma / MBA (60–65% aggregate); many Maharatna PSUs shortlist via GATE score.",
                    minAge = 18,
                    maxAgeGeneral = 28,
                    ageCutoffRule = "27–30 yrs for General (OBC-NCL +3y, SC/ST +5y, PwBD +10y).",
                    attemptsGeneral = "Unlimited within age limit",
                    applicationFee = "₹300–500 (Exempt for SC/ST/PwBD)",
                    specialRequirements = listOf("Check if valid GATE score is required or separate PSU CBT is held.")
                ),
                pattern = listOf(
                    ExamStagePattern("GATE Score / PSU CBT", "Core Engineering + Aptitude", "100–150 Marks", "120 min", "-0.25 or -1/3"),
                    ExamStagePattern("Group Discussion & Technical Interview", "Domain + HR", "15–25% Weightage", "30 min", "None")
                ),
                syllabusUnits = listOf(
                    SyllabusUnit("${familyId}_core", "Core Engineering Discipline (GATE Level)", "Discipline fundamentals (EE / EC / ME / CE / CS / CH / IN)", "70%"),
                    SyllabusUnit("${familyId}_apt", "Quantitative Aptitude, Reasoning & General English", "Data interpretation, logical puzzles & technical comprehension", "20%"),
                    SyllabusUnit("${familyId}_psu", "PSU Sector Awareness & Interview Prep", "Energy transition, plant operations & project fundamentals", "10%")
                ),
                officialSyllabusUrl = "https://ongcindia.com/"
            )

            ExamRoleArchetype.LAW_JUDICIARY -> ExamIntelligence(
                familyId = familyId,
                archetype = archetype,
                roleTagline = "Judicial Services / High Court / Supreme Court Legal Cadre",
                payScaleHint = "Civil Judge Pay Matrix · ₹77,840–1,36,520 + Judicial Allowances",
                eligibility = ExamEligibilitySpec(
                    minQualification = QualificationLevel.GRADUATE,
                    qualificationSummary = "3-year or 5-year LL.B. degree from a Bar Council of India recognised university (practice experience required for Higher Judicial Service).",
                    minAge = 21,
                    maxAgeGeneral = 35,
                    ageCutoffRule = "21–35 yrs for Civil Judge; 35–45 yrs for District Judge (State relaxation applies).",
                    attemptsGeneral = "Unlimited within age limit",
                    applicationFee = "₹500–1,500",
                    specialRequirements = listOf("Bar Council enrollment required for District Judge / Legal Officer posts.")
                ),
                pattern = listOf(
                    ExamStagePattern("Preliminary Objective Test", "Bare Acts + GK", "100–200 Marks", "120 min", "-0.25 or 0"),
                    ExamStagePattern("Mains Written + Viva Voce", "Judgment Writing & Law Papers", "600–1000 Marks", "3 hrs/paper", "None")
                ),
                syllabusUnits = listOf(
                    SyllabusUnit("${familyId}_const", "Constitutional & Administrative Law", "Fundamental rights, writs, judiciary & landmark judgments", "25%"),
                    SyllabusUnit("${familyId}_crim", "BNS / BNSS / BSA (Criminal Law & Evidence)", "Substantive criminal offences, procedure & evidence rules", "35%"),
                    SyllabusUnit("${familyId}_civil", "CPC, Contract Act, Transfer of Property & Local Laws", "Civil jurisdiction, injunctions, specific relief & state acts", "40%")
                ),
                officialSyllabusUrl = "https://www.sci.gov.in/recruitments/"
            )

            ExamRoleArchetype.PRIVATE_TECH -> ExamIntelligence(
                familyId = familyId,
                archetype = archetype,
                roleTagline = "Vetted Corporate Campus, Off-Campus & NATS/NAPS Drive",
                payScaleHint = "₹3.5L–11.5L CTC (Ninja/Digital/Prime) · Paid Stipend for Apprentices",
                eligibility = ExamEligibilitySpec(
                    minQualification = QualificationLevel.DIPLOMA,
                    qualificationSummary = "B.E./B.Tech, MCA, M.Sc or Graduate (60% consistent academics for IT drives); ITI/Diploma/Graduate for NATS/NAPS.",
                    minAge = 18,
                    maxAgeGeneral = 28,
                    ageCutoffRule = "Recent graduating cohorts (typically 0–2 yrs gap allowed; check active drive rules).",
                    attemptsGeneral = "Multiple test windows per year",
                    applicationFee = "₹0 on official company NextStep / NAPS portals",
                    specialRequirements = listOf("No active backlogs at the time of joining; apply only on official career portals.")
                ),
                pattern = listOf(
                    ExamStagePattern("Foundation & Aptitude Test", "Numerical + Verbal + Reasoning", "65–75 min", "Adaptive / Fixed", "None"),
                    ExamStagePattern("Hands-on Coding & Technical Interview", "DSA + Projects", "2 Coding Qs + Panel", "90 min", "None")
                ),
                syllabusUnits = listOf(
                    SyllabusUnit("${familyId}_apt", "Numerical & Logical Reasoning", "Percentages, permutations, probability, puzzles & DI", "30%"),
                    SyllabusUnit("${familyId}_dsa", "Data Structures, Algorithms & Coding", "Arrays, strings, recursion, trees, graphs, SQL & OOPS", "50%"),
                    SyllabusUnit("${familyId}_core", "CS Fundamentals & Project Interview", "DBMS, OS, Computer Networks & resume deep-dive", "20%")
                ),
                officialSyllabusUrl = "https://www.apprenticeshipindia.gov.in/"
            )

            ExamRoleArchetype.CENTRAL_STAFF -> ExamIntelligence(
                familyId = familyId,
                archetype = archetype,
                roleTagline = "Central Government Ministerial & Staff Recruitment",
                payScaleHint = "Pay Level 1–6 · ₹18,000–1,12,400",
                eligibility = ExamEligibilitySpec(
                    minQualification = QualificationLevel.TENTH,
                    qualificationSummary = "10th Pass (MTS) · 12th Pass (CHSL) · Graduate (CGL).",
                    minAge = 18,
                    maxAgeGeneral = 27,
                    ageCutoffRule = "18–25/27 yrs as on cutoff date (OBC +3y, SC/ST +5y, PwBD +10y).",
                    attemptsGeneral = "Unlimited within age limit",
                    applicationFee = "₹100 (Gen/OBC/EWS) · ₹0 (Women/SC/ST/PwBD)",
                    specialRequirements = listOf("Typing skill test required for LDC/JSA/DEO posts.")
                ),
                pattern = listOf(
                    ExamStagePattern("Tier I CBT", "Objective", "200 Marks (100 Qs)", "60 min", "-0.50"),
                    ExamStagePattern("Tier II + Typing Test", "CBT + Skill Test", "360 Marks", "135 min", "-1.00")
                ),
                syllabusUnits = listOf(
                    SyllabusUnit("${familyId}_q", "Quantitative Aptitude & Reasoning", "Arithmetic, algebra, series, analogies, puzzles", "50%"),
                    SyllabusUnit("${familyId}_e", "English Language & General Awareness", "Grammar, vocabulary, static GK & current affairs", "50%")
                ),
                officialSyllabusUrl = "https://ssc.gov.in/"
            )
        }
    }
}
