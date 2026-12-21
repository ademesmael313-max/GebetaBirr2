package com.gebetabirr.ethiopia.presentation.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle

/** Backwards-compatible wrapper. Prefer [GebetaOdometerText] for balance-aware displays. */
@Deprecated("Use GebetaOdometerText so hidden balances can be masked safely")
@Composable
fun RollingNumberText(
    text: String,
    style: TextStyle,
    modifier: Modifier = Modifier
) {
    GebetaOdometerText(
        formattedValue = text,
        isHidden = false,
        hiddenPlaceholder = "",
        style = style,
        modifier = modifier,
        color = style.color
    )
}
