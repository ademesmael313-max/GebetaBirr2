package com.gebetabirr.ethiopia.presentation.navigation

import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.tooling.preview.Preview
import com.gebetabirr.ethiopia.presentation.theme.GebetaBirrTheme
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.max
import kotlin.math.min

/** A route-backed tab definition for [GebetaLiquidBottomBar]. */
data class GebetaBottomBarItem(
    val route: String,
    @StringRes val labelResId: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

/**
 * Material 3 bottom navigation with one shared, Bezier-drawn liquid indicator.
 *
 * The moving edge leads with a firm spring. The trailing edge waits for the 120ms stretch beat,
 * then rebounds toward the destination. A final spring at 320ms damps the capsule into rest by
 * roughly 480ms. Item count and item centers are derived from the current list on every layout.
 */
@Composable
fun GebetaLiquidBottomBar(
    items: List<GebetaBottomBarItem>,
    selectedRoute: String?,
    onItemClick: (GebetaBottomBarItem) -> Unit,
    modifier: Modifier = Modifier
) {
    if (items.isEmpty()) return

    val selectedIndex = items.indexOfFirst { it.route == selectedRoute }
        .takeIf { it >= 0 }
        ?: 0
    val itemCount = items.size
    val selectedLabel = stringResource(items[selectedIndex].labelResId)
    val textStyle = MaterialTheme.typography.labelSmall.copy(
        fontSize = 10.sp,
        lineHeight = 12.sp,
        fontWeight = FontWeight.SemiBold
    )
    val textMeasurer = rememberTextMeasurer()
    val labelWidthPx = textMeasurer.measure(
        text = AnnotatedString(selectedLabel),
        style = textStyle
    ).size.width.toFloat()
    val density = LocalDensity.current
    val hapticFeedback = LocalHapticFeedback.current

    NavigationBar(
        modifier = modifier,
        containerColor = Color.Transparent,
        tonalElevation = 0.dp,
        windowInsets = androidx.compose.foundation.layout.WindowInsets(0, 0, 0, 0)
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .height(80.dp)
        ) {
            val equalItemContentWidth = maxWidth / itemCount.toFloat()
            val widthPx = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
            val cellWidthPx = widthPx / itemCount
            val selectedCenter = (selectedIndex + 0.5f) / itemCount
            val horizontalInsetPx = with(density) { 18.dp.toPx() }
            val preferredPillWidthPx = max(
                with(density) { 56.dp.toPx() },
                labelWidthPx + horizontalInsetPx
            )
            val maximumByCellPx = cellWidthPx * 1.58f
            val maximumByEdgesPx = min(selectedCenter, 1f - selectedCenter) * 2f * widthPx
            val pillWidthPx = min(
                preferredPillWidthPx,
                min(widthPx, min(maximumByCellPx, maximumByEdgesPx))
            ).coerceAtLeast(min(cellWidthPx * 0.82f, widthPx))
            val halfPillFraction = pillWidthPx / (2f * widthPx)
            val targetLeft = selectedCenter - halfPillFraction
            val targetRight = selectedCenter + halfPillFraction
            val pillWidth = with(density) { pillWidthPx.toDp() }
            val maxLabelWidth = with(density) {
                (pillWidthPx - horizontalInsetPx)
                    .coerceAtLeast(0f)
                    .toDp()
            }

            val leftEdge = remember(itemCount) {
                Animatable(targetLeft)
            }
            val rightEdge = remember(itemCount) {
                Animatable(targetRight)
            }
            val blobHeightScale = remember(itemCount) { Animatable(1f) }
            var animationTargetIndex by remember(itemCount) {
                mutableIntStateOf(selectedIndex)
            }

            LaunchedEffect(selectedIndex, itemCount, halfPillFraction) {
                val newCenter = (selectedIndex + 0.5f) / itemCount
                val newLeft = newCenter - halfPillFraction
                val newRight = newCenter + halfPillFraction

                if (animationTargetIndex == selectedIndex) {
                    leftEdge.snapTo(newLeft)
                    rightEdge.snapTo(newRight)
                    blobHeightScale.snapTo(1f)
                    return@LaunchedEffect
                }

                animationTargetIndex = selectedIndex
                val currentCenter = (leftEdge.value + rightEdge.value) / 2f
                val movingRight = newCenter >= currentCenter
                val leadingEdge = if (movingRight) rightEdge else leftEdge
                val trailingEdge = if (movingRight) leftEdge else rightEdge
                val leadingTarget = if (movingRight) newRight else newLeft
                val trailingTarget = if (movingRight) newLeft else newRight

                blobHeightScale.snapTo(0.82f)
                coroutineScope {
                    launch {
                        leadingEdge.animateTo(
                            targetValue = leadingTarget,
                            animationSpec = spring(
                                dampingRatio = 0.82f,
                                stiffness = 1_200f
                            )
                        )
                    }
                    launch {
                        delay(120)
                        trailingEdge.animateTo(
                            targetValue = trailingTarget,
                            animationSpec = spring(
                                dampingRatio = 0.62f,
                                stiffness = 460f
                            )
                        )
                    }
                    launch {
                        delay(120)
                        blobHeightScale.animateTo(
                            targetValue = 1.08f,
                            animationSpec = spring(
                                dampingRatio = 0.56f,
                                stiffness = 520f
                            )
                        )
                    }
                    launch {
                        delay(320)
                        blobHeightScale.animateTo(
                            targetValue = 1f,
                            animationSpec = spring(
                                dampingRatio = 0.9f,
                                stiffness = 1_000f
                            )
                        )
                    }
                }
            }

            val animatedLeft = leftEdge.value
            val animatedRight = rightEdge.value
            val animatedHeight = blobHeightScale.value
            val colors = MaterialTheme.colorScheme
            val barHeightPx = with(density) { 48.dp.toPx() }
            val glowWidthPx = with(density) { 9.dp.toPx() }

            Canvas(modifier = Modifier.fillMaxSize()) {
                val rawLeft = min(animatedLeft, animatedRight) * size.width
                val rawRight = max(animatedLeft, animatedRight) * size.width
                val span = max(rawRight - rawLeft, pillWidthPx).coerceAtMost(size.width)
                val centerX = ((rawLeft + rawRight) / 2f).coerceIn(span / 2f, size.width - span / 2f)
                val left = centerX - span / 2f
                val right = centerX + span / 2f
                val stretch = ((span - pillWidthPx) / max(cellWidthPx * 1.35f, 1f))
                    .coerceIn(0f, 1f)
                val height = barHeightPx * animatedHeight.coerceIn(0.72f, 1.12f)
                val pinch = stretch * 0.74f
                val path = liquidCapsulePath(
                    left = left,
                    right = right,
                    centerY = size.height / 2f,
                    height = height,
                    pinch = pinch
                )

                drawPath(
                    path = path,
                    color = colors.primary.copy(alpha = 0.10f),
                    style = Stroke(width = glowWidthPx * 2.1f)
                )
                drawPath(
                    path = path,
                    color = colors.primary.copy(alpha = 0.13f),
                    style = Stroke(width = glowWidthPx)
                )
                drawPath(path = path, color = colors.primaryContainer)
                drawPath(
                    path = path,
                    color = colors.onPrimaryContainer.copy(alpha = 0.10f),
                    style = Stroke(width = with(density) { 1.dp.toPx() })
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .selectableGroup(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                items.forEachIndexed { index, item ->
                    key(item.route) {
                        val isSelected = index == selectedIndex
                        val label = stringResource(item.labelResId)
                        val measuredLabelWidth = textMeasurer.measure(
                            text = AnnotatedString(label),
                            style = textStyle
                        ).size.width.toFloat()
                        val itemPreferredWidth = max(
                            with(density) { 56.dp.toPx() },
                            measuredLabelWidth + horizontalInsetPx
                        )
                        val itemEdgeLimit = min(
                            (index + 0.5f) / itemCount,
                            1f - (index + 0.5f) / itemCount
                        ) * 2f * widthPx
                        val itemPillWidthPx = min(
                            itemPreferredWidth,
                            min(widthPx, min(cellWidthPx * 1.58f, itemEdgeLimit))
                        ).coerceAtLeast(min(cellWidthPx * 0.82f, widthPx))
                        val itemPillWidth = with(density) { itemPillWidthPx.toDp() }
                        val animatedContentWidth by animateFloatAsState(
                            targetValue = if (isSelected) itemPillWidth.value
                            else equalItemContentWidth.value,
                            animationSpec = spring(
                                dampingRatio = 0.78f,
                                stiffness = 520f
                            ),
                            label = "navigation-content-width"
                        )
                        val iconScale by animateFloatAsState(
                            targetValue = if (isSelected) 1.08f else 1f,
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioNoBouncy,
                                stiffness = Spring.StiffnessMedium
                            ),
                            label = "navigation-icon-scale"
                        )
                        val labelColor = if (isSelected) {
                            colors.onPrimaryContainer
                        } else {
                            colors.onSurfaceVariant.copy(alpha = 0.84f)
                        }

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .widthIn(min = 48.dp)
                                .fillMaxHeight()
                                .heightIn(min = 48.dp)
                                .semantics(mergeDescendants = true) {
                                    contentDescription = label
                                }
                                .selectable(
                                    selected = isSelected,
                                    role = Role.Tab,
                                    onClick = {
                                        if (!isSelected) {
                                            hapticFeedback.performHapticFeedback(
                                                HapticFeedbackType.TextHandleMove
                                            )
                                            onItemClick(item)
                                        }
                                    }
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                modifier = Modifier
                                    .requiredWidth(animatedContentWidth.dp)
                                    .fillMaxHeight()
                                    .padding(vertical = 10.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Crossfade(
                                    targetState = isSelected,
                                    animationSpec = tween(durationMillis = 150),
                                    label = "navigation-icon-crossfade"
                                ) { active ->
                                    Icon(
                                        imageVector = if (active) item.selectedIcon else item.unselectedIcon,
                                        contentDescription = null,
                                        tint = if (active) colors.onPrimaryContainer
                                        else colors.onSurfaceVariant.copy(alpha = 0.84f),
                                        modifier = Modifier
                                            .padding(top = if (active) 1.dp else 0.dp)
                                            .graphicsLayer {
                                                scaleX = iconScale
                                                scaleY = iconScale
                                            }
                                    )
                                }

                                AnimatedVisibility(
                                    visible = isSelected,
                                    enter = fadeIn(animationSpec = tween(150)) +
                                        expandVertically(
                                            expandFrom = Alignment.Top,
                                            animationSpec = tween(180)
                                        ),
                                    exit = fadeOut(animationSpec = tween(110)) +
                                        shrinkVertically(
                                            shrinkTowards = Alignment.Top,
                                            animationSpec = tween(130)
                                        )
                                ) {
                                    Text(
                                        text = label,
                                        color = labelColor,
                                        style = textStyle,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier
                                            .padding(top = 2.dp)
                                            .widthIn(max = maxLabelWidth)
                                            .clearAndSetSemantics {}
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun liquidCapsulePath(
    left: Float,
    right: Float,
    centerY: Float,
    height: Float,
    pinch: Float
): Path {
    val width = (right - left).coerceAtLeast(1f)
    val halfHeight = height / 2f
    val radius = min(halfHeight, width / 2f)
    val centerX = (left + right) / 2f
    val top = centerY - halfHeight
    val bottom = centerY + halfHeight
    val neckOffset = halfHeight * pinch.coerceIn(0f, 0.78f)
    val neckTop = top + neckOffset
    val neckBottom = bottom - neckOffset
    val taper = min(width * 0.25f, halfHeight * 2.2f)

    return Path().apply {
        moveTo(left + radius, top)
        cubicTo(left + radius * 0.35f, top, left, top + radius * 0.3f, left, centerY)
        cubicTo(left, bottom - radius * 0.3f, left + radius * 0.35f, bottom, left + radius, bottom)
        cubicTo(
            left + radius + taper * 0.3f,
            bottom,
            centerX - taper,
            neckBottom,
            centerX,
            neckBottom
        )
        cubicTo(
            centerX + taper,
            neckBottom,
            right - radius - taper * 0.3f,
            bottom,
            right - radius,
            bottom
        )
        cubicTo(right - radius * 0.35f, bottom, right, bottom - radius * 0.3f, right, centerY)
        cubicTo(right, top + radius * 0.3f, right - radius * 0.35f, top, right - radius, top)
        cubicTo(
            right - radius - taper * 0.3f,
            top,
            centerX + taper,
            neckTop,
            centerX,
            neckTop
        )
        cubicTo(
            centerX - taper,
            neckTop,
            left + radius + taper * 0.3f,
            top,
            left + radius,
            top
        )
        close()
    }
}

private fun Screen.toBottomBarItem() = GebetaBottomBarItem(
    route = route,
    labelResId = labelResId,
    selectedIcon = selectedIcon,
    unselectedIcon = unselectedIcon
)

@Composable
private fun BottomBarPreview(themeMode: String, cryptoVisible: Boolean) {
    val previewScreens = buildList {
        add(Screen.Home)
        add(Screen.Transactions)
        if (cryptoVisible) add(Screen.CryptoBalances)
        add(Screen.PropFirm)
        add(Screen.Settings)
    }
    GebetaBirrTheme(themeMode = themeMode) {
        androidx.compose.material3.Surface(
            color = MaterialTheme.colorScheme.background
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp)
            ) {
                androidx.compose.material3.Surface(
                    shape = androidx.compose.foundation.shape.RoundedCornerShape(26.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                    shadowElevation = 8.dp
                ) {
                    GebetaLiquidBottomBar(
                        items = previewScreens.map(Screen::toBottomBarItem),
                        selectedRoute = Screen.Transactions.route,
                        onItemClick = {}
                    )
                }
            }
        }
    }
}

@Preview(name = "Light with Crypto", showBackground = true, widthDp = 380, heightDp = 116)
@Composable
private fun GebetaLiquidBottomBarLightCryptoPreview() {
    BottomBarPreview(themeMode = "light", cryptoVisible = true)
}

@Preview(name = "Dark with Crypto", showBackground = true, widthDp = 380, heightDp = 116)
@Composable
private fun GebetaLiquidBottomBarDarkCryptoPreview() {
    BottomBarPreview(themeMode = "dark", cryptoVisible = true)
}

@Preview(name = "Light without Crypto", showBackground = true, widthDp = 380, heightDp = 116)
@Composable
private fun GebetaLiquidBottomBarLightNoCryptoPreview() {
    BottomBarPreview(themeMode = "light", cryptoVisible = false)
}

@Preview(name = "Dark without Crypto", showBackground = true, widthDp = 380, heightDp = 116)
@Composable
private fun GebetaLiquidBottomBarDarkNoCryptoPreview() {
    BottomBarPreview(themeMode = "dark", cryptoVisible = false)
}
