package com.gebetabirr.ethiopia.data.local.entity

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
        Index(value = ["occurredAt"])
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
    val sourceEmailKey: String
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
    /**
     * True when the email merely announced a figure rather than confirming the transfer. The row
     * is kept so nothing is lost, but it is excluded from every total until the user enters the
     * amount they actually received.
     */
    val amountUnconfirmed: Boolean = false,
    /**
     * Where [amountUsd] came from, so the app can say "read from receipt.pdf" instead of letting
     * a machine-read figure look like one the user typed. Null means the firm stated it in the
     * mail itself (the pre-existing behaviour).
     */
    val amountSource: String? = null
)
