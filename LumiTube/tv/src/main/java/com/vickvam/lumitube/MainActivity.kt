package com.vickvam.lumitube

import android.content.Intent
import android.os.Bundle
import android.view.KeyEvent
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Subscriptions
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import com.vickvam.lumitube.tv.ChannelView
import com.vickvam.lumitube.tv.ClipPanel
import com.vickvam.lumitube.tv.FIRST
import com.vickvam.lumitube.tv.Focus
import com.vickvam.lumitube.tv.Go
import com.vickvam.lumitube.tv.HomePage
import com.vickvam.lumitube.tv.ListPage
import com.vickvam.lumitube.tv.LocalPage
import com.vickvam.lumitube.tv.MinePage
import com.vickvam.lumitube.tv.NewsPage
import com.vickvam.lumitube.tv.Overs
import com.vickvam.lumitube.tv.Page
import com.vickvam.lumitube.tv.PartyPage
import com.vickvam.lumitube.tv.Player
import com.vickvam.lumitube.tv.SavePanel
import com.vickvam.lumitube.tv.SearchPage
import com.vickvam.lumitube.tv.SetPage
import com.vickvam.lumitube.tv.SettingsPage
import com.vickvam.lumitube.tv.ShortsView
import com.vickvam.lumitube.tv.SignInPage
import com.vickvam.lumitube.tv.Spot
import com.vickvam.lumitube.tv.UpdateAsk
import com.vickvam.lumitube.tv.isOk
import com.vickvam.lumitube.tv.lit
import com.vickvam.lumitube.tv.onLit
import com.vickvam.lumitube.ui.Intro
import com.vickvam.lumitube.ui.Logo
import com.vickvam.lumitube.ui.LumiTheme
import com.vickvam.lumitube.ui.Sym
import com.vickvam.lumitube.ui.Type
import com.vickvam.lumitube.ui.backdrop
import com.vickvam.lumitube.ui.water
import com.vickvam.lumitube.yt.Clip
import com.vickvam.lumitube.yt.Target
import com.vickvam.lumitube.yt.target
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** LumiTube on a television: everything is reached with the arrows, OK and back. */
class MainActivity : ComponentActivity() {
    private var tab by mutableIntStateOf(HOME)
    private val pages = mutableStateListOf<Page>()
    private var deck by mutableStateOf<Deck?>(null)
    private var intro by mutableStateOf(false)
    private var built by mutableStateOf(false)
    private val stream by lazy { Deck(Store.keptList("shorts")) }
    /** Players that already hold the first Short, from the moment the remote stands on its tab */
    private var warm: Reels? = null
    /** Counts the searches begun from the rail: each starts empty */
    private var asks by mutableIntStateOf(0)

    private fun warmShorts() { if (warm != null || deck != null || stream.clips.isEmpty()) return; warm = Reels(applicationContext).also { it.settle(stream.clips, stream.at.coerceIn(0, stream.clips.lastIndex), false) } }
    private fun coolShorts() { if (deck == null) { warm?.release(); warm = null } }

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        intro = savedInstanceState == null && !handle(intent)
        Downloads.go()
        setContent {
            LumiTheme {
                if (built || !intro) Shell()
                if (intro) Intro({ built = true }) { intro = false }
            }
            LaunchedEffect(Now.playing, deck) { if (Now.playing || deck != null) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
        }
    }

    /** Goes where a YouTube link leads. */
    private fun handle(i: Intent?): Boolean {
        val link = i?.dataString ?: return false
        when (val t = target(link)) {
            is Target.Video -> if ("/shorts/" in link) deck = Deck(listOf(Clip(t.id, short = true))) else Now.play(Clip(t.id), from = t.at.takeIf { it > 0 })
            is Target.Set -> open(Page.Set(t.id, "Playlist"))
            is Target.Page -> open(Page.Of(t.address))
            null -> return false
        }
        return true
    }

    private fun open(p: Page) { deck = null; Now.expanded = false; if (pages.lastOrNull() != p) { Focus.forget(p.toString()); pages += p; Focus.wanted = FIRST } }
    private fun back() { if (pages.removeLastOrNull() == null) tab = HOME; Focus.enter(here()) }
    private fun here() = pages.lastOrNull()?.toString() ?: if (tab == SEARCH) "tab$tab-$asks" else "tab$tab"

    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); handle(intent) }
    /** Compose takes "back" for a step out of what has the focus; here it always means back. */
    override fun dispatchKeyEvent(e: KeyEvent): Boolean {
        if (e.action == KeyEvent.ACTION_DOWN) { Focus.keyAt = android.os.SystemClock.uptimeMillis(); Focus.key = e.keyCode }
        if (e.keyCode == KeyEvent.KEYCODE_BACK || e.keyCode == KeyEvent.KEYCODE_ESCAPE) { if (e.action == KeyEvent.ACTION_UP && !e.isCanceled) onBackPressedDispatcher.onBackPressed(); return true }
        return super.dispatchKeyEvent(e)
    }

    override fun onStart() { super.onStart(); Sync.check(); Updater.opened() }
    override fun onResume() { super.onResume(); Previews.resumed(true) }
    override fun onPause() { super.onPause(); Previews.resumed(false) }
    override fun onStop() { super.onStop(); Now.remember(); Now.exo.pause(); Previews.release(); Store.scope.launch { Store.save() } }

    @Composable
    private fun Shell() {
        var menu by remember { mutableStateOf<Pair<Clip, String?>?>(null) }
        var saving by remember { mutableStateOf<Clip?>(null) }
        var railOn by remember { mutableStateOf(false) }
        val keep = rememberSaveableStateHolder()
        val kept = remember { HashSet<String>() }
        LaunchedEffect(pages.toList()) { val now = pages.map { it.toString() }.toSet(); (kept - now).forEach(keep::removeState); kept.clear(); kept += now }
        val go = remember { Go({ open(it) }, { back() }, { c, l -> menu = c to l }, { l, i -> deck = Deck(l, i) }, { c, then -> Now.play(c, then) }) }
        // the other tabs are there before they are opened
        LaunchedEffect(Unit) {
            News.start(); withContext(Dispatchers.IO) { stream.clips }
            withTimeoutOrNull(8000) { while (!com.vickvam.lumitube.ui.Feeds.ready) delay(200) }
            if (Sync.signedIn) News.load()
            if (stream.clips.size < 5) stream.further()
            withTimeoutOrNull(15_000) { while (stream.clips.isEmpty()) delay(300) }
            if (!Now.playing) withContext(Dispatchers.IO) { stream.clips.drop(stream.at).take(2).forEach { c -> runCatching { com.vickvam.lumitube.yt.YouTube.peek(c.id) } } }
        }
        val over = Now.expanded && Now.open || deck != null
        LaunchedEffect(over, menu) { Previews.covered(over || menu != null) }
        var leaving by remember { mutableStateOf(0L) }
        BackHandler {
            if (pages.isNotEmpty()) back()
            else if (!railOn) Focus.wanted = "rail:$tab"
            else if (tab != HOME) { tab = HOME; Focus.wanted = "rail:$HOME" }
            else if (System.currentTimeMillis() - leaving < 2500) finish()
            else { leaving = System.currentTimeMillis(); Toast.makeText(this@MainActivity, "Tekan sekali lagi untuk keluar", Toast.LENGTH_SHORT).show() }
        }
        val here = here()
        LaunchedEffect(here) {
            if (railOn && pages.isEmpty() && Focus.wanted == null) return@LaunchedEffect
            Focus.enter(here)
            // what had it may be gone by now
            delay(1500); if (Focus.wanted != null && !over) Focus.wanted = FIRST
        }
        Box(Modifier.fillMaxSize().backdrop(tab == HOME && pages.isEmpty())) {
            Box(Modifier.fillMaxSize().then(if (over) Modifier.graphicsLayer { alpha = 0f } else Modifier)) {
                Box(Modifier.padding(start = 66.dp).fillMaxSize().focusGroup()) {
                    CompositionLocalProvider(LocalPage provides here) { keep.SaveableStateProvider(here) {
                        when (val p = pages.lastOrNull()) {
                            null -> when (tab) { SEARCH -> SearchPage("", go, true); NEWS -> NewsPage(go); MINE -> MinePage(go); PARTY -> PartyPage(go); SETUP -> SettingsPage(go); else -> HomePage(go) }
                            is Page.Of -> ChannelView(p.channel, go)
                            is Page.Set -> SetPage(p.id, p.name, go)
                            is Page.Mine -> ListPage(p.kind, go)
                            is Page.Search -> SearchPage(p.words, go)
                            Page.SignIn -> SignInPage(go)
                            Page.Party -> PartyPage(go)
                        }
                    } }
                }
                if (railOn) Box(Modifier.fillMaxHeight().width(500.dp).background(Brush.horizontalGradient(0f to water.deep, 0.62f to water.deep.copy(alpha = 0.985f), 1f to Color.Transparent)))
                CompositionLocalProvider(LocalPage provides "rail") { Rail(railOn, { on ->
                    // what was pressed is gone, and the focus fell to the rail by itself
                    if (on && !railOn && isOk(Focus.key) && Focus.wanted == null) Focus.wanted = FIRST
                    railOn = on
                }) }
            }
            for (o in Overs.all) o.value()
            menu?.let { (c, l) -> ClipPanel(c, l, go, { menu = null; saving = c }) { menu = null } }
            saving?.let { c -> SavePanel(c) { saving = null } }
            deck?.let { d -> ShortsView(d, go, if (d === stream) warm else null, d === stream) { deck = null; warm = null } }
            if (Now.expanded && Now.open) CompositionLocalProvider(LocalPage provides "player") { Player(go) }
            if (!over && !intro) UpdateAsk()
        }
    }

    /** The tabs at the left: only their signs, till the remote comes there. */
    @Composable
    private fun Rail(open: Boolean, onOpen: (Boolean) -> Unit) {
        val w = water
        val wide = if (Store.fast) (if (open) 214.dp else 66.dp) else animateDpAsState(if (open) 214.dp else 66.dp, tween(180), label = "rail").value
        Column(
            Modifier.fillMaxHeight().width(wide).background(if (open) Brush.horizontalGradient(listOf(Color.Transparent, Color.Transparent)) else Brush.horizontalGradient(listOf(w.deep.copy(alpha = 0.55f), Color.Transparent)))
                .onFocusChanged { onOpen(it.hasFocus) }.focusGroup().padding(horizontal = 9.dp, vertical = 22.dp),
            Arrangement.spacedBy(6.dp),
        ) {
            Row(Modifier.height(44.dp).padding(start = 9.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) { Logo(30.dp); if (open) Text("LumiTube", color = w.text, style = Type.title, maxLines = 1) }
            Box(Modifier.height(10.dp))
            listOf(SEARCH to (Icons.Rounded.Search to "Cari"), HOME to (Icons.Rounded.Home to "Beranda"), SHORTS to (Icons.Rounded.WaterDrop to "Shorts"), NEWS to (Icons.Rounded.Subscriptions to "Langganan"), MINE to (Icons.Rounded.VideoLibrary to "Koleksi"), PARTY to (Icons.Rounded.Groups to "Nonton bersama"), SETUP to (Icons.Rounded.Settings to "Pengaturan")).forEach { (n, what) ->
                val on = tab == n && deck == null
                Spot("rail:$n", {
                    if (n == SHORTS) deck = stream else { if (n == HOME && tab == HOME && pages.isEmpty()) com.vickvam.lumitube.ui.Feeds.of(com.vickvam.lumitube.ui.Feeds.shown).refresh(); pages.clear(); if (tab == n) com.vickvam.lumitube.ui.Feeds.top(); tab = n; if (n == SEARCH) asks++; Focus.forget(here()); Focus.wanted = FIRST }
                }, Modifier.fillMaxWidth(), zoom = 1f, rim = 0.dp, shape = RoundedCornerShape(16.dp), say = what.second, onFocus = { if (n == SHORTS) { if (it) warmShorts() else coolShorts() } }) { f ->
                    val ink = if (f) onLit else if (on) Color.White else w.soft
                    Row(Modifier.fillMaxWidth().height(46.dp).then(if (f) Modifier.background(lit) else if (on) Modifier.background(w.flow) else Modifier).padding(horizontal = 12.dp), Arrangement.spacedBy(15.dp), Alignment.CenterVertically) { Sym(what.first, null, 24.dp, ink); if (open) Text(what.second, color = ink, style = Type.head, maxLines = 1, softWrap = false) }
                }
            }
        }
    }

    private companion object { const val SEARCH = 0; const val HOME = 1; const val SHORTS = 2; const val NEWS = 3; const val MINE = 4; const val PARTY = 5; const val SETUP = 6 }
}
