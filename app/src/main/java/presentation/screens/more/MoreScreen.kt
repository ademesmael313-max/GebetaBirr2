package com.gebetabirr.ethiopia.presentation.screens.more

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.gebetabirr.ethiopia.R
import com.gebetabirr.ethiopia.domain.model.MobileBalanceFeedback
import com.gebetabirr.ethiopia.domain.model.MobileNetwork
import com.gebetabirr.ethiopia.domain.model.PropFirmAccountSummary
import com.gebetabirr.ethiopia.presentation.components.MobileOperatorBalanceSection
import com.gebetabirr.ethiopia.presentation.components.PageIndicator
import com.gebetabirr.ethiopia.presentation.components.PropFirmWalletCard
import com.gebetabirr.ethiopia.presentation.components.SectionHeader
import com.gebetabirr.ethiopia.presentation.screens.home.HomeViewModel
import com.gebetabirr.ethiopia.presentation.screens.home.TradingJournalHomeSection
import com.gebetabirr.ethiopia.presentation.screens.tradingjournal.TradeJournalViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MoreScreen(
    viewModel: HomeViewModel,
    tradeJournalViewModel: TradeJournalViewModel,
    propFirmTrackingEnabled: Boolean,
    onOpenPropFirm: (String?) -> Unit,
    onOpenTradingJournal: () -> Unit,
    onOpenQibla: () -> Unit
) {
    val state by viewModel.uiState.collectAsState()
    val journalState by tradeJournalViewModel.uiState.collectAsState()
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

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.tab_more),
                        fontWeight = FontWeight.Bold
                    )
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(top = 8.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            if (propFirmTrackingEnabled) {
                item(key = "more-prop-firm-accounts") {
                    PropFirmAccountsSection(
                        accounts = state.propFirmAccounts,
                        hidden = state.hidden,
                        onOpenTracker = { onOpenPropFirm(null) },
                        onAccountClick = { accountKey -> onOpenPropFirm(accountKey) }
                    )
                }
            }

            item(key = "more-mobile-balances") {
                MobileOperatorBalanceSection(
                    snapshots = state.mobileBalanceSnapshots,
                    hidden = state.hidden,
                    checkingNetwork = state.checkingMobileBalance,
                    feedback = state.mobileBalanceFeedback,
                    onCheck = ::checkMobileBalance,
                    onDialManually = ::dialMobileBalance
                )
            }

            item(key = "more-trading-journal") {
                TradingJournalHomeSection(
                    entries = journalState.entries,
                    hidden = state.hidden,
                    onOpenJournal = onOpenTradingJournal
                )
            }

            item(key = "more-tools-heading") {
                SectionHeader(
                    title = stringResource(R.string.more_tools_heading),
                    subtitle = stringResource(R.string.more_tools_subtitle)
                )
            }

            item(key = "more-qibla") {
                MoreToolCard(
                    title = stringResource(R.string.qibla_title),
                    subtitle = stringResource(R.string.qibla_subtitle),
                    onClick = onOpenQibla
                )
            }
        }
    }
}

@Composable
private fun PropFirmAccountsSection(
    accounts: List<PropFirmAccountSummary>,
    hidden: Boolean,
    onOpenTracker: () -> Unit,
    onAccountClick: (String) -> Unit
) {
    val pagerState = rememberPagerState(pageCount = { accounts.size.coerceAtLeast(1) })

    LaunchedEffect(accounts.size) {
        if (accounts.isNotEmpty() && pagerState.currentPage >= accounts.size) {
            pagerState.scrollToPage(accounts.lastIndex)
        }
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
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
private fun MoreToolCard(
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.primaryContainer
            ) {
                Icon(
                    imageVector = Icons.Rounded.Explore,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.padding(10.dp).size(22.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
