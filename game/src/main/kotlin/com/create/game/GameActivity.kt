package com.create.game

import android.app.Activity
import android.os.Bundle
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.webkit.WebViewAssetLoader

/**
 * Vista previa de apps/juegos HTML5 en el proceso aislado :game.
 * - Contenido servido por WebViewAssetLoader (https://appassets.androidplatform.net)
 *   sobre el directorio de la app: sin file:// y sin acceso amplio.
 * - JavaScript activado SOLO aquí (es el runtime del juego); el contenido se
 *   considera no confiable y el render cae controlado (onRenderProcessGone).
 */
class GameActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val entryPath = intent.getStringExtra(EXTRA_ENTRY) ?: run {
            finish()
            return
        }
        val entry = java.io.File(entryPath)
        if (!entry.exists()) {
            finish()
            return
        }

        val assetLoader = WebViewAssetLoader.Builder()
            .addPathHandler(
                "/assets/",
                WebViewAssetLoader.InternalStoragePathHandler(this, entry.parentFile ?: filesDir),
            )
            .build()

        val webView = WebView(this)
        setContentView(webView)
        webView.settings.javaScriptEnabled = true
        webView.settings.allowFileAccess = false
        webView.settings.allowContentAccess = false
        webView.settings.domStorageEnabled = true
        webView.webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(
                view: WebView,
                request: WebResourceRequest,
            ): android.webkit.WebResourceResponse? = assetLoader.shouldInterceptRequest(request.url)

            override fun onRenderProcessGone(view: WebView, detail: android.webkit.RenderProcessGoneDetail): Boolean {
                // El render murió: destruir la WebView y salir sin arrastrar a la UI.
                view.destroy()
                finish()
                return true
            }
        }

        if (entry.isFile && entry.extension.lowercase() == "html") {
            webView.loadDataWithBaseURL("https://appassets.androidplatform.net/assets/", entry.readText(), "text/html", "utf-8", null)
        } else {
            webView.loadUrl("https://appassets.androidplatform.net/assets/index.html")
        }
    }

    override fun onBackPressed() {
        finish()
    }

    companion object {
        const val EXTRA_ENTRY = "entryPath"

        fun intent(context: android.content.Context, entryPath: String): android.content.Intent =
            android.content.Intent()
                .setClassName(context.packageName, "com.create.game.GameActivity")
                .putExtra(EXTRA_ENTRY, entryPath)
    }
}
