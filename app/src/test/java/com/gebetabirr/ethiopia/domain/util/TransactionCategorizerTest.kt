package com.gebetabirr.ethiopia.domain.util

import com.gebetabirr.ethiopia.domain.model.BankTransaction
import com.gebetabirr.ethiopia.domain.model.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Test

class TransactionCategorizerTest {

    @Test
    fun categorizesLocallyFromDescriptionAndCounterparty() {
        assertEquals("Food", TransactionCategorizer.categoryOf(transaction("Lunch", null)))
        assertEquals("Transport", TransactionCategorizer.categoryOf(transaction("Payment", "Taxi driver")))
        assertEquals("Bills", TransactionCategorizer.categoryOf(transaction("Monthly charge", "EthioTelecom")))
        assertEquals("Other", TransactionCategorizer.categoryOf(transaction("Transfer", null)))
    }

    private fun transaction(description: String, counterparty: String?) = BankTransaction(
        bankCode = "CBE",
        accountMask = "****1234",
        type = TransactionType.DEBIT,
        amount = 10.0,
        description = description,
        timestamp = 0L,
        smsBody = description,
        counterpartyName = counterparty
    )
}
