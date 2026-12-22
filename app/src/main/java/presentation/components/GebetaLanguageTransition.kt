package com.gebetabirr.ethiopia.presentation.components

import android.content.Context
import android.content.ContextWrapper
import android.content.res.Configuration
import android.content.res.Resources
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gebetabirr.ethiopia.R
import java.util.Locale

private data class LanguageChoice(
    val tag: String,
    val shortNameRes: Int,
    val displayNameRes: Int
)

private val LanguageChoices = listOf(
    LanguageChoice(
        tag = "en",
        shortNameRes = R.string.language_english_code,
        displayNameRes = R.string.language_english_name
    ),
    LanguageChoice(
        tag = "am",
        shortNameRes = R.string.language_amharic_code,
        displayNameRes = R.string.language_amharic_name
    )
)

/** A two-option language selector with a spring-sliding active capsule. */
@Composable
fun GebetaLanguageToggle(
    selectedLanguageTag: String,
    onLanguageSelected: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val selectedTag = normalizeGebetaLanguageTag(selectedLanguageTag)
    val selectedIndex = LanguageChoices.indexOfFirst { it.tag == selectedTag }.coerceAtLeast(0)
    val selectedName = stringResource(
        if (selectedTag == "am") {
            R.string.language_amharic_accessible_name
        } else {
            R.string.language_english_accessible_name
        }
    )
    val languageAnnouncement = stringResource(
        R.string.language_selection_announcement,
        selectedName
    )
    val colorScheme = MaterialTheme.colorScheme
    val indicatorColorTarget = if (selectedTag == "am") {
        colorScheme.secondaryContainer
    } else {
        colorScheme.primaryContainer
    }
    val indicatorColor by animateColorAsState(
        targetValue = indicatorColorTarget,
        animationSpec = tween(180),
        label = "language-toggle-indicator-color"
    )
    val hapticFeedback = LocalHapticFeedback.current

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(56.dp)
            .clip(RoundedCornerShape(28.dp))
            .background(colorScheme.surfaceVariant.copy(alpha = 0.62f))
            .padding(4.dp)
            .semantics {
                stateDescription = languageAnnouncement
                liveRegion = LiveRegionMode.Polite
            }
    ) {
        val optionWidth = maxWidth / LanguageChoices.size.toFloat()
        val indicatorOffset by animateDpAsState(
            targetValue = optionWidth * selectedIndex.toFloat(),
            animationSpec = spring(dampingRatio = 0.78f, stiffness = 380f),
            label = "language-toggle-indicator-offset"
        )

        Box(
            modifier = Modifier
                .offset(x = indicatorOffset)
                .width(optionWidth)
                .fillMaxHeight()
                .clip(RoundedCornerShape(24.dp))
                .background(indicatorColor)
        )

        Row(Modifier.fillMaxSize().selectableGroup()) {
            LanguageChoices.forEach { choice ->
                val selected = choice.tag == selectedTag
                val interactionSource = remember(choice.tag) { MutableInteractionSource() }
                val pressed by interactionSource.collectIsPressedAsState()
                val pressedScale by animateFloatAsState(
                    targetValue = if (pressed) 0.985f else 1f,
                    animationSpec = spring(dampingRatio = 0.78f, stiffness = 520f),
                    label = "language-toggle-press-scale-${choice.tag}"
                )
                val contentColorTarget = when {
                    !selected -> colorScheme.onSurfaceVariant
                    choice.tag == "am" -> colorScheme.onSecondaryContainer
                    else -> colorScheme.onPrimaryContainer
                }
                val contentColor by animateColorAsState(
                    targetValue = contentColorTarget,
                    animationSpec = tween(160),
                    label = "language-toggle-content-color-${choice.tag}"
                )

                Row(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .graphicsLayer {
                            scaleX = pressedScale
                            scaleY = pressedScale
                        }
                        .selectable(
                            selected = selected,
                            role = Role.RadioButton,
                            interactionSource = interactionSource,
                            indication = null,
                            onClick = {
                                if (!selected) {
                                    hapticFeedback.performHapticFeedback(
                                        HapticFeedbackType.TextHandleMove
                                    )
                                    onLanguageSelected(choice.tag)
                                }
                            }
                        )
                        .padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = stringResource(choice.shortNameRes),
                        style = MaterialTheme.typography.labelLarge.copy(lineHeight = 20.sp),
                        color = contentColor,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = stringResource(choice.displayNameRes),
                        style = MaterialTheme.typography.labelMedium.copy(lineHeight = 20.sp),
                        color = contentColor,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

/** Fades localized content between language tags with a short directional scale-and-slide. */
@Composable
fun GebetaLocaleTransitionContainer(
    languageTag: String,
    modifier: Modifier = Modifier,
    content: @Composable (activeLanguageTag: String) -> Unit
) {
    val normalizedTarget = normalizeGebetaLanguageTag(languageTag)
    val transitionState = remember {
        MutableTransitionState(normalizedTarget)
    }
    SideEffect {
        transitionState.targetState = normalizedTarget
    }
    LocaleAnimatedContent(
        transitionState = transitionState,
        modifier = modifier,
        content = content
    )
}

/** Provides the locale for the app's existing navigation tree without recreating its Activity. */
@Composable
internal fun GebetaLocaleContextProvider(
    languageTag: String,
    content: @Composable () -> Unit
) {
    ProvideGebetaLocale(languageTag = languageTag, content = content)
}

private val LanguageTransitionOffset = 6.dp

@Composable
private fun LocaleAnimatedContent(
    transitionState: MutableTransitionState<String>,
    modifier: Modifier,
    content: @Composable (activeLanguageTag: String) -> Unit
) {
    val slideOffsetPx = with(androidx.compose.ui.platform.LocalDensity.current) {
        LanguageTransitionOffset.roundToPx()
    }

    AnimatedContent(
        targetState = transitionState.targetState,
        modifier = modifier,
        transitionSpec = {
            val direction = if (targetState == "am") 1 else -1
            (
                fadeIn(animationSpec = tween(200)) +
                    slideInVertically(
                        initialOffsetY = { slideOffsetPx },
                        animationSpec = tween(320, easing = FastOutSlowInEasing)
                    ) +
                    slideInHorizontally(
                        initialOffsetX = { -direction * slideOffsetPx },
                        animationSpec = tween(320, easing = FastOutSlowInEasing)
                    ) +
                    scaleIn(
                        initialScale = 0.98f,
                        animationSpec = tween(320, easing = FastOutSlowInEasing)
                    )
                ) togetherWith (
                fadeOut(animationSpec = tween(140)) +
                    slideOutVertically(
                        targetOffsetY = { slideOffsetPx },
                        animationSpec = tween(140, easing = FastOutSlowInEasing)
                    ) +
                    slideOutHorizontally(
                        targetOffsetX = { direction * slideOffsetPx },
                        animationSpec = tween(140, easing = FastOutSlowInEasing)
                    ) +
                    scaleOut(
                        targetScale = 0.98f,
                        animationSpec = tween(140, easing = FastOutSlowInEasing)
                    )
                )
        },
        contentAlignment = Alignment.TopStart,
        label = "gebeta-locale-transition"
    ) { activeLanguageTag ->
        ProvideGebetaLocale(languageTag = activeLanguageTag) {
            content(activeLanguageTag)
        }
    }
}

@Composable
private fun ProvideGebetaLocale(
    languageTag: String,
    content: @Composable () -> Unit
) {
    val normalizedTag = normalizeGebetaLanguageTag(languageTag)
    val baseContext = LocalContext.current
    val baseConfiguration = LocalConfiguration.current
    val localizedConfiguration = remember(baseConfiguration, normalizedTag) {
        val locale = Locale.forLanguageTag(normalizedTag)
        Configuration(baseConfiguration).apply {
            setLocale(locale)
            setLayoutDirection(locale)
        }
    }
    val localizedContext = remember(baseContext, localizedConfiguration) {
        GebetaLocaleContextWrapper(
            base = baseContext,
            localeContext = baseContext.createConfigurationContext(localizedConfiguration)
        )
    }

    CompositionLocalProvider(
        LocalConfiguration provides localizedConfiguration,
        LocalContext provides localizedContext,
        content = content
    )
}

private class GebetaLocaleContextWrapper(
    base: Context,
    private val localeContext: Context
) : ContextWrapper(base) {
    override fun getResources(): Resources = localeContext.resources
}

internal fun normalizeGebetaLanguageTag(languageTag: String): String =
    if (languageTag.trim().lowercase(Locale.ROOT).substringBefore('-') == "am") "am" else "en"

@Composable
internal fun GebetaLocaleTransitionPreviewContainer(
    initialLanguageTag: String,
    targetLanguageTag: String,
    modifier: Modifier = Modifier,
    content: @Composable (activeLanguageTag: String) -> Unit
) {
    val initialTag = normalizeGebetaLanguageTag(initialLanguageTag)
    val targetTag = normalizeGebetaLanguageTag(targetLanguageTag)
    val direction = if (targetTag == "am") 1f else -1f
    val offsetPx = with(androidx.compose.ui.platform.LocalDensity.current) {
        LanguageTransitionOffset.toPx() / 2f
    }

    Box(modifier = modifier) {
        ProvideGebetaLocale(languageTag = initialTag) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        alpha = 0.32f
                        translationX = direction * offsetPx
                        translationY = offsetPx
                        scaleX = 0.99f
                        scaleY = 0.99f
                    }
            ) {
                content(initialTag)
            }
        }
        ProvideGebetaLocale(languageTag = targetTag) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        alpha = 0.52f
                        translationX = -direction * offsetPx
                        translationY = offsetPx
                        scaleX = 0.99f
                        scaleY = 0.99f
                    }
            ) {
                content(targetTag)
            }
        }
    }
}
