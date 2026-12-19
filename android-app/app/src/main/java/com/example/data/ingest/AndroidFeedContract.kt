package com.example.data.ingest

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.URI
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Pure-JVM helpers for the android-feed v1 contract.
 * Kept free of Android framework and org.json imports so JVM unit tests run directly.
 */
object AndroidFeedContract {
    const val SCHEMA_VERSION = 1
    const val MAX_FEED_BYTES = 2_000_000
    const val MAX_FEED_ITEMS = 600
    const val MAX_URL_LENGTH = 2048
    const val MAX_ETAG_LENGTH = 256
    const val MAX_CACHE_ENTRIES = 4
    private const val FUTURE_TOLERANCE_SECONDS = 60L * 60L

    private val ISO_Z_RE = Regex("""^\d{4}-\d{2}-\d{2}T\d{2}:\d{2}:\d{2}Z$""")
    private val ISO_Z_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss'Z'").withZone(ZoneOffset.UTC)

    private val PASSTHROUGH_KINDS = setOf("job", "exam", "admit_card", "result", "answer_key", "corrigendum")
    private val PRE_VERIFIED_STATUSES = setOf("OFFICIAL_SOURCE", "DOUBLE_VERIFIED", "TRIPLE_VERIFIED")
    private val DATE_CONFIDENCES = setOf("official", "reported", "expected")

    fun mapWireKind(rawKind: String?): String? {
        val clean = rawKind?.trim()?.lowercase(Locale.ROOT) ?: return null
        return if (clean in PASSTHROUGH_KINDS) clean else null
    }

    fun isPreVerifiedStatus(status: String?): Boolean =
        status?.trim()?.uppercase(Locale.ROOT) in PRE_VERIFIED_STATUSES

    fun isHeldStatus(status: String?): Boolean =
        status?.trim()?.equals("UNVERIFIED_HELD", ignoreCase = true) == true

    fun normalizeConfidence(raw: String?): String {
        val clean = raw?.trim()?.lowercase(Locale.ROOT) ?: return "reported"
        return if (clean in DATE_CONFIDENCES) clean else "reported"
    }

    fun isSafeHttpUrl(raw: String?): Boolean {
        val trimmed = raw?.trim() ?: return false
        if (trimmed.isEmpty() || trimmed.length > MAX_URL_LENGTH) return false
        return runCatching {
            val uri = URI(trimmed)
            val scheme = uri.scheme?.lowercase(Locale.ROOT)
            (scheme == "https" || scheme == "http") &&
                !uri.host.isNullOrBlank() &&
                uri.rawUserInfo == null
        }.getOrDefault(false)
    }

    fun cleanEtag(raw: String?): String? {
        val trimmed = raw?.trim() ?: return null
        if (trimmed.isEmpty() || trimmed.length > MAX_ETAG_LENGTH) return null
        return trimmed
    }

    fun validCheckedAt(raw: String?, nowEpochSeconds: Long = Instant.now().epochSecond): String? {
        val trimmed = raw?.trim() ?: return null
        if (!ISO_Z_RE.matches(trimmed)) return null
        val instant = runCatching { Instant.parse(trimmed) }.getOrNull() ?: return null
        if (ISO_Z_FMT.format(instant) != trimmed) return null
        if (instant.epochSecond > nowEpochSeconds + FUTURE_TOLERANCE_SECONDS) return null
        return trimmed
    }

    @Throws(IOException::class)
    fun readBoundedUtf8(input: InputStream, maxBytes: Int = MAX_FEED_BYTES): String {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        var total = 0
        while (true) {
            val read = input.read(buffer)
            if (read == -1) break
            total += read
            if (total > maxBytes) {
                throw IOException("Feed response exceeded $maxBytes bytes")
            }
            out.write(buffer, 0, read)
        }
        return out.toString(Charsets.UTF_8.name())
    }
}
