package lumi.assistant.inti

import kotlinx.serialization.json.*
import java.io.File

/** GitHub, by its own interface: no git program is needed, so the phone can do the same as the computer. */
class Hub(private val net: Net, private val token: String?, private val api: String = System.getProperty("lumi.github") ?: "https://api.github.com") {
    val signed get() = !token.isNullOrBlank()
    private val heads get() = mapOf("Accept" to "application/vnd.github+json", "X-GitHub-Api-Version" to "2022-11-28", "User-Agent" to "LumiAssistant") + if (signed) mapOf("Authorization" to "Bearer $token") else emptyMap()
    private fun refused(code: Int, body: String, what: String): Trouble { val m = parse(body)["message"].s.orEmpty()
        return Trouble(when { code == 401 -> "Token GitHub ditolak. Hubungkan lagi di Pengaturan"; code == 403 && "rate limit" in m || code == 429 -> "GitHub sedang membatasi permintaan. Coba lagi nanti"; code == 403 -> "GitHub menolak: token tidak punya izin untuk ini ($what)"; code == 404 -> "Tidak ditemukan di GitHub, atau token tidak punya izin: $what"; else -> "GitHub: ${m.ifEmpty { "galat $code" }}" + parse(body)["errors"].list.mapNotNull { it["message"].s ?: it["code"].s }.joinToString("; ").let { if (it.isEmpty()) "" else " ($it)" } }, code) }
    fun ask(method: String, path: String, body: JsonElement? = null, ms: Int = 60_000): JsonElement? {
        var n = 0
        while (true) {
            val (c, t) = try { net.call(method, if (path.startsWith("http")) path else api + path, heads, body, ms) } catch (e: Trouble) { if (method == "GET" && n++ < 3) { Thread.sleep(1500L * n); continue }; throw e }
            if (c >= 500 && n++ < 3) { Thread.sleep(1500L * n); continue }
            if (c >= 400) throw refused(c, t, "$method ${path.substringBefore('?').removePrefix(api)}")
            return parse(t)
        }
    }
    fun find(path: String): JsonElement? = try { ask("GET", path) } catch (e: Trouble) { if (e.code == 404 || e.code == 409) null else throw e }

    /** Costs nothing while nothing has changed. The mark, and what it points to; null: the same as before */
    fun watch(repo: String, branch: String, mark: String?): Pair<String, String?>? = net.open(Req("GET", "$api/repos/$repo/git/ref/heads/${encPath(branch)}", heads + (if (mark != null) mapOf("If-None-Match" to mark) else emptyMap()), null, 25_000)).use { r -> val t = r.text(); when { r.code == 304 -> null; r.code == 404 || r.code == 409 -> "" to null; r.code >= 400 -> throw refused(r.code, t, branch); else -> r.header("etag").orEmpty() to parse(t)["object"]["sha"].s } }
    /** Whether a cloud machine is at work in this repository */
    fun awake(repo: String): Boolean = find("/repos/$repo/actions/workflows/${Cloud.FILE}/runs?per_page=10")["workflow_runs"].list.any { it["status"].s != "completed" }

    /** Ends the machines that are at work: what they hadn't told yet is at most a few seconds */
    fun rest(repo: String) { find("/repos/$repo/actions/workflows/${Cloud.FILE}/runs?per_page=10")["workflow_runs"].list.filter { it["status"].s != "completed" }.mapNotNull { it["id"].n }.forEach { id -> runCatching { ask("POST", "/repos/$repo/actions/runs/$id/cancel") } } }

    class Me(val login: String, val scopes: List<String>?)
    fun me(): Me = net.open(Req("GET", "$api/user", heads, null, 20_000)).use { r -> val t = r.text(); if (r.code >= 400) throw refused(r.code, t, "akun"); Me(parse(t)["login"].s.orEmpty(), r.header("x-oauth-scopes")?.split(',')?.map { it.trim() }?.filter { it.isNotEmpty() }) }
    class Repo(val name: String, val private: Boolean, val branch: String, val about: String, val pushed: String)
    private fun repo(r: JsonElement?) = Repo(r["full_name"].s.orEmpty(), r["private"].b, r["default_branch"].s ?: "main", r["description"].s.orEmpty(), r["pushed_at"].s.orEmpty())
    fun repos(): List<Repo> = (1..4).asSequence().map { ask("GET", "/user/repos?per_page=100&sort=pushed&affiliation=owner,collaborator,organization_member&page=$it").list }.takeWhileAnd { it.size == 100 }.flatten().map(::repo).toList()
    fun repo(name: String) = repo(ask("GET", "/repos/$name"))
    fun create(name: String, private: Boolean, about: String = "") = repo(ask("POST", "/user/repos", obj("name" to name, "private" to private, "description" to about, "auto_init" to true)))

    // ---------- files ----------

    class Tree(val commit: String, val files: Map<String, String>, val runs: Set<String>)
    fun head(repo: String, branch: String): String? = find("/repos/$repo/git/ref/heads/${encPath(branch)}")["object"]["sha"].s
    fun tree(repo: String, commit: String): Tree {
        val t = ask("GET", "/repos/$repo/git/trees/$commit?recursive=1", ms = 120_000)
        if (t["truncated"].b) throw Trouble("Repo ini terlalu besar untuk dibuka")
        val f = t["tree"].list.filter { it["type"].s == "blob" && it["mode"].s != "120000" }
        return Tree(commit, f.associate { it["path"].s!! to it["sha"].s!! }, f.filter { it["mode"].s == "100755" }.mapNotNull { it["path"].s }.toSet())
    }
    fun zip(repo: String, commit: String, use: (java.io.InputStream) -> Unit) = net.open(Req("GET", "$api/repos/$repo/zipball/$commit", heads, null, 300_000)).use { r -> if (r.code >= 400) throw refused(r.code, r.text(), "isi repo"); use(r.stream) }
    fun blob(repo: String, sha: String): ByteArray = unb64(ask("GET", "/repos/$repo/git/blobs/$sha", ms = 120_000)["content"].s.orEmpty())
    fun putBlob(repo: String, b: ByteArray): String = ask("POST", "/repos/$repo/git/blobs", obj("content" to b64(b), "encoding" to "base64"), 180_000)["sha"].s!!
    /** A new commit. `parent` null: one that stands alone. `files`: the content's name, null takes it away */
    fun commit(repo: String, parent: String?, files: Map<String, String?>, says: String, runs: (String) -> Boolean = { false }): String {
        val t = ask("POST", "/repos/$repo/git/trees", JsonObject(obj("tree" to files.map { (p, h) -> JsonObject(mapOf("path" to JsonPrimitive(p), "mode" to JsonPrimitive(if (runs(p)) "100755" else "100644"), "type" to JsonPrimitive("blob"), "sha" to (h?.let(::JsonPrimitive) ?: JsonNull))) }) + (if (parent != null) mapOf("base_tree" to JsonPrimitive(parent)) else emptyMap())), 120_000)["sha"].s
        return ask("POST", "/repos/$repo/git/commits", obj("message" to says, "tree" to t, "parents" to arr(listOfNotNull(parent))))["sha"].s!!
    }
    /** What was sent to a branch, the newest first. `files` only from `sent` */
    class Sent(val sha: String, val says: String, val at: Long, val by: String, val url: String)
    class Piece(val path: String, val kind: String, val more: Int, val less: Int, val patch: String)
    fun sent(repo: String, branch: String, since: Long): List<Sent> = ask("GET", "/repos/$repo/commits?sha=${enc(branch)}&per_page=40" + if (since > 0) "&since=${enc(java.time.Instant.ofEpochSecond(since / 1000).toString())}" else "").list.map { c ->
        val x = c["commit"]; Sent(c["sha"].s.orEmpty(), x["message"].s.orEmpty().trim(), runCatching { java.time.Instant.parse(x["committer"]["date"].s).toEpochMilli() }.getOrDefault(0), x["author"]["name"].s.orEmpty(), c["html_url"].s.orEmpty()) }.filter { "[skip ci]" !in it.says && it.says.isNotEmpty() }
    fun sent(repo: String, sha: String): List<Piece> = ask("GET", "/repos/$repo/commits/$sha")["files"].list.map { f -> Piece(f["filename"].s.orEmpty(), when (f["status"].s) { "added" -> "baru"; "removed" -> "dihapus"; "renamed" -> "dipindah"; else -> "diubah" }, (f["additions"].n ?: 0).toInt(), (f["deletions"].n ?: 0).toInt(), f["patch"].s.orEmpty()) }
    /** False when somebody else was quicker */
    fun move(repo: String, branch: String, to: String, force: Boolean = false): Boolean = try { ask("PATCH", "/repos/$repo/git/refs/heads/${encPath(branch)}", obj("sha" to to, "force" to force)); true } catch (e: Trouble) {
        if (e.code == 422 || e.code == 404) { if (head(repo, branch) == null) { ask("POST", "/repos/$repo/git/refs", obj("ref" to "refs/heads/$branch", "sha" to to)); true } else false } else throw e }

    // ---------- building ----------

    class Run(val id: Long, val name: String, val state: String, val end: String, val url: String, val sha: String, val made: String, val event: String = "") {
        /** Waits for somebody's yes, so waiting for it may never end */
        val stuck get() = state == "waiting" || state == "action_required" || end == "action_required"
        val ok get() = end == "success" || end == "skipped" || end == "neutral"; val done get() = state == "completed"; val bad get() = done && !ok }
    private fun run(r: JsonElement) = Run(r["id"].n ?: 0, r["name"].s.orEmpty(), r["status"].s.orEmpty(), r["conclusion"].s.orEmpty(), r["html_url"].s.orEmpty(), r["head_sha"].s.orEmpty(), r["created_at"].s.orEmpty(), r["event"].s.orEmpty())
    fun runs(repo: String, sha: String? = null): List<Run> = ask("GET", "/repos/$repo/actions/runs?per_page=30" + if (sha != null) "&head_sha=$sha" else "")["workflow_runs"].list.map(::run).filter { it.name != Cloud.NAME }
    fun run(repo: String, id: Long): Run = run(ask("GET", "/repos/$repo/actions/runs/$id")!!)
    fun workflows(repo: String): List<Pair<String, String>> = find("/repos/$repo/actions/workflows?per_page=50")["workflows"].list.filter { it["state"].s == "active" }.map { it["path"].s.orEmpty() to it["name"].s.orEmpty() }.filter { it.second != Cloud.NAME }
    fun dispatch(repo: String, file: String, ref: String, inputs: JsonObject? = null) { ask("POST", "/repos/$repo/actions/workflows/${enc(file.substringAfterLast('/'))}/dispatches", obj("ref" to ref, "inputs" to inputs)) }
    /** The end of what the failed parts wrote */
    fun trouble(repo: String, id: Long, max: Int = 9000): String {
        val bad = ask("GET", "/repos/$repo/actions/runs/$id/jobs?per_page=50")["jobs"].list.filter { it["conclusion"].s !in listOf("success", "skipped", null) }
        return bad.take(4).joinToString("\n\n") { j ->
            val step = j["steps"].list.filter { it["conclusion"].s == "failure" }.mapNotNull { it["name"].s }.joinToString()
            "## ${j["name"].s} · ${j["conclusion"].s}${if (step.isEmpty()) "" else " di langkah: $step"}\n" + tail(log(repo, j["id"].n ?: 0), max / bad.take(4).size)
        }.ifEmpty { "Tidak ada catatan galat." }
    }
    private fun log(repo: String, job: Long): String = runCatching { net.open(Req("GET", "$api/repos/$repo/actions/jobs/$job/logs", heads, null, 60_000)).use { r -> if (r.code >= 400) "(catatannya belum tersedia: ${r.code})" else r.text(30_000_000) } }.getOrElse { "(catatannya tidak bisa diambil: ${whyNot(it)})" }
    class Artifact(val id: Long, val name: String, val size: Long)
    fun artifacts(repo: String, run: Long) = ask("GET", "/repos/$repo/actions/runs/$run/artifacts?per_page=100")["artifacts"].list.filter { !it["expired"].b }.map { Artifact(it["id"].n ?: 0, it["name"].s.orEmpty(), it["size_in_bytes"].n ?: 0) }
    fun artifact(repo: String, id: Long, to: File) { to.mkdirs(); net.open(Req("GET", "$api/repos/$repo/actions/artifacts/$id/zip", heads, null, 600_000)).use { r -> if (r.code >= 400) throw refused(r.code, r.text(), "hasil build")
        val root = to.canonicalPath + File.separator
        java.util.zip.ZipInputStream(r.stream.buffered()).use { z -> while (true) { val e = z.nextEntry ?: break; val f = File(to, e.name).canonicalFile; if (!f.path.startsWith(root) || e.isDirectory) continue; f.parentFile.mkdirs(); f.outputStream().use { z.copyTo(it) } } } } }

    // ---------- releases ----------

    fun release(repo: String, tag: String, name: String, notes: String, at: String, trial: Boolean): JsonElement = ask("POST", "/repos/$repo/releases", obj("tag_name" to tag, "target_commitish" to at, "name" to name, "body" to notes, "prerelease" to trial, "draft" to true, "make_latest" to "false"))!!
    /** Seen by everyone, once all its files are there */
    fun publish(repo: String, id: Long, trial: Boolean): JsonElement = ask("PATCH", "/repos/$repo/releases/$id", obj("draft" to false, "prerelease" to trial, "make_latest" to (if (trial) "false" else "true")))!!
    fun dropDraft(repo: String, id: Long) { ask("DELETE", "/repos/$repo/releases/$id") }
    fun attach(release: JsonElement, f: File) {
        val url = release["upload_url"].s!!.substringBefore('{') + "?name=" + enc(f.name)
        net.open(Req("POST", url, heads + ("Content-Type" to "application/octet-stream"), f.readBytes(), 900_000)).use { r -> if (r.code >= 400) throw refused(r.code, r.text(), "mengunggah ${f.name}") }
    }
    fun releaseOf(repo: String, tag: String) = find("/repos/$repo/releases/tags/${enc(tag)}")
    fun releases(repo: String) = ask("GET", "/repos/$repo/releases?per_page=30").list
    /** From trial to stable */
    fun settle(repo: String, tag: String) { val r = releaseOf(repo, tag) ?: throw Trouble("Rilis $tag tidak ada"); ask("PATCH", "/repos/$repo/releases/${r["id"].n}", obj("prerelease" to false, "make_latest" to "true")) }
    /** Nobody gets it any more; the tag stays, so it can be found again */
    fun pull(repo: String, tag: String) { val r = releaseOf(repo, tag) ?: throw Trouble("Rilis $tag tidak ada"); ask("PATCH", "/repos/$repo/releases/${r["id"].n}", obj("draft" to true)) }
    fun request(repo: String, from: String, to: String, title: String, body: String): String = ask("POST", "/repos/$repo/pulls", obj("title" to title, "head" to from, "base" to to, "body" to body))["html_url"].s.orEmpty()

    // ---------- secrets ----------

    fun secrets(repo: String): Set<String> = ask("GET", "/repos/$repo/actions/secrets?per_page=100")["secrets"].list.mapNotNull { it["name"].s }.toSet()
    private val keys = HashMap<String, Pair<String, ByteArray>>()
    fun secret(repo: String, name: String, value: String) {
        val (id, pub) = keys.getOrPut(repo) { ask("GET", "/repos/$repo/actions/secrets/public-key").let { it["key_id"].s!! to unb64(it["key"].s!!) } }
        ask("PUT", "/repos/$repo/actions/secrets/${enc(name)}", obj("encrypted_value" to b64(SealedBox.seal(value.toByteArray(), pub)), "key_id" to id))
    }
    fun unsecret(repo: String, name: String) { try { ask("DELETE", "/repos/$repo/actions/secrets/${enc(name)}") } catch (e: Trouble) { if (e.code != 404) throw e } }
    /** Null takes it away */
    fun note(repo: String, name: String, value: String?) {
        if (value == null) { try { ask("DELETE", "/repos/$repo/actions/variables/$name") } catch (e: Trouble) { if (e.code != 404) throw e } }
        else try { ask("PATCH", "/repos/$repo/actions/variables/$name", obj("name" to name, "value" to value)) } catch (e: Trouble) { if (e.code != 404) throw e; ask("POST", "/repos/$repo/actions/variables", obj("name" to name, "value" to value)) }
    }
    companion object {
        fun tail(s: String, max: Int): String {
            // without the time before each line
            val l = s.lines().map { it.replace(Regex("^\\uFEFF?\\d{4}-\\d\\d-\\d\\dT[\\d:.]+Z ?"), "") }.filter { it.isNotBlank() && !it.startsWith("##[group]") && !it.startsWith("##[endgroup]") }
            // around the errors, and the end
            val hot = l.indices.filter { Regex("(?i)##\\[error]|^e: |\\berror[: ]|FAILED|Exception|not found|fatal:").containsMatchIn(l[it]) }.takeLast(14).flatMap { (it - 2)..(it + 5) }.toSet()
            val end = (l.size - 40).coerceAtLeast(0)
            return l.withIndex().filter { it.index in hot || it.index >= end }.joinToString("\n") { it.value.take(400) }.takeLast(max)
        }
        fun <T> Sequence<T>.takeWhileAnd(more: (T) -> Boolean): Sequence<T> = sequence { for (x in this@takeWhileAnd) { yield(x); if (!more(x)) break } }
    }
}
