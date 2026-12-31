package lumi.assistant.inti

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.*
import java.io.File
import java.security.MessageDigest
import java.util.zip.GZIPInputStream
import java.util.zip.ZipInputStream

/** Instructions that are opened when they fit the work */
class Skill(val name: String, val about: String, val dir: File?, val text: String, val from: String)

/** `from`: owner/repo, or npm:package. `at`: exactly which one it is */
@Serializable data class Plugin(val id: String, val name: String, val about: String, val version: String, val from: String, val at: String = "", val by: String = "", val servers: List<Server> = emptyList(), val on: Boolean = true)

class Plugins(private val home: File, private val net: Net, private val github: () -> String? = { null }) {
    private val dir = File(home, "plugin").apply { mkdirs() }
    private val note = File(home, "plugin.json")
    @Volatile var all: List<Plugin> = runCatching { JSON.decodeFromString<List<Plugin>>(note.readText()) }.getOrDefault(emptyList()); private set
    private fun keep(l: List<Plugin>) { all = l; File(note.path + ".new").let { it.writeText(JSON.encodeToString(l)); it.copyTo(note, true); it.delete() } }
    fun folder(p: Plugin) = File(dir, p.id)

    /** What would be installed: it's shown before anything is kept. */
    class Found(val plugin: Plugin, val skills: List<Skill>, val files: File, val note: String)

    fun look(link: String): List<Found> {
        val t = link.trim().removeSuffix("/").removeSuffix(".git")
        if (t.startsWith("npm:") || Regex("https://(?:www\\.)?npmjs\\.com/package/.+").matches(t)) return listOf(npm(t.removePrefix("npm:").substringAfter("/package/"), null))
        val m = Regex("^(?:https?://)?(?:www\\.)?github\\.com/([\\w.-]+/[\\w.-]+)(?:/tree/([^/]+)(?:/(.+))?)?.*$").find(t) ?: Regex("^([\\w.-]+/[\\w.-]+)$").find(t) ?: throw Trouble("Tempel tautan GitHub, misalnya https://github.com/morluto/rea")
        val repo = m.groupValues[1]; val sub = m.groupValues.getOrElse(3) { "" }
        val hub = Hub(net, github()); val sha = hub.ask("GET", "/repos/$repo/commits/${m.groupValues.getOrElse(2) { "" }.ifEmpty { "HEAD" }}")["sha"].s ?: throw Trouble("Repo itu kosong")
        val to = fresh(); hub.zip(repo, sha) { Space(to, File(to, ".x")).unzip(it) }; File(to, ".x").wipe()
        val root = if (sub.isEmpty()) to else File(to, sub)
        val by = repo.substringBefore('/')
        // a list of several plugins
        val market = listOf(".claude-plugin/marketplace.json", ".agents/plugins/marketplace.json").map { File(root, it) }.firstOrNull { it.isFile }?.let { parse(it.readText()) }
        val out = ArrayList<Found>()
        market?.get("plugins").list.take(60).forEach { p ->
            val s = p["source"]
            runCatching { when {
                s["source"].s == "npm" -> out += npm(s["package"].s!!, s["version"].s)
                s["source"].s == "github" || s["source"].s == "url" -> { val r = s["repo"].s ?: s["url"].s.orEmpty().removeSuffix(".git").substringAfter("github.com/"); if (r != repo) out += look("https://github.com/$r") else out += read(root, repo, sha, by) }
                s.s != null -> out += read(File(root, s.s!!).canonicalFile.also { if (!it.path.startsWith(to.canonicalPath)) throw Trouble("?") }, repo, sha, by, p["name"].s, p["description"].s)
            } }
        }
        if (out.isEmpty()) out += read(root, repo, sha, by)
        if (out.all { it.skills.isEmpty() && it.plugin.servers.isEmpty() }) throw Trouble("Tidak ada skill atau server MCP di tautan itu")
        return out.filter { it.skills.isNotEmpty() || it.plugin.servers.isNotEmpty() }.distinctBy { it.plugin.id }
    }
    private fun fresh() = File(home, "cache/plugin-${newId(6)}").apply { mkdirs() }

    private fun npm(name: String, version: String?): Found {
        val p = parse(net.call("GET", "https://registry.npmjs.org/${name.replace("/", "%2F")}/${version ?: "latest"}").also { if (it.first >= 400) throw Trouble("Paket npm $name tidak ditemukan") }.second)
        val b = net.open(Req("GET", p["dist"]["tarball"].s!!)).use { it.stream.readUpTo(120_000_000) }
        val sum = p["dist"]["integrity"].s?.split(' ')?.firstOrNull { it.startsWith("sha512-") }?.removePrefix("sha512-") ?: throw Trouble("Paket npm $name tidak punya sidik jari")
        if (b64(MessageDigest.getInstance("SHA-512").digest(b)) != sum) throw Trouble("Paket npm $name rusak")
        val to = fresh(); untar(b, to)
        return read(to, "npm:$name", p["version"].s.orEmpty(), p["maintainers"][0]["name"].s ?: name)
    }
    private fun untar(b: ByteArray, to: File) {
        val i = GZIPInputStream(b.inputStream()).buffered(); val root = to.canonicalPath + File.separator; var long: String? = null
        fun full(n: Int) = ByteArray(n).also { x -> var at = 0; while (at < n) { val r = i.read(x, at, n - at); if (r < 0) throw Trouble("Paket rusak"); at += r } }
        while (true) {
            val h = try { full(512) } catch (e: Trouble) { return }; if (h.all { it == 0.toByte() }) return
            fun s(a: Int, n: Int) = String(h, a, n).substringBefore('\u0000').trim()
            val size = s(124, 12).toLong(8).toInt(); val kind = h[156].toInt().toChar(); val body = full(size); full((512 - size % 512) % 512)
            if (kind == 'L') { long = String(body).trimEnd('\u0000'); continue }
            if (kind == 'x') { Regex("\\d+ path=(.*)\n").find(String(body))?.let { long = it.groupValues[1] }; continue }
            val name = long ?: (s(345, 155).let { if (it.isEmpty() || !s(257, 5).startsWith("ustar")) "" else "$it/" } + s(0, 100)); long = null
            if (kind != '0' && kind != '\u0000') continue
            val f = File(to, name.substringAfter('/')).canonicalFile; if (!f.path.startsWith(root)) continue
            f.parentFile.mkdirs(); f.writeBytes(body)
        }
    }

    /** Knows the ways Claude Code, Codex and Cursor describe a plugin, and plain folders with skills. */
    private fun read(root: File, from: String, at: String, by: String, name: String? = null, about: String? = null): Found {
        val m = listOf(".claude-plugin/plugin.json", ".codex-plugin/plugin.json", ".cursor-plugin/plugin.json", "plugin.json").map { File(root, it) }.firstOrNull { it.isFile }?.let { parse(it.readText()) }
        val servers = LinkedHashMap<String, Server>()
        fun more(e: JsonElement?) { val o = when { e is JsonPrimitive -> File(root, e.s.orEmpty()).takeIf { it.isFile && inside(root, it) }?.let { parse(it.readText()) }; else -> e }
            ((o["mcpServers"] ?: o["mcp_servers"] ?: o) as? JsonObject)?.forEach { (k, v) -> if (v["command"] != null || v["url"] != null) servers.getOrPut(k) { Server(k, v["command"].s.orEmpty(), v["args"].list.mapNotNull { it.s }, (v["env"] as? JsonObject)?.mapValues { it.value.s.orEmpty() }.orEmpty(), v["url"].s.orEmpty(), ((v["headers"] ?: v["http_headers"]) as? JsonObject)?.mapValues { it.value.s.orEmpty() }.orEmpty()) } } }
        more(m["mcpServers"]); if (servers.isEmpty()) listOf(".mcp.json", "mcp.json").forEach { f -> File(root, f).takeIf { it.isFile }?.let { more(parse(it.readText())) } }
        val id = ((m["name"].s ?: name ?: from.substringAfterLast('/')).lowercase().replace(Regex("[^a-z0-9-]"), "-")).take(48).trim('-').ifEmpty { newId(6) }
        val places = when (val s = m["skills"]) { is JsonArray -> s.mapNotNull { it.s }; null -> listOf("skills", ".claude/skills", ".agents/skills"); else -> listOf(s.s ?: "skills") }
        val skills = (places.map { File(root, it) } + root).filter { inside(root, it) }.flatMap { skillsIn(it, id) }.distinctBy { it.name }
        val p = Plugin(id, m["displayName"].s ?: m["name"].s ?: name ?: from.substringAfterLast('/'), m["description"].s ?: about ?: skills.firstOrNull()?.about.orEmpty(), m["version"].s ?: at.take(7), from, at, m["author"]["name"].s ?: by, servers.values.map { it.copy(plugin = id) })
        return Found(p, skills, root, if (servers.values.any { it.command.isNotEmpty() }) "Menjalankan program: " + servers.values.filter { it.command.isNotEmpty() }.joinToString("; ") { (listOf(it.command) + it.args).joinToString(" ") } else "")
    }
    private fun inside(root: File, f: File) = f.canonicalPath.let { it == root.canonicalPath || it.startsWith(root.canonicalPath + File.separator) }

    fun install(f: Found): Plugin {
        val to = folder(f.plugin); to.wipe(); f.files.copyRecursively(to, true)
        keep(all.filter { it.id != f.plugin.id } + f.plugin); return f.plugin
    }
    /** The same one again, as it was: for the cloud */
    fun again(p: Plugin) { val found = if (p.from.startsWith("npm:")) npm(p.from.removePrefix("npm:"), p.at) else look("https://github.com/${p.from}/tree/${p.at}").firstOrNull { it.plugin.id == p.id } ?: throw Trouble("Plugin ${p.name} tidak ada lagi"); val to = folder(p); to.wipe(); found.files.copyRecursively(to, true); keep(all.filter { it.id != p.id } + p) }
    fun remove(id: String) { File(dir, id).wipe(); keep(all.filter { it.id != id }) }
    fun set(p: Plugin) = keep(all.map { if (it.id == p.id) p else it })
    fun add(p: Plugin) = keep(all.filter { it.id != p.id } + p)

    private val mute = File(home, "skill-mati.json")
    /** Skills that were switched off: "from/name" */
    @Volatile var off: Set<String> = parse(mute.takeIf { it.isFile }?.readText().orEmpty()).list.mapNotNull { it.s }.toSet(); private set
    fun off(l: Collection<String>) { off = l.toSet(); mute.writeText(arr(l).toString()) }
    fun mark(s: Skill) = s.from + "/" + s.name
    fun switch(s: Skill, on: Boolean) = off(if (on) off - mark(s) else off + mark(s))
    fun isOn(s: Skill) = mark(s) !in off
    /** Those in use; the ones that come with the app only where there's a project */
    fun skills(work: Boolean = false): List<Skill> = (every() + if (work) BuiltIn.skills else emptyList()).filter(::isOn)
    fun of(p: Plugin): List<Skill> { val r = folder(p); val m = parse(File(r, ".claude-plugin/plugin.json").takeIf { it.isFile }?.readText().orEmpty())["skills"]
        return (listOfNotNull(m.s) + m.list.mapNotNull { it.s } + listOf("skills", ".claude/skills", ".agents/skills")).map { File(r, it) }.filter { inside(r, it) }.flatMap { skillsIn(it, p.id) }.ifEmpty { skillsIn(r, p.id) }.distinctBy { it.name } }

    /** Something you can call by its name after a slash */
    class Command(val call: String, val about: String, val plugin: Plugin? = null, val skill: Skill? = null)
    fun commands(): List<Command> = (all.filter { it.on }.map { p -> Command(word(p.id), p.about, p, of(p).firstOrNull { word(it.name) == word(p.id) && isOn(it) }) } + skills(true).map { Command(word(it.name), it.about, null, it) }).filter { it.call.isNotEmpty() }.distinctBy { it.call }
    /** The ones a message begins with */
    fun called(t: String): List<Command> { val l = commands(); return t.trimStart().split(Regex("\\s+")).takeWhile { it.startsWith("/") }.mapNotNull { w -> l.firstOrNull { it.call == w.drop(1).lowercase() } }.distinct() }
    private fun word(n: String) = n.lowercase().replace(Regex("[^a-z0-9._-]+"), "-").trim('-')

    private fun every(): List<Skill> = own() + all.filter { it.on }.flatMap(::of)
    /** Yours, written in the app */
    fun own() = skillsIn(File(home, "skill"), "kamu")
    fun write(name: String, text: String) { val n = name.lowercase().replace(Regex("[^a-z0-9-]+"), "-").trim('-').take(60); if (n.isEmpty()) throw Trouble("Beri nama dulu"); File(home, "skill/$n/SKILL.md").apply { parentFile.mkdirs(); writeText(text) } }
    fun erase(name: String) { own().firstOrNull { it.name == name }?.dir?.wipe() }
    fun servers(): List<Server> = all.filter { it.on }.flatMap { p -> val r = folder(p).path; val f = { s: String -> s.replace("\${CLAUDE_PLUGIN_ROOT}", r).replace("\${PLUGIN_ROOT}", r) }; p.servers.filter { it.on }.map { it.copy(command = f(it.command), args = it.args.map(f), env = it.env.mapValues { e -> f(e.value) }, plugin = p.id) } }

    companion object {
        fun skillsIn(d: File, from: String): List<Skill> = (listOf(d) + (d.listFiles()?.filter { it.isDirectory }?.sortedBy { it.name } ?: emptyList())).mapNotNull { f -> File(f, "SKILL.md").takeIf { it.isFile }?.let { skill(it.readText(), f, from) } }
        fun skill(t: String, d: File?, from: String): Skill {
            val head = Regex("(?s)^\\uFEFF?---\\s*\n(.*?)\n---\\s*\n?").find(t.replace("\r\n", "\n")); val h = head?.groupValues?.get(1).orEmpty()
            fun v(k: String): String? { val m = Regex("(?m)^$k:[ \\t]*(.*)$").find(h) ?: return null; val s = m.groupValues[1].trim(); return if (s in listOf(">", "|", ">-", "|-", "")) h.substring(m.range.last + 1).lines().drop(1).takeWhile { it.startsWith(" ") || it.isBlank() }.joinToString(" ") { it.trim() }.trim() else s.trim('"', '\'') }
            return Skill(v("name") ?: d?.name ?: "skill", v("description").orEmpty(), d, if (head == null) t else t.replace("\r\n", "\n").substring(head.range.last + 1), from)
        }
    }
}
