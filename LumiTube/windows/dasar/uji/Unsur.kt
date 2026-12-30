package lumi.uji

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.awt.ComposeWindow
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import java.lang.management.ManagementFactory
import javax.swing.SwingUtilities
import lumi.desk.swell

/** What each part of a page costs to draw, all else being equal: frames a second when everything is drawn again and again. */
fun parts() {
    val os = ManagementFactory.getOperatingSystemMXBean() as com.sun.management.OperatingSystemMXBean
    var what by mutableStateOf(""); var turn by mutableFloatStateOf(0f); var frames = 0
    val grad = Brush.verticalGradient(listOf(Color(0xFF0E3C8C), Color(0xFF061748), Color(0xFF020C24)))
    fun picture(w: Int, h: Int) = ImageBitmap(w, h).also { b -> CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, androidx.compose.ui.graphics.Canvas(b), Size(w.toFloat(), h.toFloat())) { drawRect(Brush.linearGradient(listOf(Color.Red, Color.Yellow, Color.Blue))) }; b.asSkiaBitmap().setImmutable() }
    val big = List(12) { picture(1280, 720) }; val small = List(12) { picture(400, 225) }
    lateinit var win: ComposeWindow
    SwingUtilities.invokeAndWait {
        win = ComposeWindow(); win.setSize(1320, 840); win.setLocation(20, 20)
        win.setContent {
            LaunchedEffect(Unit) { while (true) withFrameNanos { turn = (turn + 0.01f) % 1f; frames++ } }
            Box(Modifier.fillMaxSize().then(when { "gradasi" in what -> Modifier.drawBehind { drawRect(grad) }; else -> Modifier.background(Color(0xFF061748)) }).then(if ("ombak" in what) Modifier.swell(Color(0xFF3FB6FF), 0.1f) else Modifier)) {
                Canvas(Modifier.size(4.dp)) { drawRect(Color.White, alpha = turn) }
                if ("gambar" in what || "tulisan" in what) Column { repeat(3) { r -> Row { repeat(4) { c -> Column(Modifier.weight(1f).padding(8.dp)) {
                    val m = Modifier.fillMaxWidth().aspectRatio(16f / 9); val i = (if ("besar" in what) big else small)[r * 4 + c]
                    if ("gambar" in what) when { "klip" in what -> Image(i, null, m.clip(RoundedCornerShape(18.dp)), contentScale = ContentScale.Crop); "kuas" in what -> Canvas(m) { val s = ShaderBrush(ImageShader(i)); val k = size.width / i.width; drawIntoCanvas { it.save(); it.scale(k, k); it.nativeCanvas.apply { }; }; drawRoundRect(s, size = Size(size.width / k, size.height / k), cornerRadius = CornerRadius(18.dp.toPx() / k)); drawIntoCanvas { it.restore() } }; else -> Image(i, null, m, contentScale = ContentScale.Crop) }
                    if ("tulisan" in what) repeat(4) { Text("Judul video yang cukup panjang untuk satu baris $it", color = Color.White, maxLines = 1) }
                } } } } }
            }
        }
        win.isVisible = true; win.toFront()
    }
    Thread.sleep(2500)
    for (w in listOf("polos", "gradasi", "gradasi ombak", "gradasi gambar kecil", "gradasi gambar besar", "gradasi gambar kecil klip", "gradasi gambar besar klip", "gradasi gambar kecil kuas", "gradasi tulisan", "gradasi ombak gambar besar klip tulisan", "polos")) {
        SwingUtilities.invokeAndWait { what = w }; Thread.sleep(700); val f = frames; val p = os.processCpuTime; val t = System.nanoTime(); Thread.sleep(3000)
        val n = frames - f; val s = (System.nanoTime() - t) / 1e9; println("LAJU   unsur %-42s %5.1f gambar/detik, %6.1f ms prosesor tiap gambar".format(w, n / s, (os.processCpuTime - p) / 1e6 / n.coerceAtLeast(1)))
    }
    SwingUtilities.invokeAndWait { win.dispose() }
}
