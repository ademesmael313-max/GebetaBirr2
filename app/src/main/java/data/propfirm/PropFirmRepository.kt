package com.gebetabirr.ethiopia.data.propfirm

import com.gebetabirr.ethiopia.data.crypto.GmailApiClient
import com.gebetabirr.ethiopia.data.local.dao.PropFirmMetricDao
import com.gebetabirr.ethiopia.data.local.entity.PropFirmMetricEntity
import com.gebetabirr.ethiopia.domain.model.DatedPropFirmValue
import com.gebetabirr.ethiopia.domain.model.PropFirmAccountSummary
import com.gebetabirr.ethiopia.domain.model.PropFirmMetric
import com.gebetabirr.ethiopia.domain.model.PropFirmMetricType
import com.gebetabirr.ethiopia.domain.util.PropFirmEmailParser
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class PropFirmRepository @Inject constructor(
    private val gmailApiClient: GmailApiClient,
    private val metricDao: PropFirmMetricDao
) {
    val accounts: Flow<List<PropFirmAccountSummary>> = metricDao.observeAll().map { rows ->
        rows.mapNotNull(PropFirmMetricEntity::toDomain)
            .groupBy { it.firmCode to it.accountKey }
            .map { (_, metrics) -> metrics.toAccountSummary() }
            .sortedWith(compareBy(PropFirmAccountSummary::firmName, PropFirmAccountSummary::accountLabel))
    }

    suspend fun syncFromGmail(accessToken: String): PropFirmSyncSummary {
        val emails = gmailApiClient.fetchPropFirmEmails(accessToken)
        val metrics = emails.flatMap(PropFirmEmailParser::parse)
        if (metrics.isNotEmpty()) {
            metricDao.upsertAll(metrics.map(PropFirmMetricEntity::fromDomain))
        }
        val accountsFound = metrics.map { it.firmCode to it.accountKey }.distinct().size
        return PropFirmSyncSummary(
            emailsScanned = emails.size,
            metricsFound = metrics.size,
            accountsFound = accountsFound
        )
    }

    suspend fun clearLocalMetrics() = metricDao.clearAll()
}

data class PropFirmSyncSummary(
    val emailsScanned: Int,
    val metricsFound: Int,
    val accountsFound: Int
)

private fun List<PropFirmMetric>.toAccountSummary(): PropFirmAccountSummary {
    val first = first()
    fun latest(type: PropFirmMetricType): DatedPropFirmValue? =
        filter { it.type == type }
            .maxByOrNull(PropFirmMetric::asOfEpochMs)
            ?.let { DatedPropFirmValue(it.value, it.asOfEpochMs) }

    return PropFirmAccountSummary(
        firmCode = first.firmCode,
        firmName = first.firmName,
        accountKey = first.accountKey,
        accountLabel = filter { it.accountLabel.isNotBlank() }
            .maxByOrNull(PropFirmMetric::asOfEpochMs)
            ?.accountLabel
            .orEmpty(),
        balance = latest(PropFirmMetricType.BALANCE),
        equity = latest(PropFirmMetricType.EQUITY),
        profitLoss = latest(PropFirmMetricType.PROFIT_LOSS),
        payout = latest(PropFirmMetricType.PAYOUT),
        challengeStage = latest(PropFirmMetricType.CHALLENGE_STAGE),
        challengeProgress = latest(PropFirmMetricType.CHALLENGE_PROGRESS),
        profitTarget = latest(PropFirmMetricType.PROFIT_TARGET),
        tradingDays = latest(PropFirmMetricType.TRADING_DAYS),
        minimumTradingDays = latest(PropFirmMetricType.MINIMUM_TRADING_DAYS),
        dailyLossLimit = latest(PropFirmMetricType.DAILY_LOSS_LIMIT),
        overallLossLimit = latest(PropFirmMetricType.OVERALL_LOSS_LIMIT),
        currentDrawdown = latest(PropFirmMetricType.CURRENT_DRAWDOWN),
        remainingLossRoom = latest(PropFirmMetricType.REMAINING_LOSS_ROOM),
        lastUpdatedEpochMs = maxOfOrNull(PropFirmMetric::asOfEpochMs) ?: 0L
    )
}
