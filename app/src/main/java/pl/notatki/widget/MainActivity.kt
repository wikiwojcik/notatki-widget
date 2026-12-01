package pl.notatki.widget

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.net.Uri
import android.os.Bundle
import android.util.TypedValue
import android.view.Gravity
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import kotlin.concurrent.thread

/** Ekran połączenia widgetu z kontem (token z aplikacji "Notatki"). */
class MainActivity : Activity() {
    private lateinit var status: TextView
    private lateinit var tokenField: EditText

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.parseColor("#FAF8F3")

        val ink = Color.parseColor("#2B2620")
        val soft = Color.parseColor("#6F665B")
        fun dp(v: Int) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), resources.displayMetrics).toInt()
        fun text(s: String, size: Float, color: Int = ink, bold: Boolean = false) = TextView(this).apply {
            text = s
            setTextColor(color)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, size)
            typeface = Typeface.create(Typeface.SERIF, if (bold) Typeface.BOLD else Typeface.NORMAL)
            setPadding(0, dp(6), 0, dp(6))
        }

        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(24), dp(48), dp(24), dp(24))
            setBackgroundColor(Color.parseColor("#FAF8F3"))
        }
        col.addView(text("Notatki widget", 26f, bold = true))
        col.addView(
            text(
                "1. Otwórz aplikację Notatki, kliknij chmurkę i wybierz „Połącz widget”.\n" +
                    "2. Przytrzymaj palec na ekranie głównym → Widżety → Notatki widget.\n\n" +
                    "Widget pokazuje notatki widoczne z boku i odświeża się co ok. 30 min albo po dotknięciu ↻.",
                16f, soft,
            )
        )
        status = text("", 16f, bold = true).apply { setPadding(0, dp(12), 0, dp(12)) }
        col.addView(status)

        col.addView(
            Button(this).apply {
                text = "Otwórz Notatki, żeby połączyć"
                setOnClickListener { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(Api.APP_URL))) }
            }
        )

        col.addView(text("Albo wklej kod widgetu ręcznie:", 14f, soft).apply { setPadding(0, dp(24), 0, 0) })
        tokenField = EditText(this).apply {
            hint = "Kod widgetu"
            setSingleLine()
            setText(Api.token(this@MainActivity) ?: "")
        }
        col.addView(tokenField)
        col.addView(
            Button(this).apply {
                text = "Zapisz kod"
                setOnClickListener { connect(tokenField.text.toString()) }
            }
        )

        setContentView(ScrollView(this).apply {
            setBackgroundColor(Color.parseColor("#FAF8F3"))
            addView(col)
        })
        col.gravity = Gravity.TOP

        if (!handle(intent)) showState()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handle(intent)
    }

    /** notatkiwidget://setup?token=... z aplikacji Notatki */
    private fun handle(intent: Intent?): Boolean {
        val data = intent?.data ?: return false
        if (data.scheme != "notatkiwidget") return false
        val token = data.getQueryParameter("token") ?: return false
        tokenField.setText(token)
        connect(token)
        return true
    }

    private fun connect(token: String) {
        if (token.isBlank()) {
            status.text = "Wklej kod widgetu."
            return
        }
        Api.setToken(this, token)
        status.text = "Sprawdzam połączenie…"
        thread {
            var msg = try {
                val n = Api.fetch(this).size
                "Połączono ✓ Widget widzi notatek: $n.\nDodaj go: przytrzymaj ekran główny → Widżety → Notatki widget."
            } catch (e: Exception) {
                "Nie udało się połączyć: ${e.message}"
            }
            NotesWidget.refreshNow(this)
            Api.widgetError(this)?.let { msg += "\n\nBłąd widgetu: $it" }
            runOnUiThread { status.text = msg }
        }
    }

    private fun showState() {
        val token = Api.token(this)
        if (token == null) {
            status.text = "Widget nie jest jeszcze połączony."
            return
        }
        // przy otwarciu aplikacji: od razu odśwież widget i pokaż ewentualny błąd
        connect(token)
    }
}
