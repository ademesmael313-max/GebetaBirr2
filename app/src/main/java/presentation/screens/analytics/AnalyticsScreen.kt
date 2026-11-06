package com.gebetabirr.ethiopia.presentation.screens.analytics

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CompareArrows
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.gebetabirr.ethiopia.R
import com.gebetabirr.ethiopia.data.registry.BankRegistry
import com.gebetabirr.ethiopia.domain.model.TransactionType
import com.gebetabirr.ethiopia.domain.util.TransactionCategorizer
import com.gebetabirr.ethiopia.presentation.components.BarChart
import com.gebetabirr.ethiopia.presentation.components.BudgetProjectionCard
import com.gebetabirr.ethiopia.presentation.components.CategoryLimitDialog
import com.gebetabirr.ethiopia.presentation.components.ContextualActionDial
import com.gebetabirr.ethiopia.presentation.components.DonutChart
import com.gebetabirr.ethiopia.presentation.components.LiquidProgressBar
import com.gebetabirr.ethiopia.presentation.components.QuickDialAction
import com.gebetabirr.ethiopia.util.CsvExporter
import com.gebetabirr.ethiopia.util.CurrencyUtils
import com.gebetabirr.ethiopia.util.DateUtils
import java.util.Calendar

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AnalyticsScreen(
    viewModel: AnalyticsViewModel,
    onOpenTradingJournal: () -> Unit = {}
) {
    val state by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    var compareMonths by remember { mutableStateOf(false) }
    var showLimitDialog by remember { mutableStateOf(false) }
    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri != null) {
            runCatching { CsvExporter.exportToUri(context, uri, state.allTransactions) }
                .onSuccess { Toast.makeText(context, R.string.statement_saved, Toast.LENGTH_SHORT).show() }
                .onFailure { Toast.makeText(context, R.string.statement_save_failed, Toast.LENGTH_SHORT).show() }
        }
    }
    val monthStart = remember {
        Calendar.getInstance().apply {
            set(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }
    val categorySpend = remember(state.transactions, state.categoryLimit, monthStart) {
        state.transactions
            .filter {
                it.timestamp >= monthStart && it.type == TransactionType.DEBIT &&
                    TransactionCategorizer.categoryOf(it) == state.categoryLimit.category
            }
            .sumOf { it.amount }
    }
    val actions = listOf(
        QuickDialAction("export", stringResource(R.string.export_csv), Icons.Rounded.Download),
        QuickDialAction("limit", stringResource(R.string.set_category_limit), Icons.Rounded.Tune),
        QuickDialAction("compare", stringResource(R.string.compare_months), Icons.Rounded.CompareArrows)
    )

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.analytics), fontWeight = FontWeight.Bold) }
            )
        },
        floatingActionButton = {
            ContextualActionDial(actions = actions) { action ->
                when (action) {
                    "export" -> exportLauncher.launch("gebetabirr_transactions.csv")
                    "limit" -> showLimitDialog = true
                    "compare" -> compareMonths = !compareMonths
                }
            }
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp)
        ) {
            item {
                BudgetProjectionCard(
                    currentBalance = state.totalBalance,
                    monthlyData = state.monthlyData,
                    recurringPayments = state.recurringPayments,
                    modifier = Modifier.padding(top = 8.dp)
                )
            }

            item {
                Card(
                    modifier = Modifier.fillMaxWidth().clickable(onClick = onOpenTradingJournal),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
                ) {
                    Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                        Text(
                            stringResource(R.string.trade_journal_title),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            stringResource(R.string.trade_journal_analytics_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                        )
                    }
                }
            }

            if (state.categoryLimit.monthlyAmount > 0.0) {
                item {
                    Spacer(modifier = Modifier.height(18.dp))
                    CategoryLimitCard(
                        category = state.categoryLimit.category,
                        spent = categorySpend,
                        limit = state.categoryLimit.monthlyAmount
                    )
                }
            }

            if (compareMonths && state.monthlyData.size >= 2) {
                val current = state.monthlyData.last()
                val previous = state.monthlyData[state.monthlyData.lastIndex - 1]
                item {
                    Spacer(modifier = Modifier.height(18.dp))
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(stringResource(R.string.month_comparison), fontWeight = FontWeight.Bold)
                            Text(
                                "${current.label}: +${CurrencyUtils.formatAmount(current.income)} / -${CurrencyUtils.formatAmount(current.expense)} ETB",
                                style = MaterialTheme.typography.bodySmall
                            )
                            Text(
                                "${previous.label}: +${CurrencyUtils.formatAmount(previous.income)} / -${CurrencyUtils.formatAmount(previous.expense)} ETB",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            item {
                Spacer(modifier = Modifier.height(24.dp))
                Text(
                    text = stringResource(R.string.balance_distribution),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(vertical = 8.dp)
                )
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    DonutChart(
                        slices = state.donutSlices,
                        totalAmount = state.totalBalance,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }

            item {
                Spacer(modifier = Modifier.height(24.dp))
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column {
                        BarChart(data = state.monthlyData, modifier = Modifier.padding(16.dp))
                        if (state.internalTransferCount > 0) {
                            Text(
                                text = stringResource(R.string.internal_transfers_excluded, state.internalTransferCount),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 14.dp)
                            )
                        }
                    }
                }
            }

            if (state.recurringPayments.isNotEmpty()) {
                item {
                    Spacer(modifier = Modifier.height(24.dp))
                    Text(
                        text = stringResource(R.string.possible_recurring_payments),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(vertical = 8.dp)
                    )
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            state.recurringPayments.take(6).forEachIndexed { index, payment ->
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(payment.label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                        Text(
                                            "${BankRegistry.findByCode(payment.bankCode)?.name ?: payment.bankCode} • " +
                                                stringResource(R.string.next_expected, DateUtils.formatDate(payment.nextExpectedAt)),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Text(
                                        "ETB ${CurrencyUtils.formatAmount(payment.averageAmount)}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                if (index < state.recurringPayments.take(6).lastIndex) {
                                    androidx.compose.material3.HorizontalDivider()
                                }
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                stringResource(R.string.recurring_estimate_note),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }

    if (showLimitDialog) {
        CategoryLimitDialog(
            initial = state.categoryLimit,
            onSave = { limit ->
                viewModel.updateCategoryLimit(limit.category, limit.monthlyAmount)
                showLimitDialog = false
            },
            onDismiss = { showLimitDialog = false }
        )
    }
}

@Composable
private fun CategoryLimitCard(category: String, spent: Double, limit: Double) {
    val progress = (spent / limit).toFloat().coerceIn(0f, 1f)
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(stringResource(R.string.category_limit_title, category), fontWeight = FontWeight.SemiBold)
                Text("${(spent / limit * 100).toInt()}%", color = if (spent > limit) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
            }
            LiquidProgressBar(
                progress = progress,
                isOverLimit = spent > limit
            )
            Text(
                "ETB ${CurrencyUtils.formatAmount(spent)} / ${CurrencyUtils.formatAmount(limit)}",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                stringResource(R.string.category_limit_classification_note),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
