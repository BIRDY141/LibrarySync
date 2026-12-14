package com.example.librarysync.ui.components

import android.webkit.CookieManager
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import com.example.librarysync.data.clearServiceCookiesForSignIn
import com.example.librarysync.domain.model.GamePlatform
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

/**
 * GOG sign-in: the user signs in on gog.com inside a real browser view, and we keep the session
 * cookies it leaves behind. GOG offers no OAuth client for third-party apps, so this is the only
 * route that needs nothing from GOG and no borrowed client credentials.
 */
@Composable
actual fun GogWebLoginDialog(
    status: String?,
    onDismiss: () -> Unit,
    onGogSignedIn: (cookies: String) -> Unit,
    onError: (String) -> Unit,
    onDiagnostic: (String) -> Unit,
) {
    var statusText by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val initialSession = remember { gogLoginCookieValue(collectGogCookies()) }
    var submittedSession by remember { mutableStateOf<String?>(null) }
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.surface,
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Box(modifier = Modifier.padding(8.dp).weight(1f)) {
                        ConnectSheetHeader("GOG")
                    }
                    TextButton(onClick = onDismiss) { Text("Cancel") }
                }

                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                ) {
                    Text(
                        text = "Sign in on GOG's page. This window closes once GOG verifies your session.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                }

                (status ?: statusText)?.let { line ->
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        color = MaterialTheme.colorScheme.tertiaryContainer,
                    ) {
                        Text(
                            text = line,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        )
                    }
                }

                AndroidView(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    factory = { context ->
                        WebView(context).apply {
                            // This sheet only opens to sign in. Starting from an empty jar for
                            // this service is what makes the provider show its form instead of
                            // resuming a session the app no longer holds.
                            clearServiceCookiesForSignIn(GamePlatform.GOG)
                            // GOG's login page is a normal web app that expects a real browser
                            // viewport. Without the wide-viewport pair it lays out at its own
                            // width and renders as one giant input and one giant button.
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            settings.databaseEnabled = true
                            settings.useWideViewPort = true
                            settings.loadWithOverviewMode = true
                            settings.setSupportZoom(true)
                            settings.builtInZoomControls = true
                            settings.displayZoomControls = false
                            settings.javaScriptCanOpenWindowsAutomatically = true
                            settings.setSupportMultipleWindows(false)
                            settings.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                            settings.cacheMode = WebSettings.LOAD_DEFAULT
                            settings.userAgentString = CHROME_MOBILE_USER_AGENT
                            // WebView sends neither client hints nor a language header; Cloudflare
                            // reads that difference. Send what Chrome sends.
                            settings.setSupportMultipleWindows(false)
                            settings.javaScriptCanOpenWindowsAutomatically = true
                            CookieManager.getInstance().setAcceptCookie(true)
                            CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                            CookieManager.getInstance().flush()

                            // Third-party cookies first: the sign-in widget runs on its own host.
                            CookieManager.getInstance().setAcceptCookie(true)
                            CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)

                            // Storefront first, exactly the route that works on his phone, then
                            // the storefront's own Sign In control is pressed as soon as the page
                            // is ready, so he does not have to hunt for it. If the press does not
                            // take, the control is still on the page and Cancel still works.
                            var clickAttempts = 0
                            var reloadedOnce = false
                            webViewClient = object : WebViewClient() {
                                private var sawSuccess = false

                                private fun signedIn(): Boolean = sawSuccess || submittedSession != null

                                private fun inspectCookies(address: String?) {
                                    val returned = isGogLoginSuccess(address)
                                    val safe = safeLoginAddress(address)
                                    if (!safe.startsWith("https://www.gog.com/") &&
                                        !safe.startsWith("https://gog.com/") &&
                                        !safe.startsWith("https://embed.gog.com/")) return
                                    val cookies = collectGogCookies()
                                    val session = gogLoginCookieValue(cookies) ?: return
                                    if ((returned || session != initialSession) && submittedSession != session) {
                                        submittedSession = session
                                        statusText = "Checking your GOG session..."
                                        onGogSignedIn(cookies)
                                    }
                                }

                                /**
                                 * Presses the storefront's own Sign In control.
                                 *
                                 * It is the storefront's own link, so it carries the referrer and
                                 * the clearance cookies the login form needs, and it is the step
                                 * he otherwise does by hand. Two presses at most: after that the
                                 * control is left to him rather than clicked at forever.
                                 */
                                private fun pressSignIn(view: WebView) {
                                    if (signedIn() || clickAttempts >= 2) return
                                    clickAttempts += 1
                                    onDiagnostic("GOG: storefront ready, opening its sign-in form")
                                    view.evaluateJavascript(GOG_CLICK_SIGN_IN_JS) { result ->
                                        if (result?.contains("not found") == true && clickAttempts >= 2) {
                                            statusText = "Tap Sign In on GOG's page."
                                        }
                                    }
                                }

                                override fun onPageFinished(view: WebView, url: String?) {
                                    inspectCookies(url)
                                    // A single short retry gives Android's cookie bridge time to publish the cookie after GOG's success return.
                                    if (isGogLoginSuccess(url) && !sawSuccess) {
                                        sawSuccess = true
                                        scope.launch {
                                            delay(500)
                                            inspectCookies(url)
                                        }
                                    }
                                    if (!signedIn() && isGogHomeOrStorefront(url)) {
                                        pressSignIn(view)
                                        // One retry, in case the control is drawn after the page
                                        // reports finished. Only while the view is still on the
                                        // storefront, so it cannot press anything on the form.
                                        scope.launch {
                                            delay(1500)
                                            if (!signedIn() && isGogHomeOrStorefront(view.url)) {
                                                pressSignIn(view)
                                            }
                                        }
                                    }
                                }

                                override fun doUpdateVisitedHistory(view: WebView, url: String?, isReload: Boolean) {
                                    inspectCookies(url)
                                }

                                override fun onReceivedError(
                                    view: WebView,
                                    request: WebResourceRequest,
                                    error: WebResourceError,
                                ) {
                                    if (!request.isForMainFrame) return
                                    onDiagnostic("WebView: sign-in navigation, Android error ${error.errorCode}, ${safeLoginAddress(request.url.toString())}")
                                    statusText = "GOG's sign-in page could not load. Please try again."
                                }

                                override fun onReceivedHttpError(
                                    view: WebView,
                                    request: WebResourceRequest,
                                    errorResponse: WebResourceResponse,
                                ) {
                                    if (!request.isForMainFrame) return
                                    onDiagnostic("WebView: sign-in navigation, HTTP ${errorResponse.statusCode}, ${safeLoginAddress(request.url.toString())}")
                                    val host = request.url.host.orEmpty()
                                    if (errorResponse.statusCode in 400..499 &&
                                        host == "login.gog.com" && !reloadedOnce && !signedIn()
                                    ) {
                                        // Cloudflare shut the form out on the way in. Back to the
                                        // storefront once, where the Sign In control is his to
                                        // press, instead of leaving him on an error page.
                                        reloadedOnce = true
                                        view.loadUrl(GOG_STOREFRONT_URL)
                                    } else statusText = "GOG's sign-in page could not load. Please try again."
                                }
                            }

                            webChromeClient = QuietLoginChromeClient()

                            loadUrl(
                                GOG_STOREFRONT_URL,
                                mapOf(
                                    "Accept-Language" to "en-US,en;q=0.9",
                                    "Sec-CH-UA" to CHROME_SEC_CH_UA,
                                    "Sec-CH-UA-Mobile" to "?1",
                                    "Sec-CH-UA-Platform" to "\"Android\"",
                                ),
                            )
                        }
                    },
                    onRelease = { it.destroy() },
                )

                LocalOnlyDisclaimer("GOG")

            }
        }
    }
}

/**
 * GOG's login form, as a page the view can open directly.
 *
 * This is the exact URL gog.com itself puts in the login iframe of its storefront menu, with the
 * storefront's own public client id and its own return address. Loaded top level it renders the
 * form immediately (verified in Chrome: social buttons, Email, Password, "Log in now"), so the
 * user gets the form the moment they tap Connect, with no storefront to load first and no SIGN IN
 * button to find. The standalone login.gog.com/login page is a different shell that renders blank.
 *
 * After a successful sign-in GOG returns to www.gog.com/on_login_success, which sets the session
 * cookies on .gog.com - the cookies this dialog then hands to the app.
 */
private const val GOG_AUTH_URL =
    "https://login.gog.com/auth?client_id=46755278331571209&response_type=code" +
        "&redirect_uri=https%3A%2F%2Fwww.gog.com%2Fon_login_success%3FreturnTo%3D%2Fen%2F"

private const val GOG_STOREFRONT_URL = "https://www.gog.com/en/"

/** The page he uses himself in Chrome; the view is set up to look like Chrome to Cloudflare. */
private const val GOG_LOGIN_URL = "https://login.gog.com/login"

/**
 * Clicks the storefront's own sign-in control. The storefront opens its login with the referrer
 * and clearance cookies it already holds, which is the route that worked on his phone.
 */
private const val GOG_CLICK_SIGN_IN_JS =
    "(function(){var els=[].slice.call(document.querySelectorAll('a,button'));" +
        "var t=els.filter(function(e){var s=(e.innerText||e.textContent||'').trim().toLowerCase();" +
        "return s==='sign in'||s==='log in'||s==='login';});" +
        "if(t.length){t[0].click();return 'clicked';}return 'not found';})()"

/** What Chrome on Android sends; WebView sends none of these by default. */
private const val CHROME_SEC_CH_UA =
    "\"Chromium\";v=\"131\", \"Google Chrome\";v=\"131\", \"Not_A Brand\";v=\"24\""

private const val CHROME_MOBILE_USER_AGENT =
    "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) " +
        "Chrome/131.0.0.0 Mobile Safari/537.36"


/**
 * The session cookie (gog-al) is set on the .gog.com domain, so reading it for either host returns
 * it. Both are merged and de-duplicated by name because the two hosts can disagree on order.
 */
private fun collectGogCookies(): String {
    val manager = CookieManager.getInstance()
    val seen = LinkedHashMap<String, String>()
    for (host in listOf(
        "https://www.gog.com",
        "https://gog.com",
        "https://embed.gog.com",
        "https://login.gog.com",
        "https://auth.gog.com",
        "https://menu.gog.com",
    )) {
        val raw = manager.getCookie(host) ?: continue
        for (pair in raw.split(";")) {
            val trimmed = pair.trim()
            val name = trimmed.substringBefore("=", "")
            if (name.isNotEmpty() && name !in seen) seen[name] = trimmed
        }
    }
    return seen.values.joinToString("; ")
}
