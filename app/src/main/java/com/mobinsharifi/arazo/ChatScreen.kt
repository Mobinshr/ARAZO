package com.mobinsharifi.arazo

import android.app.Activity
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/** Owns chat view construction and presentation. */
internal class ChatScreen(
    private val activity: Activity,
    private val onNewConversation: () -> Unit,
    private val onOpenSettings: () -> Unit,
    private val onCheckUpdates: () -> Unit,
    private val onSendMessage: () -> Unit
) {
    private lateinit var messageContainer: LinearLayout
    private lateinit var chatScroll: ScrollView
    lateinit var messageInput: EditText
        private set
    private lateinit var sendButton: TextView
    private lateinit var footerText: TextView

    fun createScreen(): View {
        val root = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            setPadding(dp(18), dp(12), dp(18), dp(10))
            setBackgroundColor(COLOR_BACKGROUND)
        }

        val header = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
        }

        val logo = TextView(activity).apply {
            text = "A"
            textSize = 23f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            typeface = Typeface.create("sans-serif", Typeface.BOLD)
            background = rounded(COLOR_ACCENT, 16f)
        }
        header.addView(logo, LinearLayout.LayoutParams(dp(48), dp(48)))

        val brand = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(11), 0, 0, 0)
        }
        brand.addView(TextView(activity).apply {
            text = "ARAZO"
            textSize = 19f
            setTextColor(COLOR_TEXT)
            typeface = Typeface.create("sans-serif", Typeface.BOLD)
            letterSpacing = 0.08f
        })
        brand.addView(TextView(activity).apply {
            text = "PERSONAL AI ASSISTANT"
            textSize = 9f
            setTextColor(COLOR_MUTED)
            letterSpacing = 0.12f
        })
        header.addView(brand, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))

        header.addView(actionButton("＋", "گفتگوی تازه") { onNewConversation() },
            LinearLayout.LayoutParams(dp(42), dp(42)).apply { marginEnd = dp(7) })
        header.addView(actionButton("⚙", "تنظیمات اتصال") { onOpenSettings() },
            LinearLayout.LayoutParams(dp(42), dp(42)).apply { marginEnd = dp(7) })
        header.addView(actionButton("↻", "بررسی به‌روزرسانی") {
            onCheckUpdates()
        }, LinearLayout.LayoutParams(dp(42), dp(42)))

        root.addView(header, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            dp(58)
        ))

        val divider = View(activity).apply { setBackgroundColor(COLOR_DIVIDER) }
        root.addView(divider, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            dp(1)
        ).apply {
            topMargin = dp(8)
            bottomMargin = dp(8)
        })

        chatScroll = ScrollView(activity).apply {
            isFillViewport = true
            clipToPadding = false
            overScrollMode = View.OVER_SCROLL_IF_CONTENT_SCROLLS
        }
        messageContainer = LinearLayout(activity).apply {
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

        val composer = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            background = rounded(COLOR_PANEL, 20f, COLOR_DIVIDER)
            setPadding(dp(10), dp(7), dp(8), dp(7))
        }

        messageInput = EditText(activity).apply {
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
                    onSendMessage()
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

        sendButton = TextView(activity).apply {
            text = "➤"
            textSize = 21f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            typeface = Typeface.DEFAULT_BOLD
            background = rounded(COLOR_ACCENT, 16f)
            isClickable = true
            isFocusable = true
            contentDescription = "ارسال پیام"
            setOnClickListener { onSendMessage() }
        }
        composer.addView(sendButton, LinearLayout.LayoutParams(dp(46), dp(46)))
        root.addView(composer, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ))

        footerText = TextView(activity).apply {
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

    fun renderWelcome() {
        messageContainer.removeAllViews()

        val panel = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            setPadding(dp(20), dp(34), dp(20), dp(28))
        }

        val mark = TextView(activity).apply {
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

        panel.addView(TextView(activity).apply {
            text = "سلام، من ARAZO هستم."
            textSize = 22f
            setTextColor(COLOR_TEXT)
            typeface = Typeface.create("sans-serif", Typeface.BOLD)
            gravity = Gravity.CENTER
        }, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = dp(10) })

        panel.addView(TextView(activity).apply {
            text = "دستیار هوشمند شخصی تو برای پرسیدن، نوشتن و فکر کردن."
            textSize = 14f
            setTextColor(COLOR_MUTED)
            gravity = Gravity.CENTER
            textDirection = View.TEXT_DIRECTION_RTL
        }, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = dp(22) })

        val pill = TextView(activity).apply {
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

    fun addMessage(message: ChatMessage) {
        val bubble = TextView(activity).apply {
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
            maxWidth = activity.resources.displayMetrics.widthPixels - dp(76)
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

    fun clearMessages() { messageContainer.removeAllViews() }

    fun addThinkingIndicator(): TextView {
        val indicator = TextView(activity).apply {
            text = "ARAZO در حال فکر کردنه..."
            textSize = 12f
            setTextColor(COLOR_MUTED)
            setPadding(dp(12), dp(8), dp(12), dp(8))
        }
        messageContainer.addView(indicator, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply {
            gravity = Gravity.LEFT
            bottomMargin = dp(10)
        })
        scrollToBottom()
        return indicator
    }

    fun removeView(view: View) { messageContainer.removeView(view) }

    fun setSending(sending: Boolean) {
        sendButton.isEnabled = !sending
        sendButton.alpha = if (sending) 0.55f else 1f
    }

    fun refreshFooter(hasApiKey: Boolean) {
        footerText.text = if (hasApiKey) {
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

    private fun dp(value: Int): Int =
        (value * activity.resources.displayMetrics.density).toInt()

    fun actionButton(symbol: String, description: String, action: () -> Unit): TextView {
        return TextView(activity).apply {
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

    private companion object {
        val COLOR_BACKGROUND = Color.rgb(10, 14, 24)
        val COLOR_PANEL = Color.rgb(19, 26, 42)
        val COLOR_DIVIDER = Color.rgb(38, 48, 69)
        val COLOR_ACCENT = Color.rgb(112, 96, 255)
        val COLOR_TEXT = Color.rgb(242, 244, 255)
        val COLOR_SOFT = Color.rgb(199, 205, 225)
        val COLOR_MUTED = Color.rgb(130, 143, 169)
        val COLOR_HINT = Color.rgb(112, 125, 151)
        val COLOR_USER_BUBBLE = Color.rgb(93, 79, 212)
        val COLOR_ASSISTANT_BUBBLE = Color.rgb(24, 33, 51)
    }
}
