package com.gebetabirr.ethiopia.presentation.components

/** Import milestones shown by [GebetaImportProgressRibbon]. */
enum class TakeoutImportPhase {
    READING_ARCHIVE,
    EXTRACTING_RECEIPTS,
    DEDUPLICATING,
    DONE
}

/** UI-facing state for the local Google Takeout import flow. */
sealed interface TakeoutImportUiState {
    /** The user has not granted the explicit local-import consent yet. */
    data object ConsentRequired : TakeoutImportUiState

    /** Consent is in place, but no import is currently running or awaiting a result. */
    data object Ready : TakeoutImportUiState

    data class Importing(
        val phase: TakeoutImportPhase,
        /** Overall visual progress in the inclusive range 0f..1f. */
        val progress: Float,
        val matchedCount: Int,
        val receiptCount: Int,
        val scannedCount: Int = 0
    ) : TakeoutImportUiState

    data class Completed(
        val accountsImported: Int,
        val eventsImported: Int,
        val paymentsImported: Int,
        val matchedCount: Int,
        val receiptCount: Int,
        val scannedCount: Int,
        val temporaryFilesCleaned: Boolean
    ) : TakeoutImportUiState

    data class Cancelled(
        val matchedCount: Int,
        val receiptCount: Int,
        val scannedCount: Int = 0,
        val temporaryFilesCleaned: Boolean
    ) : TakeoutImportUiState

    data class Error(
        val matchedCount: Int,
        val receiptCount: Int,
        val scannedCount: Int = 0,
        val temporaryFilesCleaned: Boolean
    ) : TakeoutImportUiState
}
