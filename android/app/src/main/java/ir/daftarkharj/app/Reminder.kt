package ir.daftarkharj.app

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import java.util.Calendar

/** هر روز حدود ساعت ۱۰ قسط‌های امروز و فردا را یادآوری می‌کند (زمان دقیق نیست) */
class Reminder : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED || intent.action == Intent.ACTION_MY_PACKAGE_REPLACED) {
            schedule(context)
            return
        }
        AutoBackup.runIfDue(context)
        val now = jalaliOf(today())
        val next = jalaliOf(today(1))
        val after = jalaliOf(today(2))
        val due = Store(context).installments().filter { needsReminder(it, now, next, after) }
        if (due.isNotEmpty()) notify(context, 1, "سررسید قسط", "plans",
            due.joinToString("، ") { it.name + " " + money(it.amount) })
        val tomorrowIso = today(1)
        val others = dueSoon(Store(context).dues(), today(), tomorrowIso)
        if (others.isNotEmpty()) notify(context, 2, "سررسید چک و بدهی", "dues",
            others.joinToString("، ") {
                (if (it.date == tomorrowIso) "فردا: " else "امروز: ") + it.label + " " + money(it.amount)
            })
        SpendWidget.refresh(context)
    }

    private fun notify(context: Context, id: Int, title: String, open: String, text: String) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val builder = if (Build.VERSION.SDK_INT >= 26) {
            manager.createNotificationChannel(
                NotificationChannel("plans", "یادآوری سررسیدها", NotificationManager.IMPORTANCE_DEFAULT))
            Notification.Builder(context, "plans")
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(context)
        }
        val tap = PendingIntent.getActivity(context, id,
            Intent(context, MainActivity::class.java).putExtra("open", open),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        try {
            manager.notify(id, builder.setSmallIcon(R.drawable.ic_calendar).setContentTitle(title)
                .setContentText(text).setStyle(Notification.BigTextStyle().bigText(text))
                .setContentIntent(tap).setAutoCancel(true).build())
        } catch (e: SecurityException) {
            // کاربر اجازه اعلان نداده است
        }
    }

    companion object {
        fun schedule(context: Context) {
            val alarm = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            val intent = PendingIntent.getBroadcast(context, 0, Intent(context, Reminder::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            val first = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, 10)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                if (timeInMillis <= System.currentTimeMillis()) add(Calendar.DAY_OF_MONTH, 1)
            }
            alarm.setInexactRepeating(AlarmManager.RTC_WAKEUP, first.timeInMillis, AlarmManager.INTERVAL_DAY, intent)
        }
    }
}
