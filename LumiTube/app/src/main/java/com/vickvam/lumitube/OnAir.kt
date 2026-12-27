package com.vickvam.lumitube

import androidx.compose.runtime.mutableStateMapOf
import com.vickvam.lumitube.yt.Clip
import com.vickvam.lumitube.yt.Videos
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Which channels are on the air. Lists rarely say so, so it's asked for the few channels on screen, and kept for some minutes. */
object OnAir {
    /** Channel to its broadcast */
    private val now = mutableStateMapOf<String, String>()
    private val asked = java.util.concurrent.ConcurrentHashMap<String, Long>()
    private var job: Job? = null

    fun of(channel: String): String? = if (channel.isEmpty()) null else now[channel]
    fun say(channel: String, video: String?) { if (channel.isEmpty()) return; asked[channel] = System.currentTimeMillis(); if (video == null) now.remove(channel) else now[channel] = video }

    fun look(clips: List<Clip>) {
        clips.filter { it.live && it.channelId.isNotEmpty() }.forEach { say(it.channelId, it.id) }
        val open = clips.map { it.channelId }.distinct().filter { it.isNotEmpty() && System.currentTimeMillis() - (asked[it] ?: 0) > 8 * 60_000 }.take(if (Store.fast) 2 else 4)
        job?.cancel()
        if (open.isEmpty() || !Store.online) return
        job = Store.scope.launch { for (c in open) { val r = withContext(Dispatchers.IO) { runCatching { Videos.onAir(c) } }; if (r.isFailure) return@launch; say(c, r.getOrNull()); delay(150) } }
    }
}
