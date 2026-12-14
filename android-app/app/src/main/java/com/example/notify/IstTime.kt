package com.example.notify

import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

object IstTime {
    val ZONE: ZoneId = ZoneId.of("Asia/Kolkata")

    private val humanDateFormatter = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH)
    private val headerDateFormatter = DateTimeFormatter.ofPattern("EEE, d MMM · HH:mm", Locale.ENGLISH)
    private val shortTimeFormatter = DateTimeFormatter.ofPattern("HH:mm 'IST'", Locale.ENGLISH)
    private val monthYearFormatter = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.ENGLISH)

    fun today(): LocalDate = LocalDate.now(ZONE)

    fun nowIst(): ZonedDateTime = ZonedDateTime.now(ZONE)

    fun nowIsoUtc(): String = Instant.now().toString()

    fun formatHeaderClock(now: ZonedDateTime = nowIst()): String =
        "${now.format(headerDateFormatter)} IST"

    fun formatScanTime(now: ZonedDateTime = nowIst()): String =
        now.format(shortTimeFormatter)

    fun formatHumanDate(isoDate: String): String =
        runCatching { LocalDate.parse(isoDate).format(humanDateFormatter) }.getOrDefault(isoDate)

    fun formatHumanDate(date: LocalDate): String = date.format(humanDateFormatter)

    fun formatMonthYear(yearMonth: java.time.YearMonth): String = yearMonth.format(monthYearFormatter)

    fun parseIsoDate(isoDate: String?): LocalDate? =
        isoDate?.let { runCatching { LocalDate.parse(it) }.getOrNull() }

    fun daysUntil(isoDate: String, from: LocalDate = today()): Int {
        val target = parseIsoDate(isoDate) ?: return -1
        return ChronoUnit.DAYS.between(from, target).toInt()
    }

    /**
     * Computes the exact 09:00 Asia/Kolkata reminder epoch millis for (eventDate - daysBefore).
     * Returns Pair(triggerAtMillis, isLateReminder).
     */
    fun computeReminderTrigger(eventIsoDate: String, daysBefore: Int): Pair<Long, Boolean>? {
        val target = parseIsoDate(eventIsoDate) ?: return null
        if (daysBefore !in 1..90) return null
        val today = today()
        if (!target.isAfter(today)) return null

        val reminderDate = target.minusDays(daysBefore.toLong())
        val scheduledIst = ZonedDateTime.of(reminderDate, LocalTime.of(9, 0), ZONE)
        val now = nowIst()
        return if (!scheduledIst.isAfter(now)) {
            // Late signup after 09:00 IST on reminder day but before target date -> notify promptly
            Pair(now.plusSeconds(15).toInstant().toEpochMilli(), true)
        } else {
            Pair(scheduledIst.toInstant().toEpochMilli(), false)
        }
    }

    fun reminderDateLabel(eventIsoDate: String, daysBefore: Int): String {
        val target = parseIsoDate(eventIsoDate) ?: return ""
        val rem = target.minusDays(daysBefore.toLong())
        return "${formatHumanDate(rem)} · 09:00 IST"
    }
}
