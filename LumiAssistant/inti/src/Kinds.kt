package lumi.assistant.inti

import kotlinx.serialization.json.JsonElement

/** The providers that are known from the start, and what can be found out about a model. */
object Kinds {
    val known = listOf(
        Provider("claudecode", "Claude (langganan)", "claudecode", models = listOf("opus" to "Claude Opus", "sonnet" to "Claude Sonnet", "haiku" to "Claude Haiku").map { (i, n) -> Model(i, n, if (i == "haiku") emptyList() else listOf("low", "medium", "high", "xhigh", "max"), seesImage = true, seesFile = true, context = 200_000) }),
        Provider("chatgpt", "ChatGPT (langganan)", "chatgpt", "https://api.openai.com/v1"),
        Provider("anthropic", "Claude API", "messages", "https://api.anthropic.com/v1", keyPage = "https://platform.claude.com/settings/keys"),
        Provider("openai", "OpenAI API", "responses", "https://api.openai.com/v1", keyPage = "https://platform.openai.com/api-keys"),
        Provider("deepseek", "DeepSeek", "chat", "https://api.deepseek.com/v1", keyPage = "https://platform.deepseek.com/api_keys"),
        Provider("gemini", "Google Gemini", "chat", "https://generativelanguage.googleapis.com/v1beta/openai", keyPage = "https://aistudio.google.com/apikey"),
        Provider("openrouter", "OpenRouter", "chat", "https://openrouter.ai/api/v1", keyPage = "https://openrouter.ai/settings/keys"),
        Provider("groq", "Groq", "chat", "https://api.groq.com/openai/v1", keyPage = "https://console.groq.com/keys"),
        Provider("xai", "xAI Grok", "chat", "https://api.x.ai/v1", keyPage = "https://console.x.ai"),
        Provider("moonshot", "Moonshot Kimi", "chat", "https://api.moonshot.ai/v1", keyPage = "https://platform.moonshot.ai/console/api-keys"),
        Provider("zai", "Z.ai GLM", "chat", "https://api.z.ai/api/paas/v4", keyPage = "https://z.ai/manage-apikey/apikey-list"),
    )
    val subscriptions = setOf("claudecode", "chatgpt")

    /** What a name alone tells. It may be wrong, so it says "daftar" and you can change it. */
    fun guess(id: String, provider: String = "", name: String = ""): Model {
        val i = id.lowercase().substringAfterLast('/')
        fun has(vararg w: String) = w.any { it in i }
        val picture = has("gpt-image", "dall-e", "imagen", "flux", "stable-diffusion", "seedream", "nano-banana") || has("image") && has("gemini", "gpt", "qwen")
        val sees = !picture && (has("claude", "gemini", "gemma-3", "gemma-4", "gpt-4o", "gpt-4.1", "gpt-5", "gpt-6", "o3", "o4", "pixtral", "llama-4", "-vl", "vision", "4.5v", "4.6v", "grok-4", "grok-5", "kimi-k2.5", "kimi-k3", "omni") && !has("gpt-oss"))
        val efforts = when {
            picture -> emptyList()
            has("claude") -> if (has("haiku-4", "sonnet-4-5", "sonnet-4-0", "opus-4-1", "opus-4-0", "claude-3")) emptyList() else listOf("low", "medium", "high", "max")
            has("gpt-5", "gpt-6", "o3", "o4") -> listOf("low", "medium", "high")
            has("gemini-2.5", "gemini-3", "gemini-4", "gpt-oss", "grok-3-mini", "grok-4", "grok-5") -> listOf("low", "medium", "high")
            else -> emptyList()
        }
        return Model(id, name, efforts, sees, sees && has("claude", "gemini", "gpt-4o", "gpt-5", "gpt-6"), !picture || has("gemini"), picture, 0, "daftar")
    }

    /** Not made for talk or pictures */
    private fun other(id: String) = listOf("embed", "whisper", "tts", "transcri", "moderation", "realtime", "audio", "rerank", "guard", "davinci", "babbage", "sora", "veo", "lyria", "aqa", "live").any { it in id.lowercase() }

    fun models(net: Net, p: Provider, key: String?): List<Model> {
        if (p.kind == "claudecode") return known.first { it.id == "claudecode" }.models
        val r = Brain.answered(net.call("GET", "${p.url.trimEnd('/')}/models" + if (p.kind == "messages") "?limit=200" else "", Brain.heads(p, key), timeoutMs = 25_000), p)
        val all = (r["data"] ?: r["models"]).list
        return all.mapNotNull { m -> one(m, p) }.filter { !other(it.id) }.distinctBy { it.id }.sortedByDescending { it.sure == "penyedia" }
            .ifEmpty { throw Trouble("${p.name} tidak memberi daftar model. Tulis nama modelnya sendiri.") }
    }

    fun one(m: JsonElement, p: Provider): Model? {
        val id = (m["id"].s ?: m["slug"].s ?: m["name"].s)?.removePrefix("models/") ?: return null
        if (m["visibility"].s.let { it != null && it != "list" }) return null
        val name = m["display_name"].s ?: m["name"].s?.takeIf { it != id && !it.startsWith("models/") }.orEmpty()
        val g = guess(id, p.id, name)
        val context = (m["context_length"].n ?: m["max_input_tokens"].n ?: m["context_window"].n ?: m["inputTokenLimit"].n ?: 0).toInt()
        // Anthropic
        m["capabilities"]?.takeIf { it["image_input"] != null }?.let { c ->
            val e = c["effort"]
            return g.copy(efforts = if (e["supported"].b) listOf("low", "medium", "high", "xhigh", "max").filter { e[it]["supported"].b } else emptyList(), seesImage = c["image_input"]["supported"].b, seesFile = c["pdf_input"]["supported"].b, writes = true, makesImage = false, context = context, sure = "penyedia")
        }
        // OpenRouter, and others that say it the same way
        val into = (m["architecture"]["input_modalities"] ?: m["input_modalities"]).list.mapNotNull { it.s }; val out = (m["architecture"]["output_modalities"] ?: m["output_modalities"]).list.mapNotNull { it.s }
        if (into.isNotEmpty()) {
            val can = m["supported_parameters"].list.mapNotNull { it.s }
            val e = (m["reasoning"]["supported_efforts"] ?: m["supported_reasoning_levels"] ?: m["supported_reasoning_efforts"]).list.mapNotNull { it.s ?: it["effort"].s }.filter { it != "none" }
            return g.copy(efforts = e.ifEmpty { if ("reasoning" in can || "reasoning_effort" in can) g.efforts.ifEmpty { listOf("low", "medium", "high") } else emptyList() }, seesImage = "image" in into, seesFile = "file" in into, writes = out.isEmpty() || "text" in out, makesImage = "image" in out, context = context, sure = "penyedia")
        }
        val e = (m["supported_reasoning_levels"] ?: m["supported_reasoning_efforts"]).list.mapNotNull { it.s ?: it["effort"].s }
        return g.copy(efforts = e.ifEmpty { g.efforts }, context = context)
    }

    /** A tiny picture is sent: a model that can't see refuses it, or doesn't know its color. */
    suspend fun sees(brain: Brain, p: Provider, m: Model, key: String?): Boolean {
        val red = unb64("iVBORw0KGgoAAAANSUhEUgAAAEAAAABACAIAAAAlC+aJAAAAUklEQVR42u3PQQkAAAgEsItpHWOaxhC+hcEKLJl6LQICAgICAgICAgICAgICAgICAgICAgICAgICAgICAgICAgICAgICAgICAgICAgICAgIClwUQYa3JK5PGCwAAAABJRU5ErkJggg==")
        return try { brain.think(Ask(p, m.copy(seesImage = true), "", "", listOf(Item("user", "What color is this picture? Answer with one word.", listOf(Attach("x", "warna.png", "image/png")))), emptyList(), key, { red })).text.lowercase().let { "red" in it || "merah" in it } }
        catch (e: Spent) { throw e } catch (e: Trouble) { if (e.code in 400..422 && e.code != 401 && e.code != 403) false else throw e }
    }
}
