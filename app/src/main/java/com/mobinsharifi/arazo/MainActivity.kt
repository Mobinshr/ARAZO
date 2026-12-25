package com.mobinsharifi.arazo

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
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
import java.util.concurrent.Executors

class MainActivity : Activity() {
    private lateinit var settingsStore: SettingsStore
    private lateinit var messageContainer: LinearLayout
    private lateinit var chatScroll: ScrollView
    private lateinit var messageInput: EditText
    private lateinit var sendButton: TextView
    private lateinit var footerText: TextView

    private val chatHistory = mutableListOf<ChatMessage>()
    private val networkExecutor = Executors.newSingleThreadExecutor()
    private val updateExecutor = Executors.newSingleThreadExecutor()
    private var isSending = false
    private var updateBusy = false
    private var updateCancelRequested = false
    private var pendingInstallAfterPermission = false
    private var downloadedUpdateApk: File? = null
    private var updateProgressDialog: AlertDialog? = null
    private var updateProgressBar: ProgressBar? = null
    private var updateProgressLabel: TextView? = null
    private val updateCheckHandler = Handler(Looper.getMainLooper())
    private val updateCheckRunnable = object : Runnable {
        override fun run() {
            maybeCheckForUpdates()
            updateCheckHandler.postDelayed(this, UPDATE_CHECK_INTERVAL_MS)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        settingsStore = SettingsStore(this)
        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = Color.TRANSPARENT
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = false
            isAppearanceLightNavigationBars = false
        }
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        val screen = createScreen()
        setContentView(screen)
        applyWindowInsets(screen)
        renderWelcome()
        refreshFooter()
        cleanupStaleUpdateFiles()
        window.decorView.post {
            maybeCheckForUpdates()
            updateCheckHandler.postDelayed(updateCheckRunnable, UPDATE_CHECK_INTERVAL_MS)
        }
    }

    private fun applyWindowInsets(root: View) {
        val baseLeft = root.paddingLeft
        val baseTop = root.paddingTop
        val baseRight = root.paddingRight
        val baseBottom = root.paddingBottom

        ViewCompat.setOnApplyWindowInsetsListener(root) { view, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            val displayCutout = insets.getInsets(WindowInsetsCompat.Type.displayCutout())
            val ime = insets.getInsets(WindowInsetsCompat.Type.ime())

            view.setPadding(
                baseLeft + maxOf(systemBars.left, displayCutout.left),
                baseTop + maxOf(systemBars.top, displayCutout.top),
                baseRight + maxOf(systemBars.right, displayCutout.right),
                baseBottom + maxOf(systemBars.bottom, displayCutout.bottom, ime.bottom)
            )
            insets
        }
        ViewCompat.requestApplyInsets(root)
    }

    private fun createScreen(): View {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            setPadding(dp(18), dp(12), dp(18), dp(10))
            setBackgroundColor(COLOR_BACKGROUND)
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
        }

        val logo = TextView(this).apply {
            text = "A"
            textSize = 23f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            typeface = Typeface.create("sans-serif", Typeface.BOLD)
            background = rounded(COLOR_ACCENT, 16f)
        }
        header.addView(logo, LinearLayout.LayoutParams(dp(48), dp(48)))

        val brand = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(11), 0, 0, 0)
        }
        brand.addView(TextView(this).apply {
            text = "ARAZO"
            textSize = 19f
            setTextColor(COLOR_TEXT)
            typeface = Typeface.create("sans-serif", Typeface.BOLD)
            letterSpacing = 0.08f
        })
        brand.addView(TextView(this).apply {
            text = "PERSONAL AI ASSISTANT"
            textSize = 9f
            setTextColor(COLOR_MUTED)
            letterSpacing = 0.12f
        })
        header.addView(brand, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))

        header.addView(actionButton("＋", "گفتگوی تازه") { startNewConversation() },
            LinearLayout.LayoutParams(dp(42), dp(42)).apply { marginEnd = dp(7) })
        header.addView(actionButton("⚙", "تنظیمات اتصال") { showSettingsDialog() },
            LinearLayout.LayoutParams(dp(42), dp(42)).apply { marginEnd = dp(7) })
        header.addView(actionButton("↻", "بررسی به‌روزرسانی") {
            checkForUpdates(showFeedback = true)
        }, LinearLayout.LayoutParams(dp(42), dp(42)))

        root.addView(header, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            dp(58)
        ))

        val divider = View(this).apply { setBackgroundColor(COLOR_DIVIDER) }
        root.addView(divider, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            dp(1)
        ).apply {
            topMargin = dp(8)
            bottomMargin = dp(8)
        })

        chatScroll = ScrollView(this).apply {
            isFillViewport = true
            clipToPadding = false
            overScrollMode = View.OVER_SCROLL_IF_CONTENT_SCROLLS
        }
        messageContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_LTR
            setPadding(dp(2), dp(12), dp(2), dp(18))
        }
        chatScroll.addView(messageContainer, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.WRAP_CONTENT
        ))
        root.addView(chatScroll, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            0,
            1f
        ))

        val composer = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            background = rounded(COLOR_PANEL, 20f, COLOR_DIVIDER)
            setPadding(dp(10), dp(7), dp(8), dp(7))
        }

        messageInput = EditText(this).apply {
            hint = "پیامت رو اینجا بنویس..."
            setHintTextColor(COLOR_HINT)
            setTextColor(COLOR_TEXT)
            textSize = 15f
            background = null
            setPadding(dp(8), dp(8), dp(8), dp(8))
            minLines = 1
            maxLines = 4
            gravity = Gravity.CENTER_VERTICAL or Gravity.RIGHT
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            textDirection = View.TEXT_DIRECTION_FIRST_STRONG
            inputType = InputType.TYPE_CLASS_TEXT or
                InputType.TYPE_TEXT_FLAG_MULTI_LINE or
                InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            imeOptions = EditorInfo.IME_ACTION_SEND or EditorInfo.IME_FLAG_NO_EXTRACT_UI
            setOnEditorActionListener { _, actionId, _ ->
                if (actionId == EditorInfo.IME_ACTION_SEND) {
                    sendMessage()
                    true
                } else {
                    false
                }
            }
        }
        composer.addView(messageInput, LinearLayout.LayoutParams(
            0,
            LinearLayout.LayoutParams.WRAP_CONTENT,
            1f
        ))

        sendButton = TextView(this).apply {
            text = "➤"
            textSize = 21f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            typeface = Typeface.DEFAULT_BOLD
            background = rounded(COLOR_ACCENT, 16f)
            isClickable = true
            isFocusable = true
            contentDescription = "ارسال پیام"
            setOnClickListener { sendMessage() }
        }
        composer.addView(sendButton, LinearLayout.LayoutParams(dp(46), dp(46)))
        root.addView(composer, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ))

        footerText = TextView(this).apply {
            textSize = 10f
            setTextColor(COLOR_MUTED)
            gravity = Gravity.CENTER
            setPadding(0, dp(8), 0, 0)
            textDirection = View.TEXT_DIRECTION_FIRST_STRONG
        }
        root.addView(footerText, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ))

        return root
    }

    private fun renderWelcome() {
        messageContainer.removeAllViews()

        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            setPadding(dp(20), dp(34), dp(20), dp(28))
        }

        val mark = TextView(this).apply {
            text = "A"
            textSize = 40f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            typeface = Typeface.create("sans-serif", Typeface.BOLD)
            background = rounded(COLOR_ACCENT, 26f)
        }
        panel.addView(mark, LinearLayout.LayoutParams(dp(82), dp(82)).apply {
            bottomMargin = dp(24)
        })

        panel.addView(TextView(this).apply {
            text = "سلام، من ARAZO هستم."
            textSize = 22f
            setTextColor(COLOR_TEXT)
            typeface = Typeface.create("sans-serif", Typeface.BOLD)
            gravity = Gravity.CENTER
        }, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = dp(10) })

        panel.addView(TextView(this).apply {
            text = "دستیار هوشمند شخصی تو برای پرسیدن، نوشتن و فکر کردن."
            textSize = 14f
            setTextColor(COLOR_MUTED)
            gravity = Gravity.CENTER
            textDirection = View.TEXT_DIRECTION_RTL
        }, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = dp(22) })

        val pill = TextView(this).apply {
            text = "●   آماده‌ام؛ اولین پیامت رو بفرست"
            textSize = 12f
            setTextColor(COLOR_SOFT)
            gravity = Gravity.CENTER
            setPadding(dp(14), dp(10), dp(14), dp(10))
            background = rounded(COLOR_PANEL, 24f, COLOR_DIVIDER)
        }
        panel.addView(pill, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ))

        messageContainer.addView(panel, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ))
    }

    private fun addMessage(message: ChatMessage) {
        val bubble = TextView(this).apply {
            text = message.content
            textSize = 15f
            setTextColor(if (message.role == "user") Color.WHITE else COLOR_TEXT)
            setPadding(dp(15), dp(11), dp(15), dp(11))
            background = rounded(
                if (message.role == "user") COLOR_USER_BUBBLE else COLOR_ASSISTANT_BUBBLE,
                18f
            )
            textDirection = View.TEXT_DIRECTION_FIRST_STRONG
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            maxWidth = resources.displayMetrics.widthPixels - dp(76)
            setLineSpacing(dp(2).toFloat(), 1f)
        }

        val params = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        )
        params.gravity = if (message.role == "user") Gravity.RIGHT else Gravity.LEFT
        params.bottomMargin = dp(12)
        messageContainer.addView(bubble, params)
        scrollToBottom()
    }

    private fun sendMessage() {
        if (isSending) return
        val userText = messageInput.text?.toString()?.trim().orEmpty()
        if (userText.isBlank()) return

        val settings = settingsStore.load()
        if (settings.apiKey.isBlank()) {
            showSettingsDialog()
            Toast.makeText(this, "اول تنظیمات اتصال را کامل کن.", Toast.LENGTH_SHORT).show()
            return
        }

        if (chatHistory.isEmpty()) messageContainer.removeAllViews()
        val userMessage = ChatMessage("user", userText)
        chatHistory.add(userMessage)
        addMessage(userMessage)
        messageInput.setText("")

        isSending = true
        sendButton.isEnabled = false
        sendButton.alpha = 0.55f

        val waiting = TextView(this).apply {
            text = "ARAZO در حال فکر کردنه..."
            textSize = 12f
            setTextColor(COLOR_MUTED)
            setPadding(dp(12), dp(8), dp(12), dp(8))
        }
        val waitingParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply {
            gravity = Gravity.LEFT
            bottomMargin = dp(10)
        }
        messageContainer.addView(waiting, waitingParams)
        scrollToBottom()

        val requestMessages = chatHistory.takeLast(MAX_CONTEXT_MESSAGES).toList()
        networkExecutor.execute {
            try {
                val answer = ApiClient(settings).send(requestMessages)
                runOnUiThread {
                    messageContainer.removeView(waiting)
                    val assistantMessage = ChatMessage("assistant", answer)
                    chatHistory.add(assistantMessage)
                    addMessage(assistantMessage)
                    finishSending()
                }
            } catch (error: Exception) {
                runOnUiThread {
                    messageContainer.removeView(waiting)
                    val errorText = error.localizedMessage
                        ?.takeIf { it.isNotBlank() }
                        ?: "اتصال برقرار نشد. اینترنت و تنظیمات API را بررسی کن."
                    addMessage(ChatMessage("assistant", "مشکلی پیش اومد:\n" + errorText))
                    finishSending()
                }
            }
        }
    }

    private fun finishSending() {
        isSending = false
        sendButton.isEnabled = true
        sendButton.alpha = 1f
        refreshFooter()
    }

    private fun startNewConversation() {
        if (isSending) {
            Toast.makeText(this, "صبر کن پاسخ فعلی کامل بشه.", Toast.LENGTH_SHORT).show()
            return
        }
        chatHistory.clear()
        renderWelcome()
        refreshFooter()
    }

    private fun showSettingsDialog() {
        val current = settingsStore.load()
        val form = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            setPadding(dp(20), dp(8), dp(20), dp(8))
        }

        form.addView(fieldLabel("آدرس API"))
        val endpointInput = createField(current.endpoint, "https://...", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI)
        form.addView(endpointInput, fieldLayout())

        form.addView(fieldLabel("نام مدل"))
        val modelInput = createField(current.model, "model-name", InputType.TYPE_CLASS_TEXT)
        form.addView(modelInput, fieldLayout())

        form.addView(fieldLabel("API Key یا رمز دسترسی Worker"))
        val keyInput = createField(current.apiKey, "کلید اتصال", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD)
        form.addView(keyInput, fieldLayout())

        form.addView(fieldLabel("توکن فقط‌خواندنی GitHub برای به‌روزرسانی داخلی"))
        val githubTokenInput = createField(
            current.githubReadToken,
            "github_pat_...",
            InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        )
        form.addView(githubTokenInput, fieldLayout())

        val githubTokenHelp = TextView(this).apply {
            text = "برای ساخت توکن محدود ARAZO راهنما را باز کن · فقط Contents: Read-only"
            textSize = 11f
            setTextColor(COLOR_ACCENT)
            setPadding(0, dp(7), 0, dp(2))
            textDirection = View.TEXT_DIRECTION_RTL
            isClickable = true
            isFocusable = true
            setOnClickListener { showGitHubTokenHelp() }
        }
        form.addView(githubTokenHelp)

        val clearGithubToken = TextView(this).apply {
            text = "حذف توکن به‌روزرسانی ذخیره‌شده"
            textSize = 11f
            setTextColor(COLOR_MUTED)
            setPadding(0, dp(5), 0, 0)
            isClickable = true
            isFocusable = true
            setOnClickListener {
                settingsStore.clearGithubReadToken()
                githubTokenInput.setText("")
                Toast.makeText(this@MainActivity, "توکن GitHub حذف شد.", Toast.LENGTH_SHORT).show()
            }
        }
        form.addView(clearGithubToken)

        form.addView(TextView(this).apply {
            text = "کلید API و توکن GitHub به کمک Android Keystore روی همین دستگاه رمزنگاری می‌شوند و داخل APK یا مخزن قرار نمی‌گیرند."
            textSize = 11f
            setTextColor(COLOR_MUTED)
            setPadding(0, dp(8), 0, 0)
            textDirection = View.TEXT_DIRECTION_RTL
        })

        val dialog = AlertDialog.Builder(this)
            .setTitle("تنظیمات اتصال")
            .setView(form)
            .setPositiveButton("ذخیره", null)
            .setNeutralButton("حذف کلید", null)
            .setNegativeButton("بستن", null)
            .create()

        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val endpoint = endpointInput.text.toString().trim()
                val model = modelInput.text.toString().trim()
                val apiKey = keyInput.text.toString().trim()
                val githubReadToken = githubTokenInput.text.toString().trim()

                if (!endpoint.startsWith("https://", ignoreCase = true)) {
                    endpointInput.error = "آدرس باید HTTPS باشد."
                    return@setOnClickListener
                }
                if (model.isBlank()) {
                    modelInput.error = "نام مدل را وارد کن."
                    return@setOnClickListener
                }
                if (apiKey.isBlank() && githubReadToken.isBlank()) {
                    keyInput.error = "برای ذخیره، حداقل API Key یا توکن GitHub را وارد کن."
                    return@setOnClickListener
                }

                settingsStore.save(endpoint, model, apiKey, githubReadToken)
                dialog.dismiss()
                refreshFooter()
                Toast.makeText(this, "تنظیمات ذخیره شد.", Toast.LENGTH_SHORT).show()
            }

            dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener {
                settingsStore.clearApiKey()
                keyInput.setText("")
                Toast.makeText(this, "کلید اتصال حذف شد.", Toast.LENGTH_SHORT).show()
                refreshFooter()
            }
        }
        dialog.show()
    }


    private fun showGitHubTokenHelp() {
        AlertDialog.Builder(this)
            .setTitle("فعال‌سازی به‌روزرسانی داخلی")
            .setMessage(
                "مخزن ARAZO خصوصی است؛ برای دریافت نسخه‌های جدید، یک توکن Fine-grained فقط‌خواندنی بساز.\n\n" +
                    "۱. در GitHub گزینهٔ Generate new token (fine-grained) را بزن.\n" +
                    "۲. Repository access را روی Only select repositories و فقط Mobinshr/ARAZO بگذار.\n" +
                    "۳. در Repository permissions، گزینهٔ Contents را روی Read-only قرار بده.\n" +
                    "۴. توکن ساخته‌شده را در همین تنظیمات وارد و ذخیره کن.\n\n" +
                    "توکن فقط روی این دستگاه و با Android Keystore رمزنگاری می‌شود. آن را در چت یا مخزن قرار نده."
            )
            .setPositiveButton("ساخت توکن در GitHub") { _, _ ->
                startActivity(
                    Intent(
                        Intent.ACTION_VIEW,
                        Uri.parse("https://github.com/settings/personal-access-tokens/new")
                    )
                )
            }
            .setNegativeButton("بستن", null)
            .show()
    }

    private fun checkForUpdates(showFeedback: Boolean, automatic: Boolean = false) {
        if (updateBusy) return
        val token = settingsStore.load().githubReadToken
        if (token.isBlank()) {
            if (showFeedback) showGitHubTokenHelp()
            return
        }

        updateBusy = true
        updateExecutor.execute {
            try {
                val update = UpdateManager.checkForUpdate(applicationContext, token)
                runOnUiThread {
                    updateBusy = false
                    if (isFinishing || isDestroyed) return@runOnUiThread

                    getSharedPreferences(UPDATE_PREFS, MODE_PRIVATE).edit()
                        .putLong(LAST_UPDATE_CHECK, System.currentTimeMillis())
                        .apply()

                    if (update == null) {
                        if (showFeedback) {
                            Toast.makeText(
                                this,
                                "ARAZO به‌روز است؛ نسخهٔ جدیدتری برای این نصب پیدا نشد.",
                                Toast.LENGTH_LONG
                            ).show()
                        }
                        return@runOnUiThread
                    }

                    val deferredVersion = getSharedPreferences(UPDATE_PREFS, MODE_PRIVATE)
                        .getString(DEFERRED_UPDATE_VERSION, null)
                    if (automatic && deferredVersion == update.version) {
                        return@runOnUiThread
                    }
                    showUpdateAvailableDialog(update)
                }
            } catch (error: Exception) {
                runOnUiThread {
                    updateBusy = false
                    if (isFinishing || isDestroyed || !showFeedback) return@runOnUiThread
                    Toast.makeText(
                        this,
                        error.localizedMessage ?: "بررسی به‌روزرسانی ناموفق بود.",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        }
    }

    private fun showUpdateAvailableDialog(update: AppUpdate) {
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            setPadding(dp(20), dp(8), dp(20), dp(4))
        }

        content.addView(TextView(this).apply {
            text = "نسخهٔ نصب‌شده: " + installedVersionName()
            textSize = 12f
            setTextColor(COLOR_MUTED)
        })
        content.addView(TextView(this).apply {
            text = "نسخهٔ جدید: " + update.version
            textSize = 15f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(COLOR_ACCENT)
            setPadding(0, dp(5), 0, dp(12))
        })
        content.addView(TextView(this).apply {
            text = "تغییرات این نسخه"
            textSize = 12f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(COLOR_SOFT)
            setPadding(0, 0, 0, dp(7))
        })

        val notes = TextView(this).apply {
            text = update.notes
            textSize = 13f
            setTextColor(COLOR_TEXT)
            textDirection = View.TEXT_DIRECTION_FIRST_STRONG
            gravity = Gravity.RIGHT
            setLineSpacing(dp(3).toFloat(), 1f)
        }
        val notesScroll = ScrollView(this).apply {
            isFillViewport = false
            addView(notes)
        }
        content.addView(notesScroll, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            dp(190)
        ))

        val dialog = AlertDialog.Builder(this)
            .setTitle("به‌روزرسانی ARAZO")
            .setView(content)
            .setPositiveButton("دانلود و نصب", null)
            .setNegativeButton("بعداً", null)
            .create()

        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                dialog.dismiss()
                downloadAndInstallUpdate(update)
            }
            dialog.getButton(AlertDialog.BUTTON_NEGATIVE).setOnClickListener {
                getSharedPreferences(UPDATE_PREFS, MODE_PRIVATE).edit()
                    .putString(DEFERRED_UPDATE_VERSION, update.version)
                    .apply()
                dialog.dismiss()
            }
        }
        dialog.show()
    }

    private fun downloadAndInstallUpdate(update: AppUpdate) {
        if (updateBusy) return
        val token = settingsStore.load().githubReadToken
        if (token.isBlank()) {
            showGitHubTokenHelp()
            return
        }

        updateBusy = true
        updateCancelRequested = false
        showUpdateDownloadProgress(update)

        val destination = File(
            File(cacheDir, UpdateCleanupReceiver.UPDATE_DIRECTORY),
            UpdateCleanupReceiver.UPDATE_FILE_PREFIX + update.version + ".apk"
        )

        updateExecutor.execute {
            try {
                val apk = UpdateManager.downloadVerified(
                    update = update,
                    token = token,
                    destination = destination,
                    onProgress = { value ->
                        runOnUiThread { updateDownloadProgress(value) }
                    },
                    isCancelled = { updateCancelRequested }
                )
                runOnUiThread {
                    updateBusy = false
                    updateProgressDialog?.dismiss()
                    updateProgressDialog = null
                    downloadedUpdateApk = apk
                    getSharedPreferences(UPDATE_PREFS, MODE_PRIVATE).edit()
                        .remove(DEFERRED_UPDATE_VERSION)
                        .apply()
                    installDownloadedUpdate()
                }
            } catch (error: Exception) {
                runOnUiThread {
                    updateBusy = false
                    updateProgressDialog?.dismiss()
                    updateProgressDialog = null
                    if (isFinishing || isDestroyed) return@runOnUiThread
                    Toast.makeText(
                        this,
                        error.localizedMessage ?: "دانلود یا بررسی APK ناموفق بود.",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        }
    }

    private fun showUpdateDownloadProgress(update: AppUpdate) {
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            setPadding(dp(22), dp(12), dp(22), dp(10))
        }

        updateProgressLabel = TextView(this).apply {
            text = "در حال دریافت نسخهٔ " + update.version + "…"
            textSize = 12f
            setTextColor(COLOR_SOFT)
        }
        layout.addView(updateProgressLabel)

        updateProgressBar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            progress = 0
            isIndeterminate = true
            progressTintList = ColorStateList.valueOf(COLOR_ACCENT)
            progressBackgroundTintList = ColorStateList.valueOf(COLOR_DIVIDER)
        }
        layout.addView(updateProgressBar, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            dp(7)
        ).apply { topMargin = dp(14) })

        val dialog = AlertDialog.Builder(this)
            .setTitle("دانلود به‌روزرسانی")
            .setView(layout)
            .setNegativeButton("لغو دانلود", null)
            .create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_NEGATIVE).setOnClickListener {
                updateCancelRequested = true
                updateProgressLabel?.text = "در حال لغو دانلود…"
                dialog.getButton(AlertDialog.BUTTON_NEGATIVE).isEnabled = false
            }
        }
        dialog.setCancelable(false)
        updateProgressDialog = dialog
        dialog.show()
    }

    private fun updateDownloadProgress(value: Float) {
        val progress = (value * 100f).toInt().coerceIn(0, 100)
        updateProgressBar?.isIndeterminate = false
        updateProgressBar?.progress = progress
        updateProgressLabel?.text = if (progress >= 100) {
            "دانلود کامل شد؛ در حال بررسی فایل…"
        } else {
            "در حال دریافت فایل… " + progress + "٪"
        }
    }

    private fun installDownloadedUpdate() {
        val apk = downloadedUpdateApk
        if (apk == null || !apk.exists()) {
            Toast.makeText(this, "فایل به‌روزرسانی پیدا نشد؛ دوباره بررسی کن.", Toast.LENGTH_LONG).show()
            return
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            !packageManager.canRequestPackageInstalls()
        ) {
            pendingInstallAfterPermission = true
            Toast.makeText(
                this,
                "برای نصب، اجازهٔ نصب برنامه از ARAZO را فعال کن.",
                Toast.LENGTH_LONG
            ).show()
            startActivity(
                Intent(
                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:" + packageName)
                )
            )
            return
        }

        try {
            val apkUri = FileProvider.getUriForFile(
                this,
                packageName + ".updates",
                apk
            )
            val installIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(apkUri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            startActivity(installIntent)
            pendingInstallAfterPermission = false
        } catch (error: Exception) {
            Toast.makeText(
                this,
                "باز کردن نصب‌کنندهٔ اندروید ناموفق بود: " + (error.localizedMessage ?: "خطا"),
                Toast.LENGTH_LONG
            ).show()
        }
    }

    private fun installedVersionName(): String {
        @Suppress("DEPRECATION")
        return packageManager.getPackageInfo(packageName, 0).versionName ?: "نامشخص"
    }

    private fun cleanupStaleUpdateFiles() {
        val directory = File(cacheDir, UpdateCleanupReceiver.UPDATE_DIRECTORY)
        val expiry = System.currentTimeMillis() - 7L * 24L * 60L * 60L * 1000L
        directory.listFiles()?.forEach { file ->
            if (file.name.endsWith(".partial") ||
                (file.name.startsWith(UpdateCleanupReceiver.UPDATE_FILE_PREFIX) &&
                    file.lastModified() < expiry)
            ) {
                file.delete()
            }
        }
    }

    private fun maybeCheckForUpdates() {
        val token = settingsStore.load().githubReadToken
        if (token.isBlank()) return
        val preferences = getSharedPreferences(UPDATE_PREFS, MODE_PRIVATE)
        val lastCheck = preferences.getLong(LAST_UPDATE_CHECK, 0L)
        if (System.currentTimeMillis() - lastCheck >= UPDATE_CHECK_INTERVAL_MS) {
            checkForUpdates(showFeedback = false, automatic = true)
        }
    }

    override fun onResume() {
        super.onResume()
        if (pendingInstallAfterPermission &&
            (Build.VERSION.SDK_INT < Build.VERSION_CODES.O ||
                packageManager.canRequestPackageInstalls())
        ) {
            installDownloadedUpdate()
        }
    }

    private fun createField(value: String, hintText: String, type: Int): EditText {
        return EditText(this).apply {
            setText(value)
            hint = hintText
            inputType = type
            setTextColor(COLOR_TEXT)
            setHintTextColor(COLOR_HINT)
            textSize = 13f
            setSingleLine(true)
            layoutDirection = View.LAYOUT_DIRECTION_LTR
            gravity = Gravity.CENTER_VERTICAL or Gravity.LEFT
            setPadding(dp(12), dp(10), dp(12), dp(10))
            background = rounded(COLOR_PANEL, 12f, COLOR_DIVIDER)
        }
    }

    private fun fieldLabel(value: String): TextView {
        return TextView(this).apply {
            text = value
            textSize = 12f
            setTextColor(COLOR_SOFT)
            setPadding(0, dp(10), 0, dp(6))
        }
    }

    private fun fieldLayout(): LinearLayout.LayoutParams {
        return LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            dp(48)
        )
    }

    private fun actionButton(symbol: String, description: String, action: () -> Unit): TextView {
        return TextView(this).apply {
            text = symbol
            textSize = 21f
            gravity = Gravity.CENTER
            contentDescription = description
            setTextColor(COLOR_SOFT)
            background = rounded(COLOR_PANEL, 14f, COLOR_DIVIDER)
            isClickable = true
            isFocusable = true
            setOnClickListener { action() }
        }
    }

    private fun refreshFooter() {
        val hasKey = settingsStore.load().apiKey.isNotBlank()
        footerText.text = if (hasKey) {
            "🔒 کلید اتصال روی همین دستگاه رمزنگاری شده نگهداری می‌شود"
        } else {
            "برای شروع، از تنظیمات یک API Key یا رمز Worker وارد کن"
        }
    }

    private fun scrollToBottom() {
        chatScroll.post { chatScroll.fullScroll(View.FOCUS_DOWN) }
    }

    private fun rounded(color: Int, radiusDp: Float, strokeColor: Int? = null): GradientDrawable {
        return GradientDrawable().apply {
            setColor(color)
            cornerRadius = dp(radiusDp.toInt()).toFloat()
            if (strokeColor != null) setStroke(dp(1), strokeColor)
        }
    }

    private fun dp(value: Int): Int {
        return (value * resources.displayMetrics.density).toInt()
    }

    override fun onDestroy() {
        updateCheckHandler.removeCallbacks(updateCheckRunnable)
        networkExecutor.shutdownNow()
        updateCancelRequested = true
        updateExecutor.shutdownNow()
        super.onDestroy()
    }

    companion object {
        private const val MAX_CONTEXT_MESSAGES = 20
        private const val UPDATE_PREFS = "arazo_update_state"
        private const val LAST_UPDATE_CHECK = "last_update_check"
        private const val DEFERRED_UPDATE_VERSION = "deferred_update_version"
        private const val UPDATE_CHECK_INTERVAL_MS = 6L * 60L * 60L * 1000L

        private val COLOR_BACKGROUND = Color.rgb(10, 14, 24)
        private val COLOR_PANEL = Color.rgb(19, 26, 42)
        private val COLOR_DIVIDER = Color.rgb(38, 48, 69)
        private val COLOR_ACCENT = Color.rgb(112, 96, 255)
        private val COLOR_TEXT = Color.rgb(242, 244, 255)
        private val COLOR_SOFT = Color.rgb(199, 205, 225)
        private val COLOR_MUTED = Color.rgb(130, 143, 169)
        private val COLOR_HINT = Color.rgb(112, 125, 151)
        private val COLOR_USER_BUBBLE = Color.rgb(93, 79, 212)
        private val COLOR_ASSISTANT_BUBBLE = Color.rgb(24, 33, 51)
    }
}
