package com.gebetabirr.ethiopia.presentation.screens.qibla

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.RotateLeft
import androidx.compose.material.icons.rounded.RotateRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gebetabirr.ethiopia.R
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Hero surface that frames the compass dial: a single emerald stage with the live heading,
 * Qibla bearing and distance to Makkah.
 */
@Composable
internal fun QiblaCompassHero(
    headingDegrees: Float?,
    qiblaBearingDegrees: Float,
    distanceKm: Double?,
    isAligned: Boolean,
    dialContentDescription: String,
    modifier: Modifier = Modifier,
) {
    val palette = qiblaCompassPalette()
    val shape = RoundedCornerShape(32.dp)
    val borderColor by animateColorAsState(
        targetValue = if (isAligned) palette.glow.copy(alpha = 0.55f) else palette.heroBorder.copy(alpha = 0.55f),
        animationSpec = tween(500),
        label = "qibla-hero-border"
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Brush.verticalGradient(listOf(palette.heroTop, palette.heroBottom)))
            .border(1.dp, borderColor, shape)
    ) {
        // Warm halo behind the dial.
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(260.dp)
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            palette.glow.copy(alpha = if (isAligned) 0.16f else 0.07f),
                            Color.Transparent
                        ),
                        radius = 520f
                    )
                )
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.qibla_hero_label).uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.6.sp,
                        color = palette.heroMuted
                    )
                    Text(
                        text = stringResource(R.string.qibla_hero_place),
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.heroText.copy(alpha = 0.72f)
                    )
                }
                if (isAligned) {
                    AlignedBadge(palette = palette)
                } else {
                    LiveBadge(palette = palette, headingAvailable = headingDegrees != null)
                }
            }

            QiblaCompassDial(
                headingDegrees = headingDegrees,
                qiblaBearingDegrees = qiblaBearingDegrees,
                isAligned = isAligned,
                contentDescription = dialContentDescription,
                hubCaption = stringResource(R.string.qibla_metric_heading).uppercase(),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp)
            )

            Spacer(Modifier.height(2.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.qibla_hero_bearing_label).uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.2.sp,
                        color = palette.heroMuted
                    )
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(
                            text = "${qiblaBearingDegrees.roundToInt() % 360}°",
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                            color = palette.heroText
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = cardinalDirection(qiblaBearingDegrees),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = palette.gold,
                            modifier = Modifier.padding(bottom = 4.dp)
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .height(38.dp)
                        .background(palette.heroBorder.copy(alpha = 0.6f))
                )
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = 16.dp)
                ) {
                    Text(
                        text = stringResource(R.string.qibla_hero_distance_label).uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.2.sp,
                        color = palette.heroMuted
                    )
                    Text(
                        text = distanceKm?.let {
                            stringResource(R.string.qibla_distance_value, formatKilometres(it))
                        } ?: "—",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = palette.heroText
                    )
                }
            }
        }
    }
}

@Composable
private fun LiveBadge(palette: QiblaCompassPalette, headingAvailable: Boolean) {
    Surface(
        shape = RoundedCornerShape(50),
        color = palette.heroText.copy(alpha = 0.08f)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(if (headingAvailable) palette.gold else palette.heroMuted)
            )
            Text(
                text = stringResource(
                    if (headingAvailable) R.string.qibla_live_label
                    else R.string.qibla_hero_bearing_label
                ).uppercase(),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp,
                color = palette.heroText.copy(alpha = 0.85f)
            )
        }
    }
}

@Composable
private fun AlignedBadge(palette: QiblaCompassPalette) {
    Surface(
        shape = RoundedCornerShape(50),
        color = palette.gold
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Check,
                contentDescription = null,
                tint = palette.heroBottom,
                modifier = Modifier.size(13.dp)
            )
            Text(
                text = stringResource(R.string.qibla_on_qibla).uppercase(),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp,
                color = palette.heroBottom
            )
        }
    }
}

/**
 * Turn-by-turn guidance strip. Shows the live angular error and which way to rotate the phone.
 */
@Composable
internal fun QiblaGuidanceBanner(
    turnDegrees: Float?,
    isAligned: Boolean,
    sensorAvailable: Boolean,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val container by animateColorAsState(
        targetValue = when {
            isAligned -> scheme.primaryContainer
            !sensorAvailable -> scheme.surfaceVariant
            else -> scheme.secondaryContainer
        },
        animationSpec = tween(400),
        label = "qibla-banner-container"
    )
    val content = when {
        !sensorAvailable -> scheme.onSurfaceVariant
        isAligned -> scheme.onPrimaryContainer
        else -> scheme.onSecondaryContainer
    }
    val roundedTurn = turnDegrees?.roundToInt()?.rem(360)
    val title = when {
        !sensorAvailable -> stringResource(R.string.qibla_sensor_unavailable_title)
        isAligned -> stringResource(R.string.qibla_facing)
        turnDegrees == null -> stringResource(R.string.qibla_aligning)
        turnDegrees > 0f -> stringResource(R.string.qibla_turn_right, abs(roundedTurn ?: 0))
        else -> stringResource(R.string.qibla_turn_left, abs(roundedTurn ?: 0))
    }
    val subtitle = when {
        !sensorAvailable -> stringResource(R.string.qibla_sensor_unavailable_subtitle)
        isAligned -> stringResource(R.string.qibla_facing_subtitle)
        else -> stringResource(R.string.qibla_turn_hint)
    }
    val icon = when {
        !sensorAvailable -> Icons.Rounded.RotateRight
        isAligned -> Icons.Rounded.Check
        (turnDegrees ?: 0f) > 0f -> Icons.Rounded.RotateRight
        else -> Icons.Rounded.RotateLeft
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = container
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = content.copy(alpha = 0.12f)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = content,
                    modifier = Modifier
                        .padding(9.dp)
                        .size(22.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                AnimatedContent(
                    targetState = title,
                    transitionSpec = {
                        (fadeIn(tween(200)) + slideInVertically(tween(240)) { it / 3 })
                            .togetherWith(fadeOut(tween(140)) + slideOutVertically(tween(160)) { -it / 3 })
                    },
                    label = "qibla-banner-title"
                ) { animatedTitle ->
                    Text(
                        text = animatedTitle,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = content
                    )
                }
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = content.copy(alpha = 0.78f)
                )
            }
            if (sensorAvailable) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = content.copy(alpha = 0.10f)
                ) {
                    Text(
                        text = if (isAligned) "0°" else "${abs(roundedTurn ?: 0)}°",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = content,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }
        }
    }
}

/** Compact metric tile used for compass health details. */
@Composable
internal fun QiblaMetricTile(
    label: String,
    value: String,
    caption: String?,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        color = scheme.surface,
        border = androidx.compose.foundation.BorderStroke(
            width = 1.dp,
            color = scheme.outline.copy(alpha = 0.14f)
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 11.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.8.sp,
                color = scheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = scheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (caption != null) {
                Text(
                    text = caption,
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onSurfaceVariant.copy(alpha = 0.8f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
internal fun QiblaHintRow(
    text: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    modifier: Modifier = Modifier,
    container: Color = MaterialTheme.colorScheme.surfaceVariant,
    content: Color = MaterialTheme.colorScheme.onSurfaceVariant,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = container
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = content,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = text,
                style = MaterialTheme.typography.bodySmall,
                color = content,
                textAlign = TextAlign.Start
            )
        }
    }
}

internal fun formatKilometres(kilometres: Double): String {
    val rounded = kilometres.roundToInt()
    val digits = rounded.toString()
    val builder = StringBuilder()
    digits.forEachIndexed { index, character ->
        if (index > 0 && (digits.length - index) % 3 == 0) builder.append(',')
        builder.append(character)
    }
    return builder.toString()
}
