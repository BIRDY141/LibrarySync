package com.example.librarysync.data

import java.io.File

private class JvmSessionStorage : SessionStorage {
    private val stateFile: File by lazy {
        val dir = File(System.getProperty("user.home"), ".librarysync")
        if (!dir.exists()) dir.mkdirs()
        File(dir, "state.json")
    }

    override fun load(): PersistedAppState {
        if (!stateFile.exists()) return PersistedAppState()
        return runCatching {
            steamJson.decodeFromString(PersistedAppState.serializer(), stateFile.readText())
        }.getOrDefault(PersistedAppState())
    }

    override fun save(state: PersistedAppState) {
        runCatching {
            val encoded = steamJson.encodeToString(PersistedAppState.serializer(), state)
            stateFile.writeText(encoded)
        }
    }

    override fun clearServiceCredentials(platform: com.example.librarysync.domain.model.GamePlatform) {
        // No WebView cookie jar on JVM desktop
    }
}

actual fun createPlatformSessionStorage(): SessionStorage = JvmSessionStorage()
