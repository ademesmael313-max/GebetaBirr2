package com.gebetabirr.ethiopia.presentation.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.gebetabirr.ethiopia.R

private val GebetaCream = Color(0xFFF5F4EE)
private val GebetaTerracotta = Color(0xFF9E5838)

/**
 * Compact square brand tile displaying the Gebeta emblem mark on its signature warm cream canvas.
 */
@Composable
fun GebetaMarkBadge(
    size: Dp = 46.dp,
    cornerRadius: Dp = 15.dp,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(cornerRadius)
    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(GebetaCream)
            .border(1.dp, GebetaTerracotta.copy(alpha = 0.18f), shape),
        contentAlignment = Alignment.Center
    ) {
        Image(
            painter = painterResource(id = R.drawable.ic_logo_gebeta_mark),
            contentDescription = stringResource(R.string.app_name),
            modifier = Modifier.size(size * 0.72f)
        )
    }
}

/**
 * Full brand lockup plaque displaying the Gebeta emblem mark above the GEBETA wordmark.
 */
@Composable
fun GebetaLockupCard(
    logoHeight: Dp = 104.dp,
    cornerRadius: Dp = 26.dp,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(cornerRadius)
    Box(
        modifier = modifier
            .clip(shape)
            .background(GebetaCream)
            .border(1.dp, GebetaTerracotta.copy(alpha = 0.16f), shape)
            .padding(horizontal = 24.dp, vertical = 18.dp),
        contentAlignment = Alignment.Center
    ) {
        Image(
            painter = painterResource(id = R.drawable.ic_logo_gebeta_full),
            contentDescription = stringResource(R.string.app_name),
            modifier = Modifier
                .height(logoHeight)
                .aspectRatio(160f / 140f)
        )
    }
}
