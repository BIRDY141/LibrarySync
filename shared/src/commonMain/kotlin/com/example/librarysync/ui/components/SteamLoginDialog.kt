package com.example.librarysync.ui.components

import androidx.compose.runtime.Composable
import com.example.librarysync.domain.model.SteamLoginResult

@Composable
expect fun SteamLoginDialog(
    onDismiss: () -> Unit,
    onSteamSignedIn: (SteamLoginResult) -> Unit,
    onError: (String) -> Unit,
    onDiagnostic: (String) -> Unit = {},
)
