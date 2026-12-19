package com.example.data.ingest

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.IOException
import java.time.Instant

class AndroidFeedContractTest {

    @Test
    fun wireKindMappingPassesKnownKindsAndLeavesNotificationOrOtherNull() {
        assertEquals("job", AndroidFeedContract.mapWireKind("job"))
        assertEquals("exam", AndroidFeedContract.mapWireKind("EXAM"))
        assertEquals("admit_card", AndroidFeedContract.mapWireKind("admit_card"))
        assertEquals("result", AndroidFeedContract.mapWireKind("result"))
        assertEquals("answer_key", AndroidFeedContract.mapWireKind("answer_key"))
        assertEquals("corrigendum", AndroidFeedContract.mapWireKind("corrigendum"))
        assertNull(AndroidFeedContract.mapWireKind("notification"))
        assertNull(AndroidFeedContract.mapWireKind("other"))
        assertNull(AndroidFeedContract.mapWireKind("unknown"))
        assertNull(AndroidFeedContract.mapWireKind(null))
    }

    @Test
    fun verificationStatusesRecognizeOfficialAndVerifiedAndRejectHeld() {
        assertTrue(AndroidFeedContract.isPreVerifiedStatus("OFFICIAL_SOURCE"))
        assertTrue(AndroidFeedContract.isPreVerifiedStatus("DOUBLE_VERIFIED"))
        assertTrue(AndroidFeedContract.isPreVerifiedStatus("TRIPLE_VERIFIED"))
        assertFalse(AndroidFeedContract.isPreVerifiedStatus("UNVERIFIED_HELD"))
        assertTrue(AndroidFeedContract.isHeldStatus("unverified_held"))
        assertFalse(AndroidFeedContract.isHeldStatus("OFFICIAL_SOURCE"))
    }

    @Test
    fun confidenceNormalizesSafelyWithoutPromotingUnknownToOfficial() {
        assertEquals("official", AndroidFeedContract.normalizeConfidence("official"))
        assertEquals("reported", AndroidFeedContract.normalizeConfidence("reported"))
        assertEquals("expected", AndroidFeedContract.normalizeConfidence("EXPECTED"))
        assertEquals("reported", AndroidFeedContract.normalizeConfidence("guess"))
        assertEquals("reported", AndroidFeedContract.normalizeConfidence(null))
    }

    @Test
    fun urlValidationAllowsHttpAndHttpsWithoutUserinfo() {
        assertTrue(AndroidFeedContract.isSafeHttpUrl("https://upsc.gov.in/notice.pdf"))
        assertTrue(AndroidFeedContract.isSafeHttpUrl("http://old.nic.in/a"))
        assertFalse(AndroidFeedContract.isSafeHttpUrl("javascript:alert(1)"))
        assertFalse(AndroidFeedContract.isSafeHttpUrl("file:///etc/passwd"))
        assertFalse(AndroidFeedContract.isSafeHttpUrl("data:text/html,hi"))
        assertFalse(AndroidFeedContract.isSafeHttpUrl("https://user:pass@upsc.gov.in/a"))
        assertFalse(AndroidFeedContract.isSafeHttpUrl("https://" + "a".repeat(2050) + ".in"))
        assertFalse(AndroidFeedContract.isSafeHttpUrl(""))
    }

    @Test
    fun validCheckedAtRejectsInvalidAndFutureTimestamps() {
        val now = Instant.parse("2026-12-18T10:00:00Z").epochSecond
        assertEquals("2026-12-18T09:55:00Z", AndroidFeedContract.validCheckedAt("2026-12-18T09:55:00Z", now))
        assertEquals("2026-12-18T10:30:00Z", AndroidFeedContract.validCheckedAt("2026-12-18T10:30:00Z", now))
        assertNull(AndroidFeedContract.validCheckedAt("2026-12-18T12:00:00Z", now))
        assertNull(AndroidFeedContract.validCheckedAt("2026-02-30T00:00:00Z", now))
        assertNull(AndroidFeedContract.validCheckedAt("yesterday", now))
        assertNull(AndroidFeedContract.validCheckedAt(null, now))
    }

    @Test
    fun readBoundedUtf8ReadsValidPayloadAndRejectsOversizedStream() {
        val ok = """{"schemaVersion":1,"items":[]}"""
        assertEquals(ok, AndroidFeedContract.readBoundedUtf8(ByteArrayInputStream(ok.toByteArray(Charsets.UTF_8)), 64))

        var threw = false
        try {
            AndroidFeedContract.readBoundedUtf8(ByteArrayInputStream(ByteArray(128) { 'a'.code.toByte() }), 64)
        } catch (_: IOException) {
            threw = true
        }
        assertTrue(threw)
    }

    @Test
    fun cleanEtagTrimsAndBoundsLength() {
        assertEquals("\"abc\"", AndroidFeedContract.cleanEtag("  \"abc\"  "))
        assertNull(AndroidFeedContract.cleanEtag(""))
        assertNull(AndroidFeedContract.cleanEtag("\"" + "a".repeat(300) + "\""))
    }
}
