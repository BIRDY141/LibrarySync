package com.example.librarysync.ui.components

import com.example.librarysync.data.EaTokenProbe
import io.ktor.http.URLProtocol
import io.ktor.http.encodedPath
import io.ktor.http.parseUrl

private fun String?.providerUrl() = this?.let { runCatching { parseUrl(it) }.getOrNull() }
    ?.takeIf { it.protocol == URLProtocol.HTTPS && it.port == 443 }

internal fun isEaAccountPage(address: String?): Boolean = address.providerUrl()?.let {
    it.host == "myaccount.ea.com" && it.encodedPath.trimEnd('/') == "/cp-ui/security/index"
} ?: false

internal fun isEaTokenReturn(address: String?): Boolean = address.providerUrl()?.let {
    it.host == "www.ea.com" && it.encodedPath == "/static-pages/auth.html" &&
        !EaTokenProbe.tokenFromUrl(address.orEmpty()).isNullOrBlank()
} ?: false

internal fun isGogLoginSuccess(address: String?): Boolean = address.providerUrl()?.let {
    it.host in setOf("www.gog.com", "gog.com", "embed.gog.com") &&
        it.encodedPath.trimEnd('/') == "/on_login_success"
} ?: false

/**
 * GOG's home page or storefront: somewhere the sign-in form is not, and where a redirect can leave
 * someone with no sign-in control in sight. Only the landing pages count, so a game page, the form
 * itself or the success return is never interrupted.
 */
internal fun isGogHomeOrStorefront(address: String?): Boolean = address.providerUrl()?.let {
    it.host in setOf("www.gog.com", "gog.com") &&
        it.encodedPath.trimEnd('/') in setOf("", "/en", "/en/games", "/games")
} ?: false

internal fun gogLoginCookieValue(cookies: String): String? = cookies.split(';').firstNotNullOfOrNull { pair ->
    if (pair.substringBefore('=', "").trim() == "gog-al") {
        pair.substringAfter('=', "").trim().takeIf { it.isNotEmpty() }
    } else null
}
