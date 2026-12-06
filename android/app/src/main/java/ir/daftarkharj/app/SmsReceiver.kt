package ir.daftarkharj.app

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Telephony

object SmsBank {
    const val NOTIFICATION = 3

    private fun prefs(context: Context) = context.getSharedPreferences("sms", Context.MODE_PRIVATE)

    fun allowed(context: Context) =
        context.checkSelfPermission(Manifest.permission.RECEIVE_SMS) == PackageManager.PERMISSION_GRANTED

    fun enabled(context: Context) = prefs(context).getBoolean("on", false) && allowed(context)

    fun setEnabled(context: Context, value: Boolean) = prefs(context).edit().putBoolean("on", value).apply()
}

/** پیامک تازه بانک را به اعلان «ثبت شود؟» تبدیل می‌کند؛ خود پیامک ذخیره نمی‌شود */
class SmsReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION || !SmsBank.enabled(context)) return
        val parts = Telephony.Sms.Intents.getMessagesFromIntent(intent) ?: return
        val body = parts.joinToString("") { it.messageBody ?: "" }
        val bank = parseBank(body, today()) ?: return
        val key = "sms-" + Integer.toHexString(body.hashCode())
        if (Store(context).load().any { it.id == key }) return
        notify(context, key, bank)
    }

    private fun notify(context: Context, key: String, bank: Parsed) {
        val income = bank.income == true
        val open = Intent(context, SmsActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
            .putExtra("key", key).putExtra("amount", bank.amount).putExtra("income", income)
            .putExtra("title", bank.title).putExtra("date", bank.date ?: today())
            .putExtra("time", bank.time ?: nowTime())
        val tap = PendingIntent.getActivity(context, key.hashCode(), open,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val builder = if (Build.VERSION.SDK_INT >= 26) {
            manager.createNotificationChannel(NotificationChannel("bank", "تراکنش بانکی",
                NotificationManager.IMPORTANCE_HIGH))
            Notification.Builder(context, "bank")
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(context)
        }
        // با قفل روشن، مبلغ در اعلان نمی‌آید
        val text = if (Lock.enabled(context)) "تراکنش بانکی تازه"
            else bank.title + " " + money(bank.amount) + " تومان"
        try {
            manager.notify(key, SmsBank.NOTIFICATION, builder.setSmallIcon(R.drawable.ic_calendar)
                .setContentTitle(text).setContentText("لمس کن تا ثبت شود")
                .setContentIntent(tap).setAutoCancel(true).build())
        } catch (e: SecurityException) {
            // اجازه اعلان داده نشده است
        }
    }
}
