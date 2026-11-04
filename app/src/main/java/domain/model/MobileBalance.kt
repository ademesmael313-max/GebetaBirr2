package com.gebetabirr.ethiopia.domain.model

/** Mobile networks whose airtime/package balances are read from USSD or matching SMS replies. */
enum class MobileNetwork(
    val storageKey: String,
    val displayName: String,
    val ussdCode: String
) {
    ETHIO_TELECOM("ethio_telecom", "Ethio Telecom", "*804#"),
    SAFARICOM("safaricom", "Safaricom", "*704#")
}

enum class MobileBalanceKind {
    AIRTIME,
    DATA,
    VOICE,
    SMS,
    BONUS
}

enum class MobileBalanceUnit(val symbol: String) {
    ETB("ETB"),
    GB("GB"),
    MB("MB"),
    KB("KB"),
    MINUTES("min"),
    SMS("SMS")
}

enum class MobileBalanceFeedback {
    PERMISSION_REQUIRED,
    UNSUPPORTED,
    UNAVAILABLE,
    REQUEST_FAILED,
    UNRECOGNIZED_RESPONSE,
    MANUAL_DIAL
}

data class MobileBalanceMetric(
    val kind: MobileBalanceKind,
    val amount: Double,
    val unit: MobileBalanceUnit
)

data class MobileBalanceSnapshot(
    val network: MobileNetwork,
    val metrics: List<MobileBalanceMetric>,
    val updatedAtEpochMs: Long
)
