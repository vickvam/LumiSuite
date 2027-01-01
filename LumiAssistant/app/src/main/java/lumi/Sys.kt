package lumi.assistant.ui

import lumi.assistant.inti.Picked
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentValues
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.MediaStore
import android.provider.OpenableColumns
import androidx.activity.compose.BackHandler
import androidx.compose.material.icons.rounded.*
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import com.vickvam.lumiassistant.*
import com.vickvam.lumiassistant.R
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import lumi.assistant.inti.readUpTo
import lumi.assistant.inti.unb64
import java.io.File
import kotlin.math.PI
import kotlin.math.sin

// What the shared pages ask the system for, as Android has it.

val main: CoroutineDispatcher = Dispatchers.Main.immediate
const val isDesk = false
val VERSION: String get() = if (LumiApp.smoke) runCatching { File(LumiApp.it.filesDir, "version.txt").readText().trim() }.getOrDefault(BuildConfig.VERSION_NAME) else BuildConfig.VERSION_NAME
const val TAG = "lumiassistant-v"; const val FILE = "LumiAssistant"; const val END = ".apk"; const val NOTE = "LumiAssistant/version.properties"
private val ctx get() = LumiApp.it

val Jakarta = FontFamily(Font(R.font.jakarta_regular, FontWeight.Normal), Font(R.font.jakarta_medium, FontWeight.Medium), Font(R.font.jakarta_semibold, FontWeight.SemiBold), Font(R.font.jakarta_bold, FontWeight.Bold), Font(R.font.jakarta_extrabold, FontWeight.ExtraBold))
@Composable fun logo(): Painter = painterResource(R.drawable.ic_drop)
suspend fun frames(f: (Long) -> Unit) { while (true) withFrameNanos(f) }

private val Swell = Current(14_000)
/** The gradient behind everything; with slow waves near the top in the balanced mode. */
@Composable
fun Modifier.backdrop(waves: Boolean = false): Modifier {
    val w = water
    if (!waves || App.fast) return drawBehind { drawRect(w.backdrop) }
    Swell.force(true)
    return drawWithCache { val path = Path(); val step = size.width / 24
        onDrawBehind { drawRect(w.backdrop); for (i in 0..2) { val y0 = 120.dp.toPx() + i * 46.dp.toPx(); path.rewind(); path.moveTo(0f, y0)
            for (k in 0..24) path.lineTo(k * step, y0 + sin(k / 24f * 2 * PI.toFloat() * (1f + i * 0.35f) + Swell.turn * (if (i == 1) -1 else 1) + i) * (10 + i * 5).dp.toPx())
            path.lineTo(size.width, y0 + 260.dp.toPx()); path.lineTo(0f, y0 + 260.dp.toPx()); path.close(); drawPath(path, Brush.verticalGradient(listOf((if (w.dark) Color(0xFF3FB6FF) else Color.White).copy(alpha = if (w.dark) 0.10f else 0.34f), Color.Transparent), y0 - 20.dp.toPx(), y0 + 240.dp.toPx())) } } }
}

/** Back closes the keyboard before anything else, whoever the system asks first */
@Composable fun OnBack(on: Boolean, go: () -> Unit) { val v = androidx.compose.ui.platform.LocalView.current; val keys = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    BackHandler(on) { if (androidx.core.view.ViewCompat.getRootWindowInsets(v)?.isVisible(androidx.core.view.WindowInsetsCompat.Type.ime()) == true) keys?.hide() else go() } }
fun Modifier.press(on: Boolean = true, hold: (() -> Unit)? = null, quiet: Boolean = false, onClick: () -> Unit): Modifier = if (hold == null) clickable(on, onClick = onClick) else if (quiet) composed { combinedClickable(remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, null, on, onLongClick = hold, onClick = onClick) } else combinedClickable(on, onLongClick = hold, onClick = onClick)
fun Modifier.quiet(onClick: () -> Unit): Modifier = composed { clickable(remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, null, onClick = onClick) }

@Composable
fun Sheet(close: () -> Unit, title: String? = null, content: @Composable ColumnScope.() -> Unit) = ModalBottomSheet(close, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = water.panel, contentColor = water.text, shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp)) { if (title != null) Text(title, Modifier.padding(start = 20.dp, end = 20.dp, bottom = 10.dp), water.text, style = Type.title, maxLines = 2); content(); Spacer(Modifier.height(14.dp)) }
/** Over everything */
@Composable fun Over(content: @Composable () -> Unit) = Dialog({}, DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false, usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) { content() }

fun openLink(url: String) { runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.onFailure { App.say("Tidak ada aplikasi untuk membuka tautan") } }
fun copyWords(t: String) { ctx.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("LumiAssistant", t)) }
fun pastedImage(): ByteArray? = null
fun showFolder(d: File) {}
fun preview(name: String, html: String) { PreviewActivity.html = html; ctx.startActivity(Intent(ctx, PreviewActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
/** Into the phone's downloads, where every app can find it */
fun saveText(name: String, text: String) = App.act {
    withContext(Dispatchers.IO) {
        if (android.os.Build.VERSION.SDK_INT >= 29) { val u = ctx.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, ContentValues().apply { put(MediaStore.Downloads.DISPLAY_NAME, name); put(MediaStore.Downloads.MIME_TYPE, "text/markdown") }) ?: throw lumi.assistant.inti.Trouble("Belum bisa disimpan"); ctx.contentResolver.openOutputStream(u)!!.use { it.write(text.toByteArray()) } }
        else { val f = File(ctx.cacheDir, "bagikan/$name").apply { parentFile!!.mkdirs(); writeText(text) }; ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/markdown").putExtra(Intent.EXTRA_STREAM, FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", f)).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), "Simpan").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }
    if (android.os.Build.VERSION.SDK_INT >= 29) App.say("Tersimpan di Unduhan: $name")
}

private suspend fun taken(u: Uri): Triple<String, String, ByteArray> = withContext(Dispatchers.IO) {
    val r = ctx.contentResolver; val name = runCatching { r.query(u, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null } }.getOrNull() ?: "lampiran"
    var k = r.getType(u) ?: "application/octet-stream"; var b = r.openInputStream(u)!!.use { it.readUpTo(56_000_000) }; var n = name
    // photos of a phone are larger than any model looks at, and some kinds aren't known to them
    if (k.startsWith("image/") && k != "image/gif" && (b.size > 1_500_000 || k !in listOf("image/png", "image/jpeg", "image/webp"))) small(b)?.let { b = it; k = "image/jpeg"; n = name.substringBeforeLast('.') + ".jpg" }
    Triple(n, k, b)
}
internal fun small(b: ByteArray, most: Int = 2000): ByteArray? { var i = read(b, most) ?: return null; val turn = runCatching { android.media.ExifInterface(b.inputStream()).getAttributeInt(android.media.ExifInterface.TAG_ORIENTATION, 1) }.getOrDefault(1); val deg = when (turn) { 3 -> 180f; 6 -> 90f; 8 -> 270f; else -> 0f }; if (deg != 0f) i = Bitmap.createBitmap(i, 0, 0, i.width, i.height, android.graphics.Matrix().apply { postRotate(deg) }, true); return java.io.ByteArrayOutputStream().also { i.compress(Bitmap.CompressFormat.JPEG, 88, it) }.toByteArray() }
private fun read(b: ByteArray, most: Int): Bitmap? { val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }; BitmapFactory.decodeByteArray(b, 0, b.size, o); if (o.outWidth <= 0) return null; var n = 1; while (maxOf(o.outWidth, o.outHeight) / (n * 2) >= most) n *= 2; return BitmapFactory.decodeByteArray(b, 0, b.size, BitmapFactory.Options().apply { inSampleSize = n }) }
fun bitmap(b: ByteArray): ImageBitmap? = read(b, 1800)?.asImageBitmap()
/** The picture with what was drawn on it */
fun marked(b: ByteArray, all: List<Dab>): ByteArray {
    val i = read(b, 2400)!!.copy(Bitmap.Config.ARGB_8888, true); val c = android.graphics.Canvas(i); val u = maxOf(i.width, i.height) / 60f; val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
    all.forEach { d -> if (d.no > 0) { val x = d.points[0].x * i.width; val y = d.points[0].y * i.height; p.style = android.graphics.Paint.Style.FILL; p.color = -1; c.drawCircle(x, y, u * 1.2f, p); p.color = 0xFFE5384F.toInt(); c.drawCircle(x, y, u, p); p.color = -1; p.textSize = u * 1.2f; p.textAlign = android.graphics.Paint.Align.CENTER; p.isFakeBoldText = true; c.drawText("${d.no}", x, y + u * 0.42f, p) }
        else { p.style = android.graphics.Paint.Style.STROKE; p.color = 0xFFE5384F.toInt(); p.strokeWidth = u * 0.3f; p.strokeCap = android.graphics.Paint.Cap.ROUND; p.strokeJoin = android.graphics.Paint.Join.ROUND; val q = android.graphics.Path(); d.points.forEachIndexed { n, o -> if (n == 0) q.moveTo(o.x * i.width, o.y * i.height) else q.lineTo(o.x * i.width, o.y * i.height) }; c.drawPath(q, p) } }
    return java.io.ByteArrayOutputStream().also { i.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
}

@Composable fun filePicker(kind: String, done: (String, String, ByteArray) -> Unit): () -> Unit { val d by rememberUpdatedState(done); val l = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { u -> if (u != null) App.act { val (n, k, b) = taken(u); d(n, k, b) } }; return { runCatching { l.launch(kind) }.onFailure { App.say("Pemilih file tidak bisa dibuka") } } }
/** Files of any size: they're read when they're taken over. Only photos are made smaller first, as no model looks at them in full */
@Composable fun attachPicker(kind: String, done: (List<Picked>) -> Unit): () -> Unit { val d by rememberUpdatedState(done)
    val l = rememberLauncherForActivityResult(ActivityResultContracts.GetMultipleContents()) { all -> if (all.isNotEmpty()) App.act { d(withContext(Dispatchers.IO) { all.map { u ->
        val r = ctx.contentResolver; var name = "lampiran"; var size = -1L; runCatching { r.query(u, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { if (it.moveToFirst()) { it.getString(0)?.let { n -> name = n }; if (!it.isNull(1)) size = it.getLong(1) } } }
        val k = r.getType(u) ?: "application/octet-stream"
        if (k.startsWith("image/") && size < 50_000_000) taken(u).let { (n, t, b) -> Picked(n, t, b.size.toLong()) { b.inputStream() } } else Picked(name, k, size) { r.openInputStream(u) ?: throw lumi.assistant.inti.Trouble("File itu tidak bisa dibuka") }
    } }) } }
    return { runCatching { l.launch(kind) }.onFailure { App.say("Pemilih file tidak bisa dibuka") } } }
@Composable fun folderPicker(done: (String) -> Unit): () -> Unit = {}
private val mine get() = @Suppress("DEPRECATION") android.os.Environment.getExternalStorageDirectory()
/** Chosen here and not in the system's own list, which hides the downloads and the top of the storage */
@Composable fun lookFolder(done: (String) -> Unit): () -> Unit {
    var at by remember { mutableStateOf<File?>(null) }; val d by rememberUpdatedState(done)
    fun go() { if (App.k.ground.looks) at = mine else App.say("Izin belum diberikan, jadi AI belum bisa membaca folder HP") }
    val all = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { go() }; val old = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { go() }
    at?.let { f -> Sheet({ at = null }, folderName(f.path)) {
        val cards = remember { ctx.getExternalFilesDirs(null).filterNotNull().mapNotNull { x -> File(x.path.substringBefore("/Android/")).takeIf { it != mine && it.isDirectory } } }
        val l = remember(f) { f.listFiles().orEmpty().filter { it.isDirectory && !it.name.startsWith(".") }.sortedBy { it.name.lowercase() } }
        androidx.compose.foundation.lazy.LazyColumn(Modifier.heightIn(max = 420.dp)) {
            if (f != mine && f !in cards) item { Line(androidx.compose.material.icons.Icons.Rounded.ArrowUpward, "Naik satu folder") { at = f.parentFile } } else if (f in cards) item { Line(androidx.compose.material.icons.Icons.Rounded.ArrowUpward, "Penyimpanan HP") { at = mine } }
            if (f == mine) items(cards.size) { i -> Line(androidx.compose.material.icons.Icons.Rounded.SdCard, "Kartu memori ${cards[i].name}") { at = cards[i] } }
            items(l.size) { i -> Line(androidx.compose.material.icons.Icons.Rounded.Folder, l[i].name) { at = l[i] } }
        }
        Pill(if (f == mine) "Izinkan seluruh penyimpanan" else "Izinkan folder ini", strong = true, modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 12.dp).fillMaxWidth()) { at = null; d(f.path) }
    } }
    return { if (App.k.ground.looks) go() else if (android.os.Build.VERSION.SDK_INT >= 30) runCatching { all.launch(Intent(android.provider.Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:${ctx.packageName}"))) }.onFailure { runCatching { all.launch(Intent(android.provider.Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)) }.onFailure { App.say("Buka Setelan HP, lalu beri LumiAssistant akses semua file") } } else old.launch(android.Manifest.permission.READ_EXTERNAL_STORAGE) }
}
@Composable fun cameraPicker(done: (String, String, ByteArray) -> Unit): (() -> Unit)? {
    val has = remember { ctx.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY) }; val d by rememberUpdatedState(done); val f = remember { File(ctx.cacheDir, "kamera/foto.jpg").apply { parentFile!!.mkdirs() } }
    val l = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok -> if (ok && f.length() > 0) App.act { val b = withContext(Dispatchers.IO) { small(f.readBytes()) ?: f.readBytes() }; f.delete(); d("foto.jpg", "image/jpeg", b) } }
    return if (!has) null else { { runCatching { l.launch(FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", f)) }.onFailure { App.say("Kamera tidak bisa dibuka") } } }
}

// ---------- updates ----------

fun updates() = File(ctx.cacheDir, "updates")
@Suppress("DEPRECATION")
private fun keys(f: File?): Set<String> = runCatching { val new = android.os.Build.VERSION.SDK_INT >= 28; val flag = if (new) PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES; val p = if (f == null) ctx.packageManager.getPackageInfo(ctx.packageName, flag) else ctx.packageManager.getPackageArchiveInfo(f.path, flag); (if (new) p?.signingInfo?.apkContentsSigners else p?.signatures)?.map { it.toCharsString() }?.toSet() }.getOrNull().orEmpty()
/** Why this file isn't to be installed, or null */
fun trusted(f: File): String? { val a = keys(null); val b = keys(f); return if (a.isNotEmpty() && b.isNotEmpty() && a != b) "Pembaruan ini ditandatangani kunci lain dan ditolak" else null }
/** Android's own installer takes over; the first time it asks to allow installs from here. */
fun install(f: File) {
    if (!ctx.packageManager.canRequestPackageInstalls()) { ctx.startActivity(Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${ctx.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); return }
    ctx.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", f), "application/vnd.android.package-archive").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK))
}
