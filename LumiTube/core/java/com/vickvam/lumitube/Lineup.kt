package com.vickvam.lumitube

import com.vickvam.lumitube.yt.Clip

enum class Again { Off, All, One }

/** A playlist being watched: nothing but its videos comes up while it plays. `own` is the order it came in, `clips` the one it plays in. */
data class Lineup(val name: String, val clips: List<Clip>, val own: List<Clip> = clips, val shuffled: Boolean = false) {
    fun has(id: String?) = clips.any { it.id == id }
    fun place(id: String?) = clips.indexOfFirst { it.id == id }
    fun rest(id: String?) = clips.drop(place(id) + 1)
    /** After the last one comes the first again, or nothing. */
    fun after(id: String?, around: Boolean): Clip? = clips.getOrNull(place(id) + 1) ?: if (around) clips.firstOrNull() else null
    fun before(id: String?, around: Boolean): Clip? = clips.getOrNull(place(id) - 1) ?: if (around && has(id)) clips.lastOrNull() else null
    /** The one that plays stays, the others are mixed after it. Turned off, they stand as they did. */
    fun turn(id: String?): Lineup = if (shuffled) copy(clips = own, shuffled = false) else copy(clips = clips.filter { it.id == id } + clips.filter { it.id != id }.shuffled(), shuffled = true)
    fun arranged(l: List<Clip>) = if (l.size != clips.size) this else copy(clips = l, own = if (shuffled) own else l)
    /** Put in by hand: right after the one that plays, or at the end. */
    fun with(c: Clip, id: String?, next: Boolean): Lineup {
        if (c.id == id) return this
        fun put(l: List<Clip>): List<Clip> { val o = l.filter { it.id != c.id }; val at = if (next) o.indexOfFirst { it.id == id } + 1 else o.size; return o.take(at) + c + o.drop(at) }
        return copy(clips = put(clips), own = put(own))
    }
    companion object { fun of(name: String, clips: List<Clip>) = clips.distinctBy { it.id }.let { Lineup(name, it) } }
}
