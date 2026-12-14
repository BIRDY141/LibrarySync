package com.example.librarysync.data

import platform.Foundation.NSUserDefaults

private class IosSessionStorage : SessionStorage {
    private val defaults = NSUserDefaults.standardUserDefaults

    override fun load(): PersistedAppState {
        val raw = defaults.stringForKey(KEY_STATE) ?: return PersistedAppState()
        return runCatching {
            steamJson.decodeFromString(PersistedAppState.serializer(), raw)
        }.getOrDefault(PersistedAppState())
    }

    override fun save(state: PersistedAppState) {
        val encoded = steamJson.encodeToString(PersistedAppState.serializer(), state)
        defaults.setObject(encoded, forKey = KEY_STATE)
    }

    override fun clearServiceCredentials(platform: com.example.librarysync.domain.model.GamePlatform) {
        // No WebView cookie jar on iOS fallback
    }

    companion object {
        private const val KEY_STATE = "library_sync_persisted_state_v1"
    }
}

actual fun createPlatformSessionStorage(): SessionStorage = IosSessionStorage()
