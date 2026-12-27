package com.gebetabirr.ethiopia.presentation.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.gebetabirr.ethiopia.R
import com.gebetabirr.ethiopia.domain.model.CalendarSystem
import com.gebetabirr.ethiopia.domain.model.CustomTransactionTag
import com.gebetabirr.ethiopia.domain.model.MonthlyMoneySpendingChange
import com.gebetabirr.ethiopia.domain.model.MonthlyMoneySummary
import com.gebetabirr.ethiopia.domain.model.MonthlyMoneySummaryComparisonUnavailableReason
import com.gebetabirr.ethiopia.domain.model.MonthlyMoneySummaryExpense
import com.gebetabirr.ethiopia.domain.model.MonthlyCategoryBreakdownItem
import com.gebetabirr.ethiopia.domain.model.TransactionCategoryIds
import com.gebetabirr.ethiopia.domain.util.MonthlyMoneySummaryCalculator
import com.gebetabirr.ethiopia.presentation.calendar.LocalCalendarLocale
import com.gebetabirr.ethiopia.presentation.calendar.LocalCalendarSystem
import com.gebetabirr.ethiopia.presentation.theme.isGebetaMotionEnabled
import com.gebetabirr.ethiopia.util.CurrencyUtils
import com.gebetabirr.ethiopia.util.DateUtils
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.abs

/** Home entry point; it deliberately shows no balance amount before the user opens the summary. */
@Composable
fun MonthlyMoneySummaryLauncherCard(
    summary: MonthlyMoneySummary?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val calendarSystem = LocalCalendarSystem.current
    val locale = LocalCalendarLocale.current
    val monthLabel = DateUtils.getMonthYearLabel(
        summary?.monthStartEpochMillis ?: System.currentTimeMillis(),
        calendarSystem,
        locale
    )
    val subtitle = if (summary?.isCurrentMonth != false) {
        stringResource(R.string.monthly_summary_launcher_subtitle_so_far, monthLabel)
    } else {
        stringResource(R.string.monthly_summary_launcher_subtitle, monthLabel)
    }
    val accessibility = stringResource(R.string.monthly_summary_open_accessibility, monthLabel)

    Card(
        modifier = modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .semantics(mergeDescendants = true) { contentDescription = accessibility },
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 84.dp)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.size(42.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Filled.BarChart,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.monthly_summary_launcher_title),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        }
    }
}

/** A user-controlled pager of up to five independent monthly insights. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MonthlyMoneySummaryCarousel(
    summary: MonthlyMoneySummary,
    customTags: List<CustomTransactionTag>,
    balancesHidden: Boolean,
    onMonthOffsetChange: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val calendarSystem = LocalCalendarSystem.current
    val locale = LocalCalendarLocale.current
    val motionEnabled = isGebetaMotionEnabled()
    val options = transactionCategoryOptions(customTags)
    val cardKinds = buildList {
        if (summary.totalSpentEtb != null) add(MonthlySummaryCardKind.SPENT)
        if (summary.totalReceivedEtb != null) add(MonthlySummaryCardKind.RECEIVED)
        if (summary.topCategories.isNotEmpty()) add(MonthlySummaryCardKind.CATEGORIES)
        if (summary.largestExpense != null) add(MonthlySummaryCardKind.LARGEST_EXPENSE)
        if (summary.spendingChange != null) add(MonthlySummaryCardKind.SPENDING_CHANGE)
    }
    val pagerState = rememberPagerState(initialPage = 0, pageCount = { cardKinds.size })
    LaunchedEffect(summary.monthStartEpochMillis, summary.selectedMonthOffset, cardKinds.size) {
        if (cardKinds.isNotEmpty()) pagerState.scrollToPage(0)
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        MonthSelector(summary = summary, onMonthOffsetChange = onMonthOffsetChange)

        if (cardKinds.isEmpty()) {
            EmptySummaryMessage(summary)
        } else {
            val positionDescription = stringResource(
                R.string.monthly_summary_card_position,
                pagerState.currentPage + 1,
                cardKinds.size
            )
            HorizontalPager(
                state = pagerState,
                modifier = Modifier
                    .fillMaxWidth()
                    .withPagerStateDescription(positionDescription),
                pageSpacing = 12.dp,
                contentPadding = PaddingValues(horizontal = 1.dp),
                userScrollEnabled = cardKinds.size > 1,
                key = { page -> cardKinds[page].name }
            ) { page ->
                MonthlySummaryCardPage(
                    kind = cardKinds[page],
                    summary = summary,
                    categoryOptions = options,
                    balancesHidden = balancesHidden,
                    calendarSystem = calendarSystem,
                    locale = locale,
                    motionEnabled = motionEnabled
                )
            }
            Text(
                text = positionDescription,
                modifier = Modifier.fillMaxWidth(),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            if (cardKinds.size > 1) {
                Text(
                    text = stringResource(R.string.monthly_summary_swipe_hint),
                    modifier = Modifier.fillMaxWidth(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }
        }

        MonthlySummaryDataNotes(
            summary = summary,
            showNoActivityNote = cardKinds.isNotEmpty()
        )
    }
}

@Composable
private fun MonthSelector(
    summary: MonthlyMoneySummary,
    onMonthOffsetChange: (Int) -> Unit
) {
    val calendarSystem = LocalCalendarSystem.current
    val locale = LocalCalendarLocale.current
    val monthLabel = DateUtils.getMonthYearLabel(summary.monthStartEpochMillis, calendarSystem, locale)
    val rangeLabel = stringResource(
        if (summary.isCurrentMonth) R.string.monthly_summary_so_far
        else R.string.monthly_summary_complete_month
    )
    val previousMonthDescription = stringResource(R.string.monthly_summary_previous_month)
    val nextMonthDescription = stringResource(R.string.monthly_summary_next_month)

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(
            onClick = { onMonthOffsetChange(1) },
            enabled = summary.selectedMonthOffset < MonthlyMoneySummaryCalculator.MAX_MONTH_OFFSET
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = previousMonthDescription,
                tint = if (summary.selectedMonthOffset < MonthlyMoneySummaryCalculator.MAX_MONTH_OFFSET) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                }
            )
        }
        Column(
            modifier = Modifier.weight(1f),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = monthLabel,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )
            Text(
                text = rangeLabel,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
        IconButton(
            onClick = { onMonthOffsetChange(-1) },
            enabled = summary.selectedMonthOffset > 0
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                contentDescription = nextMonthDescription,
                tint = if (summary.selectedMonthOffset > 0) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                }
            )
        }
    }
}

@Composable
private fun EmptySummaryMessage(summary: MonthlyMoneySummary) {
    val message = when {
        !summary.hasAnyActivity -> stringResource(R.string.monthly_summary_no_transactions)
        summary.expenseTransactionCount == 0 -> stringResource(R.string.monthly_summary_no_expenses)
        summary.incomeTransactionCount == 0 -> stringResource(R.string.monthly_summary_no_income)
        else -> stringResource(R.string.monthly_summary_no_available_cards)
    }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
    ) {
        Text(
            text = message,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 20.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun MonthlySummaryDataNotes(
    summary: MonthlyMoneySummary,
    showNoActivityNote: Boolean
) {
    val notes = mutableListOf<String>()
    if (!summary.hasAnyActivity) {
        if (showNoActivityNote) {
            notes += stringResource(R.string.monthly_summary_no_transactions)
        }
    } else {
        if (summary.expenseTransactionCount == 0) {
            notes += stringResource(R.string.monthly_summary_no_expenses)
        } else if (summary.totalSpentEtb == null) {
            notes += stringResource(R.string.monthly_summary_amount_out_of_range)
        }
        if (summary.incomeTransactionCount == 0) {
            notes += stringResource(R.string.monthly_summary_no_income)
        } else if (summary.totalReceivedEtb == null) {
            notes += stringResource(R.string.monthly_summary_amount_out_of_range)
        }
        when (summary.comparisonUnavailableReason) {
            MonthlyMoneySummaryComparisonUnavailableReason.FIRST_RECORDED_MONTH ->
                notes += stringResource(R.string.monthly_summary_first_month)
            MonthlyMoneySummaryComparisonUnavailableReason.AMOUNT_OUT_OF_RANGE ->
                notes += stringResource(R.string.monthly_summary_amount_out_of_range)
            else -> Unit
        }
        if (summary.spendingChange?.previousSpentEtb == 0.0) {
            notes += stringResource(R.string.monthly_summary_no_previous_spending)
        }
    }

    val uniqueNotes = notes.distinct()
    if (uniqueNotes.isNotEmpty()) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            uniqueNotes.forEach { note ->
                Text(
                    text = note,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

private enum class MonthlySummaryCardKind {
    SPENT,
    RECEIVED,
    CATEGORIES,
    LARGEST_EXPENSE,
    SPENDING_CHANGE
}

@Composable
private fun MonthlySummaryCardPage(
    kind: MonthlySummaryCardKind,
    summary: MonthlyMoneySummary,
    categoryOptions: List<CategoryTagOption>,
    balancesHidden: Boolean,
    calendarSystem: CalendarSystem,
    locale: Locale,
    motionEnabled: Boolean
) {
    val colors = MaterialTheme.colorScheme
    val title = when (kind) {
        MonthlySummaryCardKind.SPENT -> stringResource(R.string.monthly_summary_total_spent)
        MonthlySummaryCardKind.RECEIVED -> stringResource(R.string.monthly_summary_total_received)
        MonthlySummaryCardKind.CATEGORIES -> stringResource(R.string.monthly_summary_top_categories)
        MonthlySummaryCardKind.LARGEST_EXPENSE -> stringResource(R.string.monthly_summary_largest_expense)
        MonthlySummaryCardKind.SPENDING_CHANGE -> stringResource(R.string.monthly_summary_spending_change)
    }
    val icon = when (kind) {
        MonthlySummaryCardKind.SPENT -> Icons.Filled.Payments
        MonthlySummaryCardKind.RECEIVED -> Icons.Rounded.AccountBalanceWallet
        MonthlySummaryCardKind.CATEGORIES -> Icons.Filled.BarChart
        MonthlySummaryCardKind.LARGEST_EXPENSE -> Icons.Rounded.ReceiptLong
        MonthlySummaryCardKind.SPENDING_CHANGE -> Icons.Rounded.SwapHoriz
    }
    val monthContext = stringResource(
        if (summary.isCurrentMonth) R.string.monthly_summary_so_far
        else R.string.monthly_summary_complete_month
    )
    val currencyLabel = stringResource(R.string.currency_etb_code)
    val hiddenAmount = stringResource(R.string.monthly_summary_hidden_amount)
    val valueDescriptions = mutableListOf<String>()
    val detailDescriptions = mutableListOf(monthContext)

    when (kind) {
        MonthlySummaryCardKind.SPENT -> summary.totalSpentEtb?.let { amount ->
            valueDescriptions += moneyAccessibilityValue(currencyLabel, amount)
        }
        MonthlySummaryCardKind.RECEIVED -> summary.totalReceivedEtb?.let { amount ->
            valueDescriptions += moneyAccessibilityValue(currencyLabel, amount)
        }
        MonthlySummaryCardKind.CATEGORIES -> {
            summary.topCategories.forEach { item ->
                val categoryLabel = categoryLabel(item, categoryOptions)
                detailDescriptions += categoryLabel
                valueDescriptions += moneyAccessibilityValue(currencyLabel, item.totalEtb)
            }
        }
        MonthlySummaryCardKind.LARGEST_EXPENSE -> summary.largestExpense?.let { expense ->
            detailDescriptions += expenseLabel(expense, categoryOptions)
            detailDescriptions += DateUtils.formatDate(expense.timestamp, calendarSystem, locale)
            valueDescriptions += moneyAccessibilityValue(currencyLabel, expense.amountEtb)
        }
        MonthlySummaryCardKind.SPENDING_CHANGE -> summary.spendingChange?.let { change ->
            detailDescriptions += stringResource(
                if (summary.isCurrentMonth) R.string.monthly_summary_same_days_comparison
                else R.string.monthly_summary_last_month_comparison
            )
            if (!balancesHidden) {
                valueDescriptions += changeNote(change, balancesHidden, locale)
            }
            valueDescriptions += signedMoneyAccessibilityValue(currencyLabel, change.differenceEtb)
        }
    }

    val pageAccessibilityDescription = monthlyMoneyCardAccessibilityDescription(
        title = title,
        details = detailDescriptions,
        moneyValues = valueDescriptions,
        isBalanceHidden = balancesHidden,
        hiddenAmountDescription = hiddenAmount
    )

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 218.dp)
            .clearAndSetSemantics { contentDescription = pageAccessibilityDescription },
        shape = RoundedCornerShape(24.dp),
        color = colors.surface,
        border = BorderStroke(1.dp, colors.outline.copy(alpha = 0.2f))
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    shape = CircleShape,
                    color = colors.primaryContainer,
                    modifier = Modifier.size(40.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = colors.onPrimaryContainer,
                            modifier = Modifier.size(21.dp)
                        )
                    }
                }
                Spacer(Modifier.width(10.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = colors.onSurface
                )
            }

            when (kind) {
                MonthlySummaryCardKind.SPENT -> summary.totalSpentEtb?.let { amount ->
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = stringResource(R.string.monthly_summary_period_spent),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant
                        )
                        SummaryMoneyAmount(
                            value = amount,
                            isHidden = balancesHidden,
                            currencyLabel = currencyLabel,
                            hiddenPlaceholder = stringResource(R.string.balance_hidden_placeholder),
                            motionEnabled = motionEnabled,
                            modifier = Modifier.fillMaxWidth(),
                            style = MaterialTheme.typography.headlineSmall.copy(
                                fontWeight = FontWeight.Bold
                            )
                        )
                    }
                }
                MonthlySummaryCardKind.RECEIVED -> summary.totalReceivedEtb?.let { amount ->
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = stringResource(R.string.monthly_summary_period_received),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant
                        )
                        SummaryMoneyAmount(
                            value = amount,
                            isHidden = balancesHidden,
                            currencyLabel = currencyLabel,
                            hiddenPlaceholder = stringResource(R.string.balance_hidden_placeholder),
                            motionEnabled = motionEnabled,
                            modifier = Modifier.fillMaxWidth(),
                            style = MaterialTheme.typography.headlineSmall.copy(
                                fontWeight = FontWeight.Bold
                            )
                        )
                    }
                }
                MonthlySummaryCardKind.CATEGORIES -> {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        summary.topCategories.forEach { item ->
                            TopCategorySummaryRow(
                                item = item,
                                label = categoryLabel(item, categoryOptions),
                                option = categoryOption(item.categoryId, categoryOptions),
                                currencyLabel = currencyLabel,
                                isHidden = balancesHidden,
                                motionEnabled = motionEnabled
                            )
                        }
                    }
                }
                MonthlySummaryCardKind.LARGEST_EXPENSE -> summary.largestExpense?.let { expense ->
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = expenseLabel(expense, categoryOptions),
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.Medium,
                            color = colors.onSurface
                        )
                        Text(
                            text = DateUtils.formatDate(expense.timestamp, calendarSystem, locale),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant
                        )
                        SummaryMoneyAmount(
                            value = expense.amountEtb,
                            isHidden = balancesHidden,
                            currencyLabel = currencyLabel,
                            hiddenPlaceholder = stringResource(R.string.balance_hidden_placeholder),
                            motionEnabled = motionEnabled,
                            modifier = Modifier.fillMaxWidth(),
                            style = MaterialTheme.typography.headlineSmall.copy(
                                fontWeight = FontWeight.Bold
                            )
                        )
                    }
                }
                MonthlySummaryCardKind.SPENDING_CHANGE -> summary.spendingChange?.let { change ->
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SummaryMoneyAmount(
                            value = abs(change.differenceEtb),
                            signedValue = change.differenceEtb,
                            showSign = true,
                            isHidden = balancesHidden,
                            currencyLabel = currencyLabel,
                            hiddenPlaceholder = stringResource(R.string.balance_hidden_placeholder),
                            motionEnabled = motionEnabled,
                            modifier = Modifier.fillMaxWidth(),
                            style = MaterialTheme.typography.headlineSmall.copy(
                                fontWeight = FontWeight.Bold
                            )
                        )
                        Text(
                            text = changeNote(change, balancesHidden, locale),
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.onSurfaceVariant
                        )
                        Text(
                            text = stringResource(
                                if (summary.isCurrentMonth) {
                                    R.string.monthly_summary_same_days_comparison
                                } else {
                                    R.string.monthly_summary_last_month_comparison
                                }
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TopCategorySummaryRow(
    item: MonthlyCategoryBreakdownItem,
    label: String,
    option: CategoryTagOption,
    currencyLabel: String,
    isHidden: Boolean,
    motionEnabled: Boolean
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 54.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = option.icon,
            contentDescription = null,
            tint = option.tint,
            modifier = Modifier.size(20.dp)
        )
        Spacer(Modifier.width(8.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            SummaryMoneyAmount(
                value = item.totalEtb,
                isHidden = isHidden,
                currencyLabel = currencyLabel,
                hiddenPlaceholder = stringResource(R.string.balance_hidden_placeholder),
                motionEnabled = motionEnabled,
                modifier = Modifier.fillMaxWidth(),
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
            )
        }
    }
}

@Composable
private fun SummaryMoneyAmount(
    value: Double,
    signedValue: Double = value,
    showSign: Boolean = false,
    isHidden: Boolean,
    currencyLabel: String,
    hiddenPlaceholder: String,
    motionEnabled: Boolean,
    modifier: Modifier = Modifier,
    style: TextStyle
) {
    val prefix = if (!showSign) {
        ""
    } else {
        when {
            signedValue > 0.0 -> "+"
            signedValue < 0.0 -> "−"
            else -> ""
        }
    }
    val formattedValue = prefix + CurrencyUtils.formatAmount(value)
    val amountStyle = style.copy(fontFeatureSettings = "tnum")
    val amountColor = MaterialTheme.colorScheme.onSurface

    // Use wrapping text at accessibility scales instead of squeezing a rolling digit row.
    if (LocalDensity.current.fontScale >= 1.25f) {
        Column(
            modifier = modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            if (motionEnabled) {
                AnimatedContent(
                    targetState = formattedValue,
                    modifier = Modifier.fillMaxWidth(),
                    transitionSpec = {
                        (fadeIn(tween(170)) + slideInVertically(tween(170)) { it / 10 }) togetherWith
                            (fadeOut(tween(130)) + slideOutVertically(tween(130)) { -it / 10 })
                    },
                    label = "monthly-summary-amount"
                ) { animatedValue ->
                    WrappedSummaryAmount(
                        text = animatedValue,
                        isHidden = isHidden,
                        hiddenPlaceholder = hiddenPlaceholder,
                        style = amountStyle,
                        color = amountColor
                    )
                }
            } else {
                WrappedSummaryAmount(
                    text = formattedValue,
                    isHidden = isHidden,
                    hiddenPlaceholder = hiddenPlaceholder,
                    style = amountStyle,
                    color = amountColor
                )
            }
            Text(
                text = currencyLabel,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
        }
    } else {
        Row(
            modifier = modifier,
            verticalAlignment = Alignment.Bottom
        ) {
            GebetaOdometerText(
                formattedValue = formattedValue,
                isHidden = isHidden,
                hiddenPlaceholder = hiddenPlaceholder,
                style = amountStyle,
                color = amountColor,
                numericValue = signedValue,
                animateDigits = motionEnabled,
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = currencyLabel,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(bottom = 3.dp)
            )
        }
    }
}

@Composable
private fun WrappedSummaryAmount(
    text: String,
    isHidden: Boolean,
    hiddenPlaceholder: String,
    style: TextStyle,
    color: Color
) {
    PrivacyBalanceCurtainFrame(
        text = text,
        isHidden = isHidden,
        hiddenPlaceholder = hiddenPlaceholder,
        style = style,
        color = color,
        staggerIndex = 0,
        modifier = Modifier.fillMaxWidth(),
        measureAsSeparateCharacters = false
    ) { revealedModifier ->
        Text(
            text = text,
            modifier = revealedModifier.fillMaxWidth(),
            style = style,
            color = color,
            maxLines = 3,
            softWrap = true,
            overflow = TextOverflow.Clip
        )
    }
}

@Composable
private fun changeNote(
    change: MonthlyMoneySpendingChange,
    balancesHidden: Boolean,
    locale: Locale
): String {
    if (balancesHidden) return stringResource(R.string.monthly_summary_hidden_change_detail)
    if (change.previousSpentEtb == 0.0) {
        return stringResource(R.string.monthly_summary_no_previous_spending)
    }
    val percentage = change.percentageChange ?: return stringResource(
        R.string.monthly_summary_amount_out_of_range
    )
    if (change.differenceEtb == 0.0) {
        return stringResource(R.string.monthly_summary_change_same)
    }
    val formatter = NumberFormat.getPercentInstance(locale).apply {
        maximumFractionDigits = 1
        minimumFractionDigits = 0
    }
    val percentageLabel = formatter.format(abs(percentage) / 100.0)
    return stringResource(
        if (change.differenceEtb > 0.0) R.string.monthly_summary_change_more
        else R.string.monthly_summary_change_less,
        percentageLabel
    )
}

private fun categoryOption(id: String?, options: List<CategoryTagOption>): CategoryTagOption =
    options.firstOrNull { it.id == id }
        ?: options.first { it.id == TransactionCategoryIds.UNCATEGORIZED }

private fun categoryLabel(
    item: MonthlyCategoryBreakdownItem,
    options: List<CategoryTagOption>
): String = item.customName
    ?.takeIf { item.categoryId.startsWith(TransactionCategoryIds.CUSTOM_PREFIX) }
    ?: categoryOption(item.categoryId, options).label

private fun expenseLabel(
    expense: MonthlyMoneySummaryExpense,
    options: List<CategoryTagOption>
): String = expense.customCategoryName
    ?.takeIf { expense.categoryId?.startsWith(TransactionCategoryIds.CUSTOM_PREFIX) == true }
    ?: categoryOption(expense.categoryId, options).label

private fun moneyAccessibilityValue(currencyLabel: String, amount: Double): String =
    "$currencyLabel ${CurrencyUtils.formatAmount(amount)}"

private fun signedMoneyAccessibilityValue(currencyLabel: String, amount: Double): String {
    val sign = when {
        amount > 0.0 -> "+"
        amount < 0.0 -> "−"
        else -> ""
    }
    return "$sign$currencyLabel ${CurrencyUtils.formatAmount(abs(amount))}"
}

internal fun monthlyMoneyCardAccessibilityDescription(
    title: String,
    details: List<String>,
    moneyValues: List<String>,
    isBalanceHidden: Boolean,
    hiddenAmountDescription: String
): String = buildList {
    add(title)
    addAll(details)
    if (isBalanceHidden) {
        repeat(moneyValues.size) { add(hiddenAmountDescription) }
    } else {
        addAll(moneyValues)
    }
}.filter(String::isNotBlank).joinToString(separator = ". ")

private fun Modifier.withPagerStateDescription(description: String): Modifier =
    semantics { stateDescription = description }
