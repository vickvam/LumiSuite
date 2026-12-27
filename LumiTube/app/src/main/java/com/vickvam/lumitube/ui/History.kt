package com.vickvam.lumitube.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.unit.dp
import com.vickvam.lumitube.Now
import com.vickvam.lumitube.Store
import com.vickvam.lumitube.yt.Clip
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** The day of a watching as a heading: "Hari ini", "Kemarin", "Senin", "20 Des". */
fun dayWords(seen: Long, today: LocalDate = LocalDate.now(), zone: ZoneId = ZoneId.systemDefault()): String {
    if (seen == 0L) return "Sebelumnya"
    val d = Instant.ofEpochSecond(seen).atZone(zone).toLocalDate()
    val id = Locale.forLanguageTag("id")
    return when {
        d >= today -> "Hari ini"
        d == today.minusDays(1) -> "Kemarin"
        d > today.minusDays(7) -> d.format(DateTimeFormatter.ofPattern("EEEE", id))
        d.year == today.year -> d.format(DateTimeFormatter.ofPattern("d MMMM", id))
        else -> d.format(DateTimeFormatter.ofPattern("d MMMM yyyy", id))
    }
}

/** What you watched, day by day: the Shorts of a day in one row, a search and what to look at. */
@Composable
fun HistoryList(nav: Nav) {
    var words by rememberSaveable { mutableStateOf("") }
    var kind by rememberSaveable { mutableStateOf("Semua") }
    val all = Store.lib.history
    val days = remember(all, words, kind) {
        all.filter { c ->
            (words.isBlank() || c.title.contains(words.trim(), true) || c.channel.contains(words.trim(), true)) && when (kind) {
                "Video" -> !c.isShort; "Shorts" -> c.isShort; "Belum selesai" -> !c.isShort && c.length > 0 && c.stopped in 10.0..(c.length * 0.95); else -> true
            }
        }.take(800).groupBy { dayWords(it.seen) }.toList()
    }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = BOTTOM) {
        item {
            Row(Modifier.padding(horizontal = 14.dp, vertical = 6.dp).fillMaxWidth().height(46.dp).clip(RoundedCornerShape(23.dp)).background(water.glass).padding(start = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Sym(Icons.Rounded.Search, null, 20.dp, water.soft)
                Box(Modifier.weight(1f).padding(start = 12.dp)) {
                    if (words.isEmpty()) Text("Telusuri histori tontonan", color = water.soft, style = Type.body)
                    BasicTextField(words, { words = it }, Modifier.fillMaxWidth(), textStyle = Type.body.copy(color = water.text), cursorBrush = SolidColor(water.accent), singleLine = true)
                }
                if (words.isNotEmpty()) Tap(Icons.Rounded.Close, "Hapus", water.soft, 20.dp) { words = "" }
            }
            LazyRow(contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) { items(listOf("Semua", "Video", "Shorts", "Belum selesai")) { k -> Choice(k, k == kind) { kind = k } } }
        }
        if (days.isEmpty()) item { Empty(if (all.isEmpty()) "Histori masih kosong" else "Tidak ditemukan", if (all.isEmpty()) "Video yang Anda tonton muncul di sini." else "Coba kata lain atau pilih Semua.") }
        for ((day, clips) in days) {
            item("d$day") { Text(day, Modifier.padding(start = 16.dp, top = 18.dp, bottom = 8.dp), water.text, style = Type.big) }
            val (shorts, videos) = clips.partition { it.isShort }
            items(videos, key = { it.id }, contentType = { "clip" }) { c -> SmallCard(c, nav.menu, listOf(c.channel, if (c.views.isEmpty()) "" else com.vickvam.lumitube.countWords(c.views) + " ditonton").filter { it.isNotEmpty() }.joinToString("\n")) { Now.play(c) } }
            if (shorts.isNotEmpty()) item("s$day") { ShortsRow(shorts, nav.reels, head = videos.isNotEmpty()) }
        }
    }
}
