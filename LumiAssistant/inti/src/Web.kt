package lumi.assistant.inti

import kotlinx.serialization.json.*

/** Looking things up, with the places they come from. */
class Web(private val net: Net, private val key: (String) -> String?) {
    class Hit(val title: String, val url: String, val text: String)
    private val who = mapOf("User-Agent" to "Mozilla/5.0 (compatible; LumiAssistant; +https://github.com/vickvam/LumiSuite)", "Accept-Language" to "id,en;q=0.8")

    /** Your own search key first; then the model's own search, in `by`; without either, a public page that may refuse. */
    suspend fun search(q: String, by: (suspend (String) -> String?)? = null): String {
        val why = ArrayList<String>()
        for (way in listOf<suspend () -> List<Hit>?>({ key("tavily")?.let { tavily(q, it) } }, { key("brave")?.let { brave(q, it) } })) try { way()?.takeIf { it.isNotEmpty() }?.let { return show(it) } } catch (e: Trouble) { why += e.say }
        if (by != null) try { by(q)?.takeIf { it.isNotBlank() }?.let { return it } } catch (e: Trouble) { why += e.say }
        // without a key: a public page, and what's in the news, which knows what is new
        var web: List<Hit> = emptyList()
        for (way in listOf<suspend () -> List<Hit>>({ duck(q) }, { bing(q) })) { try { web = way() } catch (e: Trouble) { why += e.say }; if (web.isNotEmpty()) break }
        val news = try { news(q) } catch (e: Trouble) { why += e.say; emptyList() }
        if (web.isNotEmpty() || news.isNotEmpty()) return listOfNotNull(show(web).ifEmpty { null }, if (news.isEmpty()) null else "Dari berita (judul dan tanggalnya saja):\n" + show(news)).joinToString("\n\n")
        try { wiki(q).takeIf { it.isNotEmpty() }?.let { return "$OLD\n" + show(it) } } catch (e: Trouble) { why += e.say }
        throw Trouble("$FAILED (${why.distinct().joinToString("; ").ifEmpty { "tidak ada hasil" }}). Kamu belum tahu jawabannya: katakan ke pengguna bahwa pencariannya gagal, dan jangan menyimpulkan bahwa hal itu tidak ada. Kunci Tavily atau Brave di Pengaturan membuat pencarian lebih pasti")
    }
    private fun show(h: List<Hit>) = h.take(8).joinToString("\n\n") { "${it.title}\n${it.url}\n${it.text.take(500)}" }
    private suspend fun json(m: String, u: String, h: Map<String, String>, b: JsonElement? = null, who: String): JsonElement? = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { val (c, t) = net.call(m, u, h, b, 25_000); if (c >= 400) throw Trouble("$who menolak ($c)", c); parse(t) }
    private suspend fun tavily(q: String, k: String) = json("POST", "https://api.tavily.com/search", mapOf("Authorization" to "Bearer $k"), obj("query" to q, "max_results" to 8), "Tavily")["results"].list.map { Hit(it["title"].s.orEmpty(), it["url"].s.orEmpty(), it["content"].s.orEmpty()) }
    private suspend fun brave(q: String, k: String) = json("GET", "https://api.search.brave.com/res/v1/web/search?count=8&q=${enc(q)}", mapOf("X-Subscription-Token" to k, "Accept" to "application/json"), null, "Brave")["web"]["results"].list.map { Hit(Page.plain(it["title"].s.orEmpty()), it["url"].s.orEmpty(), Page.text(it["description"].s.orEmpty())) }
    private suspend fun wiki(q: String) = json("GET", "https://id.wikipedia.org/w/api.php?action=query&list=search&format=json&srlimit=5&srsearch=${enc(q)}", who, null, "Wikipedia")["query"]["search"].list.map { Hit(it["title"].s.orEmpty(), "https://id.wikipedia.org/wiki/" + enc(it["title"].s.orEmpty().replace(' ', '_')), Page.text(it["snippet"].s.orEmpty())) }
    private suspend fun duck(q: String): List<Hit> = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        val (c, t) = net.call("GET", "https://html.duckduckgo.com/html/?q=${enc(q)}", who, null, 20_000); if (c != 200) throw Trouble("DuckDuckGo menolak ($c)", c)
        Regex("(?is)<a[^>]*class=\"result__a\"[^>]*href=\"([^\"]+)\"[^>]*>(.*?)</a>(.*?)(?=<a[^>]*class=\"result__a\"|$)").findAll(t).mapNotNull { m ->
            val u = Page.plain(m.groupValues[1]).let { x -> Regex("[?&]uddg=([^&]+)").find(x)?.groupValues?.get(1)?.let { java.net.URLDecoder.decode(it, "UTF-8") } ?: x }
            if (!u.startsWith("http") || "duckduckgo.com/y.js" in u) null else Hit(Page.text(m.groupValues[2]), u, Regex("(?is)class=\"result__snippet\"[^>]*>(.*?)</a>").find(m.groupValues[3])?.groupValues?.get(1)?.let { Page.text(it) }.orEmpty()) }.take(8).toList()
    }
    private suspend fun rss(u: String, name: String): List<Hit> = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        val (c, t) = net.call("GET", u, who, null, 20_000); if (c != 200) throw Trouble("$name menolak ($c)", c); feed(t) }
    private suspend fun bing(q: String) = rss("https://www.bing.com/search?format=rss&count=8&q=${enc(q)}", "Bing").take(8)
    private suspend fun news(q: String) = rss("https://news.google.com/rss/search?q=${enc(q)}&hl=id&gl=ID&ceid=ID:id", "Google News").ifEmpty { rss("https://news.google.com/rss/search?q=${enc(q)}&hl=en-US&gl=US&ceid=US:en", "Google News") }.take(6)
    companion object {
        /** How a search that didn't work begins, so the screen can tell */
        const val FAILED = "Pencarian web gagal"
        const val OLD = "Mesin pencari dan berita tidak menjawab. Ini hanya dari Wikipedia dan bisa ketinggalan; kalau yang dicari tidak ada di sini, katakan bahwa pencariannya terbatas, bukan bahwa hal itu tidak ada."
        fun feed(t: String): List<Hit> = Regex("(?is)<item\\b.*?</item>").findAll(t).mapNotNull { m ->
            fun v(k: String) = Regex("(?is)<$k\\b[^>]*>(.*?)</$k>").find(m.value)?.groupValues?.get(1)?.trim()?.removePrefix("<![CDATA[")?.removeSuffix("]]>").orEmpty()
            val title = Page.text(Page.plain(v("title"))).trim(); val u = Page.plain(v("link")).trim(); val at = v("pubDate").take(16).trim(); val more = Page.text(Page.plain(v("description"))).replace(Regex("\\s+"), " ").trim().takeIf { !it.startsWith(title.take(30)) && "news.google.com" !in it }.orEmpty()
            if (title.isEmpty() || !u.startsWith("http")) null else Hit(title, u, listOf(at, more).filter { it.isNotEmpty() }.joinToString(". ")) }.toList()
    }
    class Opened(val text: String, val image: Pair<String, ByteArray>? = null)
    suspend fun open(url: String): Opened = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        val u = if ("://" in url) url else "https://$url"
        net.open(Req("GET", u, who + ("Accept" to "text/html,text/plain,application/json,image/*;q=0.8,*/*;q=0.5"), null, 30_000), inner = false).use { r ->
            if (r.code >= 400) throw Trouble("Halaman itu menjawab ${r.code}", r.code)
            val k = r.header("content-type").orEmpty().lowercase(); val b = r.stream.readUpTo(6_000_000)
            if (k.startsWith("image/")) return@use Opened("Gambar dari $u", k.substringBefore(';') to b)
            if (Space.binary(b)) return@use Opened("Bukan halaman teks: $k, ${b.size} byte")
            val cs = Regex("charset=([\\w-]+)").find(k)?.groupValues?.get(1)?.let { runCatching { charset(it) }.getOrNull() } ?: Charsets.UTF_8
            val t = String(b, cs)
            Opened(if ("html" in k || t.trimStart().startsWith("<!doctype", true) || t.trimStart().startsWith("<html", true)) Page.title(t).let { if (it.isEmpty()) "" else "# $it\n\n" } + Page.text(t, u) else t)
        }
    }
}
