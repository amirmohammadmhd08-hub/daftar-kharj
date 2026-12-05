package ir.daftarkharj.app

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract

/** پشتیبان هفتگی در پوشه‌ای که کاربر انتخاب کرده (هنگام باز شدن اپ یا یادآوری روزانه) */
object AutoBackup {
    private const val WEEK = 7L * 24 * 60 * 60 * 1000

    private fun prefs(context: Context) = context.getSharedPreferences("backup", Context.MODE_PRIVATE)

    fun enabled(context: Context) = prefs(context).contains("folder")

    fun status(context: Context): String {
        if (!enabled(context)) return "پشتیبان خودکار خاموش است."
        val last = prefs(context).getString("lastDate", null) ?: return "هنوز پشتیبانی ذخیره نشده."
        return "آخرین پشتیبان خودکار: " + jalaliText(last)
    }

    fun enable(context: Context, folder: Uri): Boolean {
        return try {
            context.contentResolver.takePersistableUriPermission(folder,
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
            prefs(context).edit().clear().putString("folder", folder.toString()).apply()
            write(context)
        } catch (e: SecurityException) {
            false
        }
    }

    fun disable(context: Context) = prefs(context).edit().clear().apply()

    fun runIfDue(context: Context) {
        if (enabled(context) && System.currentTimeMillis() - prefs(context).getLong("last", 0) >= WEEK) write(context)
    }

    private fun write(context: Context): Boolean {
        val store = Store(context)
        // داده خالی یا خراب نباید پشتیبان سالم قبلی را بازنویسی کند
        if (store.damaged() || (store.load().isEmpty() && store.installments().isEmpty() && store.dues().isEmpty() && store.templates().isEmpty() && store.accounts().isEmpty())) return true
        return try {
            val resolver = context.contentResolver
            val tree = Uri.parse(prefs(context).getString("folder", null) ?: return false)
            val parent = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
            // هر بار یک فایل تازه با تاریخ روز؛ فایل‌های قبلی دست نمی‌خورند
            val file = DocumentsContract.createDocument(resolver, parent, "application/json",
                "daftar-kharj-auto-" + today() + ".json") ?: return false
            resolver.openOutputStream(file)?.use { it.write(store.fullBackup().toByteArray(Charsets.UTF_8)) }
                ?: return false
            prefs(context).edit().putLong("last", System.currentTimeMillis()).putString("lastDate", today()).apply()
            true
        } catch (e: Exception) {
            false
        }
    }
}
