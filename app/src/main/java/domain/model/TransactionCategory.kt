package com.gebetabirr.ethiopia.domain.model

/** Stable IDs for localized built-in categories. Uncategorized is represented by a null transaction tag. */
object TransactionCategoryIds {
    const val FOOD = "food"
    const val TRANSPORT = "transport"
    const val RENT = "rent"
    const val UTILITIES = "utilities"
    const val SHOPPING = "shopping"
    const val HEALTH = "health"
    const val SALARY = "salary"
    const val TRANSFER = "transfer"
    const val OTHER = "other"
    const val UNCATEGORIZED = "uncategorized"
    const val CUSTOM_PREFIX = "custom:"
    const val MAX_CUSTOM_NAME_LENGTH = 32
    const val MAX_NOTE_LENGTH = 240

    val defaultIds: Set<String> = setOf(
        FOOD,
        TRANSPORT,
        RENT,
        UTILITIES,
        SHOPPING,
        HEALTH,
        SALARY,
        TRANSFER,
        OTHER
    )
}

data class CustomTransactionTag(
    val id: String,
    val name: String
)

data class MonthlyCategoryBreakdownItem(
    val categoryId: String,
    val customName: String?,
    val totalEtb: Double,
    val transactionCount: Int,
    val shareFraction: Float
)
