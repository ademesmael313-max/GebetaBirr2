package com.gebetabirr.ethiopia.presentation.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.gebetabirr.ethiopia.domain.model.BankInfo
import androidx.compose.foundation.Image

@Composable
fun BankLogoImage(
    bankInfo: BankInfo,
    size: Dp = 40.dp,
    modifier: Modifier = Modifier,
    imageModifier: Modifier = Modifier
) {
    val brandColor = try {
        Color(android.graphics.Color.parseColor(bankInfo.brandColorHex))
    } catch (e: Exception) {
        MaterialTheme.colorScheme.primary
    }

    val tileShape = RoundedCornerShape(size * 0.28f)

    Box(
        modifier = modifier
            .size(size)
            .clip(tileShape)
            // Official bank artwork is commonly designed for a white field; keep it legible
            // in both light and dark app themes.
            .background(Color.White)
            .border(1.dp, brandColor.copy(alpha = 0.28f), tileShape),
        contentAlignment = Alignment.Center
    ) {
        Image(
            painter = painterResource(id = bankInfo.logoResId),
            contentDescription = bankInfo.name,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxSize()
                .padding(size * 0.09f)
                .then(imageModifier)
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