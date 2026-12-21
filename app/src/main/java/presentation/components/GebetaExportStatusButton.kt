package com.gebetabirr.ethiopia.presentation.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateColorAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.BorderStroke
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.gebetabirr.ethiopia.R
import com.gebetabirr.ethiopia.presentation.theme.GebetaBirrTheme
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.sin

sealed interface ExportUiState {
    data object Idle : ExportUiState
    data object Exporting : ExportUiState
    data class Success(val fileName: String, val mimeType: String) : ExportUiState
    data class Error(val messageRes: Int) : ExportUiState
}

/**
 * A fixed-height export control that morphs its content, not its layout, as a local file is saved.
 * The saved-file callbacks are supplied by the screen so this control remains reusable for PDF,
 * XLSX, CSV, and other document exports.
 */
@Composable
fun GebetaExportStatusButton(
    state: ExportUiState,
    exportLabel: String,
    onExportClick: () -> Unit,
    onOpenClick: () -> Unit,
    onShareClick: () -> Unit,
    onRetryClick: () -> Unit,
    supportingText: String? = null,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val containerColorTarget = when (state) {
        ExportUiState.Idle -> colors.primaryContainer
        ExportUiState.Exporting -> colors.surfaceVariant
        is ExportUiState.Success -> colors.secondaryContainer
        is ExportUiState.Error -> colors.errorContainer
    }
    val contentColorTarget = when (state) {
        ExportUiState.Idle -> colors.onPrimaryContainer
        ExportUiState.Exporting -> colors.onSurfaceVariant
        is ExportUiState.Success -> colors.onSecondaryContainer
        is ExportUiState.Error -> colors.onErrorContainer
    }
    val containerColor by animateColorAsState(
        targetValue = containerColorTarget,
        animationSpec = tween(durationMillis = 220),
        label = "export-status-container-color"
    )
    val contentColor by animateColorAsState(
        targetValue = contentColorTarget,
        animationSpec = tween(durationMillis = 220),
        label = "export-status-content-color"
    )
    val shake = remember { Animatable(0f) }
    LaunchedEffect(state) {
        if (state is ExportUiState.Error) {
            shake.snapTo(0f)
            shake.animateTo(
                targetValue = 0f,
                animationSpec = keyframes {
                    durationMillis = 320
                    6f at 45
                    -6f at 95
                    4f at 150
                    -3f at 205
                    1.5f at 260
                    0f at 320
                }
            )
        } else {
            shake.snapTo(0f)
        }
    }

    val isIdle = state is ExportUiState.Idle
    val density = LocalDensity.current
    val clickModifier = if (isIdle) {
        Modifier.clickable(role = Role.Button, onClick = onExportClick)
    } else {
        Modifier
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .height(72.dp)
            .semantics { liveRegion = LiveRegionMode.Polite }
            .then(clickModifier),
        shape = MaterialTheme.shapes.medium,
        color = containerColor,
        contentColor = contentColor,
        tonalElevation = if (isIdle) 2.dp else 0.dp,
        border = BorderStroke(1.dp, colors.outline.copy(alpha = 0.18f))
    ) {
        AnimatedContent(
            targetState = state,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    translationX = with(density) { shake.value.dp.toPx() }
                },
            transitionSpec = {
                (fadeIn(tween(190)) + scaleIn(initialScale = 0.96f, animationSpec = tween(190)))
                    .togetherWith(
                        fadeOut(tween(140)) + scaleOut(targetScale = 0.96f, animationSpec = tween(140))
                    )
            },
            contentAlignment = Alignment.Center,
            label = "export-status-content"
        ) { targetState ->
            when (targetState) {
                ExportUiState.Idle -> IdleExportContent(
                    exportLabel = exportLabel,
                    supportingText = supportingText
                )
                ExportUiState.Exporting -> ExportingContent()
                is ExportUiState.Success -> SuccessContent(
                    success = targetState,
                    exportLabel = exportLabel,
                    onOpenClick = onOpenClick,
                    onShareClick = onShareClick,
                    onExportAgainClick = onExportClick
                )
                is ExportUiState.Error -> ErrorContent(
                    message = stringResource(targetState.messageRes),
                    onRetryClick = onRetryClick
                )
            }
        }
    }
}

@Composable
private fun IdleExportContent(exportLabel: String, supportingText: String?) {
    Row(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(Icons.Default.Download, contentDescription = null)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.Center) {
            Text(
                text = exportLabel,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            supportingText?.let { subtitle ->
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun ExportingContent() {
    val transition = rememberInfiniteTransition(label = "export-ink-line-motion")
    val inkShift by transition.animateFloat(
        initialValue = -2.5f,
        targetValue = 2.5f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 920, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "export-ink-line-shift"
    )
    Row(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        CircularProgressIndicator(
            modifier = Modifier.size(22.dp),
            strokeWidth = 2.2.dp,
            color = MaterialTheme.colorScheme.primary
        )
        MiniDocumentSheet(
            modifier = Modifier.size(34.dp),
            inkShift = inkShift
        )
        Text(
            text = stringResource(R.string.exporting),
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun SuccessContent(
    success: ExportUiState.Success,
    exportLabel: String,
    onOpenClick: () -> Unit,
    onShareClick: () -> Unit,
    onExportAgainClick: () -> Unit
) {
    val savedAnnouncement = stringResource(R.string.export_saved_accessibility, success.fileName)
    Row(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        ExportSealMark(modifier = Modifier.size(42.dp))
        Text(
            text = stringResource(R.string.export_saved_to_device),
            modifier = Modifier
                .weight(1f)
                .semantics { contentDescription = savedAnnouncement },
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        FilledTonalButton(
            onClick = onOpenClick,
            modifier = Modifier
                .widthIn(min = 48.dp, max = 88.dp)
                .heightIn(min = 48.dp),
            shape = MaterialTheme.shapes.small,
            colors = ButtonDefaults.filledTonalButtonColors(
                containerColor = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.onSurface
            ),
            contentPadding = PaddingValues(horizontal = 7.dp)
        ) {
            Icon(Icons.Default.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text(
                text = stringResource(R.string.export_open),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        FilledTonalButton(
            onClick = onShareClick,
            modifier = Modifier
                .widthIn(min = 48.dp, max = 88.dp)
                .heightIn(min = 48.dp),
            shape = MaterialTheme.shapes.small,
            colors = ButtonDefaults.filledTonalButtonColors(
                containerColor = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.onSurface
            ),
            contentPadding = PaddingValues(horizontal = 7.dp)
        ) {
            Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text(
                text = stringResource(R.string.export_share),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        IconButton(
            onClick = onExportAgainClick,
            modifier = Modifier.size(48.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Download,
                contentDescription = exportLabel,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun ErrorContent(message: String, onRetryClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            imageVector = Icons.Default.ErrorOutline,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = message,
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodySmall,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        TextButton(
            onClick = onRetryClick,
            modifier = Modifier.heightIn(min = 48.dp),
            contentPadding = PaddingValues(horizontal = 8.dp)
        ) {
            Text(stringResource(R.string.export_retry), maxLines = 1)
        }
    }
}

@Composable
private fun ExportSealMark(modifier: Modifier = Modifier) {
    val haptics = LocalHapticFeedback.current
    val inspectionMode = LocalInspectionMode.current
    val foldProgress = remember { Animatable(if (inspectionMode) 1f else 0f) }
    val settleOffset = remember { Animatable(if (inspectionMode) 0f else -2.5f) }
    val sealScale = remember { Animatable(if (inspectionMode) 1f else 0f) }
    val rippleProgress = remember { Animatable(0f) }
    val rippleColor = MaterialTheme.colorScheme.primary
    val density = LocalDensity.current

    LaunchedEffect(inspectionMode) {
        if (inspectionMode) return@LaunchedEffect
        foldProgress.snapTo(0f)
        settleOffset.snapTo(-2.5f)
        sealScale.snapTo(0f)
        rippleProgress.snapTo(0f)

        coroutineScope {
            val foldJob = launch {
                foldProgress.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = 280, easing = FastOutSlowInEasing)
                )
            }
            val settleJob = launch {
                settleOffset.animateTo(
                    targetValue = 0f,
                    animationSpec = tween(durationMillis = 340, delayMillis = 80)
                )
            }
            val rippleJob = launch {
                delay(90)
                rippleProgress.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = 410, easing = LinearEasing)
                )
            }
            delay(100)
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            sealScale.animateTo(
                targetValue = 1f,
                animationSpec = spring(dampingRatio = 0.55f, stiffness = 420f)
            )
            foldJob.join()
            settleJob.join()
            rippleJob.join()
        }
    }

    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val progress = rippleProgress.value.coerceIn(0f, 1f)
            if (progress > 0f) {
                drawCircle(
                    color = rippleColor.copy(alpha = 0.24f * (1f - progress)),
                    radius = size.minDimension * (0.10f + 0.38f * progress),
                    style = Stroke(width = 1.2.dp.toPx())
                )
            }
        }
        MiniDocumentSheet(
            modifier = Modifier
                .size(31.dp)
                .graphicsLayer {
                    rotationX = -15f * sin(PI * foldProgress.value).toFloat()
                    scaleX = 1f - 0.035f * foldProgress.value
                    scaleY = 1f - 0.06f * foldProgress.value
                    translationY = with(density) { settleOffset.value.dp.toPx() }
                    cameraDistance = 8f * density.density
                    transformOrigin = TransformOrigin(0.5f, 0f)
                },
            inkShift = 0f
        )
        Surface(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .size(24.dp)
                .graphicsLayer {
                    scaleX = sealScale.value
                    scaleY = sealScale.value
                    rotationZ = -8f * (1f - sealScale.value)
                },
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            tonalElevation = 2.dp
        ) {
            Icon(
                imageVector = Icons.Default.Check,
                contentDescription = null,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(4.dp)
            )
        }
    }
}

@Composable
private fun MiniDocumentSheet(
    modifier: Modifier = Modifier,
    inkShift: Float = 0f
) {
    val colors = MaterialTheme.colorScheme
    Canvas(modifier) {
        val left = size.width * 0.17f
        val top = size.height * 0.07f
        val right = size.width * 0.83f
        val bottom = size.height * 0.93f
        val foldX = size.width * 0.60f
        val foldY = size.height * 0.29f
        val page = Path().apply {
            moveTo(left, top)
            lineTo(foldX, top)
            lineTo(right, foldY)
            lineTo(right, bottom)
            lineTo(left, bottom)
            close()
        }
        drawPath(page, color = colors.surface)
        drawPath(
            page,
            color = colors.outlineVariant.copy(alpha = 0.9f),
            style = Stroke(width = 1.25.dp.toPx())
        )

        val foldedCorner = Path().apply {
            moveTo(foldX, top)
            lineTo(foldX, foldY)
            lineTo(right, foldY)
            close()
        }
        drawPath(foldedCorner, color = colors.primaryContainer)
        drawLine(
            color = colors.outlineVariant,
            start = Offset(foldX, foldY),
            end = Offset(right, foldY),
            strokeWidth = 1.dp.toPx()
        )
        drawLine(
            color = colors.outlineVariant,
            start = Offset(foldX, top),
            end = Offset(foldX, foldY),
            strokeWidth = 1.dp.toPx()
        )

        val lineStartX = left + size.width * 0.12f + inkShift.dp.toPx()
        val lineEndX = size.width * 0.62f + inkShift.dp.toPx()
        val ink = colors.primary.copy(alpha = 0.56f)
        listOf(0.48f, 0.63f, 0.78f).forEach { yFraction ->
            val y = size.height * yFraction
            drawLine(
                color = ink,
                start = Offset(lineStartX, y),
                end = Offset(lineEndX, y),
                strokeWidth = 1.45.dp.toPx(),
                cap = StrokeCap.Round
            )
        }
    }
}

@Composable
private fun ExportStatusPreview(themeMode: String, state: ExportUiState) {
    GebetaBirrTheme(themeMode = themeMode) {
        Surface(color = MaterialTheme.colorScheme.background) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                GebetaExportStatusButton(
                    state = state,
                    exportLabel = stringResource(R.string.export_csv),
                    supportingText = stringResource(R.string.export_csv_desc),
                    onExportClick = {},
                    onOpenClick = {},
                    onShareClick = {},
                    onRetryClick = {},
                    modifier = Modifier.width(360.dp)
                )
            }
        }
    }
}

@Preview(name = "Export idle · Light", showBackground = true)
@Composable
private fun ExportIdleLightPreview() {
    ExportStatusPreview("light", ExportUiState.Idle)
}

@Preview(name = "Exporting · Light", showBackground = true)
@Composable
private fun ExportingLightPreview() {
    ExportStatusPreview("light", ExportUiState.Exporting)
}

@Preview(name = "Saved with seal · Light", showBackground = true)
@Composable
private fun ExportSuccessLightPreview() {
    ExportStatusPreview(
        "light",
        ExportUiState.Success(
            stringResource(R.string.export_preview_filename),
            "application/pdf"
        )
    )
}

@Preview(name = "Export error · Light", showBackground = true)
@Composable
private fun ExportErrorLightPreview() {
    ExportStatusPreview("light", ExportUiState.Error(R.string.export_failed))
}

@Preview(name = "Export idle · Dark", showBackground = true)
@Composable
private fun ExportIdleDarkPreview() {
    ExportStatusPreview("dark", ExportUiState.Idle)
}

@Preview(name = "Exporting · Dark", showBackground = true)
@Composable
private fun ExportingDarkPreview() {
    ExportStatusPreview("dark", ExportUiState.Exporting)
}

@Preview(name = "Saved with seal · Dark", showBackground = true)
@Composable
private fun ExportSuccessDarkPreview() {
    ExportStatusPreview(
        "dark",
        ExportUiState.Success(
            stringResource(R.string.export_preview_filename),
            "application/pdf"
        )
    )
}

@Preview(name = "Export error · Dark", showBackground = true)
@Composable
private fun ExportErrorDarkPreview() {
    ExportStatusPreview("dark", ExportUiState.Error(R.string.export_failed))
}
