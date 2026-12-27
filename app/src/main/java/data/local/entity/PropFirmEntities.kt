package com.gebetabirr.ethiopia.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * One prop-firm account. Rows are rebuilt from the classified emails on every import, so the
 * table is a projection of the imported mail rather than a hand-maintained ledger.
 */
@Entity(
    tableName = "prop_firm_accounts",
    indices = [Index(value = ["firmCode", "accountKey"], unique = true)]
)
data class PropFirmAccountEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val firmCode: String,
    /** Always non-null; uses a placeholder when the firm sent no account reference. */
    val accountKey: String,
    val accountRef: String?,
    val program: String?,
    val phase: String,
    val status: String,
    val breachRule: String?,
    val sizeUsd: Double?,
    val openedAt: Long?,
    val lastEventAt: Long?,
    val emailCount: Int
)

/** A classified prop-firm email, kept for transparency and manual review. */
@Entity(
    tableName = "prop_firm_events",
    indices = [
        Index(value = ["sourceEmailKey"], unique = true),
        Index(value = ["firmCode"]),
        Index(value = ["occurredAt"]),
        Index(value = ["emailClassification", "requiresReview"])
    ]
)
data class PropFirmEventEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val firmCode: String,
    val accountRef: String?,
    val kind: String,
    val occurredAt: Long,
    val subject: String,
    val sender: String,
    val phase: String?,
    val amountUsd: Double?,
    val ruleName: String?,
    val sourceEmailKey: String,
    @ColumnInfo(defaultValue = "''")
    val senderEmail: String = "",
    @ColumnInfo(defaultValue = "'UNKNOWN_REVIEW'")
    val emailClassification: String = "UNKNOWN_REVIEW",
    @ColumnInfo(defaultValue = "0.0")
    val confidence: Float = 0f,
    @ColumnInfo(defaultValue = "'LEGACY_UNVERIFIED'")
    val reasonTags: String = "LEGACY_UNVERIFIED",
    @ColumnInfo(defaultValue = "1")
    val requiresReview: Boolean = true
)

/** Money in or out of the prop-firm track. [amountUsd] may be null when the firm omitted it. */
@Entity(
    tableName = "prop_firm_payments",
    indices = [
        Index(value = ["sourceEmailKey"], unique = true),
        Index(value = ["firmCode"])
    ]
)
data class PropFirmPaymentEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val firmCode: String,
    val accountRef: String?,
    val kind: String,
    val amountUsd: Double?,
    val occurredAt: Long,
    val description: String,
    val sourceSubject: String,
    val sourceEmailKey: String,
    /** True when the message describes a pending/requested payout rather than a settlement. */
    val amountUnconfirmed: Boolean = false,
    /**
     * Where [amountUsd] came from, so the app can say "read from receipt.pdf" instead of letting
     * a machine-read figure look like one the user typed. Null means the firm stated it in the
     * mail itself (the pre-existing behaviour).
     */
    val amountSource: String? = null,
    @ColumnInfo(defaultValue = "'UNKNOWN_REVIEW'")
    val emailClassification: String = "UNKNOWN_REVIEW",
    @ColumnInfo(defaultValue = "0.0")
    val confidence: Float = 0f,
    @ColumnInfo(defaultValue = "'LEGACY_UNVERIFIED'")
    val reasonTags: String = "LEGACY_UNVERIFIED"
)

/** A certificate document the user explicitly linked to a prop firm. */
@Entity(
    tableName = "prop_firm_certificates",
    indices = [Index(value = ["firmCode", "uri"], unique = true)]
)
data class PropFirmCertificateEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val firmCode: String,
    val uri: String,
    val displayName: String,
    val mimeType: String,
    val importedAt: Long
)
