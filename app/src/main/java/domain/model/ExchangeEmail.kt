package com.gebetabirr.ethiopia.domain.model

/** Transient Gmail message content. This object is never persisted. */
data class ExchangeEmail(
    val sender: String,
    val subject: String,
    val body: String,
    val receivedAtEpochMs: Long
)
