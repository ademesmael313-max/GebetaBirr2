package com.gebetabirr.ethiopia.di

import android.content.Context
import androidx.room.Room
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.gebetabirr.ethiopia.data.local.AppDatabase
import com.gebetabirr.ethiopia.data.local.dao.BankAccountDao
import com.gebetabirr.ethiopia.data.local.dao.CryptoBalanceDao
import com.gebetabirr.ethiopia.data.local.dao.SmsReviewDao
import com.gebetabirr.ethiopia.data.local.dao.TransactionDao
import com.gebetabirr.ethiopia.data.repository.FinanceRepositoryImpl
import com.gebetabirr.ethiopia.domain.repository.FinanceRepository
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    /**
     * v1 → v2: sender/receiver (counterparty) columns on transactions. These belong to the
     * transaction record only — never to the bank account list.
     */
    private val MIGRATION_1_2 = object : Migration(1, 2) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE transactions ADD COLUMN counterpartyName TEXT")
            db.execSQL("ALTER TABLE transactions ADD COLUMN counterpartyMask TEXT")
        }
    }

    /** v2 → v3: persistent review queue for messages that need manual correction. */
    private val MIGRATION_2_3 = object : Migration(2, 3) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS sms_review (
                    id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    sender TEXT NOT NULL,
                    body TEXT NOT NULL,
                    timestamp INTEGER NOT NULL,
                    suggestedBankCode TEXT,
                    suggestedType TEXT,
                    suggestedAmount REAL,
                    reason TEXT NOT NULL,
                    fingerprint TEXT NOT NULL
                )
                """.trimIndent()
            )
            db.execSQL(
                "CREATE UNIQUE INDEX IF NOT EXISTS index_sms_review_fingerprint " +
                    "ON sms_review(fingerprint)"
            )
        }
    }

    /** v3 → v4: latest parsed crypto balance snapshots from exchange email. */
    private val MIGRATION_3_4 = object : Migration(3, 4) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS crypto_balances (
                    exchangeCode TEXT NOT NULL,
                    asset TEXT NOT NULL,
                    exchangeName TEXT NOT NULL,
                    amount TEXT NOT NULL,
                    asOfEpochMs INTEGER NOT NULL,
                    PRIMARY KEY(exchangeCode, asset)
                )
                """.trimIndent()
            )
        }
    }

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): AppDatabase {
        return Room.databaseBuilder(
            context,
            AppDatabase::class.java,
            "gebeta_birr.db"
        ).addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4).build()
    }

    @Provides
    fun provideAccountDao(db: AppDatabase): BankAccountDao = db.bankAccountDao()

    @Provides
    fun provideTransactionDao(db: AppDatabase): TransactionDao = db.transactionDao()

    @Provides
    fun provideSmsReviewDao(db: AppDatabase): SmsReviewDao = db.smsReviewDao()

    @Provides
    fun provideCryptoBalanceDao(db: AppDatabase): CryptoBalanceDao = db.cryptoBalanceDao()
}

@Module
@InstallIn(SingletonComponent::class)
abstract class RepositoryModule {

    @Binds
    @Singleton
    abstract fun bindFinanceRepository(impl: FinanceRepositoryImpl): FinanceRepository
}
