package com.vickvam.lumimusic.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.vickvam.lumimusic.Copies
import com.vickvam.lumimusic.Downloads
import com.vickvam.lumimusic.Store
import com.vickvam.lumimusic.yt.Song

/** Which songs of a list are ticked. */
@Stable
class Picking {
    var on by mutableStateOf(false); private set
    var ids by mutableStateOf<Set<String>>(emptySet()); private set
    fun start() { on = true; ids = emptySet() }
    fun stop() { on = false; ids = emptySet() }
    fun turn(id: String) { ids = if (id in ids) ids - id else ids + id }
    fun all(of: List<String>) { ids = if (ids.containsAll(of)) emptySet() else ids + of }
}

@Composable
fun Tick(on: Boolean) = Sym(if (on) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked, if (on) "Dicentang" else "Tidak dicentang", 24.dp, if (on) water.accent else water.soft)

/** Over a list while choosing: how many, all or none, and what to do with them. `out` takes them off the list, where it's one of your own. */
@Composable
fun PickBar(p: Picking, songs: List<Song>, nav: Nav, out: ((Set<String>) -> Unit)? = null) {
    BackHandler { p.stop() }
    var deleting by remember { mutableStateOf(false) }
    val some = songs.filter { it.id in p.ids }
    val there = some.filter { Downloads.find(it.id) != null }
    val new = some.filter { !it.local && Downloads.find(it.id) == null }
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f).clickable { p.all(songs.map { it.id }) }.padding(vertical = 10.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Tick(songs.isNotEmpty() && some.size == songs.size); Text("Pilih semua", color = water.text, style = Type.head); Text("${some.size} dipilih", color = water.soft, style = Type.small) }
            Tap(Icons.Rounded.Close, "Selesai memilih") { p.stop() }
        }
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 4.dp).heightIn(min = 38.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            if (some.isEmpty()) Text("Centang lagu yang ingin diatur", color = water.soft, style = Type.small)
            else {
                if (new.isNotEmpty()) Pill("Unduh ${new.size} lagu", Icons.Rounded.Download, true) { nav.download(new); p.stop() }
                if (there.isNotEmpty()) Pill("Hapus ${there.size} unduhan", Icons.Rounded.Delete, new.isEmpty()) { deleting = true }
                Pill("Simpan ke playlist", Icons.AutoMirrored.Rounded.PlaylistAdd) { nav.save(some); p.stop() }
                if (out != null) Pill("Keluarkan dari daftar", Icons.Rounded.RemoveCircleOutline) { out(p.ids); p.stop() }
            }
        }
    }
    if (deleting) DeleteDownloads(there, { deleting = false }) { p.stop() }
}

/** Asked before downloads go: with them goes the copy in the Music folder. */
@Composable
fun DeleteDownloads(songs: List<Song>, onClose: () -> Unit, after: () -> Unit = {}) {
    val copies = songs.any { s -> Downloads.find(s.id)?.copy.let { it != null && it != Copies.FAILED } }
    Sure(if (songs.size > 1 && songs.size == Downloads.all.size) "Hapus semua unduhan?" else "Hapus ${songs.size} unduhan?", "File lagunya dihapus dari LumiMusic" + (if (copies) " dan dari folder ${Copies.FOLDER}" else "") + ". Lagunya bisa diunduh lagi kapan saja.", "Hapus", onClose) { Downloads.remove(songs.map { it.id }.toSet()); after() }
}

/** Songs taken off one of your own lists by their ticks. */
fun takeOut(list: String, ids: Set<String>) = when (list) {
    "liked" -> Store.update { l -> l.copy(liked = l.liked.filter { it.id !in ids }, dropped = l.dropped + ids.map { "liked:$it" }) }
    "history" -> Store.update { l -> l.copy(history = l.history.filter { it.id !in ids }, counts = l.counts - ids, dropped = l.dropped + ids.map { "history:$it" }) }
    else -> Store.takeOut(list, ids)
}
