package ru.mesh.expressive

import android.app.Activity
import android.net.Uri
import android.os.Bundle
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import ru.mesh.expressive.data.local.SessionManager
import ru.mesh.expressive.data.remote.DnevnikRuApi

/** Только вход: получает токен Дневник.ру и возвращает пользователя в приложение. */
class DnevnikRuActivity : Activity() {
    private lateinit var web: WebView
    private var finished = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        web = WebView(this)
        web.settings.javaScriptEnabled = true
        web.settings.domStorageEnabled = true
        web.settings.allowFileAccess = false
        web.settings.allowContentAccess = false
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
            addView(web)
        })
        web.loadUrl(DnevnikRuApi.AUTH_URL)
    }

    /** Токен принимается только из адреса на домене dnevnik.ru. */
    private fun captureToken(url: Uri): Boolean {
        val host = url.host.orEmpty()
        if (url.scheme != "https" || (host != "dnevnik.ru" && !host.endsWith(".dnevnik.ru"))) return false
        val token = url.encodedFragment.orEmpty().split('&')
            .firstOrNull { it.startsWith("access_token=") }
            ?.substringAfter('=')?.let(Uri::decode)
        if (token.isNullOrEmpty()) return false
        if (!finished) {
            finished = true
            SessionManager(this).dnevnikRuToken = token
            setResult(RESULT_OK)
            finish()
        }
        return true
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (web.canGoBack()) web.goBack() else super.onBackPressed()
    }

    override fun onDestroy() {
        web.destroy()
        super.onDestroy()
    }
}
