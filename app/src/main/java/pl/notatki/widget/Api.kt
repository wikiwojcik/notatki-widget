package pl.notatki.widget

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** Pobieranie widocznych notatek z Supabase przez token widgetu (tylko odczyt). */
object Api {
    private const val SB_URL = "https://almlayuwocvgbkohxjgy.supabase.co"
    private const val SB_KEY = "sb_publishable__u6Dss0eJTK4eIoHcOLJNg_G85EDPVC"
    const val APP_URL = "https://wikiwojcik.github.io/notatki/"

    data class Note(val id: String, val title: String, val html: String, val color: String)

    private fun prefs(c: Context) = c.getSharedPreferences("widget", Context.MODE_PRIVATE)

    fun token(c: Context): String? = prefs(c).getString("token", null)?.takeIf { it.isNotBlank() }

    fun setToken(c: Context, token: String) {
        prefs(c).edit().putString("token", token.trim()).remove("cache").apply()
    }

    /** Ostatnio pobrane notatki — pokazywane, gdy nie ma internetu. */
    fun cached(c: Context): List<Note> = prefs(c).getString("cache", null)?.let { parse(it) } ?: emptyList()

    fun lastError(c: Context): String? = prefs(c).getString("error", null)

    /** Błąd przy rysowaniu widgetu (pokazywany w aplikacji, żeby łatwiej było go zgłosić). */
    fun widgetError(c: Context): String? = prefs(c).getString("widget_error", null)

    fun setWidgetError(c: Context, e: String?) {
        prefs(c).edit().apply { if (e == null) remove("widget_error") else putString("widget_error", e) }.apply()
    }

    @Throws(IOException::class)
    fun fetch(c: Context): List<Note> {
        val token = token(c) ?: throw IOException("Brak połączenia z kontem")
        try {
            val body = download(token)
            prefs(c).edit().putString("cache", body).remove("error").apply()
            return parse(body)
        } catch (e: IOException) {
            prefs(c).edit().putString("error", e.message ?: "Błąd sieci").apply()
            throw e
        }
    }

    private fun download(token: String): String {
        val conn = URL("$SB_URL/rest/v1/rpc/widget_notes").openConnection() as HttpURLConnection
        try {
            conn.requestMethod = "POST"
            conn.connectTimeout = 8000
            conn.readTimeout = 8000
            conn.doOutput = true
            conn.setRequestProperty("apikey", SB_KEY)
            conn.setRequestProperty("Content-Type", "application/json")
            conn.outputStream.use { it.write(JSONObject().put("p_token", token).toString().toByteArray()) }
            val code = conn.responseCode
            if (code !in 200..299) {
                val err = conn.errorStream?.bufferedReader()?.use { it.readText() } ?: ""
                throw IOException("Serwer odpowiedział $code $err".take(200))
            }
            return conn.inputStream.bufferedReader().use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }

    private fun parse(json: String): List<Note> {
        val arr = JSONArray(json)
        return (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            Note(
                id = o.optString("id"),
                title = o.optString("title"),
                html = o.optString("html"),
                color = o.optString("color", "yellow"),
            )
        }
    }
}
