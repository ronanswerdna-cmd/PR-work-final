package com.example.browser

import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.ApplicationInfo
import android.graphics.Bitmap
import android.view.ViewGroup
import android.webkit.ConsoleMessage
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import com.example.data.AppRepository
import com.example.domain.DataSaverPolicy
import com.example.domain.DomainWhitelist
import com.example.domain.LogLevel
import com.example.domain.SiteTarget
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.ByteArrayInputStream
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.resume

class PRBrowserJsBridge(
    private val site: SiteTarget,
    private val repository: AppRepository
) {
    @JavascriptInterface
    fun log(level: String, message: String) {
        val parsed = runCatching { LogLevel.valueOf(level.uppercase()) }.getOrDefault(LogLevel.JS)
        repository.log(parsed, "JS:${site.name}", message)
    }

    @JavascriptInterface
    fun reportBlocked(domain: String, reason: String) {
        repository.recordBlockedDomain(domain, reason)
    }
}

class RestrictedWebViewFactory(
    private val appContext: Context,
    private val repository: AppRepository
) {
    private val dataSaverPolicy = DataSaverPolicy()
    private val webViews = ConcurrentHashMap<SiteTarget, KeepAliveWebView>()
    private val loadWaiters = ConcurrentHashMap<SiteTarget, CompletableDeferred<Unit>>()

    @SuppressLint("SetJavaScriptEnabled")
    fun getOrCreate(target: SiteTarget): KeepAliveWebView {
        return webViews.getOrPut(target) {
            KeepAliveWebView(appContext).apply {
                val config = repository.preferences.config.value
                applySoftwareRendering(config.useSoftwareRendering)

                settings.apply {
                    javaScriptEnabled = true
                    domStorageEnabled = true
                    databaseEnabled = true
                    loadWithOverviewMode = true
                    useWideViewPort = true
                    mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                    mediaPlaybackRequiresUserGesture = true
                    cacheMode = WebSettings.LOAD_DEFAULT
                    userAgentString = sanitizeWebViewUserAgent(userAgentString)
                    setSupportMultipleWindows(false)
                }

                CookieManager.getInstance().setAcceptCookie(true)
                CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)

                addJavascriptInterface(PRBrowserJsBridge(target, repository), "PRBrowserJsBridge")

                webChromeClient = WebChromeClient()
                webViewClient = object : WebViewClient() {

                    // view.url est interdit hors du thread UI : on mémorise l'URL ici
                    @Volatile private var currentPageUrl: String? = null

                    override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
                        super.onPageStarted(view, url, favicon)
                        currentPageUrl = url
                    }

                    override fun doUpdateVisitedHistory(view: WebView, url: String?, isReload: Boolean) {
                        super.doUpdateVisitedHistory(view, url, isReload)
                        currentPageUrl = url
                    }

                    override fun shouldOverrideUrlLoading(
                        view: WebView,
                        request: WebResourceRequest
                    ): Boolean {
                        val rawUrl = request.url?.toString() ?: return true
                        val resolved = DomainWhitelist.resolveExternalIntentToHttps(rawUrl)
                        if (resolved == null) {
                            val host = request.url?.host ?: rawUrl.take(48)
                            repository.recordBlockedDomain(host, "redirection_externe_bloquee")
                            repository.log(LogLevel.WARN, "WebView", "Redirection externe bloquée : $host")
                            return true
                        }
                        if (resolved != rawUrl) {
                            repository.log(LogLevel.INFO, "WebView", "Conversion lien externe vers HTTPS interne")
                            view.loadUrl(resolved)
                            return true
                        }
                        return false
                    }

                    override fun shouldInterceptRequest(
                        view: WebView,
                        request: WebResourceRequest
                    ): WebResourceResponse? {
                        val dataSaver = repository.preferences.config.value.dataSaverEnabled
                        val decision = dataSaverPolicy.evaluate(request, currentPageUrl, dataSaver)
                        if (decision.blocked) {
                            val host = request.url?.host ?: "inconnu"
                            repository.recordBlockedDomain(host, decision.reason ?: "eco_data")
                            return WebResourceResponse(
                                "text/plain",
                                "utf-8",
                                204,
                                "Blocked",
                                emptyMap(),
                                ByteArrayInputStream(ByteArray(0))
                            )
                        }
                        return super.shouldInterceptRequest(view, request)
                    }

                    override fun onPageFinished(view: WebView, url: String?) {
                        super.onPageFinished(view, url)
                        loadWaiters.remove(target)?.complete(Unit)
                        val cookies = CookieManager.getInstance().getCookie(url ?: target.baseUrl)
                        if (DomainWhitelist.detectSessionFromCookies(target, cookies, url)) {
                            repository.log(LogLevel.INFO, "Session", "Cookies valides détectés sur ${target.label}")
                        }
                    }
                }

                loadUrl(target.baseUrl)
            }
        }
    }

    fun applySoftwareRenderingToAll(enabled: Boolean) {
        webViews.values.forEach { it.applySoftwareRendering(enabled) }
    }

    suspend fun loadUrlAndWait(target: SiteTarget, url: String, timeoutMs: Long = 20_000L): Boolean {
        val wv = withContext(Dispatchers.Main) { getOrCreate(target) }
        val waiter = CompletableDeferred<Unit>()
        loadWaiters[target] = waiter
        withContext(Dispatchers.Main) {
            val safe = DomainWhitelist.resolveExternalIntentToHttps(url) ?: target.baseUrl
            wv.loadUrl(safe)
        }
        return withTimeoutOrNull(timeoutMs) {
            waiter.await()
            true
        } ?: false
    }

    suspend fun evaluateJs(target: SiteTarget, script: String): String {
        val wv = withContext(Dispatchers.Main) { getOrCreate(target) }
        return withContext(Dispatchers.Main) {
            suspendCancellableCoroutine { cont ->
                wv.evaluateJavascript(script) { value ->
                    if (cont.isActive) {
                        cont.resume(value ?: "null")
                    }
                }
            }
        }
    }

    suspend fun tapViewport(target: SiteTarget, cx: Float, cy: Float, vw: Float, vh: Float) {
        withContext(Dispatchers.Main) {
            getOrCreate(target).performNativeTapFromViewport(cx, cy, vw, vh)
        }
    }

    suspend fun currentUrl(target: SiteTarget): String? = withContext(Dispatchers.Main) {
        webViews[target]?.url
    }

    fun sanitizeWebViewUserAgent(rawUa: String): String {
        return rawUa
            .replace("; wv", "")
            .replace(Regex("Version/\\d+\\.\\d+\\s*"), "")
            .replace(Regex("\\s{2,}"), " ")
            .trim()
    }

    fun createIsolatedLoginWebView(
        context: Context,
        target: SiteTarget,
        onRendererGone: () -> Unit = {},
        onSessionDetected: (String) -> Unit
    ): WebView {
        val isInstagram = target.baseUrl.contains("instagram.com")
        val startUrl = if (isInstagram) INSTAGRAM_LOGIN_URL else target.baseUrl

        // Inspection via chrome://inspect, uniquement en build debug
        if (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0) {
            WebView.setWebContentsDebuggingEnabled(true)
        }

        return WebView(context).apply {
            // Correctif principal : sans ceci, AndroidView attribue WRAP_CONTENT et
            // Chromium peut calculer une hauteur CSS nulle (page React blanche).
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )

            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.databaseEnabled = true
            settings.useWideViewPort = true
            settings.loadWithOverviewMode = true
            settings.setSupportMultipleWindows(false)
            settings.userAgentString = sanitizeWebViewUserAgent(settings.userAgentString)

            CookieManager.getInstance().setAcceptCookie(true)
            CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)

            webChromeClient = object : WebChromeClient() {
                override fun onConsoleMessage(message: ConsoleMessage): Boolean {
                    if (message.messageLevel() == ConsoleMessage.MessageLevel.ERROR) {
                        repository.log(LogLevel.WARN, "LoginJS", message.message().take(300))
                    }
                    return false
                }
            }

            webViewClient = object : WebViewClient() {
                private fun checkSession(url: String?) {
                    val current = url ?: target.baseUrl
                    val cookies = CookieManager.getInstance().getCookie(current)
                    if (DomainWhitelist.detectSessionFromCookies(target, cookies, current)) {
                        onSessionDetected(current)
                    }
                }

                override fun onPageFinished(view: WebView, url: String?) {
                    super.onPageFinished(view, url)
                    checkSession(url)
                }

                // Navigations SPA (history.pushState) : pas de onPageFinished
                override fun doUpdateVisitedHistory(view: WebView, url: String?, isReload: Boolean) {
                    super.doUpdateVisitedHistory(view, url, isReload)
                    checkSession(url)
                }

                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                    val uri = request.url ?: return true
                    // intent://, instagram://, market:// et http sont ignorés
                    if (!"https".equals(uri.scheme, ignoreCase = true)) {
                        repository.log(LogLevel.INFO, "Login", "Lien ignoré : ${uri.scheme}")
                        return true
                    }
                    // Les iframes (captcha, vérification) ne sont pas filtrées ici
                    if (!request.isForMainFrame) return false
                    val allowed = isLoginHostAllowed(uri.host)
                    if (!allowed) repository.log(LogLevel.WARN, "Login", "Hôte bloqué : ${uri.host}")
                    return !allowed
                }

                override fun onReceivedError(
                    view: WebView,
                    request: WebResourceRequest,
                    error: WebResourceError
                ) {
                    repository.log(LogLevel.WARN, "Login", "Erreur ${error.description} : ${request.url.host}")
                }

                override fun onReceivedHttpError(
                    view: WebView,
                    request: WebResourceRequest,
                    errorResponse: WebResourceResponse
                ) {
                    repository.log(
                        LogLevel.WARN, "Login",
                        "HTTP ${errorResponse.statusCode} : ${request.url.host}${request.url.path}"
                    )
                }

                override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
                    repository.log(LogLevel.WARN, "Login", "Le moteur de rendu WebView s'est arrêté")
                    onRendererGone()
                    return true
                }
            }

            loadUrl(startUrl)
        }
    }

    private fun isLoginHostAllowed(host: String?): Boolean {
        val h = host?.lowercase() ?: return false
        return LOGIN_HOSTS.any { h == it || h.endsWith(".$it") } || DomainWhitelist.isHostAllowed(h)
    }

    fun destroyAll() {
        webViews.values.forEach { it.destroy() }
        webViews.clear()
        loadWaiters.clear()
    }

    private companion object {
        const val INSTAGRAM_LOGIN_URL = "https://www.instagram.com/accounts/login/"
        val LOGIN_HOSTS = listOf("instagram.com", "facebook.com", "meta.com")
    }
}
