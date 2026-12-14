package com.example.librarysync.ui.components

import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import java.net.URLEncoder

/**
 * Epic's sign-in page, opened with the client id, and the code Epic hands back.
 *
 * Epic answers its redirect address with a small JSON body holding `code`. That body is read from
 * the page and handed over. The code is single-use and short-lived, and worthless without the
 * secret he saved.
 */
@Composable
actual fun EpicWebLoginDialog(
    status: String?,
    clientId: String,
    onDismiss: () -> Unit,
    onCode: (code: String) -> Unit,
    onDiagnostic: (String) -> Unit,
) {
    var statusText by remember { mutableStateOf<String?>(null) }
    var handedOff by remember { mutableStateOf(false) }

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
                        ConnectSheetHeader("Epic Games")
                    }
                    TextButton(onClick = onDismiss) { Text("Cancel") }
                }

                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                ) {
                    Text(
                        text = "Sign in on Epic's own page. This window closes once Epic hands the " +
                            "session back and your library is read.",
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
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            settings.databaseEnabled = true
                            settings.useWideViewPort = true
                            settings.loadWithOverviewMode = true
                            settings.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                            settings.cacheMode = WebSettings.LOAD_DEFAULT
                            CookieManager.getInstance().setAcceptCookie(true)
                            CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                            CookieManager.getInstance().flush()

                            webViewClient = object : WebViewClient() {
                                private fun readCode(view: WebView, address: String?) {
                                    if (handedOff || !isEpicRedirect(address)) return
                                    view.evaluateJavascript("document.body.innerText") { raw ->
                                        val code = codeFromRedirectBody(raw.orEmpty())
                                        if (code != null) {
                                            handedOff = true
                                            statusText = "Epic returned a code. Signing in..."
                                            onCode(code)
                                        } else {
                                            onDiagnostic("Epic: redirect reached without a code")
                                            statusText =
                                                "Epic did not return a code. Tap Cancel and try again."
                                        }
                                    }
                                }

                                override fun shouldOverrideUrlLoading(
                                    view: WebView,
                                    request: WebResourceRequest,
                                ): Boolean {
                                    if (!request.isForMainFrame) return false
                                    readCode(view, request.url.toString())
                                    return false
                                }

                                override fun onPageFinished(view: WebView, url: String?) {
                                    readCode(view, url)
                                }

                                override fun onReceivedError(
                                    view: WebView,
                                    request: WebResourceRequest,
                                    error: android.webkit.WebResourceError,
                                ) {
                                    if (!request.isForMainFrame) return
                                    onDiagnostic("Epic: sign-in page, Android error " + error.errorCode)
                                    statusText = "Epic's sign-in page could not load. Tap Cancel."
                                }
                            }

                            webChromeClient = QuietLoginChromeClient()
                            loadUrl(epicLoginUrl(clientId))
                        }
                    },
                    onRelease = { it.destroy() },
                )

                LocalOnlyDisclaimer("Epic")
            }
        }
    }
}

private fun epicLoginUrl(clientId: String): String {
    val redirect =
        "https://www.epicgames.com/id/api/redirect?clientId=" + clientId + "&responseType=code"
    return "https://www.epicgames.com/id/login?redirectUrl=" +
        URLEncoder.encode(redirect, "UTF-8")
}

private fun isEpicRedirect(address: String?): Boolean =
    address.orEmpty().startsWith("https://www.epicgames.com/id/api/redirect")

/**
 * The code inside Epic's small redirect body, cut out by position rather than with a regex full of
 * quote escapes. The body is JSON: {"redirectUrl": "...", "code": "..."}.
 */
private fun codeFromRedirectBody(body: String): String? {
    val key = "\"code\""
    val start = body.indexOf(key)
    if (start < 0) return null
    val afterColon = body.substring(start + key.length).trimStart().removePrefix(":").trimStart()
    val value = afterColon.trimStart('"').substringBefore('"')
    return value.takeIf { it.isNotBlank() }
}
