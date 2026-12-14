package com.example.librarysync.ui.components

import android.webkit.CookieManager
import android.webkit.WebResourceRequest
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
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.librarysync.data.EaRepository
import com.example.librarysync.data.EaTokenProbe
import kotlinx.coroutines.delay

/** Watches EA's account landing page and validates the returned session before closing. */
@Composable
actual fun EaLoginDialog(
    status: String?,
    onDismiss: () -> Unit,
    onEvidence: (url: String, storageJson: String, cookies: String) -> Unit,
    onDiagnostic: (String) -> Unit,
) {
    var statusText by remember { mutableStateOf<String?>(null) }
    // The token is asked for from a second, invisible view that shares this app's cookie jar. It
    // must not be asked for in the page he is typing on: signed out, EA answers the request with a
    // login_required page, which would take him off the form mid-sign-in.
    var probe by remember { mutableStateOf<WebView?>(null) }
    var delivered by remember { mutableStateOf(false) }
    LaunchedEffect(probe) {
        val view = probe ?: return@LaunchedEffect
        // EA's account page is the same address signed in and signed out, so a page load is not
        // evidence by itself. The probe asks EA's own token endpoint every couple of seconds
        // instead: signed out it answers login_required, and the first answer that carries a token
        // is the moment his sign-in actually completed.
        repeat(60) {
            delay(2000)
            if (delivered) return@LaunchedEffect
            view.loadUrl(EaTokenProbe.AUTH_URL)
        }
    }
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Box(modifier = Modifier.padding(8.dp).weight(1f)) {
                        ConnectSheetHeader("EA")
                    }
                    TextButton(onClick = onDismiss) { Text("Cancel") }
                }

                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                ) {
                    Text(
                        text = "Sign in on EA's own page. This window closes once EA verifies your session.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                }

                // The card is behind this sheet, so the outcome is shown here too: he should not
                // have to close anything to find out what EA said.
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
                            clearServiceCookiesForSignIn(GamePlatform.EA)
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
                            settings.userAgentString = EaRepository.USER_AGENT
                            CookieManager.getInstance().setAcceptCookie(true)
                            CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                            CookieManager.getInstance().flush()

                            webViewClient = object : WebViewClient() {

                                private fun deliverIfToken(address: String?): Boolean {
                                    if (delivered || !isEaTokenReturn(address)) return false
                                    delivered = true
                                    statusText = "Checking your EA session..."
                                    onEvidence(address.orEmpty(), "", "")
                                    return true
                                }

                                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean =
                                    request.isForMainFrame && deliverIfToken(request.url.toString())

                                override fun onPageFinished(view: WebView, url: String?) {
                                    if (deliverIfToken(url)) return
                                    if (isEaAccountPage(url) && !delivered) {
                                        statusText = "Finish signing in. This window closes once EA hands over the session."
                                    }
                                }

                                override fun onReceivedError(
                                    view: WebView,
                                    request: WebResourceRequest,
                                    error: android.webkit.WebResourceError,
                                ) {
                                    if (!request.isForMainFrame) return
                                    onDiagnostic("WebView: sign-in navigation, Android error ${error.errorCode}, ${safeLoginAddress(request.url.toString())}")
                                    statusText = "EA's sign-in page could not load. Please try again."
                                }
                                override fun onReceivedHttpError(view: WebView, request: WebResourceRequest, response: android.webkit.WebResourceResponse) {
                                    if (!request.isForMainFrame) return
                                    onDiagnostic("WebView: sign-in navigation, HTTP ${response.statusCode}, ${safeLoginAddress(request.url.toString())}")
                                }
                            }

                            webChromeClient = QuietLoginChromeClient()

                            // EA's real sign-in surface: HTTP 200, and the HTML carries the email
                            // and password inputs. www.ea.com/login is a dead address that answers
                            // a 404 page, which is what the first experiment build opened.
                            loadUrl(
                                "https://myaccount.ea.com/cp-ui/security/index",
                                mapOf(
                                    "Accept-Language" to "en-US,en;q=0.9",
                                    "Sec-CH-UA" to EA_CHROME_SEC_CH_UA,
                                    "Sec-CH-UA-Mobile" to "?1",
                                    "Sec-CH-UA-Platform" to "\"Android\"",
                                ),
                            )
                        }
                    },
                    onRelease = { it.destroy() },
                )

                AndroidView(
                    modifier = Modifier.size(1.dp),
                    factory = { context ->
                        WebView(context).apply {
                            settings.javaScriptEnabled = true
                            settings.userAgentString = EaRepository.USER_AGENT
                            settings.cacheMode = WebSettings.LOAD_NO_CACHE
                            CookieManager.getInstance().setAcceptCookie(true)
                            CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                            webViewClient = object : WebViewClient() {
                                private fun deliver(address: String?): Boolean {
                                    if (delivered || !isEaTokenReturn(address)) return false
                                    delivered = true
                                    statusText = "Checking your EA session..."
                                    onEvidence(address.orEmpty(), "", "")
                                    return true
                                }

                                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean =
                                    request.isForMainFrame && deliver(request.url.toString())

                                override fun onPageFinished(view: WebView, url: String?) {
                                    if (deliver(url)) return
                                    // The probe's own answer, kept for the opt-in diagnostics on
                                    // Settings: signed out, EA says login_required.
                                    if (EaTokenProbe.loginRequired(url.orEmpty())) {
                                        onDiagnostic("EA: token request answered login_required")
                                    }
                                }
                            }
                            probe = this
                        }
                    },
                    onRelease = { it.destroy() },
                )

                LocalOnlyDisclaimer("EA")

            }
        }
    }
}

private const val EA_CHROME_SEC_CH_UA =
    "\"Chromium\";v=\"131\", \"Google Chrome\";v=\"131\", \"Not_A Brand\";v=\"24\""
