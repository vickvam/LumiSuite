package lumi.assistant.inti

import kotlinx.coroutines.*
import kotlinx.serialization.json.*
import java.io.File

/** Claude by its own program, unchanged and signed in by you. This app neither asks for that sign-in nor sees it: it only starts the program
 *  and offers it the project's tools, so what one may do is decided in the same place for every model. */
class ClaudeCode(private val home: File, private val start: (List<String>) -> ProcessBuilder) {
    class Said(val text: String, val session: String?, val used: Used)
    suspend fun run(model: String, effort: String, system: String, prompt: String, images: List<Pair<String, ByteArray>>, counter: Counter, session: String?, onText: (String) -> Unit): Said = withContext(Dispatchers.IO) {
        val at = File(home, "cache/claude-${newId(6)}").apply { mkdirs() }
        // the word for the tools stands in a file, not among what other programs can see
        val tools = File(at, "alat.json").apply { writeText(obj("mcpServers" to obj("lumi" to obj("type" to "http", "url" to counter.url, "headers" to obj("Authorization" to "Bearer ${counter.word}")))).toString()) }
        val about = File(at, "sistem.md").apply { writeText(system) }
        runCatching { at.setReadable(true, false); at.setExecutable(true, false); tools.setReadable(true, false); about.setReadable(true, false) }
        val cmd = mutableListOf("claude", "-p", "--input-format", "stream-json", "--output-format", "stream-json", "--verbose", "--include-partial-messages", "--model", model, "--append-system-prompt-file", about.path, "--mcp-config", tools.path, "--strict-mcp-config", "--tools", "WebSearch,WebFetch", "--allowedTools", "mcp__lumi,WebSearch,WebFetch", "--setting-sources", "")
        if (effort.isNotEmpty()) cmd += listOf("--effort", effort)
        if (session != null) cmd += listOf("--resume", session)
        val b = start(cmd).directory(at); b.environment()["MCP_TOOL_TIMEOUT"] = "14400000"; b.environment()["MCP_TIMEOUT"] = "60000"
        val p = try { b.start() } catch (e: java.io.IOException) { throw Trouble("Claude Code belum terpasang di komputer ini. Pasang dari claude.com/code, lalu masuk dengan akun Anda") }
        val bad = StringBuffer(); kotlin.concurrent.thread(isDaemon = true) { runCatching { p.errorStream.bufferedReader().forEachLine { if (bad.length < 6000) bad.append(it).append('\n') } } }
        val job = currentCoroutineContext().job.invokeOnCompletion { if (p.isAlive) p.destroy() }
        try {
            val o = p.outputStream
            o.write((obj("type" to "user", "message" to obj("role" to "user", "content" to images.map { (k, x) -> obj("type" to "image", "source" to obj("type" to "base64", "media_type" to k, "data" to b64(x))) } + obj("type" to "text", "text" to prompt))).toString() + "\n").toByteArray()); o.flush()
            var id: String? = null; val now = StringBuilder(); var end: JsonElement? = null; var until = 0L
            runInterruptible {
                val r = p.inputStream.bufferedReader()
                while (true) {
                    val e = parse(r.readLine() ?: break) ?: continue
                    e["session_id"].s?.let { id = it }
                    when (e["type"].s) {
                        "stream_event" -> if (e["parent_tool_use_id"].s == null) { val x = e["event"]; if (x["type"].s == "message_start") now.clear(); x["delta"]["text"].s?.let { now.append(it); onText(now.toString()) } }
                        "rate_limit_event" -> { val i = e["rate_limit_info"]; if (i["status"].s == "rejected") until = (i["resetsAt"].n ?: 0) * 1000 }
                        "result" -> { end = e; o.close() }
                    }
                }
            }
            val e = end; val text = e["result"].s.orEmpty()
            if (e == null || e["is_error"].b || e["subtype"].s != "success") {
                val say = (text + " " + e["errors"].list.mapNotNull { it.s }.joinToString("; ") + " " + bad).trim()
                if (until > 0 || Regex("(?i)usage limit|limit reached|hit your .*limit|out of .*usage").containsMatchIn(say)) throw Spent("Jatah langganan Claude habis", if (until > now()) until else Regex("\\|(\\d{10})").find(say)?.groupValues?.get(1)?.toLong()?.times(1000) ?: 0)
                if (Regex("(?i)not logged in|/login|authentication|oauth|invalid api key|401").containsMatchIn(say)) throw Trouble("Claude Code belum masuk. Buka terminal, ketik claude, lalu masuk dengan akun Anda", 401)
                if (session != null && Regex("(?i)no conversation|session").containsMatchIn(say)) throw Trouble("sesi", 410)
                throw Trouble("Claude Code: ${say.take(300).ifEmpty { "berhenti tanpa jawaban" }}", if (Regex("529|overloaded|500|503").containsMatchIn(say)) 529 else 400)
            }
            val u = e["usage"]
            Said(text, id, Used((u["input_tokens"].n ?: 0) + (u["cache_read_input_tokens"].n ?: 0) + (u["cache_creation_input_tokens"].n ?: 0), u["output_tokens"].n ?: 0, (e["num_turns"].n ?: 1).toInt()))
        } finally { job.dispose(); if (p.isAlive) p.destroy(); at.wipe() }
    }
}
