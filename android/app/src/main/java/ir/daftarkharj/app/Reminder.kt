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
        if (due.isNotEmpty()) notify(context, due)
        SpendWidget.refresh(context)
    }

    private fun notify(context: Context, due: List<Installment>) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val builder = if (Build.VERSION.SDK_INT >= 26) {
            manager.createNotificationChannel(
                NotificationChannel("plans", "یادآوری قسط", NotificationManager.IMPORTANCE_DEFAULT))
            Notification.Builder(context, "plans")
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(context)
        }
        val open = PendingIntent.getActivity(context, 1,
            Intent(context, MainActivity::class.java).putExtra("open", "plans"),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val text = due.joinToString("، ") { it.name + " " + money(it.amount) }
        try {
            manager.notify(1, builder.setSmallIcon(R.drawable.ic_calendar).setContentTitle("سررسید قسط")
                .setContentText(text).setContentIntent(open).setAutoCancel(true).build())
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
