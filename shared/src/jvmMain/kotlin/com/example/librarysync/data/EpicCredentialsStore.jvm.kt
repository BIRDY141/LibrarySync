package com.example.librarysync.data

/** No device keystore on this target, so nothing is persisted here. */
private class MemoryEpicCredentialStore : EpicCredentialStore {
    private var secret: String? = null

    override fun saveSecret(secret: String) {
        this.secret = secret
    }

    override fun loadSecret(): String? = secret

    override fun clear() {
        secret = null
    }
}

actual fun createEpicCredentialStore(): EpicCredentialStore = MemoryEpicCredentialStore()
