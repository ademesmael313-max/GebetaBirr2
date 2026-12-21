package com.gebetabirr.ethiopia.presentation.screens.detail

import android.net.Uri
import android.util.Log
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Download
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.gebetabirr.ethiopia.R
import com.gebetabirr.ethiopia.data.registry.BankRegistry
import com.gebetabirr.ethiopia.presentation.components.BankLogoImage
import com.gebetabirr.ethiopia.presentation.components.GebetaOdometerText
import com.gebetabirr.ethiopia.presentation.components.PrimaryGlowingButton
import com.gebetabirr.ethiopia.presentation.components.TransactionItem
import com.gebetabirr.ethiopia.presentation.theme.CreditGreen
import com.gebetabirr.ethiopia.presentation.theme.DebitRed
import com.gebetabirr.ethiopia.util.BankStatementExcelExporter
import com.gebetabirr.ethiopia.util.BankStatementPdfExporter
import com.gebetabirr.ethiopia.util.CurrencyUtils
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun BankDetailScreen(
    viewModel: BankDetailViewModel,
    onBack: () -> Unit
) {
    val state by viewModel.uiState.collectAsState()
    val account = state.selectedAccount ?: return
    val bankInfo = BankRegistry.findByCode(account.bankCode) ?: return
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    var showStatementOptions by remember { mutableStateOf(false) }
    var statementInProgress by remember { mutableStateOf(false) }
    val fileDate = remember { SimpleDateFormat("yyyyMMdd", Locale.US).format(Date()) }
    val statementFileBase = "${bankInfo.code.lowercase(Locale.US)}_statement_$fileDate"

    fun saveStatement(uri: Uri?, asPdf: Boolean) {
        if (uri == null) return
        val statementTransactions = state.transactions.toList()
        statementInProgress = true
        coroutineScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    if (asPdf) {
                        BankStatementPdfExporter.exportToUri(
                            context,
                            uri,
                            bankInfo,
                            account,
                            statementTransactions
                        )
                    } else {
                        BankStatementExcelExporter.exportToUri(
                            context,
                            uri,
                            bankInfo,
                            account,
                            statementTransactions
                        )
                    }
                }
                Toast.makeText(context, R.string.statement_saved, Toast.LENGTH_SHORT).show()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                Log.e("BankDetailScreen", "Could not save statement", error)
                Toast.makeText(context, R.string.statement_save_failed, Toast.LENGTH_SHORT).show()
            } finally {
                statementInProgress = false
            }
        }
    }

    val pdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri -> saveStatement(uri, asPdf = true) }
    val excelLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
        )
    ) { uri -> saveStatement(uri, asPdf = false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(bankInfo.name, fontWeight = FontWeight.Bold) },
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
                .padding(padding)
        ) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    BankLogoImage(bankInfo = bankInfo, size = 72.dp)
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = account.accountMask,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    key(account.id) {
                        GebetaOdometerText(
                            formattedValue = "${stringResource(R.string.currency_etb_code)} ${CurrencyUtils.formatAmount(account.balance)}",
                            isHidden = state.hidden,
                            hiddenPlaceholder = stringResource(R.string.balance_hidden_placeholder),
                            style = MaterialTheme.typography.headlineLarge.copy(
                                fontWeight = FontWeight.Bold
                            ),
                            color = MaterialTheme.colorScheme.onSurface,
                            numericValue = account.balance
                        )
                    }
                }
            }

            item {
                PrimaryGlowingButton(
                    onClick = { showStatementOptions = true },
                    enabled = !statementInProgress,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    cornerRadius = 16.dp
                ) {
                    Icon(Icons.Default.Download, contentDescription = null)
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(horizontalAlignment = Alignment.Start) {
                        Text(stringResource(R.string.save_statement), fontWeight = FontWeight.Bold)
                        Text(
                            stringResource(R.string.statement_export_hint),
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Card(
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = CreditGreen.copy(alpha = 0.1f))
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(
                                stringResource(R.string.monthly_credited),
                                style = MaterialTheme.typography.labelSmall,
                                color = CreditGreen
                            )
                            GebetaOdometerText(
                                formattedValue = "+${CurrencyUtils.formatAmount(state.monthCredit)}",
                                isHidden = state.hidden,
                                hiddenPlaceholder = stringResource(R.string.balance_hidden_placeholder),
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = CreditGreen,
                                numericValue = state.monthCredit
                            )
                        }
                    }
                    Card(
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = DebitRed.copy(alpha = 0.1f))
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(
                                stringResource(R.string.monthly_debited),
                                style = MaterialTheme.typography.labelSmall,
                                color = DebitRed
                            )
                            GebetaOdometerText(
                                formattedValue = "-${CurrencyUtils.formatAmount(state.monthDebit)}",
                                isHidden = state.hidden,
                                hiddenPlaceholder = stringResource(R.string.balance_hidden_placeholder),
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = DebitRed,
                                numericValue = state.monthDebit
                            )
                        }
                    }
                }
            }

            item {
                Text(
                    text = stringResource(R.string.transaction_history),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(16.dp)
                )
            }

            items(
                items = state.transactions,
                key = { transaction -> transaction.id }
            ) { tx ->
                TransactionItem(
                    modifier = Modifier.animateItemPlacement(),
                    transaction = tx,
                    isInternalTransfer = tx.id in state.internalTransferIds,
                    onEdit = { viewModel.updateTransaction(it) }
                )
            }

            item { Spacer(modifier = Modifier.height(80.dp)) }
        }
    }

    if (showStatementOptions) {
        AlertDialog(
            onDismissRequest = { showStatementOptions = false },
            title = { Text(stringResource(R.string.save_statement)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(stringResource(R.string.statement_export_description))
                    FilledTonalButton(
                        onClick = {
                            showStatementOptions = false
                            pdfLauncher.launch("$statementFileBase.pdf")
                        },
                        modifier = Modifier.fillMaxWidth(),
                        enabled = !statementInProgress
                    ) {
                        Text(stringResource(R.string.save_statement_pdf))
                    }
                    FilledTonalButton(
                        onClick = {
                            showStatementOptions = false
                            excelLauncher.launch("$statementFileBase.xlsx")
                        },
                        modifier = Modifier.fillMaxWidth(),
                        enabled = !statementInProgress
                    ) {
                        Text(stringResource(R.string.save_statement_excel))
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showStatementOptions = false }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }

    if (statementInProgress) {
        AlertDialog(
            onDismissRequest = {},
            title = { Text(stringResource(R.string.statement_creating)) },
            text = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator()
                    Spacer(modifier = Modifier.width(16.dp))
                    Text(stringResource(R.string.statement_please_wait))
                }
            },
            confirmButton = {}
        )
    }
}
