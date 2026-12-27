package com.gebetabirr.ethiopia.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import com.gebetabirr.ethiopia.data.local.dao.BackupPreferenceDao
import com.gebetabirr.ethiopia.data.local.dao.BankAccountDao
import com.gebetabirr.ethiopia.data.local.dao.CustomTransactionTagDao
import com.gebetabirr.ethiopia.data.local.dao.CryptoBalanceDao
import com.gebetabirr.ethiopia.data.local.dao.CryptoTransactionDao
import com.gebetabirr.ethiopia.data.local.dao.PropFirmDao
import com.gebetabirr.ethiopia.data.local.dao.SmsReviewDao
import com.gebetabirr.ethiopia.data.local.dao.TransactionDao
import com.gebetabirr.ethiopia.data.local.entity.BackupPreferenceEntity
import com.gebetabirr.ethiopia.data.local.entity.BankAccountEntity
import com.gebetabirr.ethiopia.data.local.entity.CustomTransactionTagEntity
import com.gebetabirr.ethiopia.data.local.entity.CryptoBalanceEntity
import com.gebetabirr.ethiopia.data.local.entity.CryptoTransactionEntity
import com.gebetabirr.ethiopia.data.local.entity.PropFirmAccountEntity
import com.gebetabirr.ethiopia.data.local.entity.PropFirmCertificateEntity
import com.gebetabirr.ethiopia.data.local.entity.PropFirmEventEntity
import com.gebetabirr.ethiopia.data.local.entity.PropFirmPaymentEntity
import com.gebetabirr.ethiopia.data.local.entity.SmsReviewEntity
import com.gebetabirr.ethiopia.data.local.entity.TransactionEntity

@Database(
    entities = [
        BackupPreferenceEntity::class,
        BankAccountEntity::class,
        TransactionEntity::class,
        CustomTransactionTagEntity::class,
        SmsReviewEntity::class,
        CryptoBalanceEntity::class,
        CryptoTransactionEntity::class,
        PropFirmAccountEntity::class,
        PropFirmEventEntity::class,
        PropFirmPaymentEntity::class,
        PropFirmCertificateEntity::class
    ],
    version = 19,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun backupPreferenceDao(): BackupPreferenceDao
    abstract fun bankAccountDao(): BankAccountDao
    abstract fun transactionDao(): TransactionDao
    abstract fun customTransactionTagDao(): CustomTransactionTagDao
    abstract fun smsReviewDao(): SmsReviewDao
    abstract fun cryptoBalanceDao(): CryptoBalanceDao
    abstract fun cryptoTransactionDao(): CryptoTransactionDao
    abstract fun propFirmDao(): PropFirmDao
}
