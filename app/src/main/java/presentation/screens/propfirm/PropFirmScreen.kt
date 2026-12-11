package com.gebetabirr.ethiopia.presentation.screens.propfirm

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.HourglassEmpty
import androidx.compose.material.icons.filled.MarkEmailRead
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Paid
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.gebetabirr.ethiopia.R
import com.gebetabirr.ethiopia.data.registry.PropFirmRegistry
import com.gebetabirr.ethiopia.domain.model.PropFirmAccount
import com.gebetabirr.ethiopia.domain.model.PropFirmAccountStatus
import com.gebetabirr.ethiopia.domain.model.PropFirmEvent
import com.gebetabirr.ethiopia.domain.model.PropFirmPaymentSource
import com.gebetabirr.ethiopia.domain.model.PropFirmPhase
import com.gebetabirr.ethiopia.presentation.components.pressScaleClickable
import java.text.NumberFormat
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PropFirmScreen(
    viewModel: PropFirmViewModel = hiltViewModel(),
    onOpenImport: () -> Unit
) {
    val state by viewModel.uiState.collectAsState()
    var showClearDialog by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(stringResource(R.string.prop_firm_title), fontWeight = FontWeight.Bold)
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (!state.consentGranted) {
                item(key = "consent") { ConsentCard(onOpenImport = onOpenImport) }
            } else if (!state.hasData) {
                item(key = "empty") {
                    EmptyStateCard(
                        lastImportAt = state.lastImportAt,
                        onOpenImport = onOpenImport
                    )
                }
            } else {
                item(key = "totals") { TotalsCard(state = state) }

                // Verdict first: is this hobby making money, and which firm is taking it?
                item(key = "breakeven") {
                    BreakevenCard(
                        insights = state.insights,
                        purchasesMissingAmount = state.summary.purchasesMissingAmount
                    )
                }

                // Anything actionable today (a payout window open right now) goes above the fold.
                if (state.eligiblePayouts.isNotEmpty() || state.payoutWindows.isNotEmpty()) {
                    item(key = "payout-windows") {
                        PayoutWindowCard(windows = state.payoutWindows)
                    }
                }

                item(key = "equity") { EquityCurveCard(points = state.equityCurve) }

                item(key = "leaderboard") {
                    FirmLeaderboardCard(firms = state.insights.firms)
                }

                item(key = "phases") { PhaseBreakdownCard(state = state) }

                if (state.purchases.isNotEmpty()) {
                    item(key = "purchases-header") {
                        SectionTitle(stringResource(R.string.prop_firm_bought_accounts), Icons.Default.ShoppingCart)
                    }
                    items(state.purchases, key = { "purchase-${it.id}" }) { payment ->
                        PurchaseRow(
                            payment = payment,
                            onSetAmount = { viewModel.setPurchaseAmount(payment.id, it) }
                        )
                    }
                }

                if (state.payouts.isNotEmpty()) {
                    item(key = "payouts-header") {
                        SectionTitle(stringResource(R.string.prop_firm_payouts), Icons.Default.Paid)
                    }
                    items(state.payouts, key = { "payout-${it.id}" }) { payment ->
                        PayoutRow(
                            payment = payment,
                            onSetAmount = { viewModel.setPurchaseAmount(payment.id, it) }
                        )
                    }
                }

                if (state.unconfirmedPayouts.isNotEmpty()) {
                    item(key = "unconfirmed-header") {
                        SectionTitle(
                            stringResource(R.string.prop_firm_unconfirmed_payouts),
                            Icons.Default.HourglassEmpty
                        )
                    }
                    item(key = "unconfirmed-note") {
                        Text(
                            stringResource(R.string.prop_firm_unconfirmed_note),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    items(state.unconfirmedPayouts, key = { "unconfirmed-${it.id}" }) { payment ->
                        PayoutRow(
                            payment = payment,
                            onSetAmount = { viewModel.setPurchaseAmount(payment.id, it) }
                        )
                    }
                }

                // Firms that only ever sent marketing. Naming them here is how "Equity Edge is
                // missing" stops being a mystery: it was imported, but it never sent account mail.
                if (state.marketingOnlyFirms.isNotEmpty()) {
                    item(key = "marketing-only") {
                        MarketingOnlyCard(firms = state.marketingOnlyFirms)
                    }
                }

                if (state.ads.isNotEmpty()) {
                    item(key = "ads-header") {
                        SectionTitle(
                            stringResource(R.string.prop_firm_ads_excluded),
                            Icons.Default.Campaign
                        )
                    }
                    item(key = "ads-note") {
                        Text(
                            stringResource(R.string.prop_firm_ads_note, state.ads.size),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    items(state.ads, key = { "ad-${it.id}" }) { ad -> AdRow(ad) }
                }

                item(key = "accounts-header") {
                    SectionTitle(stringResource(R.string.prop_firm_accounts), Icons.Default.AccountBalance)
                }
                items(state.accounts, key = { "account-${it.id}" }) { account ->
                    AccountRow(account)
                }

                item(key = "import-again") {
                    Spacer(Modifier.height(4.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(
                            onClick = onOpenImport,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Upload, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.prop_firm_reimport))
                        }
                        TextButton(onClick = { showClearDialog = true }) {
                            Text(stringResource(R.string.prop_firm_clear_data), color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }
        }
    }

    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            title = { Text(stringResource(R.string.prop_firm_clear_title)) },
            text = {
                Text(stringResource(R.string.prop_firm_clear_confirm))
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.clearImportedData()
                    showClearDialog = false
                }) { Text(stringResource(R.string.prop_firm_clear), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { showClearDialog = false }) { Text(stringResource(R.string.prop_firm_cancel)) }
            }
        )
    }
}

@Composable
private fun ConsentCard(onOpenImport: () -> Unit) {
    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.16f))
    ) {
        Column(Modifier.padding(18.dp)) {
            Text(
                stringResource(R.string.prop_firm_consent_heading),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(8.dp))
            Text(
                stringResource(R.string.prop_firm_consent_body),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(12.dp))
            Text(
                stringResource(R.string.prop_firm_how_handled),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(6.dp))
            Bullet(stringResource(R.string.prop_firm_bullet_local))
            Bullet(stringResource(R.string.prop_firm_bullet_deleted))
            Bullet(stringResource(R.string.prop_firm_bullet_only_mail))
            Bullet(stringResource(R.string.prop_firm_bullet_clear))
            Spacer(Modifier.height(14.dp))
            Button(onClick = onOpenImport, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Default.Upload, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.prop_firm_review_opt_in))
            }
        }
    }
}

@Composable
private fun Bullet(text: String) {
    Row(Modifier.padding(bottom = 4.dp)) {
        Text(
            "•",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.primary
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun EmptyStateCard(lastImportAt: Long, onOpenImport: () -> Unit) {
    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.16f))
    ) {
        Column(Modifier.padding(18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                Icons.Default.AccountBalance,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(34.dp)
            )
            Spacer(Modifier.height(10.dp))
            Text(stringResource(R.string.prop_firm_no_mail_title), fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(6.dp))
            Text(
                stringResource(R.string.prop_firm_empty_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(14.dp))
            Button(onClick = onOpenImport) { Text(stringResource(R.string.prop_firm_import_data)) }
        }
    }
}

@Composable
private fun TotalsCard(state: PropFirmUiState) {
    val summary = state.summary
    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
    ) {
        Column(Modifier.padding(18.dp)) {
            Text(
                stringResource(R.string.prop_firm_net_result),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
            )
            Spacer(Modifier.height(2.dp))
            Text(
                signedUsd(summary.netUsd),
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = if (summary.isProfit) MaterialTheme.colorScheme.onPrimaryContainer
                else MaterialTheme.colorScheme.error
            )
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatTile(
                    label = stringResource(R.string.prop_firm_total_spent),
                    value = usd(summary.spentUsd),
                    modifier = Modifier.weight(1f)
                )
                StatTile(
                    label = stringResource(R.string.prop_firm_total_payouts),
                    value = usd(summary.payoutsUsd),
                    modifier = Modifier.weight(1f)
                )
            }
            if (state.unconfirmedPayouts.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Default.HourglassEmpty,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f),
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        stringResource(
                            R.string.prop_firm_unconfirmed_banner,
                            state.unconfirmedPayouts.size
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                    )
                }
            }
            if (summary.purchasesMissingAmount > 0) {
                Spacer(Modifier.height(10.dp))
                Text(
                    stringResource(
                        R.string.prop_firm_missing_amount_note,
                        summary.purchasesMissingAmount
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                )
            }
        }
    }
}

@Composable
private fun StatTile(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.09f)
    ) {
        Column(Modifier.padding(12.dp)) {
            Text(
                label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.75f)
            )
            Spacer(Modifier.height(2.dp))
            Text(
                value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
        }
    }
}

@Composable
private fun PhaseBreakdownCard(state: PropFirmUiState) {
    val summary = state.summary
    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.14f))
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(stringResource(R.string.prop_firm_where_stand), fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(10.dp))
            PhaseBar(stringResource(R.string.prop_firm_phase1), summary.phase1Accounts, summary.totalAccounts, MaterialTheme.colorScheme.primary)
            PhaseBar(stringResource(R.string.prop_firm_phase2), summary.phase2Accounts, summary.totalAccounts, Color(0xFF7E57C2))
            PhaseBar(stringResource(R.string.prop_firm_funded), summary.fundedAccounts, summary.totalAccounts, Color(0xFF2E7D32))
            PhaseBar(stringResource(R.string.prop_firm_breached), summary.breachedAccounts, summary.totalAccounts, MaterialTheme.colorScheme.error)
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                MiniStat(
                    stringResource(R.string.prop_firm_bought),
                    summary.boughtAccounts.toString(),
                    Icons.Default.ShoppingCart
                )
                MiniStat(
                    stringResource(R.string.prop_firm_active),
                    summary.activeAccounts.toString(),
                    Icons.Default.Timer
                )
                MiniStat(
                    stringResource(R.string.prop_firm_passed),
                    summary.passedAccounts.toString(),
                    Icons.Default.CheckCircle
                )
                MiniStat(
                    stringResource(R.string.prop_firm_payouts),
                    summary.payoutsUsd.takeIf { it > 0 }?.let { usd(it) } ?: "—",
                    Icons.Default.Paid
                )
            }
        }
    }
}

@Composable
private fun MiniStat(label: String, value: String, icon: androidx.compose.ui.graphics.vector.ImageVector) {
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                icon,
                contentDescription = null,
                modifier = Modifier.size(13.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.width(4.dp))
            Text(
                label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Text(value, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun PhaseBar(label: String, count: Int, total: Int, color: Color) {
    val fraction = if (total == 0) 0f else count.toFloat() / total
    Column(Modifier.padding(vertical = 3.dp)) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(label, style = MaterialTheme.typography.bodySmall)
            Text(
                count.toString(),
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold
            )
        }
        Spacer(Modifier.height(3.dp))
        LinearProgressIndicator(
            progress = { fraction },
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(CircleShape),
            color = color,
            trackColor = color.copy(alpha = 0.16f)
        )
    }
}

@Composable
private fun SectionTitle(text: String, icon: androidx.compose.ui.graphics.vector.ImageVector) {
    Row(
        modifier = Modifier.padding(top = 6.dp, start = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(16.dp)
        )
        Spacer(Modifier.width(7.dp))
        Text(
            text,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun PurchaseRow(
    payment: com.gebetabirr.ethiopia.domain.model.PropFirmPayment,
    onSetAmount: (Double?) -> Unit
) {
    var showDialog by remember { mutableStateOf(false) }
    var amountText by remember(payment.amountUsd) {
        mutableStateOf(payment.amountUsd?.let { formatPlain(it) } ?: "")
    }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.12f)),
        modifier = Modifier.pressScaleClickable(onClick = { showDialog = true })
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    PropFirmRegistry.displayName(payment.firmCode),
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    payment.accountRef?.let { stringResource(R.string.prop_firm_account_ref, it) }
                        ?: payment.sourceSubject,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    payment.amountUsd?.let { usd(it) } ?: stringResource(R.string.prop_firm_add_price),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold,
                    color = if (payment.amountUsd == null) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurface
                )
                Text(
                    formatDate(payment.occurredAt),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                // Say when the price was read automatically from the attached receipt, so a
                // machine reading is never mistaken for a figure the firm or the user stated.
                if (payment.amountSource == PropFirmPaymentSource.RECEIPT &&
                    payment.amountUsd != null
                ) {
                    Text(
                        stringResource(R.string.prop_firm_amount_from_receipt),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }

    if (showDialog) {
        AlertDialog(
            onDismissRequest = { showDialog = false },
            title = { Text(stringResource(R.string.prop_firm_amount_paid_title)) },
            text = {
                Column {
                    Text(
                        stringResource(R.string.prop_firm_amount_hint),
                        style = MaterialTheme.typography.bodySmall
                    )
                    Spacer(Modifier.height(10.dp))
                    androidx.compose.material3.OutlinedTextField(
                        value = amountText,
                        onValueChange = { amountText = it.filter { ch -> ch.isDigit() || ch == '.' } },
                        label = { Text(stringResource(R.string.prop_firm_amount_label)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    onSetAmount(amountText.toDoubleOrNull())
                    showDialog = false
                }) { Text(stringResource(R.string.prop_firm_save)) }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = {
                        amountText = ""
                        onSetAmount(null)
                        showDialog = false
                    }) { Text(stringResource(R.string.prop_firm_clear)) }
                    TextButton(onClick = { showDialog = false }) { Text(stringResource(R.string.prop_firm_cancel)) }
                }
            }
        )
    }
}

@Composable
private fun PayoutRow(
    payment: com.gebetabirr.ethiopia.domain.model.PropFirmPayment,
    onSetAmount: (Double?) -> Unit
) {
    var showDialog by remember { mutableStateOf(false) }
    var amountText by remember(payment.amountUsd) {
        mutableStateOf(payment.amountUsd?.let { formatPlain(it) } ?: "")
    }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, Color(0xFF2E7D32).copy(alpha = 0.28f)),
        modifier = Modifier.pressScaleClickable(onClick = { showDialog = true })
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    PropFirmRegistry.displayName(payment.firmCode),
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    payment.sourceSubject,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    payment.amountUsd?.let { "+" + usd(it) } ?: stringResource(R.string.prop_firm_add_payout_amount),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold,
                    color = if (payment.amountUsd == null) MaterialTheme.colorScheme.primary
                    else Color(0xFF2E7D32)
                )
                Text(
                    formatDate(payment.occurredAt),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }

    if (showDialog) {
        AlertDialog(
            onDismissRequest = { showDialog = false },
            title = { Text(stringResource(R.string.prop_firm_amount_received_title)) },
            text = {
                Column {
                    Text(
                        stringResource(R.string.prop_firm_amount_received_hint),
                        style = MaterialTheme.typography.bodySmall
                    )
                    Spacer(Modifier.height(10.dp))
                    androidx.compose.material3.OutlinedTextField(
                        value = amountText,
                        onValueChange = { amountText = it.filter { ch -> ch.isDigit() || ch == '.' } },
                        label = { Text(stringResource(R.string.prop_firm_amount_label)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    onSetAmount(amountText.toDoubleOrNull())
                    showDialog = false
                }) { Text(stringResource(R.string.prop_firm_save)) }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = {
                        amountText = ""
                        onSetAmount(null)
                        showDialog = false
                    }) { Text(stringResource(R.string.prop_firm_clear)) }
                    TextButton(onClick = { showDialog = false }) {
                        Text(stringResource(R.string.prop_firm_cancel))
                    }
                }
            }
        )
    }
}

@Composable
private fun MarketingOnlyCard(firms: List<String>) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f)
        )
    ) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Default.MarkEmailRead,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    stringResource(R.string.prop_firm_marketing_only_title),
                    fontWeight = FontWeight.SemiBold,
                    style = MaterialTheme.typography.bodyMedium
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(
                firms.joinToString(" · ") { PropFirmRegistry.displayName(it) },
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSecondaryContainer
            )
            Spacer(Modifier.height(4.dp))
            Text(
                stringResource(R.string.prop_firm_marketing_only_body),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun AdRow(ad: PropFirmEvent) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            Icons.Default.Campaign,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(15.dp)
        )
        Spacer(Modifier.width(9.dp))
        Column(Modifier.weight(1f)) {
            Text(
                ad.subject,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 1,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                PropFirmRegistry.displayName(ad.firmCode),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(Modifier.width(8.dp))
        Text(
            formatDate(ad.occurredAt),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun AccountRow(account: PropFirmAccount) {
    val accountRefPrefix = stringResource(R.string.prop_firm_account_prefix)
    val statusColor = when (account.status) {
        PropFirmAccountStatus.BREACHED -> MaterialTheme.colorScheme.error
        PropFirmAccountStatus.PASSED -> Color(0xFF2E7D32)
        PropFirmAccountStatus.CLOSED -> MaterialTheme.colorScheme.onSurfaceVariant
        else -> MaterialTheme.colorScheme.primary
    }
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, statusColor.copy(alpha = 0.24f))
    ) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(statusColor)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    PropFirmRegistry.displayName(account.firmCode),
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    phaseLabel(account.phase),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = statusColor
                )
            }
            Spacer(Modifier.height(4.dp))
            Text(
                buildString {
                    account.accountRef?.let { append(accountRefPrefix).append(it) }
                    account.sizeUsd?.let {
                        if (isNotEmpty()) append(" · ")
                        append(usd(it))
                    }
                    account.program?.let {
                        if (isNotEmpty()) append(" · ")
                        append(it)
                    }
                }.ifEmpty { stringResource(R.string.prop_firm_no_ref) },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (account.breachRule != null) {
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Default.ErrorOutline,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(13.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        stringResource(R.string.prop_firm_breached_rule, account.breachRule),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
            Text(
                stringResource(
                    R.string.prop_firm_account_meta,
                    statusLabel(account),
                    account.emailCount,
                    stringResource(
                        if (account.emailCount == 1) R.string.prop_firm_email_one
                        else R.string.prop_firm_email_many
                    )
                ),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun phaseLabel(phase: PropFirmPhase): String = when (phase) {
    PropFirmPhase.PHASE_1 -> stringResource(R.string.prop_firm_phase1)
    PropFirmPhase.PHASE_2 -> stringResource(R.string.prop_firm_phase2)
    PropFirmPhase.FUNDED -> stringResource(R.string.prop_firm_funded)
    PropFirmPhase.UNKNOWN -> "—"
}

@Composable
private fun statusLabel(account: PropFirmAccount): String = when (account.status) {
    PropFirmAccountStatus.BREACHED -> stringResource(R.string.prop_firm_status_breached)
    PropFirmAccountStatus.PASSED -> stringResource(R.string.prop_firm_status_passed)
    PropFirmAccountStatus.CLOSED -> stringResource(R.string.prop_firm_status_closed)
    PropFirmAccountStatus.IN_PROGRESS -> stringResource(R.string.prop_firm_status_in_progress)
}

private fun usd(value: Double): String = NumberFormat.getCurrencyInstance(Locale.US)
    .apply { maximumFractionDigits = if (value % 1.0 == 0.0) 0 else 2 }
    .format(value)

private fun signedUsd(value: Double): String =
    (if (value > 0) "+" else if (value < 0) "-" else "") + usd(kotlin.math.abs(value))

private fun formatPlain(value: Double): String =
    if (value % 1.0 == 0.0) value.toLong().toString() else value.toString()

private fun formatDate(epochMs: Long): String =
    java.text.SimpleDateFormat("d MMM yyyy", Locale.US).format(java.util.Date(epochMs))
