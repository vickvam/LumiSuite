package com.vickvam.lumimusic

import com.vickvam.lumimusic.yt.*
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test

class LogicTest {
    @Test fun waterGoesOnFromWhereItWas() {
        val c = com.vickvam.lumimusic.ui.Current(1000)
        fun at(ms: Int) = 5_000_000_000L + ms * 1_000_000L
        c.flow(at(0), 1f); val o = c.turn
        c.flow(at(50), 1f); val a = c.turn; assertEquals(0.314f, a - o, 0.01f)
        // two places show it in one picture
        c.flow(at(50), 1f); assertEquals(a, c.turn, 0f)
        // unseen for a while, then on from there
        c.flow(at(9000), 1f); val b = c.turn; assertEquals(a, b, 0.4f)
        c.flow(at(9050), 0.5f); assertEquals(0.157f, c.turn - b, 0.01f)
    }

    @Test fun tokenGoesOnAddresses() {
        assertEquals("https://x/a?itag=140&pot=ab%2BC", com.vickvam.lumimusic.yt.withPoToken("https://x/a?itag=140", "ab+C"))
        assertEquals("https://x/a?pot=one", com.vickvam.lumimusic.yt.withPoToken("https://x/a?pot=one", "two"))
        assertEquals("YS6tnk1WS6M", com.vickvam.lumimusic.yt.visitorIdOf("CgtZUzZ0bmsxV1M2TSi62uHZBjIKCgJVUxIEGgAgHw%3D%3D"))
        assertTrue(com.vickvam.lumimusic.yt.isLowTrustPo("a".repeat(60)))
        assertFalse(com.vickvam.lumimusic.yt.isLowTrustPo("a".repeat(116)))
    }

    @Test fun lengths() { assertEquals(213.0, seconds("3.33")!!, 0.0); assertEquals(3723.0, seconds("1:02:03")!!, 0.0); assertNull(seconds("2026")); assertNull(seconds("283 jt")) }

    @Test fun timedWords() {
        val v = Words.timed("[ar:Tulus]\n[00:12.50]Satu\n[01:02.00][02:02.00]Dua\n[00:20.10]<00:20.10>Ti <00:20.80>ga")
        assertEquals(listOf("Satu", "Ti ga", "Dua", "Dua"), v.map { it.text }); assertEquals(122.0, v.last().at, 0.0)
        assertEquals(-1, Words.lineAt(v, 3.0)); assertEquals(1, Words.lineAt(v, 30.0))
        val back = Words.read(Words.written(Lyrics(v, "x"))); assertEquals(v, back.verses)
    }

    @Test fun wordByWord() {
        val v = Words.timed("[00:20.10]<00:20.10>Ti <00:20.80>ga<00:21.40>")[0]
        assertEquals("Ti ga", v.text); assertEquals(listOf("Ti", "ga"), v.words.map { v.text.substring(it.from, it.to) }); assertEquals(21.4, v.words[1].end, 1e-6)
        val (t, long) = Words.marked("""<tt xmlns="http://www.w3.org/ns/ttml" xmlns:ttm="http://www.w3.org/ns/ttml#metadata"><body dur="1:02.5"><div>
          <p begin="9.5" end="12.0"><span begin="9.5" end="9.9">Sa</span><span begin="9.9" end="10.2">tu</span> <span begin="10.4" end="11">dua</span><span ttm:role="x-bg"><span begin="11" end="12">(oh)</span></span></p>
          <p begin="1:01.0" end="1:02.0">Tiga</p></div></body></tt>""")
        assertEquals(62.5, long, 1e-6); assertEquals(listOf("Satu dua", "Tiga"), t.map { it.text }); assertEquals(listOf("Sa", "tu", "dua"), t[0].words.map { t[0].text.substring(it.from, it.to) })
        val l = Lyrics(t, "x"); assertTrue(l.exact); assertEquals(l.verses, Words.read(Words.written(l)).verses)
        assertEquals(1, l.sung[1].words.size)
    }

    @Test fun reckonedWords() {
        val w = Words.paced(Verse(10.0, "Aku pergi, jauh"), 12.0)
        assertEquals(3, w.size); assertEquals(10.0, w[0].at, 0.0); assertTrue(w.last().end < 12.0); assertTrue(w.zipWithNext().all { (a, b) -> a.end == b.at && a.at < a.end })
        assertEquals(4, Words.paced(Verse(0.0, "君の名は"), 4.0).size)
        // nobody sings one word for half a minute
        assertTrue(Words.paced(Verse(0.0, "Oh"), 30.0)[0].end < 2)
    }

    @Test fun sealed() { val k = RoomKey("ABCDEFGH"); assertEquals("halo", k.open(k.seal("halo"))); assertNull(RoomKey("BBCDEFGH").open(k.seal("halo"))); assertTrue(k.topic.startsWith("lumimusic/")) }

    @Test fun sharpCovers() {
        assertEquals("https://i.ytimg.com/vi/aqz-KE-bpKQ/maxresdefault.jpg", sharp("https://i.ytimg.com/vi/aqz-KE-bpKQ/hq720.jpg?sqp=x&rs=y", 1080))
        assertEquals("https://yt3.googleusercontent.com/ab=w1080-h1080-l90-rj", sharp("https://yt3.googleusercontent.com/ab=w120-h120-l90-rj", 1080))
    }

    @Test fun oggPages() {
        val o = java.io.ByteArrayOutputStream()
        val w = Ogg(o, null, About("Judul", listOf("A", "B"), "Album", "", ByteArray(150_000) { if (it == 0) -1 else 7 }))
        repeat(120) { w.packet(ByteArray(300) { i -> if (i == 0) (31 shl 3).toByte() else 1 }) }
        w.end()
        val b = java.nio.ByteBuffer.wrap(o.toByteArray()).order(java.nio.ByteOrder.LITTLE_ENDIAN)
        var at = 0; var n = 0; var last = 0L
        while (at < b.capacity()) { assertEquals("OggS", String(b.array(), at, 4)); assertEquals(n++, b.getInt(at + 18)); last = b.getLong(at + 6); val s = b.get(at + 26).toInt() and 255; at += 27 + s + (0 until s).sumOf { b.get(at + 27 + it).toInt() and 255 } }
        assertEquals(b.capacity(), at); assertEquals(120 * 960L, last); assertTrue(n > 5)
    }

    @Test fun copyNames() { assertEquals("AC_DC - Back _ Black_", Copies.named(Song("x", "Back / Black?", listOf(Link("AC/DC"))))) }

    @Test fun goesRound() {
        val q = listOf("a", "b", "x", "c", "y").mapIndexed { i, t -> Queued(i.toLong(), Song(t, t), t in "xy") }
        assertEquals(listOf("a", "b", "c"), rounds(q, 1).map { it.song.id })
        assertEquals(listOf("a", "b", "c", "y"), rounds(q, 4).map { it.song.id })
    }

    @Test fun kinds() { assertEquals("251-17", fileOf("https://x.googlevideo.com/videoplayback?itag=251&lmt=17&n=1")); assertNotEquals(fileOf("https://x/?itag=140&lmt=1"), fileOf("https://x/?itag=140&lmt=2")) }

    @Test fun refusalsInWords() { assertEquals(DENIED, whyNot(java.io.IOException("Response code: 403"))) }

    @Test fun titles() { assertEquals("Teh Hijau", Words.cleaned("Teh Hijau (Official Music Video)")); assertEquals("Lagu (feat. Ari)", Words.cleaned("Lagu (feat. Ari) [Lirik]")); assertEquals("Diri", Words.cleaned("Diri")) }

    @Test fun nearestWords() {
        fun o(d: Int, synced: String?) = JSONObject().put("duration", d).put("syncedLyrics", synced ?: JSONObject.NULL).put("plainLyrics", "a\nb")
        assertTrue(Words.best(listOf(o(400, "[00:01.00]salah"), o(241, "[00:01.00]benar")), 242.0)!!.verses[0].text == "benar")
        assertFalse(Words.best(listOf(o(242, null)), 242.0)!!.timed); assertNull(Words.best(listOf(o(500, "[00:01.00]x")), 242.0))
    }

    @Test fun covers() { assertEquals("https://lh3.googleusercontent.com/abc=w544-h544-l90-rj", sized("https://lh3.googleusercontent.com/abc=w60-h60-l90-rj", 544)); assertEquals("https://i.ytimg.com/vi/x/hq720.jpg", sized("https://i.ytimg.com/vi/x/hq720.jpg", 544)) }

    @Test fun syncKeepsYours() {
        val mine = listOf(Song("a"), Song("b"))
        assertEquals(listOf("c", "a", "b"), joined(mine, listOf(Song("a"), Song("c"), Song("d")), setOf("liked:d"), "liked") { it.id }.map { it.id })
        val p = joined(Playlist("p", "P", listOf(Song("1"), Song("2")), true), Playlist("p", "P", listOf(Song("1"), Song("9")), true, own = listOf("9"), gone = listOf("2")))
        assertEquals(listOf("1", "9"), p.songs.map { it.id })
    }

    @Test fun ownReleasesOnly() {
        fun r(tag: String) = JSONObject().put("tag_name", tag).put("assets", JSONArray().put(JSONObject().put("name", "x.apk").put("browser_download_url", "https://github.com/vickvam/LumiSuite/releases/download/$tag/x.apk")))
        assertEquals("1.0.1", Updater.newest(JSONArray().put(r("lumitube-v9.0.0")).put(r("lumimusic-v1.0.1")), "1.0.0")!!.version)
        assertNull(Updater.newest(JSONArray().put(r("lumitube-v9.0.0")), "1.0.0"))
    }

    // ---------- against the real YouTube Music: only with LIVE=1 ----------
    @Test fun live() {
        assumeTrue(System.getenv("LIVE") == "1")
        var bad = 0
        fun step(name: String, f: () -> Any?) = println("LIVE $name: " + runCatching(f).fold({ "ok $it" }, { bad++; "GAGAL $it" }))
        fun of(s: List<Shelf>) = s.joinToString { "${it.title}[${it.songs.size}/${it.cards.size}/${it.moods.size}${if (it.more != null) "+" else ""}${if (it.wide) "w" else ""}]" }
        step("beranda") { val p = Music.home(); check(p.shelves.size >= 2 && p.chips.isNotEmpty()); of(p.shelves) + " chip=${p.chips.map { it.name }} lanjut=" + of(Music.home(more = p.more).shelves) + " chip1=" + of(Music.home(p.chips[1].params).shelves) + " ${p.shelves.first { it.songs.isNotEmpty() }.songs[0]}" }
        step("jelajah") { of(Music.page("FEmusic_explore").shelves) }
        step("rilis") { of(Music.page("FEmusic_new_releases").shelves) }
        step("tangga") { of(Music.page("FEmusic_charts").shelves) }
        step("suasana") { val m = Music.page("FEmusic_moods_and_genres"); of(m.shelves) + " -> " + m.shelves[0].moods[0].let { of(Music.page(it.id, it.params).shelves) } }
        step("podcast") { of(Music.page("FEmusic_non_music_audio").shelves) }
        step("cari") { val f = Music.search("tulus", Search.All); "${f.top} ${f.topSong} | ${of(f.shelves)} ${f.shelves.flatMap { it.songs }.take(4)}" }
        step("cari lagu utama") { val f = Music.search("hati-hati di jalan tulus", Search.All); "${f.top} ${f.topSong}" }
        for (k in Search.entries.drop(1)) step("cari ${k.label}") { val f = Music.search("tulus", k); check(f.shelves.isNotEmpty()); of(f.shelves) + " ${f.shelves[0].songs.firstOrNull() ?: f.shelves[0].cards.firstOrNull()}" + f.more?.let { m -> " lanjut=" + of(Music.searchMore(m).shelves) } }
        step("saran") { Music.ideas("hati hati di").let { "${it.words} ${it.songs.size}/${it.cards.size}" } }
        step("album") { val a = Music.search("manusia tulus", Search.Albums).shelves[0].cards.first(); Music.set(a.id).let { check(it.songs.isNotEmpty()); "${it.card} by=${it.by} ${it.counts} ${it.songs.size} ${it.songs[0]} lain=${of(it.others)}" } }
        step("playlist") { val a = Music.search("top hits indonesia", Search.Picked).shelves[0].cards.first(); Music.set(a.id).let { check(it.songs.isNotEmpty()); "${it.card} by=${it.by} ${it.counts} ${it.songs.size} ${it.songs[0]} lanjut=${it.more?.let { m -> Music.songsMore(m).first.size }}" } }
        step("artis") { Music.artist("UC_DHlXllTSMB8pTC38_leFg").let { a -> "${a.name} ${a.fans} ${a.shuffle} ${a.radio} ${of(a.shelves)} -> " + a.shelves.first { it.more != null }.more } }
        step("radio") { Music.radio("5F28ye50-Kc").let { f -> check(f.songs.size > 10); "${f.songs.size} ${f.songs[1]} lirik=${f.lyrics} terkait=${f.related} lanjut=${f.more?.let { Music.followMore(it, "RDAMVM5F28ye50-Kc").songs.size }} | ${of(Music.page(f.related!!).shelves)}" } }
        step("acak") { Music.follow(null, "RDAOlR_mLBRwCJ4JLOuZV9JNWw", "wAEB8gECGAE%3D").songs.size }
        step("lirik") { val s = Song("E7kHvjvU6JY", "Hati-Hati di Jalan", listOf(Link("Tulus")), length = 242.0); Words.of(s) { Music.follow(s.id, null).lyrics }.let { "${it?.from} ${it?.timed} ${it?.verses?.size}" } }
        step("lirik per kata") { val s = Song("e-ORhEE9VVg", "Blank Space", listOf(Link("Taylor Swift")), length = 232.0); Words.of(s) { null }.let { "${it?.from} tepat=${it?.exact} ${it?.verses?.size} ${it?.verses?.count { v -> v.words.isNotEmpty() }}" } }
        step("lirik polos") { Music.lyrics(Music.follow("5F28ye50-Kc", null).lyrics!!)?.let { "${it.first.length} ${it.second}" } }
        step("video") { Music.clipOf(Song("E7kHvjvU6JY", "Hati-Hati di Jalan", listOf(Link("Tulus", "UC_DHlXllTSMB8pTC38_leFg")))) }
        step("alamat (sering ditolak di server uji)") { runCatching { YouTube.video("5F28ye50-Kc").let { "${it.sounds.map { s -> s.rate }} ${it.loud}" } }.getOrElse { "ditolak: $it" } }
        for (code in listOf("ABCDEFGH", "BBCDEFGH")) step("ruang ${Party.server(code)}") {
            val k = RoomKey(code); val up = java.util.concurrent.CountDownLatch(2); val got = java.util.concurrent.LinkedBlockingQueue<String>()
            val a = Mqtt(Party.server(code), k.topic, { if (it) up.countDown() }) { }; val b = Mqtt(Party.server(code), k.topic, { if (it) up.countDown() }) { m -> k.open(m)?.let(got::add) }
            a.connect(); b.connect(); check(up.await(15, java.util.concurrent.TimeUnit.SECONDS)) { "tidak tersambung" }
            a.send(k.seal("halo")); val x = got.poll(8, java.util.concurrent.TimeUnit.SECONDS); a.close(); b.close(); check(x == "halo") { "tidak sampai" }; x
        }
        // YouTube refuses the test servers at times, so this only tells
        println("LIVE gagal: $bad")
    }
}
