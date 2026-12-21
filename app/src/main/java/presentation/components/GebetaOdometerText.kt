package com.gebetabirr.ethiopia.presentation.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.gebetabirr.ethiopia.R
import com.gebetabirr.ethiopia.presentation.theme.GebetaBirrTheme

/** Direction used by the rolling digit slots. */
enum class OdometerDirection {
    INCREASING,
    DECREASING
}

/**
 * Displays a formatted number as individually rolling, tabular digit slots.
 *
 * Punctuation and currency characters remain static. When hidden, the digit subtree is removed
 * immediately and only the masked placeholder is faded in, so an outgoing animation can never
 * expose the previous balance. [numericValue] and [previousNumericValue] make the roll direction
 * reliable even when the formatted string contains localized currency text.
 */
@Composable
fun GebetaOdometerText(
    formattedValue: String,
    isHidden: Boolean,
    hiddenPlaceholder: String,
    style: TextStyle,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    numericValue: Double? = null,
    previousNumericValue: Double? = null,
    directionHint: OdometerDirection? = null
) {
    val onSurface = MaterialTheme.colorScheme.onSurface
    val resolvedColor = when {
        color != Color.Unspecified -> color
        style.color != Color.Unspecified -> style.color
        else -> onSurface
    }
    val fontFeatures = style.fontFeatureSettings
        ?.takeIf { it.isNotBlank() }
        ?.let { "$it, tnum" }
        ?: "tnum"
    val tabularStyle = style.copy(
        color = resolvedColor,
        fontFeatureSettings = fontFeatures
    )

    val lastVisibleNumericValue = remember { NumericValueMemory() }
    val currentNumericValue = if (isHidden) {
        null
    } else {
        numericValue?.takeIf { it.isFinite() } ?: parseFormattedNumber(formattedValue)
    }
    val priorValue = previousNumericValue?.takeIf { it.isFinite() } ?: lastVisibleNumericValue.value
    val direction = directionHint ?: when {
        currentNumericValue != null && priorValue != null && currentNumericValue < priorValue ->
            OdometerDirection.DECREASING
        else -> OdometerDirection.INCREASING
    }

    SideEffect {
        if (!isHidden && currentNumericValue != null) {
            lastVisibleNumericValue.value = currentNumericValue
        }
    }

    val placeholderAlpha by animateFloatAsState(
        targetValue = if (isHidden) 1f else 0f,
        animationSpec = tween(durationMillis = 160, easing = FastOutSlowInEasing),
        label = "odometer-hidden-placeholder"
    )

    Row(
        modifier = modifier.clearAndSetSemantics {
            contentDescription = if (isHidden) hiddenPlaceholder else formattedValue
        },
        verticalAlignment = Alignment.Bottom
    ) {
        if (isHidden) {
            Text(
                text = hiddenPlaceholder,
                style = tabularStyle,
                color = resolvedColor,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Clip,
                modifier = Modifier.graphicsLayer { alpha = placeholderAlpha }
            )
        } else {
            formattedValue.forEachIndexed { index, character ->
                if (character.isDigit()) {
                    Box(modifier = Modifier.clipToBounds()) {
                        AnimatedContent(
                            targetState = character,
                            transitionSpec = {
                                val rollsUp = direction == OdometerDirection.INCREASING
                                (
                                    slideInVertically(
                                        animationSpec = spring(
                                            dampingRatio = 0.84f,
                                            stiffness = 520f
                                        ),
                                        initialOffsetY = { height ->
                                            if (rollsUp) height else -height
                                        }
                                    ) + fadeIn(
                                        animationSpec = tween(
                                            durationMillis = 125,
                                            easing = FastOutSlowInEasing
                                        )
                                    )
                                ) togetherWith (
                                    slideOutVertically(
                                        animationSpec = spring(
                                            dampingRatio = 0.84f,
                                            stiffness = 520f
                                        ),
                                        targetOffsetY = { height ->
                                            if (rollsUp) -height else height
                                        }
                                    ) + fadeOut(
                                        animationSpec = tween(
                                            durationMillis = 105,
                                            easing = FastOutSlowInEasing
                                        )
                                    )
                                )
                            },
                            contentAlignment = Alignment.BottomCenter,
                            label = "odometer-digit-$index"
                        ) { digit ->
                            OdometerCharacter(
                                character = digit,
                                style = tabularStyle,
                                color = resolvedColor
                            )
                        }
                    }
                } else {
                    OdometerCharacter(
                        character = character,
                        style = tabularStyle,
                        color = resolvedColor
                    )
                }
            }
        }
    }
}

@Composable
private fun OdometerCharacter(
    character: Char,
    style: TextStyle,
    color: Color
) {
    Text(
        text = character.toString(),
        style = style,
        color = color,
        maxLines = 1,
        softWrap = false,
        overflow = TextOverflow.Clip
    )
}

private class NumericValueMemory(var value: Double? = null)

/** Parses common US-style formatted amounts; callers can pass [numericValue] for other locales. */
private fun parseFormattedNumber(value: String): Double? {
    val normalized = buildString {
        var decimalSeen = false
        var signAllowed = true
        value.forEach { character ->
            when {
                character.isDigit() -> {
                    append(Character.digit(character, 10))
                    signAllowed = false
                }
                signAllowed && (character == '-' || character == '−') -> {
                    append('-')
                    signAllowed = false
                }
                character == '.' && !decimalSeen -> {
                    append('.')
                    decimalSeen = true
                    signAllowed = false
                }
            }
        }
    }
    return normalized.takeIf { valuePart -> valuePart.any { it.isDigit() } }?.toDoubleOrNull()
}

@Composable
private fun OdometerPreview(
    themeMode: String,
    formattedValue: String,
    numericValue: Double,
    previousNumericValue: Double?,
    isHidden: Boolean
) {
    GebetaBirrTheme(themeMode = themeMode) {
        Surface(
            modifier = Modifier
                .wrapContentSize()
                .padding(16.dp),
            color = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(18.dp)
        ) {
            Box(modifier = Modifier.padding(20.dp)) {
                GebetaOdometerText(
                    formattedValue = formattedValue,
                    isHidden = isHidden,
                    hiddenPlaceholder = stringResource(R.string.balance_hidden_placeholder),
                    style = MaterialTheme.typography.headlineMedium.copy(
                        fontWeight = FontWeight.Bold
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                    numericValue = numericValue,
                    previousNumericValue = previousNumericValue
                )
            }
        }
    }
}

@Preview(name = "Light · balance increase", showBackground = true)
@Composable
private fun GebetaOdometerLightIncreasePreview() {
    OdometerPreview(
        themeMode = "light",
        formattedValue = "ETB 12,450.00",
        numericValue = 12450.0,
        previousNumericValue = 11990.0,
        isHidden = false
    )
}

@Preview(name = "Light · balance decrease", showBackground = true)
@Composable
private fun GebetaOdometerLightDecreasePreview() {
    OdometerPreview(
        themeMode = "light",
        formattedValue = "ETB 11,875.50",
        numericValue = 11875.5,
        previousNumericValue = 12450.0,
        isHidden = false
    )
}

@Preview(name = "Light · hidden balance", showBackground = true)
@Composable
private fun GebetaOdometerLightHiddenPreview() {
    OdometerPreview(
        themeMode = "light",
        formattedValue = "ETB 12,450.00",
        numericValue = 12450.0,
        previousNumericValue = 11990.0,
        isHidden = true
    )
}

@Preview(name = "Dark · balance increase", showBackground = true)
@Composable
private fun GebetaOdometerDarkIncreasePreview() {
    OdometerPreview(
        themeMode = "dark",
        formattedValue = "ETB 12,450.00",
        numericValue = 12450.0,
        previousNumericValue = 11990.0,
        isHidden = false
    )
}

@Preview(name = "Dark · balance decrease", showBackground = true)
@Composable
private fun GebetaOdometerDarkDecreasePreview() {
    OdometerPreview(
        themeMode = "dark",
        formattedValue = "ETB 11,875.50",
        numericValue = 11875.5,
        previousNumericValue = 12450.0,
        isHidden = false
    )
}

@Preview(name = "Dark · hidden balance", showBackground = true)
@Composable
private fun GebetaOdometerDarkHiddenPreview() {
    OdometerPreview(
        themeMode = "dark",
        formattedValue = "ETB 12,450.00",
        numericValue = 12450.0,
        previousNumericValue = 11990.0,
        isHidden = true
    )
}
