package com.mobinsharifi.arazo

import android.app.Activity
import android.app.AlertDialog
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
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
    private var isSending = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        settingsStore = SettingsStore(this)
        window.statusBarColor = COLOR_BACKGROUND
        window.navigationBarColor = COLOR_BACKGROUND
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        setContentView(createScreen())
        renderWelcome()
        refreshFooter()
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
            LinearLayout.LayoutParams(dp(42), dp(42)))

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

        form.addView(TextView(this).apply {
            text = "کلید به کمک Android Keystore رمزنگاری می‌شود و در مخزن یا فایل APK قرار نمی‌گیرد."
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

                if (!endpoint.startsWith("https://", ignoreCase = true)) {
                    endpointInput.error = "آدرس باید HTTPS باشد."
                    return@setOnClickListener
                }
                if (model.isBlank()) {
                    modelInput.error = "نام مدل را وارد کن."
                    return@setOnClickListener
                }
                if (apiKey.isBlank()) {
                    keyInput.error = "کلید اتصال را وارد کن."
                    return@setOnClickListener
                }

                settingsStore.save(endpoint, model, apiKey)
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
        networkExecutor.shutdownNow()
        super.onDestroy()
    }

    companion object {
        private const val MAX_CONTEXT_MESSAGES = 20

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
