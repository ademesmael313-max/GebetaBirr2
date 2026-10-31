package com.gebetabirr.ethiopia.data.crypto

import java.net.URL
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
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
}
