package com.gebetabirr.ethiopia.presentation.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.gebetabirr.ethiopia.R
import com.gebetabirr.ethiopia.domain.model.BankAccount
import com.gebetabirr.ethiopia.domain.model.TransactionArrival
import com.gebetabirr.ethiopia.domain.model.TransactionArrivalUpdate
import com.gebetabirr.ethiopia.presentation.theme.GebetaBirrTheme
import com.gebetabirr.ethiopia.presentation.theme.defaultEffects
import com.gebetabirr.ethiopia.presentation.theme.defaultSpatial
import com.gebetabirr.ethiopia.presentation.theme.fastEffects
import com.gebetabirr.ethiopia.presentation.theme.fastSpatial
import com.gebetabirr.ethiopia.presentation.theme.isGebetaMotionEnabled
import com.gebetabirr.ethiopia.presentation.theme.slowEffects
import com.gebetabirr.ethiopia.presentation.calendar.LocalCalendarLocale
import com.gebetabirr.ethiopia.presentation.calendar.LocalCalendarSystem
import com.gebetabirr.ethiopia.util.DateUtils
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** The app currently uses its domain account model directly as the Home deck's UI model. */
typealias AccountUiModel = BankAccount

/** Keys for the local pager-to-list morph, isolated from navigation shared-element keys. */
internal object AccountDeckFanOutKeys {
    fun card(accountId: Long): String = "account_deck_fan_out_card_$accountId"
}

private fun TransactionArrivalUpdate.pulseForAccount(
    account: BankAccount,
    visibleAccounts: List<BankAccount>
): AccountArrivalPulse? {
    val visibleAccountIds = visibleAccounts.mapTo(mutableSetOf()) { it.id }
    val matchingBankAccounts = visibleAccounts.count {
        it.bankCode.equals(account.bankCode, ignoreCase = true)
    }
    val matchingArrivals = arrivals.filter { arrival ->
        val sameBank = arrival.bankCode.equals(account.bankCode, ignoreCase = true)
        val accountIdIsNotVisible = arrival.accountId?.let { it !in visibleAccountIds } ?: true
        (arrival.accountId == account.id && sameBank) ||
            (accountIdIsNotVisible && matchingBankAccounts == 1 && sameBank)
    }
    if (matchingArrivals.isEmpty()) return null

    val latestArrival = matchingArrivals.maxWithOrNull(
        compareBy<TransactionArrival> { it.timestamp }.thenBy { it.transactionId }
    ) ?: return null
    val balanceChange = matchingArrivals
        .filter { it.previousBalance != null && it.newBalance != null }
        .maxWithOrNull(compareBy<TransactionArrival> { it.timestamp }.thenBy { it.transactionId })

    return AccountArrivalPulse(
        updateId = id,
        type = latestArrival.type,
        previousBalance = balanceChange?.previousBalance,
        newBalance = balanceChange?.newBalance
    )
}

/**
 * One state-aware account deck shared by the compact pager and expanded account list.
 *
 * The selected page remains the pager's source of truth. In list mode that account is pinned first,
 * so the same card is the fan-out anchor and the deck gathers back around the same page on collapse.
 * The inner list is bounded and lazy: only on-screen rows take part in the staggered choreography.
 * [onAccountClick] receives the stable database account ID as a decimal string.
 */
@OptIn(ExperimentalFoundationApi::class, ExperimentalSharedTransitionApi::class)
@Composable
fun AccountDeckFanOut(
    accounts: List<AccountUiModel>,
    isExpanded: Boolean,
    isBalanceHidden: Boolean,
    selectedIndex: Int,
    onToggleExpanded: () -> Unit,
    onAccountClick: (String) -> Unit,
    modifier: Modifier = Modifier,
    onSelectedIndexChange: (Int) -> Unit = {},
    sharedTransition: SharedCardTransitionContext? = null,
    playBalanceReveal: Boolean = false,
    arrivalUpdate: TransactionArrivalUpdate? = null,
    headerContent: (@Composable (
        onToggleExpanded: () -> Unit,
        toggleDescription: String,
        accountCountLabel: String?
    ) -> Unit)? = null
) {
    val haptics = LocalHapticFeedback.current
    val latestToggle by rememberUpdatedState(onToggleExpanded)
    val toggleMode = remember(haptics) {
        {
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            latestToggle()
        }
    }
    val toggleDescription = stringResource(
        if (isExpanded) R.string.collapse_to_cards else R.string.expand_all_accounts
    )
    val safeSelectedIndex = if (accounts.isEmpty()) {
        0
    } else {
        selectedIndex.coerceIn(0, accounts.lastIndex)
    }
    val pageCountLabel = if (accounts.isEmpty()) {
        null
    } else {
        stringResource(R.string.account_page_count, safeSelectedIndex + 1, accounts.size)
    }
    val pagerDescription = stringResource(R.string.account_deck_pager_description)

    val pagerState = rememberPagerState(
        initialPage = safeSelectedIndex,
        pageCount = { accounts.size.coerceAtLeast(1) }
    )
    val latestSelectedIndexChange by rememberUpdatedState(onSelectedIndexChange)
    val accountCount by rememberUpdatedState(accounts.size)
    val coroutineScope = rememberCoroutineScope()
    val motionEnabled = isGebetaMotionEnabled()

    LaunchedEffect(pagerState, accounts.size) {
        snapshotFlow { pagerState.currentPage }
            .distinctUntilChanged()
            .collect { page ->
                if (page in 0 until accountCount) latestSelectedIndexChange(page)
            }
    }
    LaunchedEffect(selectedIndex, accounts.size) {
        if (accounts.isNotEmpty()) {
            val page = selectedIndex.coerceIn(0, accounts.lastIndex)
            if (page != selectedIndex) latestSelectedIndexChange(page)
            if (pagerState.currentPage != page) pagerState.scrollToPage(page)
        }
    }

    SharedTransitionLayout(modifier = modifier.fillMaxWidth()) {
        val deckSharedTransitionScope = this
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (headerContent != null) {
                headerContent(toggleMode, toggleDescription, pageCountLabel)
            } else if (accounts.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(
                        onClick = toggleMode,
                        modifier = Modifier.semantics {
                            contentDescription = toggleDescription
                        }
                    ) {
                        Text(
                            text = toggleDescription,
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
            }

            if (accounts.isNotEmpty()) {
                val fastEffectsSpec = fastEffects<Float>()
                val defaultEffectsSpec = defaultEffects<Float>()
                val slowEffectsSpec = slowEffects<Float>()
                val defaultSpatialSpec = defaultSpatial<Float>()
                val sizeSpatialSpec = defaultSpatial<IntSize>()

                AnimatedContent(
                    targetState = isExpanded,
                    contentAlignment = Alignment.TopCenter,
                    transitionSpec = {
                        val modeTransition = if (targetState) {
                            fadeIn(animationSpec = defaultEffectsSpec) togetherWith
                                fadeOut(animationSpec = fastEffectsSpec)
                        } else {
                            (
                                fadeIn(animationSpec = defaultEffectsSpec) +
                                    scaleIn(
                                        initialScale = 0.98f,
                                        animationSpec = defaultSpatialSpec
                                    )
                                ) togetherWith (
                                fadeOut(animationSpec = slowEffectsSpec) +
                                    scaleOut(
                                        targetScale = 0.98f,
                                        animationSpec = defaultSpatialSpec
                                    )
                                )
                        }
                        modeTransition.using(
                            SizeTransform(clip = false) { _, _ -> sizeSpatialSpec }
                        )
                    },
                    label = "account-deck-mode-transition"
                ) { expandedMode ->
                    val deckTransition = SharedCardTransitionContext(
                        sharedTransitionScope = deckSharedTransitionScope,
                        animatedVisibilityScope = this,
                        keyNamespace = "account_deck_fan_out"
                    )
                    if (expandedMode) {
                        ExpandedAccountRows(
                            accounts = accounts,
                            isBalanceHidden = isBalanceHidden,
                            selectedIndex = safeSelectedIndex,
                            isExpandedTarget = isExpanded,
                            motionEnabled = motionEnabled,
                            onAccountClick = onAccountClick,
                            sharedTransition = sharedTransition.takeIf { isExpanded },
                            deckTransition = deckTransition,
                            arrivalUpdate = arrivalUpdate,
                            modifier = Modifier.fillMaxWidth()
                        )
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            HorizontalPager(
                                state = pagerState,
                                key = { page -> accounts.getOrNull(page)?.id ?: page },
                                contentPadding = PaddingValues(horizontal = 28.dp),
                                pageSpacing = 10.dp,
                                userScrollEnabled = !isExpanded,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(202.dp)
                                    .semantics { contentDescription = pagerDescription }
                            ) { page ->
                                val account = accounts.getOrNull(page)
                                if (account != null) {
                                    val isCurrentPage = page == pagerState.currentPage
                                    val pageOffset = pagerState.pageOffsetFor(page)
                                    AccountWalletCard(
                                        account = account,
                                        hidden = isBalanceHidden,
                                        onClick = {
                                            if (isCurrentPage) {
                                                onAccountClick(account.id.toString())
                                            } else {
                                                coroutineScope.launch {
                                                    if (motionEnabled) {
                                                        pagerState.animateScrollToPage(page)
                                                    } else {
                                                        pagerState.scrollToPage(page)
                                                    }
                                                    withFrameNanos { }
                                                    onAccountClick(account.id.toString())
                                                }
                                            }
                                        },
                                        pageOffset = pageOffset,
                                        isSelected = isCurrentPage,
                                        playBalanceReveal = playBalanceReveal && isCurrentPage,
                                        sharedTransition = sharedTransition.takeIf { !isExpanded },
                                        deckTransition = deckTransition.takeIf { isCurrentPage },
                                        clickEnabled = !isExpanded,
                                        staggerIndex = (page - pagerState.currentPage).coerceAtLeast(0),
                                        arrivalPulse = arrivalUpdate?.pulseForAccount(account, accounts)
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
            }
        }
    }
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
private fun ExpandedAccountRows(
    accounts: List<AccountUiModel>,
    isBalanceHidden: Boolean,
    selectedIndex: Int,
    isExpandedTarget: Boolean,
    motionEnabled: Boolean,
    onAccountClick: (String) -> Unit,
    sharedTransition: SharedCardTransitionContext?,
    deckTransition: SharedCardTransitionContext,
    arrivalUpdate: TransactionArrivalUpdate?,
    modifier: Modifier = Modifier
) {
    if (accounts.isEmpty()) return
    val anchorIndex = selectedIndex.coerceIn(0, accounts.lastIndex)
    val orderedAccounts = remember(accounts, anchorIndex) {
        buildList(accounts.size) {
            add(accounts[anchorIndex])
            accounts.forEachIndexed { index, account ->
                if (index != anchorIndex) add(account)
            }
        }
    }
    val orderedAccountIds = remember(orderedAccounts) { orderedAccounts.map(BankAccount::id) }
    val listState = rememberLazyListState()
    var initialVisibleIds by remember { mutableStateOf(emptyList<Long>()) }
    var currentlyVisibleIds by remember { mutableStateOf(emptySet<Long>()) }
    var fanOutReady by remember { mutableStateOf(false) }

    LaunchedEffect(listState) {
        snapshotFlow {
            listState.layoutInfo.visibleItemsInfo.mapNotNull { item -> item.key as? Long }.toSet()
        }
            .distinctUntilChanged()
            .collect { visibleIds -> currentlyVisibleIds = visibleIds }
    }
    LaunchedEffect(isExpandedTarget, orderedAccountIds) {
        if (isExpandedTarget) {
            fanOutReady = false
            val firstVisibleIds = snapshotFlow {
                listState.layoutInfo.visibleItemsInfo.mapNotNull { item -> item.key as? Long }
            }.first { visibleIds -> visibleIds.isNotEmpty() }
            initialVisibleIds = firstVisibleIds
            currentlyVisibleIds = firstVisibleIds.toSet()
            fanOutReady = true
        }
    }

    val estimatedRowsHeight =
        72.dp * orderedAccounts.size.toFloat() +
            6.dp * (orderedAccounts.size - 1).coerceAtLeast(0).toFloat() +
            16.dp
    val viewportHeight = estimatedRowsHeight.coerceAtMost(560.dp)
    val listDescription = stringResource(R.string.account_deck_list_description)

    Card(
        modifier = modifier.padding(horizontal = 16.dp),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxWidth()
                .height(viewportHeight)
                .clip(RoundedCornerShape(20.dp))
                .semantics { contentDescription = listDescription },
            contentPadding = PaddingValues(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            itemsIndexed(
                items = orderedAccounts,
                key = { _, account -> account.id }
            ) { index, account ->
                var rowEntered by remember(account.id) { mutableStateOf(false) }
                val isOnScreen = account.id in currentlyVisibleIds
                LaunchedEffect(isExpandedTarget, fanOutReady, isOnScreen, account.id, motionEnabled) {
                    if (!isOnScreen) return@LaunchedEffect
                    if (isExpandedTarget) {
                        if (!fanOutReady) return@LaunchedEffect
                        rowEntered = false
                        val visibleIndex = initialVisibleIds.indexOf(account.id)
                        if (motionEnabled && visibleIndex >= 0) delay(visibleIndex * 40L)
                        rowEntered = true
                    } else {
                        val visibleIndex = initialVisibleIds.indexOf(account.id)
                        if (motionEnabled && fanOutReady && visibleIndex >= 0) {
                            val reverseOrderDelay =
                                (initialVisibleIds.lastIndex - visibleIndex).coerceAtLeast(0) * 40L
                            delay(reverseOrderDelay)
                        }
                        rowEntered = false
                    }
                }

                val rowAlpha by animateFloatAsState(
                    targetValue = if (rowEntered) 1f else 0f,
                    animationSpec = fastEffects(),
                    label = "account-row-alpha-${account.id}"
                )
                val rowScale by animateFloatAsState(
                    targetValue = if (rowEntered) 1f else 0.94f,
                    animationSpec = fastSpatial(),
                    label = "account-row-scale-${account.id}"
                )
                val rowOffset by animateDpAsState(
                    targetValue = if (rowEntered) 0.dp else 8.dp,
                    animationSpec = defaultSpatial(),
                    label = "account-row-offset-${account.id}"
                )
                val lastUpdatedLabel = stringResource(
                    R.string.account_last_updated,
                    DateUtils.formatDateTime(
                        account.lastUpdated,
                        LocalCalendarSystem.current,
                        LocalCalendarLocale.current
                    )
                )

                AccountListRow(
                    account = account,
                    hidden = isBalanceHidden,
                    onClick = { onAccountClick(account.id.toString()) },
                    modifier = Modifier.graphicsLayer {
                        alpha = rowAlpha
                        scaleX = rowScale
                        scaleY = rowScale
                        translationY = rowOffset.toPx()
                    },
                    sharedTransition = sharedTransition,
                    deckTransition = deckTransition.takeIf { index == 0 },
                    lastUpdatedLabel = lastUpdatedLabel,
                    clickEnabled = isExpandedTarget && rowEntered,
                    staggerIndex = index,
                    arrivalPulse = arrivalUpdate?.pulseForAccount(account, accounts)
                )
            }
        }
    }
}

private val previewAccounts = listOf(
    BankAccount(
        id = 101,
        bankCode = "CBE",
        accountMask = "****4821",
        balance = 48_250.75,
        lastUpdated = System.currentTimeMillis() - 2 * 60_000L
    ),
    BankAccount(
        id = 102,
        bankCode = "BOA",
        accountMask = "****1936",
        balance = 16_840.0,
        lastUpdated = System.currentTimeMillis() - 21 * 60_000L
    ),
    BankAccount(
        id = 103,
        bankCode = "TELEBIRR",
        accountMask = "****7743",
        balance = 3_275.5,
        lastUpdated = System.currentTimeMillis() - 57 * 60_000L
    ),
    BankAccount(
        id = 104,
        bankCode = "AWASH",
        accountMask = "****8450",
        balance = 92_117.25,
        lastUpdated = System.currentTimeMillis() - 3 * 60 * 60_000L
    )
)

@Composable
private fun AccountDeckPreviewContent(isExpanded: Boolean, themeMode: String) {
    GebetaBirrTheme(themeMode = themeMode) {
        androidx.compose.material3.Surface(color = MaterialTheme.colorScheme.background) {
            AccountDeckFanOut(
                accounts = previewAccounts,
                isExpanded = isExpanded,
                isBalanceHidden = false,
                selectedIndex = 1,
                onToggleExpanded = {},
                onAccountClick = {},
                onSelectedIndexChange = {},
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Preview(showBackground = true, name = "Account pager · Light")
@Composable
private fun AccountDeckPagerLightPreview() {
    AccountDeckPreviewContent(isExpanded = false, themeMode = "light")
}

@Preview(showBackground = true, name = "Account pager · Dark")
@Composable
private fun AccountDeckPagerDarkPreview() {
    AccountDeckPreviewContent(isExpanded = false, themeMode = "dark")
}

@Preview(showBackground = true, name = "Expanded account list · Light")
@Composable
private fun AccountDeckExpandedLightPreview() {
    AccountDeckPreviewContent(isExpanded = true, themeMode = "light")
}

@Preview(showBackground = true, name = "Expanded account list · Dark")
@Composable
private fun AccountDeckExpandedDarkPreview() {
    AccountDeckPreviewContent(isExpanded = true, themeMode = "dark")
}

@Composable
private fun AccountParallaxPreviewContent(themeMode: String) {
    val centeredLabel = stringResource(R.string.account_parallax_preview_centered)
    val swipingLabel = stringResource(R.string.account_parallax_preview_swiping)
    val hiddenLabel = stringResource(R.string.account_parallax_preview_hidden)
    GebetaBirrTheme(themeMode = themeMode) {
        androidx.compose.material3.Surface(color = MaterialTheme.colorScheme.background) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(centeredLabel, style = MaterialTheme.typography.labelMedium)
                AccountWalletCard(
                    account = previewAccounts[1],
                    hidden = false,
                    onClick = {},
                    modifier = Modifier.fillMaxWidth(),
                    pageOffset = 0f,
                    isSelected = true
                )
                Text(swipingLabel, style = MaterialTheme.typography.labelMedium)
                AccountWalletCard(
                    account = previewAccounts[2],
                    hidden = false,
                    onClick = {},
                    modifier = Modifier.fillMaxWidth(),
                    pageOffset = 0.45f,
                    isSelected = false
                )
                Text(hiddenLabel, style = MaterialTheme.typography.labelMedium)
                AccountWalletCard(
                    account = previewAccounts[0],
                    hidden = true,
                    onClick = {},
                    modifier = Modifier.fillMaxWidth(),
                    pageOffset = -0.45f,
                    isSelected = false
                )
            }
        }
    }
}

@Preview(
    showBackground = true,
    name = "Account parallax states · Light",
    widthDp = 420,
    heightDp = 900
)
@Composable
private fun AccountParallaxLightPreview() {
    AccountParallaxPreviewContent(themeMode = "light")
}

@Preview(
    showBackground = true,
    name = "Account parallax states · Dark",
    widthDp = 420,
    heightDp = 900,
    uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES
)
@Composable
private fun AccountParallaxDarkPreview() {
    AccountParallaxPreviewContent(themeMode = "dark")
}
