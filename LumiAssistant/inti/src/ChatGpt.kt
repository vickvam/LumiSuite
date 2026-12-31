package lumi.assistant.inti

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.*
import java.net.InetAddress
import java.net.ServerSocket
import java.net.URLDecoder

/** The sign-in OpenAI offers to open apps that run on your own device: your ChatGPT plan pays, and you see and limit it in ChatGPT's settings.
 *  `host`: what this device is called over there, always the same */
@Serializable data class Pass(val client: String, val host: String, val access: String, val refresh: String, val until: Long, val scopes: String = "", val name: String = "")

class ChatGpt(private val net: Net, private val auth: String = "https://auth.openai.com") {
    /** Opens OpenAI's page and waits for it to come back to this device. */
    fun enter(old: Pass?, open: (String) -> Unit, wait: Int = 300, answer: String = DONE): Pass {
        val door = runCatching { ServerSocket(1455, 4, InetAddress.getByName("127.0.0.1")) }.getOrElse { ServerSocket(0, 4, InetAddress.getByName("127.0.0.1")) }
        val back = "http://127.0.0.1:${door.localPort}/auth/callback"; val state = newId(32); val secret = newId(64); val once = newId(32); val host = old?.host ?: ("lumi-" + newId(24))
        val q = listOf("response_type" to "code", "client_id" to (old?.client ?: "dynamic_agent_client"), "ext_agent_host_id" to host, "agent_name_hint" to "LumiAssistant", "redirect_uri" to back, "scope" to "openid profile email offline_access resource.invoke chatgpt.tokens.use.direct", "resource" to "https://api.openai.com/v1", "state" to state, "nonce" to once, "code_challenge" to b64url(sha256(secret.toByteArray())), "code_challenge_method" to "S256")
        door.use {
            open("$auth/api/accounts/authorize?" + q.joinToString("&") { "${it.first}=${enc(it.second)}" })
            val end = now() + wait * 1000L
            while (true) {
                door.soTimeout = (end - now()).toInt().coerceAtLeast(1)
                val c = try { door.accept() } catch (e: java.net.SocketTimeoutException) { throw Trouble("Belum ada jawaban dari halaman masuk ChatGPT. Coba lagi") }
                val got = c.use { s ->
                    s.soTimeout = 5000; val line = runCatching { s.getInputStream().bufferedReader().readLine() }.getOrNull().orEmpty()
                    val path = line.split(' ').getOrElse(1) { "" }; val ok = path.startsWith("/auth/callback")
                    val b = (if (ok) answer else "").toByteArray(); runCatching { s.getOutputStream().run { write("HTTP/1.1 ${if (ok) "200 OK" else "404 Not Found"}\r\nContent-Type: text/html; charset=utf-8\r\nContent-Length: ${b.size}\r\nConnection: close\r\n\r\n".toByteArray()); write(b); flush() } }
                    if (ok) path.substringAfter('?', "").split('&').associate { it.substringBefore('=') to URLDecoder.decode(it.substringAfter('=', ""), "UTF-8") } else null
                } ?: continue
                if (got["state"] != state) continue
                got["error"]?.let { throw Trouble("ChatGPT menolak: ${got["error_description"] ?: it}") }
                val client = got["client_id"] ?: old?.client ?: throw Trouble("ChatGPT tidak memberi tanda pengenal aplikasi")
                if (old != null && got["client_id"].let { it != null && it != old.client }) throw Trouble("Jawaban ChatGPT tidak cocok dengan akun sebelumnya. Keluar dulu, lalu masuk lagi")
                val t = token("grant_type" to "authorization_code", "client_id" to client, "code" to (got["code"] ?: throw Trouble("ChatGPT tidak memberi kode")), "redirect_uri" to back, "code_verifier" to secret, "resource" to "https://api.openai.com/v1")
                val claims = t["id_token"].s?.split('.')?.getOrNull(1)?.let { p -> parse(String(java.util.Base64.getUrlDecoder().decode(p))) }
                if (claims != null && claims["nonce"].s.let { it != null && it != once }) throw Trouble("Jawaban ChatGPT tidak cocok dengan permintaan ini")
                val p = Pass(client, host, t["access_token"].s ?: throw Trouble("ChatGPT tidak memberi akses"), t["refresh_token"].s.orEmpty(), now() + (t["expires_in"].n ?: 3600) * 1000, t["scope"].s.orEmpty(), claims["email"].s ?: claims["name"].s.orEmpty())
                if (p.scopes.isNotEmpty() && "chatgpt.tokens.use.direct" !in p.scopes) throw Trouble("Akun ini belum diizinkan memakai jatah ChatGPT di aplikasi lain. Pakai API key OpenAI")
                return p
            }
        }
        @Suppress("UNREACHABLE_CODE") error("")
    }
    fun fresh(p: Pass): Pass {
        if (p.until - now() > 5 * 60_000) return p
        if (p.refresh.isEmpty()) throw Trouble("Sesi ChatGPT habis. Masuk lagi di Pengaturan", 401)
        val t = token("grant_type" to "refresh_token", "client_id" to p.client, "refresh_token" to p.refresh, "resource" to "https://api.openai.com/v1")
        return p.copy(access = t["access_token"].s ?: throw Trouble("Sesi ChatGPT habis. Masuk lagi di Pengaturan", 401), refresh = t["refresh_token"].s ?: p.refresh, until = now() + (t["expires_in"].n ?: 3600) * 1000, scopes = t["scope"].s ?: p.scopes)
    }
    private fun token(vararg f: Pair<String, String>): JsonElement = net.open(Req("POST", "$auth/api/accounts/oauth/token", mapOf("Content-Type" to "application/x-www-form-urlencoded", "Accept" to "application/json"), f.joinToString("&") { "${it.first}=${enc(it.second)}" }.toByteArray(), 30_000)).use { r ->
        val t = r.text(200_000); val j = parse(t)
        if (r.code >= 400) throw Trouble(if ("invalid_grant" in t) "Sesi ChatGPT habis. Masuk lagi di Pengaturan" else "ChatGPT menolak (${r.code}): ${(j["error_description"].s ?: j["error"]["message"].s ?: j["error"].s).orEmpty().take(200)}", if ("invalid_grant" in t) 401 else r.code)
        j ?: throw Trouble("Jawaban ChatGPT tidak terbaca")
    }
    companion object { const val DONE = "<!doctype html><meta charset=utf-8><meta name=viewport content='width=device-width'><title>LumiAssistant</title><body style='margin:0;min-height:100vh;display:grid;place-items:center;font:600 18px system-ui;color:#F0F8FF;background:linear-gradient(#0B3C8C,#030F2C)'>Berhasil. Kembali ke LumiAssistant." }
}
