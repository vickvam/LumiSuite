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

    @Test fun waterGoesOnFromWhereItWas() {
        val c = com.vickvam.lumitube.ui.Current(1000)
        fun at(ms: Int) = 5_000_000_000L + ms * 1_000_000L
        c.flow(at(0), 1f); val o = c.turn
        c.flow(at(50), 1f); val a = c.turn; assertEquals(0.314f, a - o, 0.01f)
        // two places show it in one picture
        c.flow(at(50), 1f); assertEquals(a, c.turn, 0f)
        // unseen for a while, then on from there
        c.flow(at(9000), 1f); val b = c.turn; assertEquals(a, b, 0.4f)
        c.flow(at(9050), 0.5f); assertEquals(0.157f, c.turn - b, 0.01f)
    }

    @Test fun findsOnlyNewerLumiTubeReleases() {
        val all = JSONArray(listOf(release("lumitube-v1.0.9"), release("lumitube-v1.0.10"), release("lumichat-v9.0.0"), release("lumitube-v2.0.0", null), release("lumitube-v3.0.0", draft = true)))
        val r = Updater.newest(all, "1.0.0")!!
        assertEquals("1.0.10", r.version); assertEquals("ab", r.sha256)
        assertNull(Updater.newest(all, "1.0.10"))
    }

    @Test fun aPlaylistStaysWithItsOwnVideos() {
        val (a, b, c) = listOf(Clip("a"), Clip("b"), Clip("c"))
        val l = Lineup.of("Sore", listOf(a, b, c, a))
        assertEquals(3, l.clips.size)
        assertEquals("b", l.after("a", false)?.id); assertNull(l.after("c", false)); assertEquals("a", l.after("c", true)?.id)
        assertNull(l.before("a", false)); assertEquals("c", l.before("a", true)?.id); assertEquals("a", l.before("b", true)?.id)
        val m = l.turn("b")
        assertEquals("b", m.clips.first().id); assertEquals(setOf("a", "b", "c"), m.clips.map { it.id }.toSet()); assertEquals(3, m.clips.size)
        assertEquals(listOf("a", "b", "c"), m.turn("c").clips.map { it.id })
        assertEquals(listOf("a", "d", "b", "c"), l.with(Clip("d"), "a", true).clips.map { it.id }); assertEquals(listOf("b", "a", "c"), l.with(a, "b", true).clips.map { it.id })
        assertEquals(listOf("c", "b", "a"), l.arranged(listOf(c, b, a)).turn("a").turn("a").clips.map { it.id })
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

    @Test fun datesOfTheHistory() {
        val zone = java.time.ZoneId.of("Asia/Jakarta")
        val now = java.time.ZonedDateTime.of(2026, 12, 27, 13, 0, 0, 0, zone).toEpochSecond() // a Sunday
        fun day(h: String) = dayOf(h, now, zone).let { if (it == 0L) null else java.time.Instant.ofEpochSecond(it).atZone(zone).toLocalDate().toString() }
        assertEquals("2026-12-27", day("Today")); assertEquals("2026-12-26", day("Yesterday")); assertEquals("2026-12-22", day("Tuesday")); assertEquals("2026-11-03", day("Nov 3")); assertEquals("2025-12-20", day("Dec 20, 2025")); assertNull(day("Videos"))
        assertEquals("Kemarin", com.vickvam.lumitube.ui.dayWords(dayOf("Yesterday", now, zone), java.time.LocalDate.of(2026, 12, 27), zone))
    }

    @Test fun historiesJoin() {
        val l = mergedHistory(listOf(Clip("a", stopped = 50.0, seen = 100), Clip("b", seen = 90)), listOf(Clip("a", seen = 200), Clip("c", seen = 95), Clip("b", seen = 10)))
        assertEquals(listOf("a", "c", "b"), l.map { it.id }); assertEquals(50.0, l[0].stopped, 0.0)
    }

    @Test fun soundIsTheOriginal() {
        fun f(name: String, main: Boolean, tags: String) = JSONObject().put("url", "https://x/?xtags=" + java.net.URLEncoder.encode(tags, "UTF-8") + "&a=1").put("audioTrack", JSONObject().put("displayName", name).put("audioIsDefault", main))
        val dub = f("Indonesian", true, "acont=dubbed-auto:lang=id"); val own = f("English (US) original", false, "acont=original:lang=en-US")
        assertEquals(listOf(own), YouTube.original(listOf(dub, own)))
        assertEquals(1, YouTube.original(listOf(JSONObject().put("url", "u"))).size)
    }

    @Test fun indonesianSubtitlesAreAdded() {
        val l = withTranslation(listOf(Caption("en", "English", false, "https://www.youtube.com/api/timedtext?v=1")))
        assertEquals("id", l[0].lang); assertTrue(l[0].url.endsWith("&tlang=id"))
        assertEquals(1, withTranslation(listOf(Caption("id", "Indonesia", false, "u"))).size)
    }

    @Test fun linksLeadSomewhere() {
        assertEquals(com.vickvam.lumitube.yt.Target.Video("aqz-KE-bpKQ", 90.0), target("https://youtu.be/aqz-KE-bpKQ?si=x&t=90"))
        assertEquals(com.vickvam.lumitube.yt.Target.Video("aqz-KE-bpKQ", 65.0), target("https://m.youtube.com/watch?v=aqz-KE-bpKQ&t=1m5s"))
        assertEquals(com.vickvam.lumitube.yt.Target.Video("aqz-KE-bpKQ", 0.0), target("https://youtube.com/shorts/aqz-KE-bpKQ?feature=share"))
        assertEquals(com.vickvam.lumitube.yt.Target.Page("https://www.youtube.com/@GadgetIn"), target("https://www.youtube.com/@GadgetIn?si=abc"))
        assertEquals(com.vickvam.lumitube.yt.Target.Set("PLrAXtmErZgOeiKm4sgNOknGvNjby9efdf"), target("https://www.youtube.com/playlist?list=PLrAXtmErZgOeiKm4sgNOknGvNjby9efdf"))
        assertNull(target("https://example.com/watch?v=aqz-KE-bpKQ"))
    }

    @Test fun readsBroadcasts() {
        val master = "#EXTM3U\n#EXT-X-MEDIA:TYPE=AUDIO,GROUP-ID=\"a\",DEFAULT=YES,URI=\"/snd.m3u8\"\n#EXT-X-STREAM-INF:BANDWIDTH=1,CODECS=\"avc1.4d,mp4a.40\",RESOLUTION=1280x720\n720.m3u8\n#EXT-X-STREAM-INF:BANDWIDTH=2,CODECS=\"avc1.4d\",RESOLUTION=1920x1080,AUDIO=\"a\"\n1080.m3u8\n#EXT-X-STREAM-INF:CODECS=\"vp09.0\",RESOLUTION=1280x720\nv.m3u8"
        val v = M3u.variants(master, "https://h/x/m.m3u8")
        assertEquals("https://h/x/720.m3u8", M3u.choose(v, 720).url); assertEquals("https://h/snd.m3u8", M3u.choose(v, 1080).audio)
        val p = M3u.pieces("#EXTM3U\n#EXT-X-TARGETDURATION:5\n#EXT-X-MEDIA-SEQUENCE:41\n#EXTINF:5.0,\na.ts\n#EXTINF:4.5,\nb.ts\n#EXT-X-ENDLIST", "https://h/x/p.m3u8")
        assertEquals(listOf(41L, 42L), p.all.map { it.number }); assertTrue(p.over); assertEquals("https://h/x/b.ts", p.all[1].url)
    }

    @Test fun broadcastsAreKnownAsSuch() {
        // the pieces of a broadcast look like files, but have no end
        val pieces = """{"playabilityStatus":{"status":"OK","liveStreamability":{}},"videoDetails":{"videoId":"abc"},"streamingData":{"adaptiveFormats":[{"mimeType":"video/mp4; codecs=\"avc1\"","url":"https://a","width":640,"height":360,"targetDurationSec":5},{"mimeType":"audio/mp4","url":"https://b"}]}}"""
        assertNull(YouTube.read(JSONObject(pieces)))
        val list = JSONObject(pieces).apply { getJSONObject("streamingData").put("hlsManifestUrl", "https://m/x.m3u8") }
        assertEquals("https://m/x.m3u8", YouTube.read(list)!!.hls)
        val film = JSONObject(pieces).apply { remove("playabilityStatus"); getJSONObject("streamingData").getJSONArray("adaptiveFormats").getJSONObject(0).remove("targetDurationSec") }
        assertNull(YouTube.read(film)!!.hls)
    }

    @Test fun tagsAndPlaylists() {
        assertEquals(listOf("#gatos", "#humor_id"), tags("Gatos #gatos #humor_id a#b #1x&").map { (it.second as Link.Tag).words }.take(2))
        val old = Playlist("p", "a", listOf(Clip("1"), Clip("9")), true, listOf("9"))
        assertEquals(listOf("1", "2", "9"), joined(Playlist("p", "a", listOf(Clip("1"), Clip("2")), true), old).clips.map { it.id })
        assertEquals(emptyList<String>(), joined(Playlist("p", "a", listOf(Clip("9")), true), old).added)
    }

    @Test fun proposalsAreNotInThePlaylist() {
        fun video(id: String, list: String?) = """{"lockupViewModel":{"contentId":"$id","contentType":"LOCKUP_CONTENT_TYPE_VIDEO","contentImage":{"thumbnailBadgeViewModel":{"text":"3:38"}},"metadata":{"lockupMetadataViewModel":{"title":{"content":"t$id"}}},"rendererContext":{"commandContext":{"onTap":{"innertubeCommand":{"watchEndpoint":{"videoId":"$id"${if (list == null) "" else ",\"playlistId\":\"$list\""}}}}}}}}"""
        val a = JSONObject("""{"contents":[${video("aaaaaaaaaaa", "PL1")},${video("bbbbbbbbbbb", "PL1")},${video("ccccccccccc", null)}]}""")
        assertEquals(listOf("aaaaaaaaaaa", "bbbbbbbbbbb"), Videos.listed(a, "PL1").map { it.id })
        assertEquals(3, Videos.listed(a, "PL2").size)
        val out = Playlist("p", "a", listOf(Clip("1")), true, removed = listOf("2"))
        assertEquals(listOf("1", "3"), joined(Playlist("p", "a", listOf(Clip("1"), Clip("2"), Clip("3")), true), out).clips.map { it.id })
    }

    @Test fun whatYouTookOutStaysOut() {
        val old = Library(later = listOf(Clip("a"), Clip("b")), history = listOf(Clip("h", seen = 100), Clip("i", seen = 100)))
        val new = noted(old, old.copy(later = listOf(Clip("a")), history = listOf(Clip("i", seen = 100))), 500_000)
        assertEquals(listOf("c", "a"), new.withNew("later", new.later, listOf(Clip("b"), Clip("c"), Clip("a"))).map { it.id })
        assertEquals(listOf("i"), new.unseen(listOf(Clip("h", seen = 100), Clip("i", seen = 100))).map { it.id })
        // watched again since then
        assertEquals(1, new.unseen(listOf(Clip("h", seen = 600))).size)
        // put in again by you
        assertEquals(false, "later:b" in noted(new, new.copy(later = listOf(Clip("b"), Clip("a"))), 600_000).dropped)
        assertEquals(0, noted(old, old.copy(history = emptyList()), 500_000).unseen(old.history).size)
    }

    @Test fun yourOrderStays() {
        val old = Playlist("p", "a", listOf(Clip("3"), Clip("1")), true, order = listOf("3", "1"))
        assertEquals(listOf("3", "1", "2"), joined(Playlist("p", "a", listOf(Clip("1"), Clip("2"), Clip("3")), true), old).clips.map { it.id })
    }

    @Test fun roomsAreSealed() {
        val k = RoomKey("ABCD2345")
        assertEquals("halo", RoomKey("ABCD2345").open(k.seal("halo"))); assertNull(RoomKey("ABCD2346").open(k.seal("halo"))); assertNotEquals(k.topic, RoomKey("ABCD2346").topic)
    }

    // ---------- against the real YouTube: only with LIVE=1 ----------
    @Test fun live() {
        assumeTrue(System.getenv("LIVE") == "1")
        fun step(name: String, f: () -> Any?) = println("LIVE $name: " + runCatching(f).fold({ "ok $it" }, { "GAGAL $it / ${it.cause}" }))
        var id = "aqz-KE-bpKQ"
        step("cari") { Videos.searchAll("gadgetin").let { f -> "${f.clips.size} video, ${f.channels.map { it.name }}, ${f.shorts.size} shorts, ${f.sets.size} playlist, segmen=${f.clips.map { it.segments.size }}, pilihan=${f.chips.keys}, ${f.clips.first().segments.take(2)}" } }
        step("cari chip") { Videos.searchAll("gadgetin").chips["Recently uploaded"]!!.let { Videos.searchOn(it) }.clips.take(3).map { it.title + "/" + it.age } }
        step("cari shorts") { Videos.searchFor("gadgetin", "EgIQCQ==").let { f -> "${f.shorts.size} ${f.clips.size}" } }
        step("cari live") { Videos.searchFor("berita live", "EgJAAQ==").clips.take(2) }
        step("cari playlist") { Videos.searchFor("dangdut", "EgIQAw==").sets.take(2) }
        step("saran") { YouTube.suggestions("resep nasi").size }
        step("topik") { Videos.topic("Musik").clips.size }
        step("shorts") { Videos.shorts("#shorts lucu").clips.let { "${it.size} ${it.first()}" } }
        step("aliran shorts") { val a = Videos.reels(null, false); val b = Videos.reels(a.more, false); val c = Videos.reels(b.more, false); "${a.clips.size}+${b.clips.size}+${c.clips.size} ${b.clips.take(2)}" }
        step("halaman") { Videos.page("xpP57cI4Tmo").let { p -> "${p.title} | ${p.related.size} terkait | bab=${p.chapters.size}/${p.chapters.mapNotNull { it.picture?.substringBefore('?') }.distinct().size} ${p.chapters.getOrNull(1)} | " + (p.comments?.let { t -> Videos.comments(t, "xpP57cI4Tmo").let { c -> "${c.count} ${c.list.size} balasan=" + c.list.firstOrNull { it.replies != null }?.replies?.let { r -> r.first + Videos.comments(r.second, "xpP57cI4Tmo").list.size } } } ?: "") } }
        val gi = Videos.channel("UC1dI4tO13ApuSX0QeX8pHng")
        step("channel") { "${gi.count} ${gi.verified} ${gi.tabs.map { it.first }} rak=${gi.shelves.map { it.title + ":" + it.clips.size + "/" + it.shorts.size }} ${gi.link}" }
        for ((t, p) in gi.tabs) step("bagian $t") { Videos.partOf(gi.channel, p, false).let { s -> "video=${s.clips.size} shorts=${s.shorts.size} set=${s.sets.size} post=${s.posts.size} lanjut=${s.more != null}" + (s.more?.let { m -> Videos.partOf(gi.channel, m, true).let { " +${it.clips.size}/${it.shorts.size}/${it.sets.size}/${it.posts.size}" } } ?: "") } }
        for ((t, p) in gi.tabs) step("urutan $t") { Videos.partOf(gi.channel, p, false).let { s -> "${s.orders.map { it.first }} " + s.orders.lastOrNull()?.let { o -> Videos.partOf(gi.channel, o.second, true).let { n -> "${n.clips.size}/${n.shorts.size} ${n.clips.take(2).map { it.age }} ${n.shorts.firstOrNull()} lanjut=${n.more?.let { Videos.partOf(gi.channel, it, true).let { x -> x.clips.size + x.shorts.size } }}" } } } }
        step("urutan shorts tekotok") { Videos.channel(Videos.search("tekotok").channels.first().id).let { c -> Videos.partOf(c.channel, c.tabs.first { it.first == ChannelTab.Shorts }.second, false).let { s -> "${s.orders.map { it.first }} " + s.orders.lastOrNull()?.let { o -> Videos.partOf(c.channel, o.second, true).let { n -> "${n.shorts.size} ${n.shorts.take(2).map { it.title }} bukan=${s.shorts.take(2).map { it.title }}" } } } } }
        step("cari di channel") { Videos.searchIn(gi.channel, "iphone").let { f -> "${f.clips.size} ${f.shorts.size} ${f.sets.size} ${f.clips.take(2).map { it.title + "/" + it.age }} ${f.shorts.firstOrNull()} +" + f.more?.let { Videos.searchIn(gi.channel, "iphone", it).let { n -> "${n.clips.size}/${n.shorts.size}" } } } }
        step("shorts tekotok") { Videos.channel(Videos.search("tekotok").channels.first().id).let { c -> Videos.partOf(c.channel, c.tabs.first { it.first == ChannelTab.Shorts }.second, false).let { s -> "${s.shorts.size} ${s.shorts.first()} +" + s.more?.let { Videos.partOf(c.channel, it, true).shorts.size } } } }
        step("pelanggan") { Videos.search("tekotok").channels.first().id.let { id -> Videos.videosOf(id).clips.filter { it.members }.map { it.title } } }
        step("alamat") { Videos.channelAt("https://www.youtube.com/@GadgetIn") }
        step("obrolan") { val id = Videos.searchFor("berita live streaming", "EgJAAQ==").clips.first { it.live }.id; val p = Videos.page(id); val t = Videos.talk(p.chat!!); "$id live=${p.live} pilihan=${t.orders.map { o -> Videos.talk(o).list.size }} lanjut=${Videos.talk(t.more!!).list.size} pesan=${t.list.size} tunggu=${t.waitMs} " + t.list.takeLast(3).map { m -> m.name + ":" + m.parts + m.role } }
        step("tautan deskripsi") { Videos.page("xpP57cI4Tmo").links.map { it.second }.groupBy { it::class.simpleName }.mapValues { it.value.size } }
        step("shorts foto profil") { Videos.shorts("#shorts kucing").clips.take(6).map { c -> Videos.page(c.id).let { p -> p.channel + "=" + (p.avatar != null) } } }
        step("playlist") { val id = "PLbUHgBJmETy1PsqGoYj0RLZsGKUVa57X1"; val l = Videos.playlist(id); "${l.first} ${l.second.size} | saran=${Videos.fitting(l.second).map { it.title }} | terkait=${Videos.setsLike(l.first, id).map { it.name }}" }
        step("channel live") { val c = Videos.searchFor("berita live streaming", "EgJAAQ==").clips.first { it.live }; "${c.channel}: ${Videos.onAir(c.channelId)} pinkfong=${Videos.onAir("UCcdwLMPsaU2ezNSJU1nFoBQ")} gadgetin=${Videos.onAir("UC1dI4tO13ApuSX0QeX8pHng")}" }
        step("pembaruan") { "${Updater.published("0.9.0")} | ${Updater.published("99.0.0")}" }
        step("terbaru") { Videos.latest("UC1dI4tO13ApuSX0QeX8pHng", System.currentTimeMillis() / 1000).size }
        for (code in listOf("ABCDEFGH", "BBCDEFGH")) step("ruang ${Party.server(code)}") {
            val k = RoomKey(code + System.nanoTime()); val got = java.util.concurrent.LinkedBlockingQueue<String>(); val up = java.util.concurrent.CountDownLatch(2)
            val a = Mqtt(Party.server(code), k.topic, { if (it) up.countDown() }) { b -> k.open(b)?.let { got += "a:$it" } }; val b = Mqtt(Party.server(code), k.topic, { if (it) up.countDown() }) { m -> k.open(m)?.let { got += "b:$it" } }
            a.connect(); b.connect(); val ok = up.await(20, java.util.concurrent.TimeUnit.SECONDS)
            val t = System.nanoTime(); a.send(k.seal("halo " + "x".repeat(300))); val m = listOf(got.poll(10, java.util.concurrent.TimeUnit.SECONDS), got.poll(10, java.util.concurrent.TimeUnit.SECONDS)).map { it?.take(6) }
            a.close(); b.close(); "tersambung=$ok pesan=$m ${(System.nanoTime() - t) / 1000000} ms"
        }
        step("putar") {
            val a = YouTube.video(id)
            val p = a.pick(720, false)
            fun code(u: String) = open(u, 15000, YouTube.headersFor(u) + ("Range" to "bytes=0-99999")).let { c -> "${c.responseCode}/${runCatching { c.inputStream.readBytes().size }.getOrDefault(0)}" }
            "tinggi=${a.heights} gambar=${code(p.url)} suara=${code(a.sound)} ukuran=${p.size}+${a.soundSize} subtitle=${a.captions.size} pratinjau=${a.board != null} papan=${a.board?.let { fetchBytes(it.url.replace("\$M", "0"))?.size }}"
        }
    }

    @Test fun phoneAndTelevisionAgree() {
        val door = java.net.ServerSocket(0)
        val tv = java.util.concurrent.CompletableFuture.supplyAsync { door.accept().use { c -> val h = Handshake.answer(c.getInputStream(), c.getOutputStream()); val got = h.receive(c.getInputStream()); h.send(c.getOutputStream(), "ok"); h.digits to got } }
        java.net.Socket("127.0.0.1", door.localPort).use { c ->
            val h = Handshake.ask(c.getInputStream(), c.getOutputStream())
            h.send(c.getOutputStream(), "SAPISID=a/b; LOGIN_INFO=x=y")
            assertEquals("ok", h.receive(c.getInputStream()))
            assertEquals(6, h.digits.length); assertEquals(h.digits to "SAPISID=a/b; LOGIN_INFO=x=y", tv.get())
        }
    }
    @Test fun somebodyBetweenIsSeen() {
        // one who answers the phone and calls the television himself ends up with other digits on each side
        val a = java.net.ServerSocket(0); val b = java.net.ServerSocket(0)
        val phone = java.util.concurrent.CompletableFuture.supplyAsync { java.net.Socket("127.0.0.1", a.localPort).use { Handshake.ask(it.getInputStream(), it.getOutputStream()).digits } }
        val tv = java.util.concurrent.CompletableFuture.supplyAsync { b.accept().use { Handshake.answer(it.getInputStream(), it.getOutputStream()).digits } }
        val seen = a.accept().use { Handshake.answer(it.getInputStream(), it.getOutputStream()).digits }
        val shown = java.net.Socket("127.0.0.1", b.localPort).use { Handshake.ask(it.getInputStream(), it.getOutputStream()).digits }
        assertEquals(seen, phone.get()); assertEquals(shown, tv.get()); assertNotEquals(phone.get(), tv.get())
    }

    @Test fun tokenGoesOnAddresses() {
        assertEquals("https://x/a?itag=140&pot=ab%2BC", com.vickvam.lumitube.yt.withPoToken("https://x/a?itag=140", "ab+C"))
        assertEquals("https://x/a?pot=t", com.vickvam.lumitube.yt.withPoToken("https://x/a", "t"))
        // never twice: the address may already carry one
        assertEquals("https://x/a?pot=one", com.vickvam.lumitube.yt.withPoToken("https://x/a?pot=one", "two"))
        assertEquals("https://x/a?pot=t", com.vickvam.lumitube.yt.withPoToken("https://x/a?pot=t", ""))
    }

    @Test fun readsVisitorAndTokens() {
        // "CgtZUzZ0bmsxV1M2TSi62uHZBjIKCgJVUxIEGgAgHw==": field 1 is the 11 characters "YS6tnk1WS6M"
        assertEquals("YS6tnk1WS6M", com.vickvam.lumitube.yt.visitorIdOf("CgtZUzZ0bmsxV1M2TSi62uHZBjIKCgJVUxIEGgAgHw%3D%3D"))
        assertEquals("YS6tnk1WS6M", com.vickvam.lumitube.yt.visitorIdOf("CgtZUzZ0bmsxV1M2TSi62uHZBjIKCgJVUxIEGgAgHw=="))
        assertNull(com.vickvam.lumitube.yt.visitorIdOf(""))
        assertNull(com.vickvam.lumitube.yt.visitorIdOf("bukan base64 !!"))
        assertFalse(com.vickvam.lumitube.yt.isLowTrustPo("a".repeat(116)))
        assertTrue(com.vickvam.lumitube.yt.isLowTrustPo("a".repeat(60)))
        // a token decodes to bytes: url-safe, with '.' standing for padding
        assertEquals("ab>", String(com.vickvam.lumitube.yt.tokenBytes("YWI-")))
    }

    @Test fun wholePictures() {
        fun b(vararg n: Int) = ByteArray(n.size) { n[it].toByte() }
        val sidx = b(0, 0, 0, 56) + "sidx".toByteArray() + b(0, 0, 0, 0, 0, 0, 0, 1, 0, 0, 3, 232, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 2) + b(0, 0, 1, 0, 0, 0, 20, 0, 0x90, 0, 0, 0) + b(0, 0, 1, 0, 0, 0, 20, 0, 0x90, 0, 0, 0)
        assertEquals(listOf(0L, 5120L), com.vickvam.lumitube.yt.Cuts.read(sidx))
        val point = { t: Int -> b(0xBB, 0x89, 0xB3, 0x82, t shr 8, t and 255, 0xB7, 0x83, 0xF7, 0x81, 1) }
        assertEquals(listOf(0L, 5338L), com.vickvam.lumitube.yt.Cuts.read(b(0x1C, 0x53, 0xBB, 0x6B, 0x96) + point(0) + point(5338)))
    }
}
