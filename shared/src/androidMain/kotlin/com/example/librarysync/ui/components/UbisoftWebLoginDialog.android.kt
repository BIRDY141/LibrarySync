package com.example.librarysync.ui.components

import android.view.View
import android.webkit.CookieManager
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.librarysync.data.UbisoftRepository
import com.example.librarysync.domain.model.UbisoftSession
import com.example.librarysync.data.clearServiceCookiesForSignIn
import com.example.librarysync.domain.model.GamePlatform

/** Hosts Ubisoft's own sign-in page and reads its session in place after sign-in. */
@Composable
actual fun UbisoftWebLoginDialog(
    onDismiss: () -> Unit,
    onSignedIn: (UbisoftSession) -> Unit,
    onError: (String) -> Unit,
    onDiagnostic: (String) -> Unit,
) {
    var status by remember { mutableStateOf<String?>(null) }
    var finished by remember { mutableStateOf(false) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
                ) {
                    Box(modifier = Modifier.padding(8.dp).weight(1f)) {
                        ConnectSheetHeader("Ubisoft")
                    }
                    TextButton(onClick = onDismiss) { Text("Cancel") }
                }

                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                ) {
                    Text(
                        text = "Sign in on Ubisoft's own page below. This window closes by itself " +
                            "when Ubisoft hands the session back.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                }

                status?.let { line ->
                    Text(
                        text = line,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                    )
                }

                AndroidView(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    factory = { context ->
                        WebView(context).apply {
                            // This sheet only opens to sign in. Starting from an empty jar for
                            // this service is what makes the provider show its form instead of
                            // resuming a session the app no longer holds.
                            clearServiceCookiesForSignIn(GamePlatform.UBISOFT)
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            settings.databaseEnabled = true
                            settings.useWideViewPort = true
                            settings.loadWithOverviewMode = true
                            settings.setSupportZoom(true)
                            settings.builtInZoomControls = true
                            settings.displayZoomControls = false
                            settings.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                            settings.userAgentString = CHROME_ANDROID_UA
                            CookieManager.getInstance().setAcceptCookie(true)
                            CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                            CookieManager.getInstance().flush()

                            webChromeClient = QuietLoginChromeClient()
                            webViewClient = object : WebViewClient() {
                                private var failed = false
                                private var readingSession = false

                                private fun failSoftly(view: WebView) {
                                    if (failed || finished) return
                                    failed = true
                                    view.visibility = View.INVISIBLE
                                    view.stopLoading()
                                    status = "Ubisoft's sign-in page could not load. Tap Cancel and try again."
                                }

                                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                                    if (!request.isForMainFrame) return false
                                    val target = request.url.toString()
                                    // Handle both a server redirect and JavaScript location changes using the same matcher.
                                    if (isUbisoftLoginReady(target)) {
                                        val kind = if (request.isRedirect) "redirect" else "navigation"
                                        onDiagnostic("WebView: intercepted Ubisoft return ($kind), ${safeLoginAddress(target)}")
                                        beginSessionRead(view)
                                        return true
                                    }
                                    if (!blockUbisoftLoginNavigation(target)) return false
                                    onDiagnostic("WebView: blocked navigation, ${safeLoginAddress(target)}")
                                    failSoftly(view)
                                    return true
                                }

                                override fun onPageFinished(view: WebView, url: String?) {
                                    if (isUbisoftLoginReady(url)) beginSessionRead(view)
                                }

                                private fun beginSessionRead(view: WebView) {
                                    if (finished || failed || readingSession) return
                                    readingSession = true
                                    status = "Finishing Ubisoft sign-in..."
                                    // Read only after the navigation callback has returned true.
                                    view.post { readSessionInPlace(view, attemptsLeft = 6) }
                                }

                                private fun readSessionInPlace(view: WebView, attemptsLeft: Int) {
                                    if (failed || finished || !view.isAttachedToWindow) return
                                    view.evaluateJavascript(UBISOFT_READ_STORAGE_JS) { result ->
                                        if (failed || finished || !view.isAttachedToWindow) return@evaluateJavascript
                                        val raw = runCatching {
                                            org.json.JSONTokener(result).nextValue() as? String
                                        }.getOrNull()
                                        val session = parseUbisoftLoginData(raw)
                                        when {
                                            session != null -> {
                                                finished = true
                                                onDiagnostic("WebView: Ubisoft returned a session")
                                                onSignedIn(session)
                                            }
                                            attemptsLeft > 1 -> view.postDelayed({ readSessionInPlace(view, attemptsLeft - 1) }, 400)
                                            else -> {
                                                onDiagnostic("WebView: Ubisoft return reached but no session was available on its HTTPS origin")
                                                status = "Ubisoft did not return a session. Tap Cancel and try again."
                                            }
                                        }
                                    }
                                }

                                override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                                    if (!request.isForMainFrame) return
                                    val url = request.url.toString()
                                    onDiagnostic("WebView: ${ubisoftLoginStep(url)}, Android error ${error.errorCode}, ${safeLoginAddress(url)}")
                                    if (isUbisoftLoginReady(url)) {
                                        view.visibility = View.INVISIBLE
                                        beginSessionRead(view)
                                    } else failSoftly(view)
                                }

                                override fun onReceivedHttpError(view: WebView, request: WebResourceRequest, response: WebResourceResponse) {
                                    if (!request.isForMainFrame) return
                                    val url = request.url.toString()
                                    onDiagnostic("WebView: ${ubisoftLoginStep(url)}, HTTP ${response.statusCode}, ${safeLoginAddress(url)}")
                                    if (isUbisoftLoginReady(url)) {
                                        view.visibility = View.INVISIBLE
                                        beginSessionRead(view)
                                    } else failSoftly(view)
                                }
                            }

                            onDiagnostic("WebView: opening Ubisoft sign-in, ${safeLoginAddress(UbisoftRepository.WEB_LOGIN_URL)}")
                            loadUrl(UbisoftRepository.WEB_LOGIN_URL)
                        }
                    },
                    onRelease = { it.destroy() },
                )

                LocalOnlyDisclaimer("Ubisoft")
            }
        }
    }
}

/**
 * Returns PRODloginData (the session) as a JSON string. `loginData` inside it is what the other
 * clients parse; the remember-me ticket rides along for a silent renewal.
 */
private const val UBISOFT_READ_STORAGE_JS = """
(function(){
  try {
    if (location.origin !== 'https://connect.ubisoft.com') return null;
    var raw = localStorage.getItem('PRODloginData');
    if (!raw) return null;
    var parsed = JSON.parse(raw);
    var data = parsed && parsed.loginData ? parsed.loginData : parsed;
    var rm = localStorage.getItem('PRODrememberMe');
    if (rm && !data.rememberMeTicket) {
      try { var r = JSON.parse(rm); data.rememberMeTicket = r.rememberMeTicket || ''; } catch (e) {}
    }
    return JSON.stringify(data);
  } catch (e) { return null; }
})()
"""

private const val CHROME_ANDROID_UA =
    "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) " +
        "Chrome/131.0.0.0 Mobile Safari/537.36"
