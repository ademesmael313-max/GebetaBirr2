package com.gebetabirr.ethiopia.presentation.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.gebetabirr.ethiopia.presentation.theme.CreditGreen
import com.gebetabirr.ethiopia.presentation.theme.DebitRed

data class MonthlyData(
    val label: String,
    val income: Double,
    val expense: Double
)

@Composable
fun BarChart(
    data: List<MonthlyData>,
    modifier: Modifier = Modifier
) {
    if (data.isEmpty()) return

    val maxVal = (data.maxOfOrNull { maxOf(it.income, it.expense) }?.toFloat() ?: 1f)
        .coerceAtLeast(1f)
    var targetBarFractions by remember(data.size) {
        mutableStateOf(List(data.size) { 0f to 0f })
    }
    LaunchedEffect(data, maxVal) {
        targetBarFractions = data.map { month ->
            (month.income.toFloat() / maxVal).coerceIn(0f, 1f) to
                (month.expense.toFloat() / maxVal).coerceIn(0f, 1f)
        }
    }
    val animatedBarFractions = targetBarFractions.mapIndexed { index, target ->
        val income by animateFloatAsState(
            targetValue = target.first,
            animationSpec = tween(
                durationMillis = 620,
                delayMillis = index * 45,
                easing = FastOutSlowInEasing
            ),
            label = "income-bar-$index"
        )
        val expense by animateFloatAsState(
            targetValue = target.second,
            animationSpec = tween(
                durationMillis = 620,
                delayMillis = index * 45,
                easing = FastOutSlowInEasing
            ),
            label = "expense-bar-$index"
        )
        income to expense
    }

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Canvas(modifier = Modifier.size(12.dp)) {
                    drawRoundRect(color = CreditGreen, cornerRadius = CornerRadius(3f))
                }
                Spacer(modifier = Modifier.width(4.dp))
                Text("Income", style = MaterialTheme.typography.labelSmall)
            }
            Spacer(modifier = Modifier.width(16.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Canvas(modifier = Modifier.size(12.dp)) {
                    drawRoundRect(color = DebitRed, cornerRadius = CornerRadius(3f))
                }
                Spacer(modifier = Modifier.width(4.dp))
                Text("Expense", style = MaterialTheme.typography.labelSmall)
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(180.dp)
        ) {
            val barGroupWidth = size.width / data.size
            val barWidth = barGroupWidth * 0.3f
            val chartHeight = size.height - 30f

            data.forEachIndexed { index, month ->
                val x = index * barGroupWidth + barGroupWidth * 0.15f
                val animatedFractions = animatedBarFractions[index]
                val incomeH = (animatedFractions.first * chartHeight).coerceAtLeast(2f)
                val expenseH = (animatedFractions.second * chartHeight).coerceAtLeast(2f)

                drawRoundRect(
                    color = CreditGreen,
                    topLeft = Offset(x, chartHeight - incomeH),
                    size = Size(barWidth, incomeH),
                    cornerRadius = CornerRadius(4f)
                )

                drawRoundRect(
                    color = DebitRed,
                    topLeft = Offset(x + barWidth + 4f, chartHeight - expenseH),
                    size = Size(barWidth, expenseH),
                    cornerRadius = CornerRadius(4f)
                )

                drawContext.canvas.nativeCanvas.drawText(
                    month.label,
                    x + barWidth,
                    size.height - 5f,
                    android.graphics.Paint().apply {
                        color = android.graphics.Color.GRAY
                        textSize = 28f
                        textAlign = android.graphics.Paint.Align.CENTER
                    }
                )
            }
        }
    }
}