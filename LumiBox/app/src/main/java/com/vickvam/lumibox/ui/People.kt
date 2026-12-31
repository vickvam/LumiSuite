package com.vickvam.lumibox.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.vickvam.lumibox.*
import kotlinx.coroutines.launch

/** Who watches: asked at the start when there are several, and when someone is changed. */
object People {
    /** Nobody has said yet who watches */
    var choosing by mutableStateOf(false)
    var asking by mutableStateOf<Profile?>(null)
    private var then: (() -> Unit)? = null
    fun start() { choosing = Store.people.all.size > 1 || Store.me.pin != null }
    fun enter(p: Profile, after: () -> Unit = {}) { if (p.pin != null) { then = after; asking = p } else go(p, after) }
    fun passed() { val p = asking ?: return; asking = null; go(p, then ?: {}) }
    private fun go(p: Profile, after: () -> Unit) { Store.enter(p); choosing = false; homeTop(); mineTop(); after() }
}

@Composable
private fun Head(p: Profile, edit: Boolean, onClick: () -> Unit) = Column(Modifier.width(124.dp).clip(RoundedCornerShape(20.dp)).clickable(onClickLabel = p.name, onClick = onClick).padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
    Box(contentAlignment = Alignment.Center) { Face(p, 92.dp); if (edit) Box(Modifier.size(92.dp).clip(RoundedCornerShape(24.dp)).background(Color(0x80041A45)), Alignment.Center) { Sym(Icons.Rounded.Edit, null, 30.dp, Color.White) } }
    Row(Modifier.padding(top = 9.dp), Arrangement.spacedBy(4.dp), Alignment.CenterVertically) { Text(p.name, color = water.text, style = Type.head, maxLines = 1); if (p.pin != null) Sym(Icons.Rounded.Lock, "Dikunci PIN", 13.dp, water.soft) }
    if (p.kids) Text("Anak", color = water.accent, style = Type.tiny)
}

/** `picking`: over everything, before the app; otherwise the page where they're looked after. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PeoplePage(picking: Boolean, back: () -> Unit) {
    var edit by remember { mutableStateOf(!picking) }
    var one by remember { mutableStateOf<Profile?>(null) }
    if (picking) BackHandler(edit) { edit = false }
    val sun = remember { Animatable(if (Store.fast) 1f else 0f) }
    LaunchedEffect(Unit) { sun.animateTo(1f, tween(320)) }
    Column(Modifier.fillMaxSize().backdrop(true).graphicsLayer { alpha = sun.value }) {
        if (!picking) Header("Profil", back) else Row(Modifier.fillMaxWidth().statusBarsPadding().height(56.dp).padding(horizontal = 8.dp), Arrangement.End, Alignment.CenterVertically) { TextButton({ edit = !edit }) { Text(if (edit) "Selesai" else "Kelola") } }
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = BELOW), if (picking) Arrangement.Center else Arrangement.Top, Alignment.CenterHorizontally) {
            if (picking) { Logo(54.dp); Text("Siapa yang menonton?", Modifier.padding(top = 14.dp, bottom = 26.dp), water.text, style = Type.big) }
            FlowRow(Modifier.widthIn(max = 300.dp), Arrangement.spacedBy(20.dp, Alignment.CenterHorizontally), Arrangement.spacedBy(12.dp)) {
                Store.people.all.forEach { p -> Head(p, edit) { if (edit) one = p else People.enter(p) } }
                if (Store.people.all.size < 6 && edit) Column(Modifier.width(124.dp).clip(RoundedCornerShape(20.dp)).clickable { one = Profile("p" + System.currentTimeMillis(), "", Store.people.all.size) }.padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally) { Box(Modifier.size(92.dp).clip(RoundedCornerShape(24.dp)).background(water.glass).border(1.dp, water.line, RoundedCornerShape(24.dp)), Alignment.Center) { Sym(Icons.Rounded.Add, null, 36.dp, water.accent) }; Text("Tambah", Modifier.padding(top = 9.dp), water.soft, style = Type.head) }
            }
            if (!picking) Text("Setiap profil punya Daftar Saya, riwayat, dan penilaian sendiri. Unduhan dan pengaturan dipakai bersama.", Modifier.padding(30.dp), water.soft, style = Type.small, textAlign = TextAlign.Center)
        }
    }
    one?.let { Editor(it) { one = null } }
}

@Composable
private fun Editor(p: Profile, close: () -> Unit) {
    val new = Store.people.all.none { it.id == p.id }
    var name by remember { mutableStateOf(p.name) }
    var face by remember { mutableIntStateOf(p.face) }
    var kids by remember { mutableStateOf(p.kids) }
    var pin by remember { mutableStateOf(p.pin.orEmpty()) }
    var locked by remember { mutableStateOf(p.pin != null) }
    var sure by remember { mutableStateOf(false) }
    // a locked profile isn't changed by someone else
    var known by remember { mutableStateOf(p.pin == null || p.id == Store.me.id && !People.choosing) }
    if (!known) { PinPad(p, close) { known = true }; return }
    val ok = name.isNotBlank() && (!locked || pin.length == 4)
    AlertDialog(close, title = { Text(if (new) "Profil baru" else "Ubah profil") }, text = {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) { FACES.indices.forEach { i -> Box(Modifier.clip(RoundedCornerShape(16.dp)).then(if (i == face.mod(FACES.size)) Modifier.border(3.dp, water.accent, RoundedCornerShape(16.dp)) else Modifier).clickable { face = i }.padding(5.dp)) { Face(p.copy(face = i), 46.dp) } } }
            OutlinedTextField(name, { name = it.take(16) }, Modifier.padding(top = 12.dp).fillMaxWidth(), singleLine = true, label = { Text("Nama") })
            Row(Modifier.fillMaxWidth().clickable { kids = !kids }.padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f)) { Text("Profil anak", color = water.text, style = Type.body); Text("Hanya film untuk semua umur sampai 7 tahun", color = water.soft, style = Type.small) }; Switch(kids, { kids = it }) }
            Row(Modifier.fillMaxWidth().clickable { locked = !locked }.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f)) { Text("Kunci dengan PIN", color = water.text, style = Type.body); Text("Diminta setiap kali profil ini dibuka", color = water.soft, style = Type.small) }; Switch(locked, { locked = it }) }
            if (locked) OutlinedTextField(pin, { v -> pin = v.filter { it.isDigit() }.take(4) }, Modifier.padding(top = 8.dp).fillMaxWidth(), singleLine = true, label = { Text("PIN 4 angka") }, keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.NumberPassword))
            if (!new && Store.people.all.size > 1) TextButton({ if (sure) { Store.remove(p); close() } else sure = true }, Modifier.padding(top = 6.dp)) { Text(if (sure) "Ketuk lagi: daftar dan riwayatnya ikut terhapus" else "Hapus profil", color = alarm) }
        }
    }, confirmButton = { TextButton({ Store.put(p.copy(name = name.trim(), face = face, kids = kids, pin = if (locked) pin else null)); close() }, enabled = ok) { Text("Simpan") } }, dismissButton = { TextButton(close) { Text("Batal") } }, containerColor = water.panel)
}

/** Four digits. A wrong one shakes its head. */
@Composable
fun PinPad(p: Profile, close: () -> Unit, passed: () -> Unit) {
    var typed by remember { mutableStateOf("") }
    val shake = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    BackHandler(onBack = close)
    fun type(c: Char) { if (typed.length >= 4) return; typed += c; if (typed.length == 4) { if (typed == p.pin) passed() else scope.launch { shake.snapTo(1f); shake.animateTo(0f, tween(420)); typed = "" } } }
    Column(Modifier.fillMaxSize().backdrop().clickable(remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, null) {}.systemBarsPadding(), Arrangement.Center, Alignment.CenterHorizontally) {
        Face(p, 70.dp); Text("PIN untuk ${p.name}", Modifier.padding(top = 14.dp), water.text, style = Type.title)
        Row(Modifier.padding(vertical = 26.dp).graphicsLayer { translationX = kotlin.math.sin(shake.value * 18f) * 14.dp.toPx() * shake.value }, Arrangement.spacedBy(16.dp)) { repeat(4) { i -> Box(Modifier.size(16.dp).clip(CircleShape).then(if (i < typed.length) Modifier.background(water.flow) else Modifier.background(water.glass)).border(1.dp, water.line, CircleShape)) } }
        listOf("123", "456", "789", " 0<").forEach { r -> Row(Modifier.padding(5.dp), Arrangement.spacedBy(18.dp)) { r.forEach { c -> if (c == ' ') Spacer(Modifier.size(68.dp)) else Box(Modifier.size(68.dp).clip(CircleShape).background(water.glass).clickable { if (c == '<') typed = typed.dropLast(1) else type(c) }, Alignment.Center) { if (c == '<') Sym(Icons.AutoMirrored.Rounded.Backspace, "Hapus angka", 24.dp) else Text("$c", color = water.text, style = Type.big) } } } }
        TextButton(close, Modifier.padding(top = 12.dp)) { Text("Batal") }
    }
}
