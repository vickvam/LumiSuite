package com.vickvam.lumitube.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vickvam.lumitube.PairPhone

/** Hands your sign-in to LumiTube on a television in the same network, after you compared the digits. */
@Composable
fun TvSheet(close: () -> Unit) {
    val ctx = LocalContext.current
    DisposableEffect(Unit) { PairPhone.look(ctx); onDispose { PairPhone.stop() } }
    Sheet(close, "Masuk di TV") {
        val digits = PairPhone.digits
        when {
            PairPhone.done -> { Empty("TV sudah masuk", "Langganan, riwayat, dan playlist Anda sedang disinkronkan di TV.", "Selesai", close) }
            digits != null -> Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp), Arrangement.spacedBy(12.dp), Alignment.CenterHorizontally) {
                Text("Apakah angka ini sama dengan yang tampil di TV?", color = water.text, style = Type.head)
                Text("${digits.take(3)} ${digits.drop(3)}", color = water.accent, style = Type.big.copy(fontSize = 46.sp, lineHeight = 56.sp, letterSpacing = 3.sp))
                Text("Kirim hanya kalau sama persis. TV itu lalu bisa membuka akun YouTube Anda, jadi jangan kirim ke TV orang lain.", color = water.soft, style = Type.body)
                Row(Modifier.padding(top = 4.dp), Arrangement.spacedBy(10.dp)) { Pill("Batal") { PairPhone.answer(false) }; Pill("Sama, kirim", strong = true) { PairPhone.answer(true) } }
            }
            else -> {
                Text("Buka LumiTube di TV, pilih Koleksi, lalu Masuk ke YouTube. HP dan TV harus memakai Wi-Fi yang sama.", Modifier.padding(horizontal = 20.dp), water.soft, style = Type.body)
                PairPhone.problem?.let { Text(it, Modifier.padding(horizontal = 20.dp, vertical = 10.dp), water.text, style = Type.action) }
                PairPhone.found.forEach { tv -> Line(Icons.Rounded.Tv, tv.serviceName, if (PairPhone.busy) "Menyambung…" else "Ketuk untuk menyambung") { PairPhone.call(ctx, tv) } }
                if (PairPhone.found.isEmpty()) { Wait(); Text("Mencari TV…", Modifier.fillMaxWidth(), water.soft, style = Type.small, textAlign = androidx.compose.ui.text.style.TextAlign.Center) }
            }
        }
    }
}
