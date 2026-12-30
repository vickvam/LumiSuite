import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.provider.ListProperty
import org.gradle.api.provider.MapProperty
import org.gradle.api.tasks.*
import java.io.File

/** Takes the Kotlin sources of the Android app and makes them fit for Windows, so both run the same logic.
 *  A rule that finds nothing stops the build: then the Android source has changed and the rule has to be looked at. */
@CacheableTask
abstract class Adapt : DefaultTask() {
    @get:Internal val roots = mutableListOf<File>()
    @get:InputFiles @get:PathSensitive(PathSensitivity.RELATIVE) val sources get() = project.files(roots.map { r -> project.fileTree(r) { include("**/*.kt") } })
    /** Path endings of the files that are taken */
    @get:Input abstract val take: ListProperty<String>
    /** By file: "cut|from|to" leaves out from one text up to another, "sub|regex|new", "put|text|new" */
    @get:Input abstract val rules: MapProperty<String, List<String>>
    /** For all of them; these may find nothing */
    @get:Input abstract val common: ListProperty<String>
    @get:OutputDirectory abstract val out: DirectoryProperty

    @TaskAction fun run() {
        val dir = out.get().asFile
        dir.deleteRecursively()
        val wanted = take.get().toMutableSet()
        val wrong = mutableListOf<String>()
        for (r in roots) r.walkTopDown().filter { it.extension == "kt" }.forEach { f ->
            val path = f.relativeTo(r).invariantSeparatorsPath
            val end = take.get().firstOrNull { path.endsWith("/$it") } ?: return@forEach
            wanted -= end
            var t = f.readText().replace("\r\n", "\n")
            for (rule in rules.get()[end].orEmpty()) t = apply(t, rule) ?: run { wrong += "$end: ${rule.take(90)}"; t }
            for (rule in common.get()) t = apply(t, rule) ?: t
            File(dir, path).apply { parentFile.mkdirs() }.writeText(t)
        }
        if (wanted.isNotEmpty()) throw GradleException("Tidak ditemukan: $wanted")
        if (wrong.isNotEmpty()) throw GradleException("Aturan ini tidak cocok lagi:\n" + wrong.joinToString("\n"))
    }

    private fun apply(t: String, rule: String): String? {
        val (kind, a, b) = rule.split("¦", limit = 3)
        return when (kind) {
            "cut" -> { val i = t.indexOf(a); if (i < 0) return null; val j = if (b.isEmpty()) t.length else t.indexOf(b, i + a.length); if (j < 0) return null; t.removeRange(i, j) }
            "sub" -> Regex(a).let { r -> if (!r.containsMatchIn(t)) null else r.replace(t, b) }
            "put" -> if (a !in t) null else t.replace(a, b)
            else -> error(kind)
        }
    }
}

fun cut(from: String, to: String = "") = "cut¦$from¦$to"
fun sub(regex: String, new: String) = "sub¦$regex¦$new"
/** What moves costs more on a computer, where the whole window is drawn for it: see Calm.kt */
val WATER = listOf(
    put("while (true) withFrameNanos { flow(it, force.value) }", "lumi.desk.Calm.each { flow(it, force.value) }"),
    cut("private val Swell = ", "/** The gradient behind everything"),
    sub("""(?s)(fun Modifier\.backdrop\(waves: Boolean = false\): Modifier \{\n    val w = water\n).*?\n\}\n""", "$1    return if (!waves || Store.fast) depth(w.backdrop) else swell(w.backdrop, if (w.dark) Color(0xFF3FB6FF) else Color.White, if (w.dark) 0.10f else 0.34f)\n}\n"),
    put(".drawBehind { drawRect(Brush.verticalGradient(listOf(w.top, w.mid, w.deep), -y, tall - y)) }", ".depth(w.backdrop, { y }, { tall })"),
)
fun put(old: String, new: String) = "put¦$old¦$new"

/** What is called otherwise on Windows, in every file. */
val COMMON = listOf(
    // of Android's and Media3's classes only these have a twin in lumi.desk
    sub("""(?m)^import android\.(?!(?:content\.(?:Context|Intent)|net\.(?:Uri|ConnectivityManager|NetworkCapabilities)|util\.Log|app\.ActivityManager|webkit\.CookieManager|graphics\.Bitmap|view\.HapticFeedbackConstants|media\.audiofx\.\w+)$).*\n""", ""),
    sub("""(?m)^import androidx\.media3\.(?!(?:[a-z0-9]+\.)+(?:MediaItem|MediaMetadata|PlaybackException|Player|VideoSize|C|PlaybackParameters|ExoPlayer|MediaSource|AnalyticsListener)$).*\n""", ""),
    sub("""(?m)^import (?:androidx\.(?:core|lifecycle|activity\.result|compose\.ui\.viewinterop)\.|com\.google\.).*\n""", ""),
    sub("""android\.media\.audiofx\.""", "lumi.desk.media."),
    sub("""androidx\.media3\.(?:[a-z0-9]+\.)+([A-Z]\w*)""", "lumi.desk.media.$1"),
    sub("""android\.(?:content|net|util|app|webkit|graphics|view)\.([A-Z]\w*)""", "lumi.desk.$1"),
    sub("""androidx\.activity\.compose\.""", "lumi.desk."),
    sub("""androidx\.compose\.ui\.platform\.(LocalContext|LocalView|LocalConfiguration)\b""", "lumi.desk.$1"),
    sub("""androidx\.compose\.ui\.res\.painterResource""", "lumi.desk.painterResource"),
    sub("""androidx\.compose\.ui\.text\.font\.Font\b""", "lumi.desk.Font"),
    sub("""androidx\.compose\.material3\.(ModalBottomSheet|rememberModalBottomSheetState|AlertDialog|TextButton|IconButton|Switch)\b""", "lumi.desk.$1"),
    sub("""androidx\.compose\.foundation\.(combinedClickable|clickable)\b""", "lumi.desk.$1"),
    sub("""androidx\.compose\.foundation\.lazy\.LazyRow""", "lumi.desk.LazyRow"),
    // a twin has to be named where everything of a package is imported
    sub("""(?m)^import androidx\.compose\.foundation\.\*$""", "import androidx.compose.foundation.*\nimport lumi.desk.clickable\nimport lumi.desk.combinedClickable"),
    sub("""(?m)^import androidx\.compose\.foundation\.lazy\.\*$""", "import androidx.compose.foundation.lazy.*\nimport lumi.desk.LazyRow"),
    sub("""(?m)^import androidx\.compose\.material3\.\*$""", "import androidx.compose.material3.*\nimport lumi.desk.AlertDialog\nimport lumi.desk.ModalBottomSheet\nimport lumi.desk.rememberModalBottomSheetState\nimport lumi.desk.TextButton\nimport lumi.desk.IconButton\nimport lumi.desk.Switch\nimport lumi.desk.Slider"),
    sub("""import androidx\.annotation\.OptIn\n""", ""),
    sub("""@OptIn\(UnstableApi::class\)\s*\n""", ""),
    // on Windows a file isn't renamed over another one
    sub("""\.renameTo\(""", ".moveOver("),
    sub("""(?m)^(package .*)$""", "$1\n\nimport lumi.desk.moveOver\nimport lumi.desk.hand\nimport lumi.desk.depth\nimport lumi.desk.swell"),
    // a menu beside the mouse needs less height than one for fingers
    put("heightIn(min = 50.dp).padding(horizontal = 20.dp, vertical = 8.dp)", "heightIn(min = 42.dp).padding(horizontal = 18.dp, vertical = 6.dp)"),
    // the time lines, and the "=" that is dragged, can be taken hold of too
    put("contentDescription = \"Garis waktu\" }.pointerInput(", "contentDescription = \"Garis waktu\" }.hand().pointerInput("),
    sub("""(?<![\w.])LazyListState\(\)""", "lumi.desk.listState()"),
    put("Sym(Icons.Rounded.DragHandle, null, 24.dp, if (held) water.accent else water.soft)", "Sym(Icons.Rounded.DragHandle, null, 24.dp, if (held) water.accent else water.soft, Modifier.hand())"),
    put("Sym(Icons.Rounded.DragHandle, \"Geser untuk mengubah urutan\", 22.dp, water.soft)", "Sym(Icons.Rounded.DragHandle, \"Geser untuk mengubah urutan\", 22.dp, water.soft, Modifier.hand())"),
    // as large as a card on a computer needs: the large one takes three times as long to unpack
    put("else listOf(\"hq720\", \"hqdefault\")", "else listOf(\"sddefault\", \"hq720\", \"hqdefault\")"),
    sub("""androidx\.compose\.material3\.pulltorefresh\.PullToRefreshBox""", "lumi.desk.PullToRefreshBox"),
    // words
    sub("""\bHP-nya\b""", "komputernya"), sub("""\bHP\b""", "komputer"), sub("""\bKetuk\b""", "Klik"), sub("""\bketuk\b""", "klik"),
    sub("""Tarik ke bawah untuk memuat ulang""", "Tekan F5 untuk memuat ulang"),
)
