package lumi.assistant.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import java.io.File

/** The folders of this device that the AI may look into */
@Composable
fun FoldersPage() {
    val l = App.settings.folders; val here = if (isDesk) "PC" else "HP"; var turn by remember { mutableIntStateOf(0) }; val may = remember(turn, l) { App.k.ground.looks }
    val add = lookFolder { f -> turn++; App.k.set { s -> s.copy(folders = (s.folders.filter { it != f && !it.startsWith(f.trimEnd('/', '\\') + File.separator) } + f)) }; App.say("AI sekarang bisa membaca ${File(f).name.ifEmpty { f }}") }
    Column(Modifier.fillMaxSize()) {
        Header("Folder perangkat", App::back)
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 14.dp).wrapContentWidth(Alignment.CenterHorizontally).widthIn(max = 760.dp).padding(bottom = 30.dp), Arrangement.spacedBy(12.dp)) {
            Panel(Modifier.fillMaxWidth()) { Column(Modifier.padding(16.dp), Arrangement.spacedBy(8.dp)) {
                Text("Pilih folder $here yang boleh dibaca AI.", color = water.text, style = Type.head)
                Text("AI hanya bisa melihat, mencari, dan membaca. Tidak ada perintah untuk mengubah, memindahkan, atau menghapus isinya.", color = water.soft, style = Type.body)
                Text("File yang dibaca AI ikut terkirim ke penyedia model yang Anda pakai. Tempat kunci dan kata sandi dilewati, tetapi sebaiknya pilih folder yang perlu saja.", color = water.soft, style = Type.small)
                if (!isDesk) Text("Android menamai izinnya “akses semua file”. LumiAssistant hanya memakainya untuk membaca folder yang Anda pilih di sini.", color = water.soft, style = Type.small)
            } }
            Group("Yang boleh dibaca") {
                if (l.isEmpty()) Text("Belum ada. AI tidak bisa melihat isi $here Anda.", Modifier.padding(14.dp), water.soft, style = Type.body)
                l.forEach { f -> Row(Modifier.fillMaxWidth().padding(start = 14.dp, end = 4.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) { Sym(Icons.Rounded.Folder, null, 20.dp, water.accent); Column(Modifier.weight(1f).padding(horizontal = 12.dp)) { Text(folderName(f), color = water.text, style = Type.body); Text(if (!File(f).isDirectory) "Tidak ditemukan" else f, color = water.soft, style = Type.small) }; Tap(Icons.Rounded.Close, "Tutup akses ${folderName(f)}", water.soft, 18.dp) { App.k.set { s -> s.copy(folders = s.folders - f) } } } }
                if (l.isNotEmpty() && !may) Text("Izin Android belum diberikan atau sudah dicabut. Ketuk Tambah folder untuk memberikannya lagi.", Modifier.padding(horizontal = 14.dp, vertical = 8.dp), alarm, style = Type.small)
                Line(Icons.Rounded.CreateNewFolder, "Tambah folder") { add() }
            }
            Text("Berlaku di Chat dan di proyek yang dikerjakan di perangkat ini. Proyek Cloud berjalan di mesin GitHub, jadi tidak bisa melihat folder ini.", Modifier.padding(horizontal = 6.dp), water.soft, style = Type.small)
        }
    }
}
fun folderName(f: String) = if (f == "/storage/emulated/0") "Seluruh penyimpanan HP" else File(f).name.ifEmpty { f }
