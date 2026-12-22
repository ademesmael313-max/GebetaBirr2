package com.gebetabirr.ethiopia.presentation.screens.transactions

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.gebetabirr.ethiopia.domain.model.TransactionType
import com.gebetabirr.ethiopia.presentation.theme.GebetaBirrTheme

private val PreviewProviderCodes = listOf("CBE", "TELEBIRR", "MPESA")

@Composable
private fun TransactionsControlsPreview(
    themeMode: String,
    selectedType: TransactionType?,
    selectedProvider: String?,
    amountSorted: Boolean
) {
    GebetaBirrTheme(themeMode = themeMode) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.background)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            GebetaTransactionFilterRail(
                selectedType = selectedType,
                onTypeSelected = {}
            )
            LazyRow(
                modifier = Modifier.selectableGroup(),
                contentPadding = PaddingValues(end = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(PreviewProviderCodes, key = { it }) { code ->
                    val selected = code == selectedProvider
                    TransactionProviderChip(
                        bankCode = code,
                        selected = selected,
                        onClick = {},
                        onClear = {}
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                GebetaSortToggleChip(
                    isAmountSort = amountSorted,
                    onToggle = {}
                )
            }
        }
    }
}

@Preview(name = "Default · Light", showBackground = true, widthDp = 400)
@Composable
private fun DefaultTransactionsControlsLightPreview() {
    TransactionsControlsPreview(
        themeMode = "light",
        selectedType = null,
        selectedProvider = null,
        amountSorted = false
    )
}

@Preview(name = "Default · Dark", showBackground = true, widthDp = 400)
@Composable
private fun DefaultTransactionsControlsDarkPreview() {
    TransactionsControlsPreview(
        themeMode = "dark",
        selectedType = null,
        selectedProvider = null,
        amountSorted = false
    )
}

@Preview(name = "Expense + provider · Light", showBackground = true, widthDp = 400)
@Composable
private fun ExpenseProviderTransactionsControlsLightPreview() {
    TransactionsControlsPreview(
        themeMode = "light",
        selectedType = TransactionType.DEBIT,
        selectedProvider = "CBE",
        amountSorted = false
    )
}

@Preview(name = "Expense + provider · Dark", showBackground = true, widthDp = 400)
@Composable
private fun ExpenseProviderTransactionsControlsDarkPreview() {
    TransactionsControlsPreview(
        themeMode = "dark",
        selectedType = TransactionType.DEBIT,
        selectedProvider = "CBE",
        amountSorted = false
    )
}

@Preview(name = "Amount-sorted · Light", showBackground = true, widthDp = 400)
@Composable
private fun AmountSortedTransactionsControlsLightPreview() {
    TransactionsControlsPreview(
        themeMode = "light",
        selectedType = null,
        selectedProvider = null,
        amountSorted = true
    )
}

@Preview(name = "Amount-sorted · Dark", showBackground = true, widthDp = 400)
@Composable
private fun AmountSortedTransactionsControlsDarkPreview() {
    TransactionsControlsPreview(
        themeMode = "dark",
        selectedType = null,
        selectedProvider = null,
        amountSorted = true
    )
}
