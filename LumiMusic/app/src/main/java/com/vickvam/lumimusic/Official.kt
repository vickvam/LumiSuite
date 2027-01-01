package com.vickvam.lumimusic

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONObject
import kotlin.math.abs

/** YouTube's own player, the one it offers to other apps (the IFrame Player). YouTube refuses the addresses of its files now and
 *  then; that player settles everything with YouTube itself, so it goes on playing. Nothing is ever drawn over it, it keeps its
 *  own buttons, and it only plays where it's seen: those are YouTube's terms. */
object Official {
    /** Who asks, as YouTube wants to know it: the app's own name */
    const val HOST = "com.vickvam.lumimusic"
    const val HOME = "https://$HOST/"
    const val NOTE = "Lewat pemutar resmi YouTube, karena YouTube sedang menolak pemutar LumiMusic. Berhenti saat Anda keluar dari aplikasi."
    private const val REST = 20 * 60_000L
    private var since = 0L
    /** YouTube refused a moment ago: the next ones start in its player at once, without trying in vain first */
    val near get() = since > 0 && System.currentTimeMillis() - since < REST
    fun refused() { since = System.currentTimeMillis() }
    fun trust() { since = 0 }

    /** YouTube refused, and will refuse the next ones too */
    fun refusal(e: Throwable): Boolean = generateSequence(e) { it.cause }.take(6).any { it is org.schabi.newpipe.extractor.exceptions.SignInConfirmNotBotException || it is org.schabi.newpipe.extractor.exceptions.ReCaptchaException }
    /** The network is what's wrong, or the video is closed to you: no player helps there */
    fun cut(e: Throwable): Boolean = generateSequence(e) { it.cause }.take(6).any { it is java.net.UnknownHostException || it is java.net.ConnectException || it is java.net.NoRouteToHostException || it.message == com.vickvam.lumimusic.yt.MEMBERS || it.message == "Lagu ini privat" }

    /** In a test, a script that stands for YouTube's */
    var instead: String? = null

    /** What YouTube's player says when it can't, in plain words */
    fun why(code: Int) = when (code) {
        100 -> "Lagu ini sudah dihapus atau bersifat pribadi"
        101, 150 -> "Lagu ini hanya bisa diputar langsung di YouTube"
        2 -> "Tautan lagu ini tidak benar"
        -1 -> "Pemutar YouTube belum bisa dimuat. Periksa koneksi internet"
        -2 -> "Pemutar YouTube berhenti. Coba lagi"
        -3 -> "WebView2 dari Microsoft belum terpasang. Pasang dulu, lalu coba lagi"
        else -> "Pemutar YouTube belum bisa memutar lagu ini ($code)"
    }

    /** The page around it. `lumiSay` is the way back to the app. */
    fun page(o: OfficialPlayer): String {
        val id = JSONObject.quote(o.id.filter { it.isLetterOrDigit() || it == '-' || it == '_' })
        return """<!doctype html><html><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><meta name="referrer" content="strict-origin-when-cross-origin">
<style>html,body{margin:0;height:100%;background:#000;overflow:hidden}#p{position:absolute;left:0;top:0;width:100%;height:100%;border:0}</style></head><body><div id="p"></div><script>
var p=null,ready=false,want=${o.going},rate=${o.rate},loud=${o.loud};
function say(o){var s=JSON.stringify(o);try{if(window.Lumi)Lumi.say(s);else window.chrome.webview.postMessage(s)}catch(e){}}
function tell(t){if(!ready)return;var d=0,a=0,s=-1;try{d=p.getDuration()||0;a=p.getCurrentTime()||0;s=p.getPlayerState()}catch(e){}say({t:t,at:a,length:d,state:s})}
var lumi={play:function(){want=true;if(ready)p.playVideo()},pause:function(){want=false;if(ready)p.pauseVideo()},seek:function(t){if(ready)p.seekTo(t,true)},
speed:function(r){rate=r;if(ready)p.setPlaybackRate(r)},volume:function(v){loud=v;if(ready){p.setVolume(v);if(v>0)p.unMute()}}};
function onYouTubeIframeAPIReady(){p=new YT.Player('p',{width:'100%',height:'100%',videoId:$id,playerVars:{autoplay:want?1:0,playsinline:1,start:${o.at.toInt()},origin:location.origin,hl:'id',rel:0},
events:{onReady:function(){ready=true;if(loud<100)p.setVolume(loud);if(rate!=1)p.setPlaybackRate(rate);if(want)p.playVideo();else p.pauseVideo();tell('siap')},onStateChange:function(){tell('ubah')},onError:function(e){say({t:'galat',code:e.data})}}})}
setInterval(function(){tell('detik')},500);
</script>${instead?.let { "<script>$it</script>" } ?: "<script src=\"https://www.youtube.com/iframe_api\" onerror=\"say({t:'galat',code:-1})\"></script>"}</body></html>"""
    }
}

/** One video in YouTube's own player. `told` hears of every change; use on the main thread. */
class OfficialPlayer(val id: String, from: Double, val short: Boolean = false, private val told: (OfficialPlayer) -> Unit) {
    var at by mutableDoubleStateOf(from.coerceAtLeast(0.0)); private set
    var length by mutableDoubleStateOf(0.0); private set
    var ready by mutableStateOf(false); private set
    var playing by mutableStateOf(false); private set
    var ended by mutableStateOf(false); private set
    /** It's meant to play */
    var going by mutableStateOf(true); private set
    var problem by mutableStateOf<String?>(null); private set
    /** Its owner lets it be shown on YouTube only */
    var barred = false; private set
    var rate = 1f; private set
    var loud = 100; private set
    /** The way to the page, while there is one */
    var send: ((String) -> Unit)? = null
        set(v) { field = v; if (v == null) { ready = false; playing = false } }
    private var ordered = 0L
    private fun order(s: String) { ordered = System.currentTimeMillis(); send?.invoke("lumi.$s") }

    /** Halted by leaving it, not by you */
    private var halted = false
    fun hold(on: Boolean) { if (going == on) return; halted = false; going = on; ended = false; order(if (on) "play()" else "pause()") }
    fun seek(to: Double) { at = to; if (ended) { ended = false; going = true }; order("seek($to)"); if (going) order("play()") }
    fun speed(r: Float) { rate = r; order("speed($r)") }
    fun volume(v: Int) { if (v == loud) return; loud = v; send?.invoke("lumi.volume($v)") }
    /** The app went out of sight: YouTube's player isn't to be heard without being seen */
    fun halt() { if (going) { hold(false); halted = true; told(this) } }
    /** Back at it: on from there, if it was halted that way */
    fun wake() { if (halted) { hold(true); told(this) } }
    fun fail(why: String) { problem = why; playing = false; told(this) }

    fun hear(said: String) {
        val m = runCatching { JSONObject(said) }.getOrNull() ?: return
        when (val t = m.optString("t")) {
            "galat" -> { val code = m.optInt("code"); android.util.Log.w("LumiMusic", "pemutar resmi menolak $id: $code"); barred = code == 101 || code == 150; fail(Official.why(code)) }
            "siap", "ubah", "detik" -> {
                val now = System.currentTimeMillis()
                val s = m.optInt("state", -1)
                ready = true
                // what was ordered while the page was still on its way
                if (t == "siap") { if (going) order("play()") else if (s == 1) order("pause()") }
                playing = s == 1
                m.optDouble("length", 0.0).let { if (it > 0) length = it }
                // what it says right after an order is still from before
                val calm = now - ordered > 900
                val a = m.optDouble("at", 0.0)
                if (calm || abs(a - at) < 2) at = a
                if (calm && t == "ubah" || now - ordered > 2000) { if (s == 1) going = true else if (s == 2) going = false }
                if (s == 1) { problem = null; ended = false }
                if (s == 0 && t == "ubah") ended = true
                told(this)
            }
        }
    }
}
