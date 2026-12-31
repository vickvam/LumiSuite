package lumi.desk.media

/** Android's equalizer, as the shared sources speak with it: ten bands, made of mpv's filters. */
class Equalizer(priority: Int, session: Int) {
    private val hz = intArrayOf(31, 62, 125, 250, 500, 1000, 2000, 4000, 8000, 16000)
    private val gain = IntArray(hz.size)
    val numberOfBands: Short get() = hz.size.toShort()
    val bandLevelRange = shortArrayOf(-1200, 1200)
    fun getCenterFreq(i: Short) = hz[i.toInt()] * 1000
    var enabled = false; set(v) { field = v; Tone.change() }
    fun setBandLevel(i: Short, v: Short) { gain[i.toInt()] = v.toInt(); Tone.change() }
    fun parts() = if (!enabled) emptyList() else hz.indices.filter { gain[it] != 0 }.map { "equalizer=f=${hz[it]}:t=o:w=1:g=${gain[it] / 100f}" }
    init { Tone.eq = this }
}
class BassBoost(priority: Int, session: Int) {
    var enabled = false; set(v) { field = v; Tone.change() }
    private var strong = 0
    fun setStrength(s: Short) { strong = s.toInt(); Tone.change() }
    fun parts() = if (!enabled || strong == 0) emptyList() else listOf("bass=g=${strong / 100f}:f=90:w=0.7")
    init { Tone.bass = this }
}
object Tone {
    internal var eq: Equalizer? = null; internal var bass: BassBoost? = null
    lateinit var player: ExoPlayer
    private var waits = false; private var last = ""
    /** All bands are set one after another: the filter is made once they are */
    internal fun change() {
        if (waits) return
        waits = true
        javax.swing.SwingUtilities.invokeLater {
            waits = false
            val all = eq?.parts().orEmpty() + bass?.parts().orEmpty()
            // never turned down first: then a little more of something made the whole song softer. What doesn't fit is held back, and the last bit of it rounded off
            val f = if (all.isEmpty()) "" else "lavfi=[${all.joinToString(",")},volume=0.77,alimiter=limit=1:level=0:release=60,volume=1.3,asoftclip=type=cubic:threshold=0.97]"
            if (f != last) { last = f; player.tone(f) }
        }
    }
}
