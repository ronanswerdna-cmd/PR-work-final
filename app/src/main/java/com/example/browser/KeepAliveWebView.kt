package com.example.browser

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import android.webkit.WebView

class KeepAliveWebView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = android.R.attr.webViewStyle
) : WebView(context, attrs, defStyleAttr) {

    private val mainHandler = Handler(Looper.getMainLooper())
    var keepJsAliveWhenHidden: Boolean = true

    override fun onWindowVisibilityChanged(visibility: Int) {
        if (keepJsAliveWhenHidden && visibility != View.VISIBLE) {
            super.onWindowVisibilityChanged(View.VISIBLE)
        } else {
            super.onWindowVisibilityChanged(visibility)
        }
    }

    override fun onPause() {
        if (!keepJsAliveWhenHidden) {
            super.onPause()
        }
    }

    fun applySoftwareRendering(enabled: Boolean) {
        mainHandler.post {
            val layer = if (enabled) View.LAYER_TYPE_SOFTWARE else View.LAYER_TYPE_HARDWARE
            setLayerType(layer, null)
        }
    }

    fun performNativeTap(targetX: Float, targetY: Float) {
        mainHandler.post {
            val safeX = targetX.coerceIn(2f, (width - 2).coerceAtLeast(2).toFloat())
            val safeY = targetY.coerceIn(2f, (height - 2).coerceAtLeast(2).toFloat())
            dispatchTapPair(safeX, safeY)
        }
    }

    /**
     * Converts CSS viewport coordinates (cx, cy, vw, vh) returned by ig_like.js
     * into real Android View pixels so MotionEvent lands squarely on the heart button.
     */
    fun performNativeTapFromViewport(cx: Float, cy: Float, vw: Float, vh: Float) {
        mainHandler.post {
            if (vw <= 0f || vh <= 0f || width <= 0 || height <= 0) return@post
            val safeX = ((cx / vw) * width.toFloat()).coerceIn(2f, (width - 2).toFloat())
            val safeY = ((cy / vh) * height.toFloat()).coerceIn(2f, (height - 2).toFloat())
            dispatchTapPair(safeX, safeY)
        }
    }

    private fun dispatchTapPair(safeX: Float, safeY: Float) {
        val downTime = SystemClock.uptimeMillis()
        val downEvent = MotionEvent.obtain(downTime, downTime, MotionEvent.ACTION_DOWN, safeX, safeY, 0)
        val upEvent = MotionEvent.obtain(downTime, downTime + 72L, MotionEvent.ACTION_UP, safeX, safeY, 0)
        dispatchTouchEvent(downEvent)
        mainHandler.postDelayed({
            dispatchTouchEvent(upEvent)
            downEvent.recycle()
            upEvent.recycle()
        }, 72L)
    }
}
