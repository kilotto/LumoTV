package it.michele.lumo.ui.posters

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color as AndroidColor
import android.view.ViewGroup
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.tv.material3.Text
import it.michele.lumo.R
import it.michele.lumo.ui.components.IconAction
import it.michele.lumo.ui.components.LumoButton

/** [compact]: solo l'icona, come le altre azioni secondarie della scheda serie. */
@Composable
fun TrailerButton(videoId: String, compact: Boolean = false) {
    var open by remember { mutableStateOf(false) }
    if (compact) {
        IconAction(R.drawable.ic_movie, "Trailer", { open = true })
    } else {
        LumoButton("Trailer", { open = true }, icon = R.drawable.ic_movie)
    }
    if (open) TrailerPlayer(videoId, onClose = { open = false })
}

private enum class TrailerState { LOADING, PLAYING, FAILED }

/**
 * Il trailer a tutto schermo con il player incorporato di YouTube. I tasti li riceve Lumo:
 * OK pausa, sinistra e destra 10 secondi, Indietro chiude e il focus torna sul pulsante.
 */
@Composable
private fun TrailerPlayer(videoId: String, onClose: () -> Unit) {
    val context = LocalContext.current
    var state by remember { mutableStateOf(TrailerState.LOADING) }
    val focus = remember { FocusRequester() }
    val web = remember {
        trailerView(context, videoId) { message ->
            when (message) {
                "parte" -> state = TrailerState.PLAYING
                "fine" -> onClose()
                "errore" -> state = TrailerState.FAILED
            }
        }
    }
    DisposableEffect(Unit) { onDispose { web.destroy() } }
    // Con il tasto Home o in standby il trailer si chiude, come gli altri video.
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { onClose() }

    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        LaunchedEffect(state) { if (state != TrailerState.FAILED) focus.requestFocus() }
        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black)
                .focusRequester(focus)
                .onKeyEvent { event ->
                    if (state == TrailerState.FAILED) return@onKeyEvent false
                    val script = when (event.key) {
                        Key.DirectionCenter, Key.Enter, Key.MediaPlayPause -> "toggle()"
                        Key.DirectionLeft, Key.MediaRewind -> "jump(-10)"
                        Key.DirectionRight, Key.MediaFastForward -> "jump(10)"
                        else -> return@onKeyEvent false
                    }
                    if (event.type == KeyEventType.KeyDown) web.evaluateJavascript(script, null)
                    true
                }
                .focusable(),
            contentAlignment = Alignment.Center,
        ) {
            if (state == TrailerState.FAILED) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    val button = remember { FocusRequester() }
                    LaunchedEffect(Unit) { button.requestFocus() }
                    Text("Trailer non disponibile. Controlla la connessione o riprova più tardi.", color = Color.White)
                    LumoButton("Chiudi", onClose, Modifier.focusRequester(button))
                }
            } else {
                AndroidView(factory = { web }, modifier = Modifier.fillMaxSize())
                if (state == TrailerState.LOADING) Text("Carico il trailer…", color = Color.White)
            }
        }
    }
}

/** La pagina comunica con l'app solo cambiando il titolo; non può navigare altrove. */
@SuppressLint("SetJavaScriptEnabled")
private fun trailerView(context: Context, videoId: String, onMessage: (String) -> Unit) =
    WebView(context).apply {
        // Senza misure proprie la pagina risulta alta zero.
        layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        setBackgroundColor(AndroidColor.BLACK)
        isFocusable = false
        isFocusableInTouchMode = false
        settings.javaScriptEnabled = true
        settings.mediaPlaybackRequiresUserGesture = false
        webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) = request.isForMainFrame
        }
        webChromeClient = object : WebChromeClient() {
            override fun onReceivedTitle(view: WebView, title: String) = onMessage(title)
        }
        // YouTube vuole sapere chi incorpora il player: l'indirizzo di base fa da origine.
        loadDataWithBaseURL("https://${context.packageName}/", page(videoId), "text/html", "utf-8", null)
    }

/** [videoId] arriva da `Trailer.youtubeId`, quindi contiene solo lettere, cifre, `-` e `_`. */
private fun page(videoId: String) = """
<!DOCTYPE html>
<html>
<head>
<meta name="referrer" content="strict-origin-when-cross-origin">
<style>html,body,#player{margin:0;width:100%;height:100%;background:#000;overflow:hidden}</style>
</head>
<body>
<div id="player"></div>
<script>
var player;
function say(message) { document.title = message; }
function toggle() {
  if (!player || !player.getPlayerState) return;
  var state = player.getPlayerState();
  if (state === 1 || state === 3) player.pauseVideo(); else player.playVideo();
}
function jump(seconds) {
  if (player && player.seekTo) player.seekTo(Math.max(0, player.getCurrentTime() + seconds), true);
}
function onYouTubeIframeAPIReady() {
  player = new YT.Player('player', {
    host: 'https://www.youtube-nocookie.com',
    videoId: '$videoId',
    width: '100%',
    height: '100%',
    playerVars: { autoplay: 1, playsinline: 1, rel: 0, fs: 0, disablekb: 1, hl: 'it' },
    events: {
      onStateChange: function (event) {
        if (event.data === 1) say('parte');
        if (event.data === 0) say('fine');
      },
      onError: function () { say('errore'); }
    }
  });
}
</script>
<script src="https://www.youtube.com/iframe_api" onerror="say('errore')"></script>
</body>
</html>
"""
