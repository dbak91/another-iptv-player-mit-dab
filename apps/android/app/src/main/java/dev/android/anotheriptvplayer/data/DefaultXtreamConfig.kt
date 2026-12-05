package dev.android.anotheriptvplayer.data

/**
 * Optional prefill configuration for Xtream Codes connections.
 *
 * Left blank in the open-source MIT build so users enter their own provider
 * URL, credentials, or M3U playlist at runtime. If [SERVER_URL] is set by a
 * downstream build, [SERVER_LOCKED] switches the app to a locked-server flow.
 */
object DefaultXtreamConfig {
    const val NAME = ""
    const val SERVER_URL = ""
    /**
     * Optional XMLTV guide override used when the panel has no per-channel
     * guide. Blank falls back to `<server>/xmltv.php`.
     */
    const val EPG_URL = ""
    const val USERNAME = ""
    const val PASSWORD = ""

    /** When the server is hardcoded, users only type a username and password. */
    val SERVER_LOCKED: Boolean = SERVER_URL.isNotBlank()
}
