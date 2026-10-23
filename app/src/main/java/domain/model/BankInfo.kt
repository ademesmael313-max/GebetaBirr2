package com.gebetabirr.ethiopia.domain.model

import androidx.annotation.DrawableRes

data class BankInfo(
    val code: String,
    val name: String,
    val category: BankCategory,
    @DrawableRes val logoResId: Int,
    val brandColorHex: String,
    val senderIds: List<String>
)