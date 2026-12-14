package com.example.librarysync

import com.example.librarysync.ui.components.*
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ProviderLoginSignalsTest {
    @Test
    fun eaOnlyUsesItsAccountPageOrVerifiedReturnShape() {
        assertTrue(isEaAccountPage("https://myaccount.ea.com/cp-ui/security/index"))
        assertFalse(isEaAccountPage("https://signin.ea.com/p/juno/login"))
        assertTrue(isEaTokenReturn("https://www.ea.com/static-pages/auth.html#access_token=synthetic"))
        assertFalse(isEaTokenReturn("https://www.ea.com/static-pages/auth.html#error=login_required"))
        assertFalse(isEaTokenReturn("https://www.ea.com.example.org/static-pages/auth.html#access_token=synthetic"))
    }

    @Test
    fun gogDistinguishesItsSuccessAndSessionFromUnrelatedPagesAndCookies() {
        assertTrue(isGogLoginSuccess("https://www.gog.com/on_login_success?returnTo=/en/"))
        assertFalse(isGogLoginSuccess("https://login.gog.com/auth?next=/on_login_success"))
        assertFalse(isGogLoginSuccess("https://gog.com.example.org/on_login_success"))
        assertNull(gogLoginCookieValue("cf_clearance=example; gog-al="))
        assertEquals("synthetic", gogLoginCookieValue("cf_clearance=example; gog-al=synthetic"))
    }

    @Test
    fun gogRecognisesTheStorefrontWhereItPressesSignInAndNothingElse() {
        // The pages where the view presses the storefront's own Sign In control.
        assertTrue(isGogHomeOrStorefront("https://www.gog.com/en/"))
        assertTrue(isGogHomeOrStorefront("https://gog.com/"))
        assertTrue(isGogHomeOrStorefront("https://www.gog.com/en/games"))
        // Never a game page, the success return, the form itself, or a look-alike host.
        assertFalse(isGogHomeOrStorefront("https://www.gog.com/en/game/cyberpunk_2077"))
        assertFalse(isGogHomeOrStorefront("https://www.gog.com/on_login_success?returnTo=/en/"))
        assertFalse(isGogHomeOrStorefront("https://login.gog.com/auth?client_id=1"))
        assertFalse(isGogHomeOrStorefront("https://www.gog.com.example.org/en/"))
    }

}
