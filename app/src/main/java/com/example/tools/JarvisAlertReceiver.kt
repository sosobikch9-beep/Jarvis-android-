package com.example.tools

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.data.local.JarvisDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class JarvisAlertReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val kind = intent.getStringExtra(JarvisAlertScheduler.EXTRA_KIND) ?: return
        val entityId = intent.getLongExtra(JarvisAlertScheduler.EXTRA_ENTITY_ID, -1L)
        val fallbackTitle = intent.getStringExtra(JarvisAlertScheduler.EXTRA_TITLE) ?: "JARVIS Alert"
        val fallbackMsg = intent.getStringExtra(JarvisAlertScheduler.EXTRA_MESSAGE) ?: "Sir, your scheduled alert has arrived."
        if (entityId <= 0L) return

        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val dao = JarvisDatabase.getInstance(context.applicationContext).jarvisDao()
                when (kind) {
                    JarvisAlertScheduler.KIND_CALL -> {
                        val call = dao.getAllCallsOnce().firstOrNull { it.id == entityId }
                        if (call != null && call.isEnabled) {
                            JarvisNotificationHelper.notifyIncomingCall(
                                context = context.applicationContext,
                                callId = call.id,
                                title = call.title,
                                message = call.message
                            )
                        }
                    }
                    JarvisAlertScheduler.KIND_TIMER -> {
                        val active = dao.getActiveTimersOnce().firstOrNull { it.id == entityId }
                        if (active != null && !active.isCompleted) {
                            dao.markTimerCompleted(active.id)
                            JarvisNotificationHelper.notifyTimerOrAlarmTriggered(
                                context = context.applicationContext,
                                id = active.id,
                                title = fallbackTitle,
                                message = fallbackMsg
                            )
                        }
                    }
                }
            } catch (_: Exception) {
            } finally {
                pendingResult.finish()
            }
        }
    }
}
