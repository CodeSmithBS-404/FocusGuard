package com.focusguard.app.domain.routine

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.focusguard.app.FocusGuardApplication
import com.focusguard.app.data.local.entity.RoutineActionType
import com.focusguard.app.service.UsageMonitorService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalTime
import java.util.Calendar

class RoutineAlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        val app = context.applicationContext as? FocusGuardApplication
        CoroutineScope(Dispatchers.IO).launch {
            try {
                if (app != null) {
                    evaluateRoutinesNow(context, app)
                }
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        private const val REQUEST_CODE_EVAL = 7701

        suspend fun evaluateRoutinesNow(context: Context, app: FocusGuardApplication) {
            val routines = app.container.scheduledRoutineRepository.getEnabledRoutines()
            val nowTime = LocalTime.now()
            val today = LocalDate.now().dayOfWeek

            val activeDeep = routines.any {
                it.actionType == RoutineActionType.DEEP_GUARD &&
                    RoutineScheduleMatcher.isWithinWindow(
                        nowTime, today, it.startHour, it.startMinute, it.endHour, it.endMinute, it.daysMask
                    )
            }
            if (activeDeep) {
                UsageMonitorService.start(context)
            }
            scheduleNextCheck(context)
        }

        fun scheduleNextCheck(context: Context) {
            val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            val intent = Intent(context, RoutineAlarmReceiver::class.java)
            val pi = PendingIntent.getBroadcast(
                context,
                REQUEST_CODE_EVAL,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val cal = Calendar.getInstance().apply {
                add(Calendar.MINUTE, 15)
                set(Calendar.SECOND, 0)
            }
            runCatching {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, cal.timeInMillis, pi)
            }
        }
    }
}
