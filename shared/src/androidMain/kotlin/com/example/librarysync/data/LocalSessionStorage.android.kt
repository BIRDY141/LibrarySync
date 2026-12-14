package com.example.librarysync.data

import android.content.Context
import android.webkit.CookieManager
import com.example.librarysync.domain.model.GamePlatform

object AndroidAppContext {
    @Volatile
    var context: Context? = null
        private set

    fun init(appContext: Context) {
        context = appContext.applicationContext
    }
}

private class AndroidSessionStorage(
    private val context: Context?,
) : SessionStorage {

    private val prefs by lazy {
        context?.getSharedPreferences("library_sync_state", Context.MODE_PRIVATE)
    }

    override fun load(): PersistedAppState {
        val raw = prefs?.getString(KEY_STATE, null) ?: return PersistedAppState()
        return runCatching {
            steamJson.decodeFromString(PersistedAppState.serializer(), raw)
        }.getOrDefault(PersistedAppState())
    }

    override fun save(state: PersistedAppState) {
        val encoded = steamJson.encodeToString(PersistedAppState.serializer(), state)
        prefs?.edit()?.putString(KEY_STATE, encoded)?.apply()
    }

    override fun clearServiceCredentials(platform: GamePlatform) {
        clearServiceCookiesForSignIn(platform)
    }

    companion object {
        private const val KEY_STATE = "persisted_app_state_v1"
    }
}

/**
 * Clears the app's cookie jar so the next sign-in for [platform] starts from nothing.
 *
 * Per-cookie expiry is not enough on its own. `getCookie` reports a cookie's name and value but not
 * its path, and an expiry only deletes a cookie whose name, domain and path all match, so a session
 * cookie set on a deeper path survives the guess. `removeAllCookies` is the one call that empties
 * the jar the WebView actually reads, and it is used here; the per-host expiry still runs first
 * because it costs nothing and leaves fewer cookies for that call to race.
 *
 * The jar is shared by every service, so this also drops other services' web cookies. Their app
 * sessions (token, ticket, cookie string) live in the saved state and are untouched, so their
 * cards stay connected and their syncs keep working; only a later *web* sign-in would need the
 * provider's form again.
 *
 * The removal is asynchronous, so the flush happens in its callback: without that, a sheet opened
 * straight after an unlink could read the old jar before the removal landed.
 */
fun clearServiceCookiesForSignIn(platform: GamePlatform) {
    runCatching {
        val cookieManager = CookieManager.getInstance()
        serviceCookieHosts(platform).forEach { host -> expireCookies(cookieManager, host) }
        cookieManager.removeAllCookies { cookieManager.flush() }
        cookieManager.flush()
    }
}

/**
 * Expires every cookie the jar holds for one host.
 *
 * Android's CookieManager can drop the whole jar but not one site, so each cookie the jar reports
 * for the host is overwritten with an expired value: once for the host itself, and once for the
 * domain form a site may have used. `getCookie` reports HttpOnly cookies too, so a session cookie
 * is not left behind because the page kept it out of JavaScript.
 */
private fun expireCookies(cookieManager: CookieManager, host: String) {
    val url = "https://$host/"
    val raw = runCatching { cookieManager.getCookie(url) }.getOrNull().orEmpty()
    if (raw.isBlank()) return
    for (pair in raw.split(";")) {
        val name = pair.substringBefore("=", "").trim()
        if (name.isEmpty()) continue
        val expired = "$name=; Max-Age=0; Expires=Thu, 01 Jan 1970 00:00:00 GMT; Path=/"
        cookieManager.setCookie(url, expired)
        cookieManager.setCookie(url, "$expired; Domain=$host")
        cookieManager.setCookie(url, "$expired; Domain=.$host")
    }
}

actual fun createPlatformSessionStorage(): SessionStorage =
    AndroidSessionStorage(AndroidAppContext.context)
