package lumi.assistant.inti

import kotlinx.coroutines.*
import kotlinx.serialization.json.*

/** What a tool is called, what it does and what it takes */
class Spec(val name: String, val about: String, val takes: JsonObject)
class Ask(val provider: Provider, val model: Model, val effort: String, val system: String, val items: List<Item>, val tools: List<Spec>, val key: String?, val read: (Attach) -> ByteArray?)
class Answer(val text: String, val calls: List<Call>, val raw: JsonElement?, val used: Used, val images: List<ByteArray> = emptyList(), val cut: Boolean = false)

/** What has to be closed when nobody waits for it any more */
class Tap { @Volatile var on: AutoCloseable? = null }
/** Does something slow in a thread of its own. Stopped, it's left at once, also where a phone can't break off reading. */
suspend fun <T> apart(f: (Tap) -> T): T = suspendCancellableCoroutine { c ->
    val tap = Tap(); val t = Thread({ val r = runCatching { f(tap) }; if (c.isActive) c.resumeWith(r) }, "jawaban").apply { isDaemon = true }
    c.invokeOnCancellation { kotlin.concurrent.thread(isDaemon = true) { runCatching { tap.on?.close() }; t.interrupt() } }
    t.start()
}

/** Speaks with the models: three ways of saying the same. */
class Brain(private val net: Net) {
    /** Tries again by itself where that helps; not when the allowance is used up. */
    suspend fun think(a: Ask, onText: (String) -> Unit = {}): Answer {
        var n = 0
        while (true) {
            try { return apart { once(a, it, onText) } }
            catch (e: Spent) { throw e }
            catch (e: Trouble) { if (n++ >= 5 || e.code !in listOf(0, 408, 409, 429, 500, 502, 503, 504, 520, 522, 524, 529)) throw e; onText(""); delay(longArrayOf(2, 5, 12, 30, 60)[n - 1] * PACE) }
        }
    }

    private fun once(a: Ask, tap: Tap, onText: (String) -> Unit): Answer {
        val (path, body) = when (a.provider.kind) { "messages" -> "/messages" to messages(a); "responses", "chatgpt" -> "/responses" to responses(a); else -> "/chat/completions" to chat(a) }
        net.open(Req("POST", a.provider.url.trimEnd('/') + path, heads(a.provider, a.key) + mapOf("Content-Type" to "application/json", "Accept" to "text/event-stream"), body.toString().toByteArray(), 600_000)).use { r ->
            tap.on = r
            if (r.code >= 400) throw refused(r.code, r.text(200_000), a.provider, r)
            val sum = when (a.provider.kind) { "messages" -> Messages(onText); "responses", "chatgpt" -> Responses(onText); else -> Chat(onText) }
            if (r.header("content-type")?.contains("json") == true) { sum.whole(parse(r.text()) ?: throw Trouble("Jawaban ${a.provider.name} tidak terbaca", 502)); return sum.done() }
            try {
                r.stream.bufferedReader().use { b ->
                    val data = StringBuilder()
                    while (true) {
                        val l = b.readLine()
                        if (l == null || l.isEmpty()) {
                            if (data.isNotEmpty()) { val t = data.toString(); data.clear(); if (t != "[DONE]") parse(t)?.let { e -> e["error"]?.takeIf { it is JsonObject }?.let { throw refused(it["code"].n?.toInt() ?: 500, e.toString(), a.provider, null) }; sum.take(e, a.provider) } }
                            if (l == null) break
                        } else if (l.startsWith("data:")) { if (data.isNotEmpty()) data.append('\n'); data.append(l.substring(5).trimStart()) }
                    }
                }
            } catch (e: Trouble) { throw e } catch (e: java.io.IOException) { throw Trouble("Jawaban ${a.provider.name} terputus", 0, e) }
            if (!sum.ended) throw Trouble("Jawaban ${a.provider.name} terputus", 0)
            return sum.done()
        }
    }

    // ---------- OpenAI's older way, which nearly everyone speaks ----------

    private fun chat(a: Ask): JsonObject {
        val out = ArrayList<JsonElement>()
        if (a.system.isNotEmpty()) out += obj("role" to "system", "content" to a.system)
        val router = a.provider.id == "openrouter"
        // a picture that a tool brought has to come from "user", after all the tools' answers
        val brought = ArrayList<JsonElement>()
        fun flush() { if (brought.isNotEmpty()) { out += obj("role" to "user", "content" to arr(listOf(obj("type" to "text", "text" to "Gambar dari alat:")) + brought)); brought.clear() } }
        fun picture(f: Attach) = a.read(f)?.let { b -> if (f.isImage && a.model.seesImage) obj("type" to "image_url", "image_url" to obj("url" to "data:${f.mime};base64,${b64(b)}")) else if (f.mime == "application/pdf" && a.model.seesFile) obj("type" to "file", "file" to obj("filename" to f.name, "file_data" to "data:${f.mime};base64,${b64(b)}")) else null }
        for (i in a.items) when (i.role) {
            "ai" -> { flush(); out += i.raw?.takeIf { i.api == api(a.provider, a.model) } ?: obj("role" to "assistant", "content" to (i.text.ifEmpty { null } ?: "…".takeIf { i.calls.isEmpty() }), "tool_calls" to i.calls.map { c -> obj("id" to c.id, "type" to "function", "function" to obj("name" to c.name, "arguments" to c.args.toString())) }.ifEmpty { null }) }
            "alat" -> { out += obj("role" to "tool", "tool_call_id" to i.callId, "content" to i.text.ifEmpty { "(kosong)" }); brought += i.images.mapNotNull(::picture) }
            else -> { flush(); val p = i.images.mapNotNull(::picture); out += obj("role" to "user", "content" to if (p.isEmpty()) i.text.ifEmpty { "Lihat lampiran." } else arr(listOf(obj("type" to "text", "text" to i.text.ifEmpty { "Lihat lampiran." })) + p)) }
        }
        flush()
        return obj("model" to a.model.id, "messages" to out, "stream" to true, "stream_options" to obj("include_usage" to true), "tools" to a.tools.map { obj("type" to "function", "function" to obj("name" to it.name, "description" to it.about, "parameters" to it.takes)) }.ifEmpty { null },
            "reasoning_effort" to a.effort.ifEmpty { null }.takeIf { !router }, "reasoning" to (if (router && a.effort.isNotEmpty()) obj("effort" to a.effort) else null), "modalities" to (if (router && a.model.makesImage) (if (a.model.writes) arr("image", "text") else arr("image")) else null), "usage" to (if (router) obj("include" to true) else null))
    }
    // ---------- OpenAI's newer way, for its API and for ChatGPT's plan ----------

    private fun responses(a: Ask): JsonObject {
        val out = ArrayList<JsonElement>()
        fun pictures(i: Item) = i.images.mapNotNull { f -> val b = a.read(f) ?: return@mapNotNull null
            if (f.isImage && a.model.seesImage) obj("type" to "input_image", "image_url" to "data:${f.mime};base64,${b64(b)}") else if (f.mime == "application/pdf" && a.model.seesFile) obj("type" to "input_file", "filename" to f.name, "file_data" to "data:${f.mime};base64,${b64(b)}") else null }
        val plan = a.provider.kind == "chatgpt"
        for (i in a.items) when (i.role) {
            "ai" -> if (i.raw is JsonArray && i.api == api(a.provider, a.model)) out.addAll(i.raw) else { if (i.text.isNotEmpty()) out += obj("role" to "assistant", "content" to i.text); i.calls.forEach { c -> out += obj("type" to "function_call", "call_id" to c.id, "name" to c.name, "arguments" to c.args.toString(), "namespace" to ("lumi".takeIf { plan })) } }
            "alat" -> out += obj("type" to "function_call_output", "call_id" to i.callId, "output" to pictures(i).let { p -> if (p.isEmpty()) i.text else arr(listOf(obj("type" to "input_text", "text" to i.text)) + p) })
            else -> out += obj("role" to "user", "content" to arr(listOf(obj("type" to "input_text", "text" to i.text.ifEmpty { "Lihat lampiran." })) + pictures(i)))
        }
        val tools = a.tools.map { obj("type" to "function", "name" to it.name, "description" to it.about, "parameters" to it.takes, "strict" to false) }
        return obj("model" to a.model.id, "instructions" to a.system.ifEmpty { null }, "input" to out, "store" to false, "stream" to true, "include" to arr("reasoning.encrypted_content"),
            // ChatGPT's plan takes functions only within a namespace
            "tools" to (if (tools.isEmpty()) null else if (plan) arr(obj("type" to "namespace", "name" to "lumi", "description" to "Alat LumiAssistant untuk mengerjakan proyek", "tools" to tools)) else tools), "reasoning" to (if (a.effort.isNotEmpty()) obj("effort" to a.effort) else null))
    }

    // ---------- Anthropic's way ----------

    private fun messages(a: Ask): JsonObject {
        val out = ArrayList<Pair<String, ArrayList<JsonElement>>>()
        fun add(role: String, parts: List<JsonElement>) { if (parts.isEmpty()) return; if (out.lastOrNull()?.first == role) out.last().second.addAll(parts) else out += role to ArrayList(parts) }
        fun pictures(i: Item) = i.images.mapNotNull { f -> val b = a.read(f) ?: return@mapNotNull null
            if (f.isImage && a.model.seesImage) obj("type" to "image", "source" to obj("type" to "base64", "media_type" to f.mime, "data" to b64(b))) else if (f.mime == "application/pdf" && a.model.seesFile) obj("type" to "document", "source" to obj("type" to "base64", "media_type" to f.mime, "data" to b64(b))) else null }
        for (i in a.items) when (i.role) {
            "ai" -> add("assistant", if (i.raw is JsonArray && i.api == api(a.provider, a.model)) i.raw else listOfNotNull(i.text.ifBlank { null }?.let { obj("type" to "text", "text" to it.trimEnd()) }) + i.calls.map { obj("type" to "tool_use", "id" to it.id, "name" to it.name, "input" to it.args) })
            "alat" -> add("user", listOf(obj("type" to "tool_result", "tool_use_id" to i.callId, "content" to arr(listOf(obj("type" to "text", "text" to i.text.ifBlank { "(kosong)" })) + pictures(i)))))
            else -> add("user", pictures(i) + obj("type" to "text", "text" to i.text.ifBlank { "Lihat lampiran." }))
        }
        // what stays the same is kept over there for a while and costs less
        val keep = obj("type" to "ephemeral")
        val msgs = out.mapIndexed { n, (r, p) -> obj("role" to r, "content" to if (n == out.lastIndex && r == "user") arr(p.dropLast(1) + JsonObject(p.last().jsonObject + ("cache_control" to keep))) else arr(p)) }
        return obj("model" to a.model.id, "max_tokens" to 32_000, "stream" to true, "system" to (if (a.system.isEmpty()) null else arr(obj("type" to "text", "text" to a.system, "cache_control" to keep))), "messages" to msgs,
            "tools" to a.tools.map { obj("name" to it.name, "description" to it.about, "input_schema" to it.takes) }.ifEmpty { null }, "thinking" to (if (a.effort.isNotEmpty()) obj("type" to "adaptive") else null), "output_config" to (if (a.effort.isNotEmpty()) obj("effort" to a.effort) else null))
    }

    /** Puts an answer together from its pieces */
    private abstract class Sum(val onText: (String) -> Unit) {
        val text = StringBuilder(); val calls = ArrayList<Call>(); var used = Used(calls = 1); var ended = false; val images = ArrayList<ByteArray>(); var cut = false
        abstract fun take(e: JsonElement, p: Provider)
        abstract fun whole(e: JsonElement)
        abstract fun done(): Answer
        fun say(s: String?) { if (!s.isNullOrEmpty()) { text.append(s); onText(text.toString()) } }
        fun args(s: String?) = (parse(s?.ifBlank { null } ?: "{}") as? JsonObject) ?: obj("_rusak" to s)
    }
    private class Chat(onText: (String) -> Unit) : Sum(onText) {
        private class Part { var id = ""; var name = ""; val args = StringBuilder(); var extra: JsonElement? = null }
        private val parts = java.util.TreeMap<Int, Part>(); private val thought = StringBuilder(); private val details = ArrayList<JsonElement>()
        override fun take(e: JsonElement, p: Provider) {
            e["usage"]?.let(::count)
            val c = e["choices"][0] ?: return
            piece(c["delta"] ?: c["message"]); c["finish_reason"].s?.let { ended = true; cut = it == "length" }
        }
        private fun count(u: JsonElement) { used = Used(u["prompt_tokens"].n ?: 0, u["completion_tokens"].n ?: 0, 1, u["cost"].let { (it as? JsonPrimitive)?.doubleOrNull } ?: 0.0) }
        private fun piece(d: JsonElement?) {
            say(d["content"].s); d["reasoning_content"].s?.let(thought::append); d["reasoning_details"].list.let(details::addAll)
            d["images"].list.forEach { (it["image_url"]["url"].s)?.substringAfter("base64,", "")?.takeIf { it.isNotEmpty() }?.let { images += unb64(it) } }
            d["tool_calls"].list.forEachIndexed { n, t -> val q = parts.getOrPut(t["index"].n?.toInt() ?: n) { Part() }; t["id"].s?.takeIf { it.isNotEmpty() }?.let { q.id = it }; t["function"]["name"].s?.let { if (q.name.isEmpty()) q.name = it }; t["function"]["arguments"].let { a -> q.args.append(if (a is JsonObject) a.toString() else a.s.orEmpty()) }; t["extra_content"]?.let { q.extra = it } }
        }
        override fun whole(e: JsonElement) { e["usage"]?.let(::count); piece(e["choices"][0]["message"]); ended = true }
        override fun done(): Answer {
            parts.values.filter { it.name.isNotEmpty() }.forEach { calls += Call(it.id.ifEmpty { "c" + newId(8) }, it.name, args(it.args.toString())) }
            val q = parts.values.filter { it.name.isNotEmpty() }
            val raw = obj("role" to "assistant", "content" to text.toString().ifEmpty { null }, "reasoning_content" to thought.toString().ifEmpty { null }, "reasoning_details" to details.ifEmpty { null }, "tool_calls" to calls.mapIndexed { n, c -> obj("id" to c.id, "type" to "function", "function" to obj("name" to c.name, "arguments" to c.args.toString()), "extra_content" to q[n].extra) }.ifEmpty { null })
            return Answer(text.toString(), calls, raw.takeIf { text.isNotEmpty() || calls.isNotEmpty() }, used, images, cut)
        }
    }
    private class Responses(onText: (String) -> Unit) : Sum(onText) {
        private var out: List<JsonElement> = emptyList(); private val seen = ArrayList<JsonElement>()
        override fun take(e: JsonElement, p: Provider) {
            when (e["type"].s) {
                "response.output_text.delta" -> say(e["delta"].s)
                "response.output_item.done" -> e["item"]?.let(seen::add)
                "response.completed", "response.incomplete" -> { whole(e["response"]!!); cut = e["type"].s == "response.incomplete" }
                "response.failed", "error" -> { val x = e["response"]["error"] ?: e["error"] ?: e; throw refused(if (x["code"].s?.contains("limit") == true) 429 else 500, obj("error" to x).toString(), p, null) }
            }
        }
        override fun whole(e: JsonElement) { out = e["output"].list.ifEmpty { seen }; ended = true; e["usage"]?.let { used = Used(it["input_tokens"].n ?: 0, it["output_tokens"].n ?: 0, 1) } }
        override fun done(): Answer {
            if (text.isEmpty()) out.filter { it["type"].s == "message" }.forEach { m -> m["content"].list.forEach { text.append(it["text"].s.orEmpty()) } }
            out.filter { it["type"].s == "function_call" }.forEach { calls += Call(it["call_id"].s ?: newId(), it["name"].s.orEmpty(), args(it["arguments"].s)) }
            // what isn't kept over there may not be named by its number again
            val raw = arr(out.filter { it["type"].s != "reasoning" || it["encrypted_content"] != null }.map { i -> JsonObject((i as JsonObject).filterKeys { it != "id" && it != "status" }) })
            return Answer(text.toString(), calls, raw.takeIf { it.isNotEmpty() }, used, images, cut)
        }
    }
    private class Messages(onText: (String) -> Unit) : Sum(onText) {
        private val blocks = java.util.TreeMap<Int, MutableMap<String, JsonElement>>(); private val inputs = HashMap<Int, StringBuilder>()
        override fun take(e: JsonElement, p: Provider) {
            val i = e["index"].n?.toInt() ?: 0
            when (e["type"].s) {
                "message_start" -> count(e["message"]["usage"])
                "content_block_start" -> blocks[i] = LinkedHashMap(e["content_block"] as JsonObject).also { if (it["type"].s == "tool_use") inputs[i] = StringBuilder() }
                "content_block_delta" -> { val d = e["delta"]; val b = blocks[i] ?: return
                    fun more(k: String, v: String?) { if (v != null) b[k] = JsonPrimitive((b[k].s ?: "") + v) }
                    when (d["type"].s) { "text_delta" -> { more("text", d["text"].s); say(d["text"].s) }; "input_json_delta" -> inputs[i]?.append(d["partial_json"].s.orEmpty()); "thinking_delta" -> more("thinking", d["thinking"].s); "signature_delta" -> more("signature", d["signature"].s) } }
                "message_delta" -> { count(e["usage"]); e["delta"]["stop_reason"].s?.let { cut = it == "max_tokens"; ended = true; if (it == "refusal") say("\n(Claude menolak permintaan ini.)") } }
                "message_stop" -> ended = true
                "error" -> throw refused(when (e["error"]["type"].s) { "overloaded_error" -> 529; "rate_limit_error" -> 429; "api_error" -> 500; else -> 400 }, e.toString(), p, null)
            }
        }
        private fun count(u: JsonElement?) { if (u == null) return; val into = (u["input_tokens"].n ?: 0) + (u["cache_read_input_tokens"].n ?: 0) + (u["cache_creation_input_tokens"].n ?: 0); used = Used(maxOf(used.into, into), u["output_tokens"].n ?: used.out, 1) }
        override fun whole(e: JsonElement) { e["content"].list.forEachIndexed { i, b -> blocks[i] = LinkedHashMap(b as JsonObject); say(b["text"].s) }; count(e["usage"]); ended = true }
        override fun done(): Answer {
            inputs.forEach { (i, s) -> blocks[i]!!["input"] = args(s.toString()) }
            blocks.values.filter { it["type"].s == "tool_use" }.forEach { calls += Call(it["id"].s!!, it["name"].s!!, it["input"] as? JsonObject ?: JsonObject(emptyMap())) }
            val raw = arr(blocks.values.filter { it["type"].s != "text" || !it["text"].s.isNullOrBlank() }.map { JsonObject(it) })
            return Answer(text.toString(), calls, raw.takeIf { it.isNotEmpty() }, used, images, cut)
        }
    }

    /** A picture from words */
    fun paint(p: Provider, m: Model, key: String?, words: String): ByteArray {
        if (p.id == "openrouter" || p.kind == "chat" && m.writes && m.makesImage && p.id != "gemini") return once(Ask(p, m, "", "", listOf(Item("user", words)), emptyList(), key) { null }, Tap()) {}.images.firstOrNull() ?: throw Trouble("${m.title} tidak memberi gambar")
        val r = answered(net.call("POST", "${p.url.trimEnd('/')}/images/generations", heads(p, key), obj("model" to m.id, "prompt" to words, "n" to 1, "response_format" to ("b64_json".takeIf { "gpt-image" !in m.id })), 300_000), p)["data"][0]
        return r["b64_json"].s?.let(::unb64) ?: r["url"].s?.let { u -> net.open(Req("GET", u), inner = false).use { it.stream.readUpTo(30_000_000) } } ?: throw Trouble("${m.title} tidak memberi gambar")
    }

    companion object {
        /** A second, in milliseconds; the tests make it shorter */
        @Volatile var PACE = 1000L
        /** What a model kept for itself is only given back to the same one */
        fun api(p: Provider, m: Model) = when (p.kind) { "messages" -> "messages:"; "responses", "chatgpt" -> "responses:"; else -> "chat:" } + p.id + "/" + m.id
        fun heads(p: Provider, key: String?): Map<String, String> = when {
            key.isNullOrBlank() -> emptyMap()
            p.kind == "messages" -> mapOf("x-api-key" to key, "anthropic-version" to "2023-06-01")
            else -> mapOf("Authorization" to "Bearer $key") + if (p.id == "openrouter") mapOf("X-Title" to "LumiAssistant", "HTTP-Referer" to "https://github.com/vickvam/LumiSuite") else emptyMap()
        }
        fun answered(r: Pair<Int, String>, p: Provider): JsonElement { if (r.first >= 400) throw refused(r.first, r.second, p, null); return parse(r.second) ?: throw Trouble("Jawaban ${p.name} tidak terbaca", 502) }
        private val GONE = Regex("insufficient_quota|insufficient[ _](?:balance|credits|funds)|credit balance|billing_hard_limit|exceeded your current quota|usage.limit|sharing_usage|out of credits|payment required|quota.*(?:day|month)", RegexOption.IGNORE_CASE)
        fun refused(code: Int, body: String, p: Provider, r: Res?): Trouble {
            val e = parse(body).let { if (it is JsonArray) it[0] else it }; val x = e["error"]
            val said = (x["message"].s ?: x.s ?: e["message"].s ?: e["detail"].s ?: body).trim().take(300)
            val all = "$said ${x["code"].s} ${x["type"].s}"
            val wait = r?.header("retry-after")?.toLongOrNull()
            if (code == 402 || code in listOf(400, 403, 429, 500) && GONE.containsMatchIn(all) || code == 429 && (wait ?: 0) > 180) return Spent("Jatah atau saldo ${p.name} habis", wait?.let { now() + it * 1000 } ?: 0)
            return Trouble(when (code) {
                401 -> "Kunci ${p.name} ditolak. Periksa di Pengaturan"
                403 -> "${p.name} menolak akses: $said"
                404 -> "Model atau alamat ${p.name} tidak ditemukan: $said"
                413 -> "Isinya terlalu besar untuk ${p.name}"
                429 -> "${p.name} sedang membatasi permintaan"
                in 500..599 -> "${p.name} sedang bermasalah ($code)"
                else -> "${p.name}: $said"
            }, code)
        }
    }
}
