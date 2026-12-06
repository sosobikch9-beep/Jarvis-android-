package com.example.tools

import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build

object JarvisAlertScheduler {
    const val EXTRA_KIND = "jarvis_alert_kind"
    const val EXTRA_ENTITY_ID = "jarvis_alert_id"
    const val EXTRA_TITLE = "jarvis_alert_title"
    const val EXTRA_MESSAGE = "jarvis_alert_message"
    const val KIND_CALL = "CALL"
    const val KIND_TIMER = "TIMER"

    fun scheduleCallAlert(context: Context, callId: Long, triggerAtMillis: Long, title: String, message: String) {
        if (callId <= 0L || triggerAtMillis <= System.currentTimeMillis()) return
        scheduleInternal(
            context = context,
            requestCode = requestCodeForCall(callId),
            kind = KIND_CALL,
            entityId = callId,
            triggerAtMillis = triggerAtMillis,
            title = title,
            message = message
        )
    }

    fun cancelCallAlert(context: Context, callId: Long) {
        if (callId <= 0L) return
        cancelInternal(context, requestCodeForCall(callId), KIND_CALL, callId)
    }

    fun scheduleTimerAlert(context: Context, timerId: Long, triggerAtMillis: Long, title: String, message: String) {
        if (timerId <= 0L || triggerAtMillis <= System.currentTimeMillis()) return
        scheduleInternal(
            context = context,
            requestCode = requestCodeForTimer(timerId),
            kind = KIND_TIMER,
            entityId = timerId,
            triggerAtMillis = triggerAtMillis,
            title = title,
            message = message
        )
    }

    fun cancelTimerAlert(context: Context, timerId: Long) {
        if (timerId <= 0L) return
        cancelInternal(context, requestCodeForTimer(timerId), KIND_TIMER, timerId)
    }

    @SuppressLint("MissingPermission")
    private fun scheduleInternal(
        context: Context,
        requestCode: Int,
        kind: String,
        entityId: Long,
        triggerAtMillis: Long,
        title: String,
        message: String
    ) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val intent = Intent(context, JarvisAlertReceiver::class.java).apply {
            action = "com.example.ACTION_JARVIS_ALERT_$kind"
            putExtra(EXTRA_KIND, kind)
            putExtra(EXTRA_ENTITY_ID, entityId)
            putExtra(EXTRA_TITLE, title)
            putExtra(EXTRA_MESSAGE, message)
        }
        val pi = PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !am.canScheduleExactAlarms()) {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pi)
            } else {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pi)
            }
        } catch (_: SecurityException) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pi)
        } catch (_: Exception) {
        }
    }

    private fun cancelInternal(context: Context, requestCode: Int, kind: String, entityId: Long) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val intent = Intent(context, JarvisAlertReceiver::class.java).apply {
            action = "com.example.ACTION_JARVIS_ALERT_$kind"
            putExtra(EXTRA_KIND, kind)
            putExtra(EXTRA_ENTITY_ID, entityId)
        }
        val pi = PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        ) ?: return
        am.cancel(pi)
        pi.cancel()
    }

    private fun requestCodeForCall(callId: Long): Int = 100_000 + (callId % 50_000L).toInt()
    private fun requestCodeForTimer(timerId: Long): Int = 200_000 + (timerId % 50_000L).toInt()
}
