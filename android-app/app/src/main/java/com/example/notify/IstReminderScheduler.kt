package com.example.notify

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.example.data.model.WatchEntity

class IstReminderScheduler(private val context: Context) {
    private val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager

    fun scheduleForWatch(watch: WatchEntity): String? {
        ReminderAlarmReceiver.ensureChannel(context)
        cancelForWatch(watch.id)

        if (!watch.active || watch.daysBefore !in 1..90 || watch.targetDateIso.isNullOrBlank()) {
            return null
        }

        val (triggerAtMillis, isLate) = IstTime.computeReminderTrigger(watch.targetDateIso, watch.daysBefore)
            ?: return null

        val humanTarget = IstTime.formatHumanDate(watch.targetDateIso)
        val stagePart = watch.stageLabel?.let { "$it · " }.orEmpty()
        val notifTitle = if (isLate) {
            "Reminder: ${watch.noticeTitle}"
        } else {
            "${watch.daysBefore}d left: ${watch.noticeTitle}"
        }
        val notifBody = buildString {
            append("${stagePart}Target date is $humanTarget.")
            if (isLate) append(" (Immediate reminder - chosen day already passed 09:00 IST.)")
            append(" Always confirm on the official portal.")
        }

        val pendingIntent = buildPendingIntent(watch.id, notifTitle, notifBody, watch.familyId)
        runCatching {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pendingIntent)
        }
        return if (isLate) "Scheduled immediately" else IstTime.reminderDateLabel(watch.targetDateIso, watch.daysBefore)
    }

    fun sendPreviewNotification(watch: WatchEntity) {
        ReminderAlarmReceiver.ensureChannel(context)
        val intent = Intent(context, ReminderAlarmReceiver::class.java).apply {
            putExtra(ReminderAlarmReceiver.EXTRA_WATCH_ID, "preview_${watch.id}")
            putExtra(ReminderAlarmReceiver.EXTRA_TITLE, "Preview: ${watch.noticeTitle}")
            putExtra(
                ReminderAlarmReceiver.EXTRA_BODY,
                "Your OMR bubble alert (${watch.daysBefore}d before ${watch.targetDateIso?.let { IstTime.formatHumanDate(it) } ?: "official notice"}) will fire around 09:00 IST (Android may defer in Doze)."
            )
            putExtra(ReminderAlarmReceiver.EXTRA_FAMILY_ID, watch.familyId)
        }
        context.sendBroadcast(intent)
    }

    fun cancelForWatch(watchId: String) {
        val pendingIntent = buildPendingIntent(watchId, "", "", null)
        runCatching { alarmManager.cancel(pendingIntent) }
    }

    private fun buildPendingIntent(
        watchId: String,
        title: String,
        body: String,
        familyId: String?
    ): PendingIntent {
        val intent = Intent(context, ReminderAlarmReceiver::class.java).apply {
            putExtra(ReminderAlarmReceiver.EXTRA_WATCH_ID, watchId)
            putExtra(ReminderAlarmReceiver.EXTRA_TITLE, title)
            putExtra(ReminderAlarmReceiver.EXTRA_BODY, body)
            if (familyId != null) putExtra(ReminderAlarmReceiver.EXTRA_FAMILY_ID, familyId)
        }
        return PendingIntent.getBroadcast(
            context,
            watchId.hashCode() and 0x7fffffff,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
