package com.gebetabirr.ethiopia.presentation.screens.crypto

import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.gebetabirr.ethiopia.R
import com.gebetabirr.ethiopia.data.crypto.CryptoApiCredentials
import com.gebetabirr.ethiopia.domain.model.CryptoBalance
import com.gebetabirr.ethiopia.domain.model.CryptoExchange
import com.gebetabirr.ethiopia.domain.model.CryptoTransaction
import com.gebetabirr.ethiopia.util.DateUtils

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CryptoBalancesScreen(
    viewModel: CryptoBalancesViewModel = hiltViewModel(),
    onBack: () -> Unit = {}
) {
    val state by viewModel.uiState.collectAsState()
    var showCredentialDialog by rememberSaveable { mutableStateOf(false) }
    var showClearDialog by rememberSaveable { mutableStateOf(false) }
    var exchangeToDisconnect by remember { mutableStateOf<CryptoExchange?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.crypto_balances), fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.back)
                        )
                    }
                },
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
            val displayExchanges = (state.connectedExchanges + groupedBalances.keys.mapNotNull { code ->
                CryptoExchange.entries.firstOrNull { it.code == code }
            }).sortedBy { it.displayName }

            if (displayExchanges.isEmpty()) {
                item {
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                Icons.Default.AccountBalanceWallet,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(34.dp)
                            )
                            Spacer(Modifier.height(10.dp))
                            Text(
                                stringResource(R.string.crypto_empty_title),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                stringResource(R.string.crypto_empty_body),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                items(displayExchanges, key = CryptoExchange::code) { exchange ->
                    ExchangeBalanceCard(
                        exchange = exchange,
                        balances = groupedBalances[exchange.code].orEmpty(),
                        isConnected = exchange in state.connectedExchanges,
                        onDisconnect = { exchangeToDisconnect = exchange }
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
                    CryptoActivityItem(transaction)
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
private fun CryptoActivityItem(transaction: CryptoTransaction) {
    val incoming = transaction.isIncoming
    val directionColor = if (incoming) {
        MaterialTheme.colorScheme.tertiary
    } else {
        MaterialTheme.colorScheme.error
    }
    val title = when (transaction.kind) {
        "deposit" -> stringResource(R.string.crypto_activity_deposit)
        "withdrawal" -> stringResource(R.string.crypto_activity_withdrawal)
        "fiat_deposit" -> stringResource(R.string.crypto_activity_fiat_deposit)
        "fiat_withdrawal" -> stringResource(R.string.crypto_activity_fiat_withdrawal)
        "fiat_buy" -> stringResource(R.string.crypto_activity_fiat_buy)
        "fiat_sell" -> stringResource(R.string.crypto_activity_fiat_sell)
        else -> stringResource(R.string.crypto_activity_binance_pay)
    }
    val amountSign = if (incoming) "+" else "−"
    val counterpartyDetail = if (transaction.counterparty.isNullOrBlank()) {
        null
    } else {
        stringResource(
            if (incoming) R.string.crypto_activity_from else R.string.crypto_activity_to,
            transaction.counterparty
        )
    }
    val feeDetail = if (!transaction.feeAmount.isNullOrBlank() && !transaction.feeAsset.isNullOrBlank()) {
        stringResource(R.string.crypto_activity_fee, transaction.feeAmount, transaction.feeAsset)
    } else {
        null
    }
    val details = listOfNotNull(
        transaction.details?.takeIf(String::isNotBlank),
        counterpartyDetail,
        feeDetail
    ).joinToString(" · ")

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .background(directionColor.copy(alpha = 0.12f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (incoming) Icons.Default.ArrowDownward else Icons.Default.ArrowUpward,
                        contentDescription = null,
                        tint = directionColor,
                        modifier = Modifier.size(19.dp)
                    )
                }
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    Text(
                        DateUtils.formatDateTime(transaction.timestampEpochMs),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    "$amountSign${transaction.amount} ${transaction.asset}",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold,
                    color = directionColor,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }

            transaction.secondaryAmount?.let { amount ->
                val secondarySign = if (transaction.secondaryIsIncoming == true) "+" else "−"
                Text(
                    "$secondarySign$amount ${transaction.secondaryAsset.orEmpty()}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 48.dp)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    stringResource(R.string.crypto_activity_status, transaction.status),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    CryptoExchange.BINANCE.displayName,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (details.isNotBlank()) {
                Text(
                    details,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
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
    onDisconnect: () -> Unit
) {
    Card(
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
                    stringResource(R.string.crypto_no_nonzero_balances),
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
