// From Flow-Tube/Flow (GPL-3.0), utils/potoken/PoTokenException.kt and PoTokenResult.kt. Taken as is so the PO Token
// behaves exactly as there; see THIRD_PARTY.md.
package com.vickvam.lumimusic.yt

class PoTokenException(message: String) : Exception(message)

/** Thrown when the WebView the system provides is broken. */
class BadWebViewException(message: String) : Exception(message)

fun buildExceptionForJsError(error: String): Exception =
    if (error.contains("SyntaxError")) BadWebViewException(error) else PoTokenException(error)

/** What a PO Token pair is: `player` goes on the player request, `streaming` on the stream addresses. */
class PoTokenResult(val playerRequestPoToken: String, val streamingDataPoToken: String)

/** When the shared BotGuard session needs re-attesting, and whether a minted token can be trusted. From Flow. */
object PoTokenAttestationPolicy {
    const val MIN_TRUSTED_POT_LENGTH = 110

    fun tokenLength(base64Token: String): Int = base64Token.trimEnd('=').length

    fun isLowTrust(base64Token: String): Boolean = tokenLength(base64Token) < MIN_TRUSTED_POT_LENGTH

    fun shouldReattest(forceRecreate: Boolean, hasSession: Boolean, isExpired: Boolean, sessionIdChanged: Boolean, lastTokenWasLowTrust: Boolean): Boolean =
        forceRecreate || !hasSession || isExpired || sessionIdChanged || lastTokenWasLowTrust
}
