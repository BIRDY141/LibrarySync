package com.example.librarysync.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import com.example.librarysync.data.SteamRepository
import com.example.librarysync.domain.model.SteamLoginResult

@Composable
actual fun SteamLoginDialog(
    onDismiss: () -> Unit,
    onSteamSignedIn: (SteamLoginResult) -> Unit,
    onError: (String) -> Unit,
    onDiagnostic: (String) -> Unit,
) {
    val uriHandler = LocalUriHandler.current
    var steamIdInput by remember { mutableStateOf("") }
    var apiKeyInput by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Sign in with Steam") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "Sign in on steamcommunity.com or connect your SteamID64 and Web API key.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                TextButton(
                    onClick = { uriHandler.openUri(SteamRepository.buildOpenIdLoginUrl()) },
                ) {
                    Text("Open steamcommunity.com")
                }
                OutlinedTextField(
                    value = steamIdInput,
                    onValueChange = { steamIdInput = it },
                    singleLine = true,
                    label = { Text("SteamID64 or Profile URL") },
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = apiKeyInput,
                    onValueChange = { apiKeyInput = it },
                    singleLine = true,
                    label = { Text("Steam Web API Key") },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val cleanId = steamIdInput.trim()
                    if (cleanId.isEmpty()) {
                        onError("Enter your SteamID64 or profile URL.")
                    } else {
                        onSteamSignedIn(
                            SteamLoginResult(
                                steamId64 = cleanId,
                                apiKey = apiKeyInput.trim().takeIf { it.isNotEmpty() },
                            ),
                        )
                    }
                },
            ) {
                Text("Connect")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        },
    )
}
