package com.gebetabirr.ethiopia.data.local.entity

import androidx.room.Entity
import com.gebetabirr.ethiopia.domain.model.CryptoTransaction

@Entity(
    tableName = "crypto_transactions",
    primaryKeys = ["exchangeCode", "transactionId"]
)
data class CryptoTransactionEntity(
    val exchangeCode: String,
    val transactionId: String,
    val kind: String,
    val asset: String,
    val amount: String,
    val isIncoming: Boolean,
    val timestampEpochMs: Long,
    val status: String,
    val secondaryAmount: String?,
    val secondaryAsset: String?,
    val secondaryIsIncoming: Boolean?,
    val feeAmount: String?,
    val feeAsset: String?,
    val details: String?,
    val counterparty: String?
) {
    fun toDomain() = CryptoTransaction(
        id = transactionId,
        exchangeCode = exchangeCode,
        kind = kind,
        asset = asset,
        amount = amount,
        isIncoming = isIncoming,
        timestampEpochMs = timestampEpochMs,
        status = status,
        secondaryAmount = secondaryAmount,
        secondaryAsset = secondaryAsset,
        secondaryIsIncoming = secondaryIsIncoming,
        feeAmount = feeAmount,
        feeAsset = feeAsset,
        details = details,
        counterparty = counterparty
    )

    companion object {
        fun fromDomain(transaction: CryptoTransaction) = CryptoTransactionEntity(
            exchangeCode = transaction.exchangeCode,
            transactionId = transaction.id,
            kind = transaction.kind,
            asset = transaction.asset,
            amount = transaction.amount,
            isIncoming = transaction.isIncoming,
            timestampEpochMs = transaction.timestampEpochMs,
            status = transaction.status,
            secondaryAmount = transaction.secondaryAmount,
            secondaryAsset = transaction.secondaryAsset,
            secondaryIsIncoming = transaction.secondaryIsIncoming,
            feeAmount = transaction.feeAmount,
            feeAsset = transaction.feeAsset,
            details = transaction.details,
            counterparty = transaction.counterparty
        )
    }
}
