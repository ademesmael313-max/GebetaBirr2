package com.gebetabirr.ethiopia.domain.util

import com.gebetabirr.ethiopia.domain.model.BankTransaction
import com.gebetabirr.ethiopia.domain.model.InternalTransferSuggestion
import com.gebetabirr.ethiopia.domain.model.TransactionType
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** Small, bounded difference allowance for transfer fees, configurable by the caller. */
data class InternalTransferFeeTolerance(
    val rate: Double = 0.005,
    val minEtb: Double = 0.05,
    val maxEtb: Double = 5.0
) {
    init {
        require(rate.isFinite() && rate >= 0.0) { "Fee tolerance rate must be finite and non-negative." }
        require(minEtb.isFinite() && minEtb >= 0.0) { "Minimum fee tolerance must be finite and non-negative." }
        require(maxEtb.isFinite() && maxEtb >= minEtb) {
            "Maximum fee tolerance must be finite and at least the minimum."
        }
    }
}

/** Conservative, pure matcher for user-confirmed local bank and wallet transfer suggestions. */
object InternalTransferMatcher {
    const val MAX_PAIR_GAP_MILLIS = 24L * 60L * 60L * 1000L
    const val FEE_TOLERANCE_RATE = 0.005
    const val MIN_FEE_TOLERANCE_ETB = 0.05
    const val MAX_FEE_TOLERANCE_ETB = 5.0

    val DEFAULT_FEE_TOLERANCE = InternalTransferFeeTolerance(
        rate = FEE_TOLERANCE_RATE,
        minEtb = MIN_FEE_TOLERANCE_ETB,
        maxEtb = MAX_FEE_TOLERANCE_ETB
    )

    /**
     * Finds high-quality opposite-direction candidates. Each transaction appears in at most one
     * suggestion, and linked, explicitly classified, or user-declined rows are not re-suggested.
     * This function never mutates or links any record.
     */
    fun suggestPairs(
        transactions: List<BankTransaction>,
        maxPairGapMillis: Long = MAX_PAIR_GAP_MILLIS,
        feeTolerance: InternalTransferFeeTolerance = DEFAULT_FEE_TOLERANCE
    ): List<InternalTransferSuggestion> {
        if (maxPairGapMillis < 0L) return emptyList()

        val debits = transactions.filter { it.type == TransactionType.DEBIT && isEligible(it) }
        val credits = transactions
            .filter { it.type == TransactionType.CREDIT && isEligible(it) }
            .sortedBy { it.timestamp }
        val candidates = mutableListOf<InternalTransferSuggestion>()

        for (debit in debits) {
            val lowerBound = lowerBoundByTimestamp(
                credits,
                saturatingSubtract(debit.timestamp, maxPairGapMillis)
            )
            var index = lowerBound
            val latestTimestamp = saturatingAdd(debit.timestamp, maxPairGapMillis)
            while (index < credits.size && credits[index].timestamp <= latestTimestamp) {
                matchPair(debit, credits[index], maxPairGapMillis, feeTolerance)
                    ?.let(candidates::add)
                index += 1
            }
        }

        val matchedTransactionIds = mutableSetOf<Long>()
        val selected = mutableListOf<InternalTransferSuggestion>()
        candidates
            .sortedWith(
                compareBy<InternalTransferSuggestion> {
                    it.amountDifferenceEtb / min(it.debit.amount, it.credit.amount)
                }.thenBy { it.timestampDeltaMillis }
                    .thenBy { it.debit.id }
                    .thenBy { it.credit.id }
            )
            .forEach { candidate ->
                if (candidate.debit.id !in matchedTransactionIds &&
                    candidate.credit.id !in matchedTransactionIds
                ) {
                    matchedTransactionIds += candidate.debit.id
                    matchedTransactionIds += candidate.credit.id
                    selected += candidate
                }
            }

        return selected.sortedByDescending {
            max(it.debit.timestamp, it.credit.timestamp)
        }
    }

    /** Validates a proposed debit/credit pair before the repository persists a link or dismissal. */
    fun matchPair(
        debit: BankTransaction,
        credit: BankTransaction,
        maxPairGapMillis: Long = MAX_PAIR_GAP_MILLIS,
        feeTolerance: InternalTransferFeeTolerance = DEFAULT_FEE_TOLERANCE
    ): InternalTransferSuggestion? {
        if (maxPairGapMillis < 0L || debit.id <= 0L || credit.id <= 0L || debit.id == credit.id) {
            return null
        }
        if (debit.type != TransactionType.DEBIT || credit.type != TransactionType.CREDIT) return null
        if (!isEligible(debit) || !isEligible(credit)) return null
        if (debit.bankCode.normalizedCode() == credit.bankCode.normalizedCode()) return null
        if (!debit.amount.isFinite() || !credit.amount.isFinite() || debit.amount <= 0.0 || credit.amount <= 0.0) {
            return null
        }

        val delta = safeDistance(debit.timestamp, credit.timestamp) ?: return null
        if (delta > maxPairGapMillis) return null

        val difference = abs(debit.amount - credit.amount)
        if (difference > amountToleranceEtb(debit.amount, credit.amount, feeTolerance)) return null

        return InternalTransferSuggestion(
            debit = debit,
            credit = credit,
            amountDifferenceEtb = difference,
            timestampDeltaMillis = delta
        )
    }

    /** Fee allowance scales with the smaller amount and remains within caller-supplied bounds. */
    fun amountToleranceEtb(
        firstAmount: Double,
        secondAmount: Double,
        feeTolerance: InternalTransferFeeTolerance = DEFAULT_FEE_TOLERANCE
    ): Double {
        val smallerAmount = min(firstAmount, secondAmount)
        return (smallerAmount * feeTolerance.rate)
            .coerceIn(feeTolerance.minEtb, feeTolerance.maxEtb)
    }

    /** Maps each explicitly linked transaction ID to its counterpart provider code. */
    fun linkedPeerProviderCodes(transactions: List<BankTransaction>): Map<Long, String> =
        buildMap {
            transactions
                .filter { !it.linkedTransferGroupId.isNullOrBlank() }
                .groupBy { it.linkedTransferGroupId }
                .values
                .filter { it.size == 2 }
                .forEach { pair ->
                    pair.forEach transactionLoop@ { transaction ->
                        val peer = pair.firstOrNull { it.id != transaction.id }
                            ?: return@transactionLoop
                        put(transaction.id, peer.bankCode)
                    }
                }
        }

    private fun isEligible(transaction: BankTransaction): Boolean =
        transaction.id > 0L &&
            transaction.bankCode.isNotBlank() &&
            transaction.linkedTransferGroupId == null &&
            transaction.isInternalTransfer == null

    private fun lowerBoundByTimestamp(
        sortedTransactions: List<BankTransaction>,
        timestamp: Long
    ): Int {
        var low = 0
        var high = sortedTransactions.size
        while (low < high) {
            val middle = (low + high) ushr 1
            if (sortedTransactions[middle].timestamp < timestamp) low = middle + 1 else high = middle
        }
        return low
    }

    private fun safeDistance(first: Long, second: Long): Long? = try {
        Math.subtractExact(max(first, second), min(first, second))
    } catch (_: ArithmeticException) {
        null
    }

    private fun saturatingSubtract(value: Long, nonNegativeDelta: Long): Long =
        if (value < Long.MIN_VALUE + nonNegativeDelta) Long.MIN_VALUE else value - nonNegativeDelta

    private fun saturatingAdd(value: Long, nonNegativeDelta: Long): Long =
        if (value > Long.MAX_VALUE - nonNegativeDelta) Long.MAX_VALUE else value + nonNegativeDelta

    private fun String.normalizedCode(): String = trim().uppercase(Locale.ROOT)
}
