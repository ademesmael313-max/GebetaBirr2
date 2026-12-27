package com.gebetabirr.ethiopia.di

import android.content.Context
import androidx.room.Room
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.gebetabirr.ethiopia.data.local.AppDatabase
import com.gebetabirr.ethiopia.data.local.dao.BankAccountDao
import com.gebetabirr.ethiopia.data.local.dao.CustomTransactionTagDao
import com.gebetabirr.ethiopia.data.local.dao.CryptoBalanceDao
import com.gebetabirr.ethiopia.data.local.dao.CryptoTransactionDao
import com.gebetabirr.ethiopia.data.local.dao.PropFirmDao
import com.gebetabirr.ethiopia.data.local.dao.SmsReviewDao
import com.gebetabirr.ethiopia.data.local.dao.TransactionDao
import com.gebetabirr.ethiopia.data.repository.FinanceRepositoryImpl
import com.gebetabirr.ethiopia.data.repository.MonthlyBudgetRepositoryImpl
import com.gebetabirr.ethiopia.data.repository.PropFirmRepositoryImpl
import com.gebetabirr.ethiopia.domain.repository.FinanceRepository
import com.gebetabirr.ethiopia.domain.repository.MonthlyBudgetRepository
import com.gebetabirr.ethiopia.domain.repository.PropFirmRepository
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

    /** v3 → v4: add local storage for exchange balance snapshots. */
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

    /** Kept as a no-op so existing installations can follow the historical v5 → v6 path. */
    private val MIGRATION_5_6 = object : Migration(5, 6) {
        override fun migrate(db: SupportSQLiteDatabase) = Unit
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

    /** No-op kept to preserve the v7 → v8 migration path for existing installations. */
    private val MIGRATION_7_8 = object : Migration(7, 8) {
        override fun migrate(db: SupportSQLiteDatabase) = Unit
    }

    /** No-op kept to preserve the v8 → v9 migration path for existing installations. */
    private val MIGRATION_8_9 = object : Migration(8, 9) {
        override fun migrate(db: SupportSQLiteDatabase) = Unit
    }

    /** v9 → v10: retain the account-holder name from transaction SMS greetings. */
    private val MIGRATION_9_10 = object : Migration(9, 10) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE transactions ADD COLUMN accountHolderName TEXT")
        }
    }

    /** Drop local tables for feature areas removed from the app. */
    private val MIGRATION_10_11 = object : Migration(10, 11) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("DROP TABLE IF EXISTS prop_firm_metrics")
        }
    }

    /**
     * v11 → v12: reintroduce prop-firm tracking as its own isolated module. These tables are a
     * projection of emails the user explicitly imported from a Google Takeout export; they are
     * never mixed into the bank-account or transaction tables.
     */
    private val MIGRATION_11_12 = object : Migration(11, 12) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS prop_firm_accounts (
                    id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    firmCode TEXT NOT NULL,
                    accountKey TEXT NOT NULL,
                    accountRef TEXT,
                    program TEXT,
                    phase TEXT NOT NULL,
                    status TEXT NOT NULL,
                    breachRule TEXT,
                    sizeUsd REAL,
                    openedAt INTEGER,
                    lastEventAt INTEGER,
                    emailCount INTEGER NOT NULL
                )
                """.trimIndent()
            )
            db.execSQL(
                "CREATE UNIQUE INDEX IF NOT EXISTS index_prop_firm_accounts_firmCode_accountKey " +
                    "ON prop_firm_accounts(firmCode, accountKey)"
            )
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS prop_firm_events (
                    id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    firmCode TEXT NOT NULL,
                    accountRef TEXT,
                    kind TEXT NOT NULL,
                    occurredAt INTEGER NOT NULL,
                    subject TEXT NOT NULL,
                    sender TEXT NOT NULL,
                    phase TEXT,
                    amountUsd REAL,
                    ruleName TEXT,
                    sourceEmailKey TEXT NOT NULL
                )
                """.trimIndent()
            )
            db.execSQL(
                "CREATE UNIQUE INDEX IF NOT EXISTS index_prop_firm_events_sourceEmailKey " +
                    "ON prop_firm_events(sourceEmailKey)"
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS index_prop_firm_events_firmCode " +
                    "ON prop_firm_events(firmCode)"
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS index_prop_firm_events_occurredAt " +
                    "ON prop_firm_events(occurredAt)"
            )
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS prop_firm_payments (
                    id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    firmCode TEXT NOT NULL,
                    accountRef TEXT,
                    kind TEXT NOT NULL,
                    amountUsd REAL,
                    occurredAt INTEGER NOT NULL,
                    description TEXT NOT NULL,
                    sourceSubject TEXT NOT NULL,
                    sourceEmailKey TEXT NOT NULL
                )
                """.trimIndent()
            )
            db.execSQL(
                "CREATE UNIQUE INDEX IF NOT EXISTS index_prop_firm_payments_sourceEmailKey " +
                    "ON prop_firm_payments(sourceEmailKey)"
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS index_prop_firm_payments_firmCode " +
                    "ON prop_firm_payments(firmCode)"
            )
        }
    }

    /**
     * v12 → v13: split marketing from money. Announced-but-unconfirmed payouts need their own
     * flag so they can be shown without being counted; existing rows were all treated as
     * confirmed, so they default to 0.
     */
    private val MIGRATION_12_13 = object : Migration(12, 13) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "ALTER TABLE prop_firm_payments " +
                    "ADD COLUMN amountUnconfirmed INTEGER NOT NULL DEFAULT 0"
            )
        }
    }

    /**
     * v13 -> v14: record where a payment amount came from. Purchase receipts arrive as a PDF
     * attachment whose price is read automatically, so that figure needs to be distinguishable
     * from one the firm typed into the email and from one the user entered by hand.
     */
    private val MIGRATION_13_14 = object : Migration(13, 14) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE prop_firm_payments ADD COLUMN amountSource TEXT")
        }
    }

    /** v14 → v15: persist explicit internal-transfer links and user overrides. */
    private val MIGRATION_14_15 = object : Migration(14, 15) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE transactions ADD COLUMN linkedTransferGroupId TEXT")
            db.execSQL("ALTER TABLE transactions ADD COLUMN isInternalTransfer INTEGER")
        }
    }

    /** v15 → v16: add local transaction tags/notes and the custom-tag registry. */
    private val MIGRATION_15_16 = object : Migration(15, 16) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE transactions ADD COLUMN categoryId TEXT")
            db.execSQL("ALTER TABLE transactions ADD COLUMN note TEXT")
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS custom_transaction_tags (
                    id TEXT NOT NULL PRIMARY KEY,
                    name TEXT NOT NULL
                )
                """.trimIndent()
            )
        }
    }

    /** v16 → v17: quarantine legacy financial rows until re-imported with the evidence-based parser. */
    private val MIGRATION_16_17 = object : Migration(16, 17) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE prop_firm_events ADD COLUMN senderEmail TEXT NOT NULL DEFAULT ''")
            db.execSQL("ALTER TABLE prop_firm_events ADD COLUMN emailClassification TEXT NOT NULL DEFAULT 'UNKNOWN_REVIEW'")
            db.execSQL("ALTER TABLE prop_firm_events ADD COLUMN confidence REAL NOT NULL DEFAULT 0.0")
            db.execSQL("ALTER TABLE prop_firm_events ADD COLUMN reasonTags TEXT NOT NULL DEFAULT 'LEGACY_UNVERIFIED'")
            db.execSQL("ALTER TABLE prop_firm_events ADD COLUMN requiresReview INTEGER NOT NULL DEFAULT 1")
            db.execSQL("ALTER TABLE prop_firm_payments ADD COLUMN emailClassification TEXT NOT NULL DEFAULT 'UNKNOWN_REVIEW'")
            db.execSQL("ALTER TABLE prop_firm_payments ADD COLUMN confidence REAL NOT NULL DEFAULT 0.0")
            db.execSQL("ALTER TABLE prop_firm_payments ADD COLUMN reasonTags TEXT NOT NULL DEFAULT 'LEGACY_UNVERIFIED'")
            db.execSQL(
                """
                UPDATE prop_firm_events SET
                    emailClassification = CASE WHEN kind = 'AD' THEN 'AD_PROMO' ELSE 'UNKNOWN_REVIEW' END,
                    confidence = CASE WHEN kind = 'AD' THEN 1.0 ELSE 0.0 END,
                    reasonTags = CASE WHEN kind = 'AD' THEN 'LEGACY_AD_PROMO' ELSE 'LEGACY_UNVERIFIED_NO_SOURCE_BODY_OR_HEADERS' END,
                    requiresReview = CASE WHEN kind = 'AD' THEN 0 ELSE 1 END
                """.trimIndent()
            )
            db.execSQL(
                "UPDATE prop_firm_payments SET emailClassification = 'UNKNOWN_REVIEW', " +
                    "confidence = 0.0, reasonTags = 'LEGACY_UNVERIFIED_NO_SOURCE_BODY_OR_HEADERS'"
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS index_prop_firm_events_emailClassification_requiresReview " +
                    "ON prop_firm_events(emailClassification, requiresReview)"
            )
        }
    }

    /** v17 → v18: keep user-selected firm certificate document references on device. */
    private val MIGRATION_17_18 = object : Migration(17, 18) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS prop_firm_certificates (
                    id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    firmCode TEXT NOT NULL,
                    uri TEXT NOT NULL,
                    displayName TEXT NOT NULL,
                    mimeType TEXT NOT NULL,
                    importedAt INTEGER NOT NULL
                )
                """.trimIndent()
            )
            db.execSQL(
                "CREATE UNIQUE INDEX IF NOT EXISTS index_prop_firm_certificates_firmCode_uri " +
                    "ON prop_firm_certificates(firmCode, uri)"
            )
        }
    }

    /** v18 → v19: move only backupable preferences into Room for atomic restore. */
    private val MIGRATION_18_19 = object : Migration(18, 19) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS backup_preferences (
                    `key` TEXT NOT NULL PRIMARY KEY,
                    value TEXT NOT NULL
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
        ).addMigrations(
            MIGRATION_1_2,
            MIGRATION_2_3,
            MIGRATION_3_4,
            MIGRATION_4_5,
            MIGRATION_5_6,
            MIGRATION_6_7,
            MIGRATION_7_8,
            MIGRATION_8_9,
            MIGRATION_9_10,
            MIGRATION_10_11,
            MIGRATION_11_12,
            MIGRATION_12_13,
            MIGRATION_13_14,
            MIGRATION_14_15,
            MIGRATION_15_16,
            MIGRATION_16_17,
            MIGRATION_17_18,
            MIGRATION_18_19
        ).build()
    }

    @Provides
    fun provideAccountDao(db: AppDatabase): BankAccountDao = db.bankAccountDao()

    @Provides
    fun provideTransactionDao(db: AppDatabase): TransactionDao = db.transactionDao()

    @Provides
    fun provideCustomTransactionTagDao(db: AppDatabase): CustomTransactionTagDao =
        db.customTransactionTagDao()

    @Provides
    fun provideSmsReviewDao(db: AppDatabase): SmsReviewDao = db.smsReviewDao()

    @Provides
    fun provideCryptoBalanceDao(db: AppDatabase): CryptoBalanceDao = db.cryptoBalanceDao()

    @Provides
    fun provideCryptoTransactionDao(db: AppDatabase): CryptoTransactionDao = db.cryptoTransactionDao()

    @Provides
    fun providePropFirmDao(db: AppDatabase): PropFirmDao = db.propFirmDao()

}

@Module
@InstallIn(SingletonComponent::class)
abstract class RepositoryModule {

    @Binds
    @Singleton
    abstract fun bindFinanceRepository(impl: FinanceRepositoryImpl): FinanceRepository

    @Binds
    @Singleton
    abstract fun bindPropFirmRepository(impl: PropFirmRepositoryImpl): PropFirmRepository

    @Binds
    @Singleton
    abstract fun bindMonthlyBudgetRepository(
        impl: MonthlyBudgetRepositoryImpl
    ): MonthlyBudgetRepository
}
