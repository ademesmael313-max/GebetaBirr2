package com.gebetabirr.ethiopia.presentation.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.gebetabirr.ethiopia.domain.model.BankInfo
import androidx.compose.foundation.Image

@Composable
fun BankLogoImage(
    bankInfo: BankInfo,
    size: Dp = 40.dp,
    modifier: Modifier = Modifier
) {
    val brandColor = try {
        Color(android.graphics.Color.parseColor(bankInfo.brandColorHex))
    } catch (e: Exception) {
        MaterialTheme.colorScheme.primary
    }

    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surface)
            .border(1.5.dp, brandColor.copy(alpha = 0.4f), CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Image(
            painter = painterResource(id = bankInfo.logoResId),
            contentDescription = bankInfo.name,
            modifier = Modifier.size(size * 0.85f)
        )
    }
}

@Composable
fun MiniBankLogo(
    bankInfo: BankInfo,
    size: Dp = 24.dp,
    modifier: Modifier = Modifier
) {
    BankLogoImage(bankInfo = bankInfo, size = size, modifier = modifier)
}