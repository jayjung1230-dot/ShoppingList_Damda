package com.damda.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.damda.app.DamdaApplication
import com.damda.app.MainActivity
import com.damda.app.R
import com.damda.core.ui.format.DamdaFormatters
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Android Home Screen Widget showing Top 3 price drops / target-reached wishlist items.
 */
class DamdaPriceDropWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val app = context.applicationContext as? DamdaApplication
                val topItems = app?.container?.repository?.getTopPriceDropsForWidget(3).orEmpty()

                val launchIntent = Intent(context, MainActivity::class.java)
                val pendingIntent = PendingIntent.getActivity(
                    context,
                    0,
                    launchIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )

                val summaryText = if (topItems.isEmpty()) {
                    "아직 담아둔 상품이 없어요. 쇼핑몰에서 공유해 담아보세요!"
                } else {
                    topItems.joinToString("\n") { p ->
                        val drop = if (p.initialPrice > 0 && p.currentPrice < p.initialPrice) {
                            " ▼${(((p.initialPrice - p.currentPrice) * 100) / p.initialPrice).toInt()}%"
                        } else {
                            ""
                        }
                        "• [${p.mallName}] ${p.title.take(18)}  ${DamdaFormatters.formatKrw(p.currentPrice)}$drop"
                    }
                }

                appWidgetIds.forEach { widgetId ->
                    val views = RemoteViews(context.packageName, R.layout.widget_damda_drops).apply {
                        setTextViewText(R.id.widget_items_text, summaryText)
                        setOnClickPendingIntent(R.id.widget_root, pendingIntent)
                    }
                    appWidgetManager.updateAppWidget(widgetId, views)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
