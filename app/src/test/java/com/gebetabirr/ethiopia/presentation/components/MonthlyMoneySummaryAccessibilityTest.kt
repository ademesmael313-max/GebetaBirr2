package com.gebetabirr.ethiopia.presentation.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MonthlyMoneySummaryAccessibilityTest {

    @Test
    fun `hidden card semantics replace every amount with hidden text`() {
        val description = monthlyMoneyCardAccessibilityDescription(
            title = "Total spent",
            details = listOf("So far", "Food"),
            moneyValues = listOf("ETB 1,234.00", "ETB 456.00"),
            isBalanceHidden = true,
            hiddenAmountDescription = "Amount hidden"
        )

        assertEquals(
            "Total spent. So far. Food. Amount hidden. Amount hidden",
            description
        )
        assertFalse(description.contains("1,234"))
        assertFalse(description.contains("456"))
    }

    @Test
    fun `visible Amharic card semantics retain localized labels and the amount`() {
        val description = monthlyMoneyCardAccessibilityDescription(
            title = "ጠቅላላ ወጪ",
            details = listOf("እስካሁን", "ምግብ"),
            moneyValues = listOf("ብር 1,234.00"),
            isBalanceHidden = false,
            hiddenAmountDescription = "መጠኑ ተደብቋል"
        )

        assertTrue(description.contains("ጠቅላላ ወጪ"))
        assertTrue(description.contains("ምግብ"))
        assertTrue(description.contains("ብር 1,234.00"))
        assertFalse(description.contains("መጠኑ ተደብቋል"))
    }
}
