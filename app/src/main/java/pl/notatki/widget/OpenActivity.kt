package pl.notatki.widget

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle

/**
 * Niewidoczny "przekaźnik" kliknięć z widgetu.
 * Android 14+ nie pozwala widgetowi otwierać adresu bezpośrednio z listy (zmienny PendingIntent
 * musi wskazywać konkretną aktywność), więc lista otwiera tę aktywność, a ona — stronę z notatką.
 */
class OpenActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val uri = intent?.data?.takeIf { it.scheme == "https" } ?: Uri.parse(Api.APP_URL)
        try {
            startActivity(Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: Exception) {
        }
        finish()
    }
}
