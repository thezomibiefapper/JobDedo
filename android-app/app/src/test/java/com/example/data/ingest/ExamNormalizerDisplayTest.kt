package com.example.data.ingest

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ExamNormalizerDisplayTest {
    @Test
    fun specificExamDisplayName_neverShowsOtherLabels() {
        val label = ExamNormalizer.specificExamDisplayName(
            familyId = "unmatched",
            familyName = "Other Central & State Notices",
            title = "ZP Amravati Recruitment 2026 – Apply Offline for 4 Program Manager Posts",
            orgAbbr = "FREEJOBALERT"
        )
        assertFalse("Should not show vague 'Other' label: $label", label.startsWith("Other", ignoreCase = true))
        assertTrue("Should name ZP Amravati: $label", label.contains("ZP Amravati"))
    }

    @Test
    fun specificExamDisplayName_extractsPsuNoticeTitle() {
        val label = ExamNormalizer.specificExamDisplayName(
            familyId = "psu-recruitments",
            familyName = "Other Central PSUs (HURL / RCF / BSNL / EIL / MDL)",
            title = "BSNL Junior Engineer Recruitment 2026 – Apply Online for 120 Posts",
            orgAbbr = "PSU"
        )
        assertTrue("Should show BSNL: $label", label.contains("BSNL"))
        assertFalse(label.startsWith("Other", ignoreCase = true))
    }

    @Test
    fun isNoisePortalTitle_blocksBareHeadingsAndLigatures() {
        assertTrue(ExamNormalizer.isNoisePortalTitle("Union Public Service Commission"))
        assertTrue(ExamNormalizer.isNoisePortalTitle("assignment Results View examination results chevron_right"))
        assertTrue(ExamNormalizer.isNoisePortalTitle("Recruitment related Announcements"))
        assertTrue(ExamNormalizer.isNoisePortalTitle("Notice-1-Recruitment Portal Unavailable from 12 AM to 01 AM"))
        assertFalse(ExamNormalizer.isNoisePortalTitle("GATE 2027 Paper Schedule"))
        assertFalse(ExamNormalizer.isNoisePortalTitle("RRB NTPC Admit Card 2026 Graduate Out"))
    }

    @Test
    fun identifyFamilyAndPaper_mapsPreviouslyUnmatchedSources() {
        assertEquals("rbi-grade-b", ExamNormalizer.identifyFamilyAndPaper("Specialist Recruitment Notice", "rbi").first)
        assertEquals("agniveer-army", ExamNormalizer.identifyFamilyAndPaper("Officer Entry Scheme Notification", "indian-army").first)
        assertEquals("lic-insurance", ExamNormalizer.identifyFamilyAndPaper("United India UIIC AO Mains Result 2026", "rojgarresult").first)
        assertEquals("state-tet", ExamNormalizer.identifyFamilyAndPaper("UP TGT Admit Card 2026 Out", "vacancyjobalert").first)
    }

    @Test
    fun stripLeadingDatePrefix_removesUppscExpiryDatePrefix() {
        assertEquals(
            "RESULT OF ADVT. NO:-D-1/E-1/2026, MEDICAL EDUCATION",
            ExamNormalizer.stripLeadingDatePrefix("26 Dec 2026 RESULT OF ADVT. NO:-D-1/E-1/2026, MEDICAL EDUCATION")
        )
        assertEquals(
            "GATE 2027 Paper Schedule",
            ExamNormalizer.stripLeadingDatePrefix("GATE 2027 Paper Schedule")
        )
    }
}
