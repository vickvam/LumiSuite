package com.vickvam.lumimusic.ui

import androidx.compose.foundation.background
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.vickvam.lumimusic.Official
import com.vickvam.lumimusic.OfficialPlayer
import lumi.desk.Pane
import lumi.desk.PaneView
import lumi.desk.media.Loud

fun openYouTube(ctx: lumi.desk.Context, id: String) { runCatching { java.awt.Desktop.getDesktop().browse(java.net.URI("https://music.youtube.com/watch?v=$id")) } }

/** YouTube's own player, with its own buttons and nothing over it. */
@Composable
fun OfficialView(o: OfficialPlayer, modifier: Modifier, focus: Boolean = true, full: Boolean = false, onFull: ((Boolean) -> Unit)? = null) = key(o) {
    val wide by rememberUpdatedState(onFull)
    DisposableEffect(Unit) {
        o.volume(Loud.outside)
        o.send = o.send ?: { s -> Pane.js(s) }
        o.wake()
        Pane.show(o, Official.HOST, { Official.page(o) }, { o.halt(); o.send = null }) { s -> if ("\"penuh\"" in s) wide?.invoke("true" in s) else o.hear(s) }
        onDispose { Pane.leave(o) }
    }
    LaunchedEffect(full) { if (!full) Pane.js("if(document.fullscreenElement)document.exitFullscreen()") }
    LaunchedEffect(Loud.level, Loud.off, o.ready) { if (o.ready) o.volume(Loud.outside) }
    PaneView(modifier.background(Color.Black))
}
