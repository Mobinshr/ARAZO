package com.mobinsharifi.arazo

import android.app.Activity
import android.app.AlertDialog
import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.net.Uri
import android.net.http.SslError
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.InputType
import android.util.Base64
import android.util.Log
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.webkit.CookieManager
import android.webkit.DownloadListener
import android.webkit.SslErrorHandler
import android.webkit.URLUtil
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebSettings
import android.webkit.JsResult
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.FileProvider
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.KeyStore
import java.util.concurrent.Executors
import org.json.JSONArray
import org.json.JSONObject

class MainActivity : Activity() {

    private data class BrowserTab(
        val id: Long,
        var webView: WebView,
        var title: String = "برگهٔ جدید",
        var url: String = "",
        var isHome: Boolean = true,
        var isLoaded: Boolean = false,
        var isPrivate: Boolean = false,
        var faviconDataUrl: String? = null
    )

    private lateinit var storage: BrowserStorage
    private lateinit var sessionStore: BrowserSessionStore
    private lateinit var root: FrameLayout
    private lateinit var chromeView: BrowserChromeWebView
    private lateinit var uiSettingsStore: BrowserUiSettingsStore
    private var uiSettings = JSONObject()
    private var chromePageReady = false
    private var settingsOverlayOpen = false
    private var tabsOverlayOpen = false
    private var searchOverlayOpen = false
    private var loadingOverlayOpen = false
    private var privateBrowsingMode = false
    private var contentViewport = RectF()
    private lateinit var brandRow: LinearLayout
    private lateinit var addressRow: LinearLayout
    private lateinit var bottomBar: LinearLayout
    private lateinit var contentFrame: FrameLayout
    private lateinit var addressInput: EditText
    private lateinit var securityIndicator: TextView
    private lateinit var progressBar: ProgressBar
    private lateinit var tabCountView: TextView
    private lateinit var bookmarkButton: BrowserIconView
    private lateinit var backNavIcon: BrowserIconView
    private lateinit var forwardNavIcon: BrowserIconView
    private lateinit var homeNavIcon: BrowserIconView

    private val tabs = mutableListOf<BrowserTab>()
    private val faviconCache = LinkedHashMap<String, String>()
    private var currentTabId = -1L
    private var nextTabId = 1L
    private var isMorePageVisible = false
    private var updateBusy = false
    private var updateProgressDialog: AlertDialog? = null
    private var updateProgressBar: ProgressBar? = null
    private var updateProgressLabel: TextView? = null
    private var downloadedUpdateApk: File? = null
    private var pendingInstallAfterPermission = false
    private val updateCancellation = UpdateDownloadCancellation()
    private val ioExecutor = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())
    private val updateCheckRunnable = object : Runnable {
        override fun run() {
            maybeCheckForUpdates()
            mainHandler.postDelayed(this, UPDATE_CHECK_INTERVAL_MS)
        }
    }

    private var background = Color.rgb(8, 10, 20)
    private var panel = Color.rgb(16, 20, 39)
    private var panelRaised = Color.rgb(24, 29, 56)
    private var border = Color.rgb(48, 55, 84)
    private var accent = Color.rgb(99, 102, 241)
    private var accentBright = Color.rgb(168, 85, 247)
    private var textColor = Color.rgb(233, 236, 255)
    private var softText = Color.rgb(178, 185, 218)
    private var mutedText = Color.rgb(141, 149, 189)
    private var successGreen = Color.rgb(34, 197, 94)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        storage = BrowserStorage(this)
        restoreFaviconCache()
        sessionStore = BrowserSessionStore(this)
        uiSettingsStore = BrowserUiSettingsStore(this)
        uiSettings = JSONObject(uiSettingsStore.loadJson())
        applyBrowserUiSettings(uiSettings.toString())
        removeLegacyChatSettings()

        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        buildInterface()

        when (uiSettings.optString("startupBehavior", "home")) {
            "restore" -> if (!restoreSession()) openConfiguredHomeTab()
            "blank" -> createTab(showHome = false, initialUrl = "about:blank")
            else -> openConfiguredHomeTab()
        }

        cleanupStaleUpdateFiles()
        if (!BuildConfig.DEBUG) {
            window.decorView.post {
                maybeCheckForUpdates()
                mainHandler.postDelayed(updateCheckRunnable, UPDATE_CHECK_INTERVAL_MS)
            }
        }
    }

    private fun openConfiguredHomeTab() {
        val configured = uiSettings.optString("homePage", "arazo://home").trim()
        if (configured.isBlank() || configured.equals("arazo://home", true)) {
            createTab(showHome = true)
            return
        }
        runCatching { BrowserUrlResolver.resolve(configured, storage.searchEngine()) }
            .onSuccess { createTab(showHome = false, initialUrl = it) }
            .onFailure { createTab(showHome = true) }
    }

    private fun newTabFromSettings() {
        when (uiSettings.optString("newTabBehavior", "home")) {
            "blank" -> createTab(showHome = false, initialUrl = "about:blank")
            "custom" -> {
                val custom = uiSettings.optString("newTabCustomUrl", "").trim()
                if (custom.isBlank()) openConfiguredHomeTab()
                else runCatching { BrowserUrlResolver.resolve(custom, storage.searchEngine()) }
                    .onSuccess {
                        if (it == "arazo://home") openConfiguredHomeTab()
                        else createTab(showHome = false, initialUrl = it)
                    }
                    .onFailure { toast("نشانی تب جدید معتبر نیست.") }
            }
            else -> openConfiguredHomeTab()
        }
    }

    private fun buildInterface() {
        root = FrameLayout(this).apply {
            id = R.id.browser_content
            layoutDirection = View.LAYOUT_DIRECTION_LTR
            setBackgroundColor(this@MainActivity.background)
        }
        ViewCompat.setOnApplyWindowInsetsListener(root) { view, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            val cutout = insets.getInsets(WindowInsetsCompat.Type.displayCutout())
            view.setPadding(
                maxOf(bars.left, cutout.left),
                maxOf(bars.top, cutout.top),
                maxOf(bars.right, cutout.right),
                maxOf(bars.bottom, cutout.bottom)
            )
            view.post { updateActiveWebViewLayout() }
            insets
        }

        chromeView = BrowserChromeWebView(this).apply {
            id = R.id.browser_chrome
            setBackgroundColor(Color.TRANSPARENT)
            isVerticalScrollBarEnabled = false
            isHorizontalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
            settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = false
                databaseEnabled = false
                allowFileAccess = true
                allowContentAccess = false
                allowFileAccessFromFileURLs = false
                allowUniversalAccessFromFileURLs = false
                javaScriptCanOpenWindowsAutomatically = false
                setSupportMultipleWindows(false)
                blockNetworkLoads = true
                cacheMode = WebSettings.LOAD_NO_CACHE
                mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            }
            addJavascriptInterface(ChromeBridge(), "NativeBrowser")
            importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS
            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean = true

                @Suppress("DEPRECATION")
                override fun shouldOverrideUrlLoading(view: WebView, url: String): Boolean = true

                override fun onPageStarted(view: WebView, url: String, favicon: android.graphics.Bitmap?) {
                    Log.i("ARAZO_CHROME", "HTML chrome page started: $url")
                }

                override fun onReceivedError(
                    view: WebView,
                    request: WebResourceRequest,
                    error: WebResourceError
                ) {
                    if (request.isForMainFrame) {
                        Log.e("ARAZO_CHROME", "HTML chrome load failed: ${request.url} code=${error.errorCode} description=${error.description}")
                    }
                }

                override fun onPageFinished(view: WebView, url: String) {
                    Log.i("ARAZO_CHROME", "HTML chrome page finished: $url title=${view.title}")
                    chromePageReady = true
                    pushBrowserState()
                    notifyChromeProgress(100, "آماده")
                    view.post { updateActiveWebViewLayout() }
                }
            }
            webChromeClient = object : WebChromeClient() {
                override fun onConsoleMessage(consoleMessage: android.webkit.ConsoleMessage): Boolean {
                    val level = consoleMessage.messageLevel().name
                    val message = "${consoleMessage.message()} at ${consoleMessage.sourceId()}:${consoleMessage.lineNumber()}"
                    if (consoleMessage.messageLevel() == android.webkit.ConsoleMessage.MessageLevel.ERROR) {
                        Log.e("ARAZO_CHROME_JS", message)
                    } else {
                        Log.d("ARAZO_CHROME_JS", "$level: $message")
                    }
                    return true
                }

                override fun onJsConfirm(
                    view: WebView,
                    url: String,
                    message: String,
                    result: JsResult
                ): Boolean {
                    AlertDialog.Builder(this@MainActivity)
                        .setTitle("تأیید عملیات")
                        .setMessage(message.take(500))
                        .setPositiveButton("تأیید") { _, _ -> result.confirm() }
                        .setNegativeButton("انصراف") { _, _ -> result.cancel() }
                        .setOnCancelListener { result.cancel() }
                        .show()
                    return true
                }
            }
        }

        root.addView(
            chromeView,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        )
        setContentView(root)
        ViewCompat.requestApplyInsets(root)
        chromeView.loadUrl("file:///android_asset/arazo/index.html")
    }

    private fun updateActiveWebViewLayout() {
        if (!::root.isInitialized || !::chromeView.isInitialized) return
        val tab = currentTab() ?: return
        val webView = tab.webView
        val density = resources.displayMetrics.density
        val left = (contentViewport.left * density).toInt().coerceAtLeast(0)
        val top = (contentViewport.top * density).toInt().coerceAtLeast(0)
        val width = (contentViewport.width() * density).toInt()
        val height = (contentViewport.height() * density).toInt()
        val params = FrameLayout.LayoutParams(width.coerceAtLeast(1), height.coerceAtLeast(1)).apply {
            leftMargin = left
            topMargin = top
            gravity = Gravity.TOP or Gravity.LEFT
        }
        if (webView.parent !== root) {
            (webView.parent as? ViewGroup)?.removeView(webView)
            root.addView(webView, 0, params)
        } else {
            webView.layoutParams = params
        }
        webView.visibility = if (tab.isHome || width < 1 || height < 1) View.GONE else View.VISIBLE
        webView.setBackgroundColor(background)
    }

    private fun notifyChromeProgress(progress: Int, status: String) {
        if (!::chromeView.isInitialized || !chromePageReady) return
        val script = "window.arazoNativeProgress && window.arazoNativeProgress(" +
            progress + ", " + JSONObject.quote(status) + ");"
        chromeView.post { chromeView.evaluateJavascript(script, null) }
    }

    private fun notifyChromeToast(message: String) {
        if (!::chromeView.isInitialized || !chromePageReady) return
        val script = "window.arazoNativeToast && window.arazoNativeToast(" +
            JSONObject.quote(message) + ");"
        chromeView.post { chromeView.evaluateJavascript(script, null) }
    }

    private fun faviconHost(raw: String): String? = runCatching {
        Uri.parse(raw).host?.removePrefix("www.")?.lowercase()?.takeIf { it.isNotBlank() }
    }.getOrNull()

    private fun restoreFaviconCache() {
        val raw = getSharedPreferences(FAVICON_PREFS, MODE_PRIVATE)
            .getString(FAVICON_CACHE_KEY, null) ?: return
        runCatching {
            val stored = JSONObject(raw)
            val keys = stored.keys()
            while (keys.hasNext()) {
                val host = keys.next()
                val data = stored.optString(host)
                if (host.isNotBlank() && data.startsWith("data:image/png;base64,")) {
                    faviconCache[host] = data
                }
            }
            while (faviconCache.size > MAX_CACHED_FAVICONS) {
                faviconCache.remove(faviconCache.keys.firstOrNull() ?: break)
            }
        }
    }

    private fun persistFaviconCache() {
        val stored = JSONObject()
        faviconCache.forEach { (host, data) -> stored.put(host, data) }
        getSharedPreferences(FAVICON_PREFS, MODE_PRIVATE).edit()
            .putString(FAVICON_CACHE_KEY, stored.toString())
            .apply()
    }

    private fun encodeFavicon(bitmap: Bitmap): String? = runCatching {
        val scaled = Bitmap.createScaledBitmap(bitmap, FAVICON_SIZE_PX, FAVICON_SIZE_PX, true)
        val output = ByteArrayOutputStream()
        val compressed = scaled.compress(Bitmap.CompressFormat.PNG, 100, output)
        val bytes = output.toByteArray()
        output.close()
        if (!compressed || bytes.isEmpty() || bytes.size > MAX_FAVICON_BYTES) null
        else "data:image/png;base64," + Base64.encodeToString(bytes, Base64.NO_WRAP)
    }.getOrNull()

    private fun rememberFavicon(tab: BrowserTab, bitmap: Bitmap) {
        val dataUrl = encodeFavicon(bitmap) ?: return
        tab.faviconDataUrl = dataUrl
        if (!tab.isPrivate) {
            faviconHost(tab.url)?.let { host ->
                faviconCache[host] = dataUrl
                while (faviconCache.size > MAX_CACHED_FAVICONS) {
                    faviconCache.remove(faviconCache.keys.firstOrNull() ?: break)
                }
                persistFaviconCache()
            }
        }
        if (currentTabId == tab.id) pushBrowserState()
    }

    private fun pushBrowserState() {
        if (!::chromeView.isInitialized || !chromePageReady) return
        val array = JSONArray()
        tabs.forEach { tab ->
            val url = tab.url
            val favicon = when {
                tab.isHome -> "A"
                url.isBlank() || url == "about:blank" -> "∅"
                else -> runCatching {
                    Uri.parse(url).host.orEmpty().removePrefix("www.").firstOrNull()?.uppercase() ?: "W"
                }.getOrDefault("W")
            }
            val item = JSONObject()
                .put("id", tab.id)
                .put("title", tab.title.ifBlank { "برگهٔ جدید" })
                .put("url", url)
                .put("isHome", tab.isHome)
                .put("favicon", favicon)
            val iconData = tab.faviconDataUrl
                ?: if (!tab.isPrivate) faviconHost(url)?.let { faviconCache[it] } else null
            if (!iconData.isNullOrBlank()) item.put("faviconDataUrl", iconData)
            array.put(item)
        }
        val active = currentTab()
        val homeShortcuts = JSONArray().apply {
            storage.homeShortcuts().forEach { entry ->
                val item = JSONObject().put("title", entry.title).put("url", entry.url)
                faviconHost(entry.url)?.let { host ->
                    faviconCache[host]?.let { item.put("faviconDataUrl", it) }
                }
                put(item)
            }
        }
        val desktop = active?.let {
            it.webView.settings.userAgentString.contains("X11; Linux x86_64")
        } ?: false
        val payload = JSONObject()
            .put("tabs", array)
            .put("activeId", currentTabId)
            .put("canGoBack", active?.let { !it.isHome && it.webView.canGoBack() } ?: false)
            .put("canGoForward", active?.let { !it.isHome && it.webView.canGoForward() } ?: false)
            .put("isBookmarked", active?.let { !it.isHome && storage.isBookmarked(it.url) } ?: false)
            .put("homeShortcuts", homeShortcuts)
            .put("privateMode", privateBrowsingMode)
            .put("isDesktopMode", desktop)
        val script = "window.arazoNativeState && window.arazoNativeState(" +
            JSONObject.quote(payload.toString()) + ");"
        chromeView.post { chromeView.evaluateJavascript(script, null) }
    }

    private fun applyBrowserUiSettings(raw: String) {
        val safe = if (::uiSettingsStore.isInitialized) uiSettingsStore.saveJson(raw) else raw
        uiSettings = runCatching { JSONObject(safe) }.getOrDefault(JSONObject())
        val light = uiSettings.optString("theme", "dark") == "light"
        background = Color.parseColor(if (light) "#f2f4fb" else "#000000")
        panel = Color.parseColor(if (light) "#ffffff" else "#101427")
        panelRaised = Color.parseColor(if (light) "#eef1f9" else "#181d38")
        border = Color.parseColor(if (light) "#dce1ef" else "#333a5a")
        textColor = Color.parseColor(if (light) "#12172b" else "#e9ecff")
        softText = Color.parseColor(if (light) "#3f4968" else "#b8c0e0")
        mutedText = Color.parseColor(if (light) "#5d6788" else "#8d95bd")
        val accentPair = when (uiSettings.optString("accent", "indigo")) {
            "blue" -> "#3b82f6" to "#06b6d4"
            "green" -> "#10b981" to "#22c55e"
            "orange" -> "#f97316" to "#f59e0b"
            "pink" -> "#ec4899" to "#f43f5e"
            "purple" -> "#a855f7" to "#8b5cf6"
            else -> "#6366f1" to "#a855f7"
        }
        accent = Color.parseColor(accentPair.first)
        accentBright = Color.parseColor(accentPair.second)
        successGreen = Color.parseColor("#22c55e")
        if (::root.isInitialized) root.setBackgroundColor(background)
        window.statusBarColor = background
        window.navigationBarColor = background
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = light
            isAppearanceLightNavigationBars = light
        }
        val zoom = uiSettings.optInt("pageZoom", 100).coerceIn(80, 150)
        tabs.forEach { tab ->
            tab.webView.settings.textZoom = zoom
            tab.webView.setBackgroundColor(background)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                tab.webView.settings.forceDark = if (light) {
                    WebSettings.FORCE_DARK_OFF
                } else {
                    WebSettings.FORCE_DARK_ON
                }
            }
        }
        val engine = runCatching {
            BrowserSearchEngine.valueOf(uiSettings.optString("searchEngine", "google").uppercase())
        }.getOrDefault(BrowserSearchEngine.GOOGLE)
        if (::storage.isInitialized) storage.setSearchEngine(engine)
        if (::chromeView.isInitialized) chromeView.post { updateActiveWebViewLayout() }
        pushBrowserState()
    }

    private inner class ChromeBridge {
        @android.webkit.JavascriptInterface
        fun loadSettings(): String = uiSettingsStore.loadJson()

        @android.webkit.JavascriptInterface
        fun versionName(): String = BuildConfig.VERSION_NAME

        @android.webkit.JavascriptInterface
        fun saveSettings(raw: String) {
            val safe = uiSettingsStore.saveJson(raw)
            mainHandler.post { applyBrowserUiSettings(safe) }
        }

        @android.webkit.JavascriptInterface
        fun applySettings(raw: String) {
            val safe = uiSettingsStore.saveJson(raw)
            mainHandler.post { applyBrowserUiSettings(safe) }
        }

        @android.webkit.JavascriptInterface
        fun onUiReady() {
            mainHandler.post {
                chromePageReady = true
                applyBrowserUiSettings(uiSettingsStore.loadJson())
                pushBrowserState()
                notifyChromeProgress(100, "آماده")
            }
        }

        @android.webkit.JavascriptInterface
        fun setViewportBounds(left: Float, top: Float, width: Float, height: Float) {
            mainHandler.post {
                if (!::chromeView.isInitialized) return@post
                contentViewport.set(left, top, left + width, top + height)
                val density = resources.displayMetrics.density
                chromeView.updateViewport(left * density, top * density, width * density, height * density)
                updateActiveWebViewLayout()
            }
        }

        @android.webkit.JavascriptInterface
        fun setOverlayState(
            settingsVisible: Boolean,
            tabsVisible: Boolean,
            homeVisible: Boolean,
            searchVisible: Boolean,
            loadingVisible: Boolean
        ) {
            mainHandler.post {
                settingsOverlayOpen = settingsVisible
                tabsOverlayOpen = tabsVisible
                searchOverlayOpen = searchVisible
                loadingOverlayOpen = loadingVisible
                if (::chromeView.isInitialized) {
                    chromeView.overlayVisible =
                        settingsVisible || tabsVisible || homeVisible || searchVisible || loadingVisible
                }
            }
        }

        @android.webkit.JavascriptInterface
        fun navigate(raw: String) {
            mainHandler.post {
                runCatching { BrowserUrlResolver.resolve(raw, storage.searchEngine()) }
                    .onSuccess { if (it == "arazo://home") showHome() else loadUrl(it) }
                    .onFailure { toast(it.localizedMessage ?: "نشانی معتبر نیست.") }
            }
        }

        @android.webkit.JavascriptInterface
        fun newTab(raw: String) {
            mainHandler.post {
                if (raw.isBlank()) newTabFromSettings()
                else runCatching { BrowserUrlResolver.resolve(raw, storage.searchEngine()) }
                    .onSuccess { if (it == "arazo://home") createTab(true) else createTab(false, it) }
                    .onFailure { toast(it.localizedMessage ?: "نشانی تب جدید معتبر نیست.") }
            }
        }

        @android.webkit.JavascriptInterface
        fun switchTab(id: Long) { mainHandler.post { switchToTab(id) } }

        @android.webkit.JavascriptInterface
        fun closeTab(id: Long) { mainHandler.post { this@MainActivity.closeTab(id) } }

        @android.webkit.JavascriptInterface
        fun goBack() { mainHandler.post { this@MainActivity.goBack() } }

        @android.webkit.JavascriptInterface
        fun goForward() { mainHandler.post { this@MainActivity.goForward() } }

        @android.webkit.JavascriptInterface
        fun reload() { mainHandler.post { currentTab()?.let { if (!it.isHome) it.webView.reload() } } }

        @android.webkit.JavascriptInterface
        fun goHome() { mainHandler.post { showHome() } }

        @android.webkit.JavascriptInterface
        fun toggleBookmark() { mainHandler.post { this@MainActivity.toggleBookmark() } }

        @android.webkit.JavascriptInterface
        fun clearBrowsingData() { mainHandler.post { confirmClearBrowsingData() } }

        @android.webkit.JavascriptInterface
        fun showBookmarks() {
            mainHandler.post { showEntries(storage.bookmarks(), "نشانک‌ها", true) }
        }

        @android.webkit.JavascriptInterface
        fun showHistory() {
            mainHandler.post { showEntries(storage.history(), "تاریخچه", false) }
        }

        @android.webkit.JavascriptInterface
        fun showBookmarksAndHistory() {
            mainHandler.post { showBookmarksAndHistoryDialog() }
        }

        @android.webkit.JavascriptInterface
        fun addToHomePage() {
            mainHandler.post { addCurrentPageToHomePage() }
        }

        @android.webkit.JavascriptInterface
        fun findInPage() {
            mainHandler.post { promptFindInPage() }
        }

        @android.webkit.JavascriptInterface
        fun translateCurrentPage() {
            mainHandler.post { translateCurrentPageInNewTab() }
        }

        @android.webkit.JavascriptInterface
        fun shareCurrentPage() {
            mainHandler.post { shareCurrentPageExternally() }
        }

        @android.webkit.JavascriptInterface
        fun showDownloads() {
            mainHandler.post { showDownloadsDialog() }
        }

        @android.webkit.JavascriptInterface
        fun setPrivateMode(enabled: Boolean) {
            mainHandler.post { setPrivateBrowsing(enabled) }
        }

        @android.webkit.JavascriptInterface
        fun exitBrowser() {
            mainHandler.post { finish() }
        }

        @android.webkit.JavascriptInterface
        fun toggleDesktopMode() {
            mainHandler.post { this@MainActivity.toggleDesktopMode() }
        }

        @android.webkit.JavascriptInterface
        fun checkForUpdates() {
            mainHandler.post { this@MainActivity.checkForUpdates(showFeedback = true, force = true) }
        }

        @android.webkit.JavascriptInterface
        fun showAbout() {
            mainHandler.post { showAboutDialog() }
        }
    }

    private fun equalBottomLayout(): LinearLayout.LayoutParams =
        LinearLayout.LayoutParams(0, dp(56), 1f)

    private fun navigationItem(icon: View, caption: String, action: () -> Unit): View {
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            layoutDirection = View.LAYOUT_DIRECTION_LTR
            contentDescription = caption
            isClickable = true
            isFocusable = true
            background = rippleBackground(rounded(Color.TRANSPARENT, 15))
            setOnClickListener { action() }
            addView(icon, LinearLayout.LayoutParams(dp(30), dp(29)))
            addView(TextView(this@MainActivity).apply {
                text = caption
                textSize = 10f
                gravity = Gravity.CENTER
                setTextColor(mutedText)
                maxLines = 1
                includeFontPadding = false
            }, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(17)
            ).apply { topMargin = dp(2) })
        }
    }

    private fun iconButton(icon: String, description: String, action: () -> Unit): View {
        return FrameLayout(this).apply {
            contentDescription = description
            isClickable = true
            isFocusable = true
            background = rippleBackground(rounded(panelRaised, 15, border))
            addView(BrowserIconView(this@MainActivity, icon, accentBright, 21f), FrameLayout.LayoutParams(
                dp(25), dp(25), Gravity.CENTER
            ))
            setOnClickListener { action() }
        }
    }

    private fun rippleBackground(content: GradientDrawable): RippleDrawable =
        RippleDrawable(
            ColorStateList.valueOf(Color.argb(42, 177, 165, 255)),
            content,
            null
        )

    private fun createTab(showHome: Boolean, initialUrl: String? = null) {
        if (tabs.size >= MAX_TABS) {
            toast("حداکثر $MAX_TABS برگه می‌توانی هم‌زمان باز داشته باشی.")
            return
        }
        val tab = BrowserTab(
            id = nextTabId++,
            webView = WebView(this),
            isLoaded = !showHome && !initialUrl.isNullOrBlank(),
            isPrivate = privateBrowsingMode
        )
        configureWebView(tab)
        tabs.add(tab)
        currentTabId = tab.id
        if (!showHome && !initialUrl.isNullOrBlank()) {
            tab.isHome = false
            tab.url = initialUrl
            tab.webView.loadUrl(initialUrl)
        }
        renderCurrentTab()
        loadTabIfNeeded(tab)
        persistSession()
    }

    private fun restoreSession(): Boolean {
        val snapshot = sessionStore.load()
        if (snapshot.tabs.isEmpty()) return false
        snapshot.tabs.take(MAX_TABS).forEach { saved ->
            val tab = BrowserTab(
                id = nextTabId++,
                webView = WebView(this),
                title = saved.title,
                url = saved.url,
                isHome = saved.url.isBlank(),
                isLoaded = false
            )
            configureWebView(tab)
            tabs.add(tab)
        }
        currentTabId = tabs[snapshot.currentIndex.coerceIn(0, tabs.lastIndex)].id
        renderCurrentTab()
        currentTab()?.let { loadTabIfNeeded(it) }
        return true
    }

    private fun loadTabIfNeeded(tab: BrowserTab) {
        if (!tab.isHome && !tab.isLoaded && tab.url.isNotBlank()) {
            tab.isLoaded = true
            tab.webView.loadUrl(tab.url)
        }
    }

    private fun persistSession() {
        if (!::sessionStore.isInitialized) return
        val restorableTabs = tabs.filterNot { it.isPrivate }
        if (restorableTabs.isEmpty()) {
            sessionStore.clear()
            return
        }
        val currentIndex = restorableTabs.indexOfFirst { it.id == currentTabId }
            .takeIf { it >= 0 } ?: 0
        sessionStore.save(
            restorableTabs.map { BrowserSessionTab(url = if (it.isHome) "" else it.url, title = it.title) },
            currentIndex
        )
    }

    private fun configureWebView(tab: BrowserTab) {
        val webView = tab.webView
        webView.setBackgroundColor(this@MainActivity.background)
        webView.overScrollMode = View.OVER_SCROLL_NEVER
        webView.isSaveEnabled = true
        webView.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = !tab.isPrivate
            databaseEnabled = !tab.isPrivate
            loadsImagesAutomatically = true
            loadWithOverviewMode = true
            useWideViewPort = true
            builtInZoomControls = true
            displayZoomControls = false
            setSupportZoom(true)
            setSupportMultipleWindows(false)
            javaScriptCanOpenWindowsAutomatically = false
            allowFileAccess = false
            allowContentAccess = false
            cacheMode = if (tab.isPrivate) WebSettings.LOAD_NO_CACHE else WebSettings.LOAD_DEFAULT
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) safeBrowsingEnabled = true
            textZoom = uiSettings.optInt("pageZoom", 100).coerceIn(80, 150)
        }
        CookieManager.getInstance().setAcceptCookie(!tab.isPrivate)
        CookieManager.getInstance().setAcceptThirdPartyCookies(webView, false)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            webView.settings.forceDark = if (
                uiSettings.optString("theme", "dark") == "dark"
            ) WebSettings.FORCE_DARK_ON else WebSettings.FORCE_DARK_OFF
        }

        webView.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean =
                handleNavigation(request.url)

            @Suppress("DEPRECATION")
            override fun shouldOverrideUrlLoading(view: WebView, url: String): Boolean =
                handleNavigation(Uri.parse(url))

            override fun onPageStarted(view: WebView, url: String, favicon: android.graphics.Bitmap?) {
                tab.isHome = false
                tab.isLoaded = true
                tab.url = url
                tab.faviconDataUrl = if (tab.isPrivate) null else faviconHost(url)?.let { faviconCache[it] }
                if (currentTabId == tab.id) {
                    notifyChromeProgress(8, "در حال بارگذاری…")
                    pushBrowserState()
                }
            }

            override fun onPageFinished(view: WebView, url: String) {
                tab.url = url
                tab.title = view.title?.takeIf { it.isNotBlank() } ?: url
                if (!tab.isPrivate) storage.addHistory(tab.title, url)
                persistSession()
                if (currentTabId == tab.id) {
                    notifyChromeProgress(100, "بارگذاری شد")
                    pushBrowserState()
                }
            }

            override fun onReceivedSslError(view: WebView, handler: SslErrorHandler, error: SslError) {
                handler.cancel()
                if (currentTabId == tab.id) {
                    toast("گواهی اتصال امن تأیید نشد؛ صفحه مسدود شد.")
                }
            }

            override fun onReceivedError(
                view: WebView,
                request: WebResourceRequest,
                error: WebResourceError
            ) {
                if (request.isForMainFrame && currentTabId == tab.id) {
                    notifyChromeProgress(100, "بارگذاری ناموفق")
                    toast("بارگذاری صفحه ناموفق بود. اینترنت را بررسی کن.")
                }
            }

            override fun onSafeBrowsingHit(
                view: WebView,
                request: WebResourceRequest,
                threatType: Int,
                callback: android.webkit.SafeBrowsingResponse
            ) {
                callback.backToSafety(true)
                if (currentTabId == tab.id) toast("این صفحه ممکن است ناامن باشد و مسدود شد.")
            }

            override fun onRenderProcessGone(
                view: WebView,
                detail: RenderProcessGoneDetail
            ): Boolean {
                if (view !== tab.webView) return true
                (view.parent as? ViewGroup)?.removeView(view)
                runCatching { view.stopLoading() }
                runCatching { view.destroy() }
                tab.webView = WebView(this@MainActivity)
                tab.isLoaded = false
                configureWebView(tab)
                if (currentTabId == tab.id) {
                    renderCurrentTab()
                    loadTabIfNeeded(tab)
                    toast("موتور نمایش صفحه متوقف شد؛ صفحه دوباره بارگذاری شد.")
                }
                persistSession()
                return true
            }
        }

        webView.webChromeClient = object : WebChromeClient() {
            override fun onReceivedIcon(view: WebView, icon: Bitmap?) {
                if (icon != null) rememberFavicon(tab, icon)
            }

            override fun onProgressChanged(view: WebView, newProgress: Int) {
                if (currentTabId == tab.id) {
                    val status = if (newProgress >= 100) "بارگذاری شد" else "در حال بارگذاری…"
                    notifyChromeProgress(newProgress, status)
                }
            }

            override fun onReceivedTitle(view: WebView, title: String?) {
                if (!title.isNullOrBlank()) {
                    tab.title = title.take(120)
                    if (currentTabId == tab.id) updateNavigationControls()
                }
            }

            override fun onPermissionRequest(request: android.webkit.PermissionRequest) {
                request.deny()
                if (currentTabId == tab.id) toast("مجوزهای وب در این نسخه به‌صورت پیش‌فرض مسدود هستند.")
            }

            override fun onShowFileChooser(
                webView: WebView,
                callback: ValueCallback<Array<Uri>>,
                params: FileChooserParams
            ): Boolean {
                callback.onReceiveValue(null)
                if (currentTabId == tab.id) toast("انتخاب فایل از داخل صفحات وب هنوز فعال نیست.")
                return true
            }
        }

        webView.setDownloadListener(DownloadListener { url, userAgent, disposition, mimeType, _ ->
            confirmDownload(url, userAgent, disposition, mimeType)
        })
    }

    private fun handleNavigation(uri: Uri): Boolean {
        val scheme = uri.scheme?.lowercase() ?: return true
        if (scheme == "http" || scheme == "https") return false
        if (scheme == "about" && uri.toString().equals("about:blank", true)) return false
        if (scheme == "mailto" || scheme == "tel") {
            val dialog = AlertDialog.Builder(this)
                .setTitle("بازکردن برنامهٔ دیگر")
                .setMessage("این پیوند می‌خواهد برنامهٔ دیگری را باز کند. ادامه می‌دهی؟")
                .setPositiveButton("ادامه") { _, _ ->
                    runCatching { startActivity(Intent(Intent.ACTION_VIEW, uri)) }
                        .onFailure { toast("برنامه‌ای برای بازکردن این پیوند پیدا نشد.") }
                }
                .setNegativeButton("لغو", null)
                .create()
            showPolishedDialog(dialog)
        }
        return true
    }

    private fun renderCurrentTab() {
        val tab = currentTab() ?: return
        tabs.forEach { candidate ->
            if (candidate.webView.parent === root) root.removeView(candidate.webView)
        }
        updateActiveWebViewLayout()
        persistSession()
        pushBrowserState()
    }

    private fun updateSecurityIndicator(url: String) {
        pushBrowserState()
    }

    private fun buildHomeView(): View {
        // The home canvas is intentionally empty; address/search and bottom navigation remain available.
        return View(this)
    }

    private fun loadUrl(url: String) {
        val tab = currentTab()
        if (tab == null) {
            createTab(showHome = false, initialUrl = url)
            return
        }
        tab.isHome = false
        tab.url = url
        tab.title = url
        tab.isLoaded = true
        tab.webView.loadUrl(url)
        renderCurrentTab()
        persistSession()
        notifyChromeProgress(5, "در حال بارگذاری…")
    }

    private fun showHome() {
        val configured = uiSettings.optString("homePage", "arazo://home").trim()
        if (configured.isNotBlank() && !configured.equals("arazo://home", true)) {
            runCatching { BrowserUrlResolver.resolve(configured, storage.searchEngine()) }
                .onSuccess { loadUrl(it) }
                .onFailure { toast("نشانی صفحهٔ خانه معتبر نیست.") }
            return
        }
        val tab = currentTab() ?: return
        tab.webView.stopLoading()
        tab.isHome = true
        tab.url = ""
        tab.title = "صفحهٔ اصلی ARAZO"
        tab.isLoaded = false
        notifyChromeProgress(100, "آماده")
        renderCurrentTab()
    }

    private fun goBack() {
        val tab = currentTab() ?: return
        if (!tab.isHome && tab.webView.canGoBack()) tab.webView.goBack()
        else if (!tab.isHome) showHome()
    }

    private fun goForward() {
        currentTab()?.webView?.let { if (it.canGoForward()) it.goForward() }
    }

    private fun updateNavigationControls() {
        pushBrowserState()
    }

    private fun updateBookmarkState() {
        pushBrowserState()
    }

    private fun toggleBookmark() {
        val tab = currentTab() ?: return
        if (tab.isHome || tab.url.isBlank()) {
            toast("ابتدا یک صفحهٔ وب را باز کن.")
            return
        }
        if (storage.isBookmarked(tab.url)) {
            storage.removeBookmark(tab.url)
            toast("نشانک حذف شد.")
        } else {
            storage.addBookmark(tab.title, tab.url)
            toast("به نشانک‌ها اضافه شد.")
        }
        updateBookmarkState()
    }

    private fun showTabsDialog() {
        val content = dialogContent(
            "برگه‌های باز",
            "${tabs.size} برگه در این نشست مرورگر فعال است. برای بستن هر برگه، ردیف آن را لمس طولانی کن."
        )
        val list = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
        }
        tabs.forEachIndexed { index, tab ->
            list.addView(browserListRow(
                title = tab.title.ifBlank { "برگهٔ ${index + 1}" },
                subtitle = if (tab.isHome) "صفحهٔ خانه" else tab.url,
                icon = "tabs",
                onClick = {
                    switchToTab(tab.id)
                    tabDialog?.dismiss()
                },
                onLongClick = {
                    closeTab(tab.id)
                    tabDialog?.dismiss()
                    showTabsDialog()
                }
            ))
        }
        val scroll = ScrollView(this).apply {
            isFillViewport = false
            overScrollMode = View.OVER_SCROLL_NEVER
            addView(list)
        }
        content.addView(scroll, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            dp((tabs.size * 76).coerceIn(76, 300))
        ))
        val dialog = AlertDialog.Builder(this)
            .setView(content)
            .setPositiveButton("تب جدید") { _, _ -> createTab(showHome = true) }
            .setNegativeButton("بستن", null)
            .create()
        tabDialog = dialog
        showPolishedDialog(dialog)
    }

    private var tabDialog: AlertDialog? = null

    private fun switchToTab(id: Long) {
        val selected = tabs.firstOrNull { it.id == id } ?: return
        if (privateBrowsingMode) selected.isPrivate = true
        currentTabId = id
        CookieManager.getInstance().setAcceptCookie(!selected.isPrivate)
        CookieManager.getInstance().flush()
        renderCurrentTab()
        currentTab()?.let { loadTabIfNeeded(it) }
        persistSession()
        pushBrowserState()
    }

    private fun closeTab(id: Long) {
        val index = tabs.indexOfFirst { it.id == id }
        if (index < 0) return
        if (uiSettings.optBoolean("tabCloseWarning", false) && tabs.size > 1) {
            AlertDialog.Builder(this)
                .setTitle("بستن برگه")
                .setMessage("این برگه بسته شود؟")
                .setPositiveButton("بستن") { _, _ -> closeTabImmediately(id) }
                .setNegativeButton("انصراف", null)
                .show()
            return
        }
        closeTabImmediately(id)
    }

    private fun closeTabImmediately(id: Long) {
        val index = tabs.indexOfFirst { it.id == id }
        if (index < 0) return
        val removed = tabs.removeAt(index)
        (removed.webView.parent as? ViewGroup)?.removeView(removed.webView)
        removed.webView.stopLoading()
        removed.webView.destroy()
        if (tabs.isEmpty()) {
            createTab(showHome = true)
            return
        }
        if (currentTabId == id) currentTabId = tabs[minOf(index, tabs.lastIndex)].id
        renderCurrentTab()
        currentTab()?.let { loadTabIfNeeded(it) }
        persistSession()
        pushBrowserState()
    }

    private fun currentTab(): BrowserTab? = tabs.firstOrNull { it.id == currentTabId }

    private fun addCurrentPageToHomePage() {
        val tab = currentTab()
        if (tab == null || tab.isHome || tab.url.isBlank()) {
            toast("ابتدا یک صفحهٔ وب را باز کن.")
            return
        }
        storage.addHomeShortcut(tab.title, tab.url)
        pushBrowserState()
        toast("صفحه به میانبرهای صفحهٔ اصلی افزوده شد.")
    }

    private fun showBookmarksAndHistoryDialog() {
        val bookmarks = storage.bookmarks()
        val history = storage.history()
        val choices = arrayOf(
            "نشانک‌ها (" + bookmarks.size + ")",
            "تاریخچه (" + history.size + ")"
        )
        val dialog = AlertDialog.Builder(this)
            .setTitle("نشانک‌ها و تاریخچه")
            .setItems(choices) { _, selected ->
                if (selected == 0) showEntries(bookmarks, "نشانک‌ها", true)
                else showEntries(history, "تاریخچه", false)
            }
            .setNegativeButton("بستن", null)
            .create()
        showPolishedDialog(dialog)
    }

    private fun promptFindInPage() {
        val tab = currentTab()
        if (tab == null || tab.isHome) {
            toast("ابتدا یک صفحهٔ وب را باز کن.")
            return
        }
        val input = EditText(this).apply {
            hint = "عبارت موردنظر"
            inputType = InputType.TYPE_CLASS_TEXT
            setSingleLine(true)
            layoutDirection = View.LAYOUT_DIRECTION_RTL
        }
        val dialog = AlertDialog.Builder(this)
            .setTitle("پیدا کردن در صفحه")
            .setView(input)
            .setPositiveButton("پیدا کن") { _, _ ->
                val query = input.text?.toString()?.trim().orEmpty()
                if (query.isNotBlank()) tab.webView.findAllAsync(query)
            }
            .setNegativeButton("انصراف") { _, _ -> tab.webView.clearMatches() }
            .create()
        showPolishedDialog(dialog)
        input.requestFocus()
    }

    private fun translateCurrentPageInNewTab() {
        val tab = currentTab()
        if (tab == null || tab.isHome || tab.url.isBlank()) {
            toast("ابتدا یک صفحهٔ وب را باز کن.")
            return
        }
        val translatedUrl = "https://translate.google.com/translate?sl=auto&tl=fa&u=" + Uri.encode(tab.url)
        createTab(showHome = false, initialUrl = translatedUrl)
    }

    private fun shareCurrentPageExternally() {
        val tab = currentTab()
        if (tab == null || tab.isHome || tab.url.isBlank()) {
            toast("ابتدا یک صفحهٔ وب را باز کن.")
            return
        }
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, tab.title + "\n" + tab.url)
        }
        runCatching { startActivity(Intent.createChooser(shareIntent, "اشتراک‌گذاری صفحه")) }
            .onFailure { toast("اشتراک‌گذاری در دسترس نیست.") }
    }

    private fun showDownloadsDialog() {
        val manager = getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        val rows = mutableListOf<Pair<Long, String>>()
        runCatching {
            manager.query(DownloadManager.Query()).use { cursor ->
                val idColumn = cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_ID)
                val titleColumn = cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_TITLE)
                val statusColumn = cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS)
                while (cursor.moveToNext()) {
                    val status = cursor.getInt(statusColumn)
                    val statusText = when (status) {
                        DownloadManager.STATUS_SUCCESSFUL -> "دریافت‌شده"
                        DownloadManager.STATUS_FAILED -> "ناموفق"
                        DownloadManager.STATUS_PAUSED -> "متوقف‌شده"
                        DownloadManager.STATUS_RUNNING -> "در حال دریافت"
                        else -> "در صف دریافت"
                    }
                    rows += cursor.getLong(idColumn) to (cursor.getString(titleColumn) + " · " + statusText)
                }
            }
        }.onFailure { toast("فهرست دانلودها در دسترس نیست."); return }
        if (rows.isEmpty()) {
            toast("هنوز فایلی دانلود نشده است.")
            return
        }
        val dialog = AlertDialog.Builder(this)
            .setTitle("دانلودها")
            .setItems(rows.map { it.second }.toTypedArray()) { _, index ->
                val uri = manager.getUriForDownloadedFile(rows[index].first)
                if (uri == null) {
                    toast("این فایل هنوز آمادهٔ بازشدن نیست.")
                } else {
                    val intent = Intent(Intent.ACTION_VIEW).apply {
                        setDataAndType(uri, "*/*")
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    runCatching { startActivity(intent) }
                        .onFailure { toast("برنامه‌ای برای بازکردن این فایل پیدا نشد.") }
                }
            }
            .setNegativeButton("بستن", null)
            .create()
        showPolishedDialog(dialog)
    }

    private fun setPrivateBrowsing(enabled: Boolean) {
        if (privateBrowsingMode == enabled) return
        privateBrowsingMode = enabled
        if (enabled) {
            currentTab()?.let { tab ->
                tab.isPrivate = true
                tab.webView.clearHistory()
                tab.webView.settings.domStorageEnabled = false
                tab.webView.settings.databaseEnabled = false
                tab.webView.settings.cacheMode = WebSettings.LOAD_NO_CACHE
            }
            CookieManager.getInstance().setAcceptCookie(false)
            CookieManager.getInstance().flush()
            persistSession()
            toast("حالت خصوصی روشن شد؛ تاریخچه و تب خصوصی ذخیره نمی‌شوند. کوکی‌های قبلی پاک نمی‌شوند و این حالت پروفایل کوکی کاملاً جداگانه‌ای نیست.")
        } else {
            tabs.forEach { tab ->
                if (tab.isPrivate) {
                    tab.isPrivate = false
                    tab.webView.clearHistory()
                    tab.webView.settings.domStorageEnabled = true
                    tab.webView.settings.databaseEnabled = true
                    tab.webView.settings.cacheMode = WebSettings.LOAD_DEFAULT
                }
            }
            CookieManager.getInstance().setAcceptCookie(true)
            CookieManager.getInstance().flush()
            persistSession()
            toast("حالت خصوصی خاموش شد.")
        }
        pushBrowserState()
    }

    private fun showEntries(entries: List<BrowserEntry>, title: String, isBookmark: Boolean) {
        if (entries.isEmpty()) {
            toast(if (isBookmark) "هنوز نشانکی ذخیره نشده است." else "تاریخچه خالی است.")
            return
        }
        val content = dialogContent(
            title,
            if (isBookmark) "صفحه‌های ذخیره‌شدهٔ تو" else "صفحه‌هایی که اخیراً باز کرده‌ای"
        )
        val list = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
        }
        entries.forEach { entry ->
            list.addView(browserListRow(
                title = entry.title,
                subtitle = entry.url,
                icon = if (isBookmark) "bookmark" else "history",
                onClick = {
                    loadUrl(entry.url)
                    entryDialog?.dismiss()
                },
                onLongClick = {
                    if (isBookmark) storage.removeBookmark(entry.url)
                    entryDialog?.dismiss()
                    showEntries(
                        if (isBookmark) storage.bookmarks() else storage.history(),
                        title,
                        isBookmark
                    )
                }
            ))
        }
        val scroll = ScrollView(this).apply {
            isFillViewport = false
            overScrollMode = View.OVER_SCROLL_NEVER
            addView(list)
        }
        content.addView(scroll, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            dp((entries.size * 76).coerceIn(76, 330))
        ))
        val builder = AlertDialog.Builder(this).setView(content)
            .setNegativeButton("بستن", null)
        if (!isBookmark) builder.setNeutralButton("پاک‌کردن تاریخچه") { _, _ ->
            storage.clearHistory()
            toast("تاریخچه پاک شد.")
        }
        entryDialog = builder.create()
        showPolishedDialog(entryDialog!!)
    }

    private fun dialogContent(title: String, subtitle: String): LinearLayout =
        LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            setPadding(dp(18), dp(18), dp(18), dp(14))
            addView(TextView(this@MainActivity).apply {
                text = title
                textSize = 19f
                typeface = Typeface.create("sans-serif", Typeface.BOLD)
                setTextColor(textColor)
            })
            addView(TextView(this@MainActivity).apply {
                text = subtitle
                textSize = 11f
                setTextColor(mutedText)
                setLineSpacing(dp(2).toFloat(), 1f)
                setPadding(0, dp(5), 0, dp(14))
            })
        }

    private fun browserListRow(
        title: String,
        subtitle: String,
        icon: String,
        onClick: () -> Unit,
        onLongClick: () -> Unit
    ): View = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        layoutDirection = View.LAYOUT_DIRECTION_RTL
        setPadding(dp(11), dp(9), dp(11), dp(9))
        background = rippleBackground(rounded(panel, 15, border))
        isClickable = true
        isFocusable = true
        setOnClickListener { onClick() }
        setOnLongClickListener {
            onLongClick()
            true
        }
        addView(BrowserIconView(this@MainActivity, icon, accentBright, 19f), LinearLayout.LayoutParams(
            dp(42), dp(43)
        ).apply { leftMargin = dp(10) })
        val copy = LinearLayout(this@MainActivity).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
        }
        copy.addView(TextView(this@MainActivity).apply {
            text = title
            textSize = 12.5f
            typeface = Typeface.create("sans-serif", Typeface.BOLD)
            setTextColor(textColor)
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
        })
        copy.addView(TextView(this@MainActivity).apply {
            text = subtitle
            textSize = 9.5f
            setTextColor(mutedText)
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.MIDDLE
            setPadding(0, dp(4), 0, 0)
            layoutDirection = View.LAYOUT_DIRECTION_LTR
            textDirection = View.TEXT_DIRECTION_FIRST_STRONG_LTR
        })
        addView(copy, LinearLayout.LayoutParams(0, dp(43), 1f))
        addView(BrowserIconView(this@MainActivity, "chevron", mutedText, 16f), LinearLayout.LayoutParams(
            dp(20), dp(30)
        ))
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = dp(7) }
    }

    private fun showPolishedDialog(dialog: AlertDialog) {
        dialog.show()
        polishDialogWindow(dialog)
    }

    private fun polishDialogWindow(dialog: AlertDialog) {
        dialog.window?.apply {
            setBackgroundDrawable(rounded(panelRaised, 24, border))
            setLayout(
                (resources.displayMetrics.widthPixels - dp(34)).coerceAtLeast(dp(280)),
                WindowManager.LayoutParams.WRAP_CONTENT
            )
            addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            setDimAmount(0.62f)
        }
        dialog.getButton(AlertDialog.BUTTON_POSITIVE)?.apply {
            setTextColor(Color.WHITE)
            backgroundTintList = ColorStateList.valueOf(accent)
        }
        dialog.getButton(AlertDialog.BUTTON_NEGATIVE)?.apply {
            setTextColor(softText)
            backgroundTintList = ColorStateList.valueOf(panel)
        }
        dialog.getButton(AlertDialog.BUTTON_NEUTRAL)?.apply {
            setTextColor(accentBright)
            backgroundTintList = ColorStateList.valueOf(panel)
        }
    }

    private var entryDialog: AlertDialog? = null

    private fun fourDotButton(): View =
        iconButton("more", "بیشتر") { showMorePage() }

    private fun showMorePage() {
        isMorePageVisible = true
        brandRow.visibility = View.GONE
        addressRow.visibility = View.GONE
        bottomBar.visibility = View.GONE
        contentFrame.removeAllViews()

        val scroll = ScrollView(this).apply {
            isFillViewport = true
            clipToPadding = false
            overScrollMode = View.OVER_SCROLL_NEVER
            setBackgroundColor(this@MainActivity.background)
        }
        val page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            setPadding(dp(18), dp(15), dp(18), dp(28))
        }

        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
        }
        topBar.addView(iconButton("back", "بازگشت به مرورگر") {
            closeMorePage()
        }, LinearLayout.LayoutParams(dp(46), dp(46)))
        val heading = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            setPadding(dp(13), 0, 0, 0)
        }
        heading.addView(TextView(this).apply {
            text = "بیشتر"
            textSize = 21f
            typeface = Typeface.create("sans-serif", Typeface.BOLD)
            setTextColor(textColor)
        })
        heading.addView(TextView(this).apply {
            text = "مدیریت مرورگر و تنظیمات برنامه"
            textSize = 10.5f
            setTextColor(mutedText)
            setPadding(0, dp(3), 0, 0)
        })
        topBar.addView(heading, LinearLayout.LayoutParams(0, dp(50), 1f))
        page.addView(topBar)

        val hero = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            setPadding(dp(20), dp(19), dp(20), dp(19))
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(Color.rgb(78, 64, 174), Color.rgb(42, 48, 105), panel)
            ).apply {
                cornerRadius = dp(23).toFloat()
                setStroke(dp(1), Color.rgb(91, 87, 164))
            }
            elevation = dp(3).toFloat()
        }
        val heroEyebrow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
        }
        heroEyebrow.addView(View(this).apply {
            background = rounded(successGreen, 10)
        }, LinearLayout.LayoutParams(dp(6), dp(6)).apply { leftMargin = dp(7) })
        heroEyebrow.addView(TextView(this).apply {
            text = "ARAZO  ·  مرکز ابزارها"
            textSize = 10f
            typeface = Typeface.create("sans-serif", Typeface.BOLD)
            setTextColor(Color.rgb(225, 222, 255))
        })
        hero.addView(heroEyebrow)
        hero.addView(TextView(this).apply {
            text = "همه‌چیز، مرتب و در دسترس"
            textSize = 19f
            typeface = Typeface.create("sans-serif", Typeface.BOLD)
            setTextColor(Color.WHITE)
            setPadding(0, dp(10), 0, dp(5))
        })
        hero.addView(TextView(this).apply {
            text = "ابزارهای مرور، تنظیمات و اطلاعات برنامه را از اینجا مدیریت کن."
            textSize = 11.5f
            setTextColor(Color.rgb(211, 213, 240))
            setLineSpacing(dp(3).toFloat(), 1f)
        })
        page.addView(hero, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(19) })

        page.addView(moreSectionTitle("ابزارهای مرور"))
        addMoreOption(page, "plus", "تب جدید", "باز کردن یک صفحهٔ تازه") {
            createTab(showHome = true)
        }
        addMoreOption(page, "bookmark", "نشانک‌ها", "مشاهده و مدیریت صفحه‌های ذخیره‌شده") {
            showEntries(storage.bookmarks(), "نشانک‌ها", true)
        }
        addMoreOption(page, "history", "تاریخچه", "مشاهدهٔ صفحه‌هایی که باز کرده‌ای") {
            showEntries(storage.history(), "تاریخچه", false)
        }
        addMoreOption(page, "desktop", "نمایش دسکتاپ", "درخواست نسخهٔ دسکتاپ وب‌سایت فعلی") {
            toggleDesktopMode()
        }
        addMoreOption(page, "refresh", "بارگذاری مجدد", "تازه‌سازی صفحهٔ باز") {
            currentTab()?.let { if (!it.isHome) it.webView.reload() else toast("صفحه‌ای برای تازه‌سازی باز نیست.") }
        }

        page.addView(moreSectionTitle("تنظیمات"))
        addMoreOption(page, "search", "موتور جست‌وجو", "انتخاب موتور پیش‌فرض جست‌وجو") {
            chooseSearchEngine()
        }
        addMoreToggle(
            page,
            "settings",
            "پنهان‌کردن نوار پایین",
            "برای فضای بیشتر هنگام مرور",
            isBottomBarHidden()
        ) { hidden -> setBottomBarHidden(hidden) }
        addMoreOption(page, "clear", "پاک‌کردن داده‌های مرور", "پاک‌سازی تاریخچه، کوکی‌ها و حافظهٔ موقت") {
            confirmClearBrowsingData()
        }

        page.addView(moreSectionTitle("درباره و به‌روزرسانی"))
        addMoreOption(page, "update", "بررسی به‌روزرسانی", "بررسی نسخهٔ تازهٔ ARAZO") {
            checkForUpdates(showFeedback = true, force = true)
        }
        addMoreOption(page, "info", "دربارهٔ ARAZO", "نسخه، حداقل سیستم‌عامل و موتور نمایش") {
            showAboutDialog()
        }

        page.addView(TextView(this).apply {
            text = "نسخهٔ ${BuildConfig.VERSION_NAME}"
            textSize = 10f
            gravity = Gravity.CENTER
            setTextColor(mutedText)
            setPadding(0, dp(18), 0, dp(4))
        })
        scroll.addView(page)
        contentFrame.addView(scroll, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.MATCH_PARENT
        ))
    }

    private fun closeMorePage() {
        if (!isMorePageVisible) return
        isMorePageVisible = false
        brandRow.visibility = View.VISIBLE
        addressRow.visibility = View.VISIBLE
        bottomBar.visibility = if (isBottomBarHidden()) View.GONE else View.VISIBLE
        renderCurrentTab()
    }

    private fun moreSectionTitle(value: String): TextView = TextView(this).apply {
        text = value
        textSize = 13f
        typeface = Typeface.create("sans-serif", Typeface.BOLD)
        gravity = Gravity.RIGHT or Gravity.CENTER_VERTICAL
        setTextColor(softText)
        setPadding(dp(3), dp(24), dp(3), dp(11))
    }

    private fun addMoreOption(
        container: LinearLayout,
        symbol: String,
        title: String,
        description: String,
        action: () -> Unit
    ) {
        val item = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            setPadding(dp(13), dp(11), dp(13), dp(11))
            background = rippleBackground(rounded(panel, 17, border))
            isClickable = true
            isFocusable = true
            setOnClickListener {
                closeMorePage()
                action()
            }
        }
        item.addView(BrowserIconView(this@MainActivity, symbol, accentBright, 20f), LinearLayout.LayoutParams(
            dp(45), dp(45)
        ))
        val copy = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            setPadding(dp(12), 0, dp(4), 0)
        }
        copy.addView(TextView(this).apply {
            text = title
            textSize = 13f
            typeface = Typeface.create("sans-serif", Typeface.BOLD)
            setTextColor(textColor)
            maxLines = 1
        })
        copy.addView(TextView(this).apply {
            text = description
            textSize = 10f
            setTextColor(mutedText)
            setPadding(0, dp(4), 0, 0)
            maxLines = 2
        })
        item.addView(copy, LinearLayout.LayoutParams(0, dp(46), 1f))
        item.addView(BrowserIconView(this@MainActivity, "chevron", mutedText, 16f), LinearLayout.LayoutParams(
            dp(20), dp(42)
        ))
        container.addView(item, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = dp(9) })
    }

    private fun addMoreToggle(
        container: LinearLayout,
        icon: String,
        title: String,
        description: String,
        checked: Boolean,
        onChanged: (Boolean) -> Unit
    ) {
        val item = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            setPadding(dp(13), dp(11), dp(13), dp(11))
            background = rippleBackground(rounded(panel, 17, border))
            isClickable = true
            isFocusable = true
        }
        item.addView(BrowserIconView(this@MainActivity, icon, accentBright, 20f), LinearLayout.LayoutParams(
            dp(45), dp(45)
        ))
        val copy = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            setPadding(dp(12), 0, dp(4), 0)
        }
        copy.addView(TextView(this).apply {
            text = title
            textSize = 13f
            typeface = Typeface.create("sans-serif", Typeface.BOLD)
            setTextColor(textColor)
            maxLines = 1
        })
        copy.addView(TextView(this).apply {
            text = description
            textSize = 10f
            setTextColor(mutedText)
            setPadding(0, dp(4), 0, 0)
            maxLines = 2
        })
        item.addView(copy, LinearLayout.LayoutParams(0, dp(46), 1f))
        val toggle = Switch(this).apply {
            contentDescription = title
            showText = false
            isChecked = checked
            thumbTintList = ColorStateList(
                arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()),
                intArrayOf(accentBright, softText)
            )
            trackTintList = ColorStateList(
                arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()),
                intArrayOf(Color.argb(150, 139, 122, 255), Color.rgb(57, 67, 88))
            )
            setOnCheckedChangeListener { _, value -> onChanged(value) }
        }
        item.addView(toggle, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT, dp(48)
        ))
        item.setOnClickListener { toggle.isChecked = !toggle.isChecked }
        container.addView(item, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = dp(9) })
    }

    private fun isBottomBarHidden(): Boolean =
        getSharedPreferences(UI_PREFS, MODE_PRIVATE)
            .getBoolean(HIDE_BOTTOM_BAR, false)

    private fun setBottomBarHidden(hidden: Boolean) {
        getSharedPreferences(UI_PREFS, MODE_PRIVATE).edit()
            .putBoolean(HIDE_BOTTOM_BAR, hidden)
            .apply()
        toast(if (hidden) "نوار پایین پنهان شد." else "نوار پایین نمایش داده می‌شود.")
    }

    private fun toggleDesktopMode() {
        val tab = currentTab() ?: return
        if (tab.isHome) {
            toast("ابتدا یک صفحهٔ وب را باز کن.")
            return
        }
        val defaultAgent = WebSettings.getDefaultUserAgent(this)
        val isDesktop = tab.webView.settings.userAgentString.contains("X11; Linux x86_64")
        tab.webView.settings.userAgentString = if (isDesktop) {
            defaultAgent
        } else {
            defaultAgent.replace("Android", "X11; Linux x86_64")
                .replace("Mobile", "")
        }
        tab.webView.settings.useWideViewPort = true
        tab.webView.settings.loadWithOverviewMode = isDesktop
        tab.webView.reload()
        pushBrowserState()
        toast(if (isDesktop) "نمایش موبایل فعال شد." else "نمایش دسکتاپ درخواست شد.")
    }

    private fun chooseSearchEngine() {
        val engines = BrowserSearchEngine.values()
        val names = engines.map { it.displayName }.toTypedArray()
        val selected = engines.indexOf(storage.searchEngine()).coerceAtLeast(0)
        val dialog = AlertDialog.Builder(this)
            .setTitle("موتور جست‌وجو")
            .setSingleChoiceItems(names, selected) { choiceDialog, which ->
                storage.setSearchEngine(engines[which])
                choiceDialog.dismiss()
                toast("موتور جست‌وجو تغییر کرد.")
            }
            .setNegativeButton("بستن", null)
            .create()
        showPolishedDialog(dialog)
    }

    private fun confirmClearBrowsingData() {
        val content = dialogContent(
            "پاک‌کردن داده‌های مرور",
            "این کار تاریخچه، کوکی‌ها، حافظهٔ موقت صفحات و داده‌های سایت‌ها را پاک می‌کند. نشانک‌های ذخیره‌شده حفظ خواهند شد."
        )
        val notice = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            setPadding(dp(12), dp(11), dp(12), dp(11))
            background = rounded(Color.rgb(48, 39, 43), 14, Color.rgb(100, 66, 75))
        }
        notice.addView(BrowserIconView(this@MainActivity, "info", Color.rgb(255, 180, 190), 18f),
            LinearLayout.LayoutParams(dp(28), dp(30)))
        notice.addView(TextView(this).apply {
            text = "این عملیات قابل بازگشت نیست."
            textSize = 11f
            setTextColor(Color.rgb(255, 210, 216))
            setPadding(dp(7), 0, 0, 0)
        })
        content.addView(notice)
        val dialog = AlertDialog.Builder(this)
            .setView(content)
            .setPositiveButton("پاک‌کردن داده‌ها") { _, _ -> clearBrowsingData() }
            .setNegativeButton("انصراف", null)
            .create()
        showPolishedDialog(dialog)
    }

    private fun clearBrowsingData() {
        val selected = currentTab()
        tabs.filter { it !== selected }.forEach { tab ->
            (tab.webView.parent as? ViewGroup)?.removeView(tab.webView)
            runCatching { tab.webView.stopLoading() }
            runCatching { tab.webView.destroy() }
        }
        tabs.clear()
        if (selected != null) {
            selected.webView.clearHistory()
            selected.webView.clearCache(true)
            selected.webView.clearFormData()
            selected.isHome = true
            selected.isLoaded = false
            selected.url = ""
            selected.title = "صفحهٔ اصلی ARAZO"
            tabs.add(selected)
            currentTabId = selected.id
        }
        storage.clearHistory()
        sessionStore.clear()
        CookieManager.getInstance().removeAllCookies {
            CookieManager.getInstance().flush()
        }
        CookieManager.getInstance().flush()
        WebStorage.getInstance().deleteAllData()
        renderCurrentTab()
        toast("داده‌های مرور پاک شدند؛ نشانک‌ها حفظ شدند.")
    }

    private fun showAboutDialog() {
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            setPadding(dp(18), dp(18), dp(18), dp(12))
        }
        val brand = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(16), dp(18), dp(16), dp(18))
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(Color.rgb(75, 62, 166), Color.rgb(35, 43, 91))
            ).apply {
                cornerRadius = dp(20).toFloat()
                setStroke(dp(1), Color.rgb(90, 83, 163))
            }
        }
        brand.addView(TextView(this).apply {
            text = "ARAZO"
            textSize = 23f
            typeface = Typeface.create("sans-serif", Typeface.BOLD)
            letterSpacing = 0.13f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
        })
        brand.addView(TextView(this).apply {
            text = "مرورگر وب برای اندروید"
            textSize = 10.5f
            gravity = Gravity.CENTER
            setTextColor(Color.rgb(216, 213, 248))
            setPadding(0, dp(5), 0, 0)
        })
        content.addView(brand)
        content.addView(aboutInfoRow("نسخهٔ برنامه", BuildConfig.VERSION_NAME))
        content.addView(aboutInfoRow("حداقل سیستم‌عامل", "Android 10"))
        content.addView(aboutInfoRow("موتور نمایش", "Android System WebView"))
        val dialog = AlertDialog.Builder(this)
            .setView(content)
            .setPositiveButton("باشه", null)
            .create()
        showPolishedDialog(dialog)
    }

    private fun aboutInfoRow(label: String, value: String): View =
        LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            setPadding(dp(4), dp(13), dp(4), dp(10))
            addView(TextView(this@MainActivity).apply {
                text = label
                textSize = 11f
                setTextColor(mutedText)
            }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            addView(TextView(this@MainActivity).apply {
                text = value
                textSize = 11.5f
                typeface = Typeface.create("sans-serif", Typeface.BOLD)
                setTextColor(textColor)
            })
        }

    private fun confirmDownload(
        rawUrl: String?,
        userAgent: String?,
        contentDisposition: String?,
        mimeType: String?
    ) {
        val url = rawUrl?.takeIf { BrowserDownloadPolicy.isSafeHttpUrl(it) }
        if (url == null) {
            toast("نشانی دانلود معتبر نیست.")
            return
        }
        val filename = URLUtil.guessFileName(url, contentDisposition, mimeType)
            .replace(Regex("""[\\/:*?"<>|]"""), "_")
            .take(120).ifBlank { "download" }
        val content = dialogContent(
            "دریافت فایل",
            "فایل در پوشهٔ Downloads ذخیره می‌شود. برای ایمنی، کوکی ورود سایت به دانلود منیجر منتقل نمی‌شود؛ فایل‌های نیازمند نشست ورود ممکن است دانلود نشوند."
        )
        val fileCard = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            setPadding(dp(12), dp(13), dp(12), dp(13))
            background = rounded(panel, 15, border)
        }
        fileCard.addView(BrowserIconView(this@MainActivity, "download", accentBright, 20f),
            LinearLayout.LayoutParams(dp(40), dp(42)))
        fileCard.addView(TextView(this).apply {
            text = filename
            textSize = 11.5f
            setTextColor(textColor)
            maxLines = 2
            ellipsize = android.text.TextUtils.TruncateAt.END
            setPadding(dp(10), 0, 0, 0)
        }, LinearLayout.LayoutParams(0, dp(42), 1f))
        content.addView(fileCard)
        val dialog = AlertDialog.Builder(this)
            .setView(content)
            .setPositiveButton("شروع دانلود") { _, _ ->
                try {
                    val request = DownloadManager.Request(Uri.parse(url)).apply {
                        setTitle(filename)
                        setDescription("در حال دریافت با ARAZO")
                        setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                        setAllowedOverMetered(true)
                        setAllowedOverRoaming(false)
                        setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, filename)
                        if (!mimeType.isNullOrBlank()) setMimeType(mimeType)
                        if (!userAgent.isNullOrBlank()) addRequestHeader("User-Agent", userAgent)
                        // Never forward WebView session cookies to DownloadManager: redirects can cross origins.
                    }
                    val manager = getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
                    manager.enqueue(request)
                    toast("دانلود آغاز شد.")
                } catch (_: Exception) {
                    toast("شروع دانلود ممکن نشد.")
                }
            }
            .setNegativeButton("لغو", null)
            .create()
        showPolishedDialog(dialog)
    }

    private fun showAboutUpdateDialog(update: AppUpdate) {
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            setPadding(dp(18), dp(8), dp(18), dp(8))
        }

        val hero = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            setPadding(dp(18), dp(18), dp(18), dp(18))
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(Color.rgb(70, 58, 160), Color.rgb(39, 48, 105), panel)
            ).apply {
                cornerRadius = dp(21).toFloat()
                setStroke(dp(1), Color.rgb(77, 80, 148))
            }
        }
        hero.addView(TextView(this).apply {
            text = "نسخهٔ تازه آماده است"
            textSize = 10.5f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setTextColor(Color.rgb(226, 222, 255))
            background = rounded(Color.argb(42, 255, 255, 255), 20)
            setPadding(dp(11), dp(5), dp(11), dp(5))
        })
        hero.addView(TextView(this).apply {
            text = "به ARAZO جدید سلام کن"
            textSize = 18f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            setPadding(0, dp(10), 0, dp(4))
        })
        hero.addView(TextView(this).apply {
            text = "نسخهٔ " + update.version + " برای نصب در دسترس است."
            textSize = 11f
            gravity = Gravity.CENTER
            setTextColor(Color.rgb(204, 208, 239))
        })
        content.addView(hero, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ))

        val versions = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutDirection = View.LAYOUT_DIRECTION_LTR
            setPadding(0, dp(13), 0, dp(12))
        }
        fun versionCard(label: String, version: String, highlighted: Boolean): View =
            LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                layoutDirection = View.LAYOUT_DIRECTION_RTL
                setPadding(dp(7), dp(10), dp(7), dp(10))
                background = rounded(
                    if (highlighted) Color.rgb(39, 49, 84) else panel,
                    14,
                    if (highlighted) accent else border
                )
                addView(TextView(this@MainActivity).apply {
                    text = label
                    textSize = 9f
                    setTextColor(mutedText)
                })
                addView(TextView(this@MainActivity).apply {
                    text = version
                    textSize = 15f
                    typeface = Typeface.DEFAULT_BOLD
                    setTextColor(if (highlighted) accentBright else textColor)
                    setPadding(0, dp(4), 0, 0)
                })
            }
        versions.addView(versionCard("نسخهٔ فعلی", BuildConfig.VERSION_NAME, false),
            LinearLayout.LayoutParams(0, dp(62), 1f).apply { rightMargin = dp(5) })
        versions.addView(versionCard("نسخهٔ جدید", update.version, true),
            LinearLayout.LayoutParams(0, dp(62), 1f).apply { leftMargin = dp(5) })
        content.addView(versions)

        content.addView(TextView(this).apply {
            text = "تغییرات این نسخه"
            textSize = 12f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(softText)
            setPadding(dp(2), 0, dp(2), dp(8))
        })
        val notesCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = rounded(panel, 15, border)
            setPadding(dp(13), dp(11), dp(13), dp(11))
        }
        val notes = ScrollView(this).apply {
            overScrollMode = View.OVER_SCROLL_NEVER
            addView(TextView(this@MainActivity).apply {
                text = update.notes.ifBlank { "بهبودهای عملکرد و پایداری برنامه." }
                textSize = 12f
                setTextColor(textColor)
                textDirection = View.TEXT_DIRECTION_FIRST_STRONG
                gravity = Gravity.RIGHT
                setLineSpacing(dp(3).toFloat(), 1f)
            })
        }
        notesCard.addView(notes, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(125)
        ))
        content.addView(notesCard)

        val alert = AlertDialog.Builder(this)
            .setView(content)
            .setPositiveButton("دانلود و نصب", null)
            .setNegativeButton("بعداً", null)
            .create()
        alert.setOnShowListener {
            polishDialogWindow(alert)
            alert.getButton(AlertDialog.BUTTON_POSITIVE).apply {
                setTextColor(Color.WHITE)
                backgroundTintList = ColorStateList.valueOf(accent)
                setOnClickListener {
                    alert.dismiss()
                    downloadAndInstallUpdate(update)
                }
            }
            alert.getButton(AlertDialog.BUTTON_NEGATIVE).apply {
                setTextColor(softText)
                setOnClickListener {
                    getSharedPreferences(UPDATE_PREFS, MODE_PRIVATE).edit()
                        .putString(DEFERRED_UPDATE_VERSION, update.version).apply()
                    alert.dismiss()
                }
            }
        }
        alert.show()
    }

    private fun checkForUpdates(
        showFeedback: Boolean,
        automatic: Boolean = false,
        force: Boolean = false
    ) {
        if (updateBusy) return
        if (automatic && !force) {
            val lastCheck = getSharedPreferences(UPDATE_PREFS, MODE_PRIVATE)
                .getLong(LAST_UPDATE_CHECK, 0L)
            if (System.currentTimeMillis() - lastCheck < UPDATE_CHECK_INTERVAL_MS) return
        }
        updateBusy = true
        ioExecutor.execute {
            try {
                val update = UpdateManager.checkForUpdate(this)
                runOnUiThread {
                    updateBusy = false
                    if (isFinishing || isDestroyed) return@runOnUiThread
                    getSharedPreferences(UPDATE_PREFS, MODE_PRIVATE).edit()
                        .putLong(LAST_UPDATE_CHECK, System.currentTimeMillis()).apply()
                    if (update == null) {
                        if (showFeedback) toast("ARAZO به‌روز است.")
                        return@runOnUiThread
                    }
                    val deferred = getSharedPreferences(UPDATE_PREFS, MODE_PRIVATE)
                        .getString(DEFERRED_UPDATE_VERSION, null)
                    if (automatic && deferred == update.version) return@runOnUiThread
                    showAboutUpdateDialog(update)
                }
            } catch (error: Exception) {
                runOnUiThread {
                    updateBusy = false
                    if (!isFinishing && !isDestroyed && showFeedback) {
                        toast(error.localizedMessage ?: "بررسی به‌روزرسانی ناموفق بود.")
                    }
                }
            }
        }
    }

    private fun maybeCheckForUpdates() {
        checkForUpdates(showFeedback = false, automatic = true)
    }

    private fun downloadAndInstallUpdate(update: AppUpdate) {
        if (updateBusy) return
        updateBusy = true
        updateCancellation.reset()
        showUpdateProgress(update)
        val destination = File(
            File(cacheDir, UpdateCleanupReceiver.UPDATE_DIRECTORY),
            UpdateCleanupReceiver.UPDATE_FILE_PREFIX + update.version + ".apk"
        )
        ioExecutor.execute {
            try {
                val apk = UpdateManager.downloadVerified(
                    update = update,
                    destination = destination,
                    onProgress = { fraction ->
                        runOnUiThread {
                            if (!isFinishing && !isDestroyed) updateDownloadProgress(fraction)
                        }
                    },
                    cancellation = updateCancellation
                )
                runOnUiThread {
                    if (isFinishing || isDestroyed || updateCancellation.isCancelled()) {
                        apk.delete()
                        updateBusy = false
                        updateProgressDialog?.dismiss()
                        updateProgressDialog = null
                        return@runOnUiThread
                    }
                    updateBusy = false
                    updateProgressDialog?.dismiss()
                    updateProgressDialog = null
                    downloadedUpdateApk = apk
                    getSharedPreferences(UPDATE_PREFS, MODE_PRIVATE).edit()
                        .remove(DEFERRED_UPDATE_VERSION).apply()
                    installDownloadedUpdate()
                }
            } catch (error: Exception) {
                runOnUiThread {
                    updateBusy = false
                    updateProgressDialog?.dismiss()
                    updateProgressDialog = null
                    if (!isFinishing && !isDestroyed && !updateCancellation.isCancelled()) {
                        toast(error.localizedMessage ?: "دانلود به‌روزرسانی ناموفق بود.")
                    }
                }
            }
        }
    }

    private fun showUpdateProgress(update: AppUpdate) {
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            setPadding(dp(19), dp(10), dp(19), dp(8))
        }
        val hero = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(16), dp(15), dp(16), dp(15))
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(Color.rgb(65, 55, 150), Color.rgb(31, 41, 88))
            ).apply { cornerRadius = dp(18).toFloat() }
        }
        hero.addView(TextView(this).apply {
            text = "در حال به‌روزرسانی ARAZO"
            textSize = 15f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
        })
        hero.addView(TextView(this).apply {
            text = "نسخهٔ " + update.version
            textSize = 10.5f
            gravity = Gravity.CENTER
            setTextColor(Color.rgb(213, 211, 255))
            setPadding(0, dp(5), 0, 0)
        })
        layout.addView(hero)
        updateProgressLabel = TextView(this).apply {
            text = "در حال آماده‌سازی دریافت…"
            textSize = 11.5f
            setTextColor(softText)
            setPadding(dp(2), dp(15), dp(2), dp(7))
        }
        layout.addView(updateProgressLabel)
        val progressTrack = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(11), dp(12), dp(11))
            background = rounded(panelRaised, 14, border)
        }
        updateProgressBar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            isIndeterminate = true
            progressTintList = ColorStateList.valueOf(successGreen)
            progressBackgroundTintList = ColorStateList.valueOf(border)
        }
        progressTrack.addView(updateProgressBar, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(7)
        ))
        layout.addView(progressTrack)
        val alert = AlertDialog.Builder(this)
            .setView(layout)
            .setNegativeButton("لغو دانلود", null)
            .create()
        alert.setCancelable(false)
        alert.setOnShowListener {
            polishDialogWindow(alert)
            alert.getButton(AlertDialog.BUTTON_NEGATIVE).apply {
                setTextColor(softText)
                setOnClickListener {
                    updateCancellation.cancel()
                    isEnabled = false
                    updateProgressLabel?.text = "در حال لغو دانلود…"
                }
            }
        }
        updateProgressDialog = alert
        alert.show()
    }

    private fun updateDownloadProgress(fraction: Float) {
        val value = (fraction * 100f).toInt().coerceIn(0, 100)
        updateProgressBar?.isIndeterminate = false
        updateProgressBar?.progress = value
        updateProgressLabel?.text = if (value >= 100) {
            "دانلود کامل شد؛ در حال بررسی فایل…"
        } else {
            "در حال دریافت فایل… " + value + "٪"
        }
    }

    private fun installDownloadedUpdate() {
        val apk = downloadedUpdateApk
        if (apk == null || !apk.exists()) {
            toast("فایل به‌روزرسانی پیدا نشد.")
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            !packageManager.canRequestPackageInstalls()
        ) {
            pendingInstallAfterPermission = true
            toast("برای نصب، اجازهٔ نصب برنامه از ARAZO را فعال کن.")
            startActivity(Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:" + packageName)
            ))
            return
        }
        try {
            val apkUri = FileProvider.getUriForFile(this, packageName + ".updates", apk)
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(apkUri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            startActivity(intent)
            pendingInstallAfterPermission = false
        } catch (error: Exception) {
            toast("بازکردن نصب‌کننده ناموفق بود: " + (error.localizedMessage ?: "خطا"))
        }
    }

    private fun removeLegacyChatSettings() {
        val migration = getSharedPreferences("arazo_browser_migration", MODE_PRIVATE)
        if (migration.getBoolean("legacy_chat_cleared", false)) return

        runCatching {
            getSharedPreferences("arazo_private_settings", MODE_PRIVATE)
                .edit()
                .clear()
                .commit()
        }
        runCatching {
            val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
            if (keyStore.containsAlias("arazo_api_key_v1")) {
                keyStore.deleteEntry("arazo_api_key_v1")
            }
        }
        getSharedPreferences(UPDATE_PREFS, MODE_PRIVATE).edit()
            .remove(LAST_UPDATE_CHECK)
            .remove(DEFERRED_UPDATE_VERSION)
            .apply()
        migration.edit().putBoolean("legacy_chat_cleared", true).apply()
    }

    private fun cleanupStaleUpdateFiles() {
        val directory = File(cacheDir, UpdateCleanupReceiver.UPDATE_DIRECTORY)
        val expiry = System.currentTimeMillis() - 7L * 24L * 60L * 60L * 1000L
        directory.listFiles()?.forEach { file ->
            if (file.name.endsWith(".partial") ||
                (file.name.startsWith(UpdateCleanupReceiver.UPDATE_FILE_PREFIX) &&
                    file.lastModified() < expiry)
            ) file.delete()
        }
    }

    private fun hideKeyboard() {
        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as android.view.inputmethod.InputMethodManager
        imm.hideSoftInputFromWindow(addressInput.windowToken, 0)
    }

    private fun toast(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    }

    private fun rounded(color: Int, radius: Int, stroke: Int? = null): GradientDrawable =
        GradientDrawable().apply {
            setColor(color)
            cornerRadius = dp(radius).toFloat()
            if (stroke != null) setStroke(dp(1), stroke)
        }

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density).toInt()

    @Suppress("DEPRECATION")
    override fun onBackPressed() {
        if (settingsOverlayOpen && ::chromeView.isInitialized) {
            chromeView.evaluateJavascript("window.handleAndroidBack && window.handleAndroidBack();", null)
            settingsOverlayOpen = false
            chromeView.overlayVisible = tabsOverlayOpen || searchOverlayOpen || loadingOverlayOpen || (currentTab()?.isHome == true)
            return
        }
        if (tabsOverlayOpen && ::chromeView.isInitialized) {
            chromeView.evaluateJavascript("window.handleAndroidBack && window.handleAndroidBack();", null)
            tabsOverlayOpen = false
            chromeView.overlayVisible = settingsOverlayOpen || searchOverlayOpen || loadingOverlayOpen || (currentTab()?.isHome == true)
            return
        }
        if (searchOverlayOpen && ::chromeView.isInitialized) {
            chromeView.evaluateJavascript("window.handleAndroidBack && window.handleAndroidBack();", null)
            searchOverlayOpen = false
            chromeView.overlayVisible = settingsOverlayOpen || tabsOverlayOpen || loadingOverlayOpen || (currentTab()?.isHome == true)
            return
        }
        val tab = currentTab()
        if (tab != null && !tab.isHome && tab.webView.canGoBack()) tab.webView.goBack()
        else if (tab != null && !tab.isHome) showHome()
        else if (tabs.size > 1 && tab != null) closeTab(tab.id)
        else super.onBackPressed()
    }

    override fun onPause() {
        persistSession()
        super.onPause()
    }

    override fun onResume() {
        super.onResume()
        if (pendingInstallAfterPermission &&
            (Build.VERSION.SDK_INT < Build.VERSION_CODES.O ||
                packageManager.canRequestPackageInstalls())
        ) installDownloadedUpdate()
    }

    override fun onDestroy() {
        mainHandler.removeCallbacks(updateCheckRunnable)
        updateCancellation.cancel()
        updateProgressDialog?.dismiss()
        updateProgressDialog = null
        if (::chromeView.isInitialized) {
            (chromeView.parent as? ViewGroup)?.removeView(chromeView)
            runCatching { chromeView.stopLoading() }
            runCatching { chromeView.removeJavascriptInterface("NativeBrowser") }
            runCatching { chromeView.destroy() }
        }
        tabs.forEach { tab ->
            (tab.webView.parent as? ViewGroup)?.removeView(tab.webView)
            runCatching { tab.webView.stopLoading() }
            runCatching { tab.webView.destroy() }
        }
        tabs.clear()
        ioExecutor.shutdownNow()
        super.onDestroy()
    }

    companion object {
        internal const val MAX_TABS = 8
        private const val UI_PREFS = "arazo_ui_preferences"
        private const val HIDE_BOTTOM_BAR = "hide_bottom_bar"
        private const val UPDATE_PREFS = "arazo_update_state"
        private const val LAST_UPDATE_CHECK = "last_update_check"
        private const val DEFERRED_UPDATE_VERSION = "deferred_update_version"
        private const val UPDATE_CHECK_INTERVAL_MS = 6L * 60L * 60L * 1000L
        private const val FAVICON_SIZE_PX = 48
        private const val MAX_FAVICON_BYTES = 24 * 1024
        private const val MAX_CACHED_FAVICONS = 32
        private const val FAVICON_PREFS = "arazo_favicon_cache"
        private const val FAVICON_CACHE_KEY = "favicons_by_host"
    }
}
