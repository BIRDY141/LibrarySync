package com.example.librarysync.ui.components

import io.ktor.http.URLProtocol
import io.ktor.http.encodedPath
import io.ktor.http.parseUrl

/** Only include known provider routes. Query, fragment and unknown paths can contain credentials. */
internal fun safeLoginAddress(address: String?): String {
    val url = address?.let { runCatching { parseUrl(it) }.getOrNull() } ?: return "[address withheld]"
    if (url.protocol != URLProtocol.HTTPS || approvedHosts.none { root ->
            url.host == root || url.host.endsWith(".$root")
        }) return "[address withheld]"
    val path = url.encodedPath.trimEnd('/')
    val safePath = when {
        path.isEmpty() -> "/"
        path in approvedPaths -> path
        else -> "/[path withheld]"
    }
    return "https://${url.host}$safePath"
}

private val approvedHosts = setOf("ubisoft.com", "steamcommunity.com", "steampowered.com", "gog.com", "ea.com")
private val approvedPaths = setOf(
    "/login", "/ready", "/change_domain", "/openid/login", "/login/home", "/en", "/auth",
    "/on_login_success", "/cp-ui/security/index", "/p/juno/login", "/connect/auth", "/static-pages/auth.html",
)

internal fun ubisoftLoginStep(address: String): String = when (safeLoginAddress(address)) {
    "https://connect.ubisoft.com/login" -> "opening Ubisoft sign-in"
    "https://connect.ubisoft.com/ready" -> "Ubisoft sign-in return"
    else -> "Ubisoft sign-in navigation"
}
