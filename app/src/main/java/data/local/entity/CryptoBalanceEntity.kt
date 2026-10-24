package com.gebetabirr.ethiopia.data.local.entity

import androidx.room.Entity
import com.gebetabirr.ethiopia.domain.model.CryptoBalance

@Entity(
    tableName = "crypto_balances",
    primaryKeys = ["exchangeCode", "asset"]
)
data class CryptoBalanceEntity(
    val exchangeCode: String,
    val asset: String,
    val exchangeName: String,
    val amount: String,
    val asOfEpochMs: Long
) {
    fun toDomain() = CryptoBalance(
        exchangeCode = exchangeCode,
        exchangeName = exchangeName,
        asset = asset,
        amount = amount,
        asOfEpochMs = asOfEpochMs
    )

    companion object {
        fun fromDomain(balance: CryptoBalance) = CryptoBalanceEntity(
            exchangeCode = balance.exchangeCode,
            asset = balance.asset,
            exchangeName = balance.exchangeName,
            amount = balance.amount,
            asOfEpochMs = balance.asOfEpochMs
        )
    }
}
