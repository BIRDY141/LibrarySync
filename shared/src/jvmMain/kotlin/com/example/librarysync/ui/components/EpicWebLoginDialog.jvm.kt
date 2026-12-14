package com.example.librarysync.ui.components

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable

@Composable
actual fun EpicWebLoginDialog(
    status: String?,
    clientId: String,
    onDismiss: () -> Unit,
    onCode: (code: String) -> Unit,
    onDiagnostic: (String) -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Connect Epic Games") },
        text = { Text("Epic sign-in needs the Android browser view.") },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
    )
}
