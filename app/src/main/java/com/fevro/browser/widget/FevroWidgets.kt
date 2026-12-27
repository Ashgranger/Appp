package com.fevro.browser.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.fevro.browser.MainActivity
import com.fevro.browser.R

private fun buildWidgetPendingIntent(
    context: Context,
    action: String,
    requestCode: Int
): PendingIntent {
    val intent = Intent(context, MainActivity::class.java).apply {
        this.action = action
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
    }
    return PendingIntent.getActivity(
        context,
        requestCode,
        intent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )
}

class FevroSearchWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        for (appWidgetId in appWidgetIds) {
            val views = RemoteViews(context.packageName, R.layout.widget_fevro_search).apply {
                setOnClickPendingIntent(
                    R.id.widget_search_bar_area,
                    buildWidgetPendingIntent(context, MainActivity.ACTION_WIDGET_SEARCH, 7001)
                )
                setOnClickPendingIntent(
                    R.id.widget_btn_qr,
                    buildWidgetPendingIntent(context, MainActivity.ACTION_WIDGET_QR_SCANNER, 7002)
                )
                setOnClickPendingIntent(
                    R.id.widget_btn_voice,
                    buildWidgetPendingIntent(context, MainActivity.ACTION_WIDGET_VOICE_SEARCH, 7003)
                )
                setOnClickPendingIntent(
                    R.id.widget_btn_private,
                    buildWidgetPendingIntent(context, MainActivity.ACTION_SHORTCUT_INCOGNITO, 7004)
                )
            }
            appWidgetManager.updateAppWidget(appWidgetId, views)
        }
    }
}

class FevroQuickActionsWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        for (appWidgetId in appWidgetIds) {
            val views = RemoteViews(context.packageName, R.layout.widget_fevro_quick_actions).apply {
                setOnClickPendingIntent(
                    R.id.widget_qa_search_area,
                    buildWidgetPendingIntent(context, MainActivity.ACTION_WIDGET_SEARCH, 7101)
                )
                setOnClickPendingIntent(
                    R.id.widget_qa_btn_voice,
                    buildWidgetPendingIntent(context, MainActivity.ACTION_WIDGET_VOICE_SEARCH, 7102)
                )
                setOnClickPendingIntent(
                    R.id.widget_qa_new_tab,
                    buildWidgetPendingIntent(context, MainActivity.ACTION_SHORTCUT_NEW_TAB, 7103)
                )
                setOnClickPendingIntent(
                    R.id.widget_qa_private,
                    buildWidgetPendingIntent(context, MainActivity.ACTION_SHORTCUT_INCOGNITO, 7104)
                )
                setOnClickPendingIntent(
                    R.id.widget_qa_qr,
                    buildWidgetPendingIntent(context, MainActivity.ACTION_WIDGET_QR_SCANNER, 7105)
                )
                setOnClickPendingIntent(
                    R.id.widget_qa_bookmarks,
                    buildWidgetPendingIntent(context, MainActivity.ACTION_WIDGET_BOOKMARKS, 7106)
                )
            }
            appWidgetManager.updateAppWidget(appWidgetId, views)
        }
    }
}
