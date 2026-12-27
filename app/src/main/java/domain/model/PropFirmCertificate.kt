package com.gebetabirr.ethiopia.domain.model

/** A user-selected PDF or image linked to a prop firm through Android's document picker. */
data class PropFirmCertificate(
    val id: Long = 0L,
    val firmCode: String,
    /** Persisted Storage Access Framework URI; the document itself is not uploaded or copied. */
    val uri: String,
    val displayName: String,
    val mimeType: String,
    val importedAt: Long
)
