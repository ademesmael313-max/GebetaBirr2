package com.gebetabirr.ethiopia.presentation.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.material3.Text
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription

/**
 * Renders a formatted amount with a compact vertical roll on changing digits. Punctuation stays
 * still, so separators remain easy to read while the number updates. The visual digit slots are
 * replaced by one accessibility description containing the complete formatted value.
 */
@Composable
fun RollingNumberText(
    text: String,
    style: TextStyle,
    modifier: Modifier = Modifier
) {
    val stableDigitStyle = style.copy(fontFeatureSettings = "tnum")
    Row(
        modifier = modifier.clearAndSetSemantics { contentDescription = text },
        verticalAlignment = Alignment.Bottom
    ) {
        text.forEachIndexed { index, character ->
            if (character.isDigit()) {
                Box(modifier = Modifier.clipToBounds()) {
                    AnimatedContent(
                        targetState = character,
                        transitionSpec = {
                            val movingUp = targetState >= initialState
                            (slideInVertically(
                                animationSpec = tween(280, easing = FastOutSlowInEasing),
                                initialOffsetY = { height -> if (movingUp) height else -height }
                            ) + fadeIn(animationSpec = tween(170))) togetherWith
                                (slideOutVertically(
                                    animationSpec = tween(280, easing = FastOutSlowInEasing),
                                    targetOffsetY = { height -> if (movingUp) -height else height }
                                ) + fadeOut(animationSpec = tween(150)))
                        },
                        label = "rolling-digit-$index"
                    ) { digit ->
                        Text(
                            text = digit.toString(),
                            style = stableDigitStyle,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Clip
                        )
                    }
                }
            } else {
                Text(
                    text = character.toString(),
                    style = stableDigitStyle,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Clip
                )
            }
        }
    }
}
