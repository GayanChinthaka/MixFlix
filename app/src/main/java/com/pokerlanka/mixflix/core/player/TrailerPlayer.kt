package com.pokerlanka.mixflix.core.player

import android.annotation.SuppressLint
import android.app.Activity
import android.content.pm.ActivityInfo
import android.os.Handler
import android.os.Looper
import android.view.KeyEvent
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.pokerlanka.mixflix.R
import com.pokerlanka.mixflix.core.model.Trailer
import com.pokerlanka.mixflix.core.util.AppLog
import com.pokerlanka.mixflix.ui.components.focusOutline
import com.pokerlanka.mixflix.ui.theme.MoviepireRed
import kotlinx.coroutines.delay

/** What went wrong with a trailer, from YouTube's player error codes. */
private enum class TrailerProblem { NOT_ALLOWED, NO_CONNECTION, OTHER }

private fun problemFor(code: Int) = when (code) {
    // The owner does not let the video play outside YouTube.
    101, 150 -> TrailerProblem.NOT_ALLOWED
    // The player script did not load, or did not start in time.
    -1 -> TrailerProblem.NO_CONNECTION
    else -> TrailerProblem.OTHER
}

/**
 * Plays a YouTube trailer inside the app, in YouTube's own embedded player, full screen.
 * Touch uses YouTube's controls. A remote: OK or Play/Pause pauses, left and right skip 10
 * seconds, Back closes. The player closes by itself at the end of the trailer.
 *
 * [onOpenElsewhere] opens the trailer in another app, for a video YouTube will not play here.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun TrailerPlayer(
    trailer: Trailer,
    isTv: Boolean,
    onClose: () -> Unit,
    onOpenElsewhere: () -> Unit
) {
    val context = LocalContext.current
    val latestOnClose by rememberUpdatedState(onClose)
    var problem by remember(trailer) { mutableStateOf<TrailerProblem?>(null) }
    var webView by remember { mutableStateOf<WebView?>(null) }
    val keyFocus = remember { FocusRequester() }
    val buttonFocus = remember { FocusRequester() }

    BackHandler(onBack = onClose)

    // Full screen and landscape, like the video player.
    DisposableEffect(Unit) {
        val activity = context as? Activity
        val originalOrientation = activity?.requestedOrientation ?: ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        if (!isTv) activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        val insets = activity?.window?.let { WindowCompat.getInsetsController(it, it.decorView) }
        insets?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        insets?.hide(WindowInsetsCompat.Type.systemBars())
        onDispose {
            insets?.show(WindowInsetsCompat.Type.systemBars())
            if (!isTv) activity?.requestedOrientation = originalOrientation
        }
    }

    val hostView = LocalView.current
    DisposableEffect(hostView) {
        hostView.keepScreenOn = true
        onDispose { hostView.keepScreenOn = false }
    }

    // The trailer stops when the app leaves the screen; it does not play on behind it.
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, webView) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE) webView?.evaluateJavascript("pause()", null)
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // The remote's keys come here: the web page itself never takes focus.
    LaunchedEffect(problem) {
        runCatching { if (problem == null) keyFocus.requestFocus() else buttonFocus.requestFocus() }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .focusRequester(keyFocus)
            .focusable()
            .onKeyEvent { event ->
                val native = event.nativeKeyEvent
                val script = when (native.keyCode) {
                    KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_SPACE,
                    KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, KeyEvent.KEYCODE_MEDIA_PLAY, KeyEvent.KEYCODE_MEDIA_PAUSE -> "toggle()"
                    KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_MEDIA_REWIND -> "seekBy(-10)"
                    KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> "seekBy(10)"
                    else -> return@onKeyEvent false
                }
                if (native.action == KeyEvent.ACTION_DOWN && problem == null) webView?.evaluateJavascript(script, null)
                true
            }
    ) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                WebView(ctx).apply {
                    layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                    setBackgroundColor(android.graphics.Color.BLACK)
                    isFocusable = false
                    isFocusableInTouchMode = false
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.mediaPlaybackRequiresUserGesture = false
                    webChromeClient = WebChromeClient()
                    webViewClient = WebViewClient()
                    val main = Handler(Looper.getMainLooper())
                    addJavascriptInterface(
                        TrailerEvents(
                            onEnded = { main.post { latestOnClose() } },
                            onFailed = { code ->
                                main.post {
                                    AppLog.w("Trailer ${trailer.youtubeKey} did not play: YouTube error $code")
                                    problem = problemFor(code)
                                }
                            }
                        ),
                        "MixFlixTrailer"
                    )
                    // YouTube plays in an app's WebView only when the page says which app it is,
                    // as an https address made of the package name (else: error 153).
                    val appAddress = "https://${ctx.packageName}"
                    loadDataWithBaseURL(appAddress, trailerPage(trailer.youtubeKey, appAddress), "text/html", "utf-8", null)
                    webView = this
                }
            },
            // YouTube's own error screen stays hidden behind the message below.
            update = { view -> view.visibility = if (problem == null) android.view.View.VISIBLE else android.view.View.INVISIBLE },
            onRelease = { view ->
                view.stopLoading()
                view.loadUrl("about:blank")
                view.destroy()
            }
        )

        if (isTv && problem == null) RemoteHint()

        problem?.let { current ->
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier
                    .align(Alignment.Center)
                    .widthIn(max = 460.dp)
                    .padding(24.dp)
            ) {
                Text(
                    text = stringResource(
                        when (current) {
                            TrailerProblem.NOT_ALLOWED -> R.string.trailer_not_allowed
                            TrailerProblem.NO_CONNECTION -> R.string.trailer_no_connection
                            TrailerProblem.OTHER -> R.string.trailer_failed
                        }
                    ),
                    color = Color.White,
                    fontSize = 16.sp,
                    textAlign = TextAlign.Center
                )
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Button(
                        onClick = onOpenElsewhere,
                        colors = ButtonDefaults.buttonColors(containerColor = MoviepireRed),
                        modifier = Modifier.focusRequester(buttonFocus).focusOutline(ButtonDefaults.shape)
                    ) { Text(stringResource(R.string.trailer_open_elsewhere)) }
                    OutlinedButton(
                        onClick = onClose,
                        modifier = Modifier.focusOutline(ButtonDefaults.outlinedShape)
                    ) { Text(stringResource(R.string.action_back), color = Color.White) }
                }
            }
        }
    }
}

/** Says once, at the start, which remote keys work. */
@Composable
private fun RemoteHint() {
    var visible by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) {
        delay(4_000L)
        visible = false
    }
    Box(Modifier.fillMaxSize().padding(24.dp)) {
        AnimatedVisibility(visible = visible, enter = fadeIn(), exit = fadeOut(), modifier = Modifier.align(Alignment.TopCenter)) {
            Text(
                text = stringResource(R.string.trailer_remote_hint),
                color = Color.White,
                fontSize = 14.sp,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color.Black.copy(alpha = 0.7f))
                    .padding(horizontal = 14.dp, vertical = 8.dp)
            )
        }
    }
}

/** Calls from the page. They come on a WebView thread. */
private class TrailerEvents(
    private val onEnded: () -> Unit,
    private val onFailed: (Int) -> Unit
) {
    private val createdAt = android.os.SystemClock.elapsedRealtime()

    @JavascriptInterface
    fun ready() = AppLog.i("Trailer player ready in ${android.os.SystemClock.elapsedRealtime() - createdAt} ms")

    @JavascriptInterface
    fun ended() = onEnded()

    @JavascriptInterface
    fun failed(code: Int) = onFailed(code)
}

/**
 * A page with YouTube's IFrame player filling it. [youtubeKey] is checked by
 * [com.pokerlanka.mixflix.core.model.Trailers.pick]: letters, digits, '-' and '_' only.
 */
private fun trailerPage(youtubeKey: String, appAddress: String) = """
<!DOCTYPE html>
<html><head>
<meta name="viewport" content="width=device-width, initial-scale=1">
<style>html,body{margin:0;height:100%;background:#000;overflow:hidden}#player{position:absolute;top:0;left:0;width:100%;height:100%}</style>
</head><body>
<div id="player"></div>
<script>
var player = null;
var started = false;
var failed = false;
function fail(code) {
  if (failed) return;
  failed = true;
  if (player && player.stopVideo) player.stopVideo();
  if (window.MixFlixTrailer) MixFlixTrailer.failed(code);
}
function onYouTubeIframeAPIReady() {
  player = new YT.Player('player', {
    width: '100%', height: '100%', videoId: '$youtubeKey',
    playerVars: { autoplay: 1, playsinline: 1, rel: 0, fs: 0, iv_load_policy: 3, origin: '$appAddress' },
    events: {
      onReady: function (e) {
        started = true;
        if (failed) return;
        // YouTube starts a video it plays by itself without sound: the viewer asked for it.
        e.target.unMute();
        e.target.setVolume(100);
        e.target.playVideo();
        if (window.MixFlixTrailer) MixFlixTrailer.ready();
      },
      onStateChange: function (e) { if (e.data === 0 && window.MixFlixTrailer) MixFlixTrailer.ended(); },
      onError: function (e) { fail(e.data); }
    }
  });
}
function toggle() {
  if (!player || !player.getPlayerState) return;
  var s = player.getPlayerState();
  if (s === 1 || s === 3) player.pauseVideo(); else player.playVideo();
}
function seekBy(seconds) {
  if (!player || !player.getCurrentTime) return;
  player.seekTo(Math.max(0, player.getCurrentTime() + seconds), true);
}
function pause() { if (player && player.pauseVideo) player.pauseVideo(); }
setTimeout(function () { if (!started) fail(-1); }, 30000);
</script>
<script src="https://www.youtube.com/iframe_api" onerror="fail(-1)"></script>
</body></html>
""".trimIndent()
