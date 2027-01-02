// The PO Token, wired the way Flow (github.com/Flow-Tube/Flow, GPL-3.0) does it: the generators and page minter are
// taken from there as they are (PoTokenWebView, PoTokenGenerator, PagePoToken, PageBootstrap, JavaScriptUtil); this file
// is the bridge from them to the synchronous TokenSource that YouTube.kt asks. Idea and code: Flow and Metrolist.
package com.vickvam.lumimusic.yt

import android.annotation.SuppressLint
import android.content.Context
import android.os.Looper
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull

@SuppressLint("StaticFieldLeak")
object PoTokens : TokenSource {
    private lateinit var ctx: Context
    private const val TAG = "LumiMusic"

    fun start(context: Context) { ctx = context.applicationContext }

    /** What went wrong the last time, in a few words, for the notes and the tests. */
    @Volatile var lastError: String? = null
        private set

    /** Refused by YouTube: the next token starts from a new page and a new attestation. The players say this on the main
     *  thread, which the WebView needs too: so it is only noted here, and never waited for. */
    override fun refused() {
        PagePoToken.discardAll()
        PoTokenGenerator.discard()
    }

    /** Prepares a page attestation before the first video is asked for. */
    fun warm() { runCatching { runBlocking { PoTokenGenerator.prewarmWebClient(YouTube.visitorId()) } } }

    /**
     * Tokens for [videoId]: the player token comes from the home page's own challenge (PagePoToken, bound to the page's
     * visitor and client version, which is the one GVS attests for a whole session), and the streaming token from the
     * shared BotGuard session bound to the 11-character visitor id. Falls back to the shared session's pair for the
     * player token too if the page path is unavailable, as Flow did before the page path existed.
     */
    override fun pair(videoId: String): PoTokenPair? = runCatching {
        check(Looper.myLooper() != Looper.getMainLooper()) { "token diminta di thread utama" }
        val visitor = YouTube.visitorId()
        val page = runCatching { runBlocking { withTimeoutOrNull(20_000) { PagePoToken.forClient("WEB")?.mint(videoId) } } }.getOrNull()
        val shared = runCatching { runBlocking { withTimeoutOrNull(20_000) { PoTokenGenerator.getWebClientPoTokenSuspend(videoId, visitor) } } }.getOrNull()
        val player = page?.token ?: shared?.playerRequestPoToken
        val stream = shared?.streamingDataPoToken ?: page?.token
        if (player.isNullOrEmpty() || stream.isNullOrEmpty()) {
            lastError = "player=${player?.length ?: 0} stream=${stream?.length ?: 0}"
            null
        } else PoTokenPair(
            player = player,
            stream = stream,
            visitorData = page?.visitorData ?: visitor,
            clientVersion = page?.clientVersion.orEmpty(),
        )
    }.onFailure { lastError = "${it.javaClass.simpleName}: ${it.message}"; android.util.Log.w(TAG, "po token: $lastError") }.getOrNull()
}
