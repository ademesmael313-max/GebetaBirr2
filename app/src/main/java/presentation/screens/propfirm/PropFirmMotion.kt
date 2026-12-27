package com.gebetabirr.ethiopia.presentation.screens.propfirm

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gebetabirr.ethiopia.R
import com.gebetabirr.ethiopia.domain.util.PropFirmEquityPoint
import com.gebetabirr.ethiopia.presentation.calendar.LocalCalendarLocale
import com.gebetabirr.ethiopia.presentation.calendar.LocalCalendarSystem
import com.gebetabirr.ethiopia.util.DateUtils
import com.gebetabirr.ethiopia.domain.util.PropFirmSpending
import com.gebetabirr.ethiopia.presentation.components.GebetaCipherBalance
import kotlinx.coroutines.delay
import java.text.NumberFormat
import java.util.Locale

/**
 * Five equal-width dashboard tabs with a spring-driven selection capsule.
 * The labels remain readable at narrow widths and the badges do not change tab geometry.
 */
@Composable
fun GebetaPropSectionTabs(
    selected: PropFirmTab,
    state: PropFirmUiState,
    onSelected: (PropFirmTab) -> Unit,
    modifier: Modifier = Modifier
) {
    val tabs = PropFirmTab.entries
    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(48.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.58f))
            .padding(3.dp)
    ) {
        val tabWidth = maxWidth / tabs.size.toFloat()
        val capsuleOffset by animateDpAsState(
            targetValue = tabWidth * selected.ordinal.toFloat(),
            animationSpec = spring(dampingRatio = 0.78f, stiffness = 380f),
            label = "prop-firm-tab-capsule"
        )

        Box(
            modifier = Modifier
                .offset(x = capsuleOffset)
                .width(tabWidth)
                .fillMaxHeight()
                .clip(RoundedCornerShape(15.dp))
                .background(MaterialTheme.colorScheme.primary)
        )

        Row(Modifier.fillMaxSize().selectableGroup()) {
            tabs.forEach { tab ->
                val isSelected = tab == selected
                val badge = tabBadge(tab, state)
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(15.dp))
                        .selectable(
                            selected = isSelected,
                            onClick = { onSelected(tab) },
                            role = Role.Tab
                        )
                        .padding(horizontal = 2.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.Center
                    ) {
                        Text(
                            text = stringResource(tab.labelRes),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            color = if (isSelected) MaterialTheme.colorScheme.onPrimary
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Clip
                        )
                        if (badge != null) {
                            Spacer(Modifier.width(3.dp))
                            Text(
                                text = badge,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFeatureSettings = "tnum"
                                ),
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

/**
 * Interactive net-equity chart. The path and its soft area reveal from left to right; key extrema
 * scale in only after that reveal. A horizontal drag or tap selects a dated point.
 */
@Composable
fun GebetaAnimatedEquityChart(
    points: List<PropFirmEquityPoint>,
    isHidden: Boolean = false,
    unknownPurchaseCount: Int = 0,
    unconfirmedPayoutCount: Int = 0,
    modifier: Modifier = Modifier
) {
    if (points.size < 2) return

    val latestValue = points.last().cumulativeUsd
    val trendColor = if (latestValue >= 0.0) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.error
    }
    val lineColor = trendColor
    val surfaceColor = MaterialTheme.colorScheme.surface
    val zeroLineColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.42f)
    val selectedGuideColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.52f)
    val horizontalInsetPx = with(LocalDensity.current) { 8.dp.toPx() }
    val unknownCountText = stringResource(
        R.string.prop_firm_equity_accessibility_details,
        unknownPurchaseCount,
        unconfirmedPayoutCount
    )
    val trendLabel = stringResource(
        when {
            latestValue > points.first().cumulativeUsd -> R.string.prop_firm_equity_trend_up
            latestValue < points.first().cumulativeUsd -> R.string.prop_firm_equity_trend_down
            else -> R.string.prop_firm_equity_trend_steady
        }
    )
    val startValue = if (isHidden) {
        stringResource(R.string.balance_hidden_placeholder)
    } else {
        motionMoneyText(points.first().cumulativeUsd, signed = true)
    }
    val endValue = if (isHidden) {
        stringResource(R.string.balance_hidden_placeholder)
    } else {
        motionMoneyText(latestValue, signed = true)
    }
    val chartSummary = stringResource(
        R.string.prop_firm_equity_accessibility,
        points.size,
        startValue,
        endValue,
        trendLabel
    )
    val chartDescription = if (unknownPurchaseCount > 0 || unconfirmedPayoutCount > 0) {
        stringResource(
            R.string.prop_firm_equity_accessibility_with_details,
            chartSummary,
            unknownCountText
        )
    } else {
        chartSummary
    }

    val minimum = minOf(0.0, points.minOf { it.cumulativeUsd })
    val maximum = maxOf(0.0, points.maxOf { it.cumulativeUsd })
    val valueSpan = (maximum - minimum).takeIf { it > 0.0 } ?: 1.0
    val keyIndices = remember(points) {
        listOfNotNull(
            0,
            points.indices.maxByOrNull { points[it].cumulativeUsd },
            points.indices.minByOrNull { points[it].cumulativeUsd },
            points.lastIndex
        ).distinct()
    }
    val reveal = remember(points) { Animatable(0f) }
    LaunchedEffect(points) {
        reveal.snapTo(0f)
        reveal.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 700, easing = FastOutSlowInEasing)
        )
    }
    val revealProgress = reveal.value
    val markerScales = keyIndices.mapIndexed { markerIndex, pointIndex ->
        val markerScale by animateFloatAsState(
            targetValue = if (revealProgress >= 1f) 1f else 0f,
            animationSpec = tween(
                durationMillis = 190,
                delayMillis = markerIndex * 55,
                easing = FastOutSlowInEasing
            ),
            label = "equity-marker-$pointIndex"
        )
        pointIndex to markerScale
    }

    var selectedIndex by remember(points) { mutableIntStateOf(-1) }
    var chartSize by remember { androidx.compose.runtime.mutableStateOf(IntSize.Zero) }
    val previousPointLabel = stringResource(R.string.prop_firm_equity_previous_point)
    val nextPointLabel = stringResource(R.string.prop_firm_equity_next_point)
    val selectedPoint = points.getOrNull(selectedIndex)
    val selectedDescription = if (selectedPoint == null) {
        null
    } else {
        val value = if (isHidden) stringResource(R.string.balance_hidden_placeholder)
        else motionMoneyText(selectedPoint.cumulativeUsd, signed = true)
        stringResource(
            R.string.prop_firm_equity_selected_point,
            formatEquityDate(selectedPoint.at),
            value
        )
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(144.dp)
            .clipToBounds()
            .onSizeChanged { chartSize = it }
            .pointerInput(points, chartSize) {
                detectTapGestures { position ->
                    selectedIndex = pointIndexAt(
                        position.x,
                        chartSize.width,
                        points.size,
                        horizontalInsetPx
                    )
                }
            }
            .pointerInput(points, chartSize) {
                var lastDragX = 0f
                detectHorizontalDragGestures(
                    onDragStart = { position ->
                        lastDragX = position.x
                        selectedIndex = pointIndexAt(
                            position.x,
                            chartSize.width,
                            points.size,
                            horizontalInsetPx
                        )
                    },
                    onHorizontalDrag = { change, dragAmount ->
                        lastDragX += dragAmount
                        selectedIndex = pointIndexAt(
                            lastDragX,
                            chartSize.width,
                            points.size,
                            horizontalInsetPx
                        )
                        change.consume()
                    }
                )
            }
            .semantics {
                contentDescription = chartDescription
                role = Role.Image
                stateDescription = selectedDescription.orEmpty()
                customActions = listOf(
                    CustomAccessibilityAction(previousPointLabel) {
                        selectedIndex = if (selectedIndex < 0) points.lastIndex
                        else (selectedIndex - 1).coerceAtLeast(0)
                        true
                    },
                    CustomAccessibilityAction(nextPointLabel) {
                        selectedIndex = if (selectedIndex < 0) 0
                        else (selectedIndex + 1).coerceAtMost(points.lastIndex)
                        true
                    }
                )
            }
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val left = 8.dp.toPx()
            val right = size.width - 8.dp.toPx()
            val top = 12.dp.toPx()
            val bottom = size.height - 9.dp.toPx()
            val plotWidth = (right - left).coerceAtLeast(1f)
            val plotHeight = (bottom - top).coerceAtLeast(1f)
            val stepX = plotWidth / (points.size - 1)
            fun xFor(index: Int) = left + index * stepX
            fun yFor(value: Double) = (
                bottom - ((value - minimum) / valueSpan).toFloat() * plotHeight
            )

            if (minimum < 0.0 && maximum > 0.0) {
                val zeroY = yFor(0.0)
                drawLine(
                    color = zeroLineColor,
                    start = Offset(left, zeroY),
                    end = Offset(right, zeroY),
                    strokeWidth = 1.dp.toPx()
                )
            }

            val path = Path().apply {
                points.forEachIndexed { index, point ->
                    val pointX = xFor(index)
                    val pointY = yFor(point.cumulativeUsd)
                    if (index == 0) moveTo(pointX, pointY) else lineTo(pointX, pointY)
                }
            }
            val fill = Path().apply {
                addPath(path)
                lineTo(right, bottom)
                lineTo(left, bottom)
                close()
            }
            clipRect(left = 0f, top = 0f, right = left + plotWidth * revealProgress, bottom = size.height) {
                drawPath(
                    path = fill,
                    brush = Brush.verticalGradient(
                        colors = listOf(lineColor.copy(alpha = 0.22f), lineColor.copy(alpha = 0.015f)),
                        startY = top,
                        endY = bottom
                    )
                )
                drawPath(
                    path = path,
                    color = lineColor,
                    style = Stroke(width = 3.dp.toPx())
                )
            }

            markerScales.forEach { (index, scale) ->
                if (revealProgress >= 1f) {
                    val center = Offset(xFor(index), yFor(points[index].cumulativeUsd))
                    drawCircle(
                        color = surfaceColor,
                        radius = 6.8.dp.toPx() * scale,
                        center = center
                    )
                    drawCircle(
                        color = lineColor,
                        radius = 4.6.dp.toPx() * scale,
                        center = center,
                        style = Stroke(width = 2.dp.toPx())
                    )
                }
            }

            selectedIndex.takeIf { it in points.indices }?.let { index ->
                val selectedX = xFor(index)
                val selectedY = yFor(points[index].cumulativeUsd)
                drawLine(
                    color = selectedGuideColor,
                    start = Offset(selectedX, top),
                    end = Offset(selectedX, bottom),
                    strokeWidth = 1.dp.toPx()
                )
                drawCircle(
                    color = lineColor,
                    radius = 6.dp.toPx(),
                    center = Offset(selectedX, selectedY)
                )
                drawCircle(
                    color = surfaceColor,
                    radius = 2.dp.toPx(),
                    center = Offset(selectedX, selectedY)
                )
            }
        }

        val tooltipWidth = 132.dp
        val tooltipOffset = selectedIndex.takeIf { it in points.indices }?.let { index ->
            val selectedFraction = index.toFloat() / (points.size - 1)
            (maxWidth * selectedFraction - tooltipWidth / 2)
                .coerceIn(0.dp, (maxWidth - tooltipWidth).coerceAtLeast(0.dp))
        } ?: 0.dp
        AnimatedVisibility(
            visible = selectedIndex in points.indices,
            modifier = Modifier
                .align(Alignment.TopStart)
                .offset(x = tooltipOffset, y = 2.dp),
            enter = fadeIn(tween(150)) + slideInVertically(tween(150)) { -it / 3 },
            exit = fadeOut(tween(100)) + slideOutVertically(tween(100)) { -it / 3 }
        ) {
            Card(
                modifier = Modifier.widthIn(max = tooltipWidth),
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant
                ),
                elevation = CardDefaults.cardElevation(defaultElevation = 3.dp)
            ) {
                AnimatedContent(
                    targetState = selectedIndex.coerceIn(points.indices),
                    label = "equity-tooltip-value"
                ) { index ->
                    val point = points[index]
                    Column(Modifier.padding(horizontal = 10.dp, vertical = 7.dp)) {
                        Text(
                            text = formatEquityDate(point.at),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        GebetaCipherBalance(
                            formattedValue = motionMoneyText(point.cumulativeUsd, signed = true),
                            isHidden = isHidden,
                            hiddenPlaceholder = stringResource(R.string.balance_hidden_placeholder),
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontWeight = FontWeight.Bold
                            ),
                            color = lineColor,
                            hapticOnLock = false
                        )
                    }
                }
            }
        }
    }
}

/**
 * Vertical spend columns for the six most recent months. Bar heights use only stated prices;
 * incomplete amounts receive an independent marker and never change the chart's numeric scale.
 */
@Composable
fun GebetaAnimatedSpendingBars(
    spending: PropFirmSpending,
    isHidden: Boolean = false,
    modifier: Modifier = Modifier
) {
    if (!spending.hasMonths) return

    val months = spending.months.takeLast(6)
    val maxKnownSpend = months.maxOfOrNull { it.spentUsd }?.takeIf { it > 0.0 }
    val knownTotal = months.sumOf { it.spentUsd }
    val incompleteCount = months.count { it.spendIncomplete }
    val totalText = if (isHidden) stringResource(R.string.balance_hidden_placeholder)
    else motionMoneyText(knownTotal)
    val chartDescription = stringResource(
        R.string.prop_firm_spending_chart_accessibility,
        months.size,
        totalText,
        incompleteCount
    )
    val spendColor = MaterialTheme.colorScheme.error
    val markerColor = MaterialTheme.colorScheme.tertiary
    val unknownDescription = stringResource(
        R.string.prop_firm_spending_month_incomplete_accessibility
    )

    Row(
        modifier = modifier
            .fillMaxWidth()
            .semantics {
                contentDescription = chartDescription
                role = Role.Image
            },
        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.Bottom
    ) {
        months.forEachIndexed { index, month ->
            val progress = remember(month.monthStart) { Animatable(0f) }
            LaunchedEffect(month.monthStart) {
                progress.snapTo(0f)
                delay(index * 40L)
                progress.animateTo(
                    targetValue = 1f,
                    animationSpec = spring(dampingRatio = 0.78f, stiffness = 520f)
                )
            }
            val barFraction = maxKnownSpend?.let {
                (month.spentUsd / it).toFloat().coerceIn(0f, 1f)
            } ?: 0f
            val animatedFraction = barFraction * progress.value
            val monthText = formatSpendingMonth(month.monthStart)
            val knownAmountText = when {
                month.spendIncomplete && month.spentUsd > 0.0 -> stringResource(
                    R.string.prop_firm_spending_known_amount,
                    motionMoneyText(month.spentUsd)
                )
                month.spendIncomplete -> stringResource(R.string.prop_firm_spending_unknown_amount)
                else -> motionMoneyText(month.spentUsd)
            }

            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(86.dp),
                    contentAlignment = Alignment.BottomCenter
                ) {
                    Box(
                        Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(MaterialTheme.colorScheme.outline.copy(alpha = 0.42f))
                    )
                    if (month.spentUsd > 0.0 && maxKnownSpend != null) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth(0.54f)
                                .fillMaxHeight(animatedFraction.coerceIn(0f, 1f))
                                .clip(RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp))
                                .background(spendColor.copy(alpha = if (month.spendIncomplete) 0.72f else 0.88f))
                                .then(
                                    if (month.spendIncomplete) {
                                        Modifier.border(
                                            width = 1.dp,
                                            color = markerColor,
                                            shape = RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp)
                                        )
                                    } else Modifier
                                )
                        )
                    } else {
                        // A hollow baseline marker means known zero; a larger accented ring means
                        // zero known spend with an unknown amount still outstanding.
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(bottom = 1.dp)
                                .size(if (month.spendIncomplete) 9.dp else 7.dp)
                                .clip(CircleShape)
                                .then(
                                    if (month.spendIncomplete) {
                                        Modifier.border(1.5.dp, markerColor, CircleShape)
                                    } else {
                                        Modifier
                                            .background(MaterialTheme.colorScheme.surface)
                                            .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
                                    }
                                )
                        )
                    }
                }

                Spacer(Modifier.height(5.dp))
                Text(
                    text = monthText,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    softWrap = false
                )
                GebetaCipherBalance(
                    formattedValue = knownAmountText,
                    isHidden = isHidden,
                    hiddenPlaceholder = stringResource(R.string.balance_hidden_placeholder),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 9.sp
                    ),
                    color = if (month.spendIncomplete) markerColor else spendColor,
                    modifier = Modifier.fillMaxWidth(),
                    staggerIndex = index,
                    hapticOnLock = false
                )
                if (month.spendIncomplete) {
                    androidx.compose.material3.Icon(
                        imageVector = Icons.Outlined.Info,
                        contentDescription = unknownDescription,
                        tint = markerColor,
                        modifier = Modifier.size(12.dp)
                    )
                } else {
                    Spacer(Modifier.height(12.dp))
                }
                if (month.payoutsUsd > 0.0) {
                    GebetaCipherBalance(
                        formattedValue = "+${motionMoneyText(month.payoutsUsd)}",
                        isHidden = isHidden,
                        hiddenPlaceholder = stringResource(R.string.balance_hidden_placeholder),
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.fillMaxWidth(),
                        staggerIndex = index + 6,
                        hapticOnLock = false
                    )
                } else {
                    Text(
                        text = stringResource(R.string.prop_firm_spending_nothing_back),
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}

private fun pointIndexAt(x: Float, width: Int, pointCount: Int, insetPx: Float): Int {
    if (pointCount <= 1 || width <= 0) return 0
    val densityAdjustedX = x.coerceIn(0f, width.toFloat())
    val plotWidth = (width.toFloat() - 2f * insetPx).coerceAtLeast(1f)
    val fraction = ((densityAdjustedX - insetPx) / plotWidth).coerceIn(0f, 1f)
    return (fraction * (pointCount - 1)).toInt().coerceIn(0, pointCount - 1)
}

@Composable
private fun formatEquityDate(epochMillis: Long): String =
    DateUtils.formatLongDate(epochMillis, LocalCalendarSystem.current, LocalCalendarLocale.current)

@Composable
private fun formatSpendingMonth(epochMillis: Long): String =
    DateUtils.getMonthYearLabel(epochMillis, LocalCalendarSystem.current, LocalCalendarLocale.current)

private fun motionMoneyText(value: Double, signed: Boolean = false): String {
    val format = NumberFormat.getNumberInstance(Locale.US)
    format.maximumFractionDigits = if (value % 1.0 == 0.0) 0 else 2
    val amount = format.format(kotlin.math.abs(value))
    val prefix = when {
        signed && value > 0.0 -> "+"
        value < 0.0 -> "−"
        else -> ""
    }
    return prefix + "$" + amount
}
