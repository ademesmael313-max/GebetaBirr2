package com.gebetabirr.ethiopia.domain.util

import com.gebetabirr.ethiopia.domain.model.BankTransaction
import com.gebetabirr.ethiopia.domain.model.TransactionType
import kotlin.math.abs
import kotlin.math.roundToLong

/** Conservative, on-device matching for bank and mobile-wallet transfers. */
object FinancialInsights {
    private const val MAX_TRANSFER_GAP_MS = 36L * 60L * 60L * 1000L

    private data class TransferCandidate(
        val debitId: Long,
        val creditId: Long,
        val matchingMasks: Int,
        val timeGap: Long
    )

    /**
     * Explicitly linked/classified rows are authoritative. Unlinked rows are inferred only when
     * a debit's counterparty mask identifies the receiving account or a credit's mask identifies
     * the sending account; amount and close timestamps alone are deliberately insufficient.
     */
    fun internalTransferIds(transactions: List<BankTransaction>): Set<Long> {
        val explicitlyInternalIds = transactions.asSequence()
            .filter { it.linkedTransferGroupId != null || it.isInternalTransfer == true }
            .map { it.id }
            .toSet()
        val autoMatchableTransactions = transactions.filter {
            it.linkedTransferGroupId == null && it.isInternalTransfer == null
        }
        val debits = autoMatchableTransactions.filter { it.type == TransactionType.DEBIT }
        val creditsByAmount = autoMatchableTransactions
            .filter { it.type == TransactionType.CREDIT }
            .groupBy { (it.amount * 100.0).roundToLong() }
        val candidates = mutableListOf<TransferCandidate>()

        for (debit in debits) {
            val roundedAmount = (debit.amount * 100.0).roundToLong()
            val nearbyCredits = (-1L..1L).flatMap { offset ->
                creditsByAmount[roundedAmount + offset].orEmpty()
            }
            for (credit in nearbyCredits) {
                if (debit.id == credit.id || debit.bankCode.equals(credit.bankCode, ignoreCase = true)) continue
                if (abs(debit.amount - credit.amount) > 0.01) continue

                val timeGap = abs(debit.timestamp - credit.timestamp)
                if (timeGap > MAX_TRANSFER_GAP_MS) continue

                val debitMask = lastFour(debit.accountMask)
                val creditMask = lastFour(credit.accountMask)
                val debitCounterparty = lastFour(debit.counterpartyMask)
                val creditCounterparty = lastFour(credit.counterpartyMask)
                val debitPointsToCredit = debitCounterparty != null && debitCounterparty == creditMask
                val creditPointsToDebit = creditCounterparty != null && creditCounterparty == debitMask
                val matches = listOf(debitPointsToCredit, creditPointsToDebit).count { it }
                if (matches == 0) continue

                candidates += TransferCandidate(debit.id, credit.id, matches, timeGap)
            }
        }

        val matchedIds = explicitlyInternalIds.toMutableSet()
        candidates
            .sortedWith(compareByDescending<TransferCandidate> { it.matchingMasks }.thenBy { it.timeGap })
            .forEach { candidate ->
                if (candidate.debitId !in matchedIds && candidate.creditId !in matchedIds) {
                    matchedIds += candidate.debitId
                    matchedIds += candidate.creditId
                }
            }
        return matchedIds
    }

    private fun lastFour(mask: String?): String? = mask
        ?.filter(Char::isDigit)
        ?.takeLast(4)
        ?.takeIf { it.length == 4 && it != "0000" }


}
