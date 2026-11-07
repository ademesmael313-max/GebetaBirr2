package com.gebetabirr.ethiopia.presentation.screens.tradingjournal

import android.app.DatePickerDialog
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.ShowChart
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenu
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.gebetabirr.ethiopia.R
import com.gebetabirr.ethiopia.data.notion.MAX_TRADE_SCREENSHOTS
import com.gebetabirr.ethiopia.data.notion.TradeJournalOptions
import com.gebetabirr.ethiopia.domain.model.TradeJournalEntry
import com.gebetabirr.ethiopia.domain.model.TradeOutcome
import com.gebetabirr.ethiopia.domain.model.TradeSide
import com.gebetabirr.ethiopia.domain.util.TradeJournalAnalytics
import com.gebetabirr.ethiopia.domain.util.TradeJournalStats
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private enum class JournalPeriod { WEEK, MONTH, ALL }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TradeJournalScreen(
    viewModel: TradeJournalViewModel,
    onBack: () -> Unit
) {
    val state by viewModel.uiState.collectAsState()
    var period by rememberSaveable { mutableStateOf(JournalPeriod.WEEK) }
    var periodOffset by rememberSaveable { mutableStateOf(0) }
    var selectedPair by rememberSaveable { mutableStateOf(ALL_PAIRS_FILTER) }
    var editingEntry by remember { mutableStateOf<TradeJournalEntry?>(null) }
    var showEditor by rememberSaveable { mutableStateOf(false) }
    var isSavingTrade by rememberSaveable { mutableStateOf(false) }
    var editorSaveError by remember { mutableStateOf<String?>(null) }
    var showConnectDialog by rememberSaveable { mutableStateOf(false) }
    var showConnectionDetails by rememberSaveable { mutableStateOf(false) }
    var showDisconnectConfirm by rememberSaveable { mutableStateOf(false) }
    var integrationToken by remember { mutableStateOf("") }
    var databaseId by rememberSaveable { mutableStateOf("") }

    val now = System.currentTimeMillis()
    val periodReference = Calendar.getInstance().apply {
        timeInMillis = now
        when (period) {
            JournalPeriod.WEEK -> add(Calendar.DAY_OF_YEAR, periodOffset * 7)
            JournalPeriod.MONTH -> add(Calendar.MONTH, periodOffset)
            JournalPeriod.ALL -> Unit
        }
    }.timeInMillis
    val window = when (period) {
        JournalPeriod.WEEK -> TradeJournalAnalytics.weekWindow(periodReference)
        JournalPeriod.MONTH -> TradeJournalAnalytics.monthWindow(periodReference)
        JournalPeriod.ALL -> TradeJournalAnalytics.allTimeWindow()
    }
    val periodEntries = state.entries.filter { window.contains(it.tradeTimeEpochMs) }
    val filteredEntries = (if (selectedPair == ALL_PAIRS_FILTER) {
        periodEntries
    } else {
        periodEntries.filter { it.symbol == selectedPair }
    }).sortedByDescending { it.tradeTimeEpochMs }
    val stats = TradeJournalAnalytics.calculate(filteredEntries, window)
    val pairFilters = (state.options.pairs + periodEntries.map { it.symbol })
        .filter(String::isNotBlank)
        .distinct()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.trade_journal_title), fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
                    }
                },
                actions = {
                    IconButton(
                        onClick = {
                            if (state.isConnected) viewModel.sync() else showConnectDialog = true
                        },
                        enabled = !state.isSyncing
                    ) {
                        if (state.isSyncing) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Rounded.Refresh, contentDescription = stringResource(R.string.trade_journal_sync))
                        }
                    }
                    IconButton(
                        onClick = {
                            if (state.isConnected) showConnectionDetails = true else showConnectDialog = true
                        }
                    ) {
                        Icon(Icons.Rounded.Settings, contentDescription = stringResource(R.string.trade_journal_settings))
                    }
                }
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = {
                    editingEntry = null
                    editorSaveError = null
                    showEditor = true
                },
                icon = { Icon(Icons.Rounded.Add, contentDescription = null) },
                text = { Text(stringResource(R.string.trade_journal_add)) }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PeriodChip(
                        selected = period == JournalPeriod.WEEK,
                        label = stringResource(R.string.trade_journal_week),
                        onClick = {
                            period = JournalPeriod.WEEK
                            periodOffset = 0
                        }
                    )
                    PeriodChip(
                        selected = period == JournalPeriod.MONTH,
                        label = stringResource(R.string.trade_journal_month),
                        onClick = {
                            period = JournalPeriod.MONTH
                            periodOffset = 0
                        }
                    )
                    PeriodChip(
                        selected = period == JournalPeriod.ALL,
                        label = stringResource(R.string.trade_journal_all),
                        onClick = {
                            period = JournalPeriod.ALL
                            periodOffset = 0
                        }
                    )
                }
            }

            if (period != JournalPeriod.ALL) {
                item(key = "journal-period-navigation") {
                    val periodLabel = when (period) {
                        JournalPeriod.WEEK -> if (periodOffset == 0) {
                            stringResource(R.string.trade_journal_week)
                        } else {
                            stringResource(
                                R.string.trade_journal_week_of,
                                SimpleDateFormat("MMM d", Locale.getDefault()).format(Date(window.startInclusive))
                            )
                        }
                        JournalPeriod.MONTH -> if (periodOffset == 0) {
                            stringResource(R.string.trade_journal_month)
                        } else {
                            SimpleDateFormat("MMMM yyyy", Locale.getDefault()).format(Date(window.startInclusive))
                        }
                        JournalPeriod.ALL -> ""
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        IconButton(onClick = { periodOffset-- }) {
                            Icon(
                                Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = stringResource(R.string.trade_journal_previous_period)
                            )
                        }
                        Text(
                            periodLabel,
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        IconButton(
                            onClick = { periodOffset = (periodOffset + 1).coerceAtMost(0) },
                            enabled = periodOffset < 0
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.ArrowForward,
                                contentDescription = stringResource(R.string.trade_journal_next_period)
                            )
                        }
                    }
                }
            }

            if (!state.isConnected) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth().clickable { showConnectDialog = true },
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
                    ) {
                        Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                            Text(
                                stringResource(R.string.trade_journal_not_connected),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                stringResource(R.string.trade_journal_connect_hint),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                    }
                }
            } else {
                item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Rounded.ShowChart,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            stringResource(R.string.trade_journal_connected),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            stringResource(R.string.trade_journal_local_first),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            state.syncSummary?.let { summary ->
                item {
                    Text(
                        stringResource(
                            R.string.trade_journal_sync_success,
                            summary.created,
                            summary.imported,
                            summary.updated
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
            state.message?.let { message ->
                item {
                    Text(
                        message,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }

            item {
                SummaryCard(stats = stats)
            }

            item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    StatTile(
                        label = stringResource(R.string.trade_journal_closed_trades),
                        value = stats.closedTrades.toString(),
                        modifier = Modifier.weight(1f)
                    )
                    StatTile(
                        label = stringResource(R.string.trade_journal_profit_factor),
                        value = profitFactorText(stats.profitFactor),
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    StatTile(
                        label = stringResource(R.string.trade_journal_avg_win),
                        value = stats.averageWin?.let(::formatMoney) ?: "—",
                        modifier = Modifier.weight(1f),
                        accent = MaterialTheme.colorScheme.tertiary
                    )
                    StatTile(
                        label = stringResource(R.string.trade_journal_avg_loss),
                        value = stats.averageLoss?.let { formatMoney(-it) } ?: "—",
                        modifier = Modifier.weight(1f),
                        accent = MaterialTheme.colorScheme.error
                    )
                }
            }

            item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    val streak = stats.currentStreak?.let { streak ->
                        "${streak.count}${if (streak.outcome == TradeOutcome.WIN) "W" else "L"}"
                    } ?: "—"
                    StatTile(
                        label = stringResource(R.string.trade_journal_current_streak),
                        value = streak,
                        modifier = Modifier.weight(1f)
                    )
                    StatTile(
                        label = stringResource(R.string.trade_journal_win_loss_be),
                        value = "${stats.wins} / ${stats.losses} / ${stats.breakeven}",
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            val bestPair = bestGroup(filteredEntries, TradeJournalEntry::symbol)
            if (bestPair != null) {
                item {
                    Text(
                        stringResource(R.string.trade_journal_best_pair, bestPair.first, formatMoney(bestPair.second)),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            item {
                Text(
                    stringResource(R.string.trade_journal_win_rate_note),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (pairFilters.isNotEmpty()) {
                item {
                    Text(
                        stringResource(R.string.trade_journal_filter_pair),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = selectedPair == ALL_PAIRS_FILTER,
                            onClick = { selectedPair = ALL_PAIRS_FILTER },
                            label = { Text(stringResource(R.string.trade_journal_filter_all)) }
                        )
                        pairFilters.forEach { pair ->
                            FilterChip(
                                selected = selectedPair == pair,
                                onClick = { selectedPair = pair },
                                label = { Text(pair) }
                            )
                        }
                    }
                }
            }

            item {
                Text(
                    stringResource(R.string.trade_journal_trades),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }
            if (filteredEntries.isEmpty()) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Text(
                            stringResource(R.string.trade_journal_empty),
                            modifier = Modifier.fillMaxWidth().padding(22.dp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            } else {
                items(filteredEntries, key = TradeJournalEntry::id) { trade ->
                    TradeEntryCard(
                        entry = trade,
                        onClick = {
                            editingEntry = trade
                            editorSaveError = null
                            showEditor = true
                        }
                    )
                }
            }
        }
    }

    if (showEditor) {
        TradeEditorDialog(
            initial = editingEntry,
            options = state.options,
            isSaving = isSavingTrade,
            saveError = editorSaveError,
            onImportScreenshot = viewModel::importScreenshot,
            onDiscardScreenshots = viewModel::discardScreenshots,
            onDismiss = { if (!isSavingTrade) showEditor = false },
            onSave = { entry ->
                isSavingTrade = true
                editorSaveError = null
                viewModel.save(entry) { errorMessage ->
                    isSavingTrade = false
                    editorSaveError = errorMessage
                    if (errorMessage == null) showEditor = false
                }
            }
        )
    }

    if (showConnectDialog) {
        NotionConnectDialog(
            token = integrationToken,
            onTokenChange = { integrationToken = it },
            databaseId = databaseId,
            onDatabaseIdChange = { databaseId = it },
            error = state.connectError,
            connecting = state.isConnecting,
            onDismiss = {
                showConnectDialog = false
                integrationToken = ""
                viewModel.clearMessage()
            },
            onConnect = {
                viewModel.connect(integrationToken, databaseId) { success ->
                    if (success) {
                        showConnectDialog = false
                        integrationToken = ""
                        databaseId = ""
                    }
                }
            }
        )
    }

    if (showConnectionDetails) {
        AlertDialog(
            onDismissRequest = { showConnectionDetails = false },
            title = { Text(stringResource(R.string.trade_journal_connected)) },
            text = { Text(stringResource(R.string.trade_journal_connection_details)) },
            confirmButton = {
                TextButton(onClick = {
                    showConnectionDetails = false
                    showConnectDialog = true
                }) { Text(stringResource(R.string.trade_journal_change_connection)) }
            },
            dismissButton = {
                TextButton(onClick = {
                    showConnectionDetails = false
                    showDisconnectConfirm = true
                }) { Text(stringResource(R.string.trade_journal_disconnect)) }
            }
        )
    }

    if (showDisconnectConfirm) {
        AlertDialog(
            onDismissRequest = { showDisconnectConfirm = false },
            title = { Text(stringResource(R.string.trade_journal_disconnect)) },
            text = { Text(stringResource(R.string.trade_journal_disconnect_confirm)) },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.disconnect()
                    showDisconnectConfirm = false
                }) { Text(stringResource(R.string.trade_journal_disconnect)) }
            },
            dismissButton = {
                TextButton(onClick = { showDisconnectConfirm = false }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }
}

@Composable
private fun PeriodChip(selected: Boolean, label: String, onClick: () -> Unit) {
    FilterChip(selected = selected, onClick = onClick, label = { Text(label) })
}

@Composable
private fun SummaryCard(stats: TradeJournalStats) {
    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(18.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    stringResource(R.string.trade_journal_pnl),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.75f)
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    formatMoney(stats.pnl),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = when {
                        stats.pnl > 0.0 -> Color(0xFF16865B)
                        stats.pnl < 0.0 -> MaterialTheme.colorScheme.error
                        else -> MaterialTheme.colorScheme.onPrimaryContainer
                    },
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.65f)
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalAlignment = Alignment.End
                ) {
                    Text(
                        stringResource(R.string.trade_journal_win_rate),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        stats.winRatePercent?.let { String.format(Locale.US, "%.1f%%", it) } ?: "—",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun StatTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    accent: Color = MaterialTheme.colorScheme.primary
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(17.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.12f)),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(13.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Text(
                label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = accent,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun TradeEntryCard(entry: TradeJournalEntry, onClick: () -> Unit) {
    val outcomeColor = when (entry.outcome) {
        TradeOutcome.WIN -> MaterialTheme.colorScheme.tertiary
        TradeOutcome.LOSS -> MaterialTheme.colorScheme.error
        TradeOutcome.BREAKEVEN -> MaterialTheme.colorScheme.onSurfaceVariant
        TradeOutcome.OPEN -> MaterialTheme.colorScheme.primary
    }
    val outcomeLabel = when (entry.outcome) {
        TradeOutcome.WIN -> stringResource(R.string.trade_journal_result_win)
        TradeOutcome.LOSS -> stringResource(R.string.trade_journal_result_loss)
        TradeOutcome.BREAKEVEN -> stringResource(R.string.trade_journal_result_breakeven)
        TradeOutcome.OPEN -> stringResource(R.string.trade_journal_result_open)
    }
    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(shape = RoundedCornerShape(13.dp), color = outcomeColor.copy(alpha = 0.13f)) {
                Icon(
                    Icons.Rounded.ShowChart,
                    contentDescription = null,
                    tint = outcomeColor,
                    modifier = Modifier.padding(10.dp).size(20.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    "${entry.symbol} • ${if (entry.side == TradeSide.LONG) stringResource(R.string.trade_journal_long) else stringResource(R.string.trade_journal_short)}",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    formatTradeDate(entry.tradeTimeEpochMs),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                entry.strategy?.takeIf(String::isNotBlank)?.let { strategy ->
                    Text(
                        strategy,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (entry.screenshotPaths.isNotEmpty()) {
                    Text(
                        stringResource(R.string.trade_journal_screenshots_count, entry.screenshotPaths.size),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    entry.pnl?.let(::formatMoney) ?: "—",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = outcomeColor,
                    maxLines = 1,
                    softWrap = false
                )
                Text(outcomeLabel, style = MaterialTheme.typography.labelSmall, color = outcomeColor)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TradeEditorDialog(
    initial: TradeJournalEntry?,
    options: TradeJournalOptions,
    isSaving: Boolean,
    saveError: String?,
    onImportScreenshot: suspend (Uri) -> String,
    onDiscardScreenshots: (Collection<String>) -> Unit,
    onDismiss: () -> Unit,
    onSave: (TradeJournalEntry) -> Unit
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val screenshotPaths = remember(initial?.id) {
        mutableStateListOf<String>().apply { addAll(initial?.screenshotPaths.orEmpty()) }
    }
    val newlyImportedPaths = remember(initial?.id) { mutableStateListOf<String>() }
    var isImportingScreenshots by remember(initial?.id) { mutableStateOf(false) }
    var screenshotError by remember(initial?.id) { mutableStateOf<String?>(null) }
    val screenshotPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            coroutineScope.launch {
                val availableSlots = (MAX_TRADE_SCREENSHOTS - screenshotPaths.size).coerceAtLeast(0)
                if (availableSlots == 0) {
                    screenshotError = context.getString(R.string.trade_journal_screenshot_limit)
                } else {
                    isImportingScreenshots = true
                    screenshotError = null
                    var firstError: String? = null
                    try {
                        for (uri in uris.take(availableSlots)) {
                            try {
                                val path = onImportScreenshot(uri)
                                screenshotPaths.add(path)
                                newlyImportedPaths.add(path)
                            } catch (error: Exception) {
                                if (error is kotlinx.coroutines.CancellationException) throw error
                                if (firstError == null) {
                                    firstError = error.message
                                        ?: context.getString(R.string.trade_journal_screenshot_import_error)
                                }
                            }
                        }
                        if (uris.size > availableSlots) {
                            firstError = context.getString(R.string.trade_journal_screenshot_limit)
                        }
                    } finally {
                        isImportingScreenshots = false
                        screenshotError = firstError
                    }
                }
            }
        }
    }
    fun dismissEditor() {
        if (isSaving || isImportingScreenshots) return
        onDiscardScreenshots(newlyImportedPaths.toList())
        onDismiss()
    }
    val pairs = (options.pairs + listOfNotNull(initial?.symbol)).distinct().ifEmpty {
        listOf("USDCAD", "EURUSD", "US30", "GBPUSD", "XAUUSD")
    }
    val strategies = (options.strategies + listOfNotNull(initial?.strategy)).distinct()
    val psychologyOptions = (options.psychologyTags + initial?.psychologyTags.orEmpty()).distinct()
    var symbol by rememberSaveable(initial?.id) { mutableStateOf(initial?.symbol ?: pairs.firstOrNull().orEmpty()) }
    var pairExpanded by remember { mutableStateOf(false) }
    var strategy by rememberSaveable(initial?.id) { mutableStateOf(initial?.strategy.orEmpty()) }
    var strategyExpanded by remember { mutableStateOf(false) }
    var outcome by rememberSaveable(initial?.id) { mutableStateOf(initial?.outcome ?: TradeOutcome.OPEN) }
    var outcomeExpanded by remember { mutableStateOf(false) }
    var side by rememberSaveable(initial?.id) { mutableStateOf(initial?.side ?: TradeSide.LONG) }
    var tradeTime by rememberSaveable(initial?.id) { mutableStateOf(initial?.tradeTimeEpochMs ?: System.currentTimeMillis()) }
    var entryPrice by rememberSaveable(initial?.id) { mutableStateOf(initial?.entryPrice?.toEditableNumber().orEmpty()) }
    var exitPrice by rememberSaveable(initial?.id) { mutableStateOf(initial?.exitPrice?.toEditableNumber().orEmpty()) }
    var lotSize by rememberSaveable(initial?.id) { mutableStateOf(initial?.lotSize?.toEditableNumber().orEmpty()) }
    var pnl by rememberSaveable(initial?.id) { mutableStateOf(initial?.pnl?.toEditableNumber().orEmpty()) }
    var riskReward by rememberSaveable(initial?.id) { mutableStateOf(initial?.riskRewardRatio.orEmpty()) }
    var notes by rememberSaveable(initial?.id) { mutableStateOf(initial?.notes.orEmpty()) }
    val selectedPsychology = remember(initial?.id) {
        mutableStateListOf<String>().apply { addAll(initial?.psychologyTags.orEmpty()) }
    }
    var validationError by remember { mutableStateOf(false) }
    val outcomes = listOf(TradeOutcome.OPEN, TradeOutcome.WIN, TradeOutcome.LOSS, TradeOutcome.BREAKEVEN)
    val numbersValid = listOf(entryPrice, exitPrice, lotSize, pnl).all { it.isBlank() || it.toDoubleOrNull() != null }

    AlertDialog(
        onDismissRequest = ::dismissEditor,
        title = {
            Text(
                stringResource(if (initial == null) R.string.trade_journal_add else R.string.trade_journal_edit),
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier.heightIn(max = 560.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ExposedDropdownMenuBox(
                    expanded = pairExpanded,
                    onExpandedChange = { pairExpanded = !pairExpanded }
                ) {
                    OutlinedTextField(
                        value = symbol,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text(stringResource(R.string.trade_journal_pair)) },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = pairExpanded) },
                        modifier = Modifier.fillMaxWidth().menuAnchor()
                    )
                    ExposedDropdownMenu(
                        expanded = pairExpanded,
                        onDismissRequest = { pairExpanded = false }
                    ) {
                        pairs.forEach { pair ->
                            DropdownMenuItem(
                                text = { Text(pair) },
                                onClick = {
                                    symbol = pair
                                    pairExpanded = false
                                }
                            )
                        }
                    }
                }

                Text(stringResource(R.string.trade_journal_side), style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = side == TradeSide.LONG,
                        onClick = { side = TradeSide.LONG },
                        label = { Text(stringResource(R.string.trade_journal_long)) }
                    )
                    FilterChip(
                        selected = side == TradeSide.SHORT,
                        onClick = { side = TradeSide.SHORT },
                        label = { Text(stringResource(R.string.trade_journal_short)) }
                    )
                }

                OutlinedButton(
                    onClick = {
                        val calendar = Calendar.getInstance().apply { timeInMillis = tradeTime }
                        DatePickerDialog(
                            context,
                            { _, year, month, day ->
                                tradeTime = Calendar.getInstance().apply {
                                    timeInMillis = tradeTime
                                    set(Calendar.YEAR, year)
                                    set(Calendar.MONTH, month)
                                    set(Calendar.DAY_OF_MONTH, day)
                                }.timeInMillis
                            },
                            calendar.get(Calendar.YEAR),
                            calendar.get(Calendar.MONTH),
                            calendar.get(Calendar.DAY_OF_MONTH)
                        ).show()
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("${stringResource(R.string.trade_journal_date)} • ${formatTradeDate(tradeTime)}")
                }

                NumberField(
                    value = entryPrice,
                    onValueChange = { entryPrice = it },
                    label = stringResource(R.string.trade_journal_entry_price)
                )
                NumberField(
                    value = exitPrice,
                    onValueChange = { exitPrice = it },
                    label = stringResource(R.string.trade_journal_exit_price)
                )
                NumberField(
                    value = lotSize,
                    onValueChange = { lotSize = it },
                    label = stringResource(R.string.trade_journal_lot_size)
                )
                NumberField(
                    value = pnl,
                    onValueChange = { pnl = it },
                    label = stringResource(R.string.trade_journal_pnl)
                )

                ExposedDropdownMenuBox(
                    expanded = outcomeExpanded,
                    onExpandedChange = { outcomeExpanded = !outcomeExpanded }
                ) {
                    OutlinedTextField(
                        value = outcome.label(),
                        onValueChange = {},
                        readOnly = true,
                        label = { Text(stringResource(R.string.trade_journal_result)) },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = outcomeExpanded) },
                        modifier = Modifier.fillMaxWidth().menuAnchor()
                    )
                    ExposedDropdownMenu(
                        expanded = outcomeExpanded,
                        onDismissRequest = { outcomeExpanded = false }
                    ) {
                        outcomes.forEach { result ->
                            DropdownMenuItem(
                                text = { Text(result.label()) },
                                onClick = {
                                    outcome = result
                                    outcomeExpanded = false
                                }
                            )
                        }
                    }
                }

                ExposedDropdownMenuBox(
                    expanded = strategyExpanded,
                    onExpandedChange = { strategyExpanded = !strategyExpanded }
                ) {
                    OutlinedTextField(
                        value = if (strategy.isBlank()) stringResource(R.string.trade_journal_no_strategy) else strategy,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text(stringResource(R.string.trade_journal_strategy)) },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = strategyExpanded) },
                        modifier = Modifier.fillMaxWidth().menuAnchor()
                    )
                    ExposedDropdownMenu(
                        expanded = strategyExpanded,
                        onDismissRequest = { strategyExpanded = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.trade_journal_no_strategy)) },
                            onClick = {
                                strategy = ""
                                strategyExpanded = false
                            }
                        )
                        strategies.forEach { item ->
                            DropdownMenuItem(
                                text = { Text(item) },
                                onClick = {
                                    strategy = item
                                    strategyExpanded = false
                                }
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = riskReward,
                    onValueChange = { riskReward = it },
                    label = { Text(stringResource(R.string.trade_journal_risk_reward)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Text(stringResource(R.string.trade_journal_psychology), style = MaterialTheme.typography.labelLarge)
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    psychologyOptions.forEach { tag ->
                        FilterChip(
                            selected = tag in selectedPsychology,
                            onClick = {
                                if (tag in selectedPsychology) selectedPsychology.remove(tag)
                                else selectedPsychology.add(tag)
                            },
                            label = { Text(tag) }
                        )
                    }
                }

                Text(
                    stringResource(R.string.trade_journal_screenshots),
                    style = MaterialTheme.typography.labelLarge
                )
                Text(
                    stringResource(R.string.trade_journal_screenshots_privacy_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (screenshotPaths.isNotEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        screenshotPaths.toList().forEachIndexed { index, path ->
                            Column(
                                modifier = Modifier.width(112.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(112.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(MaterialTheme.colorScheme.surfaceVariant)
                                ) {
                                    ScreenshotThumbnail(path, Modifier.fillMaxSize())
                                    Surface(
                                        modifier = Modifier.align(Alignment.TopEnd).padding(3.dp),
                                        shape = CircleShape,
                                        color = Color.Black.copy(alpha = 0.62f)
                                    ) {
                                        IconButton(
                                            onClick = {
                                                screenshotPaths.remove(path)
                                                if (newlyImportedPaths.remove(path)) {
                                                    onDiscardScreenshots(listOf(path))
                                                }
                                            },
                                            enabled = !isSaving,
                                            modifier = Modifier.size(30.dp)
                                        ) {
                                            Icon(
                                                Icons.Rounded.Close,
                                                contentDescription = stringResource(R.string.trade_journal_remove_screenshot),
                                                tint = Color.White,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }
                                Text(
                                    stringResource(R.string.trade_journal_screenshot_number, index + 1),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
                OutlinedButton(
                    onClick = { screenshotPicker.launch(arrayOf("image/*")) },
                    enabled = screenshotPaths.size < MAX_TRADE_SCREENSHOTS && !isImportingScreenshots && !isSaving,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (isImportingScreenshots) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Rounded.AttachFile, contentDescription = null)
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.trade_journal_add_screenshot))
                }
                if (screenshotError != null) {
                    Text(
                        screenshotError.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
                saveError?.let { error ->
                    Text(
                        error,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }

                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text(stringResource(R.string.trade_journal_notes)) },
                    minLines = 3,
                    maxLines = 5,
                    modifier = Modifier.fillMaxWidth()
                )
                if (validationError) {
                    Text(
                        stringResource(R.string.trade_journal_validation),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            Button(
                enabled = symbol.isNotBlank() && !isSaving && !isImportingScreenshots,
                onClick = {
                    if (symbol.isBlank() || !numbersValid) {
                        validationError = true
                    } else {
                        onSave(
                            TradeJournalEntry(
                                id = initial?.id ?: java.util.UUID.randomUUID().toString(),
                                symbol = symbol.trim(),
                                side = side,
                                tradeTimeEpochMs = tradeTime,
                                entryPrice = entryPrice.toNullableDouble(),
                                exitPrice = exitPrice.toNullableDouble(),
                                lotSize = lotSize.toNullableDouble(),
                                pnl = pnl.toNullableDouble(),
                                outcome = outcome,
                                strategy = strategy.takeIf(String::isNotBlank),
                                riskRewardRatio = riskReward.takeIf(String::isNotBlank),
                                psychologyTags = selectedPsychology.toList(),
                                notes = notes.trim(),
                                screenshotPaths = screenshotPaths.toList(),
                                notionPageId = initial?.notionPageId,
                                updatedAtEpochMs = System.currentTimeMillis(),
                                lastSyncedAtEpochMs = initial?.lastSyncedAtEpochMs ?: 0L
                            )
                        )
                    }
                }
            ) {
                if (isSaving) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                } else {
                    Text(stringResource(R.string.trade_journal_save))
                }
            }
        },
        dismissButton = {
            TextButton(
                onClick = ::dismissEditor,
                enabled = !isSaving && !isImportingScreenshots
            ) { Text(stringResource(R.string.cancel)) }
        }
    )
}

@Composable
private fun ScreenshotThumbnail(path: String, modifier: Modifier = Modifier) {
    val bitmap by produceState<ImageBitmap?>(initialValue = null, key1 = path) {
        value = withContext(Dispatchers.IO) { decodeScreenshotThumbnail(path) }
    }
    if (bitmap != null) {
        Image(
            bitmap = bitmap!!,
            contentDescription = stringResource(R.string.trade_journal_screenshot_preview),
            modifier = modifier,
            contentScale = ContentScale.Crop
        )
    } else {
        Box(modifier, contentAlignment = Alignment.Center) {
            Icon(
                Icons.Rounded.AttachFile,
                contentDescription = stringResource(R.string.trade_journal_screenshot_preview),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

private fun decodeScreenshotThumbnail(path: String): ImageBitmap? = runCatching {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(path, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
        null
    } else {
        var sampleSize = 1
        while (maxOf(bounds.outWidth / sampleSize, bounds.outHeight / sampleSize) > 720) {
            sampleSize *= 2
        }
        BitmapFactory.decodeFile(
            path,
            BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = android.graphics.Bitmap.Config.ARGB_8888
            }
        )?.asImageBitmap()
    }
}.getOrNull()

@Composable
private fun NumberField(value: String, onValueChange: (String) -> Unit, label: String) {
    OutlinedTextField(
        value = value,
        onValueChange = { candidate ->
            if (candidate.matches(Regex("-?\\d*(\\.\\d*)?"))) onValueChange(candidate)
        },
        label = { Text(label) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = Modifier.fillMaxWidth()
    )
}

@Composable
private fun NotionConnectDialog(
    token: String,
    onTokenChange: (String) -> Unit,
    databaseId: String,
    onDatabaseIdChange: (String) -> Unit,
    error: String?,
    connecting: Boolean,
    onDismiss: () -> Unit,
    onConnect: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.trade_journal_connect_title), fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.heightIn(max = 480.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(9.dp)
            ) {
                Text(
                    stringResource(R.string.trade_journal_connect_instructions),
                    style = MaterialTheme.typography.bodySmall
                )
                OutlinedTextField(
                    value = token,
                    onValueChange = onTokenChange,
                    label = { Text(stringResource(R.string.trade_journal_token)) },
                    placeholder = { Text(stringResource(R.string.trade_journal_token_placeholder)) },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = databaseId,
                    onValueChange = onDatabaseIdChange,
                    label = { Text(stringResource(R.string.trade_journal_database_id)) },
                    placeholder = { Text(stringResource(R.string.trade_journal_database_placeholder)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    stringResource(R.string.trade_journal_privacy_note),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                error?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onConnect,
                enabled = token.isNotBlank() && databaseId.isNotBlank() && !connecting
            ) {
                if (connecting) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                } else {
                    Text(stringResource(R.string.trade_journal_connect))
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !connecting) {
                Text(stringResource(R.string.cancel))
            }
        }
    )
}

private fun bestGroup(
    entries: List<TradeJournalEntry>,
    key: (TradeJournalEntry) -> String?
): Pair<String, Double>? = entries
    .filter { it.outcome != TradeOutcome.OPEN && it.pnl != null }
    .mapNotNull { entry -> key(entry)?.takeIf(String::isNotBlank)?.let { it to entry } }
    .groupBy(keySelector = { it.first }, valueTransform = { it.second })
    .map { (name, trades) -> name to trades.sumOf { trade -> trade.pnl ?: 0.0 } }
    .maxByOrNull { it.second }

private fun profitFactorText(value: Double?): String = when {
    value == null -> "—"
    value.isInfinite() -> "∞"
    else -> String.format(Locale.US, "%.2f", value)
}

private fun formatMoney(value: Double): String = NumberFormat.getCurrencyInstance(Locale.US).format(value)

private fun formatTradeDate(timestamp: Long): String =
    SimpleDateFormat("EEE, MMM d, yyyy", Locale.getDefault()).format(Date(timestamp))

private fun Double.toEditableNumber(): String = if (this % 1.0 == 0.0) toLong().toString() else toString()

private fun String.toNullableDouble(): Double? = trim().takeIf(String::isNotBlank)?.toDoubleOrNull()

@Composable
private fun TradeOutcome.label(): String = when (this) {
    TradeOutcome.OPEN -> stringResource(R.string.trade_journal_result_open)
    TradeOutcome.WIN -> stringResource(R.string.trade_journal_result_win)
    TradeOutcome.LOSS -> stringResource(R.string.trade_journal_result_loss)
    TradeOutcome.BREAKEVEN -> stringResource(R.string.trade_journal_result_breakeven)
}

private const val ALL_PAIRS_FILTER = "__all_pairs__"
