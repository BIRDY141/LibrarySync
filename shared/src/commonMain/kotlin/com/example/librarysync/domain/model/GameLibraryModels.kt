package com.example.librarysync.domain.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlin.math.roundToInt

@Serializable
enum class GamePlatform(
    val id: String,
    val displayName: String,
    val shortName: String,
    val isSupported: Boolean,
) {
    STEAM(
        id = "steam",
        displayName = "Steam",
        shortName = "Steam",
        isSupported = true,
    ),
    GOG(
        id = "gog",
        displayName = "GOG Galaxy",
        shortName = "GOG",
        isSupported = true,
    ),
    EPIC(
        id = "epic",
        displayName = "Epic Games",
        shortName = "Epic",
        // Real, with his own application credentials: the app ships none of Epic's.
        isSupported = true,
    ),
    EA(
        id = "ea",
        displayName = "EA App",
        shortName = "EA",
        // An experiment, and the only EA route that ships no secret: sign in on EA's own page in
        // the app's browser view, because EA has no endpoint that takes an email and a password
        // and refuses every token request without their client identity. The card reports what
        // EA's page actually left behind, and no library is read on a guess.
        isSupported = true,
    ),
    UBISOFT(
        id = "ubisoft",
        displayName = "Ubisoft Connect",
        shortName = "Ubisoft",
        isSupported = true,
    );

    companion object {
        val supported: List<GamePlatform>
            get() = entries.filter { it.isSupported }
    }
}

@Serializable
data class Achievement(
    val id: String,
    val title: String,
    val description: String,
    val unlocked: Boolean,
    val unlockedKnown: Boolean = true,
    val unlockedAtLabel: String? = null,
    val rarityPercent: Float = 0f,
    val iconUrl: String? = null,
) {
    val isRare: Boolean get() = rarityPercent in 0.01f..15f
}

/** Finds the app id inside any Steam art URL (header, capsule, library). */
private val STEAM_ART_URL = Regex("/steam/apps/(\\d+)/")

@Serializable
data class Game(
    val id: String,
    val title: String,
    val platforms: List<GamePlatform>,
    val playtimeMinutes: Int,
    val recentPlaytimeMinutes: Int = 0,
    // False when the platform does not report playtime at all (GOG), so the UI can say so
    // instead of showing a confident "0m".
    val playtimeKnown: Boolean = true,
    // False when the service reports no "recent" window at all (GOG), so the detail sheet does
    // not show a confident "0m recent".
    val recentPlaytimeKnown: Boolean = true,
    val lastPlayedLabel: String,
    val lastPlayedEpochOrder: Long,
    val steamAppId: Int? = null,
    val genres: List<String> = emptyList(),
    val releaseYear: Int? = null,
    val achievements: List<Achievement> = emptyList(),
    val unlockedAchievementsOverride: Int? = null,
    val totalAchievementsOverride: Int? = null,
    // A service that reports how much of a game's achievements are unlocked but never how many
    // exist (GOG). Its own percentage, not a count worked out from one.
    val achievementPercentOverride: Int? = null,
    val isAchievementsLoading: Boolean = false,
    val achievementsLoaded: Boolean = false,
    // What each achievement route answered, shown while the per-row state is unknown.
    val achievementStateDebug: String? = null,
    val coverUrl: String? = null,
    val coverResolved: Boolean = false,
    val iconUrl: String? = null,
    val isFavorite: Boolean = false,
) {
    val unlockedAchievementsCount: Int
        get() = if (achievements.isNotEmpty()) {
            maxOf(achievements.count { it.unlocked }, unlockedAchievementsOverride ?: 0)
        } else {
            unlockedAchievementsOverride ?: 0
        }

    val totalAchievementsCount: Int
        get() = if (achievements.isNotEmpty()) {
            maxOf(achievements.size, totalAchievementsOverride ?: 0)
        } else {
            totalAchievementsOverride ?: 0
        }

    val achievementProgress: Float
        get() = when {
            totalAchievementsCount > 0 ->
                (unlockedAchievementsCount.toFloat() / totalAchievementsCount.toFloat())
                    .coerceIn(0f, 1f)
            achievementPercentOverride != null ->
                (achievementPercentOverride.toFloat() / 100f).coerceIn(0f, 1f)
            else -> 0f
        }

    val achievementPercentInt: Int
        get() = if (totalAchievementsCount > 0) {
            (achievementProgress * 100f).roundToInt()
        } else {
            achievementPercentOverride ?: 0
        }

    /** True when the only achievement figure is a percentage: no counts, no rows. */
    val hasAchievementPercentOnly: Boolean
        get() = totalAchievementsCount == 0 && achievementPercentOverride != null

    /** True when there is any achievement figure worth drawing a bar from. */
    val hasAchievementFigure: Boolean
        get() = totalAchievementsCount > 0 ||
            (unlockedAchievementsOverride != null && totalAchievementsCount == 0) ||
            achievementPercentOverride != null

    val isPerfected: Boolean
        get() = totalAchievementsCount > 0 && unlockedAchievementsCount == totalAchievementsCount

    /**
     * The portrait art for a game, where the service publishes one. Steam ships a 600x900 library
     * capsule; a service without a portrait asset returns null and the caller crops the wide art.
     */
    val portraitArtUrl: String?
        get() {
            // A Steam row knows its app id. A Ubisoft or EA row whose art was matched from Steam
            // carries the header URL, which names the same app, so the portrait capsule exists
            // for it too.
            val appId = steamAppId ?: STEAM_ART_URL.find(coverUrl.orEmpty())?.groupValues?.get(1)?.toIntOrNull()
            if (appId != null) {
                return "https://cdn.cloudflare.steamstatic.com/steam/apps/$appId/library_600x900.jpg"
            }
            return null
        }

    /**
     * The wide art for a game: the shape a half-width card needs. Steam's header and GOG's
     * product card are both wide; anything else falls back to whatever cover the row carries.
     */
    val wideArtUrl: String?
        get() {
            val appId = steamAppId
            if (appId != null) {
                return "https://cdn.cloudflare.steamstatic.com/steam/apps/$appId/header.jpg"
            }
            return coverUrl
        }

    val formattedPlaytime: String
        get() = if (playtimeKnown) formatMinutes(playtimeMinutes) else "\u2014"

    val formattedRecentPlaytime: String
        get() = if (recentPlaytimeMinutes <= 0) "0m" else formatMinutes(recentPlaytimeMinutes)
}

@Serializable
data class SteamSession(
    val steamId64: String,
    val personaName: String,
    val avatarUrl: String? = null,
    val accessToken: String? = null,
    val apiKey: String? = null,
    val communityCookies: String? = null,
    val lastSyncedLabel: String? = null,
)

@Serializable
data class GogSession(
    val accountId: String,
    val username: String,
    val avatarUrl: String? = null,
    val accessToken: String? = null,
    val refreshToken: String? = null,
    // The gog.com web session cookies from the in-app sign-in. GOG has no OAuth client for
    // third-party apps, so this session is what authorizes the library calls.
    val cookies: String? = null,
    val lastSyncedLabel: String? = null,
)

/**
 * What the EA experiment managed to keep. It is deliberately small: a token if the page handed one
 * over, and the identity EA reported for it. No library, no playtime, no achievements until EA
 * lets an outside app read them.
 */
@Serializable
data class EaSession(
    val accessToken: String = "",
    val pid: String = "",
    val personaId: String = "",
    val displayName: String? = null,
    val avatarUrl: String? = null,
    val lastSyncedLabel: String? = null,
)

/**
 * An Epic session, made with his own application credentials. No Epic identifier is kept here
 * beyond the account the session belongs to.
 */
@Serializable
data class EpicSession(
    val accountId: String,
    val displayName: String? = null,
    val accessToken: String = "",
    val refreshToken: String? = null,
    val lastSyncedLabel: String? = null,
)

@Serializable
data class UbisoftSession(
    val userId: String,
    val profileId: String,
    val nameOnPlatform: String,
    val ticket: String,
    val sessionId: String = "",
    val rememberMeTicket: String? = null,
    val avatarUrl: String? = null,
    val lastSyncedLabel: String? = null,
)


data class SteamLoginResult(
    val steamId64: String,
    val accountName: String? = null,
    val openIdParams: Map<String, String> = emptyMap(),
    val accessToken: String? = null,
    val communityCookies: String? = null,
    val apiKey: String? = null,
)

fun formatMinutes(totalMinutes: Int): String {
    if (totalMinutes <= 0) return "0m"
    val hours = totalMinutes / 60
    val mins = totalMinutes % 60
    return when {
        hours >= 100 -> "${hours}h"
        hours > 0 && mins >= 6 -> {
            val tenths = ((totalMinutes % 60) * 10) / 60
            if (tenths == 0) "${hours}h" else "${hours}.${tenths}h"
        }
        hours > 0 -> "${hours}h"
        else -> "${mins}m"
    }
}

fun formatRelativeEpochSeconds(epochSeconds: Long, nowEpochSeconds: Long): String {
    if (epochSeconds <= 0L) return "Never played"
    val diffSeconds = (nowEpochSeconds - epochSeconds).coerceAtLeast(0L)
    val days = diffSeconds / 86_400L
    return when {
        days == 0L -> "Today"
        days == 1L -> "Yesterday"
        days < 7L -> "$days days ago"
        days < 14L -> "1 week ago"
        days < 30L -> "${days / 7L} weeks ago"
        days < 60L -> "Last month"
        days < 365L -> "${days / 30L} months ago"
        else -> {
            val years = days / 365L
            if (years == 1L) "1 year ago" else "$years years ago"
        }
    }
}

enum class GameSortOption(val label: String) {
    RECENTLY_PLAYED("Recently Played"),
    MOST_PLAYED("Most Playtime"),
    ACHIEVEMENT_PROGRESS("Achievements %"),
    TITLE_AZ("Title (A-Z)"),
}

@Serializable
enum class LibraryViewMode(val label: String, val description: String) {
    // The saved value from older builds is still "CARDS", and it is the same layout.
    @SerialName("CARDS") STANDARD("Standard", "One full-width card per game"),
    COMPACT("Compact", "Dense rows, one game per line"),
    GRID("Grid", "Two portrait cards per row"),
}

enum class AppDestination {
    LIBRARY,
    SETTINGS,
}

data class PlatformConnection(
    val platform: GamePlatform,
    val isConnected: Boolean,
    val accountHandle: String? = null,
    val accountId: String? = null,
    val avatarUrl: String? = null,
    val lastSyncedLabel: String? = null,
    val isSyncing: Boolean = false,
    // Shown under the card while a platform's fetch is worth explaining (GOG).
    val diagnostics: String? = null,
)
