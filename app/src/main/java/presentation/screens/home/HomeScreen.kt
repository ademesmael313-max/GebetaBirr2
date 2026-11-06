package com.gebetabirr.ethiopia.presentation.screens.home

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.ShowChart
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.gebetabirr.ethiopia.R
import com.gebetabirr.ethiopia.domain.model.CryptoBalance
import com.gebetabirr.ethiopia.domain.model.CryptoExchange
import com.gebetabirr.ethiopia.domain.model.CryptoTransaction
import com.gebetabirr.ethiopia.domain.model.MobileBalanceFeedback
import com.gebetabirr.ethiopia.domain.model.MobileBalanceSnapshot
import com.gebetabirr.ethiopia.domain.model.MobileNetwork
import com.gebetabirr.ethiopia.domain.model.PropFirmAccountSummary
import com.gebetabirr.ethiopia.domain.model.SmsReviewItem
import com.gebetabirr.ethiopia.domain.model.TransactionType
import com.gebetabirr.ethiopia.presentation.components.AccountListRow
import com.gebetabirr.ethiopia.presentation.components.AccountWalletCard
import com.gebetabirr.ethiopia.presentation.components.ContextualActionDial
import com.gebetabirr.ethiopia.presentation.components.CryptoExchangeCards
import com.gebetabirr.ethiopia.presentation.components.CryptoTransactionCard
import com.gebetabirr.ethiopia.presentation.components.LiquidGoalCard
import com.gebetabirr.ethiopia.presentation.components.ManualTransactionDialog
import com.gebetabirr.ethiopia.presentation.components.MobileOperatorBalanceSection
import com.gebetabirr.ethiopia.presentation.components.PendingSmsBanner
import com.gebetabirr.ethiopia.presentation.components.QuickDialAction
import com.gebetabirr.ethiopia.presentation.components.ReceiptCaptureDialog
import com.gebetabirr.ethiopia.presentation.components.SavingsGoalDialog
import com.gebetabirr.ethiopia.presentation.components.GebetaLockupCard
import com.gebetabirr.ethiopia.presentation.components.GebetaMarkBadge
import com.gebetabirr.ethiopia.presentation.components.NetWorthCard
import com.gebetabirr.ethiopia.presentation.components.MorphingFilterDock
import com.gebetabirr.ethiopia.presentation.components.NoticeBanner
import com.gebetabirr.ethiopia.presentation.components.PageIndicator
import com.gebetabirr.ethiopia.presentation.components.PropFirmWalletCard
import com.gebetabirr.ethiopia.presentation.components.SectionHeader
import com.gebetabirr.ethiopia.presentation.components.SoftDivider
import com.gebetabirr.ethiopia.presentation.components.TransactionItem
import java.util.Calendar

@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    onAccountClick: (Long, String) -> Unit,
    onSeeAllTransactions: () -> Unit = {},
    onOpenTradingJournal: () -> Unit = {},
    launchMotion: HomeLaunchMotion = HomeLaunchMotion.MORPHING_FILTER_DOCK,
    playLaunchMotion: Boolean = false,
    animateTotalOnLaunch: Boolean = false,
    onReviewSms: () -> Unit = {},
    cryptoEnabled: Boolean = true,
    onCryptoClick: () -> Unit = {},
    onCryptoExchangeClick: (CryptoExchange) -> Unit = {},
    propFirmTrackingEnabled: Boolean = false,
    onPropFirmClick: (String?) -> Unit = {}
) {
    val state by viewModel.uiState.collectAsState()
    val accountCardCount = state.accounts.size

    val pagerState = rememberPagerState(pageCount = { accountCardCount.coerceAtLeast(1) })
    var showAllAccounts by rememberSaveable { mutableStateOf(false) }
    var selectedRecentFilter by rememberSaveable { mutableStateOf(0) }
    val recentFilterLabels = listOf(
        stringResource(R.string.tab_all),
        stringResource(R.string.income),
        stringResource(R.string.expense)
    )
    val effectiveLaunchMotion = if (
        state.accounts.isNotEmpty() && state.recentTransactions.isEmpty() &&
        launchMotion != HomeLaunchMotion.FLUID_BALANCE
    ) {
        HomeLaunchMotion.FLUID_BALANCE
    } else {
        launchMotion
    }
    var bannerDismissed by rememberSaveable { mutableStateOf(false) }
    var showManualEntry by remember { mutableStateOf(false) }
    var showReceiptCapture by remember { mutableStateOf(false) }
    var manualEntryType by remember { mutableStateOf(TransactionType.DEBIT) }
    var manualEntryDescription by remember { mutableStateOf("") }
    var showGoalEditor by remember { mutableStateOf(false) }
    val context = LocalContext.current
    var pendingBalanceNetwork by remember { mutableStateOf<MobileNetwork?>(null) }
    var showUssdPermissionDialog by rememberSaveable { mutableStateOf(false) }
    val ussdPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        val network = pendingBalanceNetwork
        pendingBalanceNetwork = null
        if (network != null && granted) {
            viewModel.checkMobileBalance(network)
        } else if (network != null) {
            viewModel.reportMobileBalanceFeedback(MobileBalanceFeedback.PERMISSION_REQUIRED)
        }
    }

    fun checkMobileBalance(network: MobileNetwork) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            viewModel.reportMobileBalanceFeedback(MobileBalanceFeedback.UNSUPPORTED)
        } else if (
            ContextCompat.checkSelfPermission(context, Manifest.permission.CALL_PHONE) ==
            PackageManager.PERMISSION_GRANTED
        ) {
            viewModel.checkMobileBalance(network)
        } else {
            pendingBalanceNetwork = network
            showUssdPermissionDialog = true
        }
    }

    fun dialMobileBalance(network: MobileNetwork) {
        viewModel.reportMobileBalanceFeedback(MobileBalanceFeedback.MANUAL_DIAL)
        try {
            context.startActivity(
                Intent(
                    Intent.ACTION_DIAL,
                    Uri.parse("tel:${Uri.encode(network.ussdCode)}")
                )
            )
        } catch (_: ActivityNotFoundException) {
            viewModel.reportMobileBalanceFeedback(MobileBalanceFeedback.UNAVAILABLE)
        }
    }

    if (showUssdPermissionDialog) {
        AlertDialog(
            onDismissRequest = {
                showUssdPermissionDialog = false
                pendingBalanceNetwork = null
            },
            title = { Text(stringResource(R.string.mobile_balance_permission_title)) },
            text = { Text(stringResource(R.string.mobile_balance_permission_body)) },
            confirmButton = {
                TextButton(onClick = {
                    val network = pendingBalanceNetwork
                    showUssdPermissionDialog = false
                    if (network != null) {
                        ussdPermissionLauncher.launch(Manifest.permission.CALL_PHONE)
                    } else {
                        pendingBalanceNetwork = null
                    }
                }) {
                    Text(stringResource(R.string.crypto_continue))
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    showUssdPermissionDialog = false
                    pendingBalanceNetwork = null
                }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }

    LaunchedEffect(state.isDemoData) {
        if (!state.isDemoData) bannerDismissed = false
    }

    // Keep the animation off entirely when idle so the dashboard doesn't recompose every frame.
    val rotation = if (state.isScanning) {
        val infiniteTransition = rememberInfiniteTransition(label = "scan")
        val angle by infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(1000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "rotation"
        )
        angle
    } else {
        0f
    }

    // Keep the bank-card carousel on a valid page if an account is removed.
    LaunchedEffect(accountCardCount) {
        if (accountCardCount > 0 && pagerState.currentPage >= accountCardCount) {
            pagerState.scrollToPage(accountCardCount - 1)
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            DashboardTopBar(
                isScanning = state.isScanning,
                rotation = rotation,
                onScan = { viewModel.scanInbox() }
            )
        },
        floatingActionButton = {
            ContextualActionDial(
                actions = listOf(
                    QuickDialAction("transfer", stringResource(R.string.quick_transfer), Icons.Rounded.SwapHoriz),
                    QuickDialAction("receipt", stringResource(R.string.scan_receipt), Icons.Rounded.ReceiptLong),
                    QuickDialAction("manual", stringResource(R.string.add_manual_entry), Icons.Rounded.Edit)
                ),
                onAction = { action ->
                    when (action) {
                        "transfer" -> {
                            manualEntryType = TransactionType.DEBIT
                            manualEntryDescription = "Transfer"
                            showManualEntry = true
                        }
                        "receipt" -> showReceiptCapture = true
                        "manual" -> {
                            manualEntryType = TransactionType.DEBIT
                            manualEntryDescription = ""
                            showManualEntry = true
                        }
                    }
                }
            )
        }
    ) { padding ->
        if (state.isEmpty) {
            EmptyDashboard(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                onLoadDemo = { viewModel.loadDemoData() },
                onScan = { viewModel.scanInbox() },
                pendingReview = state.pendingSmsReviews.firstOrNull(),
                onApproveReview = { review ->
                    if (!viewModel.approveSuggestedSms(review)) onReviewSms()
                },
                onDismissReview = { review -> viewModel.dismissSmsReview(review.id) },
                onReviewSms = onReviewSms,
                onOpenTradingJournal = onOpenTradingJournal,
                cryptoEnabled = cryptoEnabled,
                cryptoBalances = state.cryptoBalances,
                cryptoTransactions = state.cryptoTransactions,
                cryptoHidden = state.hidden,
                onOpenCrypto = onCryptoClick,
                onCryptoExchangeClick = onCryptoExchangeClick,
                propFirmTrackingEnabled = propFirmTrackingEnabled,
                propFirmAccounts = state.propFirmAccounts,
                propFirmHidden = state.hidden,
                onPropFirmClick = onPropFirmClick,
                mobileBalanceSnapshots = state.mobileBalanceSnapshots,
                checkingMobileBalance = state.checkingMobileBalance,
                mobileBalanceFeedback = state.mobileBalanceFeedback,
                onCheckMobileBalance = ::checkMobileBalance,
                onDialMobileBalance = ::dialMobileBalance
            )
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentPadding = PaddingValues(top = 4.dp, bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                item {
                    GreetingRow(accountCount = state.accounts.size)
                }

                state.pendingSmsReviews.firstOrNull()?.let { review ->
                    item(key = "pending-sms-${review.id}") {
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

                item {
                    NetWorthCard(
                        total = state.totalBalance,
                        todayIn = state.todayIn,
                        todayOut = state.todayOut,
                        netFlow = state.netFlow,
                        hidden = state.hidden,
                        onToggleHidden = { viewModel.toggleHidden() },
                        modifier = Modifier.padding(horizontal = 16.dp),
                        playLaunchWave = playLaunchMotion &&
                            effectiveLaunchMotion == HomeLaunchMotion.FLUID_BALANCE,
                        animateTotalOnLaunch = animateTotalOnLaunch
                    )
                }

                item {
                    LiquidGoalCard(
                        goal = state.savingsGoal,
                        hidden = state.hidden,
                        onEdit = { showGoalEditor = true },
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                }

                item(key = "home-trading-journal") {
                    TradingJournalHomeCard(
                        onClick = onOpenTradingJournal,
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                }

                if (state.isDemoData && !bannerDismissed) {
                    item {
                        NoticeBanner(
                            title = stringResource(R.string.demo_banner_title),
                            message = stringResource(R.string.demo_banner_desc),
                            icon = Icons.Rounded.Info,
                            actionLabel = stringResource(R.string.scan_sms),
                            onAction = { viewModel.scanInbox() },
                            onDismiss = { bannerDismissed = true },
                            modifier = Modifier.padding(horizontal = 16.dp)
                        )
                    }
                }

                item {
                    SectionHeader(
                        title = stringResource(R.string.accounts_and_wallets),
                        countLabel = "${pagerState.currentPage + 1}/$accountCardCount",
                        actionLabel = stringResource(
                            if (showAllAccounts) R.string.show_less else R.string.view_all
                        ),
                        onActionClick = { showAllAccounts = !showAllAccounts }
                    )
                }

                item {
                    HorizontalPager(
                        state = pagerState,
                        contentPadding = PaddingValues(horizontal = 28.dp),
                        pageSpacing = 10.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) { page ->
                        state.accounts.getOrNull(page)?.let { account ->
                            val logoSwipeOffset = (
                                pagerState.currentPage - page + pagerState.currentPageOffsetFraction
                            ).coerceIn(-1f, 1f)
                            AccountWalletCard(
                                account = account,
                                hidden = state.hidden,
                                onClick = { onAccountClick(account.id, account.bankCode) },
                                logoSwipeOffset = logoSwipeOffset,
                                isSelected = page == pagerState.currentPage,
                                playBalanceReveal = playLaunchMotion &&
                                    page == pagerState.currentPage
                            )
                        }
                    }
                }

                item {
                    PageIndicator(
                        pageCount = accountCardCount,
                        currentPage = pagerState.currentPage,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                item(key = "home-expanded-accounts") {
                    AnimatedVisibility(
                        visible = showAllAccounts,
                        enter = expandVertically(
                            expandFrom = Alignment.Top,
                            animationSpec = tween(260)
                        ) + fadeIn(animationSpec = tween(180)),
                        exit = shrinkVertically(
                            shrinkTowards = Alignment.Top,
                            animationSpec = tween(220)
                        ) + fadeOut(animationSpec = tween(140))
                    ) {
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp),
                            shape = RoundedCornerShape(20.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surface
                            ),
                            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
                        ) {
                            Column {
                                state.accounts.forEachIndexed { index, account ->
                                    AccountListRow(
                                        account = account,
                                        hidden = state.hidden,
                                        onClick = { onAccountClick(account.id, account.bankCode) }
                                    )
                                    if (index < state.accounts.lastIndex) {
                                        SoftDivider(modifier = Modifier.padding(start = 68.dp))
                                    }
                                }
                            }
                        }
                    }
                }

                item(key = "home-mobile-operator-balances") {
                    MobileOperatorBalanceSection(
                        snapshots = state.mobileBalanceSnapshots,
                        hidden = state.hidden,
                        checkingNetwork = state.checkingMobileBalance,
                        feedback = state.mobileBalanceFeedback,
                        onCheck = ::checkMobileBalance,
                        onDialManually = ::dialMobileBalance
                    )
                }

                if (propFirmTrackingEnabled) {
                    item(key = "home-prop-firm-wallets") {
                        PropFirmHomeSection(
                            accounts = state.propFirmAccounts,
                            hidden = state.hidden,
                            onOpenTracker = { onPropFirmClick(null) },
                            onAccountClick = { accountKey -> onPropFirmClick(accountKey) }
                        )
                    }
                }

                if (cryptoEnabled) {
                    item(key = "home-crypto-wallet-header") {
                        SectionHeader(
                            title = stringResource(R.string.crypto_home_wallet_heading),
                            subtitle = stringResource(R.string.crypto_home_wallet_subtitle),
                            actionLabel = stringResource(R.string.view_all),
                            onActionClick = onCryptoClick
                        )
                    }
                    item(key = "home-crypto-wallet-card") {
                        CryptoExchangeCards(
                            balances = state.cryptoBalances,
                            hidden = state.hidden,
                            onExchangeClick = onCryptoExchangeClick,
                            modifier = Modifier.padding(horizontal = 16.dp)
                        )
                    }
                }

                item {
                    SectionHeader(
                        title = stringResource(R.string.transactions),
                        subtitle = stringResource(R.string.recent_activity_subtitle),
                        actionLabel = stringResource(R.string.view_all),
                        onActionClick = onSeeAllTransactions
                    )
                }

                if (state.recentTransactions.isNotEmpty()) {
                    item {
                        MorphingFilterDock(
                            options = recentFilterLabels,
                            selectedIndex = selectedRecentFilter,
                            onSelectedIndexChange = { selectedRecentFilter = it },
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp)
                                .height(44.dp),
                            playLaunchSweep = playLaunchMotion &&
                                effectiveLaunchMotion == HomeLaunchMotion.MORPHING_FILTER_DOCK
                        )
                    }
                    item {
                        Text(
                            text = stringResource(R.string.transaction_spotlight_hint),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 20.dp)
                        )
                    }
                }

                item {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surface
                        ),
                        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
                    ) {
                        AnimatedContent(
                            targetState = selectedRecentFilter,
                            modifier = Modifier.fillMaxWidth(),
                            contentAlignment = Alignment.TopStart,
                            transitionSpec = {
                                val direction = if (targetState >= initialState) 1 else -1
                                (fadeIn(animationSpec = tween(180)) + slideInVertically(
                                    animationSpec = tween(220),
                                    initialOffsetY = { height -> direction * height / 12 }
                                )) togetherWith (fadeOut(animationSpec = tween(120)) + slideOutVertically(
                                    animationSpec = tween(180),
                                    targetOffsetY = { height -> -direction * height / 12 }
                                ))
                            },
                            label = "recent-filter-results"
                        ) { targetFilter ->
                            val filteredTransactions = when (targetFilter) {
                                1 -> state.recentTransactions.filter {
                                    it.type == TransactionType.CREDIT
                                }
                                2 -> state.recentTransactions.filter {
                                    it.type == TransactionType.DEBIT
                                }
                                else -> state.recentTransactions
                            }.take(5)

                            Column(modifier = Modifier.padding(vertical = 4.dp)) {
                                if (filteredTransactions.isEmpty()) {
                                    Text(
                                        text = stringResource(
                                            if (state.recentTransactions.isEmpty()) {
                                                R.string.no_transactions_yet
                                            } else {
                                                R.string.no_transactions_for_filter
                                            }
                                        ),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(24.dp)
                                    )
                                } else {
                                    filteredTransactions.forEachIndexed { index, transaction ->
                                        TransactionItem(
                                            transaction = transaction,
                                            isInternalTransfer = transaction.id in state.internalTransferIds,
                                            onEdit = { viewModel.updateTransaction(it) },
                                            spotlightOnLaunch = playLaunchMotion &&
                                                effectiveLaunchMotion == HomeLaunchMotion.TRANSACTION_SPOTLIGHT &&
                                                targetFilter == selectedRecentFilter &&
                                                index == 0
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                if (cryptoEnabled) {
                    item(key = "home-crypto-activity-preview") {
                        CryptoActivityPreview(
                            transactions = state.cryptoTransactions,
                            onOpenCrypto = onCryptoClick
                        )
                    }
                }
            }
        }
    }

    if (showReceiptCapture) {
        ReceiptCaptureDialog(
            onContinueToEntry = {
                manualEntryType = TransactionType.DEBIT
                manualEntryDescription = "Receipt"
                showManualEntry = true
            },
            onDismiss = { showReceiptCapture = false }
        )
    }
    if (showManualEntry) {
        ManualTransactionDialog(
            accounts = state.accounts,
            initialType = manualEntryType,
            initialDescription = manualEntryDescription,
            onSave = { bankCode, type, amount, description, timestamp, counterparty ->
                viewModel.addManualTransaction(bankCode, type, amount, description, timestamp, counterparty)
                showManualEntry = false
                showReceiptCapture = false
            },
            onDismiss = { showManualEntry = false }
        )
    }
    if (showGoalEditor) {
        SavingsGoalDialog(
            goal = state.savingsGoal,
            onSave = { goal ->
                viewModel.updateSavingsGoal(goal)
                showGoalEditor = false
            },
            onDismiss = { showGoalEditor = false }
        )
    }
}

@Composable
private fun TradingJournalHomeCard(
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.fillMaxWidth().clickable(onClick = onClick),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(15.dp))
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.ShowChart,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(23.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    stringResource(R.string.trade_journal_title),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    stringResource(R.string.trade_journal_home_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun CryptoActivityPreview(
    transactions: List<CryptoTransaction>,
    onOpenCrypto: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        SectionHeader(
            title = stringResource(R.string.crypto_home_activity_heading),
            subtitle = stringResource(R.string.crypto_home_activity_subtitle),
            countLabel = transactions.size.takeIf { it > 0 }?.toString(),
            actionLabel = stringResource(R.string.view_all),
            onActionClick = onOpenCrypto
        )
        if (transactions.isEmpty()) {
            Card(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surface
                ),
                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
            ) {
                Text(
                    text = stringResource(R.string.crypto_home_activity_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(20.dp)
                )
            }
        } else {
            transactions.take(3).forEach { transaction ->
                CryptoTransactionCard(
                    transaction = transaction,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)
                )
            }
        }
    }
}

@Composable
private fun PropFirmHomeSection(
    accounts: List<PropFirmAccountSummary>,
    hidden: Boolean,
    onOpenTracker: () -> Unit,
    onAccountClick: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val pagerState = rememberPagerState(pageCount = { accounts.size.coerceAtLeast(1) })

    LaunchedEffect(accounts.size) {
        if (accounts.isNotEmpty() && pagerState.currentPage >= accounts.size) {
            pagerState.scrollToPage(accounts.lastIndex)
        }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        SectionHeader(
            title = stringResource(R.string.prop_firm_tracking),
            countLabel = accounts.size.takeIf { it > 0 }?.let {
                "${pagerState.currentPage + 1}/$it"
            },
            actionLabel = stringResource(
                if (accounts.isEmpty()) R.string.prop_firm_connect_scan else R.string.view_all
            ),
            onActionClick = onOpenTracker
        )

        if (accounts.isEmpty()) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .clickable(onClick = onOpenTracker),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surface
                ),
                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(18.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AccountBalanceWallet,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.prop_firm_empty_title),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = stringResource(R.string.prop_firm_home_empty_body),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 3
                        )
                    }
                }
            }
        } else {
            HorizontalPager(
                state = pagerState,
                contentPadding = PaddingValues(horizontal = 28.dp),
                pageSpacing = 10.dp,
                modifier = Modifier.fillMaxWidth()
            ) { page ->
                accounts.getOrNull(page)?.let { account ->
                    val swipeOffset = (
                        pagerState.currentPage - page + pagerState.currentPageOffsetFraction
                    ).coerceIn(-1f, 1f)
                    PropFirmWalletCard(
                        account = account,
                        swipeOffset = swipeOffset,
                        isSelected = page == pagerState.currentPage,
                        hidden = hidden,
                        onClick = { onAccountClick(account.accountKey) }
                    )
                }
            }
            PageIndicator(
                pageCount = accounts.size,
                currentPage = pagerState.currentPage,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun DashboardTopBar(
    isScanning: Boolean,
    rotation: Float,
    onScan: () -> Unit
) {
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
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = stringResource(R.string.dashboard_title),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(15.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer)
                    .clickable(enabled = !isScanning, onClick = onScan),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = stringResource(R.string.scan_sms),
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier
                        .size(20.dp)
                        .then(if (isScanning) Modifier.rotate(rotation) else Modifier)
                )
            }
        }
    }
}

@Composable
private fun GreetingRow(accountCount: Int) {
    val greetingRes = remember {
        when (Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) {
            in 0..11 -> R.string.greeting_morning
            in 12..16 -> R.string.greeting_afternoon
            else -> R.string.greeting_evening
        }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(greetingRes),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = stringResource(R.string.greeting_subtitle),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground
            )
        }
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.primaryContainer
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Rounded.AccountBalanceWallet,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(15.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.accounts_count, accountCount),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
        }
    }
}

@Composable
private fun EmptyDashboard(
    modifier: Modifier = Modifier,
    onLoadDemo: () -> Unit,
    onScan: () -> Unit,
    pendingReview: SmsReviewItem?,
    onApproveReview: (SmsReviewItem) -> Unit,
    onDismissReview: (SmsReviewItem) -> Unit,
    onReviewSms: () -> Unit,
    onOpenTradingJournal: () -> Unit,
    cryptoEnabled: Boolean,
    cryptoBalances: List<CryptoBalance>,
    cryptoTransactions: List<CryptoTransaction>,
    cryptoHidden: Boolean,
    onOpenCrypto: () -> Unit,
    onCryptoExchangeClick: (CryptoExchange) -> Unit,
    propFirmTrackingEnabled: Boolean,
    propFirmAccounts: List<PropFirmAccountSummary>,
    propFirmHidden: Boolean,
    onPropFirmClick: (String?) -> Unit,
    mobileBalanceSnapshots: List<MobileBalanceSnapshot>,
    checkingMobileBalance: MobileNetwork?,
    mobileBalanceFeedback: MobileBalanceFeedback?,
    onCheckMobileBalance: (MobileNetwork) -> Unit,
    onDialMobileBalance: (MobileNetwork) -> Unit
) {
    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        pendingReview?.let { review ->
            PendingSmsBanner(
                item = review,
                onApprove = { onApproveReview(review) },
                onDismiss = { onDismissReview(review) },
                onReview = onReviewSms,
                modifier = Modifier.padding(bottom = 18.dp)
            )
        }
        GebetaLockupCard(logoHeight = 104.dp)
        Spacer(modifier = Modifier.height(20.dp))
        Text(
            text = stringResource(R.string.no_accounts_title),
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.no_accounts_subtitle),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(28.dp))
        Button(
            onClick = onScan,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
        ) {
            Text(stringResource(R.string.scan_sms), fontWeight = FontWeight.SemiBold)
        }
        Spacer(modifier = Modifier.height(10.dp))
        OutlinedButton(
            onClick = onLoadDemo,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
        ) {
            Text(stringResource(R.string.try_demo_data), fontWeight = FontWeight.SemiBold)
        }
        Spacer(modifier = Modifier.height(10.dp))
        OutlinedButton(
            onClick = onOpenTradingJournal,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth().height(52.dp)
        ) {
            Icon(Icons.Rounded.ShowChart, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.trade_journal_title), fontWeight = FontWeight.SemiBold)
        }
        Spacer(modifier = Modifier.height(24.dp))
        MobileOperatorBalanceSection(
            snapshots = mobileBalanceSnapshots,
            hidden = cryptoHidden,
            checkingNetwork = checkingMobileBalance,
            feedback = mobileBalanceFeedback,
            onCheck = onCheckMobileBalance,
            onDialManually = onDialMobileBalance
        )
        if (propFirmTrackingEnabled) {
            Spacer(modifier = Modifier.height(20.dp))
            PropFirmHomeSection(
                accounts = propFirmAccounts,
                hidden = propFirmHidden,
                onOpenTracker = { onPropFirmClick(null) },
                onAccountClick = { accountKey -> onPropFirmClick(accountKey) }
            )
        }
        if (cryptoEnabled) {
            Spacer(modifier = Modifier.height(20.dp))
            SectionHeader(
                title = stringResource(R.string.crypto_home_wallet_heading),
                subtitle = stringResource(R.string.crypto_home_wallet_subtitle),
                actionLabel = stringResource(R.string.view_all),
                onActionClick = onOpenCrypto
            )
            CryptoExchangeCards(
                balances = cryptoBalances,
                hidden = cryptoHidden,
                onExchangeClick = onCryptoExchangeClick
            )
            Spacer(modifier = Modifier.height(16.dp))
            CryptoActivityPreview(
                transactions = cryptoTransactions,
                onOpenCrypto = onOpenCrypto
            )
        }
    }
}
