package lumi.assistant.uji

import kotlinx.coroutines.runBlocking
import lumi.assistant.inti.*

/** Searches the real web without a key, from wherever this runs. It only tells; what answers today may refuse tomorrow. */
object Cari { @JvmStatic fun main(a: Array<String>) = runBlocking { for (q in a) println("CARI $q\n" + runCatching { Web(Net(JvmWire)) { null }.search(q) }.getOrElse { "GAGAL " + (it as? Trouble)?.say }.lines().joinToString("\n") { "CARI | ${it.take(220)}" }) } }
