package com.gebetabirr.ethiopia.presentation.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.gebetabirr.ethiopia.R
import com.gebetabirr.ethiopia.presentation.theme.GebetaBirrTheme
import com.gebetabirr.ethiopia.presentation.theme.LocalGebetaMotionScheme
import com.gebetabirr.ethiopia.presentation.theme.fastEffects
import com.gebetabirr.ethiopia.presentation.theme.fastSpatial
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

private const val MaximumScrambleDurationMillis = 280
private const val ScrambleFrameMillis = 16
private const val ScrambleGlyphs = "0123456789ABCDEF"
private const val HideScrambleGlyphs = "ABCDEF"
private const val CipherWidthGlyphs = "0123456789ABCDEF•"
private const val VaultDot = '•'
private val LockBadgeSize = 18.dp
private val LockIconSize = 11.dp

/**
 * Privacy-first balance with a short left-to-right cipher transition.
 *
 * Hiding replaces all numeric glyphs in its first frame and locks them into vault dots. During
 * reveal, the localized hidden description remains in semantics until every digit has locked, so
 * TalkBack never reads a partial value.
 * Pass [onVisibilityToggle] only when this value should also act as a local privacy control; the
 * shared dashboard switch remains the normal global control.
 */
@Composable
fun GebetaCipherBalance(
    formattedValue: String,
    isHidden: Boolean,
    hiddenPlaceholder: String,
    style: TextStyle,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    staggerIndex: Int = 0,
    hapticOnLock: Boolean = true,
    onVisibilityToggle: ((Boolean) -> Unit)? = null
) {
    CipherBalanceContent(
        formattedValue = formattedValue,
        isHidden = isHidden,
        hiddenPlaceholder = hiddenPlaceholder,
        style = style,
        modifier = modifier,
        color = color,
        staggerIndex = staggerIndex,
        hapticOnLock = hapticOnLock,
        onVisibilityToggle = onVisibilityToggle,
        previewProgress = null
    )
}

@Composable
private fun CipherBalanceContent(
    formattedValue: String,
    isHidden: Boolean,
    hiddenPlaceholder: String,
    style: TextStyle,
    modifier: Modifier,
    color: Color,
    staggerIndex: Int,
    hapticOnLock: Boolean,
    onVisibilityToggle: ((Boolean) -> Unit)?,
    previewProgress: Float?
) {
    val scheme = MaterialTheme.colorScheme
    val motion = LocalGebetaMotionScheme.current
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current
    val textMeasurer = androidx.compose.ui.text.rememberTextMeasurer()
    val hiddenDescription = stringResource(R.string.balance_hidden_accessibility)
    val visibleDescription = stringResource(
        R.string.balance_visible_accessibility,
        formattedValue
    )
    val hiddenState = stringResource(R.string.balance_hidden_state)
    val visibleState = stringResource(R.string.balance_visible_state)
    val toggleLabel = stringResource(
        if (isHidden) R.string.show_balances else R.string.hide_balances
    )
    val resolvedColor = when {
        color != Color.Unspecified -> color
        style.color != Color.Unspecified -> style.color
        else -> scheme.onSurface
    }
    val cipherAccent = if (
        resolvedColor == Color.White && scheme.primary.luminance() < 0.35f
    ) {
        scheme.primaryContainer
    } else {
        scheme.primary
    }
    val tabularStyle = style.copy(
        color = resolvedColor,
        fontFeatureSettings = style.fontFeatureSettings
            ?.takeIf { it.isNotBlank() }
            ?.let { "$it, tnum" }
            ?: "tnum"
    )

    val dimensions = remember(
        textMeasurer,
        formattedValue,
        hiddenPlaceholder,
        tabularStyle,
        layoutDirection,
        density
    ) {
        val measuredValue = textMeasurer.measure(
            text = AnnotatedString(formattedValue),
            style = tabularStyle,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Clip,
            layoutDirection = layoutDirection
        ).size
        val measuredHidden = textMeasurer.measure(
            text = AnnotatedString(hiddenPlaceholder),
            style = tabularStyle,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Clip,
            layoutDirection = layoutDirection
        ).size
        val widestCipherGlyph = CipherWidthGlyphs.maxOf { glyph ->
            textMeasurer.measure(
                text = AnnotatedString(glyph.toString()),
                style = tabularStyle,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Clip,
                layoutDirection = layoutDirection
            ).size.width
        }
        val stableCipherWidth = formattedValue.sumOf { character ->
            if (character.isDigit()) {
                widestCipherGlyph
            } else {
                textMeasurer.measure(
                    text = AnnotatedString(character.toString()),
                    style = tabularStyle,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Clip,
                    layoutDirection = layoutDirection
                ).size.width
            }
        }
        val lockWidth = with(density) {
            (LockBadgeSize.toPx() + 4.dp.toPx()).roundToInt()
        }
        val lockHeight = with(density) { LockBadgeSize.toPx().roundToInt() }
        CipherBalanceDimensions(
            widthPx = maxOf(
                stableCipherWidth,
                measuredValue.width,
                measuredHidden.width + lockWidth
            ),
            heightPx = maxOf(measuredValue.height, measuredHidden.height, lockHeight),
            cipherGlyphWidthPx = widestCipherGlyph
        )
    }
    val minWidth = with(density) { dimensions.widthPx.toDp() }
    val minHeight = with(density) { dimensions.heightPx.toDp() }

    var lastRequestedHidden by remember { mutableStateOf(isHidden) }
    var revealInProgress by remember { mutableStateOf(false) }
    var hideInProgress by remember { mutableStateOf(false) }
    var elapsedMillis by remember { mutableIntStateOf(0) }
    val lockTimes = remember(formattedValue, staggerIndex) {
        cipherLockTimes(formattedValue, staggerIndex)
    }
    val revealDuration = lockTimes.lastOrNull() ?: 0
    val isJustRevealed = !isHidden && lastRequestedHidden
    val isJustHidden = isHidden && !lastRequestedHidden
    val isRevealing = !isHidden && motion.animationsEnabled &&
        (revealInProgress || isJustRevealed) && revealDuration > 0
    val isHiding = isHidden && motion.animationsEnabled &&
        (hideInProgress || isJustHidden) && revealDuration > 0
    val isScrambling = previewProgress != null || isRevealing || isHiding

    LaunchedEffect(isHidden, motion.systemAnimatorDurationScale) {
        suspend fun animateToLock() {
            while (elapsedMillis < revealDuration) {
                val frameStep = min(ScrambleFrameMillis, revealDuration - elapsedMillis)
                val scaledFrameMillis = (frameStep * motion.systemAnimatorDurationScale)
                    .roundToInt()
                    .coerceAtLeast(1)
                delay(scaledFrameMillis.toLong())
                elapsedMillis += frameStep
            }
            revealInProgress = false
            hideInProgress = false
            if (hapticOnLock) {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            }
        }

        if (lastRequestedHidden == isHidden) {
            if (revealInProgress || hideInProgress) {
                if (!motion.animationsEnabled) {
                    elapsedMillis = revealDuration
                    revealInProgress = false
                    hideInProgress = false
                    if (hapticOnLock) {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                } else {
                    animateToLock()
                }
            }
            return@LaunchedEffect
        }

        val wasHidden = lastRequestedHidden
        lastRequestedHidden = isHidden
        if (isHidden) {
            revealInProgress = false
            if (wasHidden || !motion.animationsEnabled || revealDuration == 0) {
                elapsedMillis = 0
                hideInProgress = false
                if (hapticOnLock && !wasHidden && revealDuration > 0) {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                }
            } else {
                // Only seeded hex letters and vault dots are drawn during this hidden transition;
                // the actual numeric characters disappear in the first hidden frame.
                elapsedMillis = 0
                hideInProgress = true
                animateToLock()
            }
            return@LaunchedEffect
        }

        hideInProgress = false
        if (!wasHidden) return@LaunchedEffect
        if (!motion.animationsEnabled || revealDuration == 0) {
            elapsedMillis = revealDuration
            revealInProgress = false
            if (hapticOnLock && revealDuration > 0) {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            }
            return@LaunchedEffect
        }

        revealInProgress = true
        elapsedMillis = 0
        animateToLock()
    }

    val scanlineAlpha by animateFloatAsState(
        targetValue = if (isScrambling) 1f else 0f,
        animationSpec = fastEffects(),
        label = "cipher-scanline-alpha"
    )
    val lockScale by animateFloatAsState(
        targetValue = if (isHidden) 1f else 0f,
        animationSpec = fastSpatial(),
        label = "cipher-lock-scale"
    )
    val revealProgress = when {
        previewProgress != null -> previewProgress.coerceIn(0f, 1f)
        revealDuration == 0 -> 1f
        else -> (elapsedMillis.toFloat() / revealDuration).coerceIn(0f, 1f)
    }
    val currentElapsed = if (previewProgress != null) {
        (revealProgress * revealDuration).roundToInt()
    } else {
        elapsedMillis
    }
    val cipherSeed = formattedValue.hashCode() xor (staggerIndex * 0x45d9f3b)
    val interactiveModifier = if (onVisibilityToggle != null) {
        Modifier
            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
            .clickable(
                role = Role.Switch,
                onClickLabel = toggleLabel
            ) { onVisibilityToggle(!isHidden) }
    } else {
        Modifier
    }
    val semanticHidden = isHidden || isScrambling

    Box(
        modifier = modifier
            .then(interactiveModifier)
            .defaultMinSize(minWidth = minWidth, minHeight = minHeight)
            .clipToBounds()
            .drawWithContent {
                drawContent()
                if (scanlineAlpha > 0.001f && size.width > 0f && size.height > 0f) {
                    val y = size.height * (1f - revealProgress)
                    drawLine(
                        color = cipherAccent.copy(alpha = 0.24f * scanlineAlpha),
                        start = Offset(0f, y),
                        end = Offset(size.width, y),
                        strokeWidth = 1.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                    val accentWidth = 2.dp.toPx()
                    repeat(3) { column ->
                        val x = size.width * (0.18f + column * 0.31f)
                        val columnPhase = (revealProgress + column * 0.27f) % 1f
                        val top = size.height * columnPhase
                        val barHeight = (size.height * 0.16f).coerceAtLeast(2.dp.toPx())
                        drawLine(
                            color = cipherAccent.copy(alpha = 0.10f * scanlineAlpha),
                            start = Offset(x, top),
                            end = Offset(x, min(size.height, top + barHeight)),
                            strokeWidth = accentWidth,
                            cap = StrokeCap.Round
                        )
                    }
                }
            }
            .clearAndSetSemantics {
                contentDescription = if (semanticHidden) hiddenDescription else visibleDescription
                liveRegion = LiveRegionMode.Polite
                if (onVisibilityToggle != null) {
                    role = Role.Switch
                    stateDescription = if (semanticHidden) hiddenState else visibleState
                    toggleableState = if (semanticHidden) ToggleableState.On else ToggleableState.Off
                    onClick(label = toggleLabel) {
                        onVisibilityToggle(!isHidden)
                        true
                    }
                }
            },
        contentAlignment = Alignment.CenterStart
    ) {
        if (isHiding) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                var digitIndex = 0
                formattedValue.forEachIndexed { charIndex, character ->
                    if (character.isDigit()) {
                        val lockAt = lockTimes.getOrElse(digitIndex) {
                            MaximumScrambleDurationMillis
                        }
                        val renderedCharacter = hideCipherGlyph(
                            charIndex = charIndex,
                            digitIndex = digitIndex,
                            elapsedMillis = currentElapsed,
                            lockAtMillis = lockAt,
                            seed = cipherSeed
                        )
                        Box(
                            modifier = Modifier.width(with(density) {
                                dimensions.cipherGlyphWidthPx.toDp()
                            }),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = renderedCharacter.toString(),
                                style = tabularStyle,
                                color = if (currentElapsed < lockAt) cipherAccent else resolvedColor,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Clip
                            )
                        }
                        digitIndex++
                    } else {
                        Text(
                            text = character.toString(),
                            style = tabularStyle,
                            color = resolvedColor,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Clip
                        )
                    }
                }
            }
        } else if (isHidden) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = hiddenPlaceholder,
                    style = tabularStyle,
                    color = resolvedColor,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Clip
                )
                Box(
                    modifier = Modifier
                        .padding(start = 4.dp)
                        .size(LockBadgeSize)
                        .graphicsLayer {
                            scaleX = lockScale
                            scaleY = lockScale
                        }
                        .clip(CircleShape)
                        .background(scheme.primaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Lock,
                        contentDescription = null,
                        tint = scheme.onPrimaryContainer,
                        modifier = Modifier.size(LockIconSize)
                    )
                }
            }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                var digitIndex = 0
                formattedValue.forEachIndexed { charIndex, character ->
                    if (character.isDigit()) {
                        val lockAt = lockTimes.getOrElse(digitIndex) { MaximumScrambleDurationMillis }
                        val renderedCharacter = if (isScrambling) {
                            cipherGlyph(
                                finalDigit = character,
                                charIndex = charIndex,
                                digitIndex = digitIndex,
                                elapsedMillis = currentElapsed,
                                lockAtMillis = lockAt,
                                seed = cipherSeed
                            )
                        } else {
                            character
                        }
                        Box(
                            modifier = Modifier.width(with(density) {
                                dimensions.cipherGlyphWidthPx.toDp()
                            }),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = renderedCharacter.toString(),
                                style = tabularStyle,
                                color = if (isScrambling && currentElapsed < lockAt) {
                                    cipherAccent
                                } else {
                                    resolvedColor
                                },
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Clip
                            )
                        }
                        digitIndex++
                    } else {
                        Text(
                            text = character.toString(),
                            style = tabularStyle,
                            color = resolvedColor,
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

private data class CipherBalanceDimensions(
    val widthPx: Int,
    val heightPx: Int,
    val cipherGlyphWidthPx: Int
)

private fun cipherLockTimes(value: String, staggerIndex: Int): List<Int> {
    val digitCount = value.count { it.isDigit() }
    if (digitCount == 0) return emptyList()

    val seed = value.hashCode().toLong() xor (staggerIndex.toLong() * 0x45d9f3bL)
    var accumulatedMillis = 0
    return List(digitCount) { index ->
        val jitter = Math.floorMod(seed + index * 1_103_515_245L, 21L).toInt()
        accumulatedMillis = (accumulatedMillis + 25 + jitter)
            .coerceAtMost(MaximumScrambleDurationMillis)
        accumulatedMillis
    }
}

private fun hideCipherGlyph(
    charIndex: Int,
    digitIndex: Int,
    elapsedMillis: Int,
    lockAtMillis: Int,
    seed: Int
): Char {
    if (elapsedMillis >= lockAtMillis) return VaultDot
    val frame = elapsedMillis / 32
    val mixed = seed.toLong() * 31L + charIndex * 131L + digitIndex * 17L + frame * 43L
    val glyphIndex = Math.floorMod(mixed, HideScrambleGlyphs.length.toLong()).toInt()
    return HideScrambleGlyphs[glyphIndex]
}

private fun cipherGlyph(
    finalDigit: Char,
    charIndex: Int,
    digitIndex: Int,
    elapsedMillis: Int,
    lockAtMillis: Int,
    seed: Int
): Char {
    if (elapsedMillis >= lockAtMillis) return finalDigit
    val frame = elapsedMillis / 32
    val mixed = seed.toLong() * 31L + charIndex * 131L + digitIndex * 17L + frame * 43L
    val glyphIndex = Math.floorMod(mixed, ScrambleGlyphs.length.toLong()).toInt()
    return ScrambleGlyphs[glyphIndex]
}

private enum class CipherPreviewState {
    REVEALED,
    MID_SCRAMBLE,
    HIDDEN
}

@Composable
private fun CipherBalancePreview(
    themeMode: String,
    state: CipherPreviewState
) {
    GebetaBirrTheme(themeMode = themeMode) {
        Surface(color = MaterialTheme.colorScheme.surface) {
            Box(Modifier.padding(20.dp)) {
                CipherBalanceContent(
                    formattedValue = "ETB 12,450.00",
                    isHidden = state == CipherPreviewState.HIDDEN,
                    hiddenPlaceholder = stringResource(R.string.balance_hidden_placeholder),
                    style = MaterialTheme.typography.headlineMedium.copy(
                        fontWeight = FontWeight.Bold
                    ),
                    modifier = Modifier,
                    color = MaterialTheme.colorScheme.onSurface,
                    staggerIndex = 0,
                    hapticOnLock = false,
                    onVisibilityToggle = null,
                    previewProgress = if (state == CipherPreviewState.MID_SCRAMBLE) 0.52f else null
                )
            }
        }
    }
}

@Preview(name = "Light · Revealed", showBackground = true)
@Composable
private fun CipherBalanceLightRevealedPreview() {
    CipherBalancePreview(themeMode = "light", state = CipherPreviewState.REVEALED)
}

@Preview(name = "Light · Mid-scramble", showBackground = true)
@Composable
private fun CipherBalanceLightMidScramblePreview() {
    CipherBalancePreview(themeMode = "light", state = CipherPreviewState.MID_SCRAMBLE)
}

@Preview(name = "Light · Hidden", showBackground = true)
@Composable
private fun CipherBalanceLightHiddenPreview() {
    CipherBalancePreview(themeMode = "light", state = CipherPreviewState.HIDDEN)
}

@Preview(name = "Dark · Revealed", showBackground = true)
@Composable
private fun CipherBalanceDarkRevealedPreview() {
    CipherBalancePreview(themeMode = "dark", state = CipherPreviewState.REVEALED)
}

@Preview(name = "Dark · Mid-scramble", showBackground = true)
@Composable
private fun CipherBalanceDarkMidScramblePreview() {
    CipherBalancePreview(themeMode = "dark", state = CipherPreviewState.MID_SCRAMBLE)
}

@Preview(name = "Dark · Hidden", showBackground = true)
@Composable
private fun CipherBalanceDarkHiddenPreview() {
    CipherBalancePreview(themeMode = "dark", state = CipherPreviewState.HIDDEN)
}
