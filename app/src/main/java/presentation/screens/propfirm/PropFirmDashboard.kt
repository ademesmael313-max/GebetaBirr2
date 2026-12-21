package com.gebetabirr.ethiopia.presentation.screens.propfirm

import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Mail
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
    onClear: () -> Unit
) {
    Column(Modifier.fillMaxSize()) {
        Column(Modifier.padding(horizontal = 16.dp)) {
            val (alpha, scale) = rememberEntrance(0)
            Box(Modifier.graphicsLayer { this.alpha = alpha; scaleX = scale; scaleY = scale }) {
                PropFirmHeroCard(state = state)
            }
        }

        Spacer(Modifier.height(12.dp))
        PropFirmTabRow(
            selected = tab,
            state = state,
            onSelected = onTabSelected,
            modifier = Modifier.padding(horizontal = 16.dp)
        )
        Spacer(Modifier.height(12.dp))

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            when (tab) {
                PropFirmTab.OVERVIEW -> overviewItems(state)
                PropFirmTab.FIRMS -> firmItems(state)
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
            }
        }
    }
}

/** A custom pill row: Material's TabRow would squeeze five labels to illegibility. */
@Composable
private fun PropFirmTabRow(
    selected: PropFirmTab,
    state: PropFirmUiState,
    onSelected: (PropFirmTab) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        PropFirmTab.entries.forEach { tab ->
            val isSelected = tab == selected
            val weight by animateFloatAsState(
                targetValue = if (isSelected) 1.55f else 1f,
                animationSpec = tween(durationMillis = 260),
                label = "tab-weight"
            )
            val badge = tabBadge(tab, state)

            Box(
                Modifier
                    .weight(weight)
                    .clip(RoundedCornerShape(14.dp))
                    .background(
                        if (isSelected) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                    )
                    .clickable { onSelected(tab) }
                    .padding(vertical = 9.dp),
                contentAlignment = Alignment.Center
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stringResource(tab.labelRes),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        color = if (isSelected) MaterialTheme.colorScheme.onPrimary
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                    if (badge != null) {
                        Spacer(Modifier.width(4.dp))
                        Box(
                            Modifier
                                .clip(RoundedCornerShape(percent = 50))
                                .background(
                                    if (isSelected) MaterialTheme.colorScheme.onPrimary
                                        .copy(alpha = 0.22f)
                                    else MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                                )
                                .padding(horizontal = 5.dp, vertical = 1.dp)
                        ) {
                            Text(
                                badge,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (isSelected) MaterialTheme.colorScheme.onPrimary
                                else MaterialTheme.colorScheme.primary
                            )
                        }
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
        EquityCurveCard(points = state.equityCurve, isHidden = state.balancesHidden)
    }
    item(key = "phases") { PhaseBreakdownCard(state = state) }
}

// ---------------------------------------------------------------- Firms

private fun LazyListScope.firmItems(state: PropFirmUiState) {
    item(key = "leaderboard") {
        FirmLeaderboardCard(firms = state.insights.firms, isHidden = state.balancesHidden)
    }
    if (state.marketingOnlyFirms.isNotEmpty()) {
        item(key = "marketing-only") { MarketingOnlyCard(firms = state.marketingOnlyFirms) }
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
                staggerIndex = index,
                onSetAmount = { onSetAmount(payment.id, it) }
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
                staggerIndex = index,
                onSetAmount = { onSetAmount(payment.id, it) }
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
    items(state.accounts, key = { "account-${it.id}" }) { account -> AccountRow(account) }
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
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
    items(state.ads, key = { "ad-${it.id}" }) { ad -> AdRow(ad) }
}
