package com.example.librarysync.ui.components

import androidx.compose.runtime.Composable

/**
 * Epic's own sign-in page, in the app's browser view.
 *
 * The page is opened with the public launcher client id, and Epic returns a code to its own
 * redirect address. The code is handed to the app, which redeems it with the client id and the
 * secret he saved. Nothing of Epic's beyond the public identifier is in the app.
 */
@Composable
expect fun EpicWebLoginDialog(
    status: String? = null,
    clientId: String,
    onDismiss: () -> Unit,
    onCode: (code: String) -> Unit,
    onDiagnostic: (String) -> Unit = {},
)
