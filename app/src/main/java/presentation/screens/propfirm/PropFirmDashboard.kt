package com.gebetabirr.ethiopia.presentation.screens.propfirm

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Mail
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.gebetabirr.ethiopia.R

/** The dashboard's sections. Each one is short enough to finish on a single screen or two. */
enum class PropFirmTab(val labelRes: Int) {
    OVERVIEW(R.string.prop_firm_tab_overview),
    FIRMS(R.string.prop_firm_tab_firms),
    MONEY(R.string.prop_firm_tab_money),
    ACCOUNTS(R.string.prop_firm_tab_accounts),
    MAIL(R.string.prop_firm_tab_mail)
}

/** Badge content for a tab, e.g. the count of payout windows open now, or of excluded ads. */
@Composable
fun tabBadge(tab: PropFirmTab, state: PropFirmUiState): String? = when (tab) {
    PropFirmTab.OVERVIEW -> state.eligiblePayouts.size.takeIf { it > 0 }?.toString()
    PropFirmTab.FIRMS -> null
    PropFirmTab.MONEY -> null
    PropFirmTab.ACCOUNTS -> state.accounts.size.takeIf { it > 0 }?.toString()
    PropFirmTab.MAIL -> state.ads.size.takeIf { it > 0 }?.toString()
}

/**
 * The scrollable dashboard body, sectioned into tabs.
 *
 * Previously every card lived in one LazyColumn, so the page ran on for screens and the values
 * at the bottom (accounts, excluded mail) were effectively unreachable. Now the hero card stays
 * pinned at the top and only one section's detail is rendered at a time.
 */
@Composable
fun PropFirmDashboardBody(
    state: PropFirmUiState,
    tab: PropFirmTab,
    onTabSelected: (PropFirmTab) -> Unit,
    onOpenImport: () -> Unit,
    onSetAmount: (Long, Double?) -> Unit,
    onCleanupUnverified: () -> Unit,
    onClear: () -> Unit,
    onOpenFirm: (String) -> Unit = {}
) {
    Column(Modifier.fillMaxSize()) {
        Column(Modifier.padding(horizontal = 16.dp)) {
            val (alpha, scale) = rememberEntrance(0)
            Box(Modifier.graphicsLayer { this.alpha = alpha; scaleX = scale; scaleY = scale }) {
                PropFirmHeroCard(state = state)
            }
        }

        Spacer(Modifier.height(12.dp))
        GebetaPropSectionTabs(
            selected = tab,
            state = state,
            onSelected = onTabSelected,
            modifier = Modifier.padding(horizontal = 16.dp)
        )
        Spacer(Modifier.height(12.dp))

        AnimatedContent(
            targetState = tab,
            modifier = Modifier.weight(1f).fillMaxWidth().clipToBounds(),
            transitionSpec = {
                val movingForward = targetState.ordinal > initialState.ordinal
                (
                    slideInHorizontally(
                        animationSpec = tween(280, easing = FastOutSlowInEasing),
                        initialOffsetX = { width ->
                            val travel = width / 5
                            if (movingForward) travel else -travel
                        }
                    ) + fadeIn(animationSpec = tween(190))
                ) togetherWith (
                    slideOutHorizontally(
                        animationSpec = tween(280, easing = FastOutSlowInEasing),
                        targetOffsetX = { width ->
                            val travel = width / 5
                            if (movingForward) -travel else travel
                        }
                    ) + fadeOut(animationSpec = tween(150))
                ) using SizeTransform(clip = false)
            },
            label = "prop-firm-section-content"
        ) { visibleTab ->
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                when (visibleTab) {
                    PropFirmTab.OVERVIEW -> overviewItems(state)
                    PropFirmTab.FIRMS -> firmItems(state, onOpenFirm)
                    PropFirmTab.MONEY -> moneyItems(state, onSetAmount)
                    PropFirmTab.ACCOUNTS -> accountItems(state)
                    PropFirmTab.MAIL -> mailItems(state)
                }

                item(key = "import-again") {
                    Spacer(Modifier.height(4.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        androidx.compose.material3.OutlinedButton(
                            onClick = onOpenImport,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                Icons.Default.Mail,
                                contentDescription = null,
                                modifier = Modifier.width(16.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.prop_firm_reimport))
                        }
                        androidx.compose.material3.TextButton(onClick = onClear) {
                            Text(
                                stringResource(R.string.prop_firm_clear_data),
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                    if (state.hasUnverifiedFinancialRecords) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            stringResource(R.string.prop_firm_cleanup_legacy_explanation),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        androidx.compose.material3.OutlinedButton(
                            onClick = onCleanupUnverified,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(stringResource(R.string.prop_firm_cleanup_legacy_button))
                        }
                    }
                    state.lastCleanupCount?.let { removed ->
                        Text(
                            stringResource(R.string.prop_firm_cleanup_legacy_result, removed),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------- Overview

private fun LazyListScope.overviewItems(state: PropFirmUiState) {
    if (state.eligiblePayouts.isNotEmpty() || state.payoutWindows.isNotEmpty()) {
        item(key = "payout-windows") { PayoutWindowCard(windows = state.payoutWindows) }
    }
    item(key = "breakeven") {
        BreakevenCard(
            insights = state.insights,
            purchasesMissingAmount = state.summary.purchasesMissingAmount,
            isHidden = state.balancesHidden
        )
    }
    item(key = "equity") {
        EquityCurveCard(
            points = state.equityCurve,
            isHidden = state.balancesHidden,
            unknownPurchaseCount = state.summary.purchasesMissingAmount,
            unconfirmedPayoutCount = state.unconfirmedPayouts.size
        )
    }
    item(key = "phases") { PhaseBreakdownCard(state = state) }
}

// ---------------------------------------------------------------- Firms

private fun LazyListScope.firmItems(
    state: PropFirmUiState,
    onOpenFirm: (String) -> Unit
) {
    item(key = "leaderboard") {
        FirmLeaderboardCard(
            firms = state.insights.firms,
            isHidden = state.balancesHidden,
            onFirmClick = onOpenFirm
        )
    }
    if (state.marketingOnlyFirms.isNotEmpty()) {
        item(key = "marketing-only") {
            MarketingOnlyCard(firms = state.marketingOnlyFirms, onFirmClick = onOpenFirm)
        }
    }
}

// ---------------------------------------------------------------- Money

private fun LazyListScope.moneyItems(
    state: PropFirmUiState,
    onSetAmount: (Long, Double?) -> Unit
) {
    item(key = "spending") {
        SpendingCard(spending = state.spending, isHidden = state.balancesHidden)
    }

    if (state.purchases.isNotEmpty()) {
        item(key = "purchases-header") { PurchasesHeader(state) }
        itemsIndexed(
            state.purchases,
            key = { _, payment -> "purchase-${payment.id}" }
        ) { index, payment ->
            PurchaseRow(
                payment = payment,
                isHidden = state.balancesHidden,
                staggerIndex = index,
                onSetAmount = { onSetAmount(payment.id, it) }
            )
        }
    }
    if (state.payouts.isNotEmpty()) {
        item(key = "payouts-header") {
            SectionTitle(stringResource(R.string.prop_firm_payouts), Icons.Default.AccountBalance)
        }
        itemsIndexed(
            state.payouts,
            key = { _, payment -> "payout-${payment.id}" }
        ) { index, payment ->
            PayoutRow(
                payment = payment,
                isHidden = state.balancesHidden,
                staggerIndex = index
            )
        }
    }
    if (state.unconfirmedPayouts.isNotEmpty()) {
        item(key = "unconfirmed-header") {
            SectionTitle(
                stringResource(R.string.prop_firm_unconfirmed_payouts),
                Icons.Default.AccountBalance
            )
        }
        item(key = "unconfirmed-note") {
            Text(
                stringResource(R.string.prop_firm_unconfirmed_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        itemsIndexed(
            state.unconfirmedPayouts,
            key = { _, payment -> "unconfirmed-${payment.id}" }
        ) { index, payment ->
            PayoutRow(
                payment = payment,
                isHidden = state.balancesHidden,
                staggerIndex = index
            )
        }
    }
}

/** Purchase count plus the firm logos involved, so the list opens with a glance. */
@Composable
private fun PurchasesHeader(state: PropFirmUiState) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            stringResource(R.string.prop_firm_bought_accounts),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.width(8.dp))
        FirmAvatarCluster(state.purchases.map { it.firmCode }.distinct())
    }
}

// ---------------------------------------------------------------- Accounts

private fun LazyListScope.accountItems(state: PropFirmUiState) {
    if (state.accounts.isEmpty()) {
        item(key = "no-accounts") {
            Text(
                stringResource(R.string.prop_firm_tab_accounts_empty),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        return
    }
    itemsIndexed(state.accounts, key = { _, account -> "account-${account.id}" }) { index, account ->
        AccountRow(account, staggerIndex = index)
    }
}

// ---------------------------------------------------------------- Mail

private fun LazyListScope.mailItems(state: PropFirmUiState) {
    if (state.ads.isEmpty()) {
        item(key = "no-ads") {
            Text(
                stringResource(R.string.prop_firm_tab_mail_empty),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        return
    }
    item(key = "ads-note") {
        Text(
            stringResource(R.string.prop_firm_ads_note, state.ads.size),
            style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
    itemsIndexed(state.ads, key = { _, ad -> "ad-${ad.id}" }) { index, ad ->
        AdRow(ad, staggerIndex = index)
    }
}
