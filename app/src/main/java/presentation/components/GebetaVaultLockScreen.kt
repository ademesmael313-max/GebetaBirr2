package com.gebetabirr.ethiopia.presentation.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Backspace
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.gebetabirr.ethiopia.R
import com.gebetabirr.ethiopia.presentation.theme.GebetaBirrTheme
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

sealed interface AppLockUiState {
    data class EnteringPin(val digitCount: Int) : AppLockUiState {
        init {
            require(digitCount in 0..4)
        }
    }

    data object IncorrectPin : AppLockUiState
    data object Unlocking : AppLockUiState
}

@Composable
fun GebetaVaultLockScreen(
    uiState: AppLockUiState,
    onDigitClick: (Int) -> Unit,
    onBackspaceClick: () -> Unit,
    onBiometricClick: () -> Unit,
    isBiometricAvailable: Boolean,
    modifier: Modifier = Modifier
) {
    val isIncorrectPin = uiState == AppLockUiState.IncorrectPin
    val isUnlocking = uiState == AppLockUiState.Unlocking
    val inspectionMode = LocalInspectionMode.current
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current
    val shakeOffset = remember { Animatable(0f) }
    val collapseProgress = remember {
        Animatable(if (inspectionMode && isUnlocking) 1f else 0f)
    }

    LaunchedEffect(isIncorrectPin, inspectionMode) {
        if (isIncorrectPin && !inspectionMode) {
            shakeOffset.snapTo(0f)
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            shakeOffset.animateTo(
                targetValue = 0f,
                animationSpec = keyframes {
                    durationMillis = 400
                    10f at 32
                    -10f at 72
                    8f at 112
                    -8f at 152
                    5f at 192
                    -5f at 232
                    0f at 400
                }
            )
        } else {
            shakeOffset.snapTo(0f)
        }
    }

    LaunchedEffect(isUnlocking, inspectionMode) {
        if (inspectionMode) {
            collapseProgress.snapTo(if (isUnlocking) 1f else 0f)
        } else if (isUnlocking) {
            collapseProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 380, easing = FastOutSlowInEasing)
            )
        } else {
            collapseProgress.snapTo(0f)
        }
    }

    val digitCount = when (uiState) {
        is AppLockUiState.EnteringPin -> uiState.digitCount
        AppLockUiState.IncorrectPin,
        AppLockUiState.Unlocking -> 4
    }
    val pinProgressDescription = stringResource(
        R.string.pin_progress_accessibility,
        digitCount
    )
    val statusText = when (uiState) {
        is AppLockUiState.EnteringPin -> stringResource(
            R.string.pin_progress_accessibility,
            uiState.digitCount
        )
        AppLockUiState.IncorrectPin -> stringResource(R.string.incorrect_pin)
        AppLockUiState.Unlocking -> stringResource(R.string.unlocking)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .systemBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer {
                    translationX = with(density) { shakeOffset.value.dp.toPx() }
                },
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = stringResource(R.string.enter_pin),
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground
            )
            Spacer(Modifier.height(8.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(120.dp),
                contentAlignment = Alignment.Center
            ) {
                VaultUnlockSeal(
                    isUnlocking = isUnlocking,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .size(96.dp)
                )
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .semantics {
                            contentDescription = pinProgressDescription
                        },
                    horizontalArrangement = Arrangement.spacedBy(18.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    repeat(4) { index ->
                        PinIndicator(
                            index = index,
                            isFilled = index < digitCount,
                            isError = isIncorrectPin,
                            collapseProgress = collapseProgress.value
                        )
                    }
                }
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = statusText,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                style = MaterialTheme.typography.bodyMedium,
                color = if (isIncorrectPin) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                }
            )
        }

        Spacer(Modifier.height(20.dp))
        VaultKeypad(
            enabled = uiState is AppLockUiState.EnteringPin,
            isBiometricAvailable = isBiometricAvailable,
            onDigitClick = { digit ->
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onDigitClick(digit)
            },
            onBackspaceClick = onBackspaceClick,
            onBiometricClick = onBiometricClick
        )
    }
}

@Composable
private fun VaultKeypad(
    enabled: Boolean,
    isBiometricAvailable: Boolean,
    onDigitClick: (Int) -> Unit,
    onBackspaceClick: () -> Unit,
    onBiometricClick: () -> Unit
) {
    val deleteDigitDescription = stringResource(R.string.delete_pin_digit)
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        listOf(1, 2, 3, 4, 5, 6, 7, 8, 9).chunked(3).forEach { digits ->
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                digits.forEach { digit ->
                    PinDigitButton(
                        digit = digit,
                        enabled = enabled,
                        onClick = { onDigitClick(digit) }
                    )
                }
            }
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (isBiometricAvailable) {
                BiometricPulseButton(
                    enabled = enabled,
                    onClick = onBiometricClick
                )
            } else {
                Spacer(Modifier.size(72.dp))
            }
            PinDigitButton(digit = 0, enabled = enabled, onClick = { onDigitClick(0) })
            IconButton(
                onClick = onBackspaceClick,
                enabled = enabled,
                modifier = Modifier
                    .size(72.dp)
                    .semantics {
                        contentDescription = deleteDigitDescription
                    }
            ) {
                Icon(
                    imageVector = Icons.Default.Backspace,
                    contentDescription = null,
                    modifier = Modifier.size(26.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun PinDigitButton(digit: Int, enabled: Boolean, onClick: () -> Unit) {
    val digitDescription = stringResource(R.string.pin_digit_accessibility, digit)
    FilledTonalButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier
            .size(72.dp)
            .semantics { contentDescription = digitDescription },
        shape = CircleShape,
        colors = ButtonDefaults.filledTonalButtonColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant,
            contentColor = MaterialTheme.colorScheme.onSurfaceVariant
        ),
        contentPadding = PaddingValues(0.dp)
    ) {
        Text(
            text = digit.toString(),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Medium
        )
    }
}

@Composable
private fun BiometricPulseButton(enabled: Boolean, onClick: () -> Unit) {
    val biometricDescription = stringResource(R.string.use_biometric)
    val transition = rememberInfiniteTransition(label = "vault-biometric-pulse")
    val pulseProgress by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1_650, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "vault-biometric-pulse-progress"
    )
    val pulseColor = MaterialTheme.colorScheme.primary

    Box(modifier = Modifier.size(72.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            drawCircle(
                color = pulseColor.copy(alpha = 0.22f * (1f - pulseProgress)),
                radius = size.minDimension * (0.27f + 0.17f * pulseProgress),
                style = Stroke(width = 1.4.dp.toPx())
            )
        }
        IconButton(
            onClick = onClick,
            enabled = enabled,
            modifier = Modifier
                .size(72.dp)
                .semantics {
                    contentDescription = biometricDescription
                }
        ) {
            Icon(
                imageVector = Icons.Default.Fingerprint,
                contentDescription = null,
                modifier = Modifier.size(30.dp),
                tint = MaterialTheme.colorScheme.primary
            )
        }
    }
}

@Composable
private fun PinIndicator(
    index: Int,
    isFilled: Boolean,
    isError: Boolean,
    collapseProgress: Float
) {
    val inspectionMode = LocalInspectionMode.current
    val wasFilled = remember { androidx.compose.runtime.mutableStateOf(isFilled) }
    val scale = remember { Animatable(1f) }
    val fillAlpha by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (isFilled) 1f else 0f,
        animationSpec = tween(durationMillis = if (isFilled) 75 else 140),
        label = "pin-indicator-fill-$index"
    )
    val density = LocalDensity.current
    val colors = MaterialTheme.colorScheme

    LaunchedEffect(isFilled, inspectionMode) {
        if (inspectionMode) {
            scale.snapTo(1f)
            wasFilled.value = isFilled
        } else if (isFilled && !wasFilled.value) {
            wasFilled.value = true
            scale.snapTo(0.8f)
            scale.animateTo(
                targetValue = 1.15f,
                animationSpec = spring(dampingRatio = 0.48f, stiffness = 760f)
            )
            scale.animateTo(
                targetValue = 1f,
                animationSpec = spring(dampingRatio = 0.72f, stiffness = 760f)
            )
        } else if (!isFilled && wasFilled.value) {
            wasFilled.value = false
            scale.animateTo(targetValue = 0.72f, animationSpec = tween(110))
            scale.animateTo(targetValue = 1f, animationSpec = tween(130))
        }
    }

    Canvas(
        modifier = Modifier
            .size(20.dp)
            .graphicsLayer {
                val horizontalShift = with(density) {
                    ((1.5f - index) * 38.dp.toPx()) * collapseProgress
                }
                translationX = horizontalShift
                translationY = with(density) { -62.dp.toPx() * collapseProgress }
                val collapseScale = 1f - 0.72f * collapseProgress
                scaleX = scale.value * collapseScale
                scaleY = scale.value * collapseScale
                alpha = (if (isFilled) fillAlpha else 1f) * (1f - collapseProgress)
            }
    ) {
        val dotColor = if (isError) colors.error else colors.primary
        val ringColor = if (isError) colors.error else colors.outline
        drawCircle(
            color = ringColor.copy(alpha = 0.9f),
            radius = size.minDimension * 0.43f,
            style = Stroke(width = 1.6.dp.toPx())
        )
        if (fillAlpha > 0f) {
            drawCircle(
                color = dotColor.copy(alpha = fillAlpha),
                radius = size.minDimension * 0.31f
            )
        }
    }
}

@Composable
private fun VaultUnlockSeal(isUnlocking: Boolean, modifier: Modifier = Modifier) {
    val inspectionMode = LocalInspectionMode.current
    val sealScale = remember { Animatable(1f) }
    val rippleProgress = remember {
        Animatable(if (inspectionMode && isUnlocking) 0.55f else 0f)
    }
    val primary = MaterialTheme.colorScheme.primary

    LaunchedEffect(isUnlocking, inspectionMode) {
        if (inspectionMode) {
            sealScale.snapTo(1f)
            rippleProgress.snapTo(if (isUnlocking) 0.55f else 0f)
        } else if (isUnlocking) {
            sealScale.snapTo(0.72f)
            rippleProgress.snapTo(0f)
            coroutineScope {
                launch {
                    sealScale.animateTo(
                        targetValue = 1f,
                        animationSpec = spring(dampingRatio = 0.55f, stiffness = 420f)
                    )
                }
                launch {
                    rippleProgress.animateTo(
                        targetValue = 1f,
                        animationSpec = tween(durationMillis = 480, easing = LinearEasing)
                    )
                }
            }
        } else {
            sealScale.snapTo(1f)
            rippleProgress.snapTo(0f)
        }
    }

    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val progress = rippleProgress.value.coerceIn(0f, 1f)
            if (progress < 1f) {
                drawCircle(
                    color = primary.copy(alpha = 0.26f * (1f - progress)),
                    radius = size.minDimension * (0.31f + 0.19f * progress),
                    style = Stroke(width = 1.5.dp.toPx())
                )
            }
        }
        Surface(
            modifier = Modifier
                .size(64.dp)
                .graphicsLayer {
                    scaleX = sealScale.value
                    scaleY = sealScale.value
                },
            shape = CircleShape,
            color = if (isUnlocking) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.primaryContainer
            },
            contentColor = if (isUnlocking) {
                MaterialTheme.colorScheme.onPrimary
            } else {
                MaterialTheme.colorScheme.onPrimaryContainer
            },
            tonalElevation = 2.dp
        ) {
            AnimatedContent(
                targetState = isUnlocking,
                transitionSpec = {
                    (fadeIn(tween(120)) + scaleIn(initialScale = 0.72f, animationSpec = tween(160)))
                        .togetherWith(
                            fadeOut(tween(90)) + scaleOut(targetScale = 0.72f, animationSpec = tween(120))
                        )
                },
                contentAlignment = Alignment.Center,
                label = "vault-lock-to-checkmark"
            ) { unlocked ->
                Icon(
                    imageVector = if (unlocked) Icons.Default.Check else Icons.Default.Lock,
                    contentDescription = null,
                    modifier = Modifier.size(30.dp)
                )
            }
        }
    }
}

private fun previewState(name: String): AppLockUiState = when (name) {
    "two-digits" -> AppLockUiState.EnteringPin(2)
    "wrong-pin" -> AppLockUiState.IncorrectPin
    "unlocking" -> AppLockUiState.Unlocking
    else -> AppLockUiState.EnteringPin(0)
}

@Composable
private fun VaultLockPreview(themeMode: String, name: String) {
    GebetaBirrTheme(themeMode = themeMode) {
        Surface(color = MaterialTheme.colorScheme.background) {
            GebetaVaultLockScreen(
                uiState = previewState(name),
                onDigitClick = {},
                onBackspaceClick = {},
                onBiometricClick = {},
                isBiometricAvailable = true
            )
        }
    }
}

@Preview(name = "Vault lock · Empty · Light", showBackground = true)
@Composable
private fun VaultLockEmptyLightPreview() = VaultLockPreview("light", "empty")

@Preview(name = "Vault lock · Two digits · Light", showBackground = true)
@Composable
private fun VaultLockTwoDigitsLightPreview() = VaultLockPreview("light", "two-digits")

@Preview(name = "Vault lock · Wrong PIN · Light", showBackground = true)
@Composable
private fun VaultLockWrongPinLightPreview() = VaultLockPreview("light", "wrong-pin")

@Preview(name = "Vault lock · Unlocking · Light", showBackground = true)
@Composable
private fun VaultLockUnlockingLightPreview() = VaultLockPreview("light", "unlocking")

@Preview(name = "Vault lock · Empty · Dark", showBackground = true)
@Composable
private fun VaultLockEmptyDarkPreview() = VaultLockPreview("dark", "empty")

@Preview(name = "Vault lock · Two digits · Dark", showBackground = true)
@Composable
private fun VaultLockTwoDigitsDarkPreview() = VaultLockPreview("dark", "two-digits")

@Preview(name = "Vault lock · Wrong PIN · Dark", showBackground = true)
@Composable
private fun VaultLockWrongPinDarkPreview() = VaultLockPreview("dark", "wrong-pin")

@Preview(name = "Vault lock · Unlocking · Dark", showBackground = true)
@Composable
private fun VaultLockUnlockingDarkPreview() = VaultLockPreview("dark", "unlocking")
