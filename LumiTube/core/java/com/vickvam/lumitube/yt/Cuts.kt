package com.vickvam.lumitube.yt

/** The moments a video can be started at without drawing what comes before: a decoder can only begin with a whole picture.
 *  Each file has a list of them near its start, "sidx" in MP4 and "Cues" in WebM. */
object Cuts {
    /** The last such moment up to `at`, in milliseconds; `at` itself when the file doesn't say. */
    fun before(p: Picture, at: Long): Long {
        val (from, to) = p.index ?: return at
        if (at <= 0 || to - from !in 8..2_000_000) return at
        return runCatching {
            val c = open(p.url, 6_000, YouTube.headersFor(p.url) + ("Range" to "bytes=$from-$to"))
            try { if (c.responseCode != 206) return at; read(c.inputStream.use { it.readBytes() }).lastOrNull { it <= at }?.takeIf { at - it < 15_000 } ?: at } finally { c.disconnect() }
        }.getOrDefault(at)
    }

    fun read(b: ByteArray): List<Long> = if (b.size > 12 && String(b, 4, 4, Charsets.ISO_8859_1) == "sidx") sidx(b) else cues(b)

    private fun ByteArray.num(at: Int, size: Int): Long { var n = 0L; for (i in 0 until size) n = (n shl 8) or (this[at + i].toLong() and 255); return n }

    private fun sidx(b: ByteArray): List<Long> {
        val long = b[8].toInt() == 1
        val scale = b.num(16, 4)
        var time = b.num(20, if (long) 8 else 4)
        var i = 20 + if (long) 16 else 8
        val count = b.num(i + 2, 2).toInt()
        i += 4
        val all = ArrayList<Long>(count)
        repeat(count) { if (i + 12 <= b.size) { all += time * 1000 / scale; time += b.num(i + 4, 4); i += 12 } }
        return all
    }

    /** Matroska: an id and a size of one to eight bytes before each element. YouTube counts in milliseconds. */
    private fun cues(b: ByteArray): List<Long> {
        val all = ArrayList<Long>()
        fun walk(from: Int, to: Int) {
            var i = from
            while (i < to) {
                val idLong = Integer.numberOfLeadingZeros(b[i].toInt() and 255) - 23
                if (idLong > 4 || i + idLong >= to) return
                val id = b.num(i, idLong); i += idLong
                val sizeLong = Integer.numberOfLeadingZeros(b[i].toInt() and 255) - 23
                if (sizeLong > 8 || i + sizeLong > to) return
                val size = (b.num(i, sizeLong) and ((1L shl (7 * sizeLong)) - 1)).toInt(); i += sizeLong
                if (size < 0 || i + size > to) return
                when (id) { 0x1C53BB6BL, 0xBBL -> walk(i, i + size); 0xB3L -> all += b.num(i, size) }
                i += size
            }
        }
        walk(0, b.size)
        return all
    }
}
