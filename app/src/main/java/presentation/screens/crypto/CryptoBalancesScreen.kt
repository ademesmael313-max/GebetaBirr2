package com.gebetabirr.ethiopia.presentation.screens.crypto

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.gebetabirr.ethiopia.R
import com.gebetabirr.ethiopia.domain.model.CryptoBalance
import com.gebetabirr.ethiopia.domain.model.CryptoExchange
import com.gebetabirr.ethiopia.domain.model.CryptoTransaction
import com.gebetabirr.ethiopia.presentation.components.PrimaryGlowingButton
import com.gebetabirr.ethiopia.presentation.components.CryptoExchangeCards
import com.gebetabirr.ethiopia.presentation.components.CryptoExchangeLogoBadge
import com.gebetabirr.ethiopia.presentation.components.CryptoTransactionCard
import com.gebetabirr.ethiopia.presentation.components.CryptoAssetSnapshot
import com.gebetabirr.ethiopia.presentation.components.GebetaElasticRefreshBox
import com.gebetabirr.ethiopia.presentation.components.RefreshStaggeredItem
import com.gebetabirr.ethiopia.presentation.components.GebetaHoldToDeleteButton
import com.gebetabirr.ethiopia.presentation.components.GebetaOdometerText
import com.gebetabirr.ethiopia.presentation.components.MorphingBadgeState
import com.gebetabirr.ethiopia.presentation.components.MorphingStatusBadge
import com.gebetabirr.ethiopia.presentation.components.SharedCardKeys
import com.gebetabirr.ethiopia.presentation.components.SharedCardTransitionContext
import com.gebetabirr.ethiopia.presentation.components.SharedCardTransitionNamespaces
import com.gebetabirr.ethiopia.presentation.components.sharedBoundsTransition
import com.gebetabirr.ethiopia.presentation.components.sharedCardShape
import com.gebetabirr.ethiopia.presentation.components.sharedElementTransition
import com.gebetabirr.ethiopia.presentation.components.summarizeCryptoBalances
import com.gebetabirr.ethiopia.presentation.theme.GebetaBirrTheme
import com.gebetabirr.ethiopia.presentation.calendar.LocalCalendarLocale
import com.gebetabirr.ethiopia.presentation.calendar.LocalCalendarSystem
import com.gebetabirr.ethiopia.util.DateUtils

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun CryptoBalancesScreen(
    viewModel: CryptoBalancesViewModel = hiltViewModel(),
    onExchangeClick: (CryptoExchange, Boolean) -> Unit = { _, _ -> },
    sharedTransition: SharedCardTransitionContext? = null
) {
    val state by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    var showClearDialog by rememberSaveable { mutableStateOf(false) }
    var showAccessibleClearConfirmation by rememberSaveable { mutableStateOf(false) }

    fun clearLocalCryptoData() {
        viewModel.clearLocalCryptoData()
        showClearDialog = false
        showAccessibleClearConfirmation = false
    }

    fun openAccessibleCryptoClearConfirmation() {
        showClearDialog = false
        showAccessibleClearConfirmation = true
    }

    val snapshotBadgeState = when {
        state.isSyncing && !state.isRefreshingActivity -> MorphingBadgeState.Syncing
        state.snapshotRefreshFailed -> MorphingBadgeState.Error
        state.refreshSummary != null -> MorphingBadgeState.Success
        else -> MorphingBadgeState.Idle
    }
    val snapshotBadgeDescription = stringResource(
        when (snapshotBadgeState) {
            MorphingBadgeState.Idle -> R.string.crypto_refresh_balances
            MorphingBadgeState.Syncing -> R.string.crypto_balance_refresh_accessibility
            MorphingBadgeState.Success -> R.string.crypto_balance_refresh_complete_accessibility
            MorphingBadgeState.Error -> R.string.crypto_balance_refresh_error_accessibility
        }
    )

    LaunchedEffect(Unit) {
        viewModel.refreshConnectionState()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.crypto_home_wallet_heading), fontWeight = FontWeight.Bold) },
                actions = {
                    if (state.connectedExchanges.isNotEmpty()) {
                        IconButton(
                            onClick = viewModel::refreshConnectedExchanges,
                            enabled = !state.isSyncing
                        ) {
                            MorphingStatusBadge(
                                state = snapshotBadgeState,
                                accessibilityDescription = snapshotBadgeDescription,
                                modifier = Modifier.size(20.dp),
                                size = 20.dp,
                                idleIcon = Icons.Default.Refresh,
                                syncingIcon = Icons.Default.Refresh,
                                hapticOnConfirmation = true
                            )
                        }
                    }
                    if (state.balances.isNotEmpty() || state.transactions.isNotEmpty()) {
                        IconButton(onClick = { showClearDialog = true }) {
                            Icon(
                                Icons.Default.DeleteOutline,
                                contentDescription = stringResource(R.string.crypto_clear_local)
                            )
                        }
                    }
                }
            )
        }
    ) { padding ->
        GebetaElasticRefreshBox(
            isRefreshing = state.isSyncing,
            onRefresh = viewModel::refreshForPullToRefresh,
            enabled = state.connectedExchanges.isNotEmpty(),
            refreshFailed = state.pullRefreshFailed,
            refreshFailureMessage = stringResource(R.string.crypto_pull_refresh_failed),
            onRetry = viewModel::refreshForPullToRefresh,
            playfulRefreshEnabled = state.playfulRefreshEnabled,
            modifier = Modifier.fillMaxSize().padding(padding)
        ) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (state.connectedExchange != null && state.connectedBalanceCount != null) {
                    item {
                        RefreshStaggeredItem(index = 0) {
                            Text(
                                stringResource(
                                    R.string.crypto_exchange_connected,
                                    state.connectedExchange!!.displayName,
                                    state.connectedBalanceCount!!
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(horizontal = 4.dp)
                            )
                        }
                    }
                }

                state.refreshSummary?.let { summary ->
                    item {
                        RefreshStaggeredItem(index = 1) {
                            Text(
                                stringResource(
                                    R.string.crypto_refresh_complete,
                                    summary.exchangesUpdated,
                                    summary.balancesFound
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(horizontal = 4.dp)
                            )
                        }
                    }
                }

                state.errorMessage?.takeIf { it.isNotBlank() }?.let { error ->
                    item {
                        RefreshStaggeredItem(index = 2) {
                            Text(
                                text = error,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier.padding(horizontal = 4.dp)
                            )
                        }
                    }
                }

                item(key = "crypto-exchange-wallet-cards") {
                    RefreshStaggeredItem(index = 3) {
                        CryptoExchangeCards(
                            balances = state.balances,
                            hidden = state.balancesHidden,
                            onExchangeClick = { exchange ->
                                onExchangeClick(exchange, state.balancesHidden)
                            },
                            connectedExchanges = state.connectedExchanges,
                            sharedTransition = sharedTransition
                        )
                    }
                }
                item {
                    RefreshStaggeredItem(index = 4) {
                        Text(
                            text = stringResource(R.string.crypto_last_updated_note),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 4.dp)
                        )
                    }
                }

                item {
                    RefreshStaggeredItem(index = 4) {
                        CryptoActivityHeader(
                            isBinanceConnected = CryptoExchange.BINANCE in state.connectedExchanges,
                            isSyncing = state.isRefreshingActivity,
                            isBusy = state.isSyncing,
                            isRefreshFailed = state.activityRefreshFailed,
                            hasRefreshResult = state.activityRefreshResult != null,
                            onRefresh = viewModel::refreshBinanceActivity
                        )
                    }
                }

                state.activityRefreshResult?.let { result ->
                    item {
                        RefreshStaggeredItem(index = 4) {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    stringResource(
                                        R.string.crypto_activity_sync_summary,
                                        result.transactions.size,
                                        result.successfulSources,
                                        result.attemptedSources
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                if (result.failedSources.isNotEmpty()) {
                                    Text(
                                        stringResource(
                                            R.string.crypto_activity_partial_warning,
                                            localizedActivitySourceNames(result.failedSources)
                                        ),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.error
                                    )
                                }
                                if (result.truncatedSources.isNotEmpty()) {
                                    Text(
                                        stringResource(
                                            R.string.crypto_activity_truncated_warning,
                                            localizedActivitySourceNames(result.truncatedSources)
                                        ),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }

                if (state.transactions.isEmpty() && CryptoExchange.BINANCE in state.connectedExchanges) {
                    item {
                        Text(
                            stringResource(R.string.crypto_activity_empty),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 4.dp)
                        )
                    }
                } else if (state.transactions.isNotEmpty()) {
                    items(state.transactions, key = CryptoTransaction::id) { transaction ->
                        RefreshStaggeredItem(index = 4) {
                            CryptoTransactionCard(
                                transaction = transaction,
                                modifier = Modifier.animateItemPlacement()
                            )
                        }
                    }
                }
            }
        }
    }

    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            title = { Text(stringResource(R.string.crypto_clear_local)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.crypto_clear_local_confirm))
                    Text(
                        stringResource(R.string.crypto_clear_hold_instruction),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    TextButton(
                        onClick = ::openAccessibleCryptoClearConfirmation,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                    ) {
                        Text(stringResource(R.string.crypto_clear_confirmation_alternative))
                    }
                }
            },
            confirmButton = {
                GebetaHoldToDeleteButton(
                    label = stringResource(R.string.crypto_clear_hold_action),
                    accessibilityDescription = stringResource(
                        R.string.crypto_clear_hold_accessibility
                    ),
                    holdInstruction = stringResource(R.string.crypto_clear_hold_instruction),
                    accessibilityActionLabel = stringResource(
                        R.string.crypto_clear_confirmation_alternative
                    ),
                    progressStateDescription = { percent ->
                        context.getString(R.string.crypto_clear_hold_progress, percent)
                    },
                    onHoldComplete = ::clearLocalCryptoData,
                    onAccessibleActivate = ::openAccessibleCryptoClearConfirmation,
                    modifier = Modifier
                        .widthIn(min = 144.dp, max = 190.dp)
                        .heightIn(min = 48.dp)
                )
            },
            dismissButton = {
                TextButton(
                    onClick = { showClearDialog = false },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }

    if (showAccessibleClearConfirmation) {
        AlertDialog(
            onDismissRequest = { showAccessibleClearConfirmation = false },
            title = { Text(stringResource(R.string.crypto_clear_local)) },
            text = { Text(stringResource(R.string.crypto_clear_local_confirm)) },
            confirmButton = {
                TextButton(
                    onClick = ::clearLocalCryptoData,
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(stringResource(R.string.crypto_clear))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showAccessibleClearConfirmation = false },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }

}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun CryptoExchangeDetailScreen(
    exchange: CryptoExchange,
    viewModel: CryptoBalancesViewModel = hiltViewModel(),
    onBack: () -> Unit,
    onManageCrypto: () -> Unit,
    sharedTransition: SharedCardTransitionContext? = null
) {
    val state by viewModel.uiState.collectAsState()

    LaunchedEffect(Unit) {
        viewModel.refreshConnectionState()
    }
    val exchangeBalances = remember(state.balances, exchange) {
        summarizeCryptoBalances(state.balances, exchange)
    }
    val exchangeTransactions = remember(state.transactions, exchange) {
        state.transactions.filter { it.exchangeCode.equals(exchange.code, ignoreCase = true) }
    }
    val isBinance = exchange == CryptoExchange.BINANCE
    val isConnected = exchange in state.connectedExchanges

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(exchange.displayName, fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
                    }
                },
                actions = {
                    IconButton(onClick = onManageCrypto) {
                        Icon(
                            Icons.Default.AccountBalanceWallet,
                            contentDescription = stringResource(R.string.crypto_balances)
                        )
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item(key = "exchange-detail-balance-${exchange.code}") {
                ExchangeBalanceCard(
                    exchange = exchange,
                    balances = exchangeBalances,
                    isConnected = isConnected,
                    hidden = state.balancesHidden,
                    sharedTransition = sharedTransition
                )
            }

            if (isBinance) {
                item(key = "exchange-detail-activity-header") {
                    CryptoActivityHeader(
                        isBinanceConnected = isConnected,
                        isSyncing = state.isRefreshingActivity,
                        isBusy = state.isSyncing,
                        isRefreshFailed = state.activityRefreshFailed,
                        hasRefreshResult = state.activityRefreshResult != null,
                        onRefresh = viewModel::refreshBinanceActivity
                    )
                }
                state.errorMessage?.takeIf(String::isNotBlank)?.let { error ->
                    item(key = "exchange-detail-activity-error") {
                        Text(
                            text = error,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
                state.activityRefreshResult?.let { result ->
                    item(key = "exchange-detail-activity-result") {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                stringResource(
                                    R.string.crypto_activity_sync_summary,
                                    result.transactions.size,
                                    result.successfulSources,
                                    result.attemptedSources
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                            if (result.failedSources.isNotEmpty()) {
                                Text(
                                    stringResource(
                                        R.string.crypto_activity_partial_warning,
                                        localizedActivitySourceNames(result.failedSources)
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                            if (result.truncatedSources.isNotEmpty()) {
                                Text(
                                    stringResource(
                                        R.string.crypto_activity_truncated_warning,
                                        localizedActivitySourceNames(result.truncatedSources)
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
                if (isConnected && exchangeTransactions.isEmpty()) {
                    item(key = "exchange-detail-activity-empty") {
                        Text(
                            stringResource(R.string.crypto_activity_empty),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else if (exchangeTransactions.isNotEmpty()) {
                    items(exchangeTransactions, key = CryptoTransaction::id) { transaction ->
                        CryptoTransactionCard(
                            transaction = transaction,
                            modifier = Modifier.animateItemPlacement()
                        )
                    }
                }
            } else {
                item(key = "exchange-detail-activity-unavailable") {
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                stringResource(
                                    R.string.crypto_exchange_transactions_heading,
                                    exchange.displayName
                                ),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                stringResource(
                                    R.string.crypto_exchange_activity_unavailable,
                                    exchange.displayName
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }

}

@Composable
private fun CryptoActivityHeader(
    isBinanceConnected: Boolean,
    isSyncing: Boolean,
    isBusy: Boolean,
    isRefreshFailed: Boolean,
    hasRefreshResult: Boolean,
    onRefresh: () -> Unit
) {
    val badgeState = when {
        isSyncing -> MorphingBadgeState.Syncing
        isRefreshFailed -> MorphingBadgeState.Error
        hasRefreshResult -> MorphingBadgeState.Success
        else -> MorphingBadgeState.Idle
    }
    val badgeDescription = stringResource(
        when (badgeState) {
            MorphingBadgeState.Idle -> R.string.crypto_activity_sync
            MorphingBadgeState.Syncing -> R.string.crypto_activity_refresh_accessibility
            MorphingBadgeState.Success -> R.string.crypto_activity_refresh_complete_accessibility
            MorphingBadgeState.Error -> R.string.crypto_activity_refresh_error_accessibility
        }
    )
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                stringResource(R.string.crypto_activity_heading),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Text(
                stringResource(R.string.crypto_activity_description),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                stringResource(R.string.crypto_activity_policy),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.error
            )
            if (isBinanceConnected) {
                PrimaryGlowingButton(
                    onClick = onRefresh,
                    enabled = !isBusy,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    MorphingStatusBadge(
                        state = badgeState,
                        accessibilityDescription = badgeDescription,
                        modifier = Modifier.size(20.dp),
                        size = 20.dp,
                        idleIcon = Icons.Default.Refresh,
                        syncingIcon = Icons.Default.Refresh,
                        containerColorOverride = if (badgeState == MorphingBadgeState.Error) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.onPrimary
                        },
                        iconColorOverride = if (badgeState == MorphingBadgeState.Error) {
                            MaterialTheme.colorScheme.onError
                        } else {
                            MaterialTheme.colorScheme.primary
                        },
                        hapticOnConfirmation = true
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        stringResource(
                            if (isSyncing) {
                                R.string.crypto_activity_syncing
                            } else {
                                R.string.crypto_activity_sync
                            }
                        )
                    )
                }
            } else {
                Text(
                    stringResource(R.string.crypto_activity_not_connected),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun localizedActivitySourceNames(sources: List<String>): String {
    val labels = mutableListOf<String>()
    if ("deposits" in sources) labels += stringResource(R.string.crypto_activity_source_deposits)
    if ("withdrawals" in sources) labels += stringResource(R.string.crypto_activity_source_withdrawals)
    if ("fiatDeposits" in sources) labels += stringResource(R.string.crypto_activity_source_fiat_deposits)
    if ("fiatWithdrawals" in sources) labels += stringResource(R.string.crypto_activity_source_fiat_withdrawals)
    if ("fiatBuys" in sources) labels += stringResource(R.string.crypto_activity_source_fiat_buys)
    if ("fiatSells" in sources) labels += stringResource(R.string.crypto_activity_source_fiat_sells)
    if ("pay" in sources) labels += stringResource(R.string.crypto_activity_source_pay)
    return labels.joinToString()
}

@Composable
private fun ExchangeBalanceCard(
    exchange: CryptoExchange,
    balances: List<CryptoAssetSnapshot>,
    isConnected: Boolean,
    hidden: Boolean,
    sharedTransition: SharedCardTransitionContext?
) {
    val cardShape = sharedCardShape(transition = sharedTransition, expanded = true)
    Card(
        modifier = Modifier.sharedBoundsTransition(
            transition = sharedTransition,
            key = SharedCardKeys.exchangeCard(
                exchange.code,
                sharedTransition?.keyNamespace ?: SharedCardTransitionNamespaces.DEFAULT
            ),
            clipShape = cardShape,
            zIndexInOverlay = 0f
        ),
        shape = cardShape,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CryptoExchangeLogoBadge(
                    exchange = exchange,
                    modifier = Modifier.size(56.dp),
                    logoModifier = Modifier.sharedElementTransition(
                        transition = sharedTransition,
                        key = SharedCardKeys.exchangeLogo(
                            exchange.code,
                            sharedTransition?.keyNamespace ?: SharedCardTransitionNamespaces.DEFAULT
                        )
                    )
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    text = exchange.displayName,
                    modifier = Modifier.sharedBoundsTransition(
                        transition = sharedTransition,
                        key = SharedCardKeys.exchangeName(
                            exchange.code,
                            sharedTransition?.keyNamespace ?: SharedCardTransitionNamespaces.DEFAULT
                        )
                    ),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }
            if (balances.isEmpty()) {
                Text(
                    stringResource(
                        if (isConnected) R.string.crypto_no_nonzero_balances
                        else R.string.crypto_exchange_not_connected
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                balances.sortedBy { it.asset }.forEachIndexed { balanceIndex, balance ->
                    key(balance.asset) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                balance.asset,
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.SemiBold
                            )
                            Spacer(Modifier.weight(1f))
                            GebetaOdometerText(
                                formattedValue = balance.amount,
                                isHidden = hidden,
                                hiddenPlaceholder = stringResource(R.string.balance_hidden_placeholder),
                                modifier = Modifier.sharedBoundsTransition(
                                    transition = sharedTransition,
                                    key = SharedCardKeys.exchangeBalance(
                                        exchange.code,
                                        balance.asset,
                                        sharedTransition?.keyNamespace ?: SharedCardTransitionNamespaces.DEFAULT
                                    )
                                ),
                                style = MaterialTheme.typography.bodyLarge.copy(
                                    fontWeight = FontWeight.Medium
                                ),
                                color = MaterialTheme.colorScheme.onSurface,
                                numericValue = balance.amount.toDoubleOrNull(),
                                staggerIndex = balanceIndex
                            )
                        }
                    }
                    Text(
                        stringResource(
                            R.string.crypto_balance_as_of,
                            DateUtils.formatDateTime(
                                balance.asOfEpochMs,
                                LocalCalendarSystem.current,
                                LocalCalendarLocale.current
                            )
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
private fun CryptoSharedTransitionPreview(
    themeMode: String,
    initiallyExpanded: Boolean
) {
    val exchange = CryptoExchange.BINANCE
    val sampleBalances = remember {
        listOf(
            CryptoBalance(
                exchangeCode = exchange.code,
                exchangeName = exchange.displayName,
                asset = "BTC",
                amount = "0.0142",
                asOfEpochMs = 1_735_689_600_000L
            ),
            CryptoBalance(
                exchangeCode = exchange.code,
                exchangeName = exchange.displayName,
                asset = "ETH",
                amount = "0.825",
                asOfEpochMs = 1_735_689_600_000L
            )
        )
    }

    GebetaBirrTheme(themeMode = themeMode) {
        var expanded by remember { mutableStateOf(initiallyExpanded) }
        SharedTransitionLayout(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
        ) {
            val sharedTransitionScope = this
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                TextButton(onClick = { expanded = !expanded }) {
                    Text(stringResource(if (expanded) R.string.back else R.string.view_detail))
                }
                AnimatedContent(
                    targetState = expanded,
                    label = "crypto-card-expansion-preview"
                ) { isExpanded ->
                    val transition = SharedCardTransitionContext(
                        sharedTransitionScope = sharedTransitionScope,
                        animatedVisibilityScope = this
                    )
                    if (isExpanded) {
                        ExchangeBalanceCard(
                            exchange = exchange,
                            balances = summarizeCryptoBalances(sampleBalances, exchange),
                            isConnected = true,
                            hidden = false,
                            sharedTransition = transition
                        )
                    } else {
                        CryptoExchangeCards(
                            balances = sampleBalances,
                            hidden = false,
                            onExchangeClick = { expanded = true },
                            connectedExchanges = setOf(exchange),
                            sharedTransition = transition
                        )
                    }
                }
            }
        }
    }
}

@Preview(name = "Exchange card · collapsed · light", showBackground = true)
@Composable
private fun ExchangeCardCollapsedLightPreview() {
    CryptoSharedTransitionPreview(themeMode = "light", initiallyExpanded = false)
}

@Preview(name = "Exchange card · expanded · light", showBackground = true)
@Composable
private fun ExchangeCardExpandedLightPreview() {
    CryptoSharedTransitionPreview(themeMode = "light", initiallyExpanded = true)
}

@Preview(name = "Exchange card · collapsed · dark", showBackground = true)
@Composable
private fun ExchangeCardCollapsedDarkPreview() {
    CryptoSharedTransitionPreview(themeMode = "dark", initiallyExpanded = false)
}

@Preview(name = "Exchange card · expanded · dark", showBackground = true)
@Composable
private fun ExchangeCardExpandedDarkPreview() {
    CryptoSharedTransitionPreview(themeMode = "dark", initiallyExpanded = true)
}
