package com.example.librarysync

import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application

fun main() = application {
    Window(
        onCloseRequest = ::exitApplication,
        title = "LibrarySync",
    ) {
        App()
    }
}