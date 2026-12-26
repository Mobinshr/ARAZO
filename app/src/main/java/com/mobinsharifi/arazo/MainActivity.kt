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
    private lateinit var contentFrame: FrameLayout
    private lateinit var addressInput: EditText
    private lateinit var progressBar: ProgressBar
    private lateinit var tabCountView: TextView
    private lateinit var bookmarkButton: TextView

    private val tabs = mutableListOf<BrowserTab>()
    private var currentTabId = -1L
    private var nextTabId = 1L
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

        val brandRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_LTR
            setPadding(dp(16), dp(9), dp(14), dp(8))
        }
        brandRow.addView(TextView(this).apply {
            text = "A"
            textSize = 20f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(accentBright, accent, Color.rgb(76, 61, 190))
            ).apply {
                cornerRadius = dp(14).toFloat()
                setStroke(dp(1), Color.argb(90, 205, 198, 255))
            }
            elevation = dp(3).toFloat()
        }, LinearLayout.LayoutParams(dp(40), dp(40)))
        val brandCopy = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_LTR
            setPadding(dp(11), 0, 0, 0)
        }
        brandCopy.addView(TextView(this).apply {
            text = "ARAZO"
            textSize = 17f
            typeface = Typeface.DEFAULT_BOLD
            letterSpacing = 0.10f
            setTextColor(textColor)
        })
        brandCopy.addView(TextView(this).apply {
            text = "مرورگر وب فارسی"
            textSize = 10f
            setTextColor(mutedText)
            setPadding(0, dp(1), 0, 0)
        })
        brandRow.addView(brandCopy, LinearLayout.LayoutParams(0, dp(42), 1f))
        brandRow.addView(actionText("↻", "بررسی به‌روزرسانی") {
            checkForUpdates(showFeedback = true)
        }.apply {
            textSize = 20f
            background = rounded(panelRaised, 14, border)
        }, LinearLayout.LayoutParams(dp(40), dp(40)).apply { rightMargin = dp(7) })
        brandRow.addView(actionText("⋮", "منوی مرورگر") {
            showBrowserMenu()
        }.apply {
            textSize = 21f
            background = rounded(panelRaised, 14, border)
        }, LinearLayout.LayoutParams(dp(40), dp(40)))
        root.addView(brandRow, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(58)
        ))

        val addressRow = LinearLayout(this).apply {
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
        val goButton = actionText("↗", "رفتن به نشانی") { submitAddress() }.apply {
            textSize = 22f
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(accentBright, accent)
            ).apply { cornerRadius = dp(17).toFloat() }
            setTextColor(Color.WHITE)
            elevation = dp(2).toFloat()
        }
        addressRow.addView(goButton, LinearLayout.LayoutParams(dp(52), dp(52)).apply {
            leftMargin = dp(9)
        })
        root.addView(addressRow)

        contentFrame = FrameLayout(this).apply {
            id = R.id.browser_content
            setBackgroundColor(this@MainActivity.background)
        }
        root.addView(contentFrame, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
        ))

        val bottomBar = LinearLayout(this).apply {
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
        val scroll = ScrollView(this).apply {
            isFillViewport = true
            clipToPadding = false
            overScrollMode = View.OVER_SCROLL_NEVER
        }
        val page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            setPadding(dp(18), dp(18), dp(18), dp(24))
        }
        val hero = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL or Gravity.RIGHT
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            setPadding(dp(22), dp(23), dp(22), dp(24))
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(Color.rgb(66, 57, 153), Color.rgb(37, 45, 99), Color.rgb(19, 28, 49))
            ).apply {
                cornerRadius = dp(25).toFloat()
                setStroke(dp(1), Color.rgb(69, 76, 133))
            }
            elevation = dp(3).toFloat()
        }
        hero.addView(TextView(this).apply {
            text = "مرورگر همراه تو"
            textSize = 11f
            gravity = Gravity.CENTER
            setTextColor(Color.rgb(225, 222, 255))
            setPadding(dp(11), dp(5), dp(11), dp(5))
            background = rounded(Color.argb(36, 255, 255, 255), 20)
        }, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT, dp(27)
        ).apply { bottomMargin = dp(14) })
        hero.addView(TextView(this).apply {
            text = "ARAZO"
            textSize = 29f
            letterSpacing = 0.12f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.RIGHT
            setTextColor(Color.WHITE)
        })
        hero.addView(TextView(this).apply {
            text = "دنیای وب، در دسترس تو"
            textSize = 18f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.RIGHT
            setTextColor(Color.rgb(236, 235, 255))
            setPadding(0, dp(7), 0, 0)
        })
        hero.addView(TextView(this).apply {
            text = "جست‌وجو کن، بخوان و چیزهای تازه کشف کن."
            textSize = 12f
            gravity = Gravity.RIGHT
            setTextColor(Color.rgb(194, 198, 230))
            setPadding(0, dp(8), 0, 0)
        })
        page.addView(hero, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ))

        page.addView(sectionTitle("دسترسی سریع"))
        val quickSites = listOf(
            Triple("G", "Google", "https://www.google.com"),
            Triple("Y", "YouTube", "https://m.youtube.com"),
            Triple("W", "Wikipedia", "https://fa.wikipedia.org"),
            Triple("A", "Aparat", "https://www.aparat.com")
        )
        quickSites.chunked(2).forEach { rowItems ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutDirection = View.LAYOUT_DIRECTION_LTR
            }
            rowItems.forEach { site ->
                row.addView(siteCard(site.first, site.second) { loadUrl(site.third) },
                    LinearLayout.LayoutParams(0, dp(86), 1f).apply {
                        rightMargin = dp(5)
                        leftMargin = dp(5)
                        bottomMargin = dp(9)
                    })
            }
            if (rowItems.size == 1) row.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f))
            page.addView(row)
        }

        val quickActions = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
        }
        quickActions.addView(pill("☆  نشانک‌ها") {
            showEntries(storage.bookmarks(), "نشانک‌ها", true)
        }, LinearLayout.LayoutParams(0, dp(48), 1f).apply { leftMargin = dp(5) })
        quickActions.addView(pill("◷  تاریخچه") {
            showEntries(storage.history(), "تاریخچه", false)
        }, LinearLayout.LayoutParams(0, dp(48), 1f).apply { rightMargin = dp(5) })
        page.addView(quickActions, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(48)
        ))

        val bookmarks = storage.bookmarks().take(5)
        if (bookmarks.isNotEmpty()) {
            page.addView(sectionTitle("نشانک‌های اخیر"))
            bookmarks.forEach { entry ->
                page.addView(entryRow(entry) { loadUrl(entry.url) })
            }
        }
        page.addView(TextView(this).apply {
            text = "ARAZO  ·  همراه تو در وب"
            textSize = 10f
            gravity = Gravity.CENTER
            setTextColor(mutedText)
            setPadding(0, dp(27), 0, dp(6))
        })
        scroll.addView(page)
        return scroll
    }

    private fun sectionTitle(value: String): TextView = TextView(this).apply {
        text = value
        textSize = 14f
        typeface = Typeface.DEFAULT_BOLD
        gravity = Gravity.RIGHT or Gravity.CENTER_VERTICAL
        setTextColor(softText)
        setPadding(dp(3), dp(23), dp(3), dp(11))
    }

    private fun siteCard(symbol: String, name: String, action: () -> Unit): View {
        val tones = when (name) {
            "Google" -> intArrayOf(Color.rgb(66, 133, 244), Color.rgb(41, 91, 190))
            "YouTube" -> intArrayOf(Color.rgb(255, 78, 78), Color.rgb(190, 38, 58))
            "Wikipedia" -> intArrayOf(Color.rgb(95, 111, 130), Color.rgb(52, 65, 83))
            else -> intArrayOf(Color.rgb(37, 180, 151), Color.rgb(23, 120, 115))
        }
        val subtitle = when (name) {
            "Google" -> "google.com"
            "YouTube" -> "youtube.com"
            "Wikipedia" -> "fa.wikipedia.org"
            else -> "aparat.com"
        }
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            setPadding(dp(13), dp(10), dp(13), dp(10))
            background = rounded(panel, 18, border)
            isClickable = true
            isFocusable = true
            elevation = dp(1).toFloat()
            setOnClickListener { action() }
        }
        card.addView(TextView(this).apply {
            text = symbol
            textSize = 17f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR, tones
            ).apply { cornerRadius = dp(13).toFloat() }
        }, LinearLayout.LayoutParams(dp(40), dp(40)))
        val siteCopy = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_LTR
            setPadding(dp(10), 0, 0, 0)
        }
        siteCopy.addView(TextView(this).apply {
            text = name
            textSize = 13f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(textColor)
            maxLines = 1
        })
        siteCopy.addView(TextView(this).apply {
            text = subtitle
            textSize = 9.5f
            setTextColor(mutedText)
            setPadding(0, dp(3), 0, 0)
            maxLines = 1
        })
        card.addView(siteCopy, LinearLayout.LayoutParams(0, dp(42), 1f))
        return card
    }

    private fun pill(label: String, action: () -> Unit): TextView =
        TextView(this).apply {
            text = label
            textSize = 12f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setTextColor(softText)
            background = rounded(panelRaised, 16, border)
            isClickable = true
            isFocusable = true
            setOnClickListener { action() }
        }

    private fun entryRow(entry: BrowserEntry, action: () -> Unit): View {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            setPadding(dp(14), dp(12), dp(14), dp(12))
            background = rounded(panel, 16, border)
            isClickable = true
            isFocusable = true
            setOnClickListener { action() }
        }
        row.addView(TextView(this).apply {
            text = entry.title
            textSize = 13f
            setTextColor(textColor)
            maxLines = 1
        })
        row.addView(TextView(this).apply {
            text = entry.url
            textSize = 10f
            setTextColor(mutedText)
            maxLines = 1
            setPadding(0, dp(4), 0, 0)
        })
        row.layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = dp(7) }
        return row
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

    private fun showBrowserMenu() {
        val options = arrayOf(
            "تب جدید",
            "نشانک‌ها",
            "تاریخچه",
            "نمایش دسکتاپ",
            "بارگذاری مجدد",
            "تنظیمات",
            "بررسی به‌روزرسانی",
            "دربارهٔ ARAZO"
        )
        AlertDialog.Builder(this).setItems(options) { _, which ->
            when (which) {
                0 -> createTab(showHome = true)
                1 -> showEntries(storage.bookmarks(), "نشانک‌ها", true)
                2 -> showEntries(storage.history(), "تاریخچه", false)
                3 -> toggleDesktopMode()
                4 -> currentTab()?.let { if (!it.isHome) it.webView.reload() else showHome() }
                5 -> showSettingsDialog()
                6 -> checkForUpdates(showFeedback = true)
                7 -> showAboutDialog()
            }
        }.show()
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
            setPadding(dp(20), dp(8), dp(20), dp(6))
        }
        content.addView(TextView(this).apply {
            text = "نسخهٔ نصب‌شده: " + BuildConfig.VERSION_NAME
            textSize = 12f
            setTextColor(mutedText)
        })
        content.addView(TextView(this).apply {
            text = "نسخهٔ جدید: " + update.version
            textSize = 17f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(accentBright)
            setPadding(0, dp(6), 0, dp(12))
        })
        content.addView(TextView(this).apply {
            text = "تغییرات این نسخه"
            textSize = 12f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(softText)
            setPadding(0, 0, 0, dp(6))
        })
        val notes = ScrollView(this).apply {
            addView(TextView(this@MainActivity).apply {
                text = update.notes
                textSize = 13f
                setTextColor(textColor)
                textDirection = View.TEXT_DIRECTION_FIRST_STRONG
                gravity = Gravity.RIGHT
                setLineSpacing(dp(3).toFloat(), 1f)
            })
        }
        content.addView(notes, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(190)
        ))
        val alert = AlertDialog.Builder(this)
            .setTitle("به‌روزرسانی ARAZO")
            .setView(content)
            .setPositiveButton("دانلود و نصب", null)
            .setNegativeButton("بعداً", null)
            .create()
        alert.setOnShowListener {
            alert.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                alert.dismiss()
                downloadAndInstallUpdate(update)
            }
            alert.getButton(AlertDialog.BUTTON_NEGATIVE).setOnClickListener {
                getSharedPreferences(UPDATE_PREFS, MODE_PRIVATE).edit()
                    .putString(DEFERRED_UPDATE_VERSION, update.version).apply()
                alert.dismiss()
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
            setPadding(dp(20), dp(10), dp(20), dp(10))
        }
        updateProgressLabel = TextView(this).apply {
            text = "در حال دریافت نسخهٔ " + update.version + "…"
            textSize = 12f
            setTextColor(softText)
        }
        layout.addView(updateProgressLabel)
        updateProgressBar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            isIndeterminate = true
            progressTintList = ColorStateList.valueOf(successGreen)
            progressBackgroundTintList = ColorStateList.valueOf(border)
        }
        layout.addView(updateProgressBar, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(7)
        ).apply { topMargin = dp(14) })
        val alert = AlertDialog.Builder(this).setTitle("به‌روزرسانی")
            .setView(layout).setNegativeButton("لغو دانلود", null).create()
        alert.setCancelable(false)
        alert.setOnShowListener {
            alert.getButton(AlertDialog.BUTTON_NEGATIVE).setOnClickListener {
                updateCancellation.cancel()
                alert.getButton(AlertDialog.BUTTON_NEGATIVE).isEnabled = false
                updateProgressLabel?.text = "در حال لغو دانلود…"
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
