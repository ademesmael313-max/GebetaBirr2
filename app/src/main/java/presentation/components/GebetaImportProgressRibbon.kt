package com.gebetabirr.ethiopia.presentation.components

import android.content.res.Configuration
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.res.stringResource
import com.gebetabirr.ethiopia.R
import com.gebetabirr.ethiopia.presentation.theme.GebetaBirrTheme

/** A reusable, localized phase ribbon for the on-device Google Takeout import flow. */
@Composable
fun GebetaImportProgressRibbon(
    state: TakeoutImportUiState,
    modifier: Modifier = Modifier,
    onCancel: () -> Unit = {},
    onRetry: () -> Unit = {},
    onViewDashboard: () -> Unit = {},
    onReimport: () -> Unit = {}
) {
    val palette = ribbonPalette(state)
    val copy = ribbonCopy(state)
    val progressTarget = when (state) {
        is TakeoutImportUiState.Importing -> state.progress.coerceIn(0f, 1f)
        is TakeoutImportUiState.Completed -> 1f
        else -> 0f
    }
    val animatedProgress by animateFloatAsState(
        targetValue = progressTarget,
        animationSpec = tween(durationMillis = 560, easing = FastOutSlowInEasing),
        label = "takeout-ribbon-progress"
    )

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = palette.container),
        border = BorderStroke(1.dp, palette.accent.copy(alpha = 0.24f))
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AnimatedContent(
                    targetState = state is TakeoutImportUiState.Completed,
                    transitionSpec = {
                        (fadeIn(tween(220)) + scaleIn(initialScale = 0.82f, animationSpec = tween(220)))
                            .togetherWith(
                                fadeOut(tween(150)) + scaleOut(targetScale = 0.82f, animationSpec = tween(150))
                            )
                    },
                    label = "takeout-ribbon-status-badge"
                ) { isCompleted ->
                    if (isCompleted) {
                        CompletionRippleBadge(
                            accent = palette.accent,
                            foreground = palette.badgeForeground
                        )
                    } else {
                        StatusBadge(state = state, palette = palette)
                    }
                }
                Spacer(Modifier.width(12.dp))
                AnimatedContent(
                    targetState = copy,
                    modifier = Modifier
                        .weight(1f)
                        .semantics {
                            liveRegion = LiveRegionMode.Polite
                        },
                    transitionSpec = {
                        (fadeIn(tween(240)) + slideInVertically(tween(240)) { it / 5 })
                            .togetherWith(
                                fadeOut(tween(170)) + slideOutVertically(tween(170)) { -it / 5 }
                            )
                    },
                    label = "takeout-ribbon-phase-copy"
                ) { currentCopy ->
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(
                            text = stringResource(currentCopy.title),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
                            color = palette.content
                        )
                        Text(
                            text = stringResource(currentCopy.caption),
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.content.copy(alpha = 0.78f)
                        )
                    }
                }
            }

            when (state) {
                is TakeoutImportUiState.Importing -> ImportCounts(
                    matchedCount = state.matchedCount,
                    receiptCount = state.receiptCount,
                    scannedCount = state.scannedCount,
                    color = palette.content
                )
                is TakeoutImportUiState.Completed -> Column(
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = stringResource(
                            R.string.prop_firm_import_ribbon_summary,
                            state.accountsImported,
                            state.eventsImported,
                            state.paymentsImported
                        ),
                        style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                        color = palette.content
                    )
                    ImportCounts(
                        matchedCount = state.matchedCount,
                        receiptCount = state.receiptCount,
                        scannedCount = state.scannedCount,
                        color = palette.content
                    )
                }
                is TakeoutImportUiState.Cancelled -> {
                    ImportCounts(
                        matchedCount = state.matchedCount,
                        receiptCount = state.receiptCount,
                        scannedCount = state.scannedCount,
                        color = palette.content
                    )
                    TemporaryFilesConfirmation(palette.content, state.temporaryFilesCleaned)
                }
                is TakeoutImportUiState.Error -> {
                    ImportCounts(
                        matchedCount = state.matchedCount,
                        receiptCount = state.receiptCount,
                        scannedCount = state.scannedCount,
                        color = palette.content
                    )
                    TemporaryFilesConfirmation(palette.content, state.temporaryFilesCleaned)
                }
                TakeoutImportUiState.ConsentRequired,
                TakeoutImportUiState.Ready -> Unit
            }

            ImportProgressTrack(
                progress = animatedProgress,
                isImporting = state is TakeoutImportUiState.Importing,
                fillColor = palette.accent,
                trackColor = palette.track
            )

            PhaseTimeline(state = state, accent = palette.accent, contentColor = palette.content)

            when (state) {
                is TakeoutImportUiState.Importing -> TextButton(
                    onClick = onCancel,
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                ) {
                    Text(stringResource(R.string.prop_firm_cancel_import))
                }
                is TakeoutImportUiState.Completed -> Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = onViewDashboard,
                        modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp)
                    ) {
                        Text(stringResource(R.string.prop_firm_view_dashboard))
                    }
                    TextButton(
                        onClick = onReimport,
                        modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp)
                    ) {
                        Text(stringResource(R.string.prop_firm_import_ribbon_reimport))
                    }
                }
                is TakeoutImportUiState.Cancelled,
                is TakeoutImportUiState.Error -> OutlinedButton(
                    onClick = onRetry,
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                ) {
                    Text(stringResource(R.string.prop_firm_import_ribbon_retry))
                }
                TakeoutImportUiState.ConsentRequired,
                TakeoutImportUiState.Ready -> Unit
            }
        }
    }
}

@Composable
private fun ImportCounts(
    matchedCount: Int,
    receiptCount: Int,
    scannedCount: Int,
    color: Color
) {
    Text(
        text = stringResource(
            R.string.prop_firm_import_ribbon_counts,
            matchedCount,
            receiptCount,
            scannedCount
        ),
        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
        color = color.copy(alpha = 0.8f)
    )
}

@Composable
private fun TemporaryFilesConfirmation(color: Color, cleaned: Boolean) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(
            imageVector = if (cleaned) Icons.Default.Check else Icons.Default.ErrorOutline,
            contentDescription = null,
            modifier = Modifier.size(16.dp),
            tint = color
        )
        Text(
            text = stringResource(
                if (cleaned) R.string.prop_firm_import_ribbon_temp_cleaned
                else R.string.prop_firm_import_ribbon_temp_not_cleaned
            ),
            style = MaterialTheme.typography.labelMedium,
            color = color
        )
    }
}

@Composable
private fun StatusBadge(state: TakeoutImportUiState, palette: RibbonPalette) {
    val icon = when (state) {
        is TakeoutImportUiState.Error -> Icons.Default.ErrorOutline
        is TakeoutImportUiState.Importing -> Icons.Default.CloudUpload
        is TakeoutImportUiState.Cancelled,
        TakeoutImportUiState.ConsentRequired,
        TakeoutImportUiState.Ready -> Icons.Default.Info
        is TakeoutImportUiState.Completed -> Icons.Default.Check
    }
    Box(
        modifier = Modifier
            .size(46.dp)
            .clip(CircleShape)
            .background(palette.accent.copy(alpha = 0.14f)),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(22.dp),
            tint = palette.accent
        )
    }
}

@Composable
private fun CompletionRippleBadge(accent: Color, foreground: Color) {
    val transition = rememberInfiniteTransition(label = "takeout-completion-ripple")
    val ripple by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1550, easing = FastOutSlowInEasing)
        ),
        label = "takeout-completion-ripple-value"
    )
    Box(modifier = Modifier.size(46.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val radius = size.minDimension * (0.32f + 0.43f * ripple)
            drawCircle(
                color = accent.copy(alpha = 0.24f * (1f - ripple)),
                radius = radius,
                style = Stroke(width = 1.6.dp.toPx())
            )
        }
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(accent),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Default.Check,
                contentDescription = null,
                modifier = Modifier.size(21.dp),
                tint = foreground
            )
        }
    }
}

@Composable
private fun ImportProgressTrack(
    progress: Float,
    isImporting: Boolean,
    fillColor: Color,
    trackColor: Color
) {
    val transition = rememberInfiniteTransition(label = "takeout-progress-shimmer")
    val shimmerOffset by transition.animateFloat(
        initialValue = -0.5f,
        targetValue = 1.5f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1450, easing = LinearEasing)
        ),
        label = "takeout-progress-shimmer-offset"
    )
    val progressDescription = stringResource(R.string.prop_firm_import_ribbon_progress_accessibility)
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(8.dp)
            .clip(RoundedCornerShape(50))
            .clearAndSetSemantics {
                contentDescription = progressDescription
                progressBarRangeInfo = ProgressBarRangeInfo(progress, 0f..1f)
            }
    ) {
        drawRoundRect(
            color = trackColor,
            cornerRadius = CornerRadius(size.height / 2f)
        )
        val fillWidth = size.width * progress.coerceIn(0f, 1f)
        if (fillWidth > 0f) {
            drawRoundRect(
                color = fillColor,
                size = Size(fillWidth, size.height),
                cornerRadius = CornerRadius(size.height / 2f)
            )
            if (isImporting) {
                val shimmerWidth = size.width * 0.28f
                val shimmerCenter = shimmerOffset * size.width
                val left = shimmerCenter - shimmerWidth / 2f
                clipRect(right = fillWidth) {
                    drawRoundRect(
                        brush = Brush.linearGradient(
                            colors = listOf(
                                Color.Transparent,
                                Color.White.copy(alpha = 0.24f),
                                Color.Transparent
                            ),
                            start = androidx.compose.ui.geometry.Offset(left, 0f),
                            end = androidx.compose.ui.geometry.Offset(left + shimmerWidth, size.height)
                        ),
                        topLeft = androidx.compose.ui.geometry.Offset(left, 0f),
                        size = Size(shimmerWidth, size.height),
                        cornerRadius = CornerRadius(size.height / 2f)
                    )
                }
            }
        }
    }
}

@Composable
private fun PhaseTimeline(state: TakeoutImportUiState, accent: Color, contentColor: Color) {
    val activeIndex: Int?
    val completedCount: Int
    when (state) {
        is TakeoutImportUiState.Importing -> {
            activeIndex = state.phase.ordinal
            completedCount = state.phase.ordinal
        }
        is TakeoutImportUiState.Completed -> {
            activeIndex = null
            completedCount = PHASE_LABELS.size
        }
        else -> {
            activeIndex = null
            completedCount = 0
        }
    }
    val phaseLabels = listOf(
        stringResource(R.string.prop_firm_import_ribbon_phase_archive),
        stringResource(R.string.prop_firm_import_ribbon_phase_receipts),
        stringResource(R.string.prop_firm_import_ribbon_phase_deduplicate),
        stringResource(R.string.prop_firm_import_ribbon_phase_done)
    )

    Box(modifier = Modifier.fillMaxWidth()) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp)
        ) {
            val y = 13.dp.toPx()
            for (index in 0 until PHASE_LABELS.lastIndex) {
                val x1 = size.width * (index + 0.5f) / PHASE_LABELS.size
                val x2 = size.width * (index + 1.5f) / PHASE_LABELS.size
                drawLine(
                    color = if (index < completedCount) accent.copy(alpha = 0.72f)
                    else contentColor.copy(alpha = 0.18f),
                    start = androidx.compose.ui.geometry.Offset(x1, y),
                    end = androidx.compose.ui.geometry.Offset(x2, y),
                    strokeWidth = 2.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }
        }
        Row(modifier = Modifier.fillMaxWidth()) {
            phaseLabels.forEachIndexed { index, label ->
                val isCompleted = index < completedCount
                val isActive = index == activeIndex
                PhaseNode(
                    label = label,
                    isCompleted = isCompleted,
                    isActive = isActive,
                    accent = accent,
                    contentColor = contentColor,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun PhaseNode(
    label: String,
    isCompleted: Boolean,
    isActive: Boolean,
    accent: Color,
    contentColor: Color,
    modifier: Modifier = Modifier
) {
    val completionScale = remember { Animatable(1f) }
    LaunchedEffect(isCompleted) {
        if (isCompleted) {
            completionScale.snapTo(0.8f)
            completionScale.animateTo(
                targetValue = 1.15f,
                animationSpec = spring(dampingRatio = 0.52f, stiffness = 620f)
            )
            completionScale.animateTo(
                targetValue = 1f,
                animationSpec = spring(dampingRatio = 0.78f, stiffness = 700f)
            )
        } else {
            completionScale.snapTo(1f)
        }
    }
    val completedDescription = stringResource(
        R.string.prop_firm_import_ribbon_phase_complete_accessibility,
        label
    )
    val activeDescription = stringResource(
        R.string.prop_firm_import_ribbon_phase_current_accessibility,
        label
    )
    val upcomingDescription = stringResource(
        R.string.prop_firm_import_ribbon_phase_upcoming_accessibility,
        label
    )
    val phaseDescription = when {
        isCompleted -> completedDescription
        isActive -> activeDescription
        else -> upcomingDescription
    }

    Column(
        modifier = modifier.clearAndSetSemantics { contentDescription = phaseDescription },
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(26.dp)
                .graphicsLayer {
                    scaleX = completionScale.value
                    scaleY = completionScale.value
                }
                .clip(CircleShape)
                .background(
                    when {
                        isCompleted -> accent
                        isActive -> accent.copy(alpha = 0.16f)
                        else -> contentColor.copy(alpha = 0.1f)
                    }
                )
                .then(
                    if (isActive) Modifier.border(1.dp, accent, CircleShape)
                    else Modifier
                ),
            contentAlignment = Alignment.Center
        ) {
            when {
                isCompleted -> Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                    tint = MaterialTheme.colorScheme.onPrimary
                )
                isActive -> Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(accent)
                )
            }
        }
        Text(
            text = label,
            modifier = Modifier.padding(top = 4.dp),
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            color = if (isCompleted || isActive) contentColor else contentColor.copy(alpha = 0.64f)
        )
    }
}

private data class RibbonCopy(val title: Int, val caption: Int)

private data class RibbonPalette(
    val container: Color,
    val content: Color,
    val accent: Color,
    val track: Color,
    val badgeForeground: Color
)

private fun ribbonCopy(state: TakeoutImportUiState): RibbonCopy = when (state) {
    TakeoutImportUiState.ConsentRequired -> RibbonCopy(
        R.string.prop_firm_import_ribbon_consent_title,
        R.string.prop_firm_import_ribbon_consent_caption
    )
    TakeoutImportUiState.Ready -> RibbonCopy(
        R.string.prop_firm_import_ribbon_ready_title,
        R.string.prop_firm_import_ribbon_ready_caption
    )
    is TakeoutImportUiState.Importing -> when (state.phase) {
        TakeoutImportPhase.READING_ARCHIVE -> RibbonCopy(
            R.string.prop_firm_import_ribbon_reading_title,
            R.string.prop_firm_import_ribbon_reading_caption
        )
        TakeoutImportPhase.EXTRACTING_RECEIPTS -> RibbonCopy(
            R.string.prop_firm_import_ribbon_receipts_title,
            R.string.prop_firm_import_ribbon_receipts_caption
        )
        TakeoutImportPhase.DEDUPLICATING -> RibbonCopy(
            R.string.prop_firm_import_ribbon_deduplicate_title,
            R.string.prop_firm_import_ribbon_deduplicate_caption
        )
        TakeoutImportPhase.DONE -> RibbonCopy(
            R.string.prop_firm_import_ribbon_completed_title,
            R.string.prop_firm_import_ribbon_completed_caption
        )
    }
    is TakeoutImportUiState.Completed -> RibbonCopy(
        R.string.prop_firm_import_ribbon_completed_title,
        R.string.prop_firm_import_ribbon_completed_caption
    )
    is TakeoutImportUiState.Cancelled -> RibbonCopy(
        R.string.prop_firm_import_ribbon_cancelled_title,
        R.string.prop_firm_import_ribbon_cancelled_caption
    )
    is TakeoutImportUiState.Error -> RibbonCopy(
        R.string.prop_firm_import_ribbon_error_title,
        R.string.prop_firm_import_ribbon_error_caption
    )
}

@Composable
private fun ribbonPalette(state: TakeoutImportUiState): RibbonPalette {
    val scheme = MaterialTheme.colorScheme
    return when (state) {
        is TakeoutImportUiState.Completed -> RibbonPalette(
            container = scheme.primaryContainer,
            content = scheme.onPrimaryContainer,
            accent = scheme.primary,
            track = scheme.primary.copy(alpha = 0.16f),
            badgeForeground = scheme.onPrimary
        )
        is TakeoutImportUiState.Error -> RibbonPalette(
            container = scheme.errorContainer,
            content = scheme.onErrorContainer,
            accent = scheme.error,
            track = scheme.error.copy(alpha = 0.16f),
            badgeForeground = scheme.onError
        )
        is TakeoutImportUiState.Cancelled -> RibbonPalette(
            container = scheme.surfaceVariant,
            content = scheme.onSurfaceVariant,
            accent = scheme.onSurfaceVariant,
            track = scheme.onSurfaceVariant.copy(alpha = 0.14f),
            badgeForeground = scheme.onSurface
        )
        else -> RibbonPalette(
            container = scheme.surface,
            content = scheme.onSurface,
            accent = scheme.primary,
            track = scheme.surfaceVariant,
            badgeForeground = scheme.onPrimary
        )
    }
}

private val PHASE_LABELS = listOf(
    R.string.prop_firm_import_ribbon_phase_archive,
    R.string.prop_firm_import_ribbon_phase_receipts,
    R.string.prop_firm_import_ribbon_phase_deduplicate,
    R.string.prop_firm_import_ribbon_phase_done
)

@Composable
private fun RibbonPreview(state: TakeoutImportUiState, darkTheme: Boolean) {
    GebetaBirrTheme(themeMode = if (darkTheme) "dark" else "light") {
        androidx.compose.material3.Surface(color = MaterialTheme.colorScheme.background) {
            Column(Modifier.fillMaxWidth().padding(16.dp)) {
                GebetaImportProgressRibbon(state = state)
            }
        }
    }
}

@Preview(name = "Consent required · Light", uiMode = Configuration.UI_MODE_NIGHT_NO, showBackground = true)
@Composable
private fun ConsentRequiredLightPreview() = RibbonPreview(TakeoutImportUiState.ConsentRequired, false)

@Preview(name = "Consent required · Dark", uiMode = Configuration.UI_MODE_NIGHT_YES, showBackground = true)
@Composable
private fun ConsentRequiredDarkPreview() = RibbonPreview(TakeoutImportUiState.ConsentRequired, true)

@Preview(name = "Extracting receipts · Light", uiMode = Configuration.UI_MODE_NIGHT_NO, showBackground = true)
@Composable
private fun ExtractingReceiptsLightPreview() = RibbonPreview(
    TakeoutImportUiState.Importing(
        phase = TakeoutImportPhase.EXTRACTING_RECEIPTS,
        progress = 0.54f,
        matchedCount = 18,
        receiptCount = 6,
        scannedCount = 126
    ),
    false
)

@Preview(name = "Extracting receipts · Dark", uiMode = Configuration.UI_MODE_NIGHT_YES, showBackground = true)
@Composable
private fun ExtractingReceiptsDarkPreview() = RibbonPreview(
    TakeoutImportUiState.Importing(
        phase = TakeoutImportPhase.EXTRACTING_RECEIPTS,
        progress = 0.54f,
        matchedCount = 18,
        receiptCount = 6,
        scannedCount = 126
    ),
    true
)

@Preview(name = "Import complete · Light", uiMode = Configuration.UI_MODE_NIGHT_NO, showBackground = true)
@Composable
private fun ImportCompletedLightPreview() = RibbonPreview(
    TakeoutImportUiState.Completed(4, 18, 6, 18, 6, 126, true), false
)

@Preview(name = "Import complete · Dark", uiMode = Configuration.UI_MODE_NIGHT_YES, showBackground = true)
@Composable
private fun ImportCompletedDarkPreview() = RibbonPreview(
    TakeoutImportUiState.Completed(4, 18, 6, 18, 6, 126, true), true
)

@Preview(name = "Import cancelled · Light", uiMode = Configuration.UI_MODE_NIGHT_NO, showBackground = true)
@Composable
private fun ImportCancelledLightPreview() = RibbonPreview(
    TakeoutImportUiState.Cancelled(8, 2, 46, true), false
)

@Preview(name = "Import cancelled · Dark", uiMode = Configuration.UI_MODE_NIGHT_YES, showBackground = true)
@Composable
private fun ImportCancelledDarkPreview() = RibbonPreview(
    TakeoutImportUiState.Cancelled(8, 2, 46, true), true
)

@Preview(name = "Import error · Light", uiMode = Configuration.UI_MODE_NIGHT_NO, showBackground = true)
@Composable
private fun ImportErrorLightPreview() = RibbonPreview(
    TakeoutImportUiState.Error(8, 2, 46, true), false
)

@Preview(name = "Import error · Dark", uiMode = Configuration.UI_MODE_NIGHT_YES, showBackground = true)
@Composable
private fun ImportErrorDarkPreview() = RibbonPreview(
    TakeoutImportUiState.Error(8, 2, 46, true), true
)
