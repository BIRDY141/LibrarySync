package com.example.librarysync.data

import com.example.librarysync.domain.model.Game
import com.example.librarysync.domain.model.GamePlatform
import com.example.librarysync.domain.model.LibraryViewMode
import com.example.librarysync.domain.model.SteamSession
import com.example.librarysync.domain.model.EaSession
import com.example.librarysync.domain.model.EpicSession
import com.example.librarysync.domain.model.UbisoftSession
import com.example.librarysync.domain.model.GogSession
import com.example.librarysync.ui.theme.ThemeMode
import kotlinx.serialization.Serializable

@Serializable
data class PersistedAppState(
    val steamSession: SteamSession? = null,
    val gogSession: GogSession? = null,
    val ubisoftSession: UbisoftSession? = null,
    val eaSession: EaSession? = null,
    val epicSession: EpicSession? = null,
    val games: List<Game> = emptyList(),
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val dynamicColor: Boolean = true,
    val viewMode: LibraryViewMode = LibraryViewMode.GRID,
)

interface SessionStorage {
    fun load(): PersistedAppState
    fun save(state: PersistedAppState)

    /**
     * Removes what the app's browser cookie jar still holds for [platform].
     *
     * The saved state loses the session when a service is unlinked, but a web sign-in also leaves
     * cookies in the platform cookie jar, and those outlive the app process. Unlink has to clear
     * them too, or the next attempt can resume the old session without the provider's page.
     */
    fun clearServiceCredentials(platform: GamePlatform)
}

expect fun createPlatformSessionStorage(): SessionStorage
