// The PO Token, and the arithmetic around it. Nothing here touches Android, so the Windows apps and the unit tests
// use the same reading. Idea from Flow (github.com/Flow-Tube/Flow) and Metrolist.
package com.vickvam.lumimusic.yt

import java.net.URLDecoder
import java.util.Base64

/** A video's tokens: `player` rides on the request for its addresses, `stream` on the addresses' own query. Both were
 *  made for [visitorData] and its page version: the request must name the same, or YouTube turns the token away. */
class PoTokenPair(val player: String, val stream: String, val visitorData: String, val clientVersion: String)

/** Where tokens come from. The phone's App sets one; where there is none (Windows, the television), the ways that
 *  need none stay. */
interface TokenSource {
    /** Tokens for [videoId], or null when they can't be made now. */
    fun pair(videoId: String): PoTokenPair?

    /** What was made was refused, or refused again: the next ones are made anew. */
    fun refused() {}
}

/** The 11 characters inside `visitorData` that a streaming token is bound to: the first field of its protobuf. */
fun visitorIdOf(visitorData: String): String? {
    if (visitorData.isBlank()) return null
    return runCatching {
        val decoded = URLDecoder.decode(visitorData.replace("+", "%2B"), "UTF-8").trimEnd('=')
        val padded = decoded.padEnd(decoded.length + (4 - decoded.length % 4) % 4, '=')
        val bytes = Base64.getUrlDecoder().decode(padded)
        if (bytes.size < 2 + 11) return@runCatching null
        val id = String(bytes, 2, 11, Charsets.UTF_8)
        id.takeIf { s -> s.all { it.isLetterOrDigit() || it == '-' || it == '_' } }
    }.getOrNull()
}

/** A healthy token is 110 to 128 characters; a shorter one is a cold attestation, and is asked for again. */
const val TRUSTED_PO_LENGTH = 110

fun isLowTrustPo(token: String): Boolean = token.trimEnd('=').length < TRUSTED_PO_LENGTH

/** Decodes the base64 of a token: url-safe, with '.' where padding would be. */
fun tokenBytes(token: String): ByteArray =
    Base64.getDecoder().decode(token.replace('-', '+').replace('_', '/').replace('.', '='))

/** Puts the streaming token where YouTube looks for it. */
fun withPoToken(url: String, token: String): String {
    if (token.isEmpty() || Regex("[?&]pot=").containsMatchIn(url)) return url
    return url + (if ('?' in url) "&" else "?") + "pot=" + java.net.URLEncoder.encode(token, "UTF-8")
}

/** The browser the web players are asked as. */
const val BROWSER_UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/146.0.0.0 Safari/537.36"
