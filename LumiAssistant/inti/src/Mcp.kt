package lumi.assistant.inti

import kotlinx.coroutines.*
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.*
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

/** A tool server: started as a program here, or reached by its address */
@Serializable data class Server(val name: String, val command: String = "", val args: List<String> = emptyList(), val env: Map<String, String> = emptyMap(), val url: String = "", val headers: Map<String, String> = emptyMap(), val on: Boolean = true, val plugin: String = "")

/** Speaks with one server of the Model Context Protocol. */
class Mcp(private val s: Server, private val net: Net, private val start: ((List<String>, Map<String, String>) -> ProcessBuilder)?) : AutoCloseable {
    class Given(val text: String, val images: List<Pair<String, ByteArray>>, val bad: Boolean)
    private val ids = AtomicLong(); private var process: Process? = null; private var session: String? = null; private var version = "2025-06-18"
    private val waiting = ConcurrentHashMap<Long, CompletableDeferred<JsonElement>>(); private val said = StringBuffer()
    var tools: List<Spec> = emptyList(); private set

    suspend fun open() = withContext(Dispatchers.IO) {
        if (s.command.isNotEmpty()) {
            val go = start ?: throw Trouble("${s.name} menjalankan program, jadi hanya bisa di PC atau mode Cloud")
            val p = try { go(listOf(s.command) + s.args, s.env).start() } catch (e: java.io.IOException) { throw Trouble("${s.name}: program '${s.command}' tidak ada" + if (s.command in listOf("npx", "node", "npm")) ". Pasang Node.js dulu dari nodejs.org" else "", 0, e) }
            process = p
            kotlin.concurrent.thread(isDaemon = true, name = "mcp") { runCatching { p.inputStream.bufferedReader().forEachLine { l -> parse(l)?.let(::heard) } }; waiting.values.forEach { it.completeExceptionally(Trouble("${s.name} berhenti sendiri. ${said.toString().trim().takeLast(300)}")) } }
            kotlin.concurrent.thread(isDaemon = true, name = "mcp-galat") { runCatching { p.errorStream.bufferedReader().forEachLine { said.append(it).append('\n'); if (said.length > 8000) said.delete(0, 4000) } } }
        }
        val i = ask("initialize", obj("protocolVersion" to version, "capabilities" to obj(), "clientInfo" to obj("name" to "LumiAssistant", "version" to "1")), 180_000)
        i["protocolVersion"].s?.let { version = it }
        tell("notifications/initialized")
        val all = ArrayList<Spec>(); var next: String? = null
        do { val r = ask("tools/list", obj("cursor" to next)); r["tools"].list.forEach { t -> all += Spec(t["name"].s!!, t["description"].s.orEmpty().take(1800), (t["inputSchema"] as? JsonObject) ?: obj("type" to "object")) }; next = r["nextCursor"].s } while (next != null && all.size < 400)
        tools = all
    }
    private fun heard(m: JsonElement) {
        val id = m["id"].n
        if (m["method"] != null) { if (id != null) send(if (m["method"].s == "ping") obj("jsonrpc" to "2.0", "id" to id, "result" to obj()) else obj("jsonrpc" to "2.0", "id" to id, "error" to obj("code" to -32601, "message" to "not here"))); return }
        waiting.remove(id ?: return)?.complete(m)
    }
    private fun send(m: JsonElement) { val o = process?.outputStream ?: return; synchronized(o) { o.write((m.toString() + "\n").toByteArray()); o.flush() } }
    private suspend fun ask(method: String, params: JsonElement, ms: Long = 60_000): JsonElement? {
        val id = ids.incrementAndGet(); val m = obj("jsonrpc" to "2.0", "id" to id, "method" to method, "params" to params)
        val r = if (process != null) { val d = CompletableDeferred<JsonElement>(); waiting[id] = d; try { runCatching { send(m) }.onFailure { throw Trouble("${s.name} tidak berjalan. ${said.toString().trim().takeLast(300)}") }; withTimeoutOrNull(ms) { d.await() } ?: throw Trouble("${s.name} terlalu lama tidak menjawab") } finally { waiting.remove(id) } } else runInterruptible { post(m, id, ms) }
        r["error"]?.let { throw Trouble("${s.name}: ${it["message"].s}") }
        return r["result"]
    }
    private suspend fun tell(method: String) { val m = obj("jsonrpc" to "2.0", "method" to method); if (process != null) send(m) else runCatching { runInterruptible { post(m, -1, 20_000) } } }
    private fun post(m: JsonElement, id: Long, ms: Long): JsonElement? {
        val h = mapOf("Content-Type" to "application/json", "Accept" to "application/json, text/event-stream", "MCP-Protocol-Version" to version) + s.headers + (session?.let { mapOf("Mcp-Session-Id" to it) } ?: emptyMap())
        net.open(Req("POST", s.url, h, m.toString().toByteArray(), ms.toInt())).use { r ->
            r.header("mcp-session-id")?.let { session = it }
            if (r.code == 401 || r.code == 403) throw Trouble("${s.name} meminta masuk. Isi token di pengaturan plugin itu", r.code)
            if (r.code >= 400) throw Trouble("${s.name} menjawab galat ${r.code}", r.code)
            if (id < 0) return null
            if (r.header("content-type")?.contains("event-stream") != true) return parse(r.text())
            r.stream.bufferedReader().use { b -> val d = StringBuilder(); while (true) { val l = b.readLine(); if (l.isNullOrEmpty()) { parse(d.toString())?.let { if (it["id"].n == id) return it }; d.clear(); if (l == null) break } else if (l.startsWith("data:")) d.append(l.substring(5).trimStart()).append('\n') } }
        }
        throw Trouble("${s.name} tidak menjawab")
    }
    suspend fun call(tool: String, args: JsonObject): Given = withContext(Dispatchers.IO) {
        val r = ask("tools/call", obj("name" to tool, "arguments" to args), 600_000)
        val t = StringBuilder(); val p = ArrayList<Pair<String, ByteArray>>()
        r["content"].list.forEach { c -> when (c["type"].s) { "text" -> t.append(c["text"].s).append('\n'); "image" -> p += (c["mimeType"].s ?: "image/png") to unb64(c["data"].s.orEmpty()); "resource" -> t.append(c["resource"]["text"].s ?: c["resource"]["uri"].s).append('\n'); "resource_link" -> t.append(c["uri"].s).append('\n') } }
        if (t.isEmpty()) r["structuredContent"]?.let { t.append(it.toString()) }
        Given(t.toString().trim(), p, r["isError"].b)
    }
    override fun close() { process?.let { p -> runCatching { p.outputStream.close() }; if (Space.isWindows) runCatching { ProcessBuilder("taskkill", "/T", "/F", "/PID", Process::class.java.getMethod("pid").invoke(p).toString()).start().waitFor() }; p.destroy() } }
}

/** The other way round: this app's tools for Claude Code, reachable only from this computer and only with the word it was given. */
class Counter(private val tools: () -> List<Spec>, private val use: suspend (String, JsonObject) -> Triple<String, List<Pair<String, ByteArray>>, Boolean>) : AutoCloseable {
    val word = newId(32)
    private val door = java.net.ServerSocket(0, 50, java.net.InetAddress.getByName("127.0.0.1"))
    val url = "http://127.0.0.1:${door.localPort}/mcp"
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    init { kotlin.concurrent.thread(isDaemon = true, name = "loket") { while (!door.isClosed) runCatching { val c = door.accept(); scope.launch { runCatching { c.use { serve(it) } } } } } }
    private suspend fun serve(c: java.net.Socket) {
        c.soTimeout = 900_000
        val i = c.getInputStream().buffered(); val o = c.getOutputStream()
        while (true) {
            fun line(): String? { val b = StringBuilder(); while (true) { val n = i.read(); if (n < 0) return if (b.isEmpty()) null else b.toString(); if (n == 10) return b.toString().trimEnd('\r'); if (b.length < 20_000) b.append(n.toChar()) } }
            val first = line() ?: return; val h = HashMap<String, String>()
            while (true) { val l = line() ?: return; if (l.isEmpty()) break; h[l.substringBefore(':').lowercase()] = l.substringAfter(':').trim() }
            val body = if (h["transfer-encoding"]?.lowercase() == "chunked") { val a = java.io.ByteArrayOutputStream(); while (true) { val n = line()!!.substringBefore(';').trim().toInt(16); if (n == 0) { line(); break }; val b = ByteArray(n); var at = 0; while (at < n) { val r = i.read(b, at, n - at); if (r < 0) return; at += r }; a.write(b); line() }; a.toByteArray() }
                else { val n = h["content-length"]?.toIntOrNull() ?: 0; if (n > 60_000_000) return; val b = ByteArray(n); var at = 0; while (at < n) { val r = i.read(b, at, n - at); if (r < 0) return; at += r }; b }
            fun answer(code: String, b: String = "") { val x = b.toByteArray(); synchronized(o) { o.write("HTTP/1.1 $code\r\nContent-Type: application/json\r\nContent-Length: ${x.size}\r\n\r\n".toByteArray()); o.write(x); o.flush() } }
            if (h["authorization"] != "Bearer $word") { answer("403 Forbidden"); return }
            if (!first.startsWith("POST ")) { answer("405 Method Not Allowed"); continue }
            val m = parse(String(body)); val id = m["id"]
            if (id == null) { answer("202 Accepted"); continue }
            val r: Any = when (m["method"].s) {
                "initialize" -> obj("protocolVersion" to (m["params"]["protocolVersion"].s ?: "2025-06-18"), "capabilities" to obj("tools" to obj()), "serverInfo" to obj("name" to "lumi", "version" to "1"))
                "tools/list" -> obj("tools" to tools().map { obj("name" to it.name, "description" to it.about, "inputSchema" to it.takes) })
                "tools/call" -> { val (t, p, bad) = try { use(m["params"]["name"].s.orEmpty(), m["params"]["arguments"] as? JsonObject ?: JsonObject(emptyMap())) } catch (e: Throwable) { Triple(whyNot(e), emptyList(), true) }
                    obj("content" to listOf(obj("type" to "text", "text" to t.ifEmpty { "(kosong)" })) + p.map { (k, b) -> obj("type" to "image", "mimeType" to k, "data" to b64(b)) }, "isError" to bad) }
                "ping" -> obj()
                else -> { answer("200 OK", obj("jsonrpc" to "2.0", "id" to id, "error" to obj("code" to -32601, "message" to "unknown")).toString()); continue }
            }
            answer("200 OK", obj("jsonrpc" to "2.0", "id" to id, "result" to r).toString())
        }
    }
    override fun close() { runCatching { door.close() }; scope.cancel() }
}
