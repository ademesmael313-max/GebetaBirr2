package com.gebetabirr.ethiopia.data.sms

import com.gebetabirr.ethiopia.data.registry.BankRegistry
import com.gebetabirr.ethiopia.domain.model.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Regression tests for CBE (Commercial Bank of Ethiopia) SMS. CBE notices mention both the
 * customer's account and the transfer counterparty's account — only the customer's account may
 * end up in the account list, while sender/receiver details belong to the transaction record.
 */
class EthiopianSmsParserTest {

    private val parser = EthiopianSmsParser()
    private val timestamp = 1_761_000_000_000L

    private val ownMask = "****3502"
    private val senderMask = "****5839"
    private val receiverMask = "****3103"

    private val debitAlert =
        "Dear Adem Esmael Mohammed A debit transaction of ETB 1000.0. has occurred on your " +
            "account 1********3502. Service charge of ETB 10.00 and VAT(15%) of ETB1.50 and " +
            "Disaster Recovery(5%) of 0.50 with total of ETB1012.00 .Your current balance is " +
            "ETB8,425.77. Thanks for Banking with CBE. https://mbreciept.cbe.com.et/v2-hfHCxHMMN55jowHdDORP"

    private val transferOut =
        "Dear Adem Esmael Mohammed You have successfully transferred ETB5060.00 from account " +
            "1****3502 to account 1****3103 (Abdreman Jemal Doyiso). Service charge of ETB 0.00 " +
            "and VAT(15%) of 0.0 and Disaster Recovery(5%) of 0.00 with total of ETB5060.00 " +
            ".Your current balance is ETB13,449.77. Thanks for Banking with CBE. " +
            "https://mbreciept.cbe.com.et/v2-hfHCxHBpEshj6pZiGjd8"

    private val creditIn =
        "Dear Adem Esmael Mohammed You have received ETB 3,000.00 from account 1****5839 " +
            "(Musa Esmael Mohammed) to your account 1****3502. Your current balance is " +
            "ETB18,509.77. Thanks for Banking with CBE. " +
            "https://mbreciept.cbe.com.et/v2-hfHCxHB2QiceqZRu93V5"

    @Test
    fun debitAlertAttributesOwnAccountOnly() {
        val parsed = parser.parse("CBE", debitAlert, timestamp)
        assertNotNull(parsed)
        parsed!!
        assertEquals("CBE", parsed.bankCode)
        assertEquals(ownMask, parsed.accountMask)
        assertEquals(TransactionType.DEBIT, parsed.transactionType)
        assertEquals(1000.0, parsed.transactionAmount!!, 0.01)
        assertEquals(8425.77, parsed.balance!!, 0.01)
        assertNull(parsed.counterpartyMask)
        assertEquals("Adem Esmael Mohammed", parsed.accountHolderName)
        assertEquals(debitAlert, parsed.rawBody)
    }

    @Test
    fun transferOutKeepsReceiverOnTransactionNotAccount() {
        val parsed = parser.parse("CBE", transferOut, timestamp)
        assertNotNull(parsed)
        parsed!!
        // The customer's own account stays the only account; the receiver is counterparty data.
        assertEquals(ownMask, parsed.accountMask)
        assertEquals(TransactionType.DEBIT, parsed.transactionType)
        assertEquals(5060.0, parsed.transactionAmount!!, 0.01)
        assertEquals(13449.77, parsed.balance!!, 0.01)
        assertEquals(receiverMask, parsed.counterpartyMask)
        assertEquals("Abdreman Jemal Doyiso", parsed.counterpartyName)
        assertEquals("Adem Esmael Mohammed", parsed.accountHolderName)
    }

    @Test
    fun creditInKeepsSenderOnTransactionNotAccount() {
        val parsed = parser.parse("CBE", creditIn, timestamp)
        assertNotNull(parsed)
        parsed!!
        assertEquals(ownMask, parsed.accountMask)
        assertEquals(TransactionType.CREDIT, parsed.transactionType)
        assertEquals(3000.0, parsed.transactionAmount!!, 0.01)
        assertEquals(18509.77, parsed.balance!!, 0.01)
        assertEquals(senderMask, parsed.counterpartyMask)
        assertEquals("Musa Esmael Mohammed", parsed.counterpartyName)
        assertEquals("Adem Esmael Mohammed", parsed.accountHolderName)
    }

    @Test
    fun genericGreetingIsNotUsedAsTheAccountHolderName() {
        assertNull(parser.extractAccountHolderName("Dear Customer, ETB 500.00 was credited."))
        assertEquals(
            "Ada Lovelace",
            parser.extractAccountHolderName("Dear Ada Lovelace You have received ETB 500.00.")
        )
    }

    @Test
    fun counterpartyMasksNeverReturnedAsOwnAccount() {
        val messages = listOf(debitAlert, transferOut, creditIn)
        for (body in messages) {
            val parsed = parser.parse("CBE", body, timestamp) ?: continue
            assertTrue(
                "counterparty mask leaked as own account for: $body",
                parsed.accountMask !in listOf(senderMask, receiverMask)
            )
            if (parsed.counterpartyMask != null) {
                assertEquals(ownMask, parsed.accountMask)
            }
        }
    }

    @Test
    fun incomingTransferWithoutYourWordingStillAttributesOwnAccount() {
        val body =
            "Dear Customer You have received ETB 2,500.00 from account 1****9988 (Abebe Kebede) " +
                "to account 1****3502. Your current balance is ETB 7,750.00. " +
                "Thanks for Banking with CBE."
        val parsed = parser.parse("CBE", body, timestamp)
        assertNotNull(parsed)
        parsed!!
        assertEquals(ownMask, parsed.accountMask)
        assertEquals(TransactionType.CREDIT, parsed.transactionType)
        assertEquals(2500.0, parsed.transactionAmount!!, 0.01)
        assertEquals("****9988", parsed.counterpartyMask)
        assertEquals("Abebe Kebede", parsed.counterpartyName)
    }

    @Test
    fun incomingTransferPhrasedTransferredToYourAccountIsCredit() {
        val body =
            "Dear Customer ETB 1,500.00 has been transferred to your account 1****3502 from " +
                "account 1****9988 (Abebe Kebede). Your current balance is ETB 5,250.00. " +
                "Thanks for Banking with CBE."
        val parsed = parser.parse("CBE", body, timestamp)
        assertNotNull(parsed)
        parsed!!
        assertEquals(ownMask, parsed.accountMask)
        assertEquals(TransactionType.CREDIT, parsed.transactionType)
        assertEquals(1500.0, parsed.transactionAmount!!, 0.01)
        assertEquals("****9988", parsed.counterpartyMask)
        assertEquals("Abebe Kebede", parsed.counterpartyName)
        assertNull(parsed.reviewReason)
    }

    @Test
    fun ambiguousMessageFallsBackToPlaceholderInsteadOfDroppingOrMintingAccounts() {
        // No direction keywords, no ownership wording, no counterparty name: the message cannot
        // say which of the two accounts is the customer's. It must not create either as an
        // account — it attaches to the bank's known account through the placeholder mask.
        val body =
            "ETB 500.00 moved from account 1****1111 to account 1****2222. " +
                "Your current balance is ETB 4,000.00. Thanks for Banking with CBE."
        val parsed = parser.parse("CBE", body, timestamp)
        assertNotNull(parsed)
        parsed!!
        assertEquals("****0000", parsed.accountMask)
        assertEquals(4000.0, parsed.balance!!, 0.01)
        assertNull(parsed.transactionType)
    }

    @Test
    fun singleCounterpartyAccountNeverBecomesOwnAccount() {
        val body =
            "Dear Customer ETB 900.00 has been paid to account 1****7744 (Sara Tesfaye). " +
                "Your current balance is ETB 2,100.00. Thanks for Banking with CBE."
        val parsed = parser.parse("CBE", body, timestamp)
        assertNotNull(parsed)
        parsed!!
        assertEquals("****0000", parsed.accountMask)
        assertEquals("****7744", parsed.counterpartyMask)
        assertEquals("Sara Tesfaye", parsed.counterpartyName)
        assertEquals(TransactionType.DEBIT, parsed.transactionType)
        assertEquals(900.0, parsed.transactionAmount!!, 0.01)
        assertEquals(2100.0, parsed.balance!!, 0.01)
    }

    @Test
    fun squareBracketedCounterpartyNameIsExtracted() {
        val body =
            "Dear Customer ETB 900.00 has been paid to account 1****7744 [Sara Tesfaye]. " +
                "Your current balance is ETB 2,100.00. Thanks for Banking with CBE."
        val parsed = parser.parse("CBE", body, timestamp)
        assertNotNull(parsed)
        parsed!!
        assertEquals("****0000", parsed.accountMask)
        assertEquals("****7744", parsed.counterpartyMask)
        assertEquals("Sara Tesfaye", parsed.counterpartyName)
    }

    @Test
    fun conflictingCreditAndDebitLanguageIsQueuedForReview() {
        val parsed = parser.parse(
            sender = "CBE",
            body = "ETB 500.00 credited and debited; transaction reference 12345",
            timestamp = timestamp
        )

        assertNotNull(parsed)
        assertNotNull(parsed?.reviewReason)
        assertEquals(500.0, parsed?.transactionAmount ?: 0.0, 0.0)
    }

    @Test
    fun balanceOnlyMessageDoesNotBecomeAnUncertainTransaction() {
        val parsed = parser.parse(
            sender = "CBE",
            body = "Your balance is ETB 1,250.00",
            timestamp = timestamp
        )

        assertNotNull(parsed)
        assertNull(parsed?.transactionAmount)
        assertNull(parsed?.reviewReason)
    }

    @Test
    fun ethioTelecom994PackageAnnouncementsAreIgnored() {
        val packageAnnouncement =
            "Dear Customer As per your request the new service offer Two Birr 84 MB Data Package " +
                "from telebirr to be expired after 2 hours is added to your service number " +
                "0960180237. Download and use telebirr SuperApp and get 20 percent discount " +
                "during package purchase."

        assertTrue(parser.looksLikeFinancialMessage(packageAnnouncement))
        assertTrue(BankRegistry.shouldIgnoreSmsSender("994"))
        assertTrue(BankRegistry.shouldIgnoreSmsSender("+251 994"))
        assertNull(BankRegistry.findBySender("994"))
        assertNull(parser.parse("994", packageAnnouncement, timestamp))
    }
}
