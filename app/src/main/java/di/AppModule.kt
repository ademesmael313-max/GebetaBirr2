package com.gebetabirr.ethiopia.di

import android.content.Context
import androidx.room.Room
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.gebetabirr.ethiopia.data.local.AppDatabase
import com.gebetabirr.ethiopia.data.local.dao.BankAccountDao
import com.gebetabirr.ethiopia.data.local.dao.CryptoBalanceDao
import com.gebetabirr.ethiopia.data.local.dao.CryptoTransactionDao
import com.gebetabirr.ethiopia.data.local.dao.PropFirmMetricDao
import com.gebetabirr.ethiopia.data.local.dao.SmsReviewDao
import com.gebetabirr.ethiopia.data.local.dao.TransactionDao
import com.gebetabirr.ethiopia.data.local.dao.TradeJournalDao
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

    /** v4 → v5: remove previously imported 994 package announcements. */
    private val MIGRATION_4_5 = object : Migration(4, 5) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                """
                DELETE FROM transactions
                WHERE bankCode = 'TELEBIRR'
                  AND LOWER(smsBody) LIKE '%data package%'
                  AND LOWER(smsBody) LIKE '%service offer%'
                  AND LOWER(smsBody) LIKE '%expir%'
                """.trimIndent()
            )
            db.execSQL(
                """
                DELETE FROM sms_review
                WHERE REPLACE(REPLACE(REPLACE(TRIM(sender), '+', ''), ' ', ''), '-', '')
                      IN ('994', '251994', '00251994')
                """.trimIndent()
            )
        }
    }

    /** v5 → v6: store only explicitly parsed prop-firm metrics, never email bodies. */
    private val MIGRATION_5_6 = object : Migration(5, 6) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS prop_firm_metrics (
                    firmCode TEXT NOT NULL,
                    firmName TEXT NOT NULL,
                    accountKey TEXT NOT NULL,
                    accountLabel TEXT NOT NULL,
                    metricType TEXT NOT NULL,
                    value TEXT NOT NULL,
                    asOfEpochMs INTEGER NOT NULL,
                    PRIMARY KEY(firmCode, accountKey, metricType, asOfEpochMs)
                )
                """.trimIndent()
            )
        }
    }

    /** v6 → v7: store normalized, read-only exchange activity locally without raw API payloads. */
    private val MIGRATION_6_7 = object : Migration(6, 7) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS crypto_transactions (
                    exchangeCode TEXT NOT NULL,
                    transactionId TEXT NOT NULL,
                    kind TEXT NOT NULL,
                    asset TEXT NOT NULL,
                    amount TEXT NOT NULL,
                    isIncoming INTEGER NOT NULL,
                    timestampEpochMs INTEGER NOT NULL,
                    status TEXT NOT NULL,
                    secondaryAmount TEXT,
                    secondaryAsset TEXT,
                    secondaryIsIncoming INTEGER,
                    feeAmount TEXT,
                    feeAsset TEXT,
                    details TEXT,
                    counterparty TEXT,
                    PRIMARY KEY(exchangeCode, transactionId)
                )
                """.trimIndent()
            )
        }
    }

    /** v7 → v8: local-first trading journal entries linked to optional Notion pages. */
    private val MIGRATION_7_8 = object : Migration(7, 8) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS trading_journal_entries (
                    id TEXT NOT NULL PRIMARY KEY,
                    symbol TEXT NOT NULL,
                    side TEXT NOT NULL,
                    tradeTimeEpochMs INTEGER NOT NULL,
                    entryPrice REAL,
                    exitPrice REAL,
                    lotSize REAL,
                    pnl REAL,
                    outcome TEXT NOT NULL,
                    strategy TEXT,
                    riskRewardRatio TEXT,
                    psychologyTags TEXT NOT NULL,
                    notes TEXT NOT NULL,
                    notionPageId TEXT,
                    updatedAtEpochMs INTEGER NOT NULL,
                    lastSyncedAtEpochMs INTEGER NOT NULL
                )
                """.trimIndent()
            )
            db.execSQL(
                "CREATE UNIQUE INDEX IF NOT EXISTS index_trading_journal_entries_notionPageId " +
                    "ON trading_journal_entries(notionPageId)"
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS index_trading_journal_entries_tradeTimeEpochMs " +
                    "ON trading_journal_entries(tradeTimeEpochMs)"
            )
        }
    }

    /** v8 → v9: persist app-private paths for locally attached trade screenshots. */
    private val MIGRATION_8_9 = object : Migration(8, 9) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "ALTER TABLE trading_journal_entries " +
                    "ADD COLUMN screenshotPaths TEXT NOT NULL DEFAULT ''"
            )
        }
    }

    /** v9 → v10: retain the account-holder name from transaction SMS greetings. */
    private val MIGRATION_9_10 = object : Migration(9, 10) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE transactions ADD COLUMN accountHolderName TEXT")
        }
    }

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): AppDatabase {
        return Room.databaseBuilder(
            context,
            AppDatabase::class.java,
            "gebeta_birr.db"
        ).addMigrations(
            MIGRATION_1_2,
            MIGRATION_2_3,
            MIGRATION_3_4,
            MIGRATION_4_5,
            MIGRATION_5_6,
            MIGRATION_6_7,
            MIGRATION_7_8,
            MIGRATION_8_9,
            MIGRATION_9_10
        ).build()
    }

    @Provides
    fun provideAccountDao(db: AppDatabase): BankAccountDao = db.bankAccountDao()

    @Provides
    fun provideTransactionDao(db: AppDatabase): TransactionDao = db.transactionDao()

    @Provides
    fun provideSmsReviewDao(db: AppDatabase): SmsReviewDao = db.smsReviewDao()

    @Provides
    fun provideCryptoBalanceDao(db: AppDatabase): CryptoBalanceDao = db.cryptoBalanceDao()

    @Provides
    fun provideCryptoTransactionDao(db: AppDatabase): CryptoTransactionDao = db.cryptoTransactionDao()

    @Provides
    fun providePropFirmMetricDao(db: AppDatabase): PropFirmMetricDao = db.propFirmMetricDao()

    @Provides
    fun provideTradeJournalDao(db: AppDatabase): TradeJournalDao = db.tradeJournalDao()
}

@Module
@InstallIn(SingletonComponent::class)
abstract class RepositoryModule {

    @Binds
    @Singleton
    abstract fun bindFinanceRepository(impl: FinanceRepositoryImpl): FinanceRepository
}
