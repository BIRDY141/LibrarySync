package com.example.librarysync.data

import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp

actual fun createPlatformHttpClient(): HttpClient = HttpClient(OkHttp) {
    configureLibrarySyncClient()
}

actual fun currentEpochSeconds(): Long = System.currentTimeMillis() / 1000L
