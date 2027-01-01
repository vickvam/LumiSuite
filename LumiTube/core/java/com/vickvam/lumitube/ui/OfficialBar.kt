package com.vickvam.lumitube.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.vickvam.lumitube.Now

const val OFFICIAL = "YouTube sedang menolak pemutar LumiTube, jadi video ini diputar lewat pemutar resmi YouTube. Iklan bisa muncul, dan video berhenti saat Anda keluar dari halaman ini."

/** Beside YouTube's own player, never over it: what it is, and the ways from there. */
@Composable
fun OfficialBar(small: (() -> Unit)?, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    Column(modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        if (Now.problem == null) Text(OFFICIAL, Modifier.padding(horizontal = 16.dp), water.soft, style = Type.small)
        Row(Modifier.padding(top = 8.dp).horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), Arrangement.spacedBy(8.dp)) {
            if (small != null) Pill("Perkecil", Icons.Rounded.ExpandMore) { small() }
            if (Now.upNext != null) Pill("Berikutnya", Icons.Rounded.SkipNext) { Now.next() }
            if (Now.problem == null) Pill("Coba pemutar LumiTube", Icons.Rounded.Replay) { Now.retry() }
            if (Now.problem == null) Pill("Buka di YouTube", Icons.AutoMirrored.Rounded.OpenInNew) { Now.clip?.let { Now.exo.pause(); openYouTube(ctx, it.id) } }
        }
    }
}

/** When YouTube's player can't either */
@Composable
fun OfficialFailed(id: String, why: String, retry: () -> Unit) {
    val ctx = LocalContext.current
    Column(Modifier.fillMaxSize().padding(16.dp), Arrangement.spacedBy(12.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
        Text(why, color = Color.White, style = Type.head, textAlign = TextAlign.Center)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { LumiTheme(true) { Pill("Coba lagi", Icons.Rounded.Replay) { retry() }; Pill("Buka di YouTube", Icons.AutoMirrored.Rounded.OpenInNew, true) { openYouTube(ctx, id) } } }
    }
}
