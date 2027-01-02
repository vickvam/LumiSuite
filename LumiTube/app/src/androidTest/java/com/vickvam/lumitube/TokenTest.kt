package com.vickvam.lumitube

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.vickvam.lumitube.yt.PoTokens
import com.vickvam.lumitube.yt.YouTube
import com.vickvam.lumitube.yt.visitorIdOf
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Makes a real PO Token in the phone's own WebView, then asks YouTube for a video's addresses with it. */
@RunWith(AndroidJUnit4::class)
class TokenTest {
    @Test fun tokenOpensTheStream() {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        PoTokens.start(ctx)
        YouTube.tokens = PoTokens
        val visitor = YouTube.visitorId()
        val pair = PoTokens.pair("aqz-KE-bpKQ")
        println("LUMI token: pair=${pair != null} player=${pair?.player?.length} stream=${pair?.stream?.length} visitor=${visitorIdOf(visitor) != null} why=${PoTokens.lastError}")
        assertTrue("token tidak dibuat: ${PoTokens.lastError}", pair != null && pair.player.length > 20)
        val a = YouTube.video("aqz-KE-bpKQ")
        fun code(u: String) = com.vickvam.lumitube.yt.open(u, 15_000, YouTube.headersFor(u) + ("Range" to "bytes=0-2047")).let { c -> c.responseCode }
        println("LUMI token: heights=${a.heights} gambar=${code(a.pick(720, false).url)} suara=${code(a.sound)} pot=${"pot=" in a.sound}")
        assertTrue(code(a.sound) in 200..299)
    }
}
