package com.gebetabirr.ethiopia.data.crypto

import java.net.URL
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class GmailApiClientUrlTest {
    @Test
    fun listMessagesUsesTheStandardUsersMeEndpoint() {
        assertEquals(
            "https://gmail.googleapis.com/gmail/v1/users/me/messages?maxResults=10&q=FTMO",
            buildGmailApiUrl("users/me/messages?maxResults=10&q=FTMO")
        )
    }

    @Test
    fun messageDetailsUseTheStandardUsersMeEndpoint() {
        assertEquals(
            "https://gmail.googleapis.com/gmail/v1/users/me/messages/message-id?format=full",
            buildGmailApiUrl("users/me/messages/message-id?format=full")
        )
    }

    @Test
    fun absoluteUrlsAreRejectedAsRequestPaths() {
        assertThrows(IllegalArgumentException::class.java) {
            buildGmailApiUrl("https://gmail.googleapis.com/gmail/v1/users/me/messages")
        }
    }

    @Test
    fun diagnosticTargetOmitsQueryAndRedactsMessageIds() {
        assertEquals(
            "gmail.googleapis.com/gmail/v1/users/me/messages",
            safeGmailRequestTarget(
                URL("https://gmail.googleapis.com/gmail/v1/users/me/messages?q=private-search")
            )
        )
        assertEquals(
            "gmail.googleapis.com/gmail/v1/users/me/messages/{messageId}",
            safeGmailRequestTarget(
                URL("https://gmail.googleapis.com/gmail/v1/users/me/messages/private-id/extra?format=full&access_token=secret")
            )
        )
    }

    @Test
    fun responseContentTypeIsReducedToASafeMediaType() {
        assertEquals("application/json", safeResponseContentType("Application/JSON; charset=UTF-8"))
        assertEquals("text/html", safeResponseContentType("text/html"))
        assertEquals("unknown", safeResponseContentType(null))
        assertEquals("unknown", safeResponseContentType("application/json\r\nAuthorization: secret"))
    }

    @Test
    fun rateLimitResponsesAreRetriedButPermissionErrorsAreNot() {
        assertTrue(isRetryableGmailApiFailure(403, "rateLimitExceeded"))
        assertTrue(isRetryableGmailApiFailure(403, "userRateLimitExceeded"))
        assertTrue(isRetryableGmailApiFailure(429, null))
        assertTrue(isRetryableGmailApiFailure(503, null))
        assertFalse(isRetryableGmailApiFailure(403, "insufficientPermissions"))
        assertFalse(isRetryableGmailApiFailure(401, null))
    }

    @Test
    fun retryDelayUsesBoundedExponentialBackoffAndRetryAfter() {
        assertEquals(1_000L, gmailRetryDelayMillis(0))
        assertEquals(2_000L, gmailRetryDelayMillis(1))
        assertEquals(4_000L, gmailRetryDelayMillis(2))
        assertEquals(3_000L, gmailRetryDelayMillis(0, retryAfterMillis = 3_000L))
        assertEquals(30_000L, gmailRetryDelayMillis(0, retryAfterMillis = 60_000L))
    }
}
