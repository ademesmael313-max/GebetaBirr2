package com.gebetabirr.ethiopia.presentation.screens.detail

import android.net.Uri
import android.util.Log
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.gebetabirr.ethiopia.R
import com.gebetabirr.ethiopia.data.registry.BankRegistry
import com.gebetabirr.ethiopia.domain.model.BankAccount
import com.gebetabirr.ethiopia.domain.model.BankInfo
import com.gebetabirr.ethiopia.presentation.components.AccountWalletCard
import com.gebetabirr.ethiopia.presentation.components.BankLogoImage
import com.gebetabirr.ethiopia.presentation.components.SharedCardKeys
import com.gebetabirr.ethiopia.presentation.components.SharedCardTransitionContext
import com.gebetabirr.ethiopia.presentation.components.displayAccountMask
import com.gebetabirr.ethiopia.presentation.components.sharedBoundsTransition
import com.gebetabirr.ethiopia.presentation.components.sharedCardShape
import com.gebetabirr.ethiopia.presentation.components.sharedElementTransition
import com.gebetabirr.ethiopia.presentation.components.ExportUiState
import com.gebetabirr.ethiopia.presentation.components.GebetaBlurEdge
import com.gebetabirr.ethiopia.presentation.components.GebetaExportStatusButton
import com.gebetabirr.ethiopia.presentation.components.GebetaProgressiveChromeSurface
import com.gebetabirr.ethiopia.presentation.components.captureGebetaProgressiveBackdrop
import com.gebetabirr.ethiopia.presentation.components.rememberGebetaProgressiveBackdrop
import com.gebetabirr.ethiopia.presentation.components.rememberGebetaProgressiveScrollProgress
import com.gebetabirr.ethiopia.presentation.components.GebetaOdometerText
import com.gebetabirr.ethiopia.presentation.calendar.LocalCalendarLocale
import com.gebetabirr.ethiopia.presentation.components.TransactionItem
import com.gebetabirr.ethiopia.presentation.theme.CreditGreen
import com.gebetabirr.ethiopia.presentation.theme.GebetaBirrTheme
import com.gebetabirr.ethiopia.presentation.theme.DebitRed
import com.gebetabirr.ethiopia.util.BankStatementExcelExporter
import com.gebetabirr.ethiopia.util.BankStatementPdfExporter
import com.gebetabirr.ethiopia.util.CurrencyUtils
import com.gebetabirr.ethiopia.util.ExportFileActions
import com.gebetabirr.ethiopia.util.DateUtils
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

private val DetailTopAppBarHeight = 64.dp

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun BankDetailScreen(
    viewModel: BankDetailViewModel,
    onBack: () -> Unit,
    sharedTransition: SharedCardTransitionContext? = null
) {
    val state by viewModel.uiState.collectAsState()
    val account = state.selectedAccount ?: return
    val bankInfo = BankRegistry.findByCode(account.bankCode) ?: return
    val detailListState = rememberLazyListState()
    val detailScrollProgress = rememberGebetaProgressiveScrollProgress(detailListState)
    val detailBackdrop = rememberGebetaProgressiveBackdrop()
    val context = LocalContext.current
    val calendarLocale = LocalCalendarLocale.current
    val coroutineScope = rememberCoroutineScope()

    var showStatementOptions by remember { mutableStateOf(false) }
    var exportUiState by remember { mutableStateOf<ExportUiState>(ExportUiState.Idle) }
    var exportedStatementUri by remember { mutableStateOf<Uri?>(null) }
    var retryAsPdf by remember { mutableStateOf(true) }
    val fileDate = remember(state.calendarSystem) {
        DateUtils.formatCompactDate(System.currentTimeMillis(), state.calendarSystem)
    }
    val statementFileBase = stringResource(
        R.string.statement_export_filename_base,
        bankInfo.code.lowercase(Locale.US),
        fileDate
    )
    val pdfMimeType = "application/pdf"
    val excelMimeType = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"

    fun saveStatement(uri: Uri?, asPdf: Boolean) {
        if (uri == null) return
        val statementTransactions = state.transactions.toList()
        val mimeType = if (asPdf) pdfMimeType else excelMimeType
        val suggestedFileName = "$statementFileBase.${if (asPdf) "pdf" else "xlsx"}"
        exportedStatementUri = null
        exportUiState = ExportUiState.Exporting
        coroutineScope.launch {
            try {
                val fileName = withContext(Dispatchers.IO) {
                    if (asPdf) {
                        BankStatementPdfExporter.exportToUri(
                            context,
                            uri,
                            bankInfo,
                            account,
                            statementTransactions,
                            calendarSystem = state.calendarSystem,
                            locale = calendarLocale
                        )
                    } else {
                        BankStatementExcelExporter.exportToUri(
                            context,
                            uri,
                            bankInfo,
                            account,
                            statementTransactions,
                            calendarSystem = state.calendarSystem,
                            locale = calendarLocale
                        )
                    }
                    ExportFileActions.displayName(context, uri, suggestedFileName)
                }
                exportedStatementUri = uri
                exportUiState = ExportUiState.Success(fileName, mimeType)
            } catch (cancelled: CancellationException) {
                exportUiState = ExportUiState.Idle
                throw cancelled
            } catch (error: Exception) {
                Log.e("BankDetailScreen", "Could not save statement", error)
                exportUiState = ExportUiState.Error(R.string.export_failed)
            }
        }
    }

    val pdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(pdfMimeType)
    ) { uri -> saveStatement(uri, asPdf = true) }
    val excelLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(excelMimeType)
    ) { uri -> saveStatement(uri, asPdf = false) }

    fun launchStatementPicker(asPdf: Boolean) {
        retryAsPdf = asPdf
        if (asPdf) {
            pdfLauncher.launch("$statementFileBase.pdf")
        } else {
            excelLauncher.launch("$statementFileBase.xlsx")
        }
    }

    fun openSavedStatement() {
        val success = exportUiState as? ExportUiState.Success ?: return
        val uri = exportedStatementUri ?: return
        if (!ExportFileActions.open(context, uri, success.mimeType)) {
            Toast.makeText(context, R.string.export_open_unavailable, Toast.LENGTH_SHORT).show()
        }
    }

    fun shareSavedStatement() {
        val success = exportUiState as? ExportUiState.Success ?: return
        val uri = exportedStatementUri ?: return
        val chooserTitle = context.getString(R.string.export_share_chooser_title)
        if (!ExportFileActions.share(context, uri, success.mimeType, chooserTitle)) {
            Toast.makeText(context, R.string.export_share_unavailable, Toast.LENGTH_SHORT).show()
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            LazyColumn(
                state = detailListState,
                modifier = Modifier
                    .fillMaxSize()
                    .captureGebetaProgressiveBackdrop(detailBackdrop),
                contentPadding = PaddingValues(top = DetailTopAppBarHeight)
            ) {
                item(key = "provider-header-${account.id}") {
                    BankDetailSharedHeader(
                        account = account,
                        bankInfo = bankInfo,
                        hidden = state.hidden,
                        sharedTransition = sharedTransition,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                    )
                }

                item {
                    GebetaExportStatusButton(
                        state = exportUiState,
                        exportLabel = stringResource(R.string.save_statement),
                        supportingText = stringResource(R.string.statement_export_hint),
                        onExportClick = { showStatementOptions = true },
                        onOpenClick = ::openSavedStatement,
                        onShareClick = ::shareSavedStatement,
                        onRetryClick = { launchStatementPicker(retryAsPdf) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                    )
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
                            colors = CardDefaults.cardColors(
                                containerColor = CreditGreen.copy(alpha = 0.1f)
                            )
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
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = CreditGreen,
                                    numericValue = state.monthCredit,
                                    staggerIndex = 0
                                )
                            }
                        }
                        Card(
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = DebitRed.copy(alpha = 0.1f)
                            )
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
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = DebitRed,
                                    numericValue = state.monthDebit,
                                    staggerIndex = 1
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
                        isBalanceHidden = state.hidden,
                        onEdit = { viewModel.updateTransaction(it) },
                        customTags = state.customTags,
                        onCreateCustomTag = viewModel::createCustomTransactionTag,
                        onRenameCustomTag = viewModel::renameCustomTransactionTag,
                        onDeleteCustomTag = viewModel::deleteCustomTransactionTag,
                        linkedTransferPeerBankCode = state.linkedPeerProviderCodes[tx.id],
                        onUnlinkTransfer = { viewModel.unlinkInternalTransferPair(tx.id) }
                    )
                }

                item { Spacer(modifier = Modifier.height(80.dp)) }
            }

            GebetaProgressiveChromeSurface(
                scrollProgressState = detailScrollProgress,
                edge = GebetaBlurEdge.TOP,
                chromeHeight = DetailTopAppBarHeight,
                falloffHeight = 48.dp,
                backdrop = detailBackdrop,
                modifier = Modifier.align(Alignment.TopCenter)
            ) {
                TopAppBar(
                    title = {
                        Text(
                            text = bankInfo.name,
                            modifier = Modifier.sharedBoundsTransition(
                                transition = sharedTransition,
                                key = SharedCardKeys.providerName(account.id)
                            ),
                            fontWeight = FontWeight.Bold
                        )
                    },
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(
                                Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = stringResource(R.string.back)
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = Color.Transparent,
                        scrolledContainerColor = Color.Transparent
                    ),
                    windowInsets = WindowInsets(0, 0, 0, 0)
                )
            }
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
                            launchStatementPicker(asPdf = true)
                        },
                        modifier = Modifier.fillMaxWidth(),
                        enabled = exportUiState !is ExportUiState.Exporting
                    ) {
                        Text(stringResource(R.string.save_statement_pdf))
                    }
                    FilledTonalButton(
                        onClick = {
                            showStatementOptions = false
                            launchStatementPicker(asPdf = false)
                        },
                        modifier = Modifier.fillMaxWidth(),
                        enabled = exportUiState !is ExportUiState.Exporting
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

}

@Composable
internal fun BankDetailSharedHeader(
    account: BankAccount,
    bankInfo: BankInfo,
    hidden: Boolean,
    sharedTransition: SharedCardTransitionContext?,
    modifier: Modifier = Modifier
) {
    val cardShape = sharedCardShape(transition = sharedTransition, expanded = true)
    val displayMask = displayAccountMask(account.accountMask)

    Card(
        modifier = modifier
            .fillMaxWidth()
            .sharedBoundsTransition(
                transition = sharedTransition,
                key = SharedCardKeys.providerCard(account.id),
                clipShape = cardShape,
                zIndexInOverlay = 0f
            ),
        shape = cardShape,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            BankLogoImage(
                bankInfo = bankInfo,
                size = 72.dp,
                imageModifier = Modifier.sharedElementTransition(
                    transition = sharedTransition,
                    key = SharedCardKeys.providerLogo(account.id)
                )
            )
            Spacer(Modifier.height(12.dp))
            if (displayMask != null) {
                Surface(
                    modifier = Modifier.sharedBoundsTransition(
                        transition = sharedTransition,
                        key = SharedCardKeys.providerMask(account.id),
                        clipShape = RoundedCornerShape(50)
                    ),
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Text(
                        text = displayMask,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.Bottom) {
                key(account.id) {
                    GebetaOdometerText(
                        formattedValue = CurrencyUtils.formatAmount(account.balance),
                        isHidden = hidden,
                        hiddenPlaceholder = stringResource(R.string.balance_hidden_placeholder),
                        modifier = Modifier.sharedBoundsTransition(
                            transition = sharedTransition,
                            key = SharedCardKeys.providerBalance(account.id)
                        ),
                        style = MaterialTheme.typography.headlineLarge.copy(
                            fontWeight = FontWeight.Bold
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                        numericValue = account.balance,
                        staggerIndex = 0
                    )
                }
                Spacer(Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.currency_etb_code),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
private fun ProviderSharedTransitionPreview(
    themeMode: String,
    initiallyExpanded: Boolean
) {
    val bankInfo = remember { BankRegistry.findByCode("CBE") } ?: return
    val account = remember {
        BankAccount(
            id = 42L,
            bankCode = bankInfo.code,
            accountMask = "****1234",
            balance = 12450.0
        )
    }
    GebetaBirrTheme(themeMode = themeMode) {
        var expanded by remember { mutableStateOf(initiallyExpanded) }
        SharedTransitionLayout(modifier = Modifier.fillMaxWidth()) {
            val sharedTransitionScope = this
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                TextButton(onClick = { expanded = !expanded }) {
                    Text(stringResource(if (expanded) R.string.back else R.string.view_detail))
                }
                AnimatedContent(
                    targetState = expanded,
                    label = "provider-card-expansion-preview"
                ) { isExpanded ->
                    val transition = SharedCardTransitionContext(
                        sharedTransitionScope = sharedTransitionScope,
                        animatedVisibilityScope = this
                    )
                    if (isExpanded) {
                        BankDetailSharedHeader(
                            account = account,
                            bankInfo = bankInfo,
                            hidden = false,
                            sharedTransition = transition,
                            modifier = Modifier.fillMaxWidth()
                        )
                    } else {
                        AccountWalletCard(
                            account = account,
                            hidden = false,
                            onClick = { expanded = true },
                            isSelected = true,
                            sharedTransition = transition
                        )
                    }
                }
            }
        }
    }
}

@Preview(name = "Provider card · collapsed · light", showBackground = true)
@Composable
private fun ProviderCardCollapsedLightPreview() {
    ProviderSharedTransitionPreview(themeMode = "light", initiallyExpanded = false)
}

@Preview(name = "Provider card · expanded · light", showBackground = true)
@Composable
private fun ProviderCardExpandedLightPreview() {
    ProviderSharedTransitionPreview(themeMode = "light", initiallyExpanded = true)
}

@Preview(name = "Provider card · collapsed · dark", showBackground = true)
@Composable
private fun ProviderCardCollapsedDarkPreview() {
    ProviderSharedTransitionPreview(themeMode = "dark", initiallyExpanded = false)
}

@Preview(name = "Provider card · expanded · dark", showBackground = true)
@Composable
private fun ProviderCardExpandedDarkPreview() {
    ProviderSharedTransitionPreview(themeMode = "dark", initiallyExpanded = true)
}
