package ru.mesh.expressive

import android.net.Uri
import android.os.Bundle
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.*
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.ui.Modifier
import androidx.core.view.WindowCompat
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import okhttp3.OkHttpClient
import okhttp3.Request
import ru.mesh.expressive.data.local.SessionManager
import ru.mesh.expressive.data.remote.DnevnikRuApi
import ru.mesh.expressive.data.remote.DnevnikRuHttpException
import ru.mesh.expressive.ui.screens.DnevnikRuScreen
import ru.mesh.expressive.ui.screens.DnevnikRuState
import ru.mesh.expressive.ui.theme.MeshExpressiveTheme
import java.time.LocalDate
import kotlin.concurrent.thread

/** Вход в Дневник.ру и последние оценки. */
class DnevnikRuActivity : ComponentActivity() {
    private val client = OkHttpClient()
    private val prefs by lazy {
        EncryptedSharedPreferences.create(
            this, "dnevnik_ru",
            MasterKey.Builder(this).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build(),
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
    }
    private var state by mutableStateOf(DnevnikRuState())
    private var showLogin by mutableStateOf(false)
    private var generation = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val settings = SessionManager(this)
        // Новый ключ: токен со старым набором прав больше не используется
        prefs.edit().remove("token").apply()
        val saved = prefs.getString(TOKEN_KEY, null)
        if (saved != null) load(saved) else showLogin = true

        setContent {
            val dark = when (settings.themeMode) {
                "DARK" -> true
                "LIGHT" -> false
                else -> isSystemInDarkTheme()
            }
            MeshExpressiveTheme(
                darkTheme = dark,
                dynamicColor = settings.isMonetEnabled,
                amoledDark = settings.isAmoledDark,
                accentId = settings.accentPresetId,
                customAccentArgb = settings.customAccentArgb,
                wallpaperAccentArgb = settings.wallpaperAccentArgb
            ) {
                if (showLogin) {
                    LoginWebView()
                } else {
                    DnevnikRuScreen(
                        state = state,
                        onRefresh = {
                            prefs.getString(TOKEN_KEY, null)?.let(::load) ?: run { showLogin = true }
                        },
                        onLogin = {
                            generation++
                            prefs.edit().remove(TOKEN_KEY).apply()
                            state = DnevnikRuState()
                            showLogin = true
                        },
                        onBack = ::finish
                    )
                }
            }
        }
    }

    @Composable
    private fun LoginWebView() {
        var web by remember { mutableStateOf<WebView?>(null) }
        BackHandler {
            val view = web
            if (view != null && view.canGoBack()) view.goBack() else finish()
        }
        AndroidView(
            modifier = Modifier.fillMaxSize().safeDrawingPadding(),
            factory = { context ->
                WebView(context).apply {
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                    webViewClient = object : WebViewClient() {
                        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) =
                            captureToken(request.url)

                        override fun onPageStarted(view: WebView, url: String, favicon: android.graphics.Bitmap?) {
                            if (captureToken(Uri.parse(url))) view.stopLoading()
                        }
                    }
                    loadUrl(DnevnikRuApi.AUTH_URL)
                    web = this
                }
            },
            onRelease = { it.destroy() }
        )
    }

    /** Токен принимается только из адреса на домене dnevnik.ru. */
    private fun captureToken(url: Uri): Boolean {
        val host = url.host.orEmpty()
        if (url.scheme != "https" || (host != "dnevnik.ru" && !host.endsWith(".dnevnik.ru"))) return false
        val token = url.encodedFragment.orEmpty().split('&')
            .firstOrNull { it.startsWith("access_token=") }
            ?.substringAfter('=')?.let(Uri::decode)
        if (token.isNullOrEmpty()) return false
        if (showLogin) {
            prefs.edit().putString(TOKEN_KEY, token).apply()
            showLogin = false
            load(token)
        }
        return true
    }

    private fun load(token: String) {
        if (state.loading) return
        val current = ++generation
        state = state.copy(loading = true, error = null)
        thread {
            val result = runCatching {
                DnevnikRuApi.recentMarks(LocalDate.now(), pause = { Thread.sleep(200) }) { get(it, token) }
            }
            runOnUiThread {
                if (current != generation) return@runOnUiThread
                state = result.fold(
                    onSuccess = { DnevnikRuState(marks = it, loaded = true) },
                    onFailure = {
                        val needsLogin = (it as? DnevnikRuHttpException)?.needsLogin == true
                        state.copy(
                            loading = false,
                            needsLogin = needsLogin,
                            error = when {
                                needsLogin -> "Дневник.ру не дал доступ. Войдите заново и разрешите запрошенные права."
                                it is DnevnikRuHttpException -> "Сервер Дневник.ру ответил ошибкой ${it.code}."
                                it is java.io.IOException -> "Нет связи с Дневник.ру. Проверьте интернет."
                                else -> it.message ?: "Не удалось загрузить оценки."
                            }
                        )
                    }
                )
            }
        }
    }

    private fun get(path: String, token: String): String {
        val request = Request.Builder()
            .url("https://api.dnevnik.ru/v2/$path")
            .header("Access-Token", token)
            .header("Accept", "application/json")
            .build()
        client.newCall(request).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) throw DnevnikRuHttpException(response.code, body)
            return body
        }
    }

    private companion object {
        const val TOKEN_KEY = "token_v2"
    }
}
