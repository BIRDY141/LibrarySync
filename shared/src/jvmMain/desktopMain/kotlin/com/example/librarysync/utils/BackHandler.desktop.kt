package com.example.librarysync.utils

import androidx.compose.runtime.Composable

@Composable
actual fun BackHandler(enabled: Boolean, onBack: () -> Unit) {
    // Desktop does not have a system back button, so we do nothing here.
}
