package lumi.assistant.uji

import kotlinx.serialization.json.*
import lumi.assistant.inti.*
import java.io.File
import kotlin.system.exitProcess

/** For the try on a real machine of GitHub's: puts a project there, and reads what came of it.
 *  titip <repo> <branch> <id> <key> give|read [claudecode] */
object Titip {
    @JvmStatic fun main(a: Array<String>) {
        val hub = Hub(Net(JvmWire), System.getenv("TOKEN")); val far = Far(hub, Locker(unb64(a[3])), a[2], a[0], File("/tmp/titip")); val m = listOf(Model("lumi-besar", efforts = listOf("low", "high"), seesImage = true)); val u = "http://127.0.0.1:8077/ai/v1"
        if (a[4] == "give") {
            val claude = a.getOrNull(5) == "claudecode"; val p = Project(a[2], "Uji mesin", "cloud", a[0], a[1], team = listOf(Member("k", "Ketua", "", if (claude) "claudecode" else "c", if (claude) "sonnet" else "lumi-besar", "low", "", true)))
            far.give(Parcel(p, listOf(Word("w1", "pesan", "MESIN")), listOf(Provider("c", "C", "chat", u, m), Provider("claudecode", "CC", "claudecode", "", listOf(Model("sonnet", efforts = listOf("low")))))), emptyMap()); println("dititipkan"); return
        }
        val r = far.look() ?: run { println("GAGAL  belum ada laporan"); exitProcess(1) }; val all = r.project.msgs.joinToString("\n") { it.text + "\n" + it.detail }; println(all.take(5000)); var bad = 0
        fun check(n: String, ok: Boolean) { println((if (ok) "LOLOS  " else "GAGAL  ") + n); if (!ok) bad++ }
        check("selesai", r.project.state == "selesai"); check("perintah berjalan sebagai kerja", "SIAPA kerja" in all); check("tanpa sudo", all.lines().none { it.trim() == "BISA-SUDO" }); check("tidak ada rahasia terlihat", listOf("KUNCI=", "LUMI_", "OAUTH", "GITHUB_TOKEN=", "ACTIONS_RUNTIME", "\"GITHUB\"", "masuk.json").none { it in all.replace("LUMI_|", "").replace("KUNCI|", "") }); check("SDK bisa dipakai", "SDK-OK" in all); check("KVM bisa dipakai", "KVM-OK" in all)
        val t = hub.tree(a[0], hub.head(a[0], a[1])!!); check("terkirim ke cabang", t.files["uji-mesin/b/c.txt"]?.let { String(hub.blob(a[0], it)).trim() } == "diubah" && "uji-mesin/a.sh" in t.runs); exitProcess(if (bad == 0) 0 else 1)
    }
}

/** Writes out the shell steps of the workflow as the app makes it: cetak <url> <sha> <folder> */
object Cetak {
    @JvmStatic fun main(a: Array<String>) {
        val l = Cloud.workflow(a[0], a[1]).lines(); val out = File(a[2]).apply { mkdirs() }; var n = 0; var i = 0
        while (i < l.size) { if (l[i].trim() == "run: |") { val b = StringBuilder(); i++; while (i < l.size && (l[i].isBlank() || l[i].startsWith("          "))) { b.append(l[i].drop(10)).append('\n'); i++ }; File(out, "${++n}.sh").writeText(b.toString()) } else i++ }
        println("$n langkah")
    }
}
