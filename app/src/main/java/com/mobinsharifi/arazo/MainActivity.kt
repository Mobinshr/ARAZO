package com.mobinsharifi.arazo

import android.app.Activity
import android.app.AlertDialog
import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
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
import android.webkit.WebSettings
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
import java.io.File
import java.security.KeyStore
import java.util.concurrent.Executors

class MainActivity : Activity() {

    private data class BrowserTab(
        val id: Long,
        val webView: WebView,
        var title: String = "برگهٔ جدید",
        var url: String = "",
        var isHome: Boolean = true
    )

    private lateinit var storage: BrowserStorage
    private lateinit var root: LinearLayout
    private lateinit var brandRow: LinearLayout
    private lateinit var addressRow: LinearLayout
    private lateinit var bottomBar: LinearLayout
    private lateinit var contentFrame: FrameLayout
    private lateinit var addressInput: EditText
    private lateinit var progressBar: ProgressBar
    private lateinit var tabCountView: TextView
    private lateinit var bookmarkButton: BrowserIconView
    private lateinit var backNavIcon: BrowserIconView
    private lateinit var forwardNavIcon: BrowserIconView
    private lateinit var homeNavIcon: BrowserIconView

    private val tabs = mutableListOf<BrowserTab>()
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

    private val background = Color.rgb(8, 11, 19)
    private val panel = Color.rgb(17, 23, 37)
    private val panelRaised = Color.rgb(24, 31, 49)
    private val border = Color.rgb(42, 53, 76)
    private val accent = Color.rgb(139, 122, 255)
    private val accentBright = Color.rgb(177, 165, 255)
    private val textColor = Color.rgb(245, 247, 255)
    private val softText = Color.rgb(194, 201, 220)
    private val mutedText = Color.rgb(135, 147, 171)
    private val successGreen = Color.rgb(80, 214, 176)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        storage = BrowserStorage(this)
        removeLegacyChatSettings()
        window.statusBarColor = background
        window.navigationBarColor = background
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = false
            isAppearanceLightNavigationBars = false
        }
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        buildInterface()
        createTab(showHome = true)
        cleanupStaleUpdateFiles()
        window.decorView.post {
            maybeCheckForUpdates()
            mainHandler.postDelayed(updateCheckRunnable, UPDATE_CHECK_INTERVAL_MS)
        }
    }

    private fun buildInterface() {
        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            setBackgroundColor(this@MainActivity.background)
            clipToPadding = false
        }
        val baseLeft = root.paddingLeft
        val baseTop = root.paddingTop
        val baseRight = root.paddingRight
        val baseBottom = root.paddingBottom
        ViewCompat.setOnApplyWindowInsetsListener(root) { view, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            val cutout = insets.getInsets(WindowInsetsCompat.Type.displayCutout())
            val ime = insets.getInsets(WindowInsetsCompat.Type.ime())
            view.setPadding(
                baseLeft + maxOf(bars.left, cutout.left),
                baseTop + maxOf(bars.top, cutout.top),
                baseRight + maxOf(bars.right, cutout.right),
                baseBottom + maxOf(bars.bottom, cutout.bottom, ime.bottom)
            )
            insets
        }

        brandRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_LTR
            setPadding(dp(20), dp(9), dp(16), dp(7))
        }
        val brandCopy = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_LTR
        }
        brandCopy.addView(TextView(this).apply {
            text = "ARAZO"
            textSize = 20f
            typeface = Typeface.create("sans-serif", Typeface.BOLD)
            letterSpacing = 0.13f
            setTextColor(textColor)
        })
        brandCopy.addView(View(this).apply {
            background = rounded(accentBright, 4)
        }, LinearLayout.LayoutParams(dp(5), dp(5)).apply {
            leftMargin = dp(7)
        })
        brandRow.addView(brandCopy, LinearLayout.LayoutParams(0, dp(44), 1f))
        brandRow.addView(iconButton("update", "بررسی به‌روزرسانی") {
            checkForUpdates(showFeedback = true)
        }, LinearLayout.LayoutParams(dp(44), dp(44)).apply {
            rightMargin = dp(8)
        })
        brandRow.addView(fourDotButton(), LinearLayout.LayoutParams(dp(44), dp(44)))
        root.addView(brandRow, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(64)
        ))

        addressRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_LTR
            setPadding(dp(16), dp(4), dp(16), dp(13))
        }
        val addressShell = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_LTR
            setPadding(dp(13), 0, dp(11), 0)
            background = rounded(panel, 19, border)
            elevation = dp(2).toFloat()
        }
        addressShell.addView(BrowserIconView("search", accentBright, 20f), LinearLayout.LayoutParams(
            dp(30), dp(50)
        ))
        addressInput = EditText(this).apply {
            id = R.id.browser_address
            hint = "جست‌وجو یا نشانی وب را وارد کن"
            textSize = 15f
            setTextColor(textColor)
            setHintTextColor(mutedText)
            setSingleLine(true)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
            imeOptions = EditorInfo.IME_ACTION_GO
            layoutDirection = View.LAYOUT_DIRECTION_LTR
            textDirection = View.TEXT_DIRECTION_FIRST_STRONG_LTR
            gravity = Gravity.CENTER_VERTICAL or Gravity.LEFT
            setPadding(dp(7), 0, dp(7), 0)
            setBackgroundColor(Color.TRANSPARENT)
            setOnEditorActionListener { _, actionId, _ ->
                if (actionId == EditorInfo.IME_ACTION_GO ||
                    actionId == EditorInfo.IME_ACTION_DONE
                ) {
                    submitAddress()
                    true
                } else false
            }
        }
        addressShell.addView(addressInput, LinearLayout.LayoutParams(0, dp(52), 1f))
        addressRow.addView(addressShell, LinearLayout.LayoutParams(0, dp(54), 1f))
        root.addView(addressRow)

        contentFrame = FrameLayout(this).apply {
            id = R.id.browser_content
            setBackgroundColor(this@MainActivity.background)
        }
        root.addView(contentFrame, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
        ))

        bottomBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            layoutDirection = View.LAYOUT_DIRECTION_LTR
            background = rounded(panel, 22, border)
            setPadding(dp(7), dp(5), dp(7), dp(5))
            elevation = dp(8).toFloat()
        }
        backNavIcon = BrowserIconView("back", mutedText, 21f)
        forwardNavIcon = BrowserIconView("forward", mutedText, 21f)
        homeNavIcon = BrowserIconView("home", accentBright, 21f)
        bookmarkButton = BrowserIconView("bookmark", mutedText, 20f)

        bottomBar.addView(navigationItem(backNavIcon, "بازگشت") { goBack() }, equalBottomLayout())
        bottomBar.addView(navigationItem(forwardNavIcon, "جلو") { goForward() }, equalBottomLayout())
        bottomBar.addView(navigationItem(homeNavIcon, "خانه") { showHome() }, equalBottomLayout())
        bottomBar.addView(navigationItem(bookmarkButton, "نشانک") { toggleBookmark() }, equalBottomLayout())
        tabCountView = TextView(this).apply {
            id = R.id.browser_tabs
            text = "1"
            textSize = 15f
            typeface = Typeface.create("sans-serif", Typeface.BOLD)
            gravity = Gravity.CENTER
            setTextColor(textColor)
            background = rounded(panelRaised, 11, border)
        }
        bottomBar.addView(navigationItem(tabCountView, "برگه‌ها") { showTabsDialog() }, equalBottomLayout())
        bottomBar.id = R.id.browser_bottom_bar
        root.addView(bottomBar, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(68)
        ).apply {
            leftMargin = dp(14)
            rightMargin = dp(14)
            topMargin = dp(4)
            bottomMargin = dp(8)
        })
        bottomBar.visibility = if (isBottomBarHidden()) View.GONE else View.VISIBLE

        setContentView(root)
        ViewCompat.requestApplyInsets(root)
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
            addView(BrowserIconView(icon, accentBright, 21f), FrameLayout.LayoutParams(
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
        val tab = BrowserTab(nextTabId++, WebView(this))
        configureWebView(tab)
        tabs.add(tab)
        currentTabId = tab.id
        if (!showHome && !initialUrl.isNullOrBlank()) {
            tab.isHome = false
            tab.url = initialUrl
            tab.webView.loadUrl(initialUrl)
        }
        renderCurrentTab()
    }

    private fun configureWebView(tab: BrowserTab) {
        val webView = tab.webView
        webView.setBackgroundColor(this@MainActivity.background)
        webView.overScrollMode = View.OVER_SCROLL_NEVER
        webView.isSaveEnabled = true
        webView.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            databaseEnabled = true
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
            cacheMode = WebSettings.LOAD_DEFAULT
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) safeBrowsingEnabled = true
        }
        CookieManager.getInstance().setAcceptThirdPartyCookies(webView, false)

        webView.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean =
                handleNavigation(request.url)

            @Suppress("DEPRECATION")
            override fun shouldOverrideUrlLoading(view: WebView, url: String): Boolean =
                handleNavigation(Uri.parse(url))

            override fun onPageStarted(view: WebView, url: String, favicon: android.graphics.Bitmap?) {
                tab.isHome = false
                tab.url = url
                if (currentTabId == tab.id) {
                    addressInput.setText(url)
                    progressBar.visibility = View.VISIBLE
                    progressBar.progress = 8
                    updateNavigationControls()
                }
            }

            override fun onPageFinished(view: WebView, url: String) {
                tab.url = url
                tab.title = view.title?.takeIf { it.isNotBlank() } ?: url
                storage.addHistory(tab.title, url)
                if (currentTabId == tab.id) {
                    addressInput.setText(url)
                    addressInput.setSelection(addressInput.text.length)
                    progressBar.visibility = View.GONE
                    updateNavigationControls()
                    updateBookmarkState()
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
                    progressBar.visibility = View.GONE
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
        }

        webView.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView, newProgress: Int) {
                if (currentTabId == tab.id) {
                    progressBar.visibility = if (newProgress in 1..99) View.VISIBLE else View.GONE
                    progressBar.progress = newProgress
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

    private fun submitAddress() {
        val input = addressInput.text?.toString().orEmpty()
        val resolved = try {
            BrowserUrlResolver.resolve(input, storage.searchEngine())
        } catch (error: Exception) {
            addressInput.error = error.localizedMessage ?: "نشانی معتبر نیست."
            return
        }
        hideKeyboard()
        loadUrl(resolved)
    }

    private fun renderCurrentTab() {
        if (isMorePageVisible) {
            showMorePage()
            return
        }
        val tab = currentTab() ?: return
        contentFrame.removeAllViews()
        if (tab.isHome) {
            addressInput.setText("")
            contentFrame.addView(buildHomeView(), FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            ))
        } else {
            (tab.webView.parent as? ViewGroup)?.removeView(tab.webView)
            contentFrame.addView(tab.webView, FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            ))
            addressInput.setText(tab.url)
        }
        progressBar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            progressTintList = ColorStateList.valueOf(accentBright)
            progressBackgroundTintList = ColorStateList.valueOf(Color.TRANSPARENT)
            max = 100
            progress = 0
            visibility = if (!tab.isHome && tab.webView.progress < 100) View.VISIBLE else View.GONE
        }
        contentFrame.addView(progressBar, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, dp(3), Gravity.TOP
        ))
        tabCountView.text = tabs.size.toString()
        updateNavigationControls()
        updateBookmarkState()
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
        tab.webView.loadUrl(url)
        renderCurrentTab()
    }

    private fun showHome() {
        val tab = currentTab() ?: return
        tab.isHome = true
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
        val tab = currentTab() ?: return
        tabCountView.text = tabs.size.toString()
        if (tab.isHome) progressBar.visibility = View.GONE
        backNavIcon.setTint(if (!tab.isHome && tab.webView.canGoBack()) accentBright else mutedText)
        forwardNavIcon.setTint(if (!tab.isHome && tab.webView.canGoForward()) accentBright else mutedText)
        homeNavIcon.setTint(if (tab.isHome) accentBright else softText)
        updateBookmarkState()
    }

    private fun updateBookmarkState() {
        val tab = currentTab() ?: return
        bookmarkButton.setFilled(!tab.isHome && storage.isBookmarked(tab.url))
        bookmarkButton.setTint(
            if (!tab.isHome && storage.isBookmarked(tab.url)) accentBright else mutedText
        )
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
        if (tabs.none { it.id == id }) return
        currentTabId = id
        renderCurrentTab()
    }

    private fun closeTab(id: Long) {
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
    }

    private fun currentTab(): BrowserTab? = tabs.firstOrNull { it.id == currentTabId }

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
        addView(BrowserIconView(icon, accentBright, 19f), LinearLayout.LayoutParams(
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
        addView(BrowserIconView("chevron", mutedText, 16f), LinearLayout.LayoutParams(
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
        item.addView(BrowserIconView(symbol, accentBright, 20f), LinearLayout.LayoutParams(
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
        item.addView(BrowserIconView("chevron", mutedText, 16f), LinearLayout.LayoutParams(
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
        item.addView(BrowserIconView(icon, accentBright, 20f), LinearLayout.LayoutParams(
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
        bottomBar.visibility = if (hidden || isMorePageVisible) View.GONE else View.VISIBLE
        toast(if (hidden) "نوار پایین پس از بازگشت پنهان می‌شود." else "نوار پایین نمایش داده می‌شود.")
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
        notice.addView(BrowserIconView("info", Color.rgb(255, 180, 190), 18f),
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
        storage.clearHistory()
        tabs.forEach {
            it.webView.clearHistory()
            it.webView.clearCache(true)
            it.webView.clearFormData()
        }
        CookieManager.getInstance().removeAllCookies {
            CookieManager.getInstance().flush()
        }
        WebStorage.getInstance().deleteAllData()
        toast("داده‌های مرور پاک شدند.")
        if (currentTab()?.isHome == true) renderCurrentTab()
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
        val url = rawUrl?.takeIf { it.startsWith("https://", true) || it.startsWith("http://", true) }
        if (url == null) {
            toast("نشانی دانلود معتبر نیست.")
            return
        }
        val filename = URLUtil.guessFileName(url, contentDisposition, mimeType)
            .replace(Regex("""[\\/:*?"<>|]"""), "_")
            .take(120).ifBlank { "download" }
        val content = dialogContent(
            "دریافت فایل",
            "فایل زیر در پوشهٔ Downloads دستگاه ذخیره می‌شود."
        )
        val fileCard = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            setPadding(dp(12), dp(13), dp(12), dp(13))
            background = rounded(panel, 15, border)
        }
        fileCard.addView(BrowserIconView("download", accentBright, 20f),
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
                        CookieManager.getInstance().getCookie(url)?.let { addRequestHeader("Cookie", it) }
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

    private inner class BrowserIconView(
        private val iconName: String,
        initialTint: Int,
        private val iconSizeDp: Float = 22f
    ) : View(this@MainActivity) {
        private val brush = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            strokeWidth = 1.9f
        }
        private var tint: Int = initialTint
        private var filled: Boolean = false

        fun setTint(value: Int) {
            tint = value
            invalidate()
        }

        fun setFilled(value: Boolean) {
            filled = value
            invalidate()
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            canvas.save()
            canvas.translate(width / 2f, height / 2f)
            val scale = iconSizeDp / 24f
            canvas.scale(scale, scale)
            brush.color = tint
            brush.style = Paint.Style.STROKE
            brush.strokeWidth = 1.9f
            val path = Path()
            when (iconName) {
                "back" -> {
                    path.moveTo(5f, -8f); path.lineTo(-3f, 0f); path.lineTo(5f, 8f)
                    canvas.drawPath(path, brush)
                    canvas.drawLine(-3f, 0f, 9f, 0f, brush)
                }
                "forward", "chevron" -> {
                    path.moveTo(-5f, -8f); path.lineTo(3f, 0f); path.lineTo(-5f, 8f)
                    canvas.drawPath(path, brush)
                }
                "home" -> {
                    path.moveTo(-10f, -1f); path.lineTo(0f, -10f); path.lineTo(10f, -1f)
                    path.moveTo(-7f, -3f); path.lineTo(-7f, 9f); path.lineTo(7f, 9f)
                    path.lineTo(7f, -3f)
                    canvas.drawPath(path, brush)
                    canvas.drawRect(RectF(-2.5f, 3f, 2.5f, 9f), brush)
                }
                "bookmark" -> {
                    path.moveTo(-6.5f, -9f); path.lineTo(6.5f, -9f)
                    path.lineTo(6.5f, 9f); path.lineTo(0f, 4f)
                    path.lineTo(-6.5f, 9f); path.close()
                    if (filled) {
                        brush.style = Paint.Style.FILL
                        canvas.drawPath(path, brush)
                    } else canvas.drawPath(path, brush)
                }
                "tabs" -> {
                    canvas.drawRoundRect(RectF(-8f, -9f, 8f, 9f), 3f, 3f, brush)
                    canvas.drawLine(-4f, -5f, 4f, -5f, brush)
                    canvas.drawLine(-4f, -1f, 4f, -1f, brush)
                }
                "update", "refresh" -> {
                    canvas.drawArc(RectF(-8.5f, -8.5f, 8.5f, 8.5f), -48f, 285f, false, brush)
                    path.moveTo(4f, -10f); path.lineTo(9f, -8f); path.lineTo(8f, -3f)
                    canvas.drawPath(path, brush)
                }
                "search" -> {
                    canvas.drawCircle(-2f, -2f, 6.5f, brush)
                    canvas.drawLine(3f, 3f, 9f, 9f, brush)
                }
                "more" -> {
                    brush.style = Paint.Style.FILL
                    canvas.drawCircle(-4.5f, -4.5f, 2.2f, brush)
                    canvas.drawCircle(4.5f, -4.5f, 2.2f, brush)
                    canvas.drawCircle(-4.5f, 4.5f, 2.2f, brush)
                    canvas.drawCircle(4.5f, 4.5f, 2.2f, brush)
                }
                "plus" -> {
                    canvas.drawLine(0f, -8f, 0f, 8f, brush)
                    canvas.drawLine(-8f, 0f, 8f, 0f, brush)
                }
                "history" -> {
                    canvas.drawCircle(0f, 0f, 8.5f, brush)
                    canvas.drawLine(0f, 0f, 0f, -5f, brush)
                    canvas.drawLine(0f, 0f, 5f, 3f, brush)
                    path.moveTo(-9f, -8f); path.lineTo(-9f, -3f); path.lineTo(-4f, -3f)
                    canvas.drawPath(path, brush)
                }
                "desktop" -> {
                    canvas.drawRoundRect(RectF(-10f, -8f, 10f, 5f), 2f, 2f, brush)
                    canvas.drawLine(0f, 5f, 0f, 9f, brush)
                    canvas.drawLine(-5f, 9f, 5f, 9f, brush)
                }
                "clear" -> {
                    canvas.drawRoundRect(RectF(-6f, -5f, 6f, 9f), 1.5f, 1.5f, brush)
                    canvas.drawLine(-9f, -8f, 9f, -8f, brush)
                    canvas.drawLine(-3f, -10f, 3f, -10f, brush)
                    canvas.drawLine(-2f, -2f, -2f, 5f, brush)
                    canvas.drawLine(2f, -2f, 2f, 5f, brush)
                }
                "info" -> {
                    canvas.drawCircle(0f, 0f, 9f, brush)
                    canvas.drawCircle(0f, -4.5f, 1f, brush)
                    canvas.drawLine(0f, -0.5f, 0f, 5f, brush)
                }
                "download" -> {
                    canvas.drawLine(0f, -9f, 0f, 4f, brush)
                    path.moveTo(-5f, -1f); path.lineTo(0f, 4f); path.lineTo(5f, -1f)
                    canvas.drawPath(path, brush)
                    canvas.drawLine(-8f, 9f, 8f, 9f, brush)
                }
                "settings" -> {
                    canvas.drawCircle(0f, 0f, 7f, brush)
                    canvas.drawCircle(0f, 0f, 2.5f, brush)
                    for (angle in 0..7) {
                        val radians = Math.toRadians(angle * 45.0)
                        val x1 = kotlin.math.cos(radians).toFloat() * 8f
                        val y1 = kotlin.math.sin(radians).toFloat() * 8f
                        val x2 = kotlin.math.cos(radians).toFloat() * 10f
                        val y2 = kotlin.math.sin(radians).toFloat() * 10f
                        canvas.drawLine(x1, y1, x2, y2, brush)
                    }
                }
                "close" -> {
                    canvas.drawLine(-7f, -7f, 7f, 7f, brush)
                    canvas.drawLine(7f, -7f, -7f, 7f, brush)
                }
                else -> canvas.drawCircle(0f, 0f, 8f, brush)
            }
            canvas.restore()
        }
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
        if (isMorePageVisible) {
            closeMorePage()
            return
        }
        val tab = currentTab()
        if (tab != null && !tab.isHome && tab.webView.canGoBack()) tab.webView.goBack()
        else if (tab != null && !tab.isHome) showHome()
        else if (tabs.size > 1 && tab != null) closeTab(tab.id)
        else super.onBackPressed()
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
        tabs.forEach { tab ->
            (tab.webView.parent as? ViewGroup)?.removeView(tab.webView)
            tab.webView.stopLoading()
            tab.webView.destroy()
        }
        tabs.clear()
        ioExecutor.shutdownNow()
        super.onDestroy()
    }

    companion object {
        private const val UI_PREFS = "arazo_ui_preferences"
        private const val HIDE_BOTTOM_BAR = "hide_bottom_bar"
        private const val UPDATE_PREFS = "arazo_update_state"
        private const val LAST_UPDATE_CHECK = "last_update_check"
        private const val DEFERRED_UPDATE_VERSION = "deferred_update_version"
        private const val UPDATE_CHECK_INTERVAL_MS = 6L * 60L * 60L * 1000L
    }
}
