package com.gebetabirr.ethiopia.presentation.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.gebetabirr.ethiopia.domain.model.BankTransaction
import com.gebetabirr.ethiopia.domain.model.InternalTransferSuggestion
import com.gebetabirr.ethiopia.domain.model.TransactionType
import com.gebetabirr.ethiopia.presentation.theme.GebetaBirrTheme

private val previewTransferSuggestion = InternalTransferSuggestion(
    debit = BankTransaction(
        id = 100L,
        bankCode = "CBE",
        accountMask = "****1234",
        type = TransactionType.DEBIT,
        amount = 1_000.0,
        description = "Transfer to wallet",
        timestamp = PREVIEW_TRANSFER_TIME,
        smsBody = "Local transfer preview"
    ),
    credit = BankTransaction(
        id = 101L,
        bankCode = "TELEBIRR",
        accountMask = "****5678",
        type = TransactionType.CREDIT,
        amount = 998.0,
        description = "Wallet transfer received",
        timestamp = PREVIEW_TRANSFER_TIME + PREVIEW_TRANSFER_GAP,
        smsBody = "Local transfer preview"
    ),
    amountDifferenceEtb = 2.0,
    timestampDeltaMillis = PREVIEW_TRANSFER_GAP
)

@Composable
private fun TransferPairCardPreview(
    themeMode: String,
    isLinked: Boolean = false,
    isBalanceHidden: Boolean = false
) {
    GebetaBirrTheme(themeMode = themeMode) {
        Surface(color = MaterialTheme.colorScheme.background) {
            Column(modifier = Modifier.padding(16.dp)) {
                GebetaTransferPairCard(
                    suggestion = previewTransferSuggestion,
                    isBalanceHidden = isBalanceHidden,
                    isLinked = isLinked,
                    onLink = {},
                    onNotTransfer = {},
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Preview(name = "Transfer pair · Suggested · Light", showBackground = true, widthDp = 393)
@Composable
private fun TransferPairSuggestedLightPreview() = TransferPairCardPreview("light")

@Preview(name = "Transfer pair · Suggested · Dark", showBackground = true, widthDp = 393)
@Composable
private fun TransferPairSuggestedDarkPreview() = TransferPairCardPreview("dark")

@Preview(name = "Transfer pair · Linked · Light", showBackground = true, widthDp = 393)
@Composable
private fun TransferPairLinkedLightPreview() = TransferPairCardPreview("light", isLinked = true)

@Preview(name = "Transfer pair · Linked · Dark", showBackground = true, widthDp = 393)
@Composable
private fun TransferPairLinkedDarkPreview() = TransferPairCardPreview("dark", isLinked = true)

@Preview(name = "Transfer pair · Hidden balance · Light", showBackground = true, widthDp = 393)
@Composable
private fun TransferPairHiddenBalanceLightPreview() =
    TransferPairCardPreview("light", isBalanceHidden = true)

@Preview(name = "Transfer pair · Hidden balance · Dark", showBackground = true, widthDp = 393)
@Composable
private fun TransferPairHiddenBalanceDarkPreview() =
    TransferPairCardPreview("dark", isBalanceHidden = true)

private const val PREVIEW_TRANSFER_TIME = 1_700_000_000_000L
private const val PREVIEW_TRANSFER_GAP = 5L * 60L * 1000L
