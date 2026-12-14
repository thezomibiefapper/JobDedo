package com.example.notify

import android.content.Context
import android.content.Intent
import android.provider.CalendarContract
import androidx.core.content.FileProvider
import com.example.data.model.DeadlineRowUi
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

object IcsExporter {
    private val icsDateFmt = DateTimeFormatter.ofPattern("yyyyMMdd")
    private val icsStampFmt = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'").withZone(ZoneOffset.UTC)

    private fun escapeIcs(raw: String): String = raw
        .replace("\\", "\\\\")
        .replace("\n", "\\n")
        .replace(",", "\\,")
        .replace(";", "\\;")

    fun buildIcsContent(calendarName: String, deadlines: List<DeadlineRowUi>): String {
        val nowStamp = icsStampFmt.format(Instant.now())
        return buildString {
            append("BEGIN:VCALENDAR\r\n")
            append("VERSION:2.0\r\n")
            append("PRODID:-//JobDedo//Exam Hall Android//EN\r\n")
            append("CALSCALE:GREGORIAN\r\n")
            append("X-WR-CALNAME:").append(escapeIcs(calendarName)).append("\r\n")
            append("X-WR-TIMEZONE:Asia/Kolkata\r\n")

            for (d in deadlines) {
                val start = IstTime.parseIsoDate(d.eventDateIso) ?: continue
                val end = start.plusDays(1)
                val summary = "${d.title} — ${d.stageLabel} (${d.orgAbbr})"
                val desc = buildString {
                    append("Confidence: ").append(d.confidence.uppercase())
                    if (d.isSample) append(" (Sample)")
                    if (d.note.isNotBlank()) append("\n").append(d.note)
                    if (d.officialUrl.isNotBlank()) append("\nOfficial: ").append(d.officialUrl)
                    append("\nTracked by JobDedo (no ads, official links).")
                }
                append("BEGIN:VEVENT\r\n")
                append("UID:").append(d.dateId).append("@jobdedo.app\r\n")
                append("DTSTAMP:").append(nowStamp).append("\r\n")
                append("DTSTART;VALUE=DATE:").append(start.format(icsDateFmt)).append("\r\n")
                append("DTEND;VALUE=DATE:").append(end.format(icsDateFmt)).append("\r\n")
                append("SUMMARY:").append(escapeIcs(summary)).append("\r\n")
                append("DESCRIPTION:").append(escapeIcs(desc)).append("\r\n")
                if (d.officialUrl.isNotBlank()) {
                    append("URL:").append(d.officialUrl).append("\r\n")
                }
                append("END:VEVENT\r\n")
            }
            append("END:VCALENDAR\r\n")
        }
    }

    fun shareIcsFile(context: Context, fileName: String, calendarName: String, deadlines: List<DeadlineRowUi>): Boolean {
        return runCatching {
            val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
            val safeName = fileName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
            val file = File(exportDir, if (safeName.endsWith(".ics")) safeName else "$safeName.ics")
            file.writeText(buildIcsContent(calendarName, deadlines), Charsets.UTF_8)

            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/calendar"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, calendarName)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(shareIntent, "Export .ics calendar").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
        }.isSuccess
    }

    fun openAddToAndroidCalendar(context: Context, deadline: DeadlineRowUi): Boolean {
        val date = IstTime.parseIsoDate(deadline.eventDateIso) ?: return false
        val startMillis = ZonedDateTime.of(date, LocalTime.of(9, 0), IstTime.ZONE).toInstant().toEpochMilli()
        val endMillis = ZonedDateTime.of(date, LocalTime.of(10, 0), IstTime.ZONE).toInstant().toEpochMilli()
        return runCatching {
            val intent = Intent(Intent.ACTION_INSERT).apply {
                data = CalendarContract.Events.CONTENT_URI
                putExtra(CalendarContract.Events.TITLE, "${deadline.title} (${deadline.stageLabel})")
                putExtra(
                    CalendarContract.Events.DESCRIPTION,
                    "${deadline.orgAbbr} · ${deadline.confidence.uppercase()}\n${deadline.note}\nOfficial: ${deadline.officialUrl}"
                )
                putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, startMillis)
                putExtra(CalendarContract.EXTRA_EVENT_END_TIME, endMillis)
                putExtra(CalendarContract.EXTRA_EVENT_ALL_DAY, true)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }.isSuccess
    }
}
