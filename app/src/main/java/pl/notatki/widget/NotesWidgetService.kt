package pl.notatki.widget

import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import android.widget.RemoteViewsService

/** Lista notatek dla starszych Androidów (przed 12). Nowsze dostają listę bezpośrednio z NotesWidget. */
class NotesWidgetService : RemoteViewsService() {
    override fun onGetViewFactory(intent: Intent): RemoteViewsFactory = Factory(applicationContext)

    private class Factory(private val ctx: Context) : RemoteViewsFactory {
        private var notes: List<Api.Note> = emptyList()

        override fun onCreate() {
            notes = Api.cached(ctx)
        }

        override fun onDataSetChanged() {
            notes = Api.cached(ctx)
        }

        override fun onDestroy() {}
        override fun getCount() = notes.size
        override fun getViewAt(position: Int): RemoteViews =
            notes.getOrNull(position)?.let { NotesWidget.itemViews(ctx, it) }
                ?: RemoteViews(ctx.packageName, R.layout.widget_item)

        override fun getLoadingView(): RemoteViews? = null
        override fun getViewTypeCount() = 1
        override fun getItemId(position: Int) = notes.getOrNull(position)?.id?.hashCode()?.toLong() ?: position.toLong()
        override fun hasStableIds() = true
    }
}
