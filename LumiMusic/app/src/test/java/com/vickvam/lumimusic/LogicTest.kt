package com.vickvam.lumimusic

import com.vickvam.lumimusic.yt.*
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test

class LogicTest {
    @Test fun lengths() { assertEquals(213.0, seconds("3.33")!!, 0.0); assertEquals(3723.0, seconds("1:02:03")!!, 0.0); assertNull(seconds("2026")); assertNull(seconds("283 jt")) }

    @Test fun timedWords() {
        val v = Words.timed("[ar:Tulus]\n[00:12.50]Satu\n[01:02.00][02:02.00]Dua\n[00:20.10]<00:20.10>Ti <00:20.80>ga")
        assertEquals(listOf("Satu", "Ti ga", "Dua", "Dua"), v.map { it.text }); assertEquals(122.0, v.last().at, 0.0)
        assertEquals(-1, Words.lineAt(v, 3.0)); assertEquals(1, Words.lineAt(v, 30.0))
        val back = Words.read(Words.written(Lyrics(v, "x"))); assertEquals(v, back.verses)
    }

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
        step("lirik polos") { Music.lyrics(Music.follow("5F28ye50-Kc", null).lyrics!!)?.let { "${it.first.length} ${it.second}" } }
        step("video") { Music.clipOf(Song("E7kHvjvU6JY", "Hati-Hati di Jalan", listOf(Link("Tulus", "UC_DHlXllTSMB8pTC38_leFg")))) }
        step("alamat (sering ditolak di server uji)") { runCatching { YouTube.video("5F28ye50-Kc").let { "${it.sounds.map { s -> s.rate }} ${it.loud}" } }.getOrElse { "ditolak: $it" } }
        // YouTube refuses the test servers at times, so this only tells
        println("LIVE gagal: $bad")
    }
}
