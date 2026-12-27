package dev.hermeskotlin.ui.focusfeed

import android.app.Activity
import android.content.pm.ActivityInfo
import android.graphics.Color
import android.util.Log
import android.view.View
import android.view.ViewGroup
import android.webkit.ConsoleMessage
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.widget.FrameLayout
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat

/**
 * A page's video over the whole screen. The page hands over a view to show; it goes above everything in the
 * window with the system bars hidden, turned sideways unless the video is upright.
 */
internal class FullScreenVideo(private val activity: Activity?) : WebChromeClient() {

    var showing by mutableStateOf(false)
        private set

    private var frame: FrameLayout? = null
    private var finished: CustomViewCallback? = null
    private var orientationBefore = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED

    /** The feed's own view, or Reddit's in its window. */
    var base: WebView? = null

    // What lies over [base], the topmost last. Kept as a list: covers come and go in one step, in no set order.
    private val covers = mutableListOf<WebView>()

    /** The view whose page may ask for the full screen; asked for the video's shape. */
    val page: WebView? get() = covers.lastOrNull() ?: base

    fun cover(view: WebView) {
        covers += view
    }

    fun uncover(view: WebView) {
        covers -= view
    }

    override fun onShowCustomView(view: View, callback: CustomViewCallback) {
        val activity = activity
        if (activity == null || frame != null) {
            callback.onCustomViewHidden()
            return
        }
        val window = activity.window
        finished = callback
        orientationBefore = activity.requestedOrientation
        frame = object : FrameLayout(activity) {
            // A video that plays on out of sight does so from the full screen too.
            override fun dispatchWindowVisibilityChanged(visibility: Int) =
                super.dispatchWindowVisibilityChanged((page as? FocusView)?.told(visibility) ?: visibility)
        }.apply {
            setBackgroundColor(Color.BLACK)
            keepScreenOn = true
            addView(view, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
            (window.decorView as ViewGroup).addView(
                this,
                ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT),
            )
        }
        WindowCompat.getInsetsController(window, window.decorView).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.systemBars())
        }
        showing = true
        page?.evaluateJavascript(SHAPE) { answer ->
            val aspect = answer?.toDoubleOrNull() ?: 0.0
            // Either way round for a wide video; an upright one keeps the screen as the user holds it.
            if (frame != null && (aspect <= 0.0 || aspect >= 1.0)) {
                activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            }
        }
    }

    override fun onHideCustomView() = leave()

    /** Notes what kept a page still, without the page's address, which the browser's own log line would have. */
    override fun onConsoleMessage(message: ConsoleMessage): Boolean {
        val note = heldNote(message.message()) ?: return super.onConsoleMessage(message)
        Log.w("FocusFeed", "Held still: $note")
        return true
    }

    /** Back to the page; nothing when no video fills the screen. */
    fun leave() {
        val shown = frame ?: return
        frame = null
        showing = false
        shown.removeAllViews()
        (shown.parent as? ViewGroup)?.removeView(shown)
        activity?.let {
            it.requestedOrientation = orientationBefore
            WindowCompat.getInsetsController(it.window, it.window.decorView).show(WindowInsetsCompat.Type.systemBars())
        }
        finished?.onCustomViewHidden()
        finished = null
    }

    private companion object {
        /** Width over height of what fills the screen; 0 when the page can't tell. */
        const val SHAPE = "(function(){var e=document.fullscreenElement;if(!e)return 0;" +
            "if(e.tagName==='VIDEO')return e.videoHeight?e.videoWidth/e.videoHeight:0;" +
            "return parseFloat(getComputedStyle(e).getPropertyValue('--a'))||0})()"
    }
}
