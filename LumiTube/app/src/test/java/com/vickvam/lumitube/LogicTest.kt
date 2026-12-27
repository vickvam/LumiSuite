package com.vickvam.lumitube

import com.vickvam.lumitube.yt.*
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test

class LogicTest {
    private fun release(tag: String, apk: String? = "LumiTube.apk", draft: Boolean = false) = JSONObject().put("tag_name", tag).put("draft", draft).put("body", "- baru").put(
        "assets", JSONArray().apply { if (apk != null) put(JSONObject().put("name", apk).put("size", 5).put("digest", "sha256:ab").put("browser_download_url", "https://github.com/vickvam/LumiSuite/releases/download/$tag/$apk")) })

    @Test fun findsOnlyNewerLumiTubeReleases() {
        val all = JSONArray(listOf(release("lumitube-v1.0.9"), release("lumitube-v1.0.10"), release("lumichat-v9.0.0"), release("lumitube-v2.0.0", null), release("lumitube-v3.0.0", draft = true)))
        val r = Updater.newest(all, "1.0.0")!!
        assertEquals("1.0.10", r.version); assertEquals("ab", r.sha256)
        assertNull(Updater.newest(all, "1.0.10"))
    }

    @Test fun refusesDownloadsFromElsewhere() {
        val r = release("lumitube-v5.0.0")
        r.getJSONArray("assets").getJSONObject(0).put("browser_download_url", "https://example.com/x.apk")
        assertNull(Updater.newest(JSONArray(listOf(r)), "1.0.0"))
    }

    @Test fun signsRequestsAsYouTubeExpects() {
        assertTrue(Account.hash("abc", 1700000000).matches(Regex("SAPISIDHASH 1700000000_[0-9a-f]{40}")))
        assertEquals("x=1", Account.cookie("A=b; SAPISID=x=1; C=d", "SAPISID"))
    }

    @Test fun wordsInIndonesian() {
        assertEquals("3 jam lalu", ageWords("3 hours ago")); assertEquals("1,2 jt", countWords("1.2M views")); assertEquals("1 minggu lalu", ageWords("1 week ago")); assertEquals("1,8 M", countWords("1,848,951,425 views"))
        assertEquals("0:07", clock(7.9)); assertEquals("1:02:03", clock(3723.0))
    }

    @Test fun mergeKeepsYoursFirst() = assertEquals(listOf("a", "b", "c"), merged(listOf(Clip("a", stopped = 5.0), Clip("b")), listOf(Clip("b"), Clip("a"), Clip("c"))).map { it.id })

    @Test fun picksQuality() {
        val a = Addresses(listOf(Picture("v9", 720, true, 1), Picture("h", 720, false, 2), Picture("l", 360, false, 1)), "s", 1, emptyList(), null)
        assertEquals("v9", a.pick(1080, false).url); assertEquals("h", a.pick(720, true).url); assertEquals("l", a.pick(144, false).url)
    }

    @Test fun readsStoryboards() {
        val spec = "https://i.ytimg.com/sb/x/storyboard3_L\$L/\$N.jpg?sqp=1|48#27#100#10#10#0#default#rs\$A|80#45#90#10#10#2000#M\$M#rs\$B|160#90#90#5#5#2000#M\$M#rs\$C"
        val b = YouTube.parseBoard(JSONObject().put("storyboards", JSONObject().put("playerStoryboardSpecRenderer", JSONObject().put("spec", spec))))!!
        assertEquals(160, b.w); assertEquals(5, b.cols); assertTrue(b.url.contains("L2/M\$M.jpg"))
    }

    // ---------- against the real YouTube: only with LIVE=1 ----------
    @Test fun live() {
        assumeTrue(System.getenv("LIVE") == "1")
        fun step(name: String, f: () -> Any?) = println("LIVE $name: " + runCatching(f).fold({ "ok $it" }, { "GAGAL $it / ${it.cause}" }))
        var id = "aqz-KE-bpKQ"
        step("cari") { Videos.search("big buck bunny").let { "${it.clips.size} video, ${it.channels.size} channel, lanjut=${it.more != null}, ${it.clips.first()}" } }
        step("saran") { YouTube.suggestions("resep nasi").ifEmpty { fetchBytes("https://suggestqueries.google.com/complete/search?client=firefox&ds=yt&q=nasi")?.decodeToString()?.take(200) } }
        step("topik") { Videos.topic("Musik").clips.size }
        step("beranda") { Videos.feed(emptyList(), emptyList(), emptyMap()).clips.size }
        step("shorts") { Videos.shorts("#shorts lucu").clips.let { "${it.size} ${it.firstOrNull()}" } }
        step("halaman") { Videos.page(id).let { p -> "${p.title} | ${p.channel} | ${p.related.size} terkait | komentar=${p.comments != null}" + (p.comments?.let { t -> " " + Videos.comments(t, id).list.size } ?: "") } }
        step("channel") { Videos.videosOf("UCSMOQeBJ2RAnuFungnQOxLg").clips.size }
        step("umpan") { Videos.newest("UCSMOQeBJ2RAnuFungnQOxLg").size }
        step("putar") {
            val a = YouTube.video(id)
            val p = a.pick(720, false)
            fun code(u: String) = open(u, 15000, YouTube.headersFor(u) + ("Range" to "bytes=0-99999")).let { c -> "${c.responseCode}/${runCatching { c.inputStream.readBytes().size }.getOrDefault(0)}" }
            "tinggi=${a.heights} gambar=${code(p.url)} suara=${code(a.sound)} ukuran=${p.size}+${a.soundSize} subtitle=${a.captions.size} pratinjau=${a.board != null} papan=${a.board?.let { fetchBytes(it.url.replace("\$M", "0"))?.size }}"
        }
    }
}
