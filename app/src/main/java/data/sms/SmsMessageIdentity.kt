package com.gebetabirr.ethiopia.data.sms

import java.security.MessageDigest
import java.util.Locale

/** A single SMS part as delivered by Android's multipart SMS broadcast. */
internal data class SmsMessagePart(
    val sender: String,
    val body: String,
    val timestamp: Long
)

/** One assembled message from a sender's parts. */
internal data class AssembledSmsMessage(
    val sender: String,
    val body: String,
    val timestamp: Long
)

/**
 * Shared identity and source-time rules for the three SMS ingestion paths.
 *
 * Keep the complete message body in the identity: references and running balances are important
 * evidence that two same-amount payments are different transactions. When a bank reference is
 * present, it can safely bridge the receive-time timestamp stored by older app versions and the
 * service-center timestamp used by newer versions. Without a reference, the timestamp remains
 * part of the fingerprint and duplicate window stays deliberately short.
 */
internal object SmsMessageIdentity {
    const val SAME_EVENT_WINDOW_MILLIS = 5_000L
    const val LEGACY_REFERENCE_WINDOW_MILLIS = 24 * 60 * 60 * 1_000L

    private val explicitReference = Regex(
        """(?i)\b(?:ref(?:erence)?|transaction\s*(?:id|no\.?|number)|txn\s*(?:id|no\.?|number)|rrn)\s*(?:(?:no\.?|number|id)\s*)?[:#=.-]?\s*(?=[a-z0-9/_-]*\d)[a-z0-9][a-z0-9/_-]{2,}\b"""
    )

    /** Prefer the operator/service-center sent time; DATE is only the received-time fallback. */
    fun inboxMessageTime(dateSent: Long?, dateReceived: Long): Long =
        dateSent?.takeIf { it > 0L } ?: dateReceived

    /** Prefer the source event time, falling back to Android's notification post time. */
    fun notificationMessageTime(notificationWhen: Long?, notificationPostedAt: Long): Long =
        notificationWhen?.takeIf { it > 0L } ?: notificationPostedAt

    /**
     * Select notification message text without mixing the app/contact title into the SMS body.
     * The title is used separately to resolve the sender and bank.
     */
    fun notificationBody(bigText: String?, text: String?, subText: String?): String =
        sequenceOf(bigText, text, subText)
            .mapNotNull { it?.trim()?.takeIf(String::isNotEmpty) }
            .firstOrNull()
            .orEmpty()

    /**
     * Assemble SMS segments in broadcast order. Android supplies all PDUs for a multipart message
     * together; use the first part's service-center time, as the old receiver did.
     */
    fun assembleMultipart(parts: List<SmsMessagePart>): List<AssembledSmsMessage> =
        parts.groupBy { it.sender }
            .map { (sender, senderParts) ->
                AssembledSmsMessage(
                    sender = sender,
                    body = senderParts.joinToString(separator = "") { it.body },
                    timestamp = senderParts.first().timestamp
                )
            }

    /** A bounded time window for matching exact, strongly identified old transaction rows. */
    fun duplicateWindowMillis(body: String): Long =
        if (hasExplicitReference(body)) LEGACY_REFERENCE_WINDOW_MILLIS
        else SAME_EVENT_WINDOW_MILLIS

    /**
     * A deterministic review fingerprint. Explicit bank references use a 24-hour time bucket to
     * bridge receive-time/send-time differences while keeping the fingerprint from colliding
     * forever. Generic messages retain their exact event time.
     */
    fun fingerprint(bankCode: String, body: String, timestamp: Long): String {
        val identityTime = if (hasExplicitReference(body)) {
            (timestamp / LEGACY_REFERENCE_WINDOW_MILLIS).toString()
        } else {
            timestamp.toString()
        }
        val identity = listOf(
            bankCode.trim().uppercase(Locale.ROOT),
            normalizeBody(body),
            identityTime
        ).joinToString("|")
        return MessageDigest.getInstance("SHA-256")
            .digest(identity.toByteArray(Charsets.UTF_8))
            .joinToString("") { byte ->
                (byte.toInt() and 0xff).toString(16).padStart(2, '0')
            }
    }

    private fun hasExplicitReference(body: String): Boolean =
        explicitReference.containsMatchIn(normalizeBody(body))

    private fun normalizeBody(body: String): String =
        body.replace(Regex("\\s+"), " ").trim()
}
