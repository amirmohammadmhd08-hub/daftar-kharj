package ir.daftarkharj.app

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.RemoteViews

/** ویجت: خرج امروز و ثبت سریع */
class SpendWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val day = today()
        val store = Store(context)
        val items = store.load()
        val spent = items.filter { !it.income && it.date == day }.sumOf { it.amount }
        val now = jalaliOf(day)
        val budget = store.budget()
        val left = budget - monthExpenses(items, now.year, now.month).sumOf { it.amount }
        val showBudget = budget > 0 && !Lock.enabled(context)
        val open = PendingIntent.getActivity(context, 2, Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val quick = PendingIntent.getActivity(context, 3,
            Intent(context, QuickActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        for (id in ids) {
            val views = RemoteViews(context.packageName, R.layout.widget)
            views.setTextViewText(R.id.widget_amount, if (Lock.enabled(context)) "امروز: •••" else "امروز: " + money(spent))
            views.setViewVisibility(R.id.widget_budget, if (showBudget) View.VISIBLE else View.GONE)
            views.setTextViewText(R.id.widget_budget,
                if (left >= 0) "مانده بودجه: " + money(left) else money(-left) + " بیشتر از بودجه")
            views.setOnClickPendingIntent(R.id.widget_amount, open)
            views.setOnClickPendingIntent(R.id.widget_add, quick)
            views.setOnClickPendingIntent(R.id.widget_root, quick)
            manager.updateAppWidget(id, views)
        }
    }

    companion object {
        fun refresh(context: Context) {
            val manager = AppWidgetManager.getInstance(context) ?: return
            val ids = manager.getAppWidgetIds(ComponentName(context, SpendWidget::class.java))
            if (ids.isNotEmpty()) SpendWidget().onUpdate(context, manager, ids)
        }
    }
}
