package com.example.librarysync

import com.example.librarysync.data.UbisoftRepository
import com.example.librarysync.ui.components.blockUbisoftLoginNavigation
import com.example.librarysync.ui.components.isUbisoftLoginReady
import com.example.librarysync.ui.components.parseUbisoftLoginData
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class UbisoftWebLoginPolicyTest {
    @Test
    fun visibleNavigationCannotOpenTheOldCompletionEndpoint() {
        assertFalse(blockUbisoftLoginNavigation(UbisoftRepository.WEB_LOGIN_URL))
        assertFalse(blockUbisoftLoginNavigation("https://connect.ubisoft.com/ready"))
        assertTrue(blockUbisoftLoginNavigation("https://connect.ubisoft.com/change_domain"))
        assertTrue(blockUbisoftLoginNavigation("https://connect.ubisoft.com/change_domain/?source=test"))
        assertTrue(blockUbisoftLoginNavigation("http://connect.ubisoft.com/login"))
    }

    @Test
    fun sessionReadIsRestrictedToTheExactHttpsReadyOrigin() {
        assertTrue(isUbisoftLoginReady("https://connect.ubisoft.com/ready/"))
        assertFalse(isUbisoftLoginReady("https://connect.ubisoft.com/login"))
        assertFalse(isUbisoftLoginReady("https://connect.ubisoft.com/change_domain/"))
        assertFalse(isUbisoftLoginReady("https://connect.ubisoft.com.example.org/ready"))
        assertFalse(isUbisoftLoginReady("https://connect.ubisoft.com:444/ready"))
        assertFalse(isUbisoftLoginReady("http://connect.ubisoft.com/ready"))
    }

    @Test
    fun readyPageSessionRequiresATicketAndIdentity() {
        assertNull(parseUbisoftLoginData("""{"userId":"user"}"""))
        assertNull(parseUbisoftLoginData("""{"ticket":"ticket"}"""))
        val result = parseUbisoftLoginData("""{"userId":"user","profileId":"profile","ticket":"ticket","sessionId":"session","nameOnPlatform":"name"}""")
        assertEquals("ticket", result?.ticket)
        assertEquals("session", result?.sessionId)
        assertEquals("user", result?.userId)
        assertEquals("profile", result?.profileId)
        assertEquals("name", result?.nameOnPlatform)
    }
}
