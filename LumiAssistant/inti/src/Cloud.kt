package lumi.assistant.inti

import kotlinx.coroutines.*
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.*
import java.io.File

/** What a device gives to a machine of GitHub's, locked: the project and everything said to it. The keys go another way, as the repository's secrets. */
@Serializable data class Parcel(val project: Project, val words: List<Word> = emptyList(), val providers: List<Provider> = emptyList(), val skills: Map<String, String> = emptyMap(), val plugins: List<Plugin> = emptyList(), val chatgpt: String = "", val off: List<String> = emptyList(), val folders: List<String> = emptyList(), val place: String = "")
/** What it gives back. `heard`: the words that arrived */
@Serializable data class Report(val project: Project, val heard: List<String> = emptyList(), val at: Long = 0, val files: Map<String, String> = emptyMap())

object Cloud {
    const val NAME = "LumiAssistant Cloud"; const val FILE = "lumi-cloud.yml"; const val PATH = ".github/workflows/$FILE"
    /** While something runs or waits; the clock below looks after it only then */
    const val WAITS = "LUMI_TUNGGU"
    fun into(id: String) = "lumi/masuk-$id"
    fun out(id: String) = "lumi/keluar-$id"

    /** The workflow that lends the machine. The keys are read in the first step only, by the program itself, and never stand where a command of the AI could look. */
    fun workflow(url: String, sha: String) = """
# Ditulis oleh LumiAssistant. Mengerjakan proyek di mesin GitHub, juga saat HP atau PC mati.
# Percakapannya terkunci di cabang lumi/masuk-… dan lumi/keluar-…, dan tidak ditulis di catatan ini.
name: $NAME
run-name: $NAME
on:
  workflow_dispatch:
    inputs:
      proyek: { description: "Id proyek", required: false }
  schedule:
    - cron: "13,43 * * * *"
permissions: { contents: write, actions: write }
concurrency: { group: lumiassistant, cancel-in-progress: false }
jobs:
  kerja:
    if: github.event_name != 'schedule' || vars.$WAITS != ''
    runs-on: ubuntu-latest
    timeout-minutes: 350
    steps:
      - name: Siapkan mesin
        env:
          KUNCI: ${'$'}{{ secrets.LUMI_KUNCI }}
          AI: ${'$'}{{ secrets.LUMI_AI }}
          GITHUB: ${'$'}{{ secrets.LUMI_GITHUB }}
          CLAUDE: ${'$'}{{ secrets.CLAUDE_CODE_OAUTH_TOKEN }}
        run: |
          set -e
          curl -sfL --retry 4 -o "${'$'}RUNNER_TEMP/mesin.jar" "$url"
          echo "$sha  ${'$'}RUNNER_TEMP/mesin.jar" | sha256sum -c - > /dev/null
          sudo useradd -m -s /bin/bash kerja && sudo useradd -m -s /bin/bash claude
          sudo chmod 755 /home/kerja && chmod 700 "${'$'}HOME"
          command -v setfacl > /dev/null || (sudo apt-get -qq update && sudo apt-get -qq install -y acl) > /dev/null 2>&1
          sudo mkdir -p /home/kerja/kerjaan /home/kerja/plugin && sudo setfacl -R -m u:kerja:rwX,u:"${'$'}USER":rwX -m d:u:kerja:rwX,d:u:"${'$'}USER":rwX /home/kerja/kerjaan /home/kerja/plugin
          for D in "${'$'}ANDROID_HOME" /usr/local/share/gradle; do [ -d "${'$'}D" ] && sudo chmod -R a+rwX "${'$'}D" || true; done
          echo 'KERNEL=="kvm", GROUP="kvm", MODE="0666", OPTIONS+="static_node=kvm"' | sudo tee /etc/udev/rules.d/99-kvm.rules > /dev/null && sudo udevadm control --reload-rules && sudo udevadm trigger --name-match=kvm || true
          umask 077; mkdir -p "${'$'}HOME/lumi"
          python3 -c 'import json,os;json.dump({k:os.environ.get(k,"") for k in ("KUNCI","AI","GITHUB")},open(os.path.expanduser("~/lumi/masuk.json"),"w"))'
          if [ -n "${'$'}CLAUDE" ]; then
            # Claude Code yang resmi, dijalankan dengan token yang Anda pasang sendiri; LumiAssistant tidak membacanya
            sudo sh -c 'umask 022; npm install -g --silent @anthropic-ai/claude-code' > /dev/null 2>&1; command -v claude > /dev/null
            printf 'export CLAUDE_CODE_OAUTH_TOKEN=%q\n' "${'$'}CLAUDE" | sudo tee /home/claude/.masuk > /dev/null && sudo chown claude /home/claude/.masuk && sudo chmod 400 /home/claude/.masuk
          fi
      - name: Kerjakan
        env: { PROYEK: "${'$'}{{ inputs.proyek }}", REPO: "${'$'}{{ github.repository }}" }
        run: |
          J="${'$'}{JAVA_HOME_21_X64:-${'$'}JAVA_HOME}/bin/java"
          "${'$'}J" -Xmx3g -XX:+DisableAttachMechanism -jar "${'$'}RUNNER_TEMP/mesin.jar" "${'$'}REPO" "${'$'}PROYEK"
""".trimStart()
}

/** A project in the cloud as a device sees it: it puts words in one branch and reads the other. */
class Far(private val hub: Hub, private val locker: Locker, val id: String, private val repo: String, private val cache: File) {
    private var mark: String? = null
    private var sent = HashMap<String, String>()
    init { cache.mkdirs() }

    private fun blob(sha: String): ByteArray { val f = File(cache, sha); if (f.isFile) return f.readBytes(); return hub.blob(repo, sha).also { f.writeBytes(it) } }
    /** One piece of a file, whatever its size: GitHub takes no large ones at once */
    fun part(b: ByteArray): String { var n = 0; while (true) try { return hub.putBlob(repo, locker.close(b)) } catch (e: Trouble) { if (e.code !in listOf(0, 403, 429, 500, 502, 503) || n++ > 5) throw e; Thread.sleep(if (e.code in listOf(403, 429)) 60_000 else 4000L * n) } }
    /** Writes the parcel and the files that go with it. `ready`: names of pieces that are there already */
    fun give(p: Parcel, files: Map<String, ByteArray>, ready: Map<String, String> = emptyMap()) {
        val all = LinkedHashMap<String, String>(); val was = hub.head(repo, Cloud.into(id))?.let { hub.tree(repo, it).files }.orEmpty()
        was.forEach { (k, v) -> if (k.startsWith("f-")) all[k] = v }
        files.forEach { (k, b) -> if (k !in all) all[k] = hub.putBlob(repo, locker.close(b)) }
        all += ready
        all["paket.bin"] = hub.putBlob(repo, locker.close(JSON.encodeToString(p).toByteArray()))
        val c = hub.commit(repo, null, all, "LumiAssistant")
        if (!hub.move(repo, Cloud.into(id), c, true)) throw Trouble("Pesan belum terkirim ke cloud. Coba lagi")
    }
    fun parcel(): Parcel? = hub.head(repo, Cloud.into(id))?.let { h -> hub.tree(repo, h).files["paket.bin"]?.let { JSON.decodeFromString(String(locker.open(hub.blob(repo, it)))) } }
    private var names: Map<String, String> = emptyMap()
    /** Null when nothing is new */
    fun look(): Report? {
        val (m, sha) = hub.watch(repo, Cloud.out(id), mark) ?: return null
        mark = m.ifEmpty { null }; if (sha == null) return null
        names = hub.tree(repo, sha).files
        return JSON.decodeFromString(String(locker.open(blob(names["laporan.bin"] ?: return null))))
    }
    fun forget() { mark = null }
    fun file(a: Attach): ByteArray? = names["f-${a.id}"]?.let { locker.open(blob(it)) }
    /** The content of a file as it is over there */
    fun content(sha: String): ByteArray? = (names["i-$sha"] ?: names["i-$sha.0000"])?.let { locker.open(blob(it)) } ?: File(cache, "b-$sha").let { f -> if (f.isFile) f.readBytes() else runCatching { hub.blob(repo, sha) }.getOrNull()?.also { if (it.size < 2_000_000) runCatching { f.writeBytes(it) } } }
    fun rouse() = hub.dispatch(repo, Cloud.FILE, hub.repo(repo).branch, obj("proyek" to id))
    val awake get() = hub.awake(repo)
    fun rest() = hub.rest(repo)

    companion object {
        const val PART = 10_000_000
        /** Makes a repository ready: the workflow on its main branch, and the keys as secrets. True when the workflow is new there, which GitHub needs a moment for */
        fun ready(hub: Hub, repo: String, workflow: String, secrets: Map<String, String>): Boolean {
            val r = hub.repo(repo); val head = hub.head(repo, r.branch) ?: throw Trouble("Repo ini masih kosong. Buat satu file dulu di GitHub")
            val want = Space.gitSha(workflow.toByteArray()); val has = hub.tree(repo, head).files[Cloud.PATH]
            secrets.forEach { (k, v) -> hub.secret(repo, k, v) }
            if (has == want) return false
            val c = hub.commit(repo, head, mapOf(Cloud.PATH to hub.putBlob(repo, workflow.toByteArray())), "LumiAssistant: mesin cloud [skip ci]")
            if (!hub.move(repo, r.branch, c)) throw Trouble("Cabang ${r.branch} dilindungi, jadi workflow LumiAssistant tidak bisa dipasang")
            return true
        }
    }
}
