package com.gebetabirr.ethiopia.presentation.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.gebetabirr.ethiopia.R
import com.gebetabirr.ethiopia.domain.model.RecurringPayment
import kotlin.math.max
import kotlin.math.roundToInt
import java.util.Calendar

@Composable
fun BudgetProjectionCard(
    currentBalance: Double,
    monthlyData: List<MonthlyData>,
    recurringPayments: List<RecurringPayment>,
    modifier: Modifier = Modifier
) {
    var horizonMonths by rememberSaveable { mutableIntStateOf(3) }
    var includePurchase by rememberSaveable { mutableStateOf(false) }
    var purchaseAmountText by rememberSaveable { mutableStateOf("10000") }
    val purchaseAmount = purchaseAmountText.replace(",", "").toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
    val projection = remember(
        currentBalance,
        monthlyData,
        recurringPayments,
        horizonMonths,
        includePurchase,
        purchaseAmount
    ) {
        calculateProjection(
            currentBalance = currentBalance,
            monthlyData = monthlyData,
            recurringPayments = recurringPayments,
            horizonMonths = horizonMonths,
            plannedPurchase = if (includePurchase) purchaseAmount else 0.0
        )
    }
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    val grid = MaterialTheme.colorScheme.outline.copy(alpha = 0.20f)

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                stringResource(R.string.what_if_projection),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Text(
                stringResource(R.string.projection_horizon, horizonMonths),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Slider(
                value = horizonMonths.toFloat(),
                onValueChange = { horizonMonths = it.roundToInt().coerceIn(1, 6) },
                valueRange = 1f..6f,
                steps = 4
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(stringResource(R.string.one_month), style = MaterialTheme.typography.labelSmall)
                Text(stringResource(R.string.three_months), style = MaterialTheme.typography.labelSmall)
                Text(stringResource(R.string.six_months), style = MaterialTheme.typography.labelSmall)
            }

            ForecastCurve(
                balances = projection,
                gridColor = grid,
                lineColor = primary,
                fillColor = secondary,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(154.dp)
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                projection.indices.forEach { month ->
                    Text(
                        text = if (month == 0) stringResource(R.string.now_label) else "+${month}m",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        stringResource(R.string.planned_large_purchase),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        stringResource(R.string.purchase_impact_hint),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(checked = includePurchase, onCheckedChange = { includePurchase = it })
            }
            if (includePurchase) {
                OutlinedTextField(
                    value = purchaseAmountText,
                    onValueChange = { purchaseAmountText = it.filter { char -> char.isDigit() || char == '.' || char == ',' } },
                    label = { Text(stringResource(R.string.purchase_amount)) },
                    prefix = { Text("ETB ") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            val finalBalance = projection.lastOrNull() ?: currentBalance
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(stringResource(R.string.projected_balance), style = MaterialTheme.typography.bodyMedium)
                Text(
                    "ETB ${com.gebetabirr.ethiopia.util.CurrencyUtils.formatAmount(finalBalance)}",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold,
                    color = if (finalBalance >= currentBalance) primary else MaterialTheme.colorScheme.error
                )
            }
            Text(
                stringResource(R.string.projection_estimate_note),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun ForecastCurve(
    balances: List<Double>,
    gridColor: androidx.compose.ui.graphics.Color,
    lineColor: androidx.compose.ui.graphics.Color,
    fillColor: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        if (balances.isEmpty()) return@Canvas
        val minBalance = minOf(0.0, balances.minOrNull() ?: 0.0)
        val maxBalance = maxOf(1.0, balances.maxOrNull() ?: 1.0)
        val range = (maxBalance - minBalance).coerceAtLeast(1.0)
        val horizontalInset = 8.dp.toPx()
        val verticalInset = 10.dp.toPx()
        val plotHeight = size.height - verticalInset * 2f
        val plotWidth = size.width - horizontalInset * 2f
        val points = balances.mapIndexed { index, balance ->
            val x = horizontalInset + plotWidth * index / (balances.size - 1).coerceAtLeast(1)
            val y = verticalInset + plotHeight * (1.0 - (balance - minBalance) / range)
            Offset(x, y.toFloat())
        }
        repeat(3) { index ->
            val y = verticalInset + plotHeight * index / 2f
            drawLine(gridColor, Offset(horizontalInset, y), Offset(size.width - horizontalInset, y), 1.dp.toPx())
        }
        val line = Path().apply {
            moveTo(points.first().x, points.first().y)
            points.drop(1).forEach { lineTo(it.x, it.y) }
        }
        val fill = Path().apply {
            addPath(line)
            lineTo(points.last().x, size.height - verticalInset)
            lineTo(points.first().x, size.height - verticalInset)
            close()
        }
        drawPath(fill, Brush.verticalGradient(listOf(fillColor.copy(alpha = 0.24f), fillColor.copy(alpha = 0.02f))))
        drawPath(line, lineColor, style = Stroke(width = 3.dp.toPx()))
        points.forEach { point ->
            drawCircle(lineColor, radius = 4.dp.toPx(), center = point)
        }
    }
}

private fun calculateProjection(
    currentBalance: Double,
    monthlyData: List<MonthlyData>,
    recurringPayments: List<RecurringPayment>,
    horizonMonths: Int,
    plannedPurchase: Double
): List<Double> {
    val monthsWithData = monthlyData.filter { it.income > 0.0 || it.expense > 0.0 }
    val averageIncome = monthsWithData.map { it.income }.average().takeIf { it.isFinite() } ?: 0.0
    val averageExpense = monthsWithData.map { it.expense }.average().takeIf { it.isFinite() } ?: 0.0
    val recurringMonthlyAverage = recurringPayments.sumOf { payment ->
        payment.averageAmount * 30.0 / payment.intervalDays.coerceAtLeast(1)
    }
    val variableMonthlyExpense = max(0.0, averageExpense - recurringMonthlyAverage)
    val points = mutableListOf(currentBalance)
    var balance = currentBalance
    val dayMs = 24L * 60L * 60L * 1000L

    for (month in 1..horizonMonths.coerceIn(1, 6)) {
        val start = Calendar.getInstance().apply {
            timeInMillis = System.currentTimeMillis()
            add(Calendar.MONTH, month - 1)
        }
        val end = (start.clone() as Calendar).apply { add(Calendar.MONTH, 1) }.timeInMillis
        val startMs = start.timeInMillis
        val recurringDue = recurringPayments.sumOf { payment ->
            val interval = payment.intervalDays.coerceAtLeast(1) * dayMs
            var due = payment.nextExpectedAt
            while (due < startMs) due += interval
            var amount = 0.0
            while (due < end) {
                amount += payment.averageAmount
                due += interval
            }
            amount
        }
        val purchaseCost = if (month == 1) plannedPurchase.coerceAtLeast(0.0) else 0.0
        balance += averageIncome - variableMonthlyExpense - recurringDue - purchaseCost
        points += balance
    }
    return points
}
