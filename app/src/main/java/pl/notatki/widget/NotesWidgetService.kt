package pl.notatki.widget

import android.content.Context
import android.content.Intent
import android.text.Html
import android.widget.RemoteViews
import android.widget.RemoteViewsService

/** Dostarcza wiersze (notatki) do listy w widgecie. */
class NotesWidgetService : RemoteViewsService() {
    override fun onGetViewFactory(intent: Intent): RemoteViewsFactory = Factory(applicationContext)

    private class Factory(private val ctx: Context) : RemoteViewsFactory {
        private var notes: List<Api.Note> = emptyList()

        override fun onCreate() {
            notes = Api.cached(ctx)
        }

        // wywoływane w tle — tu wolno korzystać z sieci
        override fun onDataSetChanged() {
            notes = try {
                Api.fetch(ctx)
            } catch (e: Exception) {
                Api.cached(ctx)
            }
            NotesWidget.updateEmptyText(ctx, notes.isEmpty())
        }

        override fun onDestroy() {}

        override fun getCount() = notes.size

        override fun getViewAt(position: Int): RemoteViews {
            val n = notes.getOrNull(position) ?: return RemoteViews(ctx.packageName, R.layout.widget_item)
            val rv = RemoteViews(ctx.packageName, R.layout.widget_item)
            rv.setInt(R.id.item_root, "setBackgroundResource", background(n.color))

            val body = trimTrailing(Html.fromHtml(n.html, Html.FROM_HTML_MODE_COMPACT))
            val title = n.title.trim()

            if (title.isNotEmpty()) {
                rv.setTextViewText(R.id.title, title)
                rv.setViewVisibility(R.id.title, android.view.View.VISIBLE)
            } else {
                rv.setViewVisibility(R.id.title, android.view.View.GONE)
            }
            if (body.isNotBlank()) {
                rv.setTextViewText(R.id.body, body)
                rv.setViewVisibility(R.id.body, android.view.View.VISIBLE)
            } else {
                rv.setViewVisibility(R.id.body, android.view.View.GONE)
                if (title.isEmpty()) {
                    rv.setTextViewText(R.id.title, "Pusta notatka")
                    rv.setViewVisibility(R.id.title, android.view.View.VISIBLE)
                }
            }
            rv.setOnClickFillInIntent(R.id.item_root, Intent())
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

        override fun getLoadingView(): RemoteViews? = null
        override fun getViewTypeCount() = 1
        override fun getItemId(position: Int) = notes.getOrNull(position)?.id?.hashCode()?.toLong() ?: position.toLong()
        override fun hasStableIds() = true
    }
}
