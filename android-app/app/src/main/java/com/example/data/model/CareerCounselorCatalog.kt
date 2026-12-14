package com.example.data.model

enum class CounselorTrack(val code: String, val label: String) {
    ALL("all", "All Pathways"),
    DEGREE("degree", "Open / Distance Degrees"),
    APPRENTICE("apprentice", "Paid Apprenticeships"),
    SKILL("skill", "Free Govt Skills")
}

data class CareerCounselorPath(
    val id: String,
    val track: CounselorTrack,
    val badge: String,
    val title: String,
    val minQualification: QualificationLevel,
    val maxQualificationRank: Int,
    val summary: String,
    val meta: String,
    val officialUrl: String
)

/**
 * Deterministic $0/month Indian Career & Distance Degree Counselor.
 * Zero paid courses, zero ads, 100% official .gov.in / .ac.in portals.
 */
object CareerCounselorCatalog {

    val allPaths: List<CareerCounselorPath> = listOf(
        CareerCounselorPath(
            id = "ignou-ug",
            track = CounselorTrack.DEGREE,
            badge = "OPEN UNIVERSITY · JAN & JUL CYCLES",
            title = "IGNOU - BA / B.Com / B.Sc / BCA / BBA (ODL)",
            minQualification = QualificationLevel.TWELFTH,
            maxQualificationRank = QualificationLevel.DIPLOMA.rank,
            summary = "Central University distance degree with merit-based entry - earn a valid UPSC/SSC/Banking-eligible degree while preparing full-time.",
            meta = "ignouadmission.samarth.edu.in · ODL & Online modes",
            officialUrl = "https://ignouadmission.samarth.edu.in/"
        ),
        CareerCounselorPath(
            id = "ignou-pg",
            track = CounselorTrack.DEGREE,
            badge = "OPEN UNIVERSITY · JAN & JUL CYCLES",
            title = "IGNOU - MA / M.Com / MCA / MBA (ODL & Online)",
            minQualification = QualificationLevel.GRADUATE,
            maxQualificationRank = QualificationLevel.MEDICAL_MBBS.rank,
            summary = "Upgrade your graduation with a UGC-DEB recognized PG degree (MA Pol Sci/History helps UPSC GS; MCA/MBA boosts tech & PSU profiles).",
            meta = "ignouiop.samarth.edu.in · Merit / entrance per programme",
            officialUrl = "https://ignouiop.samarth.edu.in/"
        ),
        CareerCounselorPath(
            id = "dusol-ug",
            track = CounselorTrack.DEGREE,
            badge = "DELHI UNIVERSITY · NO CUET FOR UG ODL",
            title = "DU SOL (CDOE) - BA / B.Com / BMS / BBA-FIA",
            minQualification = QualificationLevel.TWELFTH,
            maxQualificationRank = QualificationLevel.DIPLOMA.rank,
            summary = "University of Delhi distance UG programmes with no CUET requirement and no minimum age bar (Jun/Jul cycle).",
            meta = "sol.du.ac.in · Direct merit admission",
            officialUrl = "https://sol.du.ac.in/"
        ),
        CareerCounselorPath(
            id = "dusol-pg",
            track = CounselorTrack.DEGREE,
            badge = "DELHI UNIVERSITY · PG DISTANCE",
            title = "DU SOL (CDOE) - MA / M.Com / MBA",
            minQualification = QualificationLevel.GRADUATE,
            maxQualificationRank = QualificationLevel.MEDICAL_MBBS.rank,
            summary = "Postgraduate distance degrees under Delhi University for graduates seeking flexible study alongside work or exam prep.",
            meta = "sol.du.ac.in · Jun/Jul academic cycle",
            officialUrl = "https://sol.du.ac.in/"
        ),
        CareerCounselorPath(
            id = "nats-2",
            track = CounselorTrack.APPRENTICE,
            badge = "MINISTRY OF EDUCATION · PAID STIPEND",
            title = "NATS 2.0 - Graduate & Diploma Apprenticeship",
            minQualification = QualificationLevel.DIPLOMA,
            maxQualificationRank = QualificationLevel.MEDICAL_MBBS.rank,
            summary = "1-year paid on-the-job training in PSUs, govt bodies & industry for fresh Engineering/General Graduates & Diploma holders.",
            meta = "nats.education.gov.in · Statutory stipend (~₹12,000+/mo Grad)",
            officialUrl = "https://nats.education.gov.in/"
        ),
        CareerCounselorPath(
            id = "naps-msde",
            track = CounselorTrack.APPRENTICE,
            badge = "MSDE GOVT OF INDIA · PAID STIPEND",
            title = "NAPS - Trade & Vocational Apprenticeship",
            minQualification = QualificationLevel.TENTH,
            maxQualificationRank = QualificationLevel.GRADUATE.rank,
            summary = "Paid apprenticeship for 10th, 12th & ITI pass-outs (min age 14+, Aadhaar e-KYC) with employer stipend + DBT support up to ₹1,500/mo.",
            meta = "apprenticeshipindia.gov.in · Direct Bank Transfer (DBT)",
            officialUrl = "https://www.apprenticeshipindia.gov.in/"
        ),
        CareerCounselorPath(
            id = "swayam-nptel",
            track = CounselorTrack.SKILL,
            badge = "IIT / IIM / UGC · 100% FREE",
            title = "SWAYAM & NPTEL - Free Govt Courses & Credits",
            minQualification = QualificationLevel.TWELFTH,
            maxQualificationRank = QualificationLevel.MEDICAL_MBBS.rank,
            summary = "Zero-cost courses from IITs & Central Universities with optional proctored certificate & UGC academic credit transfer.",
            meta = "swayam.gov.in · Free enrollment",
            officialUrl = "https://swayam.gov.in/"
        ),
        CareerCounselorPath(
            id = "nielit-cert",
            track = CounselorTrack.SKILL,
            badge = "MEITY GOVT IT CERT · EXAM PREP",
            title = "NIELIT - CCC / O-Level / A-Level Certification",
            minQualification = QualificationLevel.TENTH,
            maxQualificationRank = QualificationLevel.MEDICAL_MBBS.rank,
            summary = "Official govt-recognized computer certifications frequently mandated in UPSSSC, State PSC & clerical recruitments.",
            meta = "student.nielit.gov.in · Official MeitY portal",
            officialUrl = "https://student.nielit.gov.in/"
        )
    )

    fun matchFor(
        qualification: QualificationLevel,
        track: CounselorTrack = CounselorTrack.ALL
    ): List<CareerCounselorPath> = allPaths.filter { path ->
        (track == CounselorTrack.ALL || path.track == track) &&
            qualification.rank >= path.minQualification.rank &&
            qualification.rank <= path.maxQualificationRank
    }
}
