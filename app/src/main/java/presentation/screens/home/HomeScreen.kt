package com.gebetabirr.ethiopia.presentation.screens.home

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.gebetabirr.ethiopia.R
import com.gebetabirr.ethiopia.domain.model.CryptoExchange
import com.gebetabirr.ethiopia.domain.model.TransactionArrivalUpdate
import com.gebetabirr.ethiopia.domain.model.TransactionType
import com.gebetabirr.ethiopia.presentation.components.PrimaryGlowingButton
import com.gebetabirr.ethiopia.presentation.components.AccountDeckFanOut
import com.gebetabirr.ethiopia.presentation.components.SharedCardTransitionContext
import com.gebetabirr.ethiopia.presentation.components.ContextualActionDial
import com.gebetabirr.ethiopia.presentation.components.GebetaElasticRefreshBox
import com.gebetabirr.ethiopia.presentation.components.RefreshStaggeredItem
import com.gebetabirr.ethiopia.presentation.components.GebetaLiquidSwitch
import com.gebetabirr.ethiopia.presentation.components.CryptoExchangeCards
import com.gebetabirr.ethiopia.presentation.components.GebetaBudgetEditSheet
import com.gebetabirr.ethiopia.presentation.components.GebetaBudgetProgressCard
import com.gebetabirr.ethiopia.presentation.components.GebetaMarkBadge
import com.gebetabirr.ethiopia.presentation.components.GebetaProgressiveBackdrop
import com.gebetabirr.ethiopia.presentation.components.captureGebetaProgressiveBackdrop
import com.gebetabirr.ethiopia.presentation.components.GebetaWavyCircularProgress
import com.gebetabirr.ethiopia.presentation.components.ManualTransactionDialog
import com.gebetabirr.ethiopia.presentation.components.MorphingEntryActionTypes
import com.gebetabirr.ethiopia.presentation.components.PendingSmsBanner
import com.gebetabirr.ethiopia.presentation.components.QuickDialAction
import com.gebetabirr.ethiopia.presentation.components.ReceiptCaptureDialog
import com.gebetabirr.ethiopia.presentation.components.SectionHeader
import com.gebetabirr.ethiopia.presentation.components.TotalBalanceCard
import com.gebetabirr.ethiopia.presentation.components.MonthlyMoneySummaryLauncherCard
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.distinctUntilChanged

@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    onAccountClick: (Long, String, Boolean) -> Unit,
    widgetManualEntryRequestId: Long = 0L,
    onWidgetManualEntryRequestConsumed: (Long) -> Unit = {},
    arrivalUpdate: TransactionArrivalUpdate? = null,
    onArrivalUpdateConsumed: (Long) -> Unit = {},
    isArrivalFeedbackActive: Boolean = true,
    playLaunchMotion: Boolean = false,
    onReviewSms: () -> Unit = {},
    cryptoEnabled: Boolean = true,
    onCryptoClick: () -> Unit = {},
    onCryptoExchangeClick: (CryptoExchange, Boolean) -> Unit = { _, _ -> },
    sharedTransition: SharedCardTransitionContext? = null,
    progressiveBackdrop: GebetaProgressiveBackdrop? = null,
    onChromeScrollProgressChanged: (Float) -> Unit = {},
    onMonthlySummaryClick: () -> Unit = {}
) {
    val state by viewModel.uiState.collectAsState()
    var activeArrivalUpdate by remember { mutableStateOf<TransactionArrivalUpdate?>(null) }
    var arrivalNotice by remember { mutableStateOf<Pair<Long, String>?>(null) }
    val snackbarHostState = remember { SnackbarHostState() }
    val incomingArrivalNotice = arrivalUpdate
        ?.takeIf { it.arrivals.isNotEmpty() }
        ?.let { update ->
            pluralStringResource(
                R.plurals.transaction_arrival_notice,
                update.arrivals.size,
                update.arrivals.size
            )
        }

    LaunchedEffect(arrivalUpdate?.id) {
        val update = arrivalUpdate ?: return@LaunchedEffect
        activeArrivalUpdate = update
        if (incomingArrivalNotice != null) arrivalNotice = update.id to incomingArrivalNotice
        onArrivalUpdateConsumed(update.id)
    }
    LaunchedEffect(isArrivalFeedbackActive) {
        if (!isArrivalFeedbackActive) {
            activeArrivalUpdate = null
            arrivalNotice = null
            snackbarHostState.currentSnackbarData?.dismiss()
        }
    }
    LaunchedEffect(activeArrivalUpdate?.id) {
        if (activeArrivalUpdate != null) {
            delay(ARRIVAL_FEEDBACK_LIFETIME_MS)
            activeArrivalUpdate = null
        }
    }
    LaunchedEffect(arrivalNotice?.first) {
        val notice = arrivalNotice ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(
            message = notice.second,
            duration = SnackbarDuration.Short
        )
        if (arrivalNotice?.first == notice.first) arrivalNotice = null
    }

    val smsPermissionGranted = rememberReadSmsPermission()
    val dashboardListState = rememberLazyListState()
    val scrollRampPx = with(LocalDensity.current) { 48.dp.toPx().coerceAtLeast(1f) }
    val currentScrollProgressCallback by rememberUpdatedState(onChromeScrollProgressChanged)

    LaunchedEffect(dashboardListState, scrollRampPx) {
        snapshotFlow {
            dashboardListState.firstVisibleItemIndex.toFloat() +
                dashboardListState.firstVisibleItemScrollOffset / scrollRampPx
        }
            .distinctUntilChanged()
            .collect { progress -> currentScrollProgressCallback(progress.coerceAtLeast(0f)) }
    }
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) viewModel.notifyBudgetThresholds()
    }
    val context = LocalContext.current
    val totalBankBalance = remember(state.accounts) {
        state.accounts.sumOf { account ->
            if (account.balance.isFinite()) account.balance else 0.0
        }
    }

    var showAllAccounts by rememberSaveable { mutableStateOf(false) }
    var selectedAccountIndex by rememberSaveable { mutableStateOf(0) }
    var showBudgetEditSheet by rememberSaveable { mutableStateOf(false) }
    var showManualEntry by remember { mutableStateOf(false) }
    var showReceiptCapture by remember { mutableStateOf(false) }
    var manualEntryType by remember { mutableStateOf(TransactionType.DEBIT) }
    var manualEntryDescription by remember { mutableStateOf("") }
    var manualEntryActionType by rememberSaveable {
        mutableStateOf(MorphingEntryActionTypes.MANUAL)
    }
    val transferEntryDescription = stringResource(R.string.manual_transfer_description)
    val receiptEntryDescription = stringResource(R.string.manual_receipt_description)

    LaunchedEffect(widgetManualEntryRequestId) {
        if (widgetManualEntryRequestId == 0L) return@LaunchedEffect
        manualEntryType = TransactionType.DEBIT
        manualEntryDescription = ""
        manualEntryActionType = MorphingEntryActionTypes.MANUAL
        showReceiptCapture = false
        showManualEntry = true
        onWidgetManualEntryRequestConsumed(widgetManualEntryRequestId)
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = {
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
            )
        },
        topBar = {
            DashboardTopBar(
                isScanning = state.isScanning,
                scanProgress = state.smsScanProgress,
                scanMatchedCount = state.smsScanMatchedCount,
                balancesHidden = state.hidden,
                onBalancesHiddenChange = viewModel::setBalancesHidden,
                onScan = viewModel::scanInbox
            )
        },
        floatingActionButton = {
            Box(
                modifier = Modifier.offset(
                    // Keep the quick-action dial above the overlaid Home navigation pill.
                    y = if (progressiveBackdrop != null) (-90).dp else 0.dp
                )
            ) {
                ContextualActionDial(
                    actions = listOf(
                        QuickDialAction(
                            MorphingEntryActionTypes.TRANSFER,
                            stringResource(R.string.quick_transfer),
                            Icons.Rounded.SwapHoriz
                        ),
                        QuickDialAction(
                            MorphingEntryActionTypes.RECEIPT,
                            stringResource(R.string.scan_receipt),
                            Icons.Rounded.ReceiptLong
                        ),
                        QuickDialAction(
                            MorphingEntryActionTypes.MANUAL,
                            stringResource(R.string.add_manual_entry),
                            Icons.Rounded.Edit
                        )
                    ),
                    onAction = { action ->
                        when (action) {
                            MorphingEntryActionTypes.TRANSFER -> {
                                manualEntryActionType = MorphingEntryActionTypes.TRANSFER
                                manualEntryType = TransactionType.DEBIT
                                manualEntryDescription = transferEntryDescription
                                showManualEntry = true
                            }
                            MorphingEntryActionTypes.RECEIPT -> {
                                manualEntryActionType = MorphingEntryActionTypes.RECEIPT
                                showReceiptCapture = true
                            }
                            MorphingEntryActionTypes.MANUAL -> {
                                manualEntryActionType = MorphingEntryActionTypes.MANUAL
                                manualEntryType = TransactionType.DEBIT
                                manualEntryDescription = ""
                                showManualEntry = true
                            }
                        }
                    },
                    sharedTransition = sharedTransition
                )
            }
        }
    ) { padding ->
        GebetaElasticRefreshBox(
            isRefreshing = state.isScanning,
            onRefresh = viewModel::scanInbox,
            enabled = smsPermissionGranted,
            refreshFailed = state.scanFailed,
            onRetry = viewModel::scanInbox,
            playfulRefreshEnabled = state.playfulRefreshEnabled,
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            val dashboardListModifier = if (progressiveBackdrop != null) {
                Modifier
                    .fillMaxSize()
                    .captureGebetaProgressiveBackdrop(progressiveBackdrop)
            } else {
                Modifier.fillMaxSize()
            }
            LazyColumn(
                state = dashboardListState,
                modifier = dashboardListModifier,
                contentPadding = PaddingValues(top = 10.dp, bottom = 120.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                state.pendingSmsReviews.firstOrNull()?.let { review ->
                    item(key = "pending-sms-${review.id}") {
                        RefreshStaggeredItem(index = 0) {
                            PendingSmsBanner(
                                item = review,
                                onApprove = {
                                    if (!viewModel.approveSuggestedSms(review)) onReviewSms()
                                },
                                onDismiss = { viewModel.dismissSmsReview(review.id) },
                                onReview = onReviewSms,
                                modifier = Modifier.padding(horizontal = 16.dp)
                            )
                        }
                    }
                }

                if (state.accounts.isNotEmpty()) {
                    item(key = "home-total-balance") {
                        RefreshStaggeredItem(index = 1) {
                            TotalBalanceCard(
                                totalBalance = totalBankBalance,
                                isBalanceHidden = state.hidden,
                                modifier = Modifier.padding(horizontal = 16.dp)
                            )
                        }
                    }
                }

                item(key = "home-monthly-budget") {
                    RefreshStaggeredItem(index = 2) {
                        GebetaBudgetProgressCard(
                            state = state.budget,
                            balancesHidden = state.hidden,
                            onEdit = { showBudgetEditSheet = true },
                            modifier = Modifier.padding(horizontal = 16.dp)
                        )
                    }
                }

                item(key = "home-monthly-money-summary") {
                    RefreshStaggeredItem(index = 3) {
                        MonthlyMoneySummaryLauncherCard(
                            summary = state.monthlyMoneySummary,
                            onClick = onMonthlySummaryClick,
                            modifier = Modifier.padding(horizontal = 16.dp)
                        )
                    }
                }

                if (state.accounts.isEmpty()) {
                    item(key = "home-bank-heading") {
                        RefreshStaggeredItem(index = 4) {
                            SectionHeader(title = stringResource(R.string.accounts_and_wallets))
                        }
                    }
                    item(key = "home-bank-empty") {
                        RefreshStaggeredItem(index = 5) {
                            EmptyBankTrackerCard(
                                onScan = viewModel::scanInbox,
                                modifier = Modifier.padding(horizontal = 16.dp)
                            )
                        }
                    }
                } else {
                    item(key = "home-bank-deck") {
                        RefreshStaggeredItem(index = 4) {
                            AccountDeckFanOut(
                                accounts = state.accounts,
                                isExpanded = showAllAccounts,
                                isBalanceHidden = state.hidden,
                                selectedIndex = selectedAccountIndex,
                                onToggleExpanded = { showAllAccounts = !showAllAccounts },
                                onAccountClick = { accountId ->
                                    val account = state.accounts.firstOrNull {
                                        it.id.toString() == accountId
                                    }
                                    if (account != null) {
                                        onAccountClick(account.id, account.bankCode, state.hidden)
                                    }
                                },
                                modifier = Modifier.fillMaxWidth(),
                                onSelectedIndexChange = { selectedAccountIndex = it },
                                sharedTransition = sharedTransition,
                                playBalanceReveal = playLaunchMotion,
                                arrivalUpdate = activeArrivalUpdate,
                                headerContent = { toggleMode, toggleDescription, countLabel ->
                                    SectionHeader(
                                        title = stringResource(R.string.accounts_and_wallets),
                                        countLabel = countLabel,
                                        actionLabel = stringResource(
                                            if (showAllAccounts) R.string.show_less else R.string.view_all
                                        ),
                                        actionContentDescription = toggleDescription,
                                        onActionClick = toggleMode
                                    )
                                }
                            )
                        }
                    }
                }

                if (cryptoEnabled) {
                    item(key = "home-crypto-wallet-header") {
                        RefreshStaggeredItem(index = 5) {
                            SectionHeader(
                                title = stringResource(R.string.crypto_home_wallet_heading),
                                subtitle = stringResource(R.string.crypto_home_wallet_subtitle),
                                actionLabel = stringResource(R.string.view_all),
                                onActionClick = onCryptoClick
                            )
                        }
                    }
                    item(key = "home-crypto-wallet-card") {
                        RefreshStaggeredItem(index = 6) {
                            CryptoExchangeCards(
                                balances = state.cryptoBalances,
                                hidden = state.hidden,
                                onExchangeClick = { exchange ->
                                    onCryptoExchangeClick(exchange, state.hidden)
                                },
                                modifier = Modifier.padding(horizontal = 16.dp),
                                sharedTransition = sharedTransition
                            )
                        }
                    }
                }
            }
        }
    }

    if (showBudgetEditSheet) {
        GebetaBudgetEditSheet(
            targets = state.budget.targets,
            balancesHidden = state.hidden,
            onSave = { providerCode, amountEtb ->
                viewModel.setMonthlyBudgetLimit(providerCode, amountEtb)
                showBudgetEditSheet = false
                if (amountEtb != null &&
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.POST_NOTIFICATIONS
                    ) != PackageManager.PERMISSION_GRANTED
                ) {
                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            },
            onDismiss = { showBudgetEditSheet = false }
        )
    }

    if (showReceiptCapture) {
        ReceiptCaptureDialog(
            onContinueToEntry = {
                manualEntryActionType = MorphingEntryActionTypes.RECEIPT
                manualEntryType = TransactionType.DEBIT
                manualEntryDescription = receiptEntryDescription
                showReceiptCapture = false
                showManualEntry = true
            },
            onDismiss = { showReceiptCapture = false }
        )
    }
    ManualTransactionDialog(
        visible = showManualEntry,
        accounts = state.accounts,
        initialType = manualEntryType,
        initialDescription = manualEntryDescription,
        actionType = manualEntryActionType,
        sharedTransition = sharedTransition,
        onSave = { bankCode, type, amount, description, timestamp, counterparty ->
            viewModel.addManualTransaction(bankCode, type, amount, description, timestamp, counterparty)
            showManualEntry = false
            showReceiptCapture = false
        },
        onDismiss = { showManualEntry = false }
    )
}

@Composable
private fun rememberReadSmsPermission(): Boolean {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var permissionGranted by remember(context) {
        mutableStateOf(hasReadSmsPermission(context))
    }

    DisposableEffect(context, lifecycleOwner) {
        val refreshPermissionState = {
            permissionGranted = hasReadSmsPermission(context)
        }
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) refreshPermissionState()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        refreshPermissionState()
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    return permissionGranted
}

private fun hasReadSmsPermission(context: Context): Boolean =
    ContextCompat.checkSelfPermission(context, Manifest.permission.READ_SMS) ==
        PackageManager.PERMISSION_GRANTED

@Composable
private fun DashboardTopBar(
    isScanning: Boolean,
    scanProgress: Float?,
    scanMatchedCount: Int,
    balancesHidden: Boolean,
    onBalancesHiddenChange: (Boolean) -> Unit,
    onScan: () -> Unit
) {
    var showScanCompletion by remember { mutableStateOf(false) }
    LaunchedEffect(isScanning, scanProgress) {
        if (isScanning) {
            showScanCompletion = false
        } else if (scanProgress == 1f) {
            showScanCompletion = true
            delay(SCAN_COMPLETION_BADGE_DURATION_MS)
            showScanCompletion = false
        } else {
            showScanCompletion = false
        }
    }
    val scanStatus = when {
        isScanning -> 1
        showScanCompletion && scanProgress == 1f -> 2
        else -> 0
    }
    val scanProgressDescription = stringResource(
        R.string.sms_scan_progress_accessibility,
        scanMatchedCount
    )
    val scanCompletionDescription = stringResource(
        R.string.sms_scan_complete_accessibility,
        scanMatchedCount
    )
    val scanDescription = when (scanStatus) {
        1 -> scanProgressDescription
        2 -> scanCompletionDescription
        else -> stringResource(R.string.scan_sms)
    }

    Surface(color = MaterialTheme.colorScheme.surface) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            GebetaMarkBadge(size = 42.dp, cornerRadius = 14.dp)
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = stringResource(R.string.dashboard_title),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            GebetaLiquidSwitch(
                checked = balancesHidden,
                onCheckedChange = onBalancesHiddenChange,
                contentDescription = stringResource(
                    if (balancesHidden) R.string.show_balances else R.string.hide_balances
                )
            )
            val scanButtonWidth by animateDpAsState(
                targetValue = if (scanStatus != 0) 108.dp else 44.dp,
                animationSpec = spring(dampingRatio = 0.82f, stiffness = 480f),
                label = "scan-button-width"
            )
            val scanButtonCorner by animateDpAsState(
                targetValue = if (scanStatus != 0) 22.dp else 15.dp,
                animationSpec = spring(dampingRatio = 0.86f, stiffness = 560f),
                label = "scan-button-corner"
            )
            val scanButtonGlow by animateDpAsState(
                targetValue = if (scanStatus != 0) 10.dp else 6.dp,
                animationSpec = spring(dampingRatio = 0.84f, stiffness = 520f),
                label = "scan-button-glow"
            )
            Box(
                modifier = Modifier
                    .width(scanButtonWidth)
                    .height(44.dp)
                    .shadow(
                        elevation = scanButtonGlow,
                        shape = RoundedCornerShape(scanButtonCorner),
                        clip = false,
                        ambientColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.2f),
                        spotColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.38f)
                    )
                    .clip(RoundedCornerShape(scanButtonCorner))
                    .background(MaterialTheme.colorScheme.primaryContainer)
                    .clickable(enabled = !isScanning, onClick = onScan)
                    .semantics {
                        contentDescription = scanDescription
                        if (scanStatus == 2) liveRegion = LiveRegionMode.Polite
                    },
                contentAlignment = Alignment.Center
            ) {
                AnimatedContent(
                    targetState = scanStatus,
                    contentAlignment = Alignment.Center,
                    transitionSpec = {
                        (fadeIn(tween(140)) + scaleIn(initialScale = 0.78f, animationSpec = tween(180))) togetherWith
                            (fadeOut(tween(110)) + scaleOut(targetScale = 0.84f, animationSpec = tween(140)))
                    },
                    label = "scan-button-progress-morph"
                ) { status ->
                    if (status != 0) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            GebetaWavyCircularProgress(
                                progress = if (status == 2) 1f else scanProgress,
                                modifier = Modifier.size(18.dp),
                                size = 18.dp,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                isCompleted = status == 2,
                                accessibilityLabel = if (status == 2) {
                                    scanCompletionDescription
                                } else {
                                    scanProgressDescription
                                },
                                completionDescription = scanCompletionDescription
                            )
                            Text(
                                text = stringResource(
                                    if (status == 2) R.string.sms_scan_complete_status
                                    else R.string.scanning_sms
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                maxLines = 1
                            )
                        }
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }
}

private const val SCAN_COMPLETION_BADGE_DURATION_MS = 1_400L
private const val ARRIVAL_FEEDBACK_LIFETIME_MS = 1_700L

@Composable
private fun EmptyBankTrackerCard(
    onScan: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 26.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.primaryContainer
            ) {
                Icon(
                    imageVector = Icons.Rounded.AccountBalanceWallet,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.padding(13.dp).size(26.dp)
                )
            }
            Text(
                text = stringResource(R.string.no_accounts_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = stringResource(R.string.no_accounts_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            PrimaryGlowingButton(
                onClick = onScan,
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = 14.dp
            ) {
                Text(stringResource(R.string.scan_sms), fontWeight = FontWeight.SemiBold)
            }
        }
    }
}
