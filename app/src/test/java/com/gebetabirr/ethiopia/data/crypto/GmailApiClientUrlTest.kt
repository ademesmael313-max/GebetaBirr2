package com.gebetabirr.ethiopia.data.crypto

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
}
