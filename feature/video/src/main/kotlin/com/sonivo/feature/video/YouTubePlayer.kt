package com.sonivo.feature.video

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.ActivityInfo
import android.net.Uri
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay

/** What YouTube's player reports. The numbers are those of the IFrame Player API. */
data class PlayerReport(val ready: Boolean = false, val state: Int = -1, val error: Int = 0, val seconds: Int = 0, val failedToLoad: Boolean = false) {
    val playing get() = state == 1 || state == 3

    companion object {
        /** `ready,state,error,seconds,failed` as the page writes it. Anything else is ignored. */
        fun parse(text: String?): PlayerReport? {
            val n = text?.trim('"')?.split(',')?.map { it.toIntOrNull() ?: return null } ?: return null
            return if (n.size == 5) PlayerReport(n[0] == 1, n[1], n[2], n[3].coerceAtLeast(0), n[4] == 1) else null
        }
    }
}

/** Lets the page around the player pause it, for instance when audio of Sonivo starts. */
class YouTubePlayerHandle {
    internal var web: WebView? = null
    fun pause() { web?.evaluateJavascript("sonivoPause()", null) }
}

object YouTubePage {
    private val VALID = Regex("[A-Za-z0-9_-]{11}")
    fun isId(id: String) = VALID.matches(id)

    /** YouTube wants to know which app shows its player: the address of the page is the package name. */
    fun origin(packageName: String) = "https://" + packageName.lowercase()

    /**
     * Google's official IFrame Player API, unchanged: all controls, branding and advertising stay. The page only notes what the player
     * reports; nothing in it can call into the app.
     */
    fun html(videoId: String, startSeconds: Int): String {
        require(isId(videoId)) { "Not a video id" }
        return """<!doctype html><html><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><meta name="referrer" content="strict-origin-when-cross-origin">
<style>html,body,#player{margin:0;padding:0;width:100%;height:100%;border:0;background:#000;overflow:hidden}</style></head><body><div id="player"></div><script>
var s={r:0,s:-1,e:0,f:0},p=null,w=0,d=0;
// A pause that comes before the player is ready must not get lost, or the video would start unseen.
function hold(){if(w&&p&&p.pauseVideo){p.pauseVideo()}}
function onYouTubeIframeAPIReady(){p=new YT.Player('player',{width:'100%',height:'100%',videoId:'$videoId',playerVars:{autoplay:1,playsinline:1,start:${startSeconds.coerceAtLeast(0)},origin:location.origin},events:{
onReady:function(){s.r=1;hold();setTimeout(function(){w=0},2000)},onStateChange:function(e){s.s=e.data;if(e.data==1){s.e=0;d=1;hold();w=0}},onError:function(e){s.e=e.data}}})}
function sonivoReport(){var t=0;try{t=Math.floor(p.getCurrentTime()||0)}catch(x){}return [s.r,s.s,s.e,t,s.f].join(',')}
function sonivoPause(){if(!d)w=1;try{p.pauseVideo()}catch(x){}}
</script><script src="https://www.youtube.com/iframe_api" onerror="s.f=1"></script></body></html>"""
    }
}

/** False while Android System WebView is missing, switched off or being updated; creating a web view would then end the app. */
internal fun canShowPlayer() = runCatching { WebView.getCurrentWebViewPackage() }.getOrNull() != null

internal tailrec fun Context.activity(): Activity? = when (this) { is Activity -> this; is ContextWrapper -> baseContext.activity(); else -> null }

/** Forgets cookies, page data and cached files of the player, after YouTube was switched off. */
fun clearPlayerData(context: Context) { runCatching { WebView(context).run { clearCache(true); destroy() }; CookieManager.getInstance().removeAllCookies(null); WebStorage.getInstance().deleteAllData() } }

/**
 * YouTube's embedded player. It is destroyed when it leaves the page and paused when the app leaves the screen, so that it never plays
 * unseen. Nothing may be drawn over it.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun YouTubePlayer(videoId: String, startSeconds: Int, handle: YouTubePlayerHandle, onReport: (PlayerReport) -> Unit, onGone: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val activity = remember(context) { context.activity() }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val report by rememberUpdatedState(onReport)
    val gone by rememberUpdatedState(onGone)
    val screen = remember { FullScreen(activity) }
    var full by remember { mutableStateOf(false) }
    BackHandler(full) { screen.leave() }

    AndroidView({ c ->
        WebView(c).apply {
            layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            setBackgroundColor(android.graphics.Color.BLACK)
            settings.apply {
                javaScriptEnabled = true; domStorageEnabled = true; mediaPlaybackRequiresUserGesture = false
                allowFileAccess = false; allowContentAccess = false; javaScriptCanOpenWindowsAutomatically = false; setGeolocationEnabled(false); mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            }
            webViewClient = object : WebViewClient() {
                /** Links in the player open in YouTube or the browser; this page never becomes a browser itself. */
                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                    if (!request.isForMainFrame) return false
                    if (request.hasGesture() && request.url.scheme == "https") runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, request.url).addCategory(Intent.CATEGORY_BROWSABLE)) }
                    return true
                }
                /** Without this, Android would end the whole app together with the web page. */
                override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean { handle.web = null; gone(); return true }
            }
            webChromeClient = object : WebChromeClient() {
                override fun onShowCustomView(view: View, callback: CustomViewCallback) { screen.enter(view, callback) { full = it } }
                override fun onHideCustomView() = screen.leave()
            }
            handle.web = this
            loadDataWithBaseURL(YouTubePage.origin(c.packageName) + "/", YouTubePage.html(videoId, startSeconds), "text/html", "utf-8", null)
        }
    }, modifier, onRelease = { w -> screen.leave(); if (handle.web === w) handle.web = null; w.stopLoading(); w.loadUrl("about:blank"); w.removeAllViews(); w.destroy() })

    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, e ->
            when (e) {
                Lifecycle.Event.ON_PAUSE -> if (activity?.isInMultiWindowMode != true) handle.pause()
                Lifecycle.Event.ON_STOP -> { handle.pause(); handle.web?.onPause() }
                Lifecycle.Event.ON_START -> handle.web?.onResume()
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(handle, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { while (true) { delay(400); handle.web?.evaluateJavascript("sonivoReport()") { r -> PlayerReport.parse(r)?.let { report(it) } } } }
    }
}

/** YouTube's own full-screen button. The view comes from the player and fills the window, without anything on top of it. */
private class FullScreen(private val activity: Activity?) {
    private var view: View? = null
    private var callback: WebChromeClient.CustomViewCallback? = null
    private var changed: (Boolean) -> Unit = {}
    private var orientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
    private val bars get() = activity?.window?.let { WindowCompat.getInsetsController(it, it.decorView) }

    fun enter(v: View, c: WebChromeClient.CustomViewCallback, onChange: (Boolean) -> Unit) {
        val decor = activity?.window?.decorView as? ViewGroup
        if (decor == null || view != null) { c.onCustomViewHidden(); return }
        view = v; callback = c; changed = onChange; orientation = activity.requestedOrientation
        v.setBackgroundColor(android.graphics.Color.BLACK)
        decor.addView(v, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        bars?.apply { systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE; hide(WindowInsetsCompat.Type.systemBars()) }
        onChange(true)
    }

    fun leave() {
        val v = view ?: return
        view = null
        (v.parent as? ViewGroup)?.removeView(v)
        activity?.requestedOrientation = orientation
        bars?.show(WindowInsetsCompat.Type.systemBars())
        callback?.onCustomViewHidden(); callback = null
        changed(false)
    }
}
