package com.mobinsharifi.arazo

import android.content.Context
import android.graphics.RectF
import android.view.MotionEvent
import android.webkit.WebView

/**
 * Transparent application chrome layer. Touch gestures beginning inside the
 * browser viewport are passed through to the native website WebView underneath.
 */
internal class BrowserChromeWebView(context: Context) : WebView(context) {
    private val viewport = RectF()

    @Volatile
    var overlayVisible: Boolean = false

    fun updateViewport(left: Float, top: Float, width: Float, height: Float) {
        viewport.set(left, top, left + width, top + height)
    }

    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_DOWN &&
            !overlayVisible &&
            viewport.contains(event.x, event.y)
        ) {
            return false
        }
        return super.dispatchTouchEvent(event)
    }
}
