package com.gebetabirr.ethiopia.domain.util

import com.gebetabirr.ethiopia.domain.model.BankTransaction
import com.gebetabirr.ethiopia.domain.model.RecurringPayment
import com.gebetabirr.ethiopia.domain.model.TransactionType
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/** Conservative, on-device matching for internal transfers and likely recurring debits. */
object FinancialInsights {
    private const val DAY_MS = 24L * 60L * 60L * 1000L
    private const val MAX_TRANSFER_GAP_MS = 36L * 60L * 60L * 1000L

    private data class TransferCandidate(
        val debitId: Long,
        val creditId: Long,
        val matchingMasks: Int,
        val timeGap: Long
    )

    /**
     * A pair is only marked as an internal transfer when the debit's counterparty mask matches
     * the receiving account, or the credit's counterparty mask matches the sending account.
     * Amount and close timestamps alone are deliberately not enough to avoid false matches.
     */
    fun internalTransferIds(transactions: List<BankTransaction>): Set<Long> {
        val debits = transactions.filter { it.type == TransactionType.DEBIT }
        val creditsByAmount = transactions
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

        val matchedIds = mutableSetOf<Long>()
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

    /**
     * Finds likely weekly, fortnightly, monthly, or quarterly debit patterns. These are estimates,
     * not guaranteed bills; only stable amounts and repeated timing are included.
     */
    fun recurringPayments(transactions: List<BankTransaction>): List<RecurringPayment> {
        val transferIds = internalTransferIds(transactions)
        val candidates = transactions
            .filter { it.type == TransactionType.DEBIT && it.id !in transferIds && it.amount > 0.0 }
            .mapNotNull { transaction ->
                val label = transaction.counterpartyName?.trim()?.takeIf { it.isNotEmpty() }
                    ?: transaction.counterpartyMask?.trim()?.takeIf { it.isNotEmpty() }
                    ?: transaction.description.trim()
                val normalized = normalizeLabel(label)
                if (normalized.length < 4 || isGenericLabel(normalized)) null
                else (transaction.bankCode.uppercase() to normalized) to (transaction to label)
            }
            .groupBy({ it.first }, { it.second })

        return candidates.mapNotNull { (key, rows) ->
            val orderedRows = rows.sortedBy { it.first.timestamp }
            val payments = orderedRows.map { it.first }
            if (payments.size < 2) return@mapNotNull null

            val amounts = payments.map { it.amount }.sorted()
            val medianAmount = amounts[amounts.size / 2]
            if (medianAmount <= 0.0 || amounts.any { abs(it - medianAmount) > medianAmount * 0.20 }) {
                return@mapNotNull null
            }

            val intervals = payments.zipWithNext { first, second ->
                ((second.timestamp - first.timestamp).toDouble() / DAY_MS).roundToInt()
            }
            if (intervals.any { it <= 0 }) return@mapNotNull null
            val averageInterval = intervals.average().roundToInt()
            val expectedInterval = listOf(7, 14, 30, 90).minByOrNull { abs(it - averageInterval) } ?: return@mapNotNull null
            val tolerance = when (expectedInterval) {
                7 -> 2
                14 -> 3
                30 -> 5
                else -> 10
            }
            if (intervals.any { abs(it - expectedInterval) > tolerance }) return@mapNotNull null

            val last = payments.last()
            val label = orderedRows.last().second
            RecurringPayment(
                bankCode = key.first,
                label = label,
                averageAmount = amounts.average(),
                lastPaidAt = last.timestamp,
                nextExpectedAt = last.timestamp + expectedInterval * DAY_MS,
                intervalDays = expectedInterval
            )
        }.sortedBy { it.nextExpectedAt }
    }

    private fun lastFour(mask: String?): String? = mask
        ?.filter(Char::isDigit)
        ?.takeLast(4)
        ?.takeIf { it.length == 4 && it != "0000" }

    private fun normalizeLabel(label: String): String = label
        .lowercase()
        .replace(Regex("\\d+"), " ")
        .replace(Regex("[^\\p{L} ]"), " ")
        .replace(Regex("\\s+"), " ")
        .trim()

    private fun isGenericLabel(label: String): Boolean {
        val genericWords = setOf(
            "account", "amount", "balance", "bank", "been", "cash", "credit", "debited",
            "debit", "from", "have", "payment", "purchase", "received", "sent", "successfully",
            "to", "transaction", "transfer", "withdrawal", "your"
        )
        return label.split(' ').all { it in genericWords }
    }
}
