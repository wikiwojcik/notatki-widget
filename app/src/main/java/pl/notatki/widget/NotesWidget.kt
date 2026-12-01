package pl.notatki.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.text.Html
import android.view.View
import android.widget.RemoteViews
import kotlin.concurrent.thread

class NotesWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        refreshAsync(context)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_REFRESH) refreshAsync(context)
    }

    // pobranie w tle; goAsync pozwala dokończyć po wyjściu z onReceive
    private fun refreshAsync(context: Context) {
        val pending = goAsync()
        thread {
            try {
                refreshNow(context)
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val ACTION_REFRESH = "pl.notatki.widget.REFRESH"

        private fun ids(context: Context): IntArray =
            AppWidgetManager.getInstance(context).getAppWidgetIds(ComponentName(context, NotesWidget::class.java))

        /** Pobiera notatki (lub bierze ostatnie zapisane) i przerysowuje widgety. Wołać poza wątkiem UI. */
        fun refreshNow(context: Context) {
            val ids = ids(context)
            if (ids.isEmpty()) return
            val manager = AppWidgetManager.getInstance(context)
            var failed = false
            val notes = if (Api.token(context) == null) emptyList() else try {
                Api.fetch(context)
            } catch (e: Exception) {
                failed = true
                Api.cached(context)
            }
            ids.forEach {
                try {
                    manager.updateAppWidget(it, build(context, it, notes, failed))
                    Api.setWidgetError(context, null)
                } catch (e: Throwable) {
                    // zamiast wiecznego "Ładuję…" pokaż, co poszło nie tak
                    Api.setWidgetError(context, e.toString())
                    val rv = RemoteViews(context.packageName, R.layout.widget)
                    rv.setTextViewText(R.id.empty, "Błąd widgetu:\n" + e.toString().take(160))
                    rv.setOnClickPendingIntent(
                        R.id.empty,
                        PendingIntent.getBroadcast(
                            context, 3,
                            Intent(context, NotesWidget::class.java).setAction(ACTION_REFRESH),
                            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                        ),
                    )
                    try {
                        manager.updateAppWidget(it, rv)
                    } catch (_: Throwable) {
                    }
                }
            }
            if (Build.VERSION.SDK_INT < 31) manager.notifyAppWidgetViewDataChanged(ids, R.id.list)
        }

        fun refreshAll(context: Context) {
            thread { refreshNow(context) }
        }

        private fun appIntent(uri: String) =
            Intent(Intent.ACTION_VIEW, Uri.parse(uri)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

        /** Adres otwierający konkretną notatkę do edycji. */
        fun noteUrl(id: String) = Api.APP_URL + "?note=" + Uri.encode(id)

        fun itemViews(ctx: Context, n: Api.Note): RemoteViews {
            val rv = RemoteViews(ctx.packageName, R.layout.widget_item)
            rv.setInt(R.id.item_root, "setBackgroundResource", background(n.color))
            val body = trimTrailing(Html.fromHtml(n.html, Html.FROM_HTML_MODE_COMPACT))
            val title = n.title.trim()
            when {
                title.isNotEmpty() -> {
                    rv.setTextViewText(R.id.title, title)
                    rv.setViewVisibility(R.id.title, View.VISIBLE)
                }
                body.isBlank() -> {
                    rv.setTextViewText(R.id.title, "Pusta notatka")
                    rv.setViewVisibility(R.id.title, View.VISIBLE)
                }
                else -> rv.setViewVisibility(R.id.title, View.GONE)
            }
            if (body.isNotBlank()) {
                rv.setTextViewText(R.id.body, body)
                rv.setViewVisibility(R.id.body, View.VISIBLE)
            } else {
                rv.setViewVisibility(R.id.body, View.GONE)
            }
            // dotknięcie notatki: otwórz ją w aplikacji Notatki
            rv.setOnClickFillInIntent(R.id.item_root, Intent().setData(Uri.parse(noteUrl(n.id))))
            return rv
        }

        private fun trimTrailing(s: CharSequence): CharSequence {
            var end = s.length
            while (end > 0 && s[end - 1].isWhitespace()) end--
            return s.subSequence(0, end)
        }

        private fun background(color: String) = when (color) {
            "green" -> R.drawable.note_green
            "blue" -> R.drawable.note_blue
            "pink" -> R.drawable.note_pink
            "gray" -> R.drawable.note_gray
            else -> R.drawable.note_yellow
        }

        @Suppress("DEPRECATION")
        private fun build(context: Context, id: Int, notes: List<Api.Note>, failed: Boolean): RemoteViews {
            val rv = RemoteViews(context.packageName, R.layout.widget)
            val hasToken = Api.token(context) != null

            if (Build.VERSION.SDK_INT >= 31) {
                val items = RemoteViews.RemoteCollectionItems.Builder().setHasStableIds(true).setViewTypeCount(1)
                notes.forEach { items.addItem(it.id.hashCode().toLong(), itemViews(context, it)) }
                rv.setRemoteAdapter(R.id.list, items.build())
            } else {
                val svc = Intent(context, NotesWidgetService::class.java).apply {
                    putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
                    data = Uri.parse(toUri(Intent.URI_INTENT_SCHEME))
                }
                rv.setRemoteAdapter(R.id.list, svc)
            }
            rv.setEmptyView(R.id.list, R.id.empty)
            rv.setTextViewText(
                R.id.empty,
                when {
                    !hasToken -> "Dotknij, żeby połączyć widget z notatkami"
                    failed && notes.isEmpty() -> "Nie udało się pobrać notatek.\nDotknij, żeby spróbować ponownie."
                    else -> "Brak widocznych notatek"
                },
            )

            // szablon kliknięcia w notatkę — adres uzupełnia każda notatka
            // musi być jawna aktywność — Android 14+ odrzuca zmienne PendingIntenty bez celu
            val template = PendingIntent.getActivity(
                context, 1,
                Intent(context, OpenActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE,
            )
            rv.setPendingIntentTemplate(R.id.list, template)

            val openApp = PendingIntent.getActivity(
                context, 5, appIntent(Api.APP_URL), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            rv.setOnClickPendingIntent(R.id.header, openApp)

            val newNote = PendingIntent.getActivity(
                context, 2, appIntent(Api.APP_URL + "?new=1"), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            rv.setOnClickPendingIntent(R.id.btn_add, newNote)

            val refresh = PendingIntent.getBroadcast(
                context, 3,
                Intent(context, NotesWidget::class.java).setAction(ACTION_REFRESH),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            rv.setOnClickPendingIntent(R.id.btn_refresh, refresh)

            val emptyAction = if (!hasToken) PendingIntent.getActivity(
                context, 4,
                Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            ) else refresh
            rv.setOnClickPendingIntent(R.id.empty, emptyAction)
            return rv
        }
    }
}
