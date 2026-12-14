package com.example.librarysync.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.librarysync.data.PersistedAppState
import com.example.librarysync.data.SessionStorage
import com.example.librarysync.data.SteamRepository
import com.example.librarysync.data.EaRepository
import com.example.librarysync.data.EpicRepository
import com.example.librarysync.data.EpicCredentials
import com.example.librarysync.data.EPIC_BUILD_SECRET
import com.example.librarysync.data.EPIC_CLIENT_SECRET
import com.example.librarysync.data.EpicCredentialStore
import com.example.librarysync.data.createEpicCredentialStore
import com.example.librarysync.data.SteamArtLookup
import com.example.librarysync.data.EaSessionExpiredException
import com.example.librarysync.data.EaTokenProbe
import com.example.librarysync.data.UbisoftRepository
import com.example.librarysync.data.UbisoftSessionExpiredException
import com.example.librarysync.data.UbisoftSignInResult
import com.example.librarysync.data.GogRepository
import com.example.librarysync.data.GogSessionExpiredException
import com.example.librarysync.data.createPlatformSessionStorage
import com.example.librarysync.domain.model.AppDestination
import com.example.librarysync.domain.model.Game
import com.example.librarysync.domain.model.GamePlatform
import com.example.librarysync.domain.model.GameSortOption
import com.example.librarysync.domain.model.LibraryViewMode
import com.example.librarysync.domain.model.PlatformConnection
import com.example.librarysync.domain.model.SteamLoginResult
import com.example.librarysync.domain.model.SteamSession
import com.example.librarysync.domain.model.EaSession
import com.example.librarysync.domain.model.EpicSession
import com.example.librarysync.domain.model.UbisoftSession
import com.example.librarysync.domain.model.GogSession
import com.example.librarysync.ui.theme.ThemeMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class LibraryUiState(
    val destination: AppDestination = AppDestination.LIBRARY,
    val allGames: List<Game> = emptyList(),
    val filteredGames: List<Game> = emptyList(),
    val connections: List<PlatformConnection> = emptyList(),
    val steamSession: SteamSession? = null,
    val gogSession: GogSession? = null,
    val ubisoftSession: UbisoftSession? = null,
    val selectedPlatforms: Set<GamePlatform> = emptySet(),
    val sortOption: GameSortOption = GameSortOption.RECENTLY_PLAYED,
    val viewMode: LibraryViewMode = LibraryViewMode.GRID,
    val searchQuery: String = "",
    val isSearchExpanded: Boolean = false,
    val selectedGame: Game? = null,
    val isSyncingAll: Boolean = false,
    val showSteamLoginDialog: Boolean = false,
    val showGogLoginDialog: Boolean = false,
    val showGogWebLoginDialog: Boolean = false,
    val gogLoginStatus: String? = null,
    val showEaLoginDialog: Boolean = false,
    val eaLoginStatus: String? = null,
    val loginDiagnostics: Map<GamePlatform, String> = emptyMap(),
    val eaDiagnostics: String? = null,
    val eaSession: EaSession? = null,
    val showUbisoftLoginDialog: Boolean = false,
    val showEpicLoginDialog: Boolean = false,
    val showEpicCredentialsDialog: Boolean = false,
    val epicCredentialsSaved: Boolean = false,
    val epicSession: EpicSession? = null,
    // True while Ubisoft is being asked for a session, so the sign-in sheet can say it is working
    // instead of looking dead while the request is out.
    val isSyncingUbisoft: Boolean = false,
    val errorMessage: String? = null,
    val platformGameCounts: Map<GamePlatform, Int> = emptyMap(),
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val dynamicColor: Boolean = true,
)

private data class HostedLoginVisibility(val ubisoft: Boolean = false, val ea: Boolean = false, val eaStatus: String? = null)

private data class UiPreferences(
    val selectedPlatforms: Set<GamePlatform>,
    val sortOption: GameSortOption,
    val viewMode: LibraryViewMode,
    val searchQuery: String,
    val isSearchExpanded: Boolean,
    val themeMode: ThemeMode,
    val dynamicColor: Boolean,
)

class LibrarySyncViewModel(
    val steamRepository: SteamRepository = SteamRepository(),
    val gogRepository: GogRepository = GogRepository(),
    val ubisoftRepository: UbisoftRepository = UbisoftRepository(),
    val eaRepository: EaRepository = EaRepository(),
    val epicRepository: EpicRepository = EpicRepository(),
    private val epicCredentialStore: EpicCredentialStore = createEpicCredentialStore(),
    val steamArtLookup: SteamArtLookup = SteamArtLookup(),
    val gogPasswordLogin: com.example.librarysync.data.GogPasswordLogin =
        com.example.librarysync.data.GogPasswordLogin(),
    private val sessionStorage: SessionStorage = createPlatformSessionStorage(),
) : ViewModel() {

    private val initialPersisted = sessionStorage.load()

    // Everything below must be declared here, before `init`, because a launch sync started from
    // `init` runs inline on Dispatchers.Main.immediate: it reaches these fields while the
    // constructor is still running. Declared further down the class, they were still null when the
    // launch sync read them, which crashed the app on start for anyone with a saved login.

    // Bumped by Unlink. A launch refresh, a sync or an art pass can still be in flight when a
    // service is unlinked; the epoch is how its result knows it is stale and must not be written.
    private val connectionEpochs = mutableMapOf<GamePlatform, Int>()

    private val coverResolutionInFlight = mutableSetOf<Int>()
    private val coverResolutionTried = mutableSetOf<Int>()

    private val gamesFlow = MutableStateFlow(initialPersisted.games)
    private val steamSessionFlow = MutableStateFlow(initialPersisted.steamSession)
    private val gogSessionFlow = MutableStateFlow(initialPersisted.gogSession)
    private val destinationFlow = MutableStateFlow(AppDestination.LIBRARY)
    private val selectedPlatformsFlow = MutableStateFlow<Set<GamePlatform>>(emptySet())
    private val sortOptionFlow = MutableStateFlow(GameSortOption.RECENTLY_PLAYED)
    private val viewModeFlow = MutableStateFlow(initialPersisted.viewMode)
    private val searchQueryFlow = MutableStateFlow("")
    private val isSearchExpandedFlow = MutableStateFlow(false)
    private val selectedGameIdFlow = MutableStateFlow<String?>(null)
    private val isSyncingSteamFlow = MutableStateFlow(false)
    private val isSyncingGogFlow = MutableStateFlow(false)
    private val isSyncingEaFlow = MutableStateFlow(false)
    private val gogLoginStatusFlow = MutableStateFlow<String?>(null)
    private var verifyingGogLogin = false
    private val loginDiagnosticsFlow = MutableStateFlow<Map<GamePlatform, String>>(emptyMap())
    private val hostedLoginFlow = MutableStateFlow(HostedLoginVisibility())
    private val showSteamLoginDialogFlow = MutableStateFlow(false)
    private val showGogLoginDialogFlow = MutableStateFlow(false)
    private val showGogWebLoginDialogFlow = MutableStateFlow(false)
    private val showEpicLoginFlow = MutableStateFlow(false)
    private val showEpicCredentialsFlow = MutableStateFlow(false)
    private val epicCredentialsSavedFlow = MutableStateFlow(
        EPIC_BUILD_SECRET.isNotBlank() || EPIC_CLIENT_SECRET.isNotBlank() ||
            epicCredentialStore.loadSecret() != null,
    )
    private val epicSessionFlow = MutableStateFlow(initialPersisted.epicSession)
    private val isSyncingEpicFlow = MutableStateFlow(false)
    private val epicDiagnosticsFlow = MutableStateFlow<String?>(null)
    private val eaDiagnosticsFlow = MutableStateFlow<String?>(null)
    // Set only by the quiet session refresh on launch, so a stale login shows on its own card
    // without a banner and without a sync.
    private val steamDiagnosticsFlow = MutableStateFlow<String?>(null)

    // A sync the app starts by itself on launch never raises the banner: its failure belongs on
    // the platform's own card, where it can say "sign in again" without taking over the screen.
    private var quietLaunchSync = false
    private val eaSessionFlow = MutableStateFlow(initialPersisted.eaSession)
    private val gogDiagnosticsFlow = MutableStateFlow<String?>(null)
    private val ubisoftSessionFlow = MutableStateFlow(initialPersisted.ubisoftSession)
    private val isSyncingUbisoftFlow = MutableStateFlow(false)
    private val ubisoftDiagnosticsFlow = MutableStateFlow<String?>(null)
    private val errorMessageFlow = MutableStateFlow<String?>(null)
    private val themeModeFlow = MutableStateFlow(initialPersisted.themeMode)
    private val dynamicColorFlow = MutableStateFlow(initialPersisted.dynamicColor)

    private val prefsFlow = combine(
        selectedPlatformsFlow,
        sortOptionFlow,
        viewModeFlow,
        searchQueryFlow,
        isSearchExpandedFlow,
    ) { platforms, sortOption, viewMode, query, expanded ->
        UiPreferences(
            selectedPlatforms = platforms,
            sortOption = sortOption,
            viewMode = viewMode,
            searchQuery = query,
            isSearchExpanded = expanded,
            themeMode = themeModeFlow.value,
            dynamicColor = dynamicColorFlow.value,
        )
    }.combine(themeModeFlow) { prefs, theme ->
        prefs.copy(themeMode = theme)
    }.combine(dynamicColorFlow) { prefs, dynamic ->
        prefs.copy(dynamicColor = dynamic)
    }

    val uiState: StateFlow<LibraryUiState> = combine(
        gamesFlow,
        steamSessionFlow,
        gogSessionFlow,
        destinationFlow,
        prefsFlow,
        selectedGameIdFlow,
        isSyncingSteamFlow,
        isSyncingGogFlow,
        showSteamLoginDialogFlow,
        errorMessageFlow,
        showGogLoginDialogFlow,
        gogDiagnosticsFlow,
        ubisoftSessionFlow,
        isSyncingUbisoftFlow,
        ubisoftDiagnosticsFlow,
        showGogWebLoginDialogFlow,
        eaDiagnosticsFlow,
        eaSessionFlow,
        isSyncingEaFlow,
        steamDiagnosticsFlow,
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        val games = values[0] as? List<Game> ?: emptyList()
        val steamSession = values[1] as? SteamSession
        val gogSession = values[2] as? GogSession
        val destination = values[3] as? AppDestination ?: AppDestination.LIBRARY
        val prefs = values[4] as? UiPreferences ?: UiPreferences(
            selectedPlatforms = emptySet(),
            sortOption = GameSortOption.RECENTLY_PLAYED,
            viewMode = LibraryViewMode.GRID,
            searchQuery = "",
            isSearchExpanded = false,
            themeMode = ThemeMode.SYSTEM,
            dynamicColor = true,
        )
        val selectedGameId = values[5] as? String
        val isSyncingSteam = values[6] as? Boolean ?: false
        val isSyncingGog = values[7] as? Boolean ?: false
        val showSteamLogin = values[8] as? Boolean ?: false
        val errorMessage = values[9] as? String
        val showGogLogin = values[10] as? Boolean ?: false
        val gogDiagnostics = values[11] as? String
        val ubisoftSession = values[12] as? UbisoftSession
        val isSyncingUbisoft = values[13] as? Boolean ?: false
        val ubisoftDiagnostics = values[14] as? String
        val showGogWebLogin = values[15] as? Boolean ?: false
        val eaDiagnostics = values[16] as? String
        val eaSession = values[17] as? EaSession
        val isSyncingEa = values[18] as? Boolean ?: false
        val steamDiagnostics = values[19] as? String

        buildUiState(
            games = games,
            steamSession = steamSession,
            gogSession = gogSession,
            destination = destination,
            prefs = prefs,
            selectedGameId = selectedGameId,
            isSyncingSteam = isSyncingSteam,
            isSyncingGog = isSyncingGog,
            showSteamLogin = showSteamLogin,
            showGogLogin = showGogLogin,
            gogDiagnostics = gogDiagnostics,
            ubisoftSession = ubisoftSession,
            isSyncingUbisoft = isSyncingUbisoft,
            ubisoftDiagnostics = ubisoftDiagnostics,
            showGogWebLogin = showGogWebLogin,
            eaDiagnostics = eaDiagnostics,
            eaSession = eaSession,
            isSyncingEa = isSyncingEa,
            steamDiagnostics = steamDiagnostics,
            errorMessage = errorMessage,
        )
    }.combine(showEpicLoginFlow) { state, epic ->
        state.copy(showEpicLoginDialog = epic)
    }.combine(showEpicCredentialsFlow) { state, credentials ->
        state.copy(showEpicCredentialsDialog = credentials)
    }.combine(epicCredentialsSavedFlow) { state, saved ->
        state.copy(epicCredentialsSaved = saved)
    }.combine(epicSessionFlow) { state, session ->
        state.copy(epicSession = session)
    }.combine(hostedLoginFlow) { state, login ->
        state.copy(showUbisoftLoginDialog = login.ubisoft, showEaLoginDialog = login.ea, eaLoginStatus = login.eaStatus)
    }.combine(gogLoginStatusFlow) { state, status ->
        state.copy(gogLoginStatus = status)
    }.combine(loginDiagnosticsFlow) { state, diagnostics ->
        state.copy(loginDiagnostics = diagnostics)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = buildUiState(
            games = initialPersisted.games,
            steamSession = initialPersisted.steamSession,
            gogSession = initialPersisted.gogSession,
            // A connected Ubisoft account is shown as connected on the first frame too, not only
            // after the state flows have combined.
            ubisoftSession = initialPersisted.ubisoftSession,
            eaSession = initialPersisted.eaSession,
            destination = AppDestination.LIBRARY,
            prefs = UiPreferences(
                selectedPlatforms = emptySet(),
                sortOption = GameSortOption.RECENTLY_PLAYED,
                viewMode = initialPersisted.viewMode,
                searchQuery = "",
                isSearchExpanded = false,
                themeMode = initialPersisted.themeMode,
                dynamicColor = initialPersisted.dynamicColor,
            ),
            selectedGameId = null,
            isSyncingSteam = false,
            isSyncingGog = false,
            showSteamLogin = false,
            errorMessage = null,
        ),
    )

    init {
        // One quiet check per connected login on launch. It never blocks the library, never sets
        // a syncing flag, and says nothing at all when the session is fine.
        viewModelScope.launch { refreshSessionsQuietly() }
        val persistedSession = initialPersisted.steamSession
        val persistedGames = initialPersisted.games
        val needsAchievementSync = persistedGames.isEmpty() ||
            persistedGames.any { it.totalAchievementsOverride == null }
        if (persistedSession != null && needsAchievementSync) {
            quietLaunchSync = true
            syncAllConnectedInternal()
        }
    }

    /**
     * Refreshes each connected service's session and token in the background. A success changes
     * nothing on screen; only an expired login leaves a line on its own card, once.
     */
    private suspend fun refreshSessionsQuietly() {
        steamSessionFlow.value?.let { session ->
            steamRepository.validateSession(session).onFailure { error ->
                if (looksExpired(error.message)) steamDiagnosticsFlow.value = "session expired"
            }
        }
        gogSessionFlow.value?.let { session ->
            val cookies = session.cookies?.takeIf { it.isNotBlank() }
            if (cookies != null) {
                gogRepository.fetchAccount(cookies).onFailure { error ->
                    if (looksExpired(error.message)) gogDiagnosticsFlow.value = "session expired"
                }
            }
        }
        ubisoftSessionFlow.value?.let { session ->
            ubisoftRepository.validateSession(session)
                .onSuccess { ticket ->
                    if (ticket.isNotBlank() && ticket != session.ticket &&
                        ubisoftSessionFlow.value == session
                    ) {
                        ubisoftSessionFlow.value = session.copy(ticket = ticket)
                        persistCurrentState()
                    }
                }
                .onFailure { error ->
                    if (looksExpired(error.message)) ubisoftDiagnosticsFlow.value = "session expired"
                }
        }
        eaSessionFlow.value?.let { session ->
            if (session.accessToken.isNotBlank()) {
                eaRepository.fetchIdentity(session.accessToken).onFailure { error ->
                    if (looksExpired(error.message)) eaDiagnosticsFlow.value = "session expired"
                }
            }
        }
    }

    private fun reportSyncFailure(platform: GamePlatform, message: String) {
        if (!quietLaunchSync) {
            errorMessageFlow.value = message
            return
        }
        when (platform) {
            GamePlatform.STEAM -> steamDiagnosticsFlow.value = message
            GamePlatform.GOG -> gogDiagnosticsFlow.value = message
            GamePlatform.UBISOFT -> ubisoftDiagnosticsFlow.value = message
            GamePlatform.EA -> eaDiagnosticsFlow.value = message
            else -> Unit
        }
    }

    private fun looksExpired(message: String?): Boolean {
        val text = message.orEmpty().lowercase()
        return text.contains("expired") || text.contains("401") || text.contains("403") ||
            text.contains("sign in")
    }

    private fun buildUiState(
        games: List<Game>,
        steamSession: SteamSession?,
        gogSession: GogSession?,
        destination: AppDestination,
        prefs: UiPreferences,
        selectedGameId: String?,
        isSyncingSteam: Boolean,
        isSyncingGog: Boolean,
        showSteamLogin: Boolean,
        showGogLogin: Boolean = false,
        gogDiagnostics: String? = null,
        ubisoftSession: UbisoftSession? = null,
        showGogWebLogin: Boolean = false,
        eaDiagnostics: String? = null,
        eaSession: EaSession? = null,
        isSyncingUbisoft: Boolean = false,
        isSyncingEa: Boolean = false,
        ubisoftDiagnostics: String? = null,
        steamDiagnostics: String? = null,
        errorMessage: String?,
    ): LibraryUiState {
        val connections = GamePlatform.supported.map { platform ->
            when (platform) {
                GamePlatform.STEAM -> PlatformConnection(
                    platform = GamePlatform.STEAM,
                    diagnostics = steamDiagnostics,
                    isConnected = steamSession != null,
                    accountHandle = steamSession?.personaName,
                    accountId = steamSession?.steamId64,
                    avatarUrl = steamSession?.avatarUrl,
                    lastSyncedLabel = steamSession?.lastSyncedLabel,
                    isSyncing = isSyncingSteam,
                )
                GamePlatform.GOG -> PlatformConnection(
                    platform = platform,
                    diagnostics = gogDiagnostics,
                    isConnected = gogSession != null,
                    accountHandle = gogSession?.username,
                    accountId = gogSession?.accountId,
                    avatarUrl = gogSession?.avatarUrl,
                    lastSyncedLabel = gogSession?.lastSyncedLabel,
                    isSyncing = isSyncingGog,
                )
                GamePlatform.UBISOFT -> PlatformConnection(
                    platform = platform,
                    diagnostics = ubisoftDiagnostics,
                    isConnected = ubisoftSession != null,
                    accountHandle = ubisoftSession?.nameOnPlatform,
                    accountId = ubisoftSession?.profileId,
                    // The repository already resolves the avatar for the profile; the card was
                    // dropping it, so Ubisoft showed the plain icon while Steam and GOG showed faces.
                    avatarUrl = ubisoftSession?.avatarUrl,
                    lastSyncedLabel = ubisoftSession?.lastSyncedLabel,
                    isSyncing = isSyncingUbisoft,
                )
                GamePlatform.EA -> PlatformConnection(
                    platform = platform,
                    diagnostics = eaDiagnostics,
                    isConnected = eaSession != null,
                    accountHandle = eaSession?.displayName,
                    accountId = eaSession?.pid,
                    avatarUrl = eaSession?.avatarUrl,
                    lastSyncedLabel = eaSession?.lastSyncedLabel,
                    isSyncing = isSyncingEa,
                )
                else -> PlatformConnection(platform = platform, isConnected = false)
            }
        }

        val connectedSet = connections.filter { it.isConnected }.map { it.platform }.toSet()

        val visibleGamesByConnection = games.filter { game ->
            game.platforms.any { it in connectedSet }
        }

        val platformCounts = GamePlatform.supported.associateWith { platform ->
            if (platform !in connectedSet) 0
            else visibleGamesByConnection.count { platform in it.platforms }
        }

        val filtered = visibleGamesByConnection
            .asSequence()
            .filter { game ->
                prefs.selectedPlatforms.isEmpty() ||
                    game.platforms.any { it in prefs.selectedPlatforms }
            }
            .filter { game ->
                val q = prefs.searchQuery.trim()
                if (q.isEmpty()) true
                else {
                    game.title.contains(q, ignoreCase = true) ||
                        game.genres.any { it.contains(q, ignoreCase = true) } ||
                        game.platforms.any { it.displayName.contains(q, ignoreCase = true) }
                }
            }
            .let { seq ->
                when (prefs.sortOption) {
                    GameSortOption.RECENTLY_PLAYED ->
                        seq.sortedByDescending { it.lastPlayedEpochOrder }
                    GameSortOption.MOST_PLAYED ->
                        seq.sortedByDescending { it.playtimeMinutes }
                    GameSortOption.ACHIEVEMENT_PROGRESS ->
                        seq.sortedByDescending { it.achievementProgress }
                    GameSortOption.TITLE_AZ ->
                        seq.sortedBy { it.title.lowercase() }
                }
            }
            .toList()

        return LibraryUiState(
            destination = destination,
            allGames = visibleGamesByConnection,
            filteredGames = filtered,
            connections = connections,
            steamSession = steamSession,
            gogSession = gogSession,
            selectedPlatforms = prefs.selectedPlatforms.intersect(connectedSet),
            sortOption = prefs.sortOption,
            viewMode = prefs.viewMode,
            searchQuery = prefs.searchQuery,
            isSearchExpanded = prefs.isSearchExpanded,
            selectedGame = visibleGamesByConnection.find { it.id == selectedGameId },
            isSyncingAll = isSyncingSteam || isSyncingGog,
            showSteamLoginDialog = showSteamLogin,
            showGogLoginDialog = showGogLogin,
            isSyncingUbisoft = isSyncingUbisoft,
            ubisoftSession = ubisoftSession,
            showGogWebLoginDialog = showGogWebLogin,
            eaDiagnostics = eaDiagnostics,
            eaSession = eaSession,
            errorMessage = errorMessage,
            platformGameCounts = platformCounts,
            themeMode = prefs.themeMode,
            dynamicColor = prefs.dynamicColor,
        )
    }

    private fun persistCurrentState() {
        sessionStorage.save(
            PersistedAppState(
                steamSession = steamSessionFlow.value,
                gogSession = gogSessionFlow.value,
                ubisoftSession = ubisoftSessionFlow.value,
                eaSession = eaSessionFlow.value,
                epicSession = epicSessionFlow.value,
                games = gamesFlow.value,
                themeMode = themeModeFlow.value,
                dynamicColor = dynamicColorFlow.value,
                viewMode = viewModeFlow.value,
            ),
        )
    }

    private fun isConnected(platform: GamePlatform): Boolean = when (platform) {
        GamePlatform.STEAM -> steamSessionFlow.value != null
        GamePlatform.GOG -> gogSessionFlow.value != null
        GamePlatform.UBISOFT -> ubisoftSessionFlow.value != null
        GamePlatform.EA -> eaSessionFlow.value != null
        GamePlatform.EPIC -> epicSessionFlow.value != null
        else -> false
    }

    /**
     * True while the connection a background job started on is still the one the app holds.
     *
     * Only Unlink moves the epoch, so a ticket refresh or a slow sync finishing late cannot make
     * another job's result look stale. What it does stop is the one thing that mattered: a job
     * that started before an unlink writing the deleted session, or that service's rows, back
     * after it.
     */
    private fun stillConnected(platform: GamePlatform, epoch: Int): Boolean =
        (connectionEpochs[platform] ?: 0) == epoch && isConnected(platform)

    fun setDestination(destination: AppDestination) {
        destinationFlow.value = destination
    }

    fun selectAllPlatforms() {
        selectedPlatformsFlow.value = emptySet()
    }

    fun togglePlatformFilter(platform: GamePlatform) {
        selectedPlatformsFlow.update { current ->
            if (platform in current) current - platform else current + platform
        }
    }

    fun selectSortOption(option: GameSortOption) {
        sortOptionFlow.value = option
    }

    /** One entry point for the library layout, so a new mode cannot miss the save. */
    fun setViewMode(mode: LibraryViewMode) {
        viewModeFlow.value = mode
        persistCurrentState()
    }

    fun setThemeMode(mode: ThemeMode) {
        themeModeFlow.value = mode
        persistCurrentState()
    }

    fun setDynamicColor(enabled: Boolean) {
        dynamicColorFlow.value = enabled
        persistCurrentState()
    }

    fun setSearchExpanded(expanded: Boolean) {
        isSearchExpandedFlow.value = expanded
        if (!expanded) {
            searchQueryFlow.value = ""
        }
    }

    fun onSearchQueryChange(query: String) {
        searchQueryFlow.value = query
    }

    fun dismissError() {
        errorMessageFlow.value = null
    }

    private suspend fun performEaSync(session: EaSession) {
        val epoch = connectionEpochs[GamePlatform.EA] ?: 0
        val existingFavorites = gamesFlow.value.filter { it.isFavorite }.map { it.id }.toSet()
        eaRepository.syncLibrary(session = session, existingFavorites = existingFavorites).fold(
            onSuccess = { eaGames ->
                if (!stillConnected(GamePlatform.EA, epoch)) {
                    isSyncingEaFlow.value = false
                    return@fold
                }
                gamesFlow.update { current ->
                    val others = current.filterNot { GamePlatform.EA in it.platforms }
                    others + eaGames
                }
                eaSessionFlow.value = session.copy(lastSyncedLabel = "Just now")
                eaDiagnosticsFlow.value = (eaRepository.lastSyncDiagnostics ?: "EA library read") +
                    ", games " + eaGames.size
                persistCurrentState()
                // Art is a page per game, so it lands after the games are on screen instead of
                // holding the sync for seconds. Cached slugs cost nothing on a re-sync.
                if (eaGames.isNotEmpty()) {
                    // Art runs on its own coroutine so nothing about it can hold the sync, the
                    // spinner or the library. Bulk first (one probe, then one call), page fetches
                    // only for what is still missing, each with its own short timeout.
                    val token = session.accessToken
                    val baseDiagnostics = eaDiagnosticsFlow.value ?: ""
                    // Say art is being looked at straight away, so the tap never shows only the
                    // old line while the probe is still running.
                    eaDiagnosticsFlow.value = baseDiagnostics + "; art: checking"
                    viewModelScope.launch {
                      try {
                        val artProbe = runCatching { eaRepository.findArtField(token) }
                            .getOrElse { error ->
                                EaRepository.ArtProbe(
                                    fieldName = null,
                                    note = "probe failed: " + (error.message ?: "unknown error"),
                                )
                            }
                        eaDiagnosticsFlow.value = baseDiagnostics + "; art: " + artProbe.note
                        val bulkArt = eaRepository.artByGameId(
                            eaRepository.fetchArt(token, artProbe),
                        )
                        if (bulkArt.isNotEmpty()) {
                            gamesFlow.update { current ->
                                current.map { game ->
                                    bulkArt[game.id]?.let { url -> game.copy(coverUrl = url) } ?: game
                                }
                            }
                            persistCurrentState()
                        }
                        // Steam's public store search by title, for whatever EA would not name.
                        // A hit is only taken when the returned name is close to ours.
                        val eaWithoutArt = gamesFlow.value
                            .filter { GamePlatform.EA in it.platforms }
                            .filter { it.id !in bulkArt && it.coverUrl.isNullOrBlank() }
                        val byTitle = mutableMapOf<String, String>()
                        val unmatched = mutableListOf<String>()
                        for (game in eaWithoutArt) {
                            val slug = eaRepository.slugFor(game.id)
                            val match = steamArtLookup.matchFor(game.title, slug)
                            if (match != null) {
                                byTitle[game.id] = match.url
                            } else {
                                unmatched += game.title + (slug?.let { " [" + it + "]" } ?: "")
                            }
                        }
                        if (byTitle.isNotEmpty()) {
                            gamesFlow.update { current ->
                                current.map { game ->
                                    byTitle[game.id]?.let { url -> game.copy(coverUrl = url) } ?: game
                                }
                            }
                            persistCurrentState()
                        }
                        // Name the first game's outcome and check its image URL, so a blank tile
                        // can be told apart from a URL that never loads.
                        val firstGame = eaWithoutArt.firstOrNull()
                        val firstUrl = firstGame?.let { byTitle[it.id] }
                        val firstCheck = firstUrl?.let { steamArtLookup.imageStatus(it) }
                        val firstNote = if (firstUrl == null && firstGame != null) {
                            steamArtLookup.diagnose(firstGame.title, eaRepository.slugFor(firstGame.id))
                        } else {
                            null
                        }
                        // What is actually on the rows now, so a blank tile can be told apart
                        // from a URL that never got written or one that never loads.
                        val eaRows = gamesFlow.value.filter { GamePlatform.EA in it.platforms }
                        val rowsWithCover = eaRows.count { !it.coverUrl.isNullOrBlank() }
                        val sample = eaRows.firstOrNull { !it.coverUrl.isNullOrBlank() }?.coverUrl
                        eaDiagnosticsFlow.value = (eaDiagnosticsFlow.value ?: "") +
                            "; art by title: " + byTitle.size + " of " + eaWithoutArt.size +
                            "; rows with cover " + rowsWithCover + "/" + eaRows.size +
                            (firstGame?.let { game ->
                                "; first: " + game.title + " -> " +
                                    (firstUrl ?: "no match") +
                                    (firstCheck?.let { " [" + it + "]" } ?: "") +
                                    (firstNote?.let { " (" + it + ")" } ?: "")
                            } ?: "") +
                            (sample?.let { "; sample " + it.takeLast(48) } ?: "") +
                            // Which games were left on the placeholder, by name, so a blank tile
                            // is a named finding instead of a mystery.
                            (if (unmatched.isEmpty()) {
                                ""
                            } else {
                                "; no match for " + unmatched.take(3).joinToString(", ") +
                                    (if (unmatched.size > 3) " +" + (unmatched.size - 3) else "")
                            })
                        val covers = eaRepository.coversFor(
                            gamesFlow.value.filter { GamePlatform.EA in it.platforms }
                                .filter { it.id !in bulkArt && it.id !in byTitle },
                        )
                        if (covers.isNotEmpty()) {
                            gamesFlow.update { current ->
                                current.map { game ->
                                    covers[game.id]?.let { url -> game.copy(coverUrl = url) } ?: game
                                }
                            }
                            persistCurrentState()
                        }
                      } catch (error: Throwable) {
                        eaDiagnosticsFlow.value = baseDiagnostics +
                            "; art failed: " + (error.message ?: "unknown error")
                      } finally {
                        // The indicator covers the art pass too: that is what made the sync feel
                        // long, so it ends when the art does, not when the library lands.
                        isSyncingEaFlow.value = false
                      }
                    }
                } else {
                    isSyncingEaFlow.value = false
                }
            },
            onFailure = { error ->
                isSyncingEaFlow.value = false
                eaDiagnosticsFlow.value = "EA library read failed: " + (error.message ?: "unknown error")
                if (error is EaSessionExpiredException) {
                    gamesFlow.update { current -> current.filterNot { GamePlatform.EA in it.platforms } }
                    eaSessionFlow.value = null
                    persistCurrentState()
                }
            },
        )
    }

    private suspend fun performGogSync(session: GogSession) {
        val epoch = connectionEpochs[GamePlatform.GOG] ?: 0
        val existingFavorites = gamesFlow.value.filter { it.isFavorite }.map { it.id }.toSet()
        
        val syncResult = gogRepository.syncGogLibrary(
            session = session,
            existingFavorites = existingFavorites,
        )

        syncResult.fold(
            onSuccess = { gogGames ->
                if (!stillConnected(GamePlatform.GOG, epoch)) return@fold
                gamesFlow.update { current ->
                    val otherGames = current.filterNot { GamePlatform.GOG in it.platforms }
                    otherGames + gogGames
                }
                // GOG does not expose a profile image to third-party apps: five of its own surfaces
                // were probed and none carries one. Nothing is attempted here any more, because a
                // failed avatar probe took the whole sync down with it. GOG keeps its initials.
                gogSessionFlow.value = session.copy(lastSyncedLabel = "Just now")
                gogDiagnosticsFlow.value = gogRepository.lastSyncDiagnostics ?: "" 
                persistCurrentState()
            },
            onFailure = { error ->
                if (error is GogSessionExpiredException) {
                    // The cookies no longer work, so the cached GOG rows are not trustworthy.
                    gamesFlow.update { current -> current.filterNot { GamePlatform.GOG in it.platforms } }
                    gogSessionFlow.value = null
                    persistCurrentState()
                }
                gogDiagnosticsFlow.value = gogRepository.lastSyncDiagnostics
                reportSyncFailure(GamePlatform.GOG, "Failed to sync GOG: ${error.message}")
            }
        )
        isSyncingGogFlow.value = false
    }

    fun openSteamLogin() {
        loginDiagnosticsFlow.update { it - GamePlatform.STEAM }
        errorMessageFlow.value = null
        showSteamLoginDialogFlow.value = true
    }

    fun dismissSteamLogin() {
        showSteamLoginDialogFlow.value = false
    }

    fun reportSteamLoginError(message: String) {
        showSteamLoginDialogFlow.value = false
        errorMessageFlow.value = message
    }

    /**
     * A sign-in view that could not finish. It closes the view it came from, because an error
     * posted to the screen behind an open dialog is invisible: that is what made Done look dead.
     */
    fun reportGogWebLoginError(message: String) {
        showGogWebLoginDialogFlow.value = false
        errorMessageFlow.value = message
    }

    fun recordLoginDiagnostic(platform: GamePlatform, line: String) {
        loginDiagnosticsFlow.update { state ->
            val recent = (state[platform].orEmpty().lines().filter { it.isNotBlank() } + line)
                .takeLast(12).joinToString("\n")
            state + (platform to recent)
        }
    }

    fun reportUbisoftLoginError(message: String) {
        dismissUbisoftLogin()
        errorMessageFlow.value = message
    }

    fun openUbisoftLogin() {
        loginDiagnosticsFlow.update { it - GamePlatform.UBISOFT }
        errorMessageFlow.value = null
        hostedLoginFlow.value = HostedLoginVisibility(ubisoft = true)
    }

    fun dismissUbisoftLogin() {
        hostedLoginFlow.update { it.copy(ubisoft = false) }
    }

    /** Ubisoft's page handed the session back: store it and read the library. */
    fun completeUbisoftWebLogin(session: UbisoftSession) {
        dismissUbisoftLogin()
        // The session is stored whether or not a sync is already running. It used to return early
        // here when one was, which threw away the login the page had just handed over: the sheet
        // closed, the card stayed unconnected, and the only way forward looked like pressing Sync.
        val stamped = session.copy(
            lastSyncedLabel = "Never",
            // Ubisoft's web login hands back the profile id but no picture. Its avatar address is
            // derived from the profile id, and that is what the card showed before.
            avatarUrl = session.avatarUrl?.takeIf { it.isNotBlank() }
                ?: UbisoftRepository.avatarUrlFor(session.profileId),
        )
        ubisoftSessionFlow.value = stamped
        persistCurrentState()
        viewModelScope.launch {
            // Let a sync that is already running finish, then read the library with this session,
            // so the library fills by itself the moment the sign-in completes.
            var waited = 0
            while (isSyncingUbisoftFlow.value && waited < 50) {
                kotlinx.coroutines.delay(200)
                waited += 1
            }
            isSyncingUbisoftFlow.value = true
            performUbisoftSync(stamped)
        }
    }

    /** His Epic client secret: sealed on the device, never shown again after saving. */
    fun saveEpicSecret(secret: String) {
        val value = secret.trim()
        if (value.isEmpty()) return
        epicCredentialStore.saveSecret(value)
        epicCredentialsSavedFlow.value = true
        showEpicCredentialsFlow.value = false
        errorMessageFlow.value = null
    }

    fun openEpicCredentials() {
        errorMessageFlow.value = null
        showEpicCredentialsFlow.value = true
    }

    fun dismissEpicCredentials() {
        showEpicCredentialsFlow.value = false
    }

    /** Connect on the Epic card: credentials first, then Epic's own sign-in page. */
    fun openEpicConnect() {
        if (epicCredentials() == null) openEpicCredentials() else openEpicLogin()
    }

    fun openEpicLogin() {
        if (epicCredentials() == null) {
            openEpicCredentials()
            return
        }
        loginDiagnosticsFlow.update { it - GamePlatform.EPIC }
        errorMessageFlow.value = null
        showEpicLoginFlow.value = true
    }

    fun dismissEpicLogin() {
        showEpicLoginFlow.value = false
    }

    /**
     * His secret, from the constant he fills in, or from the settings field when that is empty.
     * The client id is Epic's public launcher identifier and is part of the app.
     */
    fun epicCredentials(): EpicCredentials? {
        val secret = EPIC_BUILD_SECRET.trim()
            .ifEmpty { EPIC_CLIENT_SECRET.trim() }
            .ifEmpty { epicCredentialStore.loadSecret().orEmpty() }
        if (secret.isBlank()) return null
        return EpicCredentials(EpicCredentials.CLIENT_ID, secret)
    }

    /** The code Epic's page returned: redeem it with his credentials, then read the library. */
    fun completeEpicCode(code: String) {
        val credentials = epicCredentials() ?: return
        if (code.isBlank()) return
        viewModelScope.launch {
            isSyncingEpicFlow.value = true
            epicRepository.redeem(credentials, code).fold(
                onSuccess = { session ->
                    epicSessionFlow.value = session
                    persistCurrentState()
                    showEpicLoginFlow.value = false
                    performEpicSync(session)
                },
                onFailure = { error ->
                    isSyncingEpicFlow.value = false
                    val line = error.message ?: "Epic sign-in failed."
                    epicDiagnosticsFlow.value = epicRepository.lastDiagnostics
                    recordLoginDiagnostic(GamePlatform.EPIC, line)
                    errorMessageFlow.value = line
                },
            )
        }
    }

    private suspend fun performEpicSync(session: EpicSession) {
        val epicEpoch = connectionEpochs[GamePlatform.EPIC] ?: 0
        epicRepository.fetchLibrary(session).fold(
            onSuccess = { games ->
                if (!stillConnected(GamePlatform.EPIC, epicEpoch)) {
                    isSyncingEpicFlow.value = false
                    return@fold
                }
                gamesFlow.update { current ->
                    current.filterNot { GamePlatform.EPIC in it.platforms } + games
                }
                epicSessionFlow.value = session.copy(lastSyncedLabel = "Just now")
                epicDiagnosticsFlow.value = epicRepository.lastDiagnostics
                persistCurrentState()
            },
            onFailure = { error ->
                epicDiagnosticsFlow.value = epicRepository.lastDiagnostics
                reportSyncFailure(GamePlatform.EPIC, error.message ?: "Epic library could not be read.")
            },
        )
        isSyncingEpicFlow.value = false
    }

    fun openGogWebLogin() {
        showGogLoginDialogFlow.value = false
        showGogWebLoginDialogFlow.value = true
    }

    fun dismissGogWebLogin() {
        showGogWebLoginDialogFlow.value = false
    }

    fun openEaLogin() {
        loginDiagnosticsFlow.update { it - GamePlatform.EA }
        errorMessageFlow.value = null
        hostedLoginFlow.value = HostedLoginVisibility(ea = true)
    }

    fun dismissEaLogin() {
        hostedLoginFlow.update { it.copy(ea = false) }
    }

    /**
     * What EA's own page left behind, handed over by the browser view.
     *
     * This is the whole EA experiment: take whatever the page kept, ask EA's gateway whether the
     * token is worth anything, and put the answer on the card. Nothing is read from EA's library
     * on the strength of a guess, and nothing here pretends EA works before EA says it does.
     */
    fun completeEaEvidence(url: String, storageJson: String, cookies: String) {
        viewModelScope.launch {
            val fromUrl = EaTokenProbe.tokenFromUrl(url)
            val fromStorage = EaTokenProbe.tokensFromStorage(storageJson)
            val token = fromUrl ?: fromStorage.entries.firstOrNull()?.value
            val source = when {
                fromUrl != null -> "the address"
                fromStorage.isNotEmpty() -> "page storage"
                else -> null
            }
            val cookiesSeen = EaTokenProbe.cookieNames(cookies)
            val seenLine = EaTokenProbe.describe(url, fromStorage.size, source) +
                ", cookies " + cookiesSeen.size +
                (if (cookiesSeen.isEmpty()) "" else " (" + cookiesSeen.joinToString(",") + ")")
            if (token.isNullOrBlank()) {
                eaDiagnosticsFlow.value = seenLine
                hostedLoginFlow.update { it.copy(eaStatus = "EA did not return a session. Finish signing in and try again.") }
                return@launch
            }
            // Identity answers the same question the probe did, so it is one call, not two.
            val identityResult = eaRepository.fetchIdentity(token)
            val identity = identityResult.getOrNull()
            if (!hostedLoginFlow.value.ea) return@launch
            eaDiagnosticsFlow.value = seenLine + " - " + if (identity != null) {
                "EA accepted the token"
            } else {
                "EA refused the token: " + (identityResult.exceptionOrNull()?.message ?: "no player")
            }
            if (identity == null) {
                hostedLoginFlow.update { it.copy(eaStatus = "EA did not accept this session. Please sign in again.") }
            } else {
                val session = EaSession(
                    accessToken = token,
                    pid = identity?.pid.orEmpty(),
                    personaId = identity?.personaId.orEmpty(),
                    displayName = identity?.eaId,
                    avatarUrl = identity?.avatarUrl,
                    lastSyncedLabel = "Never",
                )
                eaSessionFlow.value = session
                persistCurrentState()
                dismissEaLogin()
                performEaSync(session)
            }
        }
    }

    /**
     * GOG's own login page, opened directly. He asked for the page, not a form in front of it, so
     * tapping Connect on the GOG card goes straight there.
     */
    fun openGogLogin() {
        gogLoginStatusFlow.value = null
        loginDiagnosticsFlow.update { it - GamePlatform.GOG }
        errorMessageFlow.value = null
        showGogLoginDialogFlow.value = false
        showGogWebLoginDialogFlow.value = true
    }

    fun dismissGogLogin() {
        showGogLoginDialogFlow.value = false
    }

    /**
     * GOG sign-in from the app's own sheet: the same form request the GOG login page makes, so the
     * browser view and its Cloudflare challenge are out of the way. A successful sign-in yields the
     * session cookies, which is exactly what the rest of the GOG code already uses.
     */
    fun completeGogPasswordLogin(email: String, password: String) {
        if (isSyncingGogFlow.value) return
        viewModelScope.launch {
            isSyncingGogFlow.value = true
            errorMessageFlow.value = null
            gogPasswordLogin.signIn(email, password).fold(
                onSuccess = { cookies ->
                    isSyncingGogFlow.value = false
                    completeGogLogin(cookies)
                },
                onFailure = { throwable ->
                    errorMessageFlow.value = throwable.message ?: "GOG sign-in failed."
                    isSyncingGogFlow.value = false
                },
            )
        }
    }

    /**
     * A session he copied out of his own browser: accept the bare gog-al value as well as a full
     * cookie string, so a single paste is enough.
     */
    fun completeGogCookieLogin(pasted: String) {
        val trimmed = pasted.trim()
        if (trimmed.isEmpty()) return
        val cookie = when {
            trimmed.contains("gog-al=") -> trimmed
            trimmed.contains("=") -> trimmed
            else -> "gog-al=" + trimmed
        }
        completeGogLogin(cookie)
    }

    fun completeGogWebSession(cookies: String) {
        if (!showGogWebLoginDialogFlow.value || verifyingGogLogin) return
        verifyingGogLogin = true
        viewModelScope.launch {
            try {
                val account = gogRepository.fetchAccount(cookies).getOrNull()
                if (!showGogWebLoginDialogFlow.value) return@launch
                if (account == null) {
                    gogLoginStatusFlow.value = "GOG did not verify this session. Tap Cancel and try again."
                    return@launch
                }
                val session = GogSession(
                    accountId = account.userId, username = account.username,
                    cookies = cookies, lastSyncedLabel = "Never",
                )
                gogSessionFlow.value = session
                showGogWebLoginDialogFlow.value = false
                persistCurrentState()
                isSyncingGogFlow.value = true
                performGogSync(session)
            } finally {
                verifyingGogLogin = false
            }
        }
    }

    fun completeGogLogin(cookies: String) {
        showGogLoginDialogFlow.value = false
        // Done is tapped inside the GOG web view, which covers the whole screen. Leaving it open
        // means the sign-in runs behind it and the button looks dead, whether it worked or not.
        showGogWebLoginDialogFlow.value = false
        if (isSyncingGogFlow.value) return

        viewModelScope.launch {
            isSyncingGogFlow.value = true
            errorMessageFlow.value = null
            gogRepository.fetchAccount(cookies).fold(
                onSuccess = { account ->
                    val session = GogSession(
                        accountId = account.userId,
                        username = account.username,
                        cookies = cookies,
                        lastSyncedLabel = "Never",
                    )
                    gogSessionFlow.value = session
                    persistCurrentState()
                    performGogSync(session)
                },
                onFailure = { throwable ->
                    errorMessageFlow.value = throwable.message ?: "GOG sign-in failed."
                    isSyncingGogFlow.value = false
                },
            )
        }
    }

    fun completeSteamLogin(loginResult: SteamLoginResult) {
        showSteamLoginDialogFlow.value = false
        if (isSyncingSteamFlow.value) return

        viewModelScope.launch {
            isSyncingSteamFlow.value = true
            errorMessageFlow.value = null

            val existingApiKey = steamSessionFlow.value?.apiKey
            val resolvedResult = steamRepository.completeSteamLogin(
                if (loginResult.apiKey.isNullOrBlank() && !existingApiKey.isNullOrBlank()) {
                    loginResult.copy(apiKey = existingApiKey)
                } else {
                    loginResult
                },
            )

            resolvedResult.fold(
                onSuccess = { session ->
                    steamSessionFlow.value = session
                    persistCurrentState()
                    performSteamSync(session)
                },
                onFailure = { throwable ->
                    errorMessageFlow.value = throwable.message ?: "Steam sign-in failed."
                    isSyncingSteamFlow.value = false
                },
            )
        }
    }

    fun updateSteamApiKey(apiKey: String) {
        val current = steamSessionFlow.value ?: return
        val updated = current.copy(apiKey = apiKey.trim().takeIf { it.isNotEmpty() })
        steamSessionFlow.value = updated
        persistCurrentState()
        syncAllConnected()
    }

    fun syncPlatform(platform: GamePlatform) {
        quietLaunchSync = false
        syncPlatformInternal(platform)
    }

    private fun syncPlatformInternal(platform: GamePlatform) {
        if (platform == GamePlatform.STEAM) {
            val session = steamSessionFlow.value ?: return
            if (isSyncingSteamFlow.value) return
            viewModelScope.launch {
                isSyncingSteamFlow.value = true
                errorMessageFlow.value = null
                performSteamSync(session)
            }
        } else if (platform == GamePlatform.UBISOFT) {
            val session = ubisoftSessionFlow.value
            if (isSyncingUbisoftFlow.value) return
            if (session == null) {
                openUbisoftLogin()
                return
            }
            viewModelScope.launch {
                isSyncingUbisoftFlow.value = true
                errorMessageFlow.value = null
                performUbisoftSync(session)
            }
        } else if (platform == GamePlatform.EA) {
            val session = eaSessionFlow.value
            if (isSyncingEaFlow.value) return
            if (session == null) {
                openEaLogin()
                return
            }
            viewModelScope.launch {
                isSyncingEaFlow.value = true
                errorMessageFlow.value = null
                performEaSync(session)
            }
        } else if (platform == GamePlatform.EPIC) {
            val session = epicSessionFlow.value
            if (isSyncingEpicFlow.value) return
            if (session == null) {
                openEpicConnect()
                return
            }
            viewModelScope.launch {
                isSyncingEpicFlow.value = true
                errorMessageFlow.value = null
                performEpicSync(session)
            }
        } else if (platform == GamePlatform.GOG) {
            val session = gogSessionFlow.value
            if (isSyncingGogFlow.value) return
            if (session == null) {
                openGogLogin()
                return
            }
            viewModelScope.launch {
                isSyncingGogFlow.value = true
                errorMessageFlow.value = null
                performGogSync(session)
            }
        }
    }

    private suspend fun performUbisoftSync(session: UbisoftSession) {
        val epoch = connectionEpochs[GamePlatform.UBISOFT] ?: 0
        val existingFavorites = gamesFlow.value.filter { it.isFavorite }.map { it.id }.toSet()
        ubisoftRepository.syncLibrary(session = session, existingFavorites = existingFavorites).fold(
            onSuccess = { ubiGames ->
                if (!stillConnected(GamePlatform.UBISOFT, epoch)) return@fold
                gamesFlow.update { current ->
                    current.filterNot { GamePlatform.UBISOFT in it.platforms } + ubiGames
                }
                ubisoftSessionFlow.value = session.copy(lastSyncedLabel = "Just now")
                ubisoftDiagnosticsFlow.value = ubisoftRepository.lastSyncDiagnostics
                persistCurrentState()
                // Proof that the count survives the write: read the saved state back, not the
                // in-memory copy, and say what the row carries and which field the card reads.
                val savedRow = runCatching {
                    sessionStorage.load().games.firstOrNull { GamePlatform.UBISOFT in it.platforms }
                }.getOrNull()
                val savedWithCount = runCatching {
                    sessionStorage.load().games
                        .filter { GamePlatform.UBISOFT in it.platforms }
                        .filter { it.unlockedAchievementsOverride != null }
                }.getOrNull().orEmpty()
                ubisoftDiagnosticsFlow.value = (ubisoftDiagnosticsFlow.value ?: "") +
                    "; saved rows with a count: " + savedWithCount.size +
                    (savedWithCount.firstOrNull()?.let { row ->
                        " (" + row.title + " = " + row.unlockedAchievementsOverride +
                            ", platform " + row.platforms.joinToString(",") + ")"
                    } ?: "") +
                    "; card reads unlockedAchievementsOverride, first row " +
                    (savedRow?.let { row ->
                        row.title + " = " + (row.unlockedAchievementsOverride ?: "none")
                    } ?: "absent")
                // Ubisoft's own payload names no art, so covers come from Steam by title with the
                // same guard and the same threshold EA uses. Its own coroutine: a cover that will
                // not resolve can never fail the sync.
                val ubiBase = ubisoftDiagnosticsFlow.value ?: ""
                viewModelScope.launch {
                    try {
                        val missing = gamesFlow.value
                            .filter { GamePlatform.UBISOFT in it.platforms }
                            .filter { it.coverUrl.isNullOrBlank() }
                            // A test server or beta client is not a game: no store page exists,
                            // so counting it as an unmatched title only looks like a failure.
                            .filterNot { SteamArtLookup.looksLikeTestBuild(it.title) }
                        if (missing.isEmpty()) return@launch
                        val found = mutableMapOf<String, String>()
                        val unmatched = mutableListOf<String>()
                        for (game in missing) {
                            val match = steamArtLookup.matchFor(game.title)
                            if (match != null) {
                                found[game.id] = match.url
                            } else {
                                unmatched += game.title
                            }
                        }
                        if (found.isNotEmpty()) {
                            gamesFlow.update { current ->
                                current.map { game ->
                                    found[game.id]?.let { url -> game.copy(coverUrl = url) } ?: game
                                }
                            }
                            persistCurrentState()
                        }
                        ubisoftDiagnosticsFlow.value = ubiBase +
                            "; art by title: " + found.size + " of " + missing.size +
                            (if (unmatched.isEmpty()) {
                                ""
                            } else {
                                "; no match for " + unmatched.take(3).joinToString(", ") +
                                    (if (unmatched.size > 3) " +" + (unmatched.size - 3) else "")
                            })
                    } catch (error: Throwable) {
                        ubisoftDiagnosticsFlow.value = ubiBase +
                            "; art failed: " + (error.message ?: "unknown error")
                    }
                }
            },
            onFailure = { error ->
                if (error is UbisoftSessionExpiredException) {
                    gamesFlow.update { current -> current.filterNot { GamePlatform.UBISOFT in it.platforms } }
                    ubisoftSessionFlow.value = null
                    persistCurrentState()
                }
                ubisoftDiagnosticsFlow.value = ubisoftRepository.lastSyncDiagnostics
                reportSyncFailure(
                    GamePlatform.UBISOFT,
                    "Failed to sync Ubisoft: " + (error.message ?: "unknown error"),
                )
            },
        )
        isSyncingUbisoftFlow.value = false
    }

    fun syncAllConnected() {
        // Anything the user asked for may still surface its failure in the banner.
        quietLaunchSync = false
        syncAllConnectedInternal()
    }

    private fun syncAllConnectedInternal() {
        val steam = steamSessionFlow.value
        val gog = gogSessionFlow.value
        
        if (steam != null) syncPlatformInternal(GamePlatform.STEAM)
        if (gog != null) syncPlatformInternal(GamePlatform.GOG)
        if (ubisoftSessionFlow.value != null) syncPlatformInternal(GamePlatform.UBISOFT)
    }

    private suspend fun performSteamSync(session: SteamSession) {
        val epoch = connectionEpochs[GamePlatform.STEAM] ?: 0
        val existingFavorites = gamesFlow.value.filter { it.isFavorite }.map { it.id }.toSet()
        val existingDetails = gamesFlow.value
            .filter { it.achievementsLoaded }
            .associateBy { it.id }

        val syncResult = steamRepository.syncSteamLibrary(
            session = session,
            existingFavorites = existingFavorites,
        )

        syncResult.fold(
            onSuccess = { fetchedGames ->
                if (!stillConnected(GamePlatform.STEAM, epoch)) return@fold
                val mergedGames = fetchedGames.map { game ->
                    val cached = existingDetails[game.id]
                    if (cached != null &&
                        cached.unlockedAchievementsCount == game.unlockedAchievementsCount &&
                        cached.totalAchievementsCount == game.totalAchievementsCount
                    ) {
                        game.copy(
                            achievements = cached.achievements,
                            achievementsLoaded = true,
                            genres = cached.genres,
                            releaseYear = cached.releaseYear,
                        )
                    } else {
                        game
                    }
                }
                // Replace only this platform's games. Assigning the whole list here used to
                // drop every other platform's games on each Steam sync.
                gamesFlow.update { current ->
                    current.filterNot { GamePlatform.STEAM in it.platforms } + mergedGames
                }
                steamSessionFlow.value = session.copy(lastSyncedLabel = "Just now")
                persistCurrentState()
            },
            onFailure = { throwable ->
                reportSyncFailure(
                    GamePlatform.STEAM,
                    throwable.message ?: "Failed to sync Steam library.",
                )
            },
        )
        isSyncingSteamFlow.value = false
    }

    /**
     * Unlink: everything stored for that login goes with it, not only the session object.
     *
     * The session (token or ticket, and the account identity it carried), the service's cached
     * library rows and its last diagnostics are dropped, the saved state is rewritten without
     * them, and the browser cookie jar is cleared for the service's own hosts. Nothing is kept
     * for offline display: rows are only ever shown behind a live session, so a signed-out card
     * with a stale library on it would be exactly the bug this prevents. After this the only way
     * back in is the provider's own sign-in page.
     */
    fun disconnectPlatform(platform: GamePlatform) {
        when (platform) {
            GamePlatform.STEAM -> {
                steamSessionFlow.value = null
                steamDiagnosticsFlow.value = null
                gamesFlow.update { current -> current.filterNot { GamePlatform.STEAM in it.platforms } }
            }
            GamePlatform.UBISOFT -> {
                ubisoftSessionFlow.value = null
                ubisoftDiagnosticsFlow.value = null
                gamesFlow.update { current -> current.filterNot { GamePlatform.UBISOFT in it.platforms } }
            }
            GamePlatform.GOG -> {
                // Clearing the session alone would leave the old rows on screen and the card
                // still saying connected, which is what "Unlink does nothing" looked like.
                gogSessionFlow.value = null
                gogDiagnosticsFlow.value = null
                gogLoginStatusFlow.value = null
                gamesFlow.update { current -> current.filterNot { GamePlatform.GOG in it.platforms } }
            }
            GamePlatform.EA -> {
                eaSessionFlow.value = null
                eaDiagnosticsFlow.value = null
                gamesFlow.update { current -> current.filterNot { GamePlatform.EA in it.platforms } }
            }
            GamePlatform.EPIC -> {
                epicSessionFlow.value = null
                epicDiagnosticsFlow.value = null
                gamesFlow.update { current -> current.filterNot { GamePlatform.EPIC in it.platforms } }
                // His own credentials are a credential for that service too, so they go with it.
                epicCredentialStore.clear()
                epicCredentialsSavedFlow.value = false
            }
            else -> return
        }
        // Anything already in flight for this service is stale from here on.
        connectionEpochs[platform] = (connectionEpochs[platform] ?: 0) + 1
        // The cookie jar entry is a credential too: without this, a stale session cookie can make
        // the next sign-in land already signed in.
        sessionStorage.clearServiceCredentials(platform)
        loginDiagnosticsFlow.update { it - platform }
        selectedGameIdFlow.value = null
        selectedPlatformsFlow.update { it - platform }
        errorMessageFlow.value = null
        persistCurrentState()
    }

    fun openGameDetail(gameId: String) {
        selectedGameIdFlow.value = gameId
        val game = gamesFlow.value.find { it.id == gameId } ?: return

        // GOG's rows come from the profile page the site serves for one game, so they are asked
        // for when the sheet opens rather than for the whole library at sync time.
        if (GamePlatform.GOG in game.platforms) {
            val gogSession = gogSessionFlow.value ?: return
            if (game.achievementsLoaded || game.isAchievementsLoading) return
            val productId = game.id.removePrefix("gog-").toLongOrNull() ?: return
            viewModelScope.launch { loadGogAchievements(gameId, productId, gogSession) }
            return
        }

        val session = steamSessionFlow.value ?: return
        val appId = game.steamAppId ?: return

        if (game.achievementsLoaded || game.isAchievementsLoading) return

        viewModelScope.launch {
            gamesFlow.update { list ->
                list.map {
                    if (it.id == gameId) it.copy(isAchievementsLoading = true) else it
                }
            }

            val enrichmentResult = steamRepository.fetchGameDetailEnrichment(
                session = session,
                appId = appId,
                // The unlocked count from the progress summary is the one number we trust;
                // the detail fetch cross-checks the per-row state against it.
                expectedUnlockedCount = game.unlockedAchievementsOverride
                    ?.takeIf { (game.totalAchievementsOverride ?: 0) > 0 },
            )

            enrichmentResult.fold(
                onSuccess = { enrichment ->
                    gamesFlow.update { list ->
                        list.map { item ->
                            if (item.id == gameId) {
                                val enrichedTotal = enrichment.achievements.size
                                val enrichedUnlocked = enrichment.achievements.count { it.unlocked }
                                item.copy(
                                    achievements = enrichment.achievements,
                                    unlockedAchievementsOverride = if (enrichedTotal > 0) {
                                        maxOf(enrichedUnlocked, item.unlockedAchievementsOverride ?: 0)
                                    } else {
                                        item.unlockedAchievementsOverride ?: 0
                                    },
                                    totalAchievementsOverride = if (enrichedTotal > 0) {
                                        enrichedTotal
                                    } else {
                                        item.totalAchievementsOverride ?: 0
                                    },
                                    genres = enrichment.genres.ifEmpty { item.genres },
                                    releaseYear = enrichment.releaseYear ?: item.releaseYear,
                                    isAchievementsLoading = false,
                                    achievementsLoaded = true,
                                    achievementStateDebug = enrichment.achievementStateDebug,
                                )
                            } else {
                                item
                            }
                        }
                    }
                    persistCurrentState()
                },
                onFailure = {
                    gamesFlow.update { list ->
                        list.map { item ->
                            if (item.id == gameId) {
                                // Keep achievementsLoaded false so opening the sheet again retries.
                                // It used to be set true on failure, which cached an empty
                                // achievement list for the rest of the session.
                                item.copy(isAchievementsLoading = false, achievementsLoaded = false)
                            } else {
                                item
                            }
                        }
                    }
                },
            )
        }
    }

    /**
     * Fills one GOG game's achievement rows from the profile page, which is where the site itself
     * gets them. The card keeps GOG's own percentage until this arrives.
     */
    private suspend fun loadGogAchievements(gameId: String, productId: Long, session: GogSession) {
        gamesFlow.update { list ->
            list.map { if (it.id == gameId) it.copy(isAchievementsLoading = true) else it }
        }

        gogRepository.fetchGameAchievements(session, productId).fold(
            onSuccess = { page ->
                val unlocked = page.achievements.count { it.unlocked }
                gamesFlow.update { list ->
                    list.map { item ->
                        if (item.id != gameId) return@map item
                        val hasRows = page.achievements.isNotEmpty()
                        item.copy(
                            achievements = page.achievements,
                            unlockedAchievementsOverride = if (hasRows) unlocked else item.unlockedAchievementsOverride,
                            totalAchievementsOverride = if (hasRows) page.achievements.size else item.totalAchievementsOverride,
                            isAchievementsLoading = false,
                            // Keep it false when the page carried no rows, so opening the sheet
                            // again retries instead of caching an empty list for the session.
                            achievementsLoaded = hasRows,
                            achievementStateDebug = page.note.ifBlank {
                                if (hasRows) "" else "no rows on the profile page"
                            }.ifBlank { null },
                        )
                    }
                }
                persistCurrentState()
            },
            onFailure = { error ->
                gamesFlow.update { list ->
                    list.map { item ->
                        if (item.id == gameId) {
                            item.copy(
                                isAchievementsLoading = false,
                                achievementsLoaded = false,
                                achievementStateDebug = error.message ?: "request failed",
                            )
                        } else {
                            item
                        }
                    }
                }
                if (error is GogSessionExpiredException) {
                    errorMessageFlow.value = error.message
                }
            },
        )
    }

    fun closeGameDetail() {
        selectedGameIdFlow.value = null
    }


    /**
     * Called by the UI when a cover image fails to load. Newer Steam apps have no asset at
     * the legacy CDN path at all, so the only way to get their art is to ask the store API
     * for the current URL. Done once per app, and cached in the saved state afterwards.
     */
    fun onCoverLoadFailed(gameId: String) {
        val game = gamesFlow.value.find { it.id == gameId } ?: return
        val appId = game.steamAppId ?: return
        if (game.coverResolved || appId in coverResolutionTried) return
        if (!coverResolutionInFlight.add(appId)) return
        coverResolutionTried.add(appId)
        viewModelScope.launch {
            val resolved = steamRepository.resolveCoverUrl(appId)
            coverResolutionInFlight.remove(appId)
            if (resolved == null) {
                // Do not cache a failure as resolved: the card keeps its placeholder for
                // this session and the lookup is retried on the next launch.
                return@launch
            }
            gamesFlow.update { list ->
                list.map { item ->
                    if (item.id == gameId) {
                        item.copy(coverUrl = resolved, coverResolved = true)
                    } else {
                        item
                    }
                }
            }
            persistCurrentState()
        }
    }

    fun toggleFavorite(gameId: String) {
        gamesFlow.update { games ->
            games.map { game ->
                if (game.id == gameId) game.copy(isFavorite = !game.isFavorite) else game
            }
        }
        persistCurrentState()
    }
}
