package com.gebetabirr.ethiopia.presentation.screens.home

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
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
import com.gebetabirr.ethiopia.domain.model.TransactionType
import com.gebetabirr.ethiopia.presentation.components.PrimaryGlowingButton
import com.gebetabirr.ethiopia.presentation.components.AccountListRow
import com.gebetabirr.ethiopia.presentation.components.AccountWalletCard
import com.gebetabirr.ethiopia.presentation.components.SharedCardTransitionContext
import com.gebetabirr.ethiopia.presentation.components.ContextualActionDial
import com.gebetabirr.ethiopia.presentation.components.GebetaElasticRefreshBox
import com.gebetabirr.ethiopia.presentation.components.GebetaLiquidSwitch
import com.gebetabirr.ethiopia.presentation.components.CryptoExchangeCards
import com.gebetabirr.ethiopia.presentation.components.GebetaMarkBadge
import com.gebetabirr.ethiopia.presentation.components.ManualTransactionDialog
import com.gebetabirr.ethiopia.presentation.components.PageIndicator
import com.gebetabirr.ethiopia.presentation.components.PendingSmsBanner
import com.gebetabirr.ethiopia.presentation.components.QuickDialAction
import com.gebetabirr.ethiopia.presentation.components.ReceiptCaptureDialog
import com.gebetabirr.ethiopia.presentation.components.SectionHeader
import com.gebetabirr.ethiopia.presentation.components.SoftDivider
import kotlinx.coroutines.launch

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    onAccountClick: (Long, String, Boolean) -> Unit,
    playLaunchMotion: Boolean = false,
    onReviewSms: () -> Unit = {},
    cryptoEnabled: Boolean = true,
    onCryptoClick: () -> Unit = {},
    onCryptoExchangeClick: (CryptoExchange, Boolean) -> Unit = { _, _ -> },
    sharedTransition: SharedCardTransitionContext? = null
) {
    val state by viewModel.uiState.collectAsState()
    val smsPermissionGranted = rememberReadSmsPermission()
    val accountCardCount = state.accounts.size
    val pagerState = rememberPagerState(pageCount = { accountCardCount.coerceAtLeast(1) })
    val coroutineScope = rememberCoroutineScope()

    var showAllAccounts by rememberSaveable { mutableStateOf(false) }
    var showManualEntry by remember { mutableStateOf(false) }
    var showReceiptCapture by remember { mutableStateOf(false) }
    var manualEntryType by remember { mutableStateOf(TransactionType.DEBIT) }
    var manualEntryDescription by remember { mutableStateOf("") }

    // Keep the account carousel on a valid page if an account is removed.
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
                balancesHidden = state.hidden,
                onBalancesHiddenChange = viewModel::setBalancesHidden,
                onScan = viewModel::scanInbox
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
        GebetaElasticRefreshBox(
            isRefreshing = state.isScanning,
            onRefresh = viewModel::scanInbox,
            enabled = smsPermissionGranted,
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(top = 10.dp, bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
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

                item(key = "home-bank-heading") {
                    SectionHeader(
                        title = stringResource(R.string.accounts_and_wallets),
                        countLabel = accountCardCount.takeIf { it > 0 }?.let {
                            "${pagerState.currentPage + 1}/$it"
                        },
                        actionLabel = if (accountCardCount > 0) {
                            stringResource(if (showAllAccounts) R.string.show_less else R.string.view_all)
                        } else {
                            null
                        },
                        onActionClick = if (accountCardCount > 0) {
                            { showAllAccounts = !showAllAccounts }
                        } else {
                            null
                        }
                    )
                }

                if (state.accounts.isEmpty()) {
                    item(key = "home-bank-empty") {
                        EmptyBankTrackerCard(
                            onScan = viewModel::scanInbox,
                            modifier = Modifier.padding(horizontal = 16.dp)
                        )
                    }
                } else {
                    item(key = "home-bank-cards") {
                        HorizontalPager(
                            state = pagerState,
                            key = { page -> state.accounts.getOrNull(page)?.id ?: page },
                            contentPadding = PaddingValues(horizontal = 28.dp),
                            pageSpacing = 10.dp,
                            modifier = Modifier.fillMaxWidth()
                        ) { page ->
                            state.accounts.getOrNull(page)?.let { account ->
                                val isCurrentPage = page == pagerState.currentPage
                                val logoSwipeOffset = (
                                    pagerState.currentPage - page + pagerState.currentPageOffsetFraction
                                ).coerceIn(-1f, 1f)
                                val openAccount = {
                                    onAccountClick(account.id, account.bankCode, state.hidden)
                                }
                                AccountWalletCard(
                                    account = account,
                                    hidden = state.hidden,
                                    onClick = {
                                        if (isCurrentPage) {
                                            openAccount()
                                        } else {
                                            coroutineScope.launch {
                                                pagerState.animateScrollToPage(page)
                                                withFrameNanos { }
                                                openAccount()
                                            }
                                        }
                                    },
                                    logoSwipeOffset = logoSwipeOffset,
                                    isSelected = isCurrentPage,
                                    playBalanceReveal = playLaunchMotion && isCurrentPage,
                                    sharedTransition = sharedTransition.takeIf { !showAllAccounts }
                                )
                            }
                        }
                    }

                    item(key = "home-bank-page-indicator") {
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
                                        key(account.id) {
                                            AccountListRow(
                                                account = account,
                                                hidden = state.hidden,
                                                onClick = {
                                                    onAccountClick(account.id, account.bankCode, state.hidden)
                                                },
                                                sharedTransition = sharedTransition.takeIf { showAllAccounts }
                                            )
                                            if (index < state.accounts.lastIndex) {
                                                SoftDivider(modifier = Modifier.padding(start = 68.dp))
                                            }
                                        }
                                    }
                                }
                            }
                        }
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

    if (showReceiptCapture) {
        ReceiptCaptureDialog(
            onContinueToEntry = {
                manualEntryType = TransactionType.DEBIT
                manualEntryDescription = "Receipt"
                showReceiptCapture = false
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
    balancesHidden: Boolean,
    onBalancesHiddenChange: (Boolean) -> Unit,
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
                contentDescription = stringResource(R.string.hide_balances)
            )
            val scanButtonWidth by animateDpAsState(
                targetValue = if (isScanning) 108.dp else 44.dp,
                animationSpec = spring(dampingRatio = 0.82f, stiffness = 480f),
                label = "scan-button-width"
            )
            val scanButtonCorner by animateDpAsState(
                targetValue = if (isScanning) 22.dp else 15.dp,
                animationSpec = spring(dampingRatio = 0.86f, stiffness = 560f),
                label = "scan-button-corner"
            )
            val scanButtonGlow by animateDpAsState(
                targetValue = if (isScanning) 10.dp else 6.dp,
                animationSpec = spring(dampingRatio = 0.84f, stiffness = 520f),
                label = "scan-button-glow"
            )
            val scanDescription = stringResource(
                if (isScanning) R.string.scanning_sms else R.string.scan_sms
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
                    .semantics { contentDescription = scanDescription },
                contentAlignment = Alignment.Center
            ) {
                AnimatedContent(
                    targetState = isScanning,
                    contentAlignment = Alignment.Center,
                    transitionSpec = {
                        (fadeIn(tween(140)) + scaleIn(initialScale = 0.78f, animationSpec = tween(180))) togetherWith
                            (fadeOut(tween(110)) + scaleOut(targetScale = 0.84f, animationSpec = tween(140)))
                    },
                    label = "scan-button-progress-morph"
                ) { scanning ->
                    if (scanning) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                strokeWidth = 2.dp
                            )
                            Text(
                                text = stringResource(R.string.scanning_sms),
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
