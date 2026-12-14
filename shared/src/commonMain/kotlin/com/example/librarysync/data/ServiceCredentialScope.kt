package com.example.librarysync.data

import com.example.librarysync.domain.model.GamePlatform

/**
 * The hosts each service's own sign-in leaves cookies on.
 *
 * Unlink expires every cookie the app's jar holds for these hosts, so the next attempt is a real
 * sign-in on the provider's page instead of a session picked up from the old one.
 *
 * The bare registrable domain is listed on purpose. A cookie set on `.gog.com` is also sent to
 * `gog.com`, so reading the bare host is the only way to see a domain cookie and expire it.
 */
fun serviceCookieHosts(platform: GamePlatform): List<String> = when (platform) {
    GamePlatform.STEAM -> listOf(
        "steampowered.com",
        "store.steampowered.com",
        "steamcommunity.com",
        "steamlogin.steampowered.com",
        "help.steampowered.com",
        "checkout.steampowered.com",
    )
    GamePlatform.GOG -> listOf(
        "gog.com",
        "www.gog.com",
        "login.gog.com",
        "auth.gog.com",
        "embed.gog.com",
        "menu.gog.com",
        "api.gog.com",
    )
    GamePlatform.UBISOFT -> listOf(
        "ubisoft.com",
        "www.ubisoft.com",
        "connect.ubisoft.com",
        "account.ubisoft.com",
        "store.ubisoft.com",
    )
    GamePlatform.EA -> listOf(
        "ea.com",
        "www.ea.com",
        "myaccount.ea.com",
        "signin.ea.com",
        "accounts.ea.com",
        "www.origin.com",
    )
    // Epic has no sign-in in this app, so it has nothing to clear.
    GamePlatform.EPIC -> emptyList()
}
