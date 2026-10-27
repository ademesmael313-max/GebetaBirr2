package com.gebetabirr.ethiopia.data.crypto

import com.gebetabirr.ethiopia.data.local.dao.CryptoBalanceDao
import com.gebetabirr.ethiopia.data.local.dao.CryptoTransactionDao
import com.gebetabirr.ethiopia.data.local.entity.CryptoBalanceEntity
import com.gebetabirr.ethiopia.data.local.entity.CryptoTransactionEntity
import com.gebetabirr.ethiopia.domain.model.CryptoBalance
import com.gebetabirr.ethiopia.domain.model.CryptoTransaction
import com.gebetabirr.ethiopia.domain.model.CryptoExchange
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class CryptoBalanceRepository @Inject constructor(
    private val exchangeApiClient: CryptoExchangeApiClient,
    private val credentialStore: CryptoApiCredentialStore,
    private val balanceDao: CryptoBalanceDao,
    private val transactionDao: CryptoTransactionDao
) {
    val balances: Flow<List<CryptoBalance>> = balanceDao.observeAll().map { rows ->
        rows.map(CryptoBalanceEntity::toDomain)
    }

    val transactions: Flow<List<CryptoTransaction>> = transactionDao.observeAll().map { rows ->
        rows.map(CryptoTransactionEntity::toDomain)
    }

    fun connectedExchanges(): Set<CryptoExchange> = credentialStore.connectedExchanges()

    /** Test the key first. Only save it after the exchange successfully returns a balance response. */
    suspend fun connectAndSync(
        exchange: CryptoExchange,
        credentials: CryptoApiCredentials
    ): Int {
        val balances = exchangeApiClient.fetchBalances(exchange, credentials)
        withContext(Dispatchers.IO) { credentialStore.save(exchange, credentials) }
        replaceExchangeBalances(exchange, balances)
        return balances.size
    }

    suspend fun refreshConnectedExchanges(): RefreshSummary {
        val exchanges = credentialStore.connectedExchanges().sortedBy(CryptoExchange::displayName)
        if (exchanges.isEmpty()) {
            return RefreshSummary(0, 0, emptyList())
        }

        var exchangesUpdated = 0
        var balancesFound = 0
        val failures = mutableListOf<String>()
        for (exchange in exchanges) {
            val credentials = withContext(Dispatchers.IO) { credentialStore.get(exchange) }
            if (credentials == null) {
                failures += "${exchange.displayName}: saved credentials could not be decrypted; reconnect this exchange."
                continue
            }
            try {
                val balances = exchangeApiClient.fetchBalances(exchange, credentials)
                replaceExchangeBalances(exchange, balances)
                exchangesUpdated++
                balancesFound += balances.size
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: CryptoApiException) {
                failures += "${exchange.displayName}: ${error.userMessage}"
            }
        }
        return RefreshSummary(exchangesUpdated, balancesFound, failures)
    }

    /** This explicit action is separate from balance refresh because Binance history has API weight limits. */
    suspend fun refreshBinanceTransactions(): CryptoActivityFetchResult {
        val credentials = withContext(Dispatchers.IO) {
            credentialStore.get(CryptoExchange.BINANCE)
        } ?: throw CryptoApiException("Connect Binance first to fetch transaction history.")
        val result = exchangeApiClient.fetchTransactions(CryptoExchange.BINANCE, credentials)
        if (result.successfulSources > 0 && result.transactions.isNotEmpty()) {
            transactionDao.upsertAll(result.transactions.map(CryptoTransactionEntity::fromDomain))
        }
        return result
    }

    suspend fun disconnect(exchange: CryptoExchange) = withContext(Dispatchers.IO) {
        credentialStore.remove(exchange)
    }

    suspend fun clearLocalCryptoData() {
        balanceDao.clearAll()
        transactionDao.clearAll()
    }

    private suspend fun replaceExchangeBalances(exchange: CryptoExchange, balances: List<CryptoBalance>) {
        balanceDao.replaceForExchange(exchange.code, balances.map(CryptoBalanceEntity::fromDomain))
    }
}

data class RefreshSummary(
    val exchangesUpdated: Int,
    val balancesFound: Int,
    val failures: List<String>
)
