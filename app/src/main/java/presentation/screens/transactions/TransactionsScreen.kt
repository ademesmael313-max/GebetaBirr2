package com.gebetabirr.ethiopia.presentation.screens.transactions

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SearchBar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.gebetabirr.ethiopia.R
import com.gebetabirr.ethiopia.domain.model.BankTransaction
import com.gebetabirr.ethiopia.domain.model.CalendarSystem
import com.gebetabirr.ethiopia.domain.model.TransactionArrivalUpdate
import com.gebetabirr.ethiopia.domain.util.CalendarPeriodUtils
import com.gebetabirr.ethiopia.presentation.components.GebetaBlurEdge
import com.gebetabirr.ethiopia.presentation.components.GebetaCategoryBreakdownCard
import com.gebetabirr.ethiopia.presentation.components.GebetaCategoryFilterRail
import com.gebetabirr.ethiopia.presentation.components.GebetaProgressiveChromeSurface
import com.gebetabirr.ethiopia.presentation.components.GebetaTransferPairCard
import com.gebetabirr.ethiopia.presentation.components.SharedCardTransitionContext
import com.gebetabirr.ethiopia.presentation.components.TransactionItem
import com.gebetabirr.ethiopia.presentation.calendar.LocalCalendarLocale
import com.gebetabirr.ethiopia.presentation.calendar.LocalCalendarSystem
import com.gebetabirr.ethiopia.presentation.components.TransactionReceiptSheet
import com.gebetabirr.ethiopia.presentation.components.captureGebetaProgressiveBackdrop
import com.gebetabirr.ethiopia.presentation.components.rememberGebetaProgressiveBackdrop
import com.gebetabirr.ethiopia.presentation.components.rememberGebetaProgressiveScrollProgress
import com.gebetabirr.ethiopia.util.DateUtils
import kotlinx.coroutines.delay

private const val ARRIVAL_FEEDBACK_LIFETIME_MS = 1_700L

private data class TransactionDateGroup(
    val headerKey: String,
    val label: String,
    val transactions: List<BankTransaction>
)

private fun transactionDateKey(timestamp: Long, calendarSystem: CalendarSystem): String =
    CalendarPeriodUtils.localDateKey(timestamp, calendarSystem)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TransactionsScreen(
    viewModel: TransactionsViewModel,
    onReviewSms: () -> Unit,
    sharedTransition: SharedCardTransitionContext? = null,
    arrivalUpdate: TransactionArrivalUpdate? = null,
    onArrivalUpdateConsumed: (Long) -> Unit = {},
    isArrivalFeedbackActive: Boolean = true
) {
    val state by viewModel.uiState.collectAsState()
    val calendarSystem = LocalCalendarSystem.current
    val calendarLocale = LocalCalendarLocale.current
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
    val arrivalTransactionIds = remember(activeArrivalUpdate?.id) {
        activeArrivalUpdate?.arrivals?.mapTo(mutableSetOf()) { it.transactionId }.orEmpty()
    }
    // Provider chips only change when the transaction history changes, not on every query/sort.
    val providerCodes = remember(state.allTransactions) {
        state.allTransactions.asSequence()
            .map { it.bankCode }
            .filter(String::isNotBlank)
            .distinct()
            .toList()
    }
    val providerListState = rememberLazyListState()
    val transactionListState = rememberLazyListState()
    var selectedReceiptId by rememberSaveable { mutableStateOf<Long?>(null) }
    var receiptOpen by rememberSaveable { mutableStateOf(false) }
    var shareReceiptWithRow by rememberSaveable { mutableStateOf(false) }
    var selectedTransactionSnapshot by remember { mutableStateOf<BankTransaction?>(null) }
    val receiptVisibilityState = remember { MutableTransitionState(false) }
    val receiptOverlayActive =
        receiptVisibilityState.currentState || receiptVisibilityState.targetState

    LaunchedEffect(receiptOpen) {
        receiptVisibilityState.targetState = receiptOpen
    }
    LaunchedEffect(
        receiptOpen,
        receiptVisibilityState.currentState,
        receiptVisibilityState.targetState,
        receiptVisibilityState.isIdle
    ) {
        if (!receiptOpen && receiptVisibilityState.isIdle &&
            !receiptVisibilityState.currentState && !receiptVisibilityState.targetState
        ) {
            selectedReceiptId = null
            selectedTransactionSnapshot = null
            shareReceiptWithRow = false
        }
    }
    LaunchedEffect(selectedReceiptId, state.allTransactions) {
        val selectedId = selectedReceiptId ?: return@LaunchedEffect
        state.allTransactions.firstOrNull { it.id == selectedId }
            ?.let { selectedTransactionSnapshot = it }
    }
    val selectedTransaction = selectedReceiptId?.let { selectedId ->
        state.allTransactions.firstOrNull { it.id == selectedId }
            ?: selectedTransactionSnapshot?.takeIf { it.id == selectedId }
    }
    val filteredTransactionIds = remember(state.filteredTransactions) {
        state.filteredTransactions.mapTo(mutableSetOf()) { it.id }
    }
    val canReturnToVisibleRow = remember(transactionListState, filteredTransactionIds) {
        { transactionId: Long ->
            val layoutInfo = transactionListState.layoutInfo
            val visibleItem = layoutInfo.visibleItemsInfo.firstOrNull { it.key == transactionId }
            transactionId in filteredTransactionIds && visibleItem != null &&
                visibleItem.size > 0 &&
                visibleItem.offset < layoutInfo.viewportEndOffset &&
                visibleItem.offset + visibleItem.size > layoutInfo.viewportStartOffset
        }
    }
    val openReceipt: (BankTransaction) -> Unit = { transaction ->
        selectedTransactionSnapshot = transaction
        selectedReceiptId = transaction.id
        shareReceiptWithRow = true
        receiptOpen = true
    }
    val clearSearchDescription = stringResource(R.string.transactions_clear_search)
    val transferSuggestions = remember(state.transferSuggestions, state.recentlyLinkedSuggestion) {
        val feedback = state.recentlyLinkedSuggestion
        state.transferSuggestions
            .filterNot { it.pairKey == feedback?.pairKey } + listOfNotNull(feedback)
    }
    val transactionGroups = remember(
        state.filteredTransactions,
        state.sortByAmountDescending,
        calendarSystem,
        calendarLocale
    ) {
        if (state.sortByAmountDescending) {
            emptyList<TransactionDateGroup>()
        } else {
            state.filteredTransactions
                .groupBy { transactionDateKey(it.timestamp, calendarSystem) }
                .map { (key, dayTransactions) ->
                    TransactionDateGroup(
                        headerKey = "transactions-date-$key",
                        label = DateUtils.formatDate(
                            dayTransactions.first().timestamp,
                            calendarSystem,
                            calendarLocale
                        ),
                        transactions = dayTransactions
                    )
                }
        }
    }
    val groupByTransactionId = remember(transactionGroups) {
        transactionGroups
            .flatMap { group -> group.transactions.map { it.id to group } }
            .toMap()
    }
    val groupByHeaderKey = remember(transactionGroups) {
        transactionGroups.associateBy(TransactionDateGroup::headerKey)
    }
    val transactionScrollProgress = rememberGebetaProgressiveScrollProgress(transactionListState)
    val transactionBackdrop = rememberGebetaProgressiveBackdrop()
    val transactionListModifier = if (state.sortByAmountDescending) {
        Modifier.fillMaxSize()
    } else {
        Modifier.fillMaxSize().captureGebetaProgressiveBackdrop(transactionBackdrop)
    }
    val pinnedDateGroup by remember(
        transactionListState,
        groupByTransactionId,
        groupByHeaderKey
    ) {
        derivedStateOf {
            val layoutInfo = transactionListState.layoutInfo
            val firstVisibleItem = layoutInfo.visibleItemsInfo
                .minByOrNull { item -> if (item.size > 0) item.offset else Int.MAX_VALUE }
                ?.takeIf { it.size > 0 }
                ?: return@derivedStateOf null
            when (val key = firstVisibleItem.key) {
                is Long -> groupByTransactionId[key]
                is String -> groupByHeaderKey[key]?.takeIf {
                    firstVisibleItem.offset + firstVisibleItem.size <=
                        layoutInfo.viewportStartOffset
                }
                else -> null
            }
        }
    }

    LaunchedEffect(state.bankFilter, providerCodes) {
        val selectedCode = state.bankFilter ?: return@LaunchedEffect
        val selectedIndex = providerCodes.indexOf(selectedCode)
        if (selectedIndex < 0) return@LaunchedEffect

        val layoutInfo = providerListState.layoutInfo
        val selectedItem = layoutInfo.visibleItemsInfo.firstOrNull { it.index == selectedIndex }
        val selectedItemIsFullyVisible = selectedItem != null &&
            selectedItem.offset >= layoutInfo.viewportStartOffset &&
            selectedItem.offset + selectedItem.size <= layoutInfo.viewportEndOffset
        if (!selectedItemIsFullyVisible) {
            providerListState.animateScrollToItem(selectedIndex)
        }
    }

    LaunchedEffect(state.categoryFilter, providerCodes, transferSuggestions.size) {
        if (state.categoryFilter != null) {
            val firstTransactionIndex =
                6 + (if (providerCodes.isNotEmpty()) 1 else 0) + transferSuggestions.size
            val targetIndex = if (state.filteredTransactions.isEmpty()) {
                firstTransactionIndex - 1
            } else {
                firstTransactionIndex
            }
            transactionListState.animateScrollToItem(targetIndex)
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            modifier = if (receiptOverlayActive) Modifier.clearAndSetSemantics { } else Modifier,
            snackbarHost = {
                SnackbarHost(
                    hostState = snackbarHostState,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
                )
            },
            topBar = {
                TopAppBar(
                    title = {
                        Text(stringResource(R.string.transactions), fontWeight = FontWeight.Bold)
                    },
                    actions = {
                        TextButton(onClick = onReviewSms) {
                            Text(
                                if (state.pendingReviewCount > 0) {
                                    stringResource(R.string.review_sms_count, state.pendingReviewCount)
                                } else {
                                    stringResource(R.string.review_sms)
                                }
                            )
                        }
                    }
                )
            }
        ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            LazyColumn(
                state = transactionListState,
                modifier = transactionListModifier
            ) {
                item(key = "transactions-search", contentType = "search") {
                    SearchBar(
                        query = state.searchQuery,
                        onQueryChange = viewModel::setSearchQuery,
                        onSearch = {},
                        active = false,
                        onActiveChange = {},
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                        trailingIcon = {
                            AnimatedVisibility(
                                visible = state.searchQuery.isNotEmpty(),
                                enter = fadeIn(tween(150)) + scaleIn(
                                    animationSpec = spring(dampingRatio = 0.72f, stiffness = 460f),
                                    initialScale = 0.76f
                                ),
                                exit = fadeOut(tween(120)) + scaleOut(
                                    animationSpec = spring(dampingRatio = 0.72f, stiffness = 460f),
                                    targetScale = 0.76f
                                )
                            ) {
                                IconButton(
                                    onClick = { viewModel.setSearchQuery("") },
                                    modifier = Modifier
                                        .size(48.dp)
                                        .semantics {
                                            contentDescription = clearSearchDescription
                                        }
                                ) {
                                    Icon(Icons.Default.Close, contentDescription = null)
                                }
                            }
                        },
                        placeholder = { Text(stringResource(R.string.search_transactions)) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp)
                    ) {}
                }

                item(key = "transactions-type-filter", contentType = "filter-rail") {
                    GebetaTransactionFilterRail(
                        selectedType = state.typeFilter,
                        onTypeSelected = viewModel::setTypeFilter,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                    )
                }

                item(key = "transactions-category-filter", contentType = "category-filter-rail") {
                    GebetaCategoryFilterRail(
                        selectedCategoryId = state.categoryFilter,
                        customTags = state.customTags,
                        onCategorySelected = viewModel::setCategoryFilter,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp)
                    )
                }

                if (providerCodes.isNotEmpty()) {
                    item(key = "transactions-provider-filters", contentType = "provider-filters") {
                        LazyRow(
                            state = providerListState,
                            modifier = Modifier
                                .fillMaxWidth()
                                .selectableGroup(),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(
                                items = providerCodes,
                                key = { code -> "provider-$code" },
                                contentType = { "provider-chip" }
                            ) { code ->
                                val isSelected = state.bankFilter == code
                                TransactionProviderChip(
                                    bankCode = code,
                                    selected = isSelected,
                                    onClick = {
                                        viewModel.setBankFilter(if (isSelected) null else code)
                                    },
                                    onClear = { viewModel.setBankFilter(null) }
                                )
                            }
                        }
                    }
                }

                item(key = "transactions-category-breakdown", contentType = "category-breakdown") {
                    GebetaCategoryBreakdownCard(
                        items = state.monthlyCategoryBreakdown,
                        customTags = state.customTags,
                        isBalanceHidden = state.isBalanceHidden,
                        onCategoryClick = viewModel::setCategoryFilter,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                    )
                }

                item(key = "transactions-sort", contentType = "sort-toggle") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        GebetaSortToggleChip(
                            isAmountSort = state.sortByAmountDescending,
                            onToggle = viewModel::toggleAmountSort
                        )
                    }
                }

                items(
                    items = transferSuggestions,
                    key = { suggestion -> "transfer-pair-${suggestion.pairKey}" },
                    contentType = { "transfer-pair-suggestion" }
                ) { suggestion ->
                    GebetaTransferPairCard(
                        suggestion = suggestion,
                        isBalanceHidden = state.isBalanceHidden,
                        isLinked = state.recentlyLinkedSuggestion?.pairKey == suggestion.pairKey,
                        onLink = { viewModel.linkInternalTransferPair(suggestion) },
                        onNotTransfer = {
                            viewModel.dismissInternalTransferSuggestion(suggestion)
                        },
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                    )
                }

                item(key = "transactions-empty-state", contentType = "empty-state") {
                    Crossfade(
                        targetState = state.filteredTransactions.isEmpty(),
                        animationSpec = tween(durationMillis = 210),
                        label = "transactions-empty-results-crossfade"
                    ) { showEmptyState ->
                        if (showEmptyState) {
                            TransactionNoResults(
                                onResetFilters = viewModel::resetFilters,
                                modifier = Modifier.padding(horizontal = 16.dp)
                            )
                        } else {
                            Spacer(Modifier.fillMaxWidth().height(0.dp))
                        }
                    }
                }

                if (state.sortByAmountDescending) {
                    items(
                        items = state.filteredTransactions,
                        key = { transaction -> transaction.id },
                        contentType = { "transaction" }
                    ) { transaction ->
                        TransactionListRow(
                            transaction = transaction,
                            state = state,
                            viewModel = viewModel,
                            isBalanceHidden = state.isBalanceHidden,
                            sharedTransition = sharedTransition,
                            onOpenReceipt = openReceipt,
                            arrivalAnimationKey = activeArrivalUpdate?.id
                                ?.takeIf { transaction.id in arrivalTransactionIds },
                            spotlightOnArrival = activeArrivalUpdate?.isQuiet == false
                        )
                    }
                } else {
                    transactionGroups.forEach { group ->
                        item(key = group.headerKey, contentType = "transaction-date-header") {
                            TransactionDateSectionHeader(label = group.label)
                        }
                        items(
                            items = group.transactions,
                            key = { transaction -> transaction.id },
                            contentType = { "transaction" }
                        ) { transaction ->
                            TransactionListRow(
                                transaction = transaction,
                                state = state,
                                viewModel = viewModel,
                                isBalanceHidden = state.isBalanceHidden,
                                sharedTransition = sharedTransition,
                                onOpenReceipt = openReceipt,
                                arrivalAnimationKey = activeArrivalUpdate?.id
                                    ?.takeIf { transaction.id in arrivalTransactionIds },
                                spotlightOnArrival = activeArrivalUpdate?.isQuiet == false
                            )
                        }
                    }
                }

                item(key = "transactions-bottom-spacer", contentType = "spacer") {
                    Spacer(modifier = Modifier.height(80.dp))
                }
            }

            pinnedDateGroup?.let { group ->
                GebetaProgressiveChromeSurface(
                    scrollProgressState = transactionScrollProgress,
                    edge = GebetaBlurEdge.TOP,
                    chromeHeight = 48.dp,
                    falloffHeight = 48.dp,
                    backdrop = transactionBackdrop,
                    modifier = Modifier.align(Alignment.TopCenter)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 20.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        Text(
                            text = group.label,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }
    }

    TransactionReceiptSheet(
        transaction = selectedTransaction,
        visibleState = receiptVisibilityState,
        shareWithOriginatingRow = shareReceiptWithRow,
        sharedTransition = sharedTransition,
        isBalanceHidden = state.isBalanceHidden,
        isInternalTransfer =
            selectedTransaction?.id?.let(state.internalTransferIds::contains) == true,
        linkedTransferPeerBankCode = selectedTransaction?.id?.let {
            state.linkedPeerProviderCodes[it]
        },
        customTags = state.customTags,
        onEdit = { editedTransaction ->
            selectedTransactionSnapshot = editedTransaction
            viewModel.updateTransaction(editedTransaction)
        },
        onCreateCustomTag = viewModel::createCustomTransactionTag,
        onRenameCustomTag = viewModel::renameCustomTransactionTag,
        onDeleteCustomTag = viewModel::deleteCustomTransactionTag,
        onUnlinkTransfer = {
            selectedTransaction?.id?.let(viewModel::unlinkInternalTransferPair)
        },
        onDismiss = {
            if (receiptOpen) {
                shareReceiptWithRow = selectedReceiptId?.let(canReturnToVisibleRow) == true
                receiptOpen = false
            }
        }
    )
    }
}

@Composable
private fun TransactionDateSectionHeader(label: String) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 10.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun TransactionListRow(
    transaction: BankTransaction,
    state: TransactionsUiState,
    viewModel: TransactionsViewModel,
    isBalanceHidden: Boolean,
    sharedTransition: SharedCardTransitionContext?,
    onOpenReceipt: (BankTransaction) -> Unit,
    arrivalAnimationKey: Long?,
    spotlightOnArrival: Boolean
) {
    TransactionItem(
        transaction = transaction,
        spotlightOnLaunch = spotlightOnArrival && arrivalAnimationKey != null,
        arrivalAnimationKey = arrivalAnimationKey,
        isInternalTransfer = transaction.id in state.internalTransferIds,
        isBalanceHidden = isBalanceHidden,
        onReceiptClick = onOpenReceipt,
        sharedTransition = sharedTransition,
        onEdit = viewModel::updateTransaction,
        customTags = state.customTags,
        onCreateCustomTag = viewModel::createCustomTransactionTag,
        onRenameCustomTag = viewModel::renameCustomTransactionTag,
        onDeleteCustomTag = viewModel::deleteCustomTransactionTag,
        linkedTransferPeerBankCode = state.linkedPeerProviderCodes[transaction.id],
        onUnlinkTransfer = { viewModel.unlinkInternalTransferPair(transaction.id) }
    )
}
