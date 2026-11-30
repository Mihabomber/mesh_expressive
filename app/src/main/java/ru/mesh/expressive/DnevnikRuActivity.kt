package ru.mesh.expressive

import android.app.Activity
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.*
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import kotlin.concurrent.thread

/** Отдельный экран: оценки из Дневник.ру по access token пользователя. */
class DnevnikRuActivity : Activity() {
    private val client = OkHttpClient()
    private val prefs by lazy {
        EncryptedSharedPreferences.create(
            this, "dnevnik_ru",
            MasterKey.Builder(this).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build(),
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
    }

    private lateinit var web: WebView
    private lateinit var output: TextView
    private lateinit var panel: ScrollView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        output = TextView(this).apply { textSize = 16f; setTextIsSelectable(true) }
        val refresh = Button(this).apply { text = "Обновить оценки" }
        val relogin = Button(this).apply { text = "Войти заново" }
        val pad = (16 * resources.displayMetrics.density).toInt()
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
            addView(refresh); addView(relogin); addView(output)
        }
        panel = ScrollView(this).apply { addView(column) }
        web = WebView(this)
        web.settings.javaScriptEnabled = true
        web.settings.domStorageEnabled = true
        CookieManager.getInstance().setAcceptThirdPartyCookies(web, true)
        web.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) =
                captureToken(request.url)

            override fun onPageStarted(view: WebView, url: String, favicon: android.graphics.Bitmap?) {
                if (captureToken(Uri.parse(url))) view.stopLoading()
            }
        }
        setContentView(FrameLayout(this).apply {
            fitsSystemWindows = true
            addView(panel); addView(web)
        })
        refresh.setOnClickListener { prefs.getString("token", null)?.let(::show) ?: login() }
        relogin.setOnClickListener {
            prefs.edit().remove("token").apply()
            login()
        }
        prefs.getString("token", null)?.let(::show) ?: login()
    }

    private fun login() {
        panel.visibility = View.GONE
        web.visibility = View.VISIBLE
        web.loadUrl(AUTH_URL)
    }

    /** Токен принимается только из адреса на домене dnevnik.ru. */
    private fun captureToken(url: Uri): Boolean {
        val host = url.host.orEmpty()
        if (url.scheme != "https" || (host != "dnevnik.ru" && !host.endsWith(".dnevnik.ru"))) return false
        val token = url.encodedFragment.orEmpty().split('&')
            .firstOrNull { it.startsWith("access_token=") }
            ?.substringAfter('=')?.let(Uri::decode)
        if (token.isNullOrEmpty()) return false
        prefs.edit().putString("token", token).apply()
        show(token)
        return true
    }

    private var loading = false

    private fun show(token: String) {
        web.visibility = View.GONE
        panel.visibility = View.VISIBLE
        if (loading) return
        loading = true
        output.text = "Загрузка..."
        thread {
            val result = runCatching { loadMarks(token) }
                .getOrElse { "Ошибка: ${it.message}" }
            runOnUiThread { output.text = result; loading = false }
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (web.visibility == View.VISIBLE && web.canGoBack()) web.goBack() else super.onBackPressed()
    }

    private fun get(path: String, token: String): String {
        val request = Request.Builder()
            .url("https://api.dnevnik.ru/v2/$path")
            .header("Access-Token", token)
            .header("Accept", "application/json")
            .build()
        client.newCall(request).execute().use { response ->
            val body = response.body?.string().orEmpty()
            check(response.isSuccessful) { "HTTP ${response.code} на $path\n${body.take(300)}" }
            return body
        }
    }

    private fun loadMarks(token: String): String {
        val context = JSONObject(get("users/me/context", token))
        val personId = context.getLong("personId")
        val groups = context.getJSONArray("eduGroups")
        check(groups.length() > 0) { "В аккаунте нет класса (нужен аккаунт ученика)" }
        val group = groups.getJSONObject(0)
        // id_str сохраняет длинные идентификаторы без потерь
        val groupId = group.optString("id_str").ifEmpty { group.getLong("id").toString() }

        val today = LocalDate.now()
        val from = today.minusDays(30)

        val subjects = JSONArray(get("edu-groups/$groupId/subjects", token))
        val recent = mutableListOf<Pair<String, String>>() // дата -> предмет и оценка
        for (i in 0 until subjects.length()) {
            val subject = subjects.getJSONObject(i)
            val subjectId = subject.optString("id_str").ifEmpty { subject.getLong("id").toString() }
            val marks = JSONArray(
                get("persons/$personId/subjects/$subjectId/marks/$from/$today", token)
            )
            for (j in 0 until marks.length()) {
                val mark = marks.getJSONObject(j)
                recent += mark.optString("date") to
                    "${subject.optString("name")}: ${mark.optString("value")}"
            }
            Thread.sleep(200) // не долбим API
        }
        if (recent.isEmpty()) return "За последние 30 дней оценок не найдено"
        return "Последние оценки (за 30 дней)\n\n" +
            recent.sortedByDescending { it.first }.joinToString("\n\n") {
                "${it.first.take(10)}\n${it.second}"
            }
    }

    private companion object {
        // client_id взят из README сторонней библиотеки DnevnikRuAPI; лучше заменить на свой
        const val AUTH_URL = "https://login.dnevnik.ru/oauth2?response_type=token" +
            "&client_id=b8006d75-70a9-4291-885c-13d8511bb2ae&scope=CommonInfo,EducationalInfo"
    }
}
