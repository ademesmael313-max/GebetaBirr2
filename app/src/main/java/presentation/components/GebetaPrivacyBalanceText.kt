package com.gebetabirr.ethiopia.presentation.components

import android.os.Build
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.gebetabirr.ethiopia.R
import com.gebetabirr.ethiopia.presentation.theme.GebetaBirrTheme
import com.gebetabirr.ethiopia.presentation.theme.fastSpatial
import com.gebetabirr.ethiopia.presentation.theme.isGebetaMotionEnabled
import com.gebetabirr.ethiopia.presentation.theme.slowEffects
import com.gebetabirr.ethiopia.util.CurrencyUtils
import kotlinx.coroutines.delay

private const val StaggerDelayMillis = 36L
private const val MaxStaggerIndex = 20
private val CurtainMaskShape = RoundedCornerShape(9.dp)

/**
 * Privacy-first balance value with a frosted curtain and directional shimmer on hide/show.
 * The numeric subtree is removed as soon as [isHidden] becomes true; only the localized mask is
 * composed while hidden, including during staggered transitions.
 */
@Composable
fun GebetaPrivacyBalanceText(
    text: String,
    isHidden: Boolean,
    hiddenPlaceholder: String,
    style: TextStyle,
    color: Color = Color.Unspecified,
    staggerIndex: Int = 0,
    modifier: Modifier = Modifier
) {
    val resolvedColor = when {
        color != Color.Unspecified -> color
        style.color != Color.Unspecified -> style.color
        else -> MaterialTheme.colorScheme.onSurface
    }
    val resolvedStyle = style.copy(color = resolvedColor)

    PrivacyBalanceCurtainFrame(
        text = text,
        isHidden = isHidden,
        hiddenPlaceholder = hiddenPlaceholder,
        style = resolvedStyle,
        color = resolvedColor,
        staggerIndex = staggerIndex,
        modifier = modifier,
        measureAsSeparateCharacters = false
    ) { contentModifier ->
        Text(
            text = text,
            modifier = contentModifier,
            style = resolvedStyle,
            color = resolvedColor,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Clip
        )
    }
}

/** Shared privacy frame used by the rolling-number variant to retain its digit animation. */
@Composable
internal fun PrivacyBalanceCurtainFrame(
    text: String,
    isHidden: Boolean,
    hiddenPlaceholder: String,
    style: TextStyle,
    color: Color,
    staggerIndex: Int,
    modifier: Modifier,
    measureAsSeparateCharacters: Boolean,
    previewSweepProgress: Float? = null,
    revealedContent: @Composable (Modifier) -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    val hiddenDescription = stringResource(R.string.balance_hidden_accessibility)
    val textMeasurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current
    val measuredSizes = remember(
        textMeasurer,
        text,
        hiddenPlaceholder,
        style,
        layoutDirection,
        measureAsSeparateCharacters
    ) {
        val valueSize = if (measureAsSeparateCharacters) {
            text.measureSegmentedWidth(textMeasurer, style, layoutDirection)
        } else {
            textMeasurer.measureSingleLine(text, style, layoutDirection)
        }
        val placeholderSize = textMeasurer.measureSingleLine(
            hiddenPlaceholder,
            style,
            layoutDirection
        )
        IntSize(
            width = maxOf(valueSize.width, placeholderSize.width),
            height = maxOf(valueSize.height, placeholderSize.height)
        )
    }
    val minWidth = with(density) { measuredSizes.width.toDp() }
    val minHeight = with(density) { measuredSizes.height.toDp() }
    val staggerDelay = staggerIndex.coerceIn(0, MaxStaggerIndex) * StaggerDelayMillis
    val motionEnabled = isGebetaMotionEnabled()
    val sweepSpatialSpec = fastSpatial<Float>()

    val privacyProgress by animateFloatAsState(
        targetValue = if (isHidden) 1f else 0f,
        animationSpec = slowEffects(delayMillis = staggerDelay.toInt()),
        label = "privacy-curtain-crossfade"
    )
    val blurRadius = 12.dp * privacyProgress
    val supportsRenderEffect = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

    val sweepProgress = remember { Animatable(0f) }
    var hasObservedInitialState by remember { mutableStateOf(false) }
    var previousHiddenState by remember { mutableStateOf(isHidden) }
    var isSweepRunning by remember { mutableStateOf(false) }
    var sweepHiding by remember { mutableStateOf(false) }
    LaunchedEffect(isHidden, staggerDelay, motionEnabled) {
        if (!hasObservedInitialState) {
            hasObservedInitialState = true
            previousHiddenState = isHidden
            return@LaunchedEffect
        }
        if (previousHiddenState == isHidden) return@LaunchedEffect

        previousHiddenState = isHidden
        sweepHiding = isHidden
        isSweepRunning = false
        sweepProgress.snapTo(0f)
        if (!motionEnabled) {
            sweepProgress.snapTo(1f)
            return@LaunchedEffect
        }
        delay(staggerDelay)
        isSweepRunning = true
        try {
            sweepProgress.animateTo(
                targetValue = 1f,
                animationSpec = sweepSpatialSpec
            )
        } finally {
            isSweepRunning = false
        }
    }

    val curtainModifier = modifier
        .defaultMinSize(minWidth = minWidth, minHeight = minHeight)
        .clip(CurtainMaskShape)
        .drawWithContent {
            drawContent()
            val sweepAmount = previewSweepProgress ?: sweepProgress.value
            if ((isSweepRunning || previewSweepProgress != null) && size.width > 0f) {
                val bandWidth = (size.width * 0.42f).coerceAtLeast(22.dp.toPx())
                val directionProgress = if (sweepHiding || (previewSweepProgress != null && isHidden)) {
                    sweepAmount
                } else {
                    1f - sweepAmount
                }
                val centerX = -bandWidth + directionProgress * (size.width + bandWidth * 2f)
                val bandColor = scheme.inverseSurface
                val bandBrush = Brush.linearGradient(
                    colorStops = arrayOf(
                        0f to Color.Transparent,
                        0.34f to bandColor.copy(alpha = 0.035f),
                        0.5f to bandColor.copy(alpha = 0.22f),
                        0.66f to bandColor.copy(alpha = 0.045f),
                        1f to Color.Transparent
                    ),
                    start = Offset(centerX - bandWidth / 2f, size.height),
                    end = Offset(centerX + bandWidth / 2f, 0f),
                    tileMode = TileMode.Clamp
                )
                drawRoundRect(
                    brush = bandBrush,
                    topLeft = Offset.Zero,
                    size = Size(size.width, size.height),
                    cornerRadius = CornerRadius(9.dp.toPx(), 9.dp.toPx())
                )
            }
        }
        .clearAndSetSemantics {
            contentDescription = if (isHidden) hiddenDescription else text
        }

    Box(
        modifier = curtainModifier,
        contentAlignment = Alignment.CenterStart
    ) {
        if (privacyProgress > 0f) {
            val frostedAlpha = if (supportsRenderEffect) 0.44f else 0.56f
            val blurModifier = if (supportsRenderEffect) Modifier.blur(blurRadius) else Modifier
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .graphicsLayer { alpha = privacyProgress }
                    .then(blurModifier)
                    .background(
                        color = scheme.surfaceVariant.copy(alpha = frostedAlpha),
                        shape = CurtainMaskShape
                    )
            )
        }

        if (isHidden || privacyProgress > 0f) {
            Text(
                text = hiddenPlaceholder,
                modifier = Modifier.graphicsLayer {
                    alpha = if (isHidden) 1f else privacyProgress
                },
                style = style,
                color = color,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Clip
            )
        }

        if (!isHidden) {
            val revealModifier = Modifier
                .graphicsLayer { alpha = 1f - privacyProgress }
                .then(if (supportsRenderEffect) Modifier.blur(blurRadius) else Modifier)
            revealedContent(revealModifier)
        }
    }
}

private fun TextMeasurer.measureSingleLine(
    value: String,
    style: TextStyle,
    layoutDirection: LayoutDirection
): IntSize = measure(
    text = AnnotatedString(value),
    style = style,
    overflow = TextOverflow.Clip,
    softWrap = false,
    maxLines = 1,
    layoutDirection = layoutDirection
).size

private fun String.measureSegmentedWidth(
    textMeasurer: TextMeasurer,
    style: TextStyle,
    layoutDirection: LayoutDirection
): IntSize {
    var width = 0
    var height = 0
    forEach { character ->
        val size = textMeasurer.measureSingleLine(character.toString(), style, layoutDirection)
        width += size.width
        height = maxOf(height, size.height)
    }
    return IntSize(width = width, height = height)
}

@Composable
private fun PrivacyBalancePreview(
    themeMode: String,
    isHidden: Boolean,
    sweepProgress: Float? = null
) {
    GebetaBirrTheme(themeMode = themeMode) {
        val sampleText = "${stringResource(R.string.currency_etb_code)} ${CurrencyUtils.formatAmount(12_450.0)}"
        val sampleStyle = MaterialTheme.typography.headlineMedium
            .copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
        val sampleColor = MaterialTheme.colorScheme.onSurface
        Surface(color = MaterialTheme.colorScheme.background) {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(18.dp)
            ) {
                Box(
                    modifier = Modifier
                        .defaultMinSize(minHeight = 84.dp)
                        .background(MaterialTheme.colorScheme.surface)
                        .padding(20.dp)
                ) {
                    if (sweepProgress == null) {
                        GebetaPrivacyBalanceText(
                            text = sampleText,
                            isHidden = isHidden,
                            hiddenPlaceholder = stringResource(R.string.balance_hidden_placeholder),
                            style = sampleStyle,
                            color = sampleColor
                        )
                    } else {
                        PrivacyBalanceCurtainFrame(
                            text = sampleText,
                            isHidden = isHidden,
                            hiddenPlaceholder = stringResource(R.string.balance_hidden_placeholder),
                            style = sampleStyle,
                            color = sampleColor,
                            staggerIndex = 0,
                            modifier = Modifier,
                            measureAsSeparateCharacters = false,
                            previewSweepProgress = sweepProgress
                        ) { contentModifier ->
                            Text(
                                text = sampleText,
                                modifier = contentModifier,
                                style = sampleStyle,
                                color = sampleColor,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Clip
                            )
                        }
                    }
                }
            }
        }
    }
}

@Preview(name = "Revealed balance · Light", showBackground = true)
@Composable
private fun PrivacyBalanceRevealedLightPreview() {
    PrivacyBalancePreview(themeMode = "light", isHidden = false)
}

@Preview(name = "Curtain mid-sweep · Light", showBackground = true)
@Composable
private fun PrivacyBalanceSweepLightPreview() {
    PrivacyBalancePreview(themeMode = "light", isHidden = true, sweepProgress = 0.5f)
}

@Preview(name = "Hidden balance · Light", showBackground = true)
@Composable
private fun PrivacyBalanceHiddenLightPreview() {
    PrivacyBalancePreview(themeMode = "light", isHidden = true)
}

@Preview(name = "Revealed balance · Dark", showBackground = true)
@Composable
private fun PrivacyBalanceRevealedDarkPreview() {
    PrivacyBalancePreview(themeMode = "dark", isHidden = false)
}

@Preview(name = "Curtain mid-sweep · Dark", showBackground = true)
@Composable
private fun PrivacyBalanceSweepDarkPreview() {
    PrivacyBalancePreview(themeMode = "dark", isHidden = true, sweepProgress = 0.5f)
}

@Preview(name = "Hidden balance · Dark", showBackground = true)
@Composable
private fun PrivacyBalanceHiddenDarkPreview() {
    PrivacyBalancePreview(themeMode = "dark", isHidden = true)
}
