package com.gebetabirr.ethiopia.presentation.screens.crypto

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.gebetabirr.ethiopia.R
import com.gebetabirr.ethiopia.data.crypto.CryptoApiCredentials
import com.gebetabirr.ethiopia.domain.model.CryptoBalance
import com.gebetabirr.ethiopia.domain.model.CryptoExchange
import com.gebetabirr.ethiopia.domain.model.CryptoTransaction
import com.gebetabirr.ethiopia.presentation.components.CryptoTransactionCard
import com.gebetabirr.ethiopia.util.DateUtils

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CryptoBalancesScreen(
    viewModel: CryptoBalancesViewModel = hiltViewModel(),
    onExchangeClick: (CryptoExchange) -> Unit = {}
) {
    val state by viewModel.uiState.collectAsState()
    var showCredentialDialog by rememberSaveable { mutableStateOf(false) }
    var showClearDialog by rememberSaveable { mutableStateOf(false) }
    var exchangeToDisconnect by remember { mutableStateOf<CryptoExchange?>(null) }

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
                            Icon(
                                Icons.Default.Refresh,
                                contentDescription = stringResource(R.string.crypto_refresh_balances)
                            )
                        }
                    }
                    IconButton(
                        onClick = { showCredentialDialog = true },
                        enabled = !state.isSyncing
                    ) {
                        Icon(
                            Icons.Default.Add,
                            contentDescription = stringResource(R.string.crypto_connect_exchange)
                        )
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
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Default.AccountBalanceWallet,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = stringResource(R.string.crypto_direct_heading),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = stringResource(R.string.crypto_direct_description),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = stringResource(R.string.crypto_direct_security),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }

            item {
                Button(
                    onClick = { showCredentialDialog = true },
                    enabled = !state.isSyncing,
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    if (state.isSyncing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                        Spacer(Modifier.width(10.dp))
                    } else {
                        Icon(Icons.Default.Add, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                    }
                    Text(stringResource(R.string.crypto_connect_exchange))
                }
            }

            if (state.connectedExchange != null && state.connectedBalanceCount != null) {
                item {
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

            state.refreshSummary?.let { summary ->
                item {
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

            state.errorMessage?.takeIf { it.isNotBlank() }?.let { error ->
                item {
                    Text(
                        text = error,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )
                }
            }

            val groupedBalances = state.balances.groupBy { it.exchangeCode }
            val displayExchanges = CryptoExchange.entries.sortedBy { it.displayName }

            items(displayExchanges, key = CryptoExchange::code) { exchange ->
                ExchangeBalanceCard(
                    exchange = exchange,
                    balances = groupedBalances[exchange.code].orEmpty(),
                    isConnected = exchange in state.connectedExchanges,
                    onDisconnect = { exchangeToDisconnect = exchange },
                    onClick = { onExchangeClick(exchange) }
                )
            }
            item {
                Text(
                    text = stringResource(R.string.crypto_last_updated_note),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
            }

            item {
                CryptoActivityHeader(
                    isBinanceConnected = CryptoExchange.BINANCE in state.connectedExchanges,
                    isSyncing = state.isRefreshingActivity,
                    isBusy = state.isSyncing,
                    onConnect = { showCredentialDialog = true },
                    onRefresh = viewModel::refreshBinanceActivity
                )
            }

            state.activityRefreshResult?.let { result ->
                item {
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

            if (state.transactions.isEmpty()) {
                item {
                    Text(
                        stringResource(
                            if (CryptoExchange.BINANCE in state.connectedExchanges) {
                                R.string.crypto_activity_empty
                            } else {
                                R.string.crypto_activity_not_connected
                            }
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )
                }
            } else {
                items(state.transactions, key = CryptoTransaction::id) { transaction ->
                    CryptoTransactionCard(transaction)
                }
            }
        }
    }

    if (showCredentialDialog) {
        ExchangeConnectionDialog(
            isConnecting = state.isSyncing,
            onDismiss = { showCredentialDialog = false },
            onConnect = { exchange, credentials ->
                showCredentialDialog = false
                viewModel.connectAndSync(exchange, credentials)
            }
        )
    }

    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            title = { Text(stringResource(R.string.crypto_clear_local)) },
            text = { Text(stringResource(R.string.crypto_clear_local_confirm)) },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.clearLocalCryptoData()
                    showClearDialog = false
                }) { Text(stringResource(R.string.crypto_clear)) }
            },
            dismissButton = {
                TextButton(onClick = { showClearDialog = false }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }

    exchangeToDisconnect?.let { exchange ->
        AlertDialog(
            onDismissRequest = { exchangeToDisconnect = null },
            title = { Text(stringResource(R.string.crypto_disconnect_title, exchange.displayName)) },
            text = { Text(stringResource(R.string.crypto_disconnect_confirm)) },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.disconnect(exchange)
                    exchangeToDisconnect = null
                }) { Text(stringResource(R.string.crypto_disconnect)) }
            },
            dismissButton = {
                TextButton(onClick = { exchangeToDisconnect = null }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CryptoExchangeDetailScreen(
    exchange: CryptoExchange,
    viewModel: CryptoBalancesViewModel = hiltViewModel(),
    onBack: () -> Unit,
    onManageCrypto: () -> Unit
) {
    val state by viewModel.uiState.collectAsState()
    val exchangeBalances = remember(state.balances, exchange) {
        state.balances.filter { it.exchangeCode.equals(exchange.code, ignoreCase = true) }
    }
    val exchangeTransactions = remember(state.transactions, exchange) {
        state.transactions.filter { it.exchangeCode.equals(exchange.code, ignoreCase = true) }
    }
    val isBinance = exchange == CryptoExchange.BINANCE
    val isConnected = exchange in state.connectedExchanges
    var showCredentialDialog by rememberSaveable { mutableStateOf(false) }
    var exchangeToDisconnect by remember { mutableStateOf<CryptoExchange?>(null) }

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
                    onDisconnect = { exchangeToDisconnect = exchange }
                )
            }

            if (isBinance) {
                item(key = "exchange-detail-activity-header") {
                    CryptoActivityHeader(
                        isBinanceConnected = isConnected,
                        isSyncing = state.isRefreshingActivity,
                        isBusy = state.isSyncing,
                        onConnect = { showCredentialDialog = true },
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
                if (exchangeTransactions.isEmpty()) {
                    item(key = "exchange-detail-activity-empty") {
                        Text(
                            stringResource(
                                if (isConnected) R.string.crypto_activity_empty
                                else R.string.crypto_activity_not_connected
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    items(exchangeTransactions, key = CryptoTransaction::id) { transaction ->
                        CryptoTransactionCard(transaction)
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

    if (showCredentialDialog) {
        ExchangeConnectionDialog(
            isConnecting = state.isSyncing,
            onDismiss = { showCredentialDialog = false },
            onConnect = { connectedExchange, credentials ->
                showCredentialDialog = false
                viewModel.connectAndSync(connectedExchange, credentials)
            }
        )
    }

    exchangeToDisconnect?.let { disconnectExchange ->
        AlertDialog(
            onDismissRequest = { exchangeToDisconnect = null },
            title = { Text(stringResource(R.string.crypto_disconnect_title, disconnectExchange.displayName)) },
            text = { Text(stringResource(R.string.crypto_disconnect_confirm)) },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.disconnect(disconnectExchange)
                    exchangeToDisconnect = null
                }) { Text(stringResource(R.string.crypto_disconnect)) }
            },
            dismissButton = {
                TextButton(onClick = { exchangeToDisconnect = null }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }
}

@Composable
private fun CryptoActivityHeader(
    isBinanceConnected: Boolean,
    isSyncing: Boolean,
    isBusy: Boolean,
    onConnect: () -> Unit,
    onRefresh: () -> Unit
) {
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
            Button(
                onClick = if (isBinanceConnected) onRefresh else onConnect,
                enabled = !isBusy,
                modifier = Modifier.fillMaxWidth()
            ) {
                if (isSyncing) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.crypto_activity_syncing))
                } else {
                    Icon(Icons.Default.Refresh, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        stringResource(
                            if (isBinanceConnected) R.string.crypto_activity_sync
                            else R.string.crypto_activity_connect
                        )
                    )
                }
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
private fun ExchangeConnectionDialog(
    isConnecting: Boolean,
    onDismiss: () -> Unit,
    onConnect: (CryptoExchange, CryptoApiCredentials) -> Unit
) {
    var selectedExchange by remember { mutableStateOf(CryptoExchange.BINANCE) }
    var isExchangeMenuExpanded by remember { mutableStateOf(false) }
    var apiKey by remember { mutableStateOf("") }
    var apiSecret by remember { mutableStateOf("") }
    var passphrase by remember { mutableStateOf("") }
    val needsPassphrase = selectedExchange == CryptoExchange.OKX
    val credentialsAreValid = apiKey.isNotBlank() && apiSecret.isNotBlank() &&
        (!needsPassphrase || passphrase.isNotBlank())

    AlertDialog(
        onDismissRequest = { if (!isConnecting) onDismiss() },
        title = { Text(stringResource(R.string.crypto_connect_exchange)) },
        text = {
            Column(
                modifier = Modifier.heightIn(max = 440.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    stringResource(R.string.crypto_api_permission_help),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
                Box {
                    OutlinedButton(
                        onClick = { isExchangeMenuExpanded = true },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("${stringResource(R.string.crypto_exchange_label)}: ${selectedExchange.displayName}")
                    }
                    DropdownMenu(
                        expanded = isExchangeMenuExpanded,
                        onDismissRequest = { isExchangeMenuExpanded = false }
                    ) {
                        CryptoExchange.entries.forEach { exchange ->
                            DropdownMenuItem(
                                text = { Text(exchange.displayName) },
                                onClick = {
                                    selectedExchange = exchange
                                    isExchangeMenuExpanded = false
                                    apiKey = ""
                                    apiSecret = ""
                                    passphrase = ""
                                }
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = apiKey,
                    onValueChange = { apiKey = it.trim() },
                    label = {
                        Text(
                            stringResource(
                                if (selectedExchange == CryptoExchange.COINBASE) {
                                    R.string.crypto_coinbase_key_id
                                } else {
                                    R.string.crypto_api_key
                                }
                            )
                        )
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = apiSecret,
                    onValueChange = { apiSecret = it },
                    label = {
                        Text(
                            stringResource(
                                if (selectedExchange == CryptoExchange.COINBASE) {
                                    R.string.crypto_coinbase_private_key
                                } else {
                                    R.string.crypto_api_secret
                                }
                            )
                        )
                    },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
                    singleLine = selectedExchange != CryptoExchange.COINBASE,
                    maxLines = if (selectedExchange == CryptoExchange.COINBASE) 5 else 1,
                    modifier = Modifier.fillMaxWidth()
                )
                if (needsPassphrase) {
                    OutlinedTextField(
                        value = passphrase,
                        onValueChange = { passphrase = it },
                        label = { Text(stringResource(R.string.crypto_okx_passphrase)) },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                Text(
                    stringResource(
                        if (selectedExchange == CryptoExchange.COINBASE) {
                            R.string.crypto_coinbase_key_help
                        } else {
                            R.string.crypto_api_storage_note
                        }
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = credentialsAreValid && !isConnecting,
                onClick = {
                    onConnect(
                        selectedExchange,
                        CryptoApiCredentials(
                            apiKey = apiKey.trim(),
                            apiSecret = apiSecret.trim(),
                            passphrase = passphrase.takeIf(String::isNotBlank)?.trim()
                        )
                    )
                }
            ) {
                Text(stringResource(if (isConnecting) R.string.crypto_connecting else R.string.crypto_test_connect))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isConnecting) {
                Text(stringResource(R.string.cancel))
            }
        }
    )
}

@Composable
private fun ExchangeBalanceCard(
    exchange: CryptoExchange,
    balances: List<CryptoBalance>,
    isConnected: Boolean,
    onDisconnect: () -> Unit,
    onClick: (() -> Unit)? = null
) {
    Card(
        modifier = Modifier.clickable(enabled = onClick != null) { onClick?.invoke() },
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    exchange.displayName,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.weight(1f))
                if (isConnected) {
                    TextButton(onClick = onDisconnect) {
                        Text(stringResource(R.string.crypto_disconnect))
                    }
                }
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
                balances.sortedBy { it.asset }.forEach { balance ->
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
                        Text(
                            balance.amount,
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.Medium
                        )
                    }
                    Text(
                        stringResource(R.string.crypto_balance_as_of, DateUtils.formatDateTime(balance.asOfEpochMs)),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
