package com.example.librarysync.ui.components

import androidx.compose.runtime.Composable
import io.ktor.http.URLProtocol
import io.ktor.http.encodedPath
import io.ktor.http.parseUrl
import com.example.librarysync.domain.model.UbisoftSession

/**
 * Ubisoft sign-in on Ubisoft's own page. The password is typed into connect.ubisoft.com inside a
 * browser view the app hosts, and the session that page leaves in its own storage comes back to us.
 * There is no form in this app that takes a Ubisoft password.
 */
@Composable
expect fun UbisoftWebLoginDialog(
    onDismiss: () -> Unit,
    onSignedIn: (UbisoftSession) -> Unit,
    onError: (String) -> Unit,
    onDiagnostic: (String) -> Unit = {},
)

/**
 * Reads the session Ubisoft's page keeps in its local storage. `PRODloginData` is a JSON object
 * with the ticket, the session id, the user id and the name on platform.
 */
fun parseUbisoftLoginData(raw: String?, accountIdHint: String = ""): UbisoftSession? {
    if (raw.isNullOrBlank()) return null
    val json = runCatching {
        kotlinx.serialization.json.Json.parseToJsonElement(raw)
            as? kotlinx.serialization.json.JsonObject
    }.getOrNull() ?: return null
    fun field(name: String): String =
        (json[name] as? kotlinx.serialization.json.JsonPrimitive)?.content?.takeIf { it != "null" }.orEmpty()
    val ticket = field("ticket")
    val userId = field("userId").ifBlank { field("profileId") }.ifBlank { accountIdHint }
    if (ticket.isBlank() || userId.isBlank()) return null
    return UbisoftSession(
        userId = userId,
        profileId = field("profileId").ifBlank { userId },
        nameOnPlatform = field("nameOnPlatform").ifBlank {
            field("username").ifBlank { "Ubisoft player" }
        },
        ticket = ticket,
        sessionId = field("sessionId"),
        rememberMeTicket = field("rememberMeTicket").ifBlank { null },
    )
}

internal fun isUbisoftLoginReady(address: String?): Boolean {
    val url = address?.let { parseUrl(it) } ?: return false
    return url.protocol == URLProtocol.HTTPS && url.host == "connect.ubisoft.com" &&
        url.port == 443 && url.encodedPath.trimEnd('/') == "/ready"
}

/** Reject the old transition even if the provider requests it as top-level navigation. */
internal fun blockUbisoftLoginNavigation(address: String): Boolean {
    val url = parseUrl(address) ?: return true
    return url.protocol != URLProtocol.HTTPS ||
        (url.host == "connect.ubisoft.com" && url.encodedPath.trimEnd('/').equals("/change_domain", ignoreCase = true))
}
