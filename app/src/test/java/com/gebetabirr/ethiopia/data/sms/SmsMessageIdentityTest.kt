package com.gebetabirr.ethiopia.data.sms

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class SmsMessageIdentityTest {

    @Test
    fun `live receive and inbox rescan share sent timestamp despite delayed delivery`() {
        val sentAt = 1_700_000_000_000L
        val receivedAt = sentAt + 120_000L
        val body = "CBE: Debited ETB 125.00 Ref 893741. Balance ETB 875.00"

        val inboxTime = SmsMessageIdentity.inboxMessageTime(
            dateSent = sentAt,
            dateReceived = receivedAt
        )

        assertEquals(sentAt, inboxTime)
        assertEquals(
            SmsMessageIdentity.LEGACY_REFERENCE_WINDOW_MILLIS,
            SmsMessageIdentity.duplicateWindowMillis(body)
        )
        assertEquals(
            SmsMessageIdentity.fingerprint("CBE", body, sentAt),
            SmsMessageIdentity.fingerprint("CBE", body, receivedAt)
        )
    }

    @Test
    fun `inbox uses received timestamp when service center sent time is missing`() {
        val receivedAt = 1_700_000_120_000L

        assertEquals(receivedAt, SmsMessageIdentity.inboxMessageTime(null, receivedAt))
        assertEquals(receivedAt, SmsMessageIdentity.inboxMessageTime(0L, receivedAt))
    }

    @Test
    fun `repeated rescan produces the same stable fingerprint`() {
        val sentAt = 1_700_000_000_000L
        val body = "CBE: Credited ETB 500.00 Ref TX-44120. Available balance ETB 7,500.00"

        val firstScan = SmsMessageIdentity.fingerprint("CBE", body, sentAt)
        val repeatedScan = SmsMessageIdentity.fingerprint("CBE", body, sentAt)

        assertEquals(firstScan, repeatedScan)
    }

    @Test
    fun `notification and sms receiver use the same message event time and identity`() {
        val sentAt = 1_700_000_000_000L
        val notificationPostedAt = sentAt + 45_000L
        val body = "CBE: Debited ETB 125.00 Ref 893741. Balance ETB 875.00"
        val notificationTime = SmsMessageIdentity.notificationMessageTime(
            notificationWhen = sentAt,
            notificationPostedAt = notificationPostedAt
        )
        val notificationBody = SmsMessageIdentity.notificationBody(
            bigText = body,
            text = "preview text",
            subText = "CBE"
        )

        assertEquals(sentAt, notificationTime)
        assertEquals(body, notificationBody)
        assertEquals(
            SmsMessageIdentity.fingerprint("CBE", body, sentAt),
            SmsMessageIdentity.fingerprint("CBE", notificationBody, notificationTime)
        )
    }

    @Test
    fun `same amount in separate payments stays distinct when time or reference differs`() {
        val firstAt = 1_700_000_000_000L
        val secondAt = firstAt + 3 * 60_000L
        val firstBody = "CBE: Debited ETB 125.00 Ref 893741. Balance ETB 875.00"
        val secondBody = "CBE: Debited ETB 125.00 Ref 893992. Balance ETB 750.00"

        assertNotEquals(
            SmsMessageIdentity.fingerprint("CBE", firstBody, firstAt),
            SmsMessageIdentity.fingerprint("CBE", secondBody, secondAt)
        )
    }

    @Test
    fun `identical generic payment text minutes apart remains distinct`() {
        val firstAt = 1_700_000_000_000L
        val secondAt = firstAt + 3 * 60_000L
        val bodyWithoutReference = "CBE: Debited ETB 125.00 from your account"

        assertNotEquals(
            SmsMessageIdentity.fingerprint("CBE", bodyWithoutReference, firstAt),
            SmsMessageIdentity.fingerprint("CBE", bodyWithoutReference, secondAt)
        )
        assertEquals(
            SmsMessageIdentity.SAME_EVENT_WINDOW_MILLIS,
            SmsMessageIdentity.duplicateWindowMillis(bodyWithoutReference)
        )
        assertEquals(
            SmsMessageIdentity.SAME_EVENT_WINDOW_MILLIS,
            SmsMessageIdentity.duplicateWindowMillis(
                "CBE: Debited ETB 125.00. Reference your account statement for details."
            )
        )
    }

    @Test
    fun `multipart parts from one sender and sent time assemble as one message`() {
        val sentAt = 1_700_000_000_000L
        val messages = SmsMessageIdentity.assembleMultipart(
            listOf(
                SmsMessagePart("CBE", "CBE: Debited ETB 125.00 ", sentAt),
                SmsMessagePart("CBE", "Ref 893741. Balance ETB 875.00", sentAt + 1_000L),
                SmsMessagePart("BOA", "Another payment ETB 20.00", sentAt + 60_000L)
            )
        )

        assertEquals(2, messages.size)
        assertEquals("CBE: Debited ETB 125.00 Ref 893741. Balance ETB 875.00", messages[0].body)
        assertEquals(sentAt, messages[0].timestamp)
        assertEquals("Another payment ETB 20.00", messages[1].body)
    }
}
