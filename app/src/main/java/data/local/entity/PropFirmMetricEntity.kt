package com.gebetabirr.ethiopia.data.local.entity

import androidx.room.Entity
import com.gebetabirr.ethiopia.domain.model.PropFirmMetric
import com.gebetabirr.ethiopia.domain.model.PropFirmMetricType

@Entity(
    tableName = "prop_firm_metrics",
    primaryKeys = ["firmCode", "accountKey", "metricType", "asOfEpochMs"]
)
data class PropFirmMetricEntity(
    val firmCode: String,
    val firmName: String,
    val accountKey: String,
    val accountLabel: String,
    val metricType: String,
    val value: String,
    val asOfEpochMs: Long
) {
    fun toDomain(): PropFirmMetric? {
        val type = PropFirmMetricType.fromKey(metricType) ?: return null
        return PropFirmMetric(
            firmCode = firmCode,
            firmName = firmName,
            accountKey = accountKey,
            accountLabel = accountLabel,
            type = type,
            value = value,
            asOfEpochMs = asOfEpochMs
        )
    }

    companion object {
        fun fromDomain(metric: PropFirmMetric) = PropFirmMetricEntity(
            firmCode = metric.firmCode,
            firmName = metric.firmName,
            accountKey = metric.accountKey,
            accountLabel = metric.accountLabel,
            metricType = metric.type.key,
            value = metric.value,
            asOfEpochMs = metric.asOfEpochMs
        )
    }
}
