package com.example.librarysync.ui.components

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
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.librarysync.domain.model.UbisoftSession

/**
 * Desktop build: the sign-in page is a WebView on the phone, so the desktop shows the frame the
 * page fills there. The phone build hosts Ubisoft's real page.
 */
@Composable
actual fun UbisoftWebLoginDialog(
    onDismiss: () -> Unit,
    onSignedIn: (UbisoftSession) -> Unit,
    onError: (String) -> Unit,
    onDiagnostic: (String) -> Unit,
) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp)) {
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
                Box(modifier = Modifier.fillMaxWidth().weight(1f).padding(16.dp)) {
                    Column {
                        Text(
                            text = "connect.ubisoft.com",
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Text(
                            text = "https://connect.ubisoft.com/login",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = "Ubisoft's sign-in page fills this area on the phone. The app " +
                                "draws no fields of its own.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 8.dp),
                        )
                    }
                }
                LocalOnlyDisclaimer("Ubisoft")
            }
        }
    }
}
