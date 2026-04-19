package com.fieldexplorer.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.widget.RemoteViews
import com.fieldexplorer.R
import com.fieldexplorer.camera.CameraActivity

class CameraWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        appWidgetIds.forEach { appWidgetId ->
            val views = RemoteViews(context.packageName, R.layout.widget_camera).apply {
                setOnClickPendingIntent(
                    R.id.widget_camera_button,
                    PendingIntent.getActivity(
                        context,
                        0,
                        CameraActivity.createIntent(context),
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                    ),
                )
            }
            appWidgetManager.updateAppWidget(appWidgetId, views)
        }
    }
}
