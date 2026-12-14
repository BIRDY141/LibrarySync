package com.example.librarysync.data

import io.ktor.client.HttpClient
import io.ktor.client.engine.darwin.Darwin
import platform.Foundation.NSDate
import platform.Foundation.timeIntervalSince1970

actual fun createPlatformHttpClient(): HttpClient = HttpClient(Darwin) {
    configureLibrarySyncClient()
}

actual fun currentEpochSeconds(): Long = NSDate().timeIntervalSince1970.toLong()
