package com.example.librarysync.ui.components

import android.webkit.ConsoleMessage
import android.webkit.WebChromeClient

/** Consume page console output without copying it to the app or its logs. */
internal open class QuietLoginChromeClient : WebChromeClient() {
    final override fun onConsoleMessage(consoleMessage: ConsoleMessage?): Boolean = true
}
