package com.gebetabirr.ethiopia.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

/** Values whose lifetime follows the portable financial ledger and encrypted backup. */
@Entity(tableName = "backup_preferences")
data class BackupPreferenceEntity(
    @PrimaryKey
    val key: String,
    val value: String
)
