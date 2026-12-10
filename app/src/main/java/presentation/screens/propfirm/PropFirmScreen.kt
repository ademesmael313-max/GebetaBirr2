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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AccountBalance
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
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.gebetabirr.ethiopia.data.registry.PropFirmRegistry
import com.gebetabirr.ethiopia.domain.model.PropFirmAccount
import com.gebetabirr.ethiopia.domain.model.PropFirmAccountStatus
import com.gebetabirr.ethiopia.domain.model.PropFirmPhase
import com.gebetabirr.ethiopia.presentation.components.pressScaleClickable
import java.text.NumberFormat
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PropFirmScreen(
    viewModel: PropFirmViewModel = hiltViewModel(),
    onBack: () -> Unit,
    onOpenImport: () -> Unit
) {
    val state by viewModel.uiState.collectAsState()
    var showClearDialog by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text("Prop Firm Accounts", fontWeight = FontWeight.Bold)
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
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
                item(key = "phases") { PhaseBreakdownCard(state = state) }

                if (state.purchases.isNotEmpty()) {
                    item(key = "purchases-header") {
                        SectionTitle("Bought accounts", Icons.Default.ShoppingCart)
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
                        SectionTitle("Payouts", Icons.Default.Paid)
                    }
                    items(state.payouts, key = { "payout-${it.id}" }) { payment ->
                        PayoutRow(payment)
                    }
                }

                item(key = "accounts-header") {
                    SectionTitle("Accounts", Icons.Default.AccountBalance)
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
                            Text("Re-import")
                        }
                        TextButton(onClick = { showClearDialog = true }) {
                            Text("Clear data", color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }
        }
    }

    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            title = { Text("Clear prop-firm data?") },
            text = {
                Text(
                    "This removes the imported prop-firm accounts, payments, and events from this " +
                        "phone. Your Gmail export file is not touched."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.clearImportedData()
                    showClearDialog = false
                }) { Text("Clear", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { showClearDialog = false }) { Text("Cancel") }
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
                "Track your prop-firm accounts",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(8.dp))
            Text(
                "GebetaBirr can read the challenge receipts, phase results, rule breaches, and " +
                    "payout emails that prop firms send you, then show bought accounts, breached " +
                    "accounts, Phase 1 / Phase 2 progress, and total payouts against total spend.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(12.dp))
            Text(
                "How your data is handled",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(6.dp))
            Bullet("You choose the export file yourself; nothing is synced or fetched in the background.")
            Bullet("The file is parsed on this phone and deleted from cache when the import ends.")
            Bullet("Only prop-firm mail is kept: no banking, no passwords, no attachments.")
            Bullet("You can clear the imported data or withdraw consent at any time.")
            Spacer(Modifier.height(14.dp))
            Button(onClick = onOpenImport, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Default.Upload, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Review and opt in")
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
            Text("No prop-firm mail imported yet", fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(6.dp))
            Text(
                "Import your Google Takeout export to build the tracker. Importing again only " +
                    "adds mail that is not already stored.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(14.dp))
            Button(onClick = onOpenImport) { Text("Import Gmail data") }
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
                "Net result",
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
                    label = "Total spent",
                    value = usd(summary.spentUsd),
                    modifier = Modifier.weight(1f)
                )
                StatTile(
                    label = "Total payouts",
                    value = usd(summary.payoutsUsd),
                    modifier = Modifier.weight(1f)
                )
            }
            if (summary.purchasesMissingAmount > 0) {
                Spacer(Modifier.height(10.dp))
                Text(
                    "${summary.purchasesMissingAmount} purchased " +
                        (if (summary.purchasesMissingAmount == 1) "account has" else "accounts have") +
                        " no price in the email. Tap it below to add the amount you paid so the " +
                        "spend total is accurate.",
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
            Text("Where the accounts stand", fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(10.dp))
            PhaseBar("Phase 1", summary.phase1Accounts, summary.totalAccounts, MaterialTheme.colorScheme.primary)
            PhaseBar("Phase 2", summary.phase2Accounts, summary.totalAccounts, Color(0xFF7E57C2))
            PhaseBar("Funded", summary.fundedAccounts, summary.totalAccounts, Color(0xFF2E7D32))
            PhaseBar("Breached", summary.breachedAccounts, summary.totalAccounts, MaterialTheme.colorScheme.error)
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                MiniStat("Bought", summary.boughtAccounts.toString(), Icons.Default.ShoppingCart)
                MiniStat("Active", summary.activeAccounts.toString(), Icons.Default.Timer)
                MiniStat("Passed", summary.passedAccounts.toString(), Icons.Default.CheckCircle)
                MiniStat("Payouts", summary.payoutsUsd.takeIf { it > 0 }?.let { usd(it) } ?: "—", Icons.Default.Paid)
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
        modifier = Modifier.pressScaleClickable { showDialog = true }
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
                    payment.accountRef?.let { "Account #$it" } ?: payment.sourceSubject,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    payment.amountUsd?.let { usd(it) } ?: "Add price",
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
            }
        }
    }

    if (showDialog) {
        AlertDialog(
            onDismissRequest = { showDialog = false },
            title = { Text("Amount paid") },
            text = {
                Column {
                    Text(
                        "The firm's email did not state a price. Enter what you actually paid " +
                            "in USD, or leave it blank to keep the spend total honest.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Spacer(Modifier.height(10.dp))
                    androidx.compose.material3.OutlinedTextField(
                        value = amountText,
                        onValueChange = { amountText = it.filter { ch -> ch.isDigit() || ch == '.' } },
                        label = { Text("Amount (USD)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    onSetAmount(amountText.toDoubleOrNull())
                    showDialog = false
                }) { Text("Save") }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = {
                        amountText = ""
                        onSetAmount(null)
                        showDialog = false
                    }) { Text("Clear") }
                    TextButton(onClick = { showDialog = false }) { Text("Cancel") }
                }
            }
        )
    }
}

@Composable
private fun PayoutRow(payment: com.gebetabirr.ethiopia.domain.model.PropFirmPayment) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, Color(0xFF2E7D32).copy(alpha = 0.28f))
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
                    payment.amountUsd?.let { "+" + usd(it) } ?: "Pending",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF2E7D32)
                )
                Text(
                    formatDate(payment.occurredAt),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun AccountRow(account: PropFirmAccount) {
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
                    account.accountRef?.let { append("Account #").append(it) }
                    account.sizeUsd?.let {
                        if (isNotEmpty()) append(" · ")
                        append(usd(it))
                    }
                    account.program?.let {
                        if (isNotEmpty()) append(" · ")
                        append(it)
                    }
                }.ifEmpty { "No account reference in the emails" },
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
                        "Breached: ${account.breachRule}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
            Text(
                statusLabel(account) + " · " + account.emailCount +
                    if (account.emailCount == 1) " email" else " emails",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

private fun phaseLabel(phase: PropFirmPhase): String = when (phase) {
    PropFirmPhase.PHASE_1 -> "Phase 1"
    PropFirmPhase.PHASE_2 -> "Phase 2"
    PropFirmPhase.FUNDED -> "Funded"
    PropFirmPhase.UNKNOWN -> "—"
}

private fun statusLabel(account: PropFirmAccount): String = when (account.status) {
    PropFirmAccountStatus.BREACHED -> "Breached"
    PropFirmAccountStatus.PASSED -> "Passed"
    PropFirmAccountStatus.CLOSED -> "Closed"
    PropFirmAccountStatus.IN_PROGRESS -> "In progress"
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
