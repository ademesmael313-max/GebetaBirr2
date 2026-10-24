package com.gebetabirr.ethiopia.data.crypto

import com.gebetabirr.ethiopia.data.local.dao.CryptoBalanceDao
import com.gebetabirr.ethiopia.data.local.entity.CryptoBalanceEntity
import com.gebetabirr.ethiopia.domain.model.CryptoBalance
import com.gebetabirr.ethiopia.domain.util.CryptoBalanceEmailParser
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class CryptoBalanceRepository @Inject constructor(
    private val gmailApiClient: GmailApiClient,
    private val balanceDao: CryptoBalanceDao
) {
    val balances: Flow<List<CryptoBalance>> = balanceDao.observeAll().map { rows ->
        rows.map(CryptoBalanceEntity::toDomain)
    }

    suspend fun syncFromGmail(accessToken: String): SyncSummary {
        val emails = gmailApiClient.fetchExchangeBalanceEmails(accessToken)
        val parsedBalances = emails.flatMap(CryptoBalanceEmailParser::parse)
        if (parsedBalances.isEmpty()) {
            return SyncSummary(emailsScanned = emails.size, balancesFound = 0)
        }

        // Keep the newest message per exchange/asset and never overwrite a newer local snapshot
        // with an older email found during a later mailbox scan.
        val latestFromMail = parsedBalances
            .groupBy { it.exchangeCode to it.asset }
            .mapNotNull { (_, snapshots) -> snapshots.maxByOrNull(CryptoBalance::asOfEpochMs) }
        val existing = balanceDao.getAllOnce().associateBy { it.exchangeCode to it.asset }
        val newer = latestFromMail.filter { snapshot ->
            snapshot.asOfEpochMs >= (existing[snapshot.exchangeCode to snapshot.asset]?.asOfEpochMs ?: Long.MIN_VALUE)
        }
        if (newer.isNotEmpty()) {
            balanceDao.upsertAll(newer.map(CryptoBalanceEntity::fromDomain))
        }
        return SyncSummary(emailsScanned = emails.size, balancesFound = latestFromMail.size)
    }

    suspend fun clearLocalBalances() = balanceDao.clearAll()
}

data class SyncSummary(
    val emailsScanned: Int,
    val balancesFound: Int
)
