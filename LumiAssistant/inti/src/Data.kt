package lumi.assistant.inti

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.*

// What a project, its team and its board are made of. The same on Windows, on the phone and in the cloud.

val JSON = Json { ignoreUnknownKeys = true; encodeDefaults = false; explicitNulls = false; coerceInputValues = true }

fun obj(vararg p: Pair<String, Any?>): JsonObject = JsonObject(LinkedHashMap<String, JsonElement>().apply { p.forEach { (k, v) -> if (v != null) put(k, el(v)) } })
fun arr(vararg p: Any?): JsonArray = JsonArray(p.filterNotNull().map(::el))
fun arr(p: Iterable<Any?>): JsonArray = JsonArray(p.filterNotNull().map(::el))
fun el(v: Any?): JsonElement = when (v) { null -> JsonNull; is JsonElement -> v; is String -> JsonPrimitive(v); is Number -> JsonPrimitive(v); is Boolean -> JsonPrimitive(v); is Map<*, *> -> JsonObject(v.entries.associate { it.key.toString() to el(it.value) }); is Iterable<*> -> JsonArray(v.map(::el)); else -> JsonPrimitive(v.toString()) }
fun parse(s: String): JsonElement? = runCatching { JSON.parseToJsonElement(s) }.getOrNull()
operator fun JsonElement?.get(k: String): JsonElement? = (this as? JsonObject)?.get(k)?.takeIf { it !is JsonNull }
operator fun JsonElement?.get(i: Int): JsonElement? = (this as? JsonArray)?.getOrNull(i)
val JsonElement?.s: String? get() = (this as? JsonPrimitive)?.contentOrNull
val JsonElement?.n: Long? get() = (this as? JsonPrimitive)?.let { it.longOrNull ?: it.doubleOrNull?.toLong() }
val JsonElement?.b: Boolean get() = (this as? JsonPrimitive)?.booleanOrNull == true
val JsonElement?.list: List<JsonElement> get() = (this as? JsonArray) ?: emptyList()

fun now() = System.currentTimeMillis()
private val dice = java.security.SecureRandom()
fun newId(n: Int = 10): String = buildString { repeat(n) { append("abcdefghijkmnpqrstuvwxyz23456789"[dice.nextInt(32)]) } }

/** A model and what goes in and comes out of it. `sure`: who says so - "penyedia", "daftar", "uji", "kamu" */
@Serializable data class Model(val id: String, val name: String = "", val efforts: List<String> = emptyList(), val seesImage: Boolean = false, val seesFile: Boolean = false, val writes: Boolean = true, val makesImage: Boolean = false, val context: Int = 0, val sure: String = "daftar") {
    val title get() = name.ifEmpty { id }
    val into get() = listOfNotNull("teks", "gambar".takeIf { seesImage }, "file".takeIf { seesFile })
    val out get() = listOfNotNull("teks".takeIf { writes }, "gambar".takeIf { makesImage })
}

/** Where models come from. `kind`: chat, responses, messages, chatgpt, claudecode */
@Serializable data class Provider(val id: String, val name: String, val kind: String, val url: String = "", val models: List<Model> = emptyList(), val keyPage: String = "")

/** One of the team. `lead`: there is always one; `looks`: may read but change nothing */
@Serializable data class Member(val id: String, val name: String, val role: String = "", val provider: String = "", val model: String = "", val effort: String = "", val md: String = "", val lead: Boolean = false, val looks: Boolean = false)

@Serializable data class Attach(val id: String, val name: String, val mime: String, val size: Long = 0) {
    val isImage get() = mime.startsWith("image/")
    val isText get() = mime.startsWith("text/") || mime.endsWith("json") || mime.endsWith("xml") || name.substringAfterLast('.').lowercase() in setOf("kt", "kts", "java", "md", "txt", "py", "js", "ts", "tsx", "css", "html", "yml", "yaml", "toml", "gradle", "sh", "sql", "csv", "properties", "c", "cpp", "h", "rs", "go", "log")
}

/** `by`: the model that said it, as it may change later. `from`: "kamu", "sistem" or a member. `kind`: "" talk, "alat" a tool's use ("alat!" failed, "alat~" a command that ended with another code than 0), "rencana", "laporan", "galat" */
@Serializable data class Msg(val id: String, val from: String, val text: String, val at: Long, val to: String = "", val kind: String = "", val detail: String = "", val files: List<Attach> = emptyList(), val live: Boolean = false, val task: Int = 0, val by: String = "")

/** `state`: antre, kerja, gabung, selesai, gagal, batal */
@Serializable data class Task(val no: Int, val title: String, val detail: String, val member: String, val after: List<Int> = emptyList(), val state: String = "antre", val result: String = "", val at: Long = 0, val until: Long = 0)

/** Something only you may decide. `answer`: 0 not yet, 1 yes, 2 no */
@Serializable data class Question(val id: String, val member: String, val title: String, val detail: String, val answer: Int = 0)

/** A moment to go back to: every file and its content's name */
@Serializable data class Point(val id: String, val at: Long, val label: String, val msg: String, val files: Map<String, String> = emptyMap(), val depth: Int = 0)

/** A member whose allowance is used up */
@Serializable data class Dry(val member: String, val until: Long, val why: String)
@Serializable data class Used(val into: Long = 0, val out: Long = 0, val calls: Int = 0, val cost: Double = 0.0) { operator fun plus(o: Used) = Used(into + o.into, out + o.out, calls + o.calls, cost + o.cost) }
@Serializable data class Shipped(val tag: String, val url: String, val at: Long, val trial: Boolean = true, val files: List<String> = emptyList(), val pulled: Boolean = false)

/** `place`: cloud, sini (this device), tanya (a quick question, without a folder).
 *  `state`: siap, jalan, tunggu (for your answer), rencana (waits for a yes), kering (allowance used up), selesai, henti, galat */
@Serializable data class Project(
    val id: String, val title: String, val place: String = "sini", val repo: String = "", val branch: String = "", val folder: String = "", val common: String = "", val team: List<Member> = emptyList(),
    val plan: Boolean = false, val whenDry: String = "tunggu", val state: String = "siap", val msgs: List<Msg> = emptyList(), val tasks: List<Task> = emptyList(), val asks: List<Question> = emptyList(), val points: List<Point> = emptyList(),
    val dry: List<Dry> = emptyList(), val used: Map<String, Used> = emptyMap(), val shipped: List<Shipped> = emptyList(), val shots: List<Attach> = emptyList(), val secrets: List<String> = emptyList(), val plugins: List<String> = emptyList(),
    val base: String = "", val fails: Int = 0, val made: Long = 0, val changed: Long = 0, val seen: Long = 0, val approved: Boolean = false, val note: String = "",
    /** What was said in a chat before it became this project */
    val brought: String = "",
    /** What the machine in the cloud would like to see of your device */
    val wishes: List<Wish> = emptyList(),
) {
    val lead get() = team.first { it.lead }
    fun member(id: String) = team.firstOrNull { it.id == id }
    fun nameOf(id: String) = when (id) { "kamu" -> "Anda"; "sistem" -> "LumiAssistant"; else -> member(id)?.name ?: id }
    val busy get() = state in setOf("jalan", "tunggu", "kering")
}
/** A team to use again */
@Serializable data class Template(val id: String, val name: String, val team: List<Member>, val common: String = "", val plan: Boolean = false, val whenDry: String = "tunggu")

/** `op`: lihat, cari, baca, ambil. Only folders you opened are looked into, and your device decides that */
@Serializable data class Wish(val id: String, val op: String, val path: String = "", val word: String = "", val inside: Boolean = false, val from: Long = 0)

/** What you tell a running project */
@Serializable data class Word(val id: String, val kind: String, val text: String = "", val to: String = "", val ref: String = "", val files: List<Attach> = emptyList(), val at: Long = 0)

/** Another model for one of the team, from the next step on */
@Serializable data class Pick(val provider: String, val model: String, val effort: String = "", val name: String = "")
fun Project.with(w: Word): Project { val k = runCatching { JSON.decodeFromString<Pick>(w.text) }.getOrNull() ?: return this; return copy(team = team.map { if (it.id == w.ref) it.copy(provider = k.provider, model = k.model, effort = k.effort, name = if (place == "tanya") k.name.ifEmpty { k.model } else it.name) else it }) }

/** A piece of what one member remembers of its own work. `role`: user, ai, alat */
@Serializable data class Item(val role: String, val text: String = "", val images: List<Attach> = emptyList(), val calls: List<Call> = emptyList(), val callId: String = "", val raw: JsonElement? = null, val api: String = "")
@Serializable data class Call(val id: String, val name: String, val args: JsonObject = JsonObject(emptyMap()))
