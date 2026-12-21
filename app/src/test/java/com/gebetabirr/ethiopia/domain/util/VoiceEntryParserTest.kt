package com.gebetabirr.ethiopia.domain.util

import com.gebetabirr.ethiopia.domain.model.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceEntryParserTest {

    @Test
    fun parsesDebitAmountAndDescriptionLocally() {
        val draft = VoiceEntryParser.parse("Spent ETB 1,250.50 on lunch yesterday", NOW)

        assertEquals(1_250.50, draft?.amount ?: 0.0, 0.0)
        assertEquals(TransactionType.DEBIT, draft?.type)
        assertEquals("Lunch", draft?.description)
        assertTrue(draft!!.timestamp < NOW)
    }

    @Test
    fun parsesCreditAndKeepsCounterpartyContextInDescription() {
        val draft = VoiceEntryParser.parse("Received 2500 birr from client", NOW)

        assertEquals(2_500.0, draft?.amount ?: 0.0, 0.0)
        assertEquals(TransactionType.CREDIT, draft?.type)
        assertTrue(draft?.description?.contains("client") == true)
    }

    @Test
    fun acceptsLocalizedFallbackWhenNoDescriptionWasSpoken() {
        val draft = VoiceEntryParser.parse(
            text = "Spent 100 birr",
            now = NOW,
            fallbackDescription = "Localized voice entry"
        )

        assertEquals("Localized voice entry", draft?.description)
    }

    @Test
    fun rejectsMissingAmountAndConflictingDirection() {
        assertNull(VoiceEntryParser.parse("Paid the shop", NOW))
        assertNull(VoiceEntryParser.parse("Spent and received 500 birr", NOW))
    }

    private companion object {
        const val NOW = 1_700_000_000_000L
    }
}
