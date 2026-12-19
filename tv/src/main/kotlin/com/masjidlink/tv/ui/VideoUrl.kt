package com.masjidlink.tv.ui

import android.app.Activity
import android.annotation.SuppressLint
import android.graphics.Color
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.webkit.JavascriptInterface
import android.webkit.WebView
import android.webkit.WebChromeClient
import android.webkit.ConsoleMessage
import android.webkit.WebViewClient
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import com.masjidlink.core.model.TautanVideo
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** Halaman HTML yang dimuat WebView beserta base URL-nya. */
internal class SumberVideo(val html: String, val baseUrl: String)

/** Mengubah tautan video YouTube/TikTok menjadi halaman pemutar yang mengabari TV saat video selesai. */
internal object PemuatVideoUrl {
    private const val UA = "Mozilla/5.0 (Linux; Android 11) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0 Safari/537.36"

    /** Mengikuti redirect tautan pendek TikTok (vm./vt.tiktok.com) sampai mendapat alamat video panjang. */
    private fun ikutiRedirect(pendek: String): String {
        val k = (URL(pendek).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000; readTimeout = 15_000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", UA)
        }
        try {
            k.responseCode
            return k.url.toString()
        } finally { k.disconnect() }
    }

    private fun htmlYoutube(id: String) = """<html><head><style>html,body{margin:0;background:#000;height:100%}iframe{position:absolute;top:0;left:0;width:100%;height:100%;border:0}</style></head><body><div id="p"></div>
<script>
var tag=document.createElement('script');tag.src='https://www.youtube.com/iframe_api';document.head.appendChild(tag);
function onYouTubeIframeAPIReady(){
  new YT.Player('p',{width:'100%',height:'100%',videoId:'$id',
    playerVars:{autoplay:1,controls:0,rel:0,playsinline:1,modestbranding:1,disablekb:1,origin:'https://com.masjidlink.tv'},
    events:{
      onReady:function(e){e.target.unMute();e.target.setVolume(100);e.target.playVideo();},
      onStateChange:function(e){Android.status(String(e.data));if(e.data===0)Android.selesai();},
      onError:function(e){Android.galat(String(e.data));Android.selesai();}
    }});
}
</script></body></html>"""

    private fun htmlTiktok(id: String) = """<html><head><style>html,body{margin:0;background:#000;height:100%}iframe{position:absolute;top:0;left:0;width:100%;height:100%;border:0}</style></head><body>
<iframe src="${TautanVideo.embedTiktok(id)}" allow="autoplay; encrypted-media; fullscreen"></iframe>
<script>
window.addEventListener('message',function(e){
  try{
    var d=typeof e.data==='string'?JSON.parse(e.data):e.data;
    if(d&&d['x-tiktok-player']&&d.type==='onStateChange'&&d.value===0)Android.selesai();
  }catch(x){}
});
</script></body></html>"""

    suspend fun siapkan(tautan: String): SumberVideo = withContext(Dispatchers.IO) {
        val t = tautan.trim()
        if (!TautanVideo.valid(t)) error("Tautan video tidak valid")
        when (TautanVideo.jenis(t)) {
            TautanVideo.Jenis.YOUTUBE -> {
                val id = TautanVideo.idYoutube(t) ?: error("ID YouTube tidak ditemukan")
                SumberVideo(htmlYoutube(id), "https://com.masjidlink.tv")
            }
            TautanVideo.Jenis.TIKTOK -> {
                val id = TautanVideo.idTiktok(t)
                    ?: TautanVideo.idTiktok(ikutiRedirect(t))
                    ?: error("ID TikTok tidak ditemukan")
                SumberVideo(htmlTiktok(id), "https://www.tiktok.com")
            }
            null -> error("Tautan video tidak dikenali")
        }
    }
}

private class PenghubungVideo(private val onSelesai: () -> Unit) {
    @JavascriptInterface
    fun selesai() { Handler(Looper.getMainLooper()).post { onSelesai() } }

    @JavascriptInterface
    fun status(kode: String) { Log.i("VideoUrl", "status pemutar=$kode") }

    @JavascriptInterface
    fun galat(kode: String) { Log.e("VideoUrl", "error pemutar=$kode") }
}

/**
 * Memutar video YouTube/TikTok memenuhi layar, dengan suara. [onSelesai] dipanggil saat video selesai
 * (atau gagal diputar). Bila gagal disiapkan (misalnya internet putus), mencoba lagi tiap 30 detik.
 */
@SuppressLint("SetJavaScriptEnabled", "JavascriptInterface")
@Composable
internal fun VideoUrl(tautan: String, modifier: Modifier, onSelesai: () -> Unit) {
    val sumber by produceState<SumberVideo?>(initialValue = null, tautan) {
        while (value == null) {
            value = try { PemuatVideoUrl.siapkan(tautan) } catch (e: kotlin.coroutines.cancellation.CancellationException) { throw e } catch (e: Exception) { null }
            if (value == null) delay(30_000L)
        }
    }
    val s = sumber ?: return
    val selesaiTerbaru by rememberUpdatedState(onSelesai)
    var webView: WebView? = null
    DisposableEffect(s) {
        onDispose { webView?.apply { stopLoading(); loadUrl("about:blank"); destroy() }; webView = null }
    }
    AndroidView(
        factory = { ctx ->
            WebView(ctx).apply {
                webView = this
                setBackgroundColor(android.graphics.Color.BLACK)
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.mediaPlaybackRequiresUserGesture = false
                settings.userAgentString = "Mozilla/5.0 (Linux; Android 11) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0 Safari/537.36"
                isFocusable = false
                isFocusableInTouchMode = false
                setLayerType(WebView.LAYER_TYPE_HARDWARE, null)
                webViewClient = WebViewClient()
                webChromeClient = object : WebChromeClient() {
                    private var tampilanPenuh: View? = null
                    private var callbackPenuh: WebChromeClient.CustomViewCallback? = null
                    private var lapisanPenuh: FrameLayout? = null

                    override fun onShowCustomView(view: View, callback: WebChromeClient.CustomViewCallback) {
                        val activity = ctx as? Activity ?: run { callback.onCustomViewHidden(); return }
                        if (tampilanPenuh != null) { callback.onCustomViewHidden(); return }
                        val lapisan = FrameLayout(activity).apply { setBackgroundColor(Color.BLACK) }
                        val decor = activity.findViewById<ViewGroup>(android.R.id.content)
                        (view.parent as? ViewGroup)?.removeView(view)
                        lapisan.addView(view, FrameLayout.LayoutParams(-1, -1))
                        decor.addView(lapisan, ViewGroup.LayoutParams(-1, -1))
                        tampilanPenuh = view
                        callbackPenuh = callback
                        lapisanPenuh = lapisan
                        Log.i("VideoUrl", "video fullscreen ditampilkan")
                    }

                    override fun onHideCustomView() {
                        val decor = (ctx as? Activity)?.findViewById<ViewGroup>(android.R.id.content)
                        lapisanPenuh?.let { decor?.removeView(it) }
                        tampilanPenuh = null
                        lapisanPenuh = null
                        callbackPenuh?.onCustomViewHidden()
                        callbackPenuh = null
                        Log.i("VideoUrl", "video fullscreen ditutup")
                    }

                    override fun onConsoleMessage(message: ConsoleMessage): Boolean {
                        if (message.messageLevel() == ConsoleMessage.MessageLevel.ERROR) {
                            Log.e("VideoUrl", "JS ${message.sourceId()}:${message.lineNumber()} ${message.message()}")
                        }
                        return true
                    }
                }
                addJavascriptInterface(PenghubungVideo { selesaiTerbaru() }, "Android")
                loadDataWithBaseURL(s.baseUrl, s.html, "text/html", "utf-8", null)
            }
        },
        modifier = modifier,
    )
}
