package com.vickvam.lumimusic.ui

import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.WindowInsets
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Login
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vickvam.lumimusic.Now
import com.vickvam.lumimusic.Party
import com.vickvam.lumimusic.Store

@Composable
private fun Field(value: String, hint: String, modifier: Modifier = Modifier, caps: Boolean = false, action: ImeAction = ImeAction.Done, onDone: () -> Unit = {}, change: (String) -> Unit) = Box(modifier.height(48.dp).clip(RoundedCornerShape(16.dp)).background(water.glass).padding(horizontal = 16.dp), Alignment.CenterStart) {
    if (value.isEmpty()) Text(hint, color = water.soft, style = Type.body)
    BasicTextField(value, change, Modifier.fillMaxWidth(), textStyle = Type.body.copy(color = water.text), cursorBrush = SolidColor(water.accent), singleLine = true, keyboardOptions = KeyboardOptions(if (caps) KeyboardCapitalization.Characters else KeyboardCapitalization.Sentences, imeAction = action), keyboardActions = KeyboardActions { onDone() })
}

@Composable
fun PartyPage(nav: Nav) {
    Column(Modifier.fillMaxSize().imePadding()) { Header("Dengar bersama", nav.back); if (Party.code == null) Door() else Room() }
}

@Composable
private fun Door() {
    var typed by remember { mutableStateOf("") }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 14.dp), Arrangement.spacedBy(14.dp)) {
        Panel(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(18.dp)) {
                Sym(Icons.Rounded.Groups, null, 38.dp, water.accent)
                Text("Satu lagu, didengar bareng", Modifier.padding(top = 10.dp), water.text, style = Type.title)
                Text("Putar, jeda, dan lompat terjadi bersamaan di semua HP. Setiap orang memutar lagunya lewat internet masing-masing.", Modifier.padding(top = 4.dp, bottom = 14.dp), water.soft, style = Type.body)
                Field(Store.settings.partyName, "Nama Anda di ruang (opsional)", Modifier.fillMaxWidth()) { v -> Store.set { it.copy(partyName = v.take(30)) } }
                Pill("Buat ruang baru", Icons.Rounded.Groups, true, Modifier.fillMaxWidth().padding(top = 12.dp)) { Party.create((0..1).random()) }
            }
        }
        Panel(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(18.dp)) {
                Text("Punya kode?", color = water.text, style = Type.title)
                Row(Modifier.padding(top = 12.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                    Field(typed, "Kode 8 karakter", Modifier.weight(1f), true, ImeAction.Go, { Party.join(typed) }) { typed = it.uppercase().take(12) }
                    Pill("Gabung", Icons.AutoMirrored.Rounded.Login, true) { Party.join(typed) }
                }
            }
        }
        Text("Pesan ruang dikirim lewat server pesan publik dan dikunci dengan kode ruang, jadi hanya yang punya kode yang bisa membacanya.", Modifier.padding(horizontal = 6.dp), water.soft, style = Type.small)
    }
}

@Composable
private fun Room() {
    val ctx = LocalContext.current
    Column(Modifier.fillMaxSize().padding(horizontal = 14.dp)) {
        Panel(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Kode ruang", color = water.soft, style = Type.small)
                        Text(Party.code.orEmpty().chunked(4).joinToString(" "), color = water.text, style = Type.big.copy(letterSpacing = 2.sp))
                        Text(if (!Party.connected) "Menyambung…" else if (Party.host) "Anda tuan rumah" else "Mengikuti tuan rumah", color = if (Party.connected) water.accent else water.soft, style = Type.small)
                    }
                    Pill("Undang", Icons.Rounded.Share, true) { runCatching { ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, "Dengar lagu bareng di LumiMusic yuk! Buka LumiMusic, ketuk ikon Dengar bersama, lalu masukkan kode: ${Party.code}"), "Undang teman")) } }
                }
                if (Party.host) Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f)) { Text("Semua boleh mengatur", color = water.text, style = Type.action); Text("Teman bisa memutar, menjeda, dan memilih lagu", color = water.soft, style = Type.small) }; Switch(Party.shared, { Party.share(it) }) }
                Row(Modifier.padding(top = 10.dp), Arrangement.spacedBy(8.dp)) {
                    if (Now.song != null) Pill("Lihat pemutar", strong = true) { Now.expanded = true }
                    Pill("Keluar", Icons.AutoMirrored.Rounded.Logout) { Party.leave() }
                }
            }
        }
        if (Now.song == null) Text(if (Party.host) "Putar lagu apa saja di LumiMusic. Lagu itu langsung terdengar juga di HP teman Anda." else "Menunggu tuan rumah memilih lagu.", Modifier.padding(6.dp, 12.dp), water.soft, style = Type.body)
        LazyRow(Modifier.padding(vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            item { Person(Store.settings.partyName.ifBlank { Store.lib.me?.name?.ifBlank { null } ?: "Pendengar" }, "Anda") }
            items(Party.members, key = { it.id }) { Person(it.name, if (it.host) "Tuan rumah" else "") }
        }
        Chat(Modifier.weight(1f))
        // above the tabs, the small player and the phone's own bar; the keyboard covers them all
        val typing = WindowInsets.ime.asPaddingValues().calculateBottomPadding() > 80.dp
        Box(Modifier.height(if (typing) 8.dp else WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + (if (Now.song != null) 156.dp else 86.dp)))
    }
}

@Composable
private fun Person(name: String, role: String) = Column(horizontalAlignment = Alignment.CenterHorizontally) { Box(Modifier.size(44.dp).clip(androidx.compose.foundation.shape.CircleShape).background(water.flow), Alignment.Center) { Text(name.take(1).uppercase(), color = androidx.compose.ui.graphics.Color.White, style = Type.head) }; Text(name.take(10), Modifier.padding(top = 4.dp), water.text, style = Type.tiny, maxLines = 1, overflow = TextOverflow.Ellipsis); if (role.isNotEmpty()) Text(role, color = water.accent, style = Type.tiny) }

@Composable
fun Chat(modifier: Modifier) {
    var text by remember { mutableStateOf("") }
    val scroll = rememberLazyListState()
    LaunchedEffect(Party.chat.size) { if (Party.chat.isNotEmpty()) scroll.animateScrollToItem(Party.chat.lastIndex) }
    Column(modifier) {
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), scroll, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(Party.chat) { l ->
                if (l.name.isEmpty()) Text(l.text, Modifier.fillMaxWidth().padding(4.dp), water.soft, style = Type.small)
                else Row(Modifier.fillMaxWidth(), if (l.own) Arrangement.End else Arrangement.Start) {
                    Column(Modifier.clip(RoundedCornerShape(16.dp)).then(if (l.own) Modifier.background(water.flow) else Modifier.background(water.glass)).padding(horizontal = 14.dp, vertical = 8.dp)) {
                        if (!l.own) Text(l.name, color = water.accent, style = Type.tiny)
                        Text(l.text, color = if (l.own) androidx.compose.ui.graphics.Color.White else water.text, style = Type.body)
                    }
                }
            }
        }
        Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) { Field(text, "Tulis pesan", Modifier.weight(1f), action = ImeAction.Send, onDone = { Party.write(text); text = "" }) { text = it }; Tap(Icons.AutoMirrored.Rounded.Send, "Kirim", water.accent) { Party.write(text); text = "" } }
    }
}
