package com.example.data.model

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class ExamEligibilityTest {

    private fun profile(
        dobIso: String = "2002-07-15",
        qual: QualificationLevel = QualificationLevel.GRADUATE,
        degreeCode: String = DegreeSpecialisation.BA.code,
        category: ReservationCategory = ReservationCategory.GENERAL
    ) = StudentProfile(
        dobIso = dobIso,
        qualification = qual,
        category = category,
        degreeCode = degreeCode
    )

    @Test
    fun enforcesAgeLimitsOnNdaAndSscGdAndForbidsCategoryRelaxationOnDefenceOfficerEntries() {
        val cutoff = LocalDate.of(2027, 1, 1)
        val old12th = profile("1982-01-01", QualificationLevel.TWELFTH, DegreeSpecialisation.TWELFTH_SCIENCE.code)
        assertEquals(
            EligibilityStatus.INELIGIBLE,
            ExamIntelligenceCatalog.evaluateEligibility(old12th, ExamIntelligenceCatalog.get("upsc-nda"), cutoff).status
        )
        assertEquals(
            EligibilityStatus.INELIGIBLE,
            ExamIntelligenceCatalog.evaluateEligibility(old12th, ExamIntelligenceCatalog.get("ssc-gd"), cutoff).status
        )

        val twentyOneSc = profile(
            "2005-09-01",
            QualificationLevel.TWELFTH,
            DegreeSpecialisation.TWELFTH_SCIENCE.code,
            ReservationCategory.SC
        )
        assertEquals(
            EligibilityStatus.INELIGIBLE,
            ExamIntelligenceCatalog.evaluateEligibility(twentyOneSc, ExamIntelligenceCatalog.get("upsc-nda"), cutoff).status
        )

        val twentySixObc = profile("2000-09-01", category = ReservationCategory.OBC)
        assertEquals(
            EligibilityStatus.INELIGIBLE,
            ExamIntelligenceCatalog.evaluateEligibility(twentySixObc, ExamIntelligenceCatalog.get("upsc-cds"), cutoff).status
        )
    }

    @Test
    fun respectsNoUpperAgeCapOnGateUgcNetNeetUgAndCuetPg() {
        val cutoff = LocalDate.of(2027, 1, 1)
        val olderMsc = profile("1987-01-01", QualificationLevel.POSTGRAD, DegreeSpecialisation.MSC.code)
        for (id in listOf("gate", "ugc-net", "neet-ug", "cuet-pg")) {
            assertEquals(
                "Expected $id to have no upper age cap",
                EligibilityStatus.ELIGIBLE,
                ExamIntelligenceCatalog.evaluateEligibility(olderMsc, ExamIntelligenceCatalog.get(id), cutoff).status
            )
        }
    }

    @Test
    fun enforcesExactDegreeStreamGates() {
        val cutoff = LocalDate.of(2027, 1, 1)
        val ba = profile("2002-07-15", QualificationLevel.GRADUATE, DegreeSpecialisation.BA.code)
        val ma = profile("2000-07-15", QualificationLevel.POSTGRAD, DegreeSpecialisation.MA.code)
        val btech = profile("2002-07-15", QualificationLevel.BTECH_SCIENCE, DegreeSpecialisation.BTECH.code)
        val mbbs = profile("2000-07-15", QualificationLevel.MEDICAL_MBBS, DegreeSpecialisation.MBBS.code)
        val llb = profile("2000-07-15", QualificationLevel.GRADUATE, DegreeSpecialisation.LLB.code)
        val bed = profile("2000-07-15", QualificationLevel.GRADUATE, DegreeSpecialisation.BED.code)

        assertEquals(EligibilityStatus.INELIGIBLE, ExamIntelligenceCatalog.evaluateEligibility(ba, ExamIntelligenceCatalog.get("isro"), cutoff).status)
        assertEquals(EligibilityStatus.INELIGIBLE, ExamIntelligenceCatalog.evaluateEligibility(ma, ExamIntelligenceCatalog.get("isro"), cutoff).status)
        assertEquals(EligibilityStatus.ELIGIBLE, ExamIntelligenceCatalog.evaluateEligibility(btech, ExamIntelligenceCatalog.get("isro"), cutoff).status)

        assertEquals(EligibilityStatus.INELIGIBLE, ExamIntelligenceCatalog.evaluateEligibility(ba, ExamIntelligenceCatalog.get("upsc-ese"), cutoff).status)
        assertEquals(EligibilityStatus.ELIGIBLE, ExamIntelligenceCatalog.evaluateEligibility(btech, ExamIntelligenceCatalog.get("upsc-ese"), cutoff).status)

        assertEquals(EligibilityStatus.INELIGIBLE, ExamIntelligenceCatalog.evaluateEligibility(ba, ExamIntelligenceCatalog.get("neet-pg"), cutoff).status)
        assertEquals(EligibilityStatus.ELIGIBLE, ExamIntelligenceCatalog.evaluateEligibility(mbbs, ExamIntelligenceCatalog.get("neet-pg"), cutoff).status)

        assertEquals(EligibilityStatus.INELIGIBLE, ExamIntelligenceCatalog.evaluateEligibility(ba, ExamIntelligenceCatalog.get("high-court-jobs"), cutoff).status)
        assertEquals(EligibilityStatus.ELIGIBLE, ExamIntelligenceCatalog.evaluateEligibility(llb, ExamIntelligenceCatalog.get("high-court-jobs"), cutoff).status)

        assertEquals(EligibilityStatus.INELIGIBLE, ExamIntelligenceCatalog.evaluateEligibility(ba, ExamIntelligenceCatalog.get("ctet"), cutoff).status)
        assertEquals(EligibilityStatus.ELIGIBLE, ExamIntelligenceCatalog.evaluateEligibility(bed, ExamIntelligenceCatalog.get("ctet"), cutoff).status)
    }

    @Test
    fun appliesPwbdRelaxationAndRejectsFutureDob() {
        val cutoff = LocalDate.of(2027, 1, 1)
        val pwbd = profile("1986-01-01", category = ReservationCategory.PWBD)
        assertEquals(
            EligibilityStatus.ELIGIBLE,
            ExamIntelligenceCatalog.evaluateEligibility(pwbd, ExamIntelligenceCatalog.get("upsc-cse"), cutoff).status
        )

        val future = profile("2030-01-01")
        assertEquals(
            EligibilityStatus.CHECK_NOTES,
            ExamIntelligenceCatalog.evaluateEligibility(future, ExamIntelligenceCatalog.get("upsc-cse"), cutoff).status
        )
    }
}
