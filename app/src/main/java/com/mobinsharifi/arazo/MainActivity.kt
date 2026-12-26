package com.mobinsharifi.arazo

import android.app.Activity
import android.app.AlertDialog
import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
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
    private lateinit var bookmarkButton: TextView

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

    private val background = Color.rgb(10, 13, 23)
    private val panel = Color.rgb(20, 26, 43)
    private val panelRaised = Color.rgb(27, 35, 56)
    private val border = Color.rgb(43, 53, 77)
    private val accent = Color.rgb(125, 104, 255)
    private val accentBright = Color.rgb(150, 135, 255)
    private val textColor = Color.rgb(245, 246, 255)
    private val softText = Color.rgb(187, 195, 220)
    private val mutedText = Color.rgb(126, 140, 171)
    private val successGreen = Color.rgb(52, 211, 153)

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
            setPadding(dp(16), dp(9), dp(14), dp(8))
        }
        val brandCopy = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_LTR
            setPadding(0, 0, 0, 0)
        }
        brandCopy.addView(TextView(this).apply {
            text = "ARAZO"
            textSize = 17f
            typeface = Typeface.DEFAULT_BOLD
            letterSpacing = 0.10f
            setTextColor(textColor)
        })
        brandRow.addView(brandCopy, LinearLayout.LayoutParams(0, dp(42), 1f))
        brandRow.addView(actionText("↻", "بررسی به‌روزرسانی") {
            checkForUpdates(showFeedback = true)
        }.apply {
            textSize = 20f
            background = rounded(panelRaised, 14, border)
        }, LinearLayout.LayoutParams(dp(40), dp(40)).apply { rightMargin = dp(7) })
        brandRow.addView(fourDotButton(), LinearLayout.LayoutParams(dp(40), dp(40)))
        root.addView(brandRow, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(58)
        ))

        addressRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_LTR
            setPadding(dp(14), dp(5), dp(14), dp(12))
        }
        val addressShell = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_LTR
            setPadding(dp(12), 0, dp(9), 0)
            background = rounded(panel, 18, border)
        }
        addressShell.addView(TextView(this).apply {
            text = "⌕"
            textSize = 27f
            gravity = Gravity.CENTER
            setTextColor(accentBright)
            contentDescription = "جست‌وجو"
        }, LinearLayout.LayoutParams(dp(30), dp(48)))
        addressInput = EditText(this).apply {
            id = R.id.browser_address
            hint = "جست‌وجو یا نشانی وب را وارد کن"
            textSize = 14f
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
        addressShell.addView(addressInput, LinearLayout.LayoutParams(0, dp(50), 1f))
        addressRow.addView(addressShell, LinearLayout.LayoutParams(0, dp(52), 1f))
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
            background = rounded(panel, 21, border)
            setPadding(dp(6), dp(4), dp(6), dp(4))
            elevation = dp(5).toFloat()
        }
        bottomBar.addView(navigationItem(
            actionText("‹", "بازگشت") { goBack() }, "بازگشت"
        ) { goBack() }, equalBottomLayout())
        bottomBar.addView(navigationItem(
            actionText("›", "جلو") { goForward() }, "جلو"
        ) { goForward() }, equalBottomLayout())
        bottomBar.addView(navigationItem(
            actionText("⌂", "خانه") { showHome() }, "خانه"
        ) { showHome() }, equalBottomLayout())
        bookmarkButton = actionText("☆", "افزودن نشانک") { toggleBookmark() }
        bottomBar.addView(navigationItem(bookmarkButton, "نشانک") { toggleBookmark() }, equalBottomLayout())
        tabCountView = actionText("1", "مدیریت برگه‌ها") { showTabsDialog() }.apply {
            id = R.id.browser_tabs
            textSize = 16f
            typeface = Typeface.DEFAULT_BOLD
        }
        bottomBar.addView(navigationItem(tabCountView, "برگه‌ها") { showTabsDialog() }, equalBottomLayout())
        root.addView(bottomBar, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(62)
        ).apply {
            leftMargin = dp(12)
            rightMargin = dp(12)
            topMargin = dp(3)
            bottomMargin = dp(6)
        })

        setContentView(root)
        ViewCompat.requestApplyInsets(root)
    }

    private fun equalBottomLayout(): LinearLayout.LayoutParams =
        LinearLayout.LayoutParams(0, dp(52), 1f)

    private fun navigationItem(icon: TextView, caption: String, action: () -> Unit): View {
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            layoutDirection = View.LAYOUT_DIRECTION_LTR
            isClickable = true
            isFocusable = true
            background = rounded(Color.TRANSPARENT, 13)
            setOnClickListener { action() }
            addView(icon, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(29)
            ))
            addView(TextView(this@MainActivity).apply {
                text = caption
                textSize = 9.5f
                gravity = Gravity.CENTER
                setTextColor(mutedText)
                maxLines = 1
            }, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(17)
            ))
        }
    }

    private fun actionText(label: String, description: String, action: () -> Unit): TextView {
        return TextView(this).apply {
            text = label
            contentDescription = description
            textSize = 23f
            gravity = Gravity.CENTER
            setTextColor(softText)
            isClickable = true
            isFocusable = true
            setOnClickListener { action() }
            background = rounded(Color.TRANSPARENT, 12)
        }
    }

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
            AlertDialog.Builder(this)
                .setTitle("بازکردن برنامهٔ دیگر")
                .setMessage("این پیوند می‌خواهد برنامهٔ دیگری را باز کند. ادامه می‌دهی؟")
                .setPositiveButton("ادامه") { _, _ ->
                    runCatching { startActivity(Intent(Intent.ACTION_VIEW, uri)) }
                        .onFailure { toast("برنامه‌ای برای بازکردن این پیوند پیدا نشد.") }
                }
                .setNegativeButton("لغو", null)
                .show()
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
        updateBookmarkState()
    }

    private fun updateBookmarkState() {
        val tab = currentTab() ?: return
        bookmarkButton.text = if (!tab.isHome && storage.isBookmarked(tab.url)) "★" else "☆"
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
        val list = android.widget.ListView(this).apply {
            divider = android.graphics.drawable.ColorDrawable(border)
            dividerHeight = dp(1)
            adapter = android.widget.ArrayAdapter(
                this@MainActivity,
                android.R.layout.simple_list_item_1,
                tabs.mapIndexed { index, tab ->
                    (index + 1).toString() + ". " + tab.title + "\n" +
                        if (tab.isHome) "صفحهٔ خانه" else tab.url
                }
            )
            setOnItemClickListener { _, _, position, _ ->
                switchToTab(tabs[position].id)
                tabDialog?.dismiss()
            }
            setOnItemLongClickListener { _, _, position, _ ->
                closeTab(tabs[position].id)
                tabDialog?.dismiss()
                showTabsDialog()
                true
            }
        }
        tabDialog = AlertDialog.Builder(this)
            .setTitle("برگه‌های باز · " + tabs.size)
            .setView(list)
            .setPositiveButton("تب جدید") { _, _ -> createTab(showHome = true) }
            .setNegativeButton("بستن", null)
            .create()
        tabDialog?.show()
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
        val list = android.widget.ListView(this).apply {
            divider = android.graphics.drawable.ColorDrawable(border)
            dividerHeight = dp(1)
            adapter = android.widget.ArrayAdapter(
                this@MainActivity,
                android.R.layout.simple_list_item_1,
                entries.map { it.title + "\n" + it.url }
            )
            setOnItemClickListener { _, _, position, _ ->
                loadUrl(entries[position].url)
                entryDialog?.dismiss()
            }
            setOnItemLongClickListener { _, _, position, _ ->
                if (isBookmark) storage.removeBookmark(entries[position].url)
                entryDialog?.dismiss()
                showEntries(
                    if (isBookmark) storage.bookmarks() else storage.history(),
                    title,
                    isBookmark
                )
                true
            }
        }
        val builder = AlertDialog.Builder(this).setTitle(title).setView(list)
            .setNegativeButton("بستن", null)
        if (!isBookmark) builder.setNeutralButton("پاک‌کردن تاریخچه") { _, _ ->
            storage.clearHistory()
            toast("تاریخچه پاک شد.")
        }
        entryDialog = builder.create()
        entryDialog?.show()
    }

    private var entryDialog: AlertDialog? = null

    private fun fourDotButton(): View {
        val grid = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            layoutDirection = View.LAYOUT_DIRECTION_LTR
            setPadding(dp(8), dp(8), dp(8), dp(8))
            background = rounded(panelRaised, 14, border)
            contentDescription = "بیشتر"
            isClickable = true
            isFocusable = true
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_YES
            setOnClickListener { showMorePage() }
        }
        repeat(2) {
            val dotRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER
                layoutDirection = View.LAYOUT_DIRECTION_LTR
            }
            repeat(2) {
                dotRow.addView(TextView(this).apply {
                    text = "●"
                    textSize = 7.5f
                    gravity = Gravity.CENTER
                    setTextColor(accentBright)
                    isClickable = false
                    isFocusable = false
                }, LinearLayout.LayoutParams(dp(10), dp(10)))
            }
            grid.addView(dotRow, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, dp(10)
            ).apply {
                if (dotRow.parent != null) topMargin = dp(1)
            })
        }
        return grid
    }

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
            setBackgroundColor(background)
        }
        val page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            setPadding(dp(17), dp(16), dp(17), dp(26))
        }

        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
        }
        topBar.addView(actionText("‹", "بازگشت به مرورگر") {
            closeMorePage()
        }.apply {
            textSize = 29f
            background = rounded(panelRaised, 14, border)
        }, LinearLayout.LayoutParams(dp(44), dp(44)))
        val heading = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            setPadding(dp(12), 0, 0, 0)
        }
        heading.addView(TextView(this).apply {
            text = "بیشتر"
            textSize = 20f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(textColor)
        })
        heading.addView(TextView(this).apply {
            text = "مدیریت مرورگر و تنظیمات برنامه"
            textSize = 10.5f
            setTextColor(mutedText)
            setPadding(0, dp(2), 0, 0)
        })
        topBar.addView(heading, LinearLayout.LayoutParams(0, dp(48), 1f))
        page.addView(topBar, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(48)
        ))

        val hero = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            setPadding(dp(19), dp(18), dp(19), dp(18))
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(Color.rgb(69, 57, 160), Color.rgb(38, 45, 99), panel)
            ).apply {
                cornerRadius = dp(22).toFloat()
                setStroke(dp(1), Color.rgb(75, 78, 145))
            }
            elevation = dp(2).toFloat()
        }
        hero.addView(TextView(this).apply {
            text = "ARAZO  ·  مرکز ابزارها"
            textSize = 10f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.rgb(220, 216, 255))
        })
        hero.addView(TextView(this).apply {
            text = "همه‌چیز در یک جا"
            textSize = 19f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            setPadding(0, dp(7), 0, dp(4))
        })
        hero.addView(TextView(this).apply {
            text = "از این صفحه می‌توانی ابزارهای مرور، تنظیمات و اطلاعات برنامه را مدیریت کنی."
            textSize = 11f
            setTextColor(Color.rgb(204, 207, 238))
            setLineSpacing(dp(2).toFloat(), 1f)
        })
        page.addView(hero, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(17) })

        page.addView(moreSectionTitle("ابزارهای مرور"))
        addMoreOption(page, "＋", "تب جدید", "باز کردن یک صفحهٔ تازه") {
            createTab(showHome = true)
        }
        addMoreOption(page, "☆", "نشانک‌ها", "مشاهده و مدیریت صفحه‌های ذخیره‌شده") {
            showEntries(storage.bookmarks(), "نشانک‌ها", true)
        }
        addMoreOption(page, "◷", "تاریخچه", "مشاهدهٔ صفحه‌هایی که باز کرده‌ای") {
            showEntries(storage.history(), "تاریخچه", false)
        }
        addMoreOption(page, "▣", "نمایش دسکتاپ", "درخواست نسخهٔ دسکتاپ وب‌سایت فعلی") {
            toggleDesktopMode()
        }
        addMoreOption(page, "↻", "بارگذاری مجدد", "تازه‌سازی صفحهٔ باز") {
            currentTab()?.let { if (!it.isHome) it.webView.reload() else toast("صفحه‌ای برای تازه‌سازی باز نیست.") }
        }

        page.addView(moreSectionTitle("تنظیمات"))
        addMoreOption(page, "⌕", "موتور جست‌وجو", "انتخاب موتور پیش‌فرض جست‌وجو") {
            chooseSearchEngine()
        }
        addMoreOption(page, "⌫", "پاک‌کردن داده‌های مرور", "پاک‌سازی تاریخچه، کوکی‌ها و حافظهٔ موقت") {
            confirmClearBrowsingData()
        }

        page.addView(moreSectionTitle("درباره و به‌روزرسانی"))
        addMoreOption(page, "↑", "بررسی به‌روزرسانی", "بررسی نسخهٔ تازهٔ ARAZO") {
            checkForUpdates(showFeedback = true, force = true)
        }
        addMoreOption(page, "ⓘ", "دربارهٔ ARAZO", "نسخه، شناسه و اطلاعات برنامه") {
            showAboutDialog()
        }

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
        bottomBar.visibility = View.VISIBLE
        renderCurrentTab()
    }

    private fun moreSectionTitle(value: String): TextView = TextView(this).apply {
        text = value
        textSize = 13f
        typeface = Typeface.DEFAULT_BOLD
        gravity = Gravity.RIGHT or Gravity.CENTER_VERTICAL
        setTextColor(softText)
        setPadding(dp(3), dp(23), dp(3), dp(10))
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
            setPadding(dp(12), dp(10), dp(12), dp(10))
            background = rounded(panel, 16, border)
            isClickable = true
            isFocusable = true
            setOnClickListener {
                closeMorePage()
                action()
            }
        }
        item.addView(TextView(this).apply {
            text = symbol
            textSize = 20f
            gravity = Gravity.CENTER
            setTextColor(accentBright)
            background = rounded(panelRaised, 12, border)
        }, LinearLayout.LayoutParams(dp(42), dp(42)))
        val copy = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            setPadding(dp(11), 0, dp(3), 0)
        }
        copy.addView(TextView(this).apply {
            text = title
            textSize = 12.5f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(textColor)
            maxLines = 1
        })
        copy.addView(TextView(this).apply {
            text = description
            textSize = 9.5f
            setTextColor(mutedText)
            setPadding(0, dp(3), 0, 0)
            maxLines = 2
        })
        item.addView(copy, LinearLayout.LayoutParams(0, dp(44), 1f))
        item.addView(TextView(this).apply {
            text = "‹"
            textSize = 21f
            gravity = Gravity.CENTER
            setTextColor(mutedText)
        }, LinearLayout.LayoutParams(dp(22), dp(42)))
        container.addView(item, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = dp(8) })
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

    private fun showSettingsDialog() {
        val options = arrayOf(
            "موتور جست‌وجو: " + storage.searchEngine().displayName,
            "پاک‌کردن داده‌های مرور",
            "بررسی به‌روزرسانی",
            "دربارهٔ ARAZO"
        )
        AlertDialog.Builder(this).setTitle("تنظیمات ARAZO")
            .setItems(options) { _, which ->
                when (which) {
                    0 -> chooseSearchEngine()
                    1 -> confirmClearBrowsingData()
                    2 -> checkForUpdates(showFeedback = true, force = true)
                    3 -> showAboutDialog()
                }
            }.setNegativeButton("بستن", null).show()
    }

    private fun chooseSearchEngine() {
        val engines = BrowserSearchEngine.values()
        val names = engines.map { it.displayName }.toTypedArray()
        val selected = engines.indexOf(storage.searchEngine()).coerceAtLeast(0)
        AlertDialog.Builder(this).setTitle("موتور جست‌وجو")
            .setSingleChoiceItems(names, selected) { dialog, which ->
                storage.setSearchEngine(engines[which])
                dialog.dismiss()
                toast("موتور جست‌وجو تغییر کرد.")
            }.setNegativeButton("بستن", null).show()
    }

    private fun confirmClearBrowsingData() {
        AlertDialog.Builder(this)
            .setTitle("پاک‌کردن داده‌های مرور")
            .setMessage("تاریخچه، کوکی‌ها، حافظهٔ موقت صفحات و داده‌های سایت‌ها پاک می‌شوند. نشانک‌ها حفظ خواهند شد.")
            .setPositiveButton("پاک‌کردن") { _, _ -> clearBrowsingData() }
            .setNegativeButton("لغو", null).show()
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
        AlertDialog.Builder(this)
            .setTitle("دربارهٔ ARAZO")
            .setMessage(
                "ARAZO یک مرورگر وب سبک و فارسی برای اندروید است.\n\nنسخهٔ " +
                    BuildConfig.VERSION_NAME +
                    "\nحداقل Android 10\nموتور نمایش: Android System WebView"
            )
            .setPositiveButton("باشه", null).show()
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
        AlertDialog.Builder(this)
            .setTitle("دریافت فایل")
            .setMessage("فایل «" + filename + "» در پوشهٔ Downloads ذخیره شود؟")
            .setPositiveButton("دانلود") { _, _ ->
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
            }.setNegativeButton("لغو", null).show()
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
            alert.window?.setBackgroundDrawable(rounded(panel, 25, border))
            alert.window?.setLayout(
                (resources.displayMetrics.widthPixels - dp(36)).coerceAtLeast(dp(280)),
                WindowManager.LayoutParams.WRAP_CONTENT
            )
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
            alert.window?.setBackgroundDrawable(rounded(panel, 24, border))
            alert.window?.setLayout(
                (resources.displayMetrics.widthPixels - dp(40)).coerceAtLeast(dp(280)),
                WindowManager.LayoutParams.WRAP_CONTENT
            )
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
        private const val UPDATE_PREFS = "arazo_update_state"
        private const val LAST_UPDATE_CHECK = "last_update_check"
        private const val DEFERRED_UPDATE_VERSION = "deferred_update_version"
        private const val UPDATE_CHECK_INTERVAL_MS = 6L * 60L * 60L * 1000L
    }
}
