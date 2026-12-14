package com.example.librarysync.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.librarysync.data.SteamRepository
import com.example.librarysync.domain.model.SteamLoginResult
import com.sun.net.httpserver.HttpServer
import java.awt.Desktop
import java.net.InetSocketAddress
import java.net.URI
import javax.swing.SwingUtilities

@Composable
actual fun SteamLoginDialog(
    onDismiss: () -> Unit,
    onSteamSignedIn: (SteamLoginResult) -> Unit,
    onError: (String) -> Unit,
    onDiagnostic: (String) -> Unit,
) {
    val currentOnSignedIn by rememberUpdatedState(onSteamSignedIn)
    val currentOnError by rememberUpdatedState(onError)

    var apiKey by remember { mutableStateOf("") }
    var openIdLoginUrl by remember { mutableStateOf<String?>(null) }

    DisposableEffect(Unit) {
        val server = runCatching {
            HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        }.getOrNull()

        if (server != null) {
            val port = server.address.port
            val realm = "http://127.0.0.1:$port"
            val returnTo = "$realm/steam-callback"
            val url = SteamRepository.buildOpenIdLoginUrl(realm = realm, returnTo = returnTo)
            openIdLoginUrl = url

            server.createContext("/steam-callback") { exchange ->
                val fullCallbackUrl = "$realm${exchange.requestURI}"
                val html = """
                    <!DOCTYPE html>
                    <html>
                    <body style="font-family:sans-serif;text-align:center;padding:48px;background:#121318;color:#e3e2e9;">
                      <h2>Signed in to Library Sync</h2>
                      <p>You can close this browser tab and return to Library Sync.</p>
                    </body>
                    </html>
                """.trimIndent().toByteArray(Charsets.UTF_8)
                exchange.responseHeaders.add("Content-Type", "text/html; charset=utf-8")
                exchange.sendResponseHeaders(200, html.size.toLong())
                exchange.responseBody.use { it.write(html) }

                val result = SteamRepository.parseOpenIdCallbackUrl(fullCallbackUrl)
                SwingUtilities.invokeLater {
                    if (result != null) {
                        currentOnSignedIn(
                            result.copy(
                                apiKey = apiKey.trim().takeIf { it.isNotEmpty() },
                            ),
                        )
                    } else {
                        currentOnError("Steam sign-in was cancelled or could not be verified.")
                    }
                }
            }
            server.start()
            runCatching {
                if (Desktop.isDesktopSupported()) {
                    Desktop.getDesktop().browse(URI(url))
                }
            }
        }

        onDispose {
            runCatching { server?.stop(0) }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Sign in through Steam Website") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.5.dp,
                    )
                    Text(
                        text = "Complete sign-in on steamcommunity.com in your browser.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }

                OutlinedTextField(
                    value = apiKey,
                    onValueChange = { apiKey = it },
                    singleLine = true,
                    label = { Text("Optional Steam Web API Key") },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val url = openIdLoginUrl ?: return@Button
                    runCatching {
                        if (Desktop.isDesktopSupported()) {
                            Desktop.getDesktop().browse(URI(url))
                        }
                    }
                },
            ) {
                Icon(
                    imageVector = Icons.Rounded.OpenInBrowser,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text("Open Steam Website")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        },
    )
}
