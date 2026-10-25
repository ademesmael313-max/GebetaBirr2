package com.gebetabirr.ethiopia.presentation.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.TrendingDown
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gebetabirr.ethiopia.R
import com.gebetabirr.ethiopia.presentation.theme.CreditGreen
import com.gebetabirr.ethiopia.presentation.theme.DebitRed
import com.gebetabirr.ethiopia.util.CurrencyUtils
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/**
 * The hero card at the top of the dashboard: total net worth plus today's in / out / net flow.
 */
@Composable
fun NetWorthCard(
    total: Double,
    todayIn: Double,
    todayOut: Double,
    netFlow: Double,
    hidden: Boolean,
    onToggleHidden: () -> Unit,
    modifier: Modifier = Modifier,
    playLaunchWave: Boolean = false,
    animateTotalOnLaunch: Boolean = false
) {
    val neutral = MaterialTheme.colorScheme.onSurfaceVariant
    val onSurfaceColor = MaterialTheme.colorScheme.onSurface
    val primaryColor = MaterialTheme.colorScheme.primary
    val statusColor = if (netFlow >= 0) CreditGreen else DebitRed
    val density = LocalDensity.current
    val swipeTilt = remember { Animatable(0f) }
    val launchWaveProgress = remember { Animatable(0f) }
    val totalCountProgress = remember { Animatable(1f) }
    var hasPlayedTotalCount by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    var cardWidthPx by remember { mutableFloatStateOf(1f) }

    LaunchedEffect(animateTotalOnLaunch, total) {
        if (!animateTotalOnLaunch) {
            hasPlayedTotalCount = false
            totalCountProgress.snapTo(1f)
        } else if (total != 0.0) {
            if (hasPlayedTotalCount) {
                totalCountProgress.snapTo(1f)
            } else {
                totalCountProgress.snapTo(0f)
                hasPlayedTotalCount = true
                totalCountProgress.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = 1_650, easing = FastOutSlowInEasing)
                )
            }
        }
    }

    val displayedTotal = if (
        animateTotalOnLaunch && total != 0.0 && !hasPlayedTotalCount
    ) {
        0.0
    } else {
        total * totalCountProgress.value.toDouble()
    }

    LaunchedEffect(playLaunchWave) {
        if (playLaunchWave) {
            coroutineScope {
                launch {
                    swipeTilt.snapTo(-0.3f)
                    swipeTilt.animateTo(
                        0.3f,
                        tween(durationMillis = 720, easing = FastOutSlowInEasing)
                    )
                    swipeTilt.animateTo(
                        0f,
                        spring(dampingRatio = 0.58f, stiffness = 260f)
                    )
                }
                launch {
                    launchWaveProgress.snapTo(0f)
                    launchWaveProgress.animateTo(
                        1f,
                        tween(durationMillis = 900, easing = FastOutSlowInEasing)
                    )
                    launchWaveProgress.animateTo(
                        0f,
                        tween(durationMillis = 650, easing = FastOutSlowInEasing)
                    )
                }
            }
        }
    }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .onSizeChanged { cardWidthPx = it.width.coerceAtLeast(1).toFloat() }
            .graphicsLayer {
                rotationY = swipeTilt.value * 12f
                scaleX = 1f - launchWaveProgress.value * 0.012f
                scaleY = 1f - launchWaveProgress.value * 0.012f
                cameraDistance = 24f * density.density
            }
            .pointerInput(cardWidthPx) {
                detectHorizontalDragGestures(
                    onHorizontalDrag = { change, dragAmount ->
                        change.consume()
                        val next = (swipeTilt.value + dragAmount / cardWidthPx).coerceIn(-0.8f, 0.8f)
                        scope.launch { swipeTilt.snapTo(next) }
                    },
                    onDragEnd = {
                        scope.launch {
                            swipeTilt.animateTo(0f, spring(dampingRatio = 0.58f, stiffness = 300f))
                        }
                    },
                    onDragCancel = {
                        scope.launch {
                            swipeTilt.animateTo(0f, spring(dampingRatio = 0.58f, stiffness = 300f))
                        }
                    }
                )
            },
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.14f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            Canvas(modifier = Modifier.matchParentSize()) {
                val horizontalShift = swipeTilt.value * size.width * 0.12f
                drawRect(
                    brush = Brush.linearGradient(
                        colors = listOf(
                            primaryColor.copy(alpha = 0.08f),
                            statusColor.copy(alpha = 0.12f),
                            primaryColor.copy(alpha = 0.03f)
                        ),
                        start = Offset(horizontalShift, 0f),
                        end = Offset(size.width + horizontalShift, size.height)
                    )
                )

                val canvasWidth = size.width
                val canvasHeight = size.height
                val progress = launchWaveProgress.value
                val waveY = canvasHeight * (0.88f - progress * 0.32f) +
                    swipeTilt.value * canvasHeight * 0.08f
                val waveAmplitude = canvasHeight * (0.035f + progress * 0.035f)
                val waveEdge = Path().apply {
                    moveTo(0f, waveY)
                    cubicTo(
                        canvasWidth * 0.24f,
                        waveY - waveAmplitude,
                        canvasWidth * 0.68f,
                        waveY + waveAmplitude,
                        canvasWidth,
                        waveY - waveAmplitude * 0.2f
                    )
                }
                val waveFill = Path().apply {
                    addPath(waveEdge)
                    lineTo(canvasWidth, canvasHeight)
                    lineTo(0f, canvasHeight)
                    close()
                }
                drawPath(
                    waveFill,
                    color = statusColor.copy(alpha = 0.045f + progress * 0.13f)
                )
                drawPath(
                    waveEdge,
                    color = onSurfaceColor.copy(alpha = 0.08f + progress * 0.22f),
                    style = Stroke(width = 1.5.dp.toPx())
                )
            }

            Column(modifier = Modifier.padding(20.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.total_net_worth),
                        style = MaterialTheme.typography.labelLarge,
                        letterSpacing = 1.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = neutral,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = onToggleHidden,
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
                    ) {
                        Icon(
                            imageVector = if (hidden) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                            contentDescription = stringResource(
                                if (hidden) R.string.show_balances else R.string.hide_balances
                            ),
                            tint = neutral,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        text = CurrencyUtils.formatAmountHidden(displayedTotal, hidden),
                        style = MaterialTheme.typography.displayLarge.copy(fontSize = 36.sp),
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
                    ) {
                        Text(
                            text = stringResource(R.string.currency_etb_code),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = neutral,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(18.dp))
                SoftDivider()
                Spacer(modifier = Modifier.height(14.dp))

                Row(verticalAlignment = Alignment.CenterVertically) {
                    StatItem(
                        icon = Icons.Rounded.TrendingUp,
                        label = stringResource(R.string.today_in),
                        value = CurrencyUtils.formatSignedAmount(todayIn, isCredit = true, hidden = hidden),
                        tint = CreditGreen,
                        modifier = Modifier.weight(1f)
                    )
                    Box(
                        modifier = Modifier
                            .width(1.dp)
                            .height(34.dp)
                            .background(MaterialTheme.colorScheme.outline.copy(alpha = 0.14f))
                    )
                    StatItem(
                        icon = Icons.Rounded.TrendingDown,
                        label = stringResource(R.string.today_out),
                        value = CurrencyUtils.formatSignedAmount(todayOut, isCredit = false, hidden = hidden),
                        tint = DebitRed,
                        modifier = Modifier
                            .weight(1f)
                            .padding(start = 12.dp)
                    )
                    Box(
                        modifier = Modifier
                            .width(1.dp)
                            .height(34.dp)
                            .background(MaterialTheme.colorScheme.outline.copy(alpha = 0.14f))
                    )
                    StatItem(
                        icon = Icons.Rounded.TrendingUp,
                        label = stringResource(R.string.net_flow),
                        value = CurrencyUtils.formatSignedAmount(
                            kotlin.math.abs(netFlow),
                            isCredit = netFlow >= 0,
                            hidden = hidden
                        ),
                        tint = if (netFlow >= 0) CreditGreen else DebitRed,
                        valueColor = if (netFlow >= 0) CreditGreen else DebitRed,
                        modifier = Modifier
                            .weight(1f)
                            .padding(start = 12.dp)
                    )
                }
            }
        }
    }
}
