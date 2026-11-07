package com.gebetabirr.ethiopia.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import com.gebetabirr.ethiopia.data.local.dao.BankAccountDao
import com.gebetabirr.ethiopia.data.local.dao.CryptoBalanceDao
import com.gebetabirr.ethiopia.data.local.dao.CryptoTransactionDao
import com.gebetabirr.ethiopia.data.local.dao.PropFirmMetricDao
import com.gebetabirr.ethiopia.data.local.dao.SmsReviewDao
import com.gebetabirr.ethiopia.data.local.dao.TradeJournalDao
import com.gebetabirr.ethiopia.data.local.dao.TransactionDao
import com.gebetabirr.ethiopia.data.local.entity.BankAccountEntity
import com.gebetabirr.ethiopia.data.local.entity.CryptoBalanceEntity
import com.gebetabirr.ethiopia.data.local.entity.CryptoTransactionEntity
import com.gebetabirr.ethiopia.data.local.entity.PropFirmMetricEntity
import com.gebetabirr.ethiopia.data.local.entity.SmsReviewEntity
import com.gebetabirr.ethiopia.data.local.entity.TradeJournalEntity
import com.gebetabirr.ethiopia.data.local.entity.TransactionEntity

@Database(
    entities = [
        BankAccountEntity::class,
        TransactionEntity::class,
        SmsReviewEntity::class,
        CryptoBalanceEntity::class,
        PropFirmMetricEntity::class,
        CryptoTransactionEntity::class,
        TradeJournalEntity::class
    ],
    version = 10,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun bankAccountDao(): BankAccountDao
    abstract fun transactionDao(): TransactionDao
    abstract fun smsReviewDao(): SmsReviewDao
    abstract fun cryptoBalanceDao(): CryptoBalanceDao
    abstract fun cryptoTransactionDao(): CryptoTransactionDao
    abstract fun propFirmMetricDao(): PropFirmMetricDao
    abstract fun tradeJournalDao(): TradeJournalDao
}
