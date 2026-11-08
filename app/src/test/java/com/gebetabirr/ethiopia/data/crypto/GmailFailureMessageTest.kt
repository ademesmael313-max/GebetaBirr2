package com.gebetabirr.ethiopia.data.crypto

import org.junit.Assert.assertTrue
import org.junit.Test

class GmailFailureMessageTest {
    @Test
    fun rateLimitedForbiddenResponseReportsThrottlingNotDenial() {
        val message = gmailFailureMessage(403, "rateLimitExceeded", " (Google reason: rateLimitExceeded)")
        assertTrue(message.contains("temporarily limiting"))
        assertTrue(!message.contains("denied"))
    }

    @Test
    fun userRateLimitForbiddenResponseReportsThrottling() {
        assertTrue(gmailFailureMessage(403, "userRateLimitExceeded", "").contains("temporarily limiting"))
    }

    @Test
    fun tooManyRequestsReportsThrottling() {
        assertTrue(gmailFailureMessage(429, null, "").contains("temporarily limiting"))
    }

    @Test
    fun unexplained403StillReportsDenial() {
        assertTrue(gmailFailureMessage(403, null, "").contains("Google denied Gmail API access"))
    }

    @Test
    fun accessNotConfiguredKeepsItsSpecificMessage() {
        assertTrue(gmailFailureMessage(403, "accessNotConfigured", "").contains("disabled in the Google Cloud project"))
    }
}
