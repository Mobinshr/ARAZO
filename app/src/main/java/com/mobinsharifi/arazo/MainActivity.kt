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
    private lateinit var chatScreen: ChatScreen

    private val chatHistory = mutableListOf<ChatMessage>()
    private val networkExecutor = Executors.newSingleThreadExecutor()
    private val updateExecutor = Executors.newSingleThreadExecutor()
    private var isSending = false
    private var updateBusy = false
    private val updateDownloadCancellation = UpdateDownloadCancellation()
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
        chatScreen = ChatScreen(
            activity = this,
            onNewConversation = { startNewConversation() },
            onOpenSettings = { showSettingsDialog() },
            onCheckUpdates = { checkForUpdates(showFeedback = true) },
            onSendMessage = { sendMessage() }
        )
        val screen = chatScreen.createScreen()
        setContentView(screen)
        applyWindowInsets(screen)
        chatScreen.renderWelcome()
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

    private fun sendMessage() {
        if (isSending) return
        val userText = chatScreen.messageInput.text?.toString()?.trim().orEmpty()
        if (userText.isBlank()) return
        if (userText.toByteArray(Charsets.UTF_8).size > ChatRequestBuilder.MAX_MESSAGE_BYTES) {
            Toast.makeText(this, "اندازهٔ هر پیام نباید بیشتر از ۲۵۶ کیلوبایت باشد.", Toast.LENGTH_LONG).show()
            return
        }

        val settings = settingsStore.load()
        if (settings.apiKey.isBlank()) {
            showSettingsDialog()
            Toast.makeText(this, "اول تنظیمات اتصال را کامل کن.", Toast.LENGTH_SHORT).show()
            return
        }

        if (chatHistory.isEmpty()) chatScreen.clearMessages()
        val userMessage = ChatMessage("user", userText)
        chatHistory.add(userMessage)
        chatScreen.addMessage(userMessage)
        chatScreen.messageInput.setText("")

        isSending = true
        chatScreen.setSending(true)
        val waiting = chatScreen.addThinkingIndicator()

        val requestMessages = chatHistory.takeLast(MAX_CONTEXT_MESSAGES).toList()
        networkExecutor.execute {
            try {
                val answer = ApiClient(settings).send(requestMessages)
                runOnUiThread {
                    if (isFinishing || isDestroyed) return@runOnUiThread
                    chatScreen.removeView(waiting)
                    val assistantMessage = ChatMessage("assistant", answer)
                    chatHistory.add(assistantMessage)
                    chatScreen.addMessage(assistantMessage)
                    finishSending()
                }
            } catch (error: Exception) {
                runOnUiThread {
                    if (isFinishing || isDestroyed) return@runOnUiThread
                    chatScreen.removeView(waiting)
                    val errorText = error.localizedMessage
                        ?.takeIf { it.isNotBlank() }
                        ?: "اتصال برقرار نشد. اینترنت و تنظیمات API را بررسی کن."
                    chatScreen.addMessage(ChatMessage("assistant", "مشکلی پیش اومد:\n" + errorText))
                    finishSending()
                }
            }
        }
    }

    private fun finishSending() {
        isSending = false
        chatScreen.setSending(false)
        refreshFooter()
    }

    private fun startNewConversation() {
        if (isSending) {
            Toast.makeText(this, "صبر کن پاسخ فعلی کامل بشه.", Toast.LENGTH_SHORT).show()
            return
        }
        chatHistory.clear()
        chatScreen.renderWelcome()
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
        updateDownloadCancellation.reset()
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
                        runOnUiThread {
                            if (!isFinishing && !isDestroyed) updateDownloadProgress(value)
                        }
                    },
                    cancellation = updateDownloadCancellation
                )
                runOnUiThread {
                    if (isFinishing || isDestroyed || updateDownloadCancellation.isCancelled()) {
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
                        .remove(DEFERRED_UPDATE_VERSION)
                        .apply()
                    installDownloadedUpdate()
                }
            } catch (error: Exception) {
                runOnUiThread {
                    updateBusy = false
                    updateProgressDialog?.dismiss()
                    updateProgressDialog = null
                    if (isFinishing || isDestroyed || updateDownloadCancellation.isCancelled()) return@runOnUiThread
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
                updateDownloadCancellation.cancel()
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

    private fun refreshFooter() {
        chatScreen.refreshFooter(settingsStore.load().apiKey.isNotBlank())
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
        updateDownloadCancellation.cancel()
        updateProgressDialog?.dismiss()
        updateProgressDialog = null
        updateExecutor.shutdownNow()
        super.onDestroy()
    }

    companion object {
        private const val MAX_CONTEXT_MESSAGES = ChatRequestBuilder.MAX_MESSAGES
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
