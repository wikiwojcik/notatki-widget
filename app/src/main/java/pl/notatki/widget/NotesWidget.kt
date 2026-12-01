package pl.notatki.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.RemoteViews

class NotesWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        ids.forEach { manager.updateAppWidget(it, build(context, it)) }
        manager.notifyAppWidgetViewDataChanged(ids, R.id.list)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_REFRESH) refreshAll(context)
    }

    companion object {
        const val ACTION_REFRESH = "pl.notatki.widget.REFRESH"

        fun refreshAll(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, NotesWidget::class.java))
            if (ids.isEmpty()) return
            ids.forEach { manager.updateAppWidget(it, build(context, it)) }
            manager.notifyAppWidgetViewDataChanged(ids, R.id.list)
        }

        /** Tekst pod listą, gdy nie ma czego pokazać. */
        fun updateEmptyText(context: Context, empty: Boolean) {
            if (!empty) return
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, NotesWidget::class.java))
            val text = when {
                Api.token(context) == null -> "Dotknij, żeby połączyć widget z notatkami"
                Api.lastError(context) != null -> "Nie udało się pobrać notatek.\nDotknij ↻, żeby spróbować ponownie."
                else -> "Brak widocznych notatek"
            }
            ids.forEach {
                val rv = RemoteViews(context.packageName, R.layout.widget)
                rv.setTextViewText(R.id.empty, text)
                manager.partiallyUpdateAppWidget(it, rv)
            }
        }

        @Suppress("DEPRECATION")
        private fun build(context: Context, id: Int): RemoteViews {
            val rv = RemoteViews(context.packageName, R.layout.widget)

            val svc = Intent(context, NotesWidgetService::class.java).apply {
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
                data = Uri.parse(toUri(Intent.URI_INTENT_SCHEME))
            }
            rv.setRemoteAdapter(R.id.list, svc)
            rv.setEmptyView(R.id.list, R.id.empty)

            val openApp = PendingIntent.getActivity(
                context, 1,
                Intent(Intent.ACTION_VIEW, Uri.parse(Api.APP_URL)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE,
            )
            rv.setPendingIntentTemplate(R.id.list, openApp)
            rv.setOnClickPendingIntent(R.id.header, openApp)

            val newNote = PendingIntent.getActivity(
                context, 2,
                Intent(Intent.ACTION_VIEW, Uri.parse(Api.APP_URL + "?new=1")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            rv.setOnClickPendingIntent(R.id.btn_add, newNote)

            val refresh = PendingIntent.getBroadcast(
                context, 3,
                Intent(context, NotesWidget::class.java).setAction(ACTION_REFRESH),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            rv.setOnClickPendingIntent(R.id.btn_refresh, refresh)

            // pusty widget: bez tokenu otwórz konfigurację, z tokenem odśwież
            val emptyAction = if (Api.token(context) == null) {
                PendingIntent.getActivity(
                    context, 4,
                    Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )
            } else refresh
            rv.setOnClickPendingIntent(R.id.empty, emptyAction)
            if (Api.token(context) == null) rv.setTextViewText(R.id.empty, "Dotknij, żeby połączyć widget z notatkami")
            return rv
        }
    }
}
