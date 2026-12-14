package com.example.librarysync

import com.example.librarysync.ui.components.safeLoginAddress
import com.example.librarysync.ui.components.ubisoftLoginStep
import kotlin.test.Test
import kotlin.test.assertEquals

class LoginDiagnosticsTest {
    @Test
    fun diagnosticsKeepTheStepAndOnlyARecognizedUrl() {
        assertEquals("Ubisoft sign-in return", ubisoftLoginStep("https://connect.ubisoft.com/ready/?ticket=private"))
        assertEquals("opening Ubisoft sign-in", ubisoftLoginStep("https://connect.ubisoft.com/login?appId=public#secret"))
        assertEquals("https://connect.ubisoft.com/ready", safeLoginAddress("https://connect.ubisoft.com/ready/?ticket=private#secret"))
        assertEquals("https://connect.ubisoft.com/[path withheld]", safeLoginAddress("https://connect.ubisoft.com/reset/private"))
        assertEquals("[address withheld]", safeLoginAddress("https://connect.ubisoft.com.example.org/private"))
    }
}
