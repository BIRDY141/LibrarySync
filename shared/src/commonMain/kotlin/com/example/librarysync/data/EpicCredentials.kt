package com.example.librarysync.data

/**
 * Epic, with his secret and nothing of Epic's shipped in the app.
 *
 * The client id is Epic's public launcher identifier, which is an identifier and not a secret, so
 * it is part of the app. The secret is his: entered once, sealed on the device, never shown again,
 * never logged, and wiped by Unlink.
 */
data class EpicCredentials(
    val clientId: String,
    val clientSecret: String,
) {
    companion object {
        /** Epic's public launcher client id. An identifier only; no secret accompanies it here. */
        const val CLIENT_ID = "34a02cf8f4414e29b15921876da36f9a"
    }
}

interface EpicCredentialStore {
    fun saveSecret(secret: String)
    fun loadSecret(): String?
    fun clear()
}

expect fun createEpicCredentialStore(): EpicCredentialStore
