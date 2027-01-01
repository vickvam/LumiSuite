package com.vickvam.lumibox.api

import com.vickvam.lumibox.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.security.MessageDigest
import java.util.TimeZone
import java.util.concurrent.ConcurrentHashMap

/**
 * MovieBox as a LumiBox catalogue. The pages come from the same JSON API the MovieBox web player
 * talks to (`h5-api.aoneroom.com/wefeed-h5api-bff`), with a visitor token the server hands out on
 * the first call. The video comes from the encrypted play/v2 handshake in [PlayV2]; the media CDN
 * asks for the Android app's user agent and no Referer. Requests are dressed as the official
 * clients, and nothing is signed in or stored here.
 */
class Api : Source {
    private val bases = listOf(
        "https://h5-api.aoneroom.com/wefeed-h5api-bff",
        "https://moviebox26.com/wefeed-h5api-bff",
        "https://officialmoviebox.com/wefeed-h5api-bff",
        "https://netfilm.world/wefeed-h5api-bff",
        "https://mzfi.me/wefeed-h5api-bff",
    )
    @Volatile private var bestBase: String? = bases.first()
    private val site = "moviebox.ph"
    private val browser = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/148.0.0.0 Safari/537.36"
    private val jsonType = "application/json".toMediaType()

    @Volatile private var token: String? = null
    private val tokenLock = Any()
    @Volatile private var lastHome: JSONObject? = null
    @Volatile private var lastHomeAt = 0L
    private val detailCache = ConcurrentHashMap<String, Cache>()
    private val genreIds = ConcurrentHashMap<String, String>()
    private data class Cache(val at: Long, val data: JSONObject)
    private data class Reply(val status: Int, val json: JSONObject?, val user: String? = null, val cookies: List<String> = emptyList())

    override val name = "MovieBox"

    private suspend fun <T> io(block: () -> T): T = withContext(Dispatchers.IO) { block() }

    // ---------- the catalogue ----------

    override suspend fun home(): Home = io {
        val root = lastHome?.takeIf { System.currentTimeMillis() - lastHomeAt < 2500 } ?: bff("/home")
        val data = root.optJSONObject("data") ?: throw IOException("Katalog MovieBox belum bisa dibuka. Coba lagi.")
        val ops = data.optJSONArray("operatingList") ?: JSONArray()
        val heroes = mutableListOf<Film>()
        val shelves = mutableListOf<Shelf>()
        for (i in 0 until ops.length()) {
            val op = ops.optJSONObject(i) ?: continue
            val type = op.optString("type")
            if (type == "BANNER") {
                val banner = op.optJSONObject("banner")
                val arr = banner?.optJSONArray("items") ?: banner?.optJSONArray("banners") ?: continue
                for (j in 0 until arr.length()) {
                    if (heroes.size >= 6) break
                    val item = arr.optJSONObject(j) ?: continue
                    val sub = item.optJSONObject("subject")
                    val wide = item.optJSONObject("image")?.optString("url")?.takeIf { it.startsWith("https://") }
                    val f = sub?.let { film(it, wide) } ?: film(item, wide)
                    if (f != null && heroes.none { it.id == f.id }) heroes += f
                }
            } else if (type.startsWith("SUBJECTS")) {
                val arr = op.optJSONArray("subjects") ?: continue
                val title = topic(op.optString("title").trim().ifEmpty { "Pilihan" })
                val films = arr.list().mapNotNull { film(it) }.distinctBy { it.id }
                if (films.isNotEmpty() && shelves.none { it.title == title }) shelves += Shelf(title, films)
            }
        }
        // what is being watched on MovieBox right now, as its own topic
        val trending = runCatching {
            bff("/subject/trending", query = mapOf("page" to "1", "perPage" to "20"))
                .optJSONObject("data")?.optJSONArray("subjectList")?.list()?.mapNotNull { film(it) }?.distinctBy { it.id }.orEmpty()
        }.getOrElse { emptyList() }
        if (trending.isNotEmpty()) shelves.add(0, Shelf("Film Trending di Indonesia", trending))
        if (heroes.isEmpty()) heroes += (shelves.firstOrNull()?.films ?: emptyList()).take(6)
        if (shelves.isEmpty() && heroes.isEmpty()) throw IOException("Katalog MovieBox sedang kosong. Coba lagi.")
        Home(heroes, shelves.take(18))
    }

    override suspend fun genres(): List<String> = io {
        val out = LinkedHashSet<String>()
        for (channel in listOf(1, 2)) {
            runCatching {
                val types = bff("/filter", query = mapOf("channelId" to channel.toString()))
                    .optJSONObject("data")?.optJSONObject("filterItemsData")?.optJSONArray("typeList") ?: return@runCatching
                for (i in 0 until types.length()) {
                    val list = types.optJSONObject(i)?.optJSONArray("items") ?: continue
                    for (j in 0 until list.length()) {
                        val item = list.optJSONObject(j) ?: continue
                        if (item.optString("filterType") != "genre") continue
                        val values = item.optJSONArray("filterVals") ?: continue
                        for (k in 0 until values.length()) {
                            val v = values.optJSONObject(k) ?: continue
                            val id = v.optString("id").trim()
                            val name = v.optString("name").trim().ifEmpty { id }
                            if (name.isNotEmpty() && !id.equals("All", true) && !name.equals("Semua", true)) {
                                out += name
                                if (id.isNotEmpty()) genreIds[name] = id
                            }
                        }
                    }
                }
            }
        }
        if (out.isEmpty()) throw IOException("Daftar kategori belum bisa dimuat. Coba lagi.")
        out.toList()
    }

    override suspend fun genre(name: String): List<Film> = io {
        val out = mutableListOf<Film>()
        var ok = false
        val id = genreIds[name] ?: name
        for (channel in listOf(1, 2)) {
            runCatching { out += filter(channel, mapOf("genre" to id)); ok = true }
        }
        if (!ok) throw IOException("Kategori $name belum bisa dimuat. Coba lagi.")
        out.distinctBy { it.id }.take(60)
    }

    override suspend fun fresh(): List<Shelf> = io {
        val shelves = mutableListOf<Shelf>()
        var trouble: Throwable? = null
        runCatching {
            val arr = bff("/subject/recently-updated", query = mapOf("page" to "1", "perPage" to "20"))
                .optJSONObject("data")?.optJSONArray("subjects")
            val films = arr?.list()?.mapNotNull { film(it) }.orEmpty().distinctBy { it.id }
            if (films.isNotEmpty()) shelves += Shelf("Baru diperbarui", films)
        }.onFailure { trouble = it }
        val movies = runCatching { filter(1, mapOf("sort" to "HOT")) }.getOrElse { trouble = it; emptyList() }
        val series = runCatching { filter(2, mapOf("sort" to "HOT")) }.getOrElse { trouble = it; emptyList() }
        val hot = (movies + series).distinctBy { it.id }
        if (hot.isNotEmpty()) shelves += Shelf("Sedang ramai", hot.take(20))
        if (movies.isNotEmpty()) shelves += Shelf("10 Film Teratas", movies.take(10), RowStyle.Ranked)
        if (shelves.isEmpty()) throw IOException(trouble?.message?.takeIf { ' ' in it } ?: "Belum ada yang baru. Coba lagi.")
        shelves
    }

    override suspend fun popular(): List<Film> = io {
        val movies = runCatching { filter(1, mapOf("sort" to "HOT")) }.getOrElse { emptyList() }
        val series = runCatching { filter(2, mapOf("sort" to "HOT")) }.getOrElse { emptyList() }
        val all = (movies + series).distinctBy { it.id }.take(24)
        if (all.isEmpty()) throw IOException("Belum ada yang populer. Coba lagi.")
        all
    }

    override suspend fun search(words: String): List<Film> = io {
        val q = words.trim()
        if (q.isEmpty()) return@io emptyList()
        val body = JSONObject().put("keyword", q).put("page", 1).put("perPage", 24)
        val arr = bff("/subject/search", method = "POST", body = body).optJSONObject("data")?.optJSONArray("items")
        arr?.list()?.mapNotNull { film(it) }?.distinctBy { it.id }.orEmpty()
    }

    override suspend fun details(id: String): Details = io {
        val data = detailData(id)
        val sub = data.optJSONObject("subject") ?: throw IOException("Film ini tidak ada lagi")
        val seasons = seasonsOf(id, data)
        val enriched = JSONObject(sub.toString())
        data.optJSONArray("stars")?.let { enriched.put("stars", it) }
        data.optJSONObject("resource")?.let { enriched.put("resource", it) }
        var film = film(enriched) ?: throw IOException("Film ini tidak ada lagi")
        if (film.series && seasons.isNotEmpty()) film = film.copy(amount = "${seasons.size} Musim")
        val similar = runCatching { similar(id) }.getOrDefault(emptyList())
        Details(film, seasons, similar)
    }

    override suspend fun stream(id: String, episode: String?): Stream = io {
        val data = detailData(id)
        val sub = data.optJSONObject("subject") ?: throw IOException("Film ini tidak ada lagi")
        var season = 0
        var ep = 0
        if (episode != null) {
            val parts = episode.split(":")
            val a = parts.getOrNull(parts.size - 2)?.toIntOrNull()
            val b = parts.lastOrNull()?.toIntOrNull()
            season = a ?: 1
            ep = b ?: 1
        } else if (sub.optInt("subjectType", 1) != 1) {
            season = 1; ep = 1
        }
        val detailPath = sub.optString("detailPath").trim()
        if (detailPath.isEmpty()) throw IOException("Judul ini belum punya alamat tontonan. Coba lagi.")
        val play = PlayV2.resolve(id, detailPath, season, ep) ?: throw IOException("MovieBox belum memberi video. Coba lagi.")
        if (play.streams.isEmpty()) throw IOException(if (season > 0) "Episode ini belum punya video. Coba lagi." else "Film ini belum punya video. Coba lagi.")

        val mp4 = play.streams.filter { it.format == "MP4" }
        val chosen = if (mp4.isNotEmpty()) mp4 else play.streams
        val videos = chosen.map { Video(it.url, if (it.format == "MP4") it.resolution else 0) }.distinctBy { it.url }
        val subtitles = play.captions.map { caption ->
            val tag = caption.language.trim().lowercase()
            val indonesian = tag in setOf("id", "in", "ind", "in_id", "id_id", "indonesian")
            Subtitle(caption.url, if (indonesian) "id" else caption.language, if (indonesian) "Bahasa Indonesia" else caption.name)
        }.distinctBy { it.language to it.url }.sortedByDescending { it.language == "id" }
        val headers = linkedMapOf("User-Agent" to PlayV2.CDN_UA)
        chosen.firstOrNull { it.signKey.isNotBlank() && it.signCookie.isNotBlank() }?.let { headers[it.signKey] = it.signCookie }
        Stream(
            videos = videos,
            subtitles = subtitles,
            headers = headers,
            download = videos.any { it.height > 0 },
        )
    }

    override suspend fun related(film: Film): List<Film> = io {
        val arr = bff("/subject/detail-rec", query = mapOf("subjectId" to film.id, "page" to "1", "perPage" to "16"))
            .optJSONObject("data")?.optJSONArray("items") ?: return@io emptyList()
        arr.list().mapNotNull { film(it) }.filter { it.id != film.id }.distinctBy { it.id }.take(16)
    }

    // ---------- the MovieBox web API ----------

    private fun filter(channel: Int, extra: Map<String, String> = emptyMap()): List<Film> {
        val query = linkedMapOf("channelId" to channel.toString()).apply { putAll(extra) }
        val data = bff("/filter", query = query).optJSONObject("data") ?: return emptyList()
        val arr = data.optJSONObject("subjectList")?.optJSONArray("items") ?: data.optJSONArray("items") ?: return emptyList()
        return arr.list().mapNotNull { film(it) }.distinctBy { it.id }
    }

    private fun detailData(id: String): JSONObject {
        val hit = detailCache[id]
        if (hit != null && System.currentTimeMillis() - hit.at < 120_000) return hit.data
        val data = bff("/detail", query = mapOf("subjectId" to id)).optJSONObject("data") ?: throw IOException("Film ini tidak ada lagi")
        detailCache[id] = Cache(System.currentTimeMillis(), data)
        return data
    }

    private fun similar(id: String): List<Film> {
        val arr = bff("/subject/detail-rec", query = mapOf("subjectId" to id, "page" to "1", "perPage" to "12"))
            .optJSONObject("data")?.optJSONArray("items") ?: return emptyList()
        return arr.list().mapNotNull { film(it) }.filter { it.id != id }.distinctBy { it.id }.take(12)
    }

    private fun seasonsOf(id: String, data: JSONObject): List<Season> {
        val subject = data.optJSONObject("subject") ?: return emptyList()
        if (subject.optInt("subjectType", 1) == 1) return emptyList()
        val cover = subject.optJSONObject("cover")?.optString("url")?.takeIf { it.startsWith("https://") }
        val out = mutableListOf<Season>()
        val arr = data.optJSONObject("resource")?.optJSONArray("seasons")
        if (arr != null) {
            for (i in 0 until arr.length()) {
                val s = arr.optJSONObject(i) ?: continue
                val se = s.optInt("se", 0)
                val max = s.optInt("maxEp", 0)
                if (se <= 0 || max <= 0) continue
                val eps = (1..max).map { ep ->
                    Episode("$id:$se:$ep", ep, "Episode $ep", picture = cover, scene = 30)
                }
                out += Season("Musim $se", eps)
            }
        }
        if (out.isEmpty()) {
            val info = subject.optJSONObject("updateInfo")
            val maxSe = info?.optInt("maxSe", 0) ?: 0
            val maxEp = info?.optInt("maxEp", 0) ?: 0
            if (maxSe > 0 && maxEp > 0) {
                for (se in 1..maxSe) out += Season("Musim $se", (1..maxEp).map { ep -> Episode("$id:$se:$ep", ep, "Episode $ep", picture = cover, scene = 30) })
            }
        }
        return out
    }

    // ---------- responses ----------

    private fun bff(path: String, method: String = "GET", body: JSONObject? = null, query: Map<String, String> = emptyMap()): JSONObject {
        if (token == null) ensureToken()
        var reply = send(path, method, body, query, withToken = true)
        var json = reply.json
        var code = json?.optInt("code", -1) ?: -1
        val message = json?.optString("message").orEmpty()
        if (code != 0 && (reply.status == 401 || reply.status == 403 || message.contains("token", ignoreCase = true))) {
            ensureToken(force = true)
            reply = send(path, method, body, query, withToken = true)
            json = reply.json
            code = json?.optInt("code", -1) ?: -1
        }
        if (json == null || code != 0) throw IOException("MovieBox sedang bermasalah. Coba lagi.")
        return json
    }

    private fun ensureToken(force: Boolean = false) {
        synchronized(tokenLock) {
            if (!force && token != null) return
            if (force) token = null
            val reply = send("/home", "GET", null, emptyMap(), withToken = false)
            val json = reply.json
            if (json != null && json.optInt("code", -1) == 0) { lastHome = json; lastHomeAt = System.currentTimeMillis() }
        }
    }

    private fun order(): List<String> {
        val out = LinkedHashSet<String>()
        bestBase?.let(out::add)
        out += bases
        return out.toList()
    }

    private fun send(path: String, method: String, body: JSONObject?, query: Map<String, String>, withToken: Boolean): Reply {
        val until = System.currentTimeMillis() + 14_000
        var lastError: Throwable? = null
        var lastReply: Reply? = null
        for ((i, base) in order().withIndex()) {
            if (i > 0 && System.currentTimeMillis() > until) break
            val builder = Request.Builder()
                .url(address(base, path, query))
                .header("User-Agent", browser)
                .header("Accept", "application/json")
                .header("Referer", "https://moviebox.ph/")
                .header("Origin", "https://moviebox.ph")
                .header("X-Client-Info", JSONObject().put("timezone", TimeZone.getDefault().id).toString())
                .header("X-Request-Lang", "id")
                .header("Accept-Language", "id-ID,id;q=0.9,en;q=0.6")
            val now = token
            if (withToken && now != null) {
                builder.header("Authorization", "Bearer $now").header("Cookie", "token=$now")
            } else {
                builder.header("X-Client-Token", clientToken())
            }
            if (method == "POST") {
                builder.header("Content-Type", "application/json").post((body ?: JSONObject()).toString().toRequestBody(jsonType))
            } else builder.get()
            val attempt = runCatching {
                mbHttp.newCall(builder.build()).execute().use { r ->
                    val text = r.body?.string().orEmpty()
                    val json = runCatching { JSONObject(text) }.getOrNull()
                    Reply(r.code, json, r.header("x-user"), r.headers("Set-Cookie"))
                }
            }
            val reply = attempt.getOrNull()
            if (reply == null) { lastError = attempt.exceptionOrNull(); continue }
            lastReply = reply
            if (reply.json == null) continue
            bestBase = base
            reply.user?.let(::absorb)
            reply.cookies.forEach { c ->
                Regex("(?:^|;\\s*)token=([^;]+)").find(c)?.groupValues?.getOrNull(1)?.takeIf { it.isNotBlank() }?.let { token = it }
            }
            return Reply(reply.status, reply.json)
        }
        if (lastReply != null) return Reply(lastReply.status, null)
        throw (lastError ?: IOException("Tidak bisa terhubung. Periksa internet Anda."))
    }

    private fun absorb(header: String) {
        runCatching { JSONObject(header).optString("token") }.getOrNull()?.takeIf { it.isNotBlank() }?.let { token = it }
    }

    private fun address(base: String, path: String, query: Map<String, String>): String {
        val all = linkedMapOf("host" to site).apply { putAll(query) }
        return base + path + "?" + all.entries.joinToString("&") { enc(it.key) + "=" + enc(it.value) }
    }

    private fun clientToken(): String {
        val ts = System.currentTimeMillis().toString()
        return ts + "," + md5(ts.reversed())
    }

    private fun md5(text: String): String = MessageDigest.getInstance("MD5").digest(text.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }
    private fun enc(v: String): String = java.net.URLEncoder.encode(v, "UTF-8").replace("+", "%20")

    // ---------- one subject as LumiBox knows it ----------

    private fun adult(o: JSONObject, title: String, genres: List<String>): Boolean {
        if (o.optBoolean("isPornographic", false)) return true
        val g = genres.map { it.trim().lowercase() }
        if (g.any { it in ADULT_GENRES }) return true
        val t = title.lowercase()
        return t.contains("xxx") || t.contains("18+") || t.contains(" adult") || t.startsWith("adult ") || t.contains("bokep")
    }

    private fun film(o: JSONObject, wideOverride: String? = null): Film? {
        val id = o.optString("subjectId").trim()
        val title = o.optString("title").trim()
        if (id.isEmpty() || title.isEmpty()) return null
        val type = o.optInt("subjectType", 1).let { if (it == 0) 1 else it }
        if (type !in setOf(1, 2, 7)) return null
        val cover = o.optJSONObject("cover")?.optString("url")?.takeIf { it.startsWith("https://") }
        val trailerCover = o.optJSONObject("trailer")?.optJSONObject("cover")?.optString("url")?.takeIf { it.startsWith("https://") }
        val wide = wideOverride ?: trailerCover ?: cover
        val genres = o.optString("genre").split(',').map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        if (adult(o, title, genres)) return null
        val series = type == 2 || type == 7
        val seconds = o.optLong("duration", 0L)
        val minutes = if (!series && seconds > 0) (seconds / 60L).toInt().coerceAtLeast(1) else null
        val year = o.optString("releaseDate").take(4).toIntOrNull()
        val seasons = o.optJSONObject("updateInfo")?.optInt("maxSe", 0) ?: 0
        val amount = if (series && seasons > 0) "$seasons Musim" else ""
        val stars = o.optJSONArray("staffList") ?: o.optJSONArray("stars")
        val cast = stars?.list()?.filter { it.optInt("staffType", 1) == 1 }?.mapNotNull { it.optString("name").takeIf(String::isNotBlank) }?.distinct()?.take(12).orEmpty()
        val makers = stars?.list()?.filter { it.optInt("staffType", 1) != 1 }?.mapNotNull { it.optString("name").takeIf(String::isNotBlank) }?.distinct()?.take(6).orEmpty()
        val age = when {
            genres.any { it.lowercase() in setOf("animasi", "animation", "keluarga", "family", "anak", "kids") } -> 7
            genres.any { it.equals("Kengerian", true) || it.equals("Horror", true) } -> 13
            else -> null
        }
        val path = o.optString("detailPath").trim()
        val link = if (path.isEmpty()) null else "https://moviebox.ph/play/$path?id=$id"
        val source = o.optJSONObject("resource")?.optString("source").orEmpty().trim()
        val credit = if (source.isEmpty()) "MovieBox" else "MovieBox · sumber $source"
        return Film(
            id = id,
            title = title,
            poster = cover,
            wide = wide,
            series = series,
            about = o.optString("description").trim(),
            year = year,
            age = age,
            minutes = minutes,
            amount = amount,
            genres = genres,
            mood = mood(genres),
            cast = cast,
            makers = makers,
            credit = credit,
            link = link,
            scene = 30,
        )
    }

    /** Topic names of the catalogue, in Indonesian. */
    private fun topic(raw: String): String {
        val key = raw.trim()
        SHELF_NAMES[key]?.let { return it }
        var out = key
        for ((en, id) in SHELF_WORDS) out = out.replace(Regex("\\b${Regex.escape(en)}\\b", RegexOption.IGNORE_CASE), id)
        return out.replace(Regex("\\s+"), " ").trim().ifEmpty { "Pilihan" }
    }

    private fun mood(genres: List<String>): List<String> {
        val out = LinkedHashSet<String>()
        for (g in genres) {
            val m = when (g.lowercase()) {
                "action", "adventure", "thriller", "crime", "tindakan", "petualangan", "cerita menegangkan", "kejahatan" -> "Menegangkan"
                "comedy", "komedi" -> "Lucu"
                "romance", "percintaan" -> "Romantis"
                "drama" -> "Menyentuh"
                "horror", "kengerian" -> "Menakutkan"
                "animation", "family", "animasi", "keluarga", "anak" -> "Ceria"
                "fantasy", "sci-fi", "science fiction", "fantasi", "fiksi ilmiah" -> "Ajaib"
                "documentary", "history", "biography", "news", "dokumenter", "sejarah", "biografi", "berita" -> "Menarik"
                "music", "musical", "musik", "musikal" -> "Seru"
                else -> null
            }
            if (m != null) out += m
            if (out.size >= 2) break
        }
        return out.toList()
    }

    private fun JSONArray.list(): List<JSONObject> = (0 until length()).mapNotNull { optJSONObject(it) }

    private companion object {
        val ADULT_GENRES = setOf("adult", "erotis", "erotic", "panas", "xxx", "dewasa", "18+", "porn", "bokep", "seksi", "sexy")
        val SHELF_NAMES = mapOf(
            "Popular Series" to "Serial Populer",
            "Popular Movie" to "Film Populer",
            "Nollywood Movie" to "Film Nollywood",
            "Adult Animation" to "Animasi untuk Dewasa",
            "Epic Fantasy" to "Fantasi Epik",
            "Comedy" to "Komedi",
            "Teen Romance" to "Romansa Remaja",
            "Categories" to "Kategori",
            "Superhero Series" to "Serial Superhero",
            "BL Story" to "Kisah BL",
            "Action&Thriller" to "Aksi & Menegangkan",
            "Teen Fantasy" to "Fantasi Remaja",
            "K-Drama" to "Drama Korea",
            "C-Drama" to "Drama Cina",
            "Anime[English Dubbed]" to "Anime [Sulih Suara Inggris]",
            "Action Movies" to "Film Aksi",
            "Action Movie" to "Film Aksi",
            "Rotating Movie" to "Film Pilihan",
            "New Releases 2026" to "Rilis Baru 2026",
            "Hot Returnings 2026" to "Kembali Populer 2026",
            "Horror Movies" to "Film Horor",
            "Romantic Movie" to "Film Romantis",
            "Trending Short Drama" to "Drama Pendek Trending",
            "Must-watch Black Shows" to "Serial Wajib Tonton",
            "Classic Anime" to "Anime Klasik",
            "Classic Series" to "Serial Klasik",
            "Global Hits" to "Hits Global",
            "Seasonal Anime" to "Anime Musiman",
            "Trending Music Videos" to "Video Musik Trending",
            "Early Learning Songs" to "Lagu Belajar Anak",
            "Kids and Family Movie Picks" to "Pilihan Film Anak & Keluarga",
            "First Words, Numbers and Life Skills" to "Kata Pertama, Angka & Kecakapan Hidup",
            "Coming Soon" to "Segera Hadir",
            "Nollywood" to "Nollywood",
            "Anime" to "Anime",
            "Gangster" to "Gangster",
            "Bet+" to "Bet+",
            "Live" to "Langsung",
            "Football Live" to "Sepak Bola Langsung",
        )
        val SHELF_WORDS = listOf(
            "Series" to "Serial", "Movies" to "Film", "Movie" to "Film", "Shows" to "Serial", "Show" to "Serial",
            "New" to "Baru", "Releases" to "Rilis", "Hot" to "Populer", "Returnings" to "Kembali", "Trending" to "Trending",
            "Horror" to "Horor", "Romantic" to "Romantis", "Romance" to "Romansa", "Comedy" to "Komedi", "Action" to "Aksi",
            "Thriller" to "Menegangkan", "Fantasy" to "Fantasi", "Kids" to "Anak", "Family" to "Keluarga", "Classic" to "Klasik",
            "Seasonal" to "Musiman", "Learning" to "Belajar", "Songs" to "Lagu", "Music" to "Musik", "Videos" to "Video",
            "Short" to "Pendek", "Drama" to "Drama", "Anime" to "Anime", "Black" to "Kulit Hitam", "Must-watch" to "Wajib Tonton",
        )
    }
}
