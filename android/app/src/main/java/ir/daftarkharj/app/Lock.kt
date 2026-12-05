package ir.daftarkharj.app

import android.app.Activity
import android.app.KeyguardManager
import android.content.Context
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.CancellationSignal
import android.os.SystemClock

/** قفل اپ با همان قفل گوشی (اثر انگشت، رمز یا الگو) */
object Lock {
    const val REQUEST = 7
    private const val GRACE = 60_000L // برگشت زیر یک دقیقه دوباره قفل نمی‌شود

    var unlocked = false
    var authenticating = false
    private var leftAt = 0L

    private fun prefs(context: Context) = context.getSharedPreferences("lock", Context.MODE_PRIVATE)

    private fun deviceSecure(context: Context) =
        (context.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager).isDeviceSecure

    /** اگر قفل گوشی برداشته شده باشد، اپ هم قفل نمی‌شود تا کاربر بیرون نماند */
    fun enabled(context: Context) = prefs(context).getBoolean("on", false) && deviceSecure(context)

    fun locked(context: Context) = enabled(context) && !unlocked

    fun setEnabled(context: Context, value: Boolean) {
        prefs(context).edit().putBoolean("on", value).apply()
        unlocked = true
    }

    fun available(context: Context) = deviceSecure(context)

    fun leave() {
        if (unlocked) leftAt = SystemClock.elapsedRealtime()
    }

    /** true اگر همین حالا دوباره قفل شد */
    fun comeBack(): Boolean {
        val away = leftAt != 0L && SystemClock.elapsedRealtime() - leftAt > GRACE
        leftAt = 0
        if (away) unlocked = false
        return away
    }

    private var onDone: ((Boolean) -> Unit)? = null

    fun authenticate(activity: Activity, done: (Boolean) -> Unit) {
        if (authenticating) return
        authenticating = true
        onDone = done
        if (Build.VERSION.SDK_INT >= 30) {
            val prompt = BiometricPrompt.Builder(activity)
                .setTitle("دفتر خرج")
                .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_WEAK or
                    BiometricManager.Authenticators.DEVICE_CREDENTIAL)
                .build()
            prompt.authenticate(CancellationSignal(), activity.mainExecutor,
                object : BiometricPrompt.AuthenticationCallback() {
                    override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult?) = finish(true)
                    override fun onAuthenticationError(errorCode: Int, errString: CharSequence?) = finish(false)
                })
        } else {
            @Suppress("DEPRECATION")
            val intent = (activity.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager)
                .createConfirmDeviceCredentialIntent("دفتر خرج", null)
            if (intent == null) finish(false) else activity.startActivityForResult(intent, REQUEST)
        }
    }

    fun finish(success: Boolean) {
        authenticating = false
        if (success) unlocked = true
        onDone?.invoke(success)
        onDone = null
    }

    /** اگر صفحه از بین رفت، منتظر جواب قبلی نماند */
    fun reset() {
        authenticating = false
        onDone = null
    }
}
