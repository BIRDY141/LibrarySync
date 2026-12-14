package com.example.librarysync.data

import io.ktor.client.HttpClient
import io.ktor.client.HttpClientConfig
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.json.Json

val steamJson = Json {
    ignoreUnknownKeys = true
    isLenient = true
    coerceInputValues = true
}

fun HttpClientConfig<*>.configureLibrarySyncClient() {
    install(ContentNegotiation) {
        json(steamJson)
    }
}

expect fun createPlatformHttpClient(): HttpClient

expect fun currentEpochSeconds(): Long
