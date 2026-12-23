package com.gebetabirr.ethiopia.presentation.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.animateColor
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDp
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.gebetabirr.ethiopia.R
import com.gebetabirr.ethiopia.presentation.theme.GebetaBirrTheme
import com.gebetabirr.ethiopia.presentation.theme.defaultEffects
import com.gebetabirr.ethiopia.presentation.theme.defaultSpatial
import com.gebetabirr.ethiopia.presentation.theme.fastEffects

object MorphingEntryActionTypes {
    const val MANUAL = "manual"
    const val TRANSFER = "transfer"
    const val RECEIPT = "receipt"
}

object MorphingEntrySheetKeys {
    fun forAction(actionType: String): String = "gebeta_morphing_entry_${actionType.lowercase()}"
}

@Composable
fun DraftFieldHighlight(
    highlighted: Boolean,
    content: @Composable () -> Unit
) {
    val highlightColor by animateColorAsState(
        targetValue = if (highlighted) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.68f)
        } else {
            Color.Transparent
        },
        animationSpec = defaultEffects(),
        label = "voice-prefill-field-highlight"
    )
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = highlightColor
    ) {
        Box(modifier = Modifier.fillMaxWidth().padding(3.dp)) {
            content()
        }
    }
}

/**
 * Sheet container whose bounds are paired with its originating quick-action pill. The sheet is a
 * local overlay (rather than a platform bottom-sheet window) so shared bounds can span both ends.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun GebetaMorphingEntrySheet(
    visible: Boolean,
    actionType: String,
    title: String,
    actionIcon: ImageVector,
    sharedTransition: SharedCardTransitionContext?,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable (fieldsVisible: Boolean) -> Unit
) {
    val colorScheme = MaterialTheme.colorScheme
    val maxSheetHeight = androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp.dp * 0.92f
    val dismissDescription = stringResource(R.string.dismiss_entry_sheet)
    val transferDisclaimer = stringResource(R.string.transfer_ledger_only_hint)

    BackHandler(enabled = visible, onBack = onDismiss)
    AnimatedVisibility(
        visible = visible,
        modifier = modifier.fillMaxSize(),
        enter = fadeIn(fastEffects()),
        exit = fadeOut(fastEffects()),
        label = "morphing-entry-sheet-visibility"
    ) {
        val sheetSpatialSpec = defaultSpatial<androidx.compose.ui.unit.Dp>()
        val sheetColorSpec = defaultEffects<Color>()
        val entryCornerRadius by transition.animateDp(
            transitionSpec = { sheetSpatialSpec },
            label = "entry-sheet-corner-radius"
        ) { state ->
            if (state == EnterExitState.Visible) 32.dp else 22.dp
        }
        val entrySheetColor by transition.animateColor(
            transitionSpec = { sheetColorSpec },
            label = "entry-sheet-container-color"
        ) { state ->
            if (state == EnterExitState.Visible) colorScheme.surface else colorScheme.surfaceVariant
        }
        val entrySheetElevation by transition.animateDp(
            transitionSpec = { sheetSpatialSpec },
            label = "entry-sheet-elevation"
        ) { state ->
            if (state == EnterExitState.Visible) 20.dp else 8.dp
        }
        val sheetTransition = sharedTransition?.let { transition ->
            SharedCardTransitionContext(
                sharedTransitionScope = transition.sharedTransitionScope,
                animatedVisibilityScope = this,
                keyNamespace = transition.keyNamespace
            )
        }
        Box(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(colorScheme.scrim.copy(alpha = 0.48f))
                    .clickable(role = Role.Button, onClick = onDismiss)
                    .semantics { contentDescription = dismissDescription }
            )
            Surface(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .heightIn(max = maxSheetHeight)
                    .sharedBoundsTransition(
                        transition = sheetTransition,
                        key = MorphingEntrySheetKeys.forAction(actionType),
                        clipShape = RectangleShape,
                        zIndexInOverlay = 3f
                    ),
                shape = RoundedCornerShape(
                    topStart = entryCornerRadius,
                    topEnd = entryCornerRadius,
                    bottomStart = 0.dp,
                    bottomEnd = 0.dp
                ),
                color = entrySheetColor,
                contentColor = colorScheme.onSurface,
                shadowElevation = entrySheetElevation
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = maxSheetHeight)
                        .padding(top = 16.dp, bottom = 12.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 22.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Surface(
                            modifier = Modifier.size(48.dp),
                            shape = RoundedCornerShape(15.dp),
                            color = colorScheme.primaryContainer,
                            contentColor = colorScheme.onPrimaryContainer
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = actionIcon,
                                    contentDescription = null,
                                    modifier = Modifier.size(23.dp)
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = title,
                                style = MaterialTheme.typography.titleLarge,
                                color = colorScheme.onSurface
                            )
                            if (actionType == MorphingEntryActionTypes.TRANSFER) {
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = transferDisclaimer,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false)
                            .clip(RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
                    ) {
                        content(true)
                    }
                }
            }
        }
    }
}

@Preview(showBackground = true, name = "Entry sheet · Light")
@Composable
private fun MorphingEntrySheetLightPreview() {
    MorphingEntrySheetPreview(themeMode = "light")
}

@Preview(showBackground = true, name = "Entry sheet · Dark")
@Composable
private fun MorphingEntrySheetDarkPreview() {
    MorphingEntrySheetPreview(themeMode = "dark")
}

@Composable
private fun MorphingEntrySheetPreview(themeMode: String) {
    GebetaBirrTheme(themeMode = themeMode) {
        Box(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
            GebetaMorphingEntrySheet(
                visible = true,
                actionType = MorphingEntryActionTypes.MANUAL,
                title = stringResource(R.string.add_manual_entry),
                actionIcon = Icons.Rounded.Edit,
                sharedTransition = null,
                onDismiss = {}
            ) { fieldsVisible ->
                PreviewManualEntryFields(fieldsVisible = fieldsVisible)
            }
        }
    }
}

@Composable
private fun PreviewManualEntryFields(fieldsVisible: Boolean) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 22.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = stringResource(R.string.voice_entry_privacy),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(stringResource(R.string.select_bank), style = MaterialTheme.typography.labelLarge)
        DraftFieldHighlight(highlighted = fieldsVisible) {
            Text(stringResource(R.string.transaction_type), modifier = Modifier.padding(12.dp))
        }
        DraftFieldHighlight(highlighted = fieldsVisible) {
            Text(stringResource(R.string.amount), modifier = Modifier.padding(12.dp))
        }
        DraftFieldHighlight(highlighted = fieldsVisible) {
            Text(stringResource(R.string.description), modifier = Modifier.padding(12.dp))
        }
        Text(stringResource(R.string.save), style = MaterialTheme.typography.labelLarge)
    }
}

@Preview(showBackground = true, name = "Voice-prefilled fields · Highlighted")
@Composable
private fun PrefilledFieldHighlightPreview() {
    GebetaBirrTheme(themeMode = "light") {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            DraftFieldHighlight(highlighted = true) {
                Text(
                    text = stringResource(R.string.amount),
                    modifier = Modifier.padding(14.dp),
                    style = MaterialTheme.typography.bodyLarge
                )
            }
            DraftFieldHighlight(highlighted = true) {
                Text(
                    text = stringResource(R.string.description),
                    modifier = Modifier.padding(14.dp),
                    style = MaterialTheme.typography.bodyLarge
                )
            }
        }
    }
}
