package com.gebetabirr.ethiopia.data.sms

import android.content.Context
import android.provider.Telephony
import com.gebetabirr.ethiopia.data.local.datastore.UserPreferences
import com.gebetabirr.ethiopia.data.registry.BankRegistry
import com.gebetabirr.ethiopia.domain.model.ParsedSms
import com.gebetabirr.ethiopia.domain.model.TransactionType
import com.gebetabirr.ethiopia.domain.repository.FinanceRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/** Progress is indeterminate during header discovery, then determinate during candidate parsing. */
data class SmsInboxScanProgress(
    val progress: Float?,
    val matchedMessages: Int
)

private data class SmsInboxCandidate(
    val sender: String,
    val body: String,
    val timestamp: Long
)

private data class PendingSmsReview(
    val sender: String,
    val body: String,
    val timestamp: Long,
    val reason: String,
    val suggestedType: TransactionType? = null,
    val suggestedAmount: Double? = null
)

@Singleton
class SmsInboxScanner @Inject constructor(
    @ApplicationContext private val context: Context,
    private val parser: EthiopianSmsParser,
    private val repository: FinanceRepository,
    private val prefs: UserPreferences
) {
    suspend fun scanInbox(
        onProgress: (SmsInboxScanProgress) -> Unit = {}
    ): Int = withContext(Dispatchers.IO) {
        onProgress(SmsInboxScanProgress(progress = null, matchedMessages = 0))

        val candidates = mutableListOf<SmsInboxCandidate>()
        val knownSenders = BankRegistry.allBanks.flatMap { it.senderIds }
            .map { it.lowercase() }
            .toSet()
        val baseProjection = arrayOf(
            Telephony.Sms.ADDRESS,
            Telephony.Sms.BODY,
            Telephony.Sms.DATE
        )
        val projection = baseProjection + Telephony.Sms.DATE_SENT
        val orderBy = "${Telephony.Sms.DATE} DESC"
        val cursor = try {
            context.contentResolver.query(
                Telephony.Sms.Inbox.CONTENT_URI,
                projection,
                null,
                null,
                orderBy
            )
        } catch (_: SecurityException) {
            return@withContext 0
        } catch (_: IllegalArgumentException) {
            // DATE_SENT is standard but some OEM SMS providers omit it; retain DATE fallback.
            try {
                context.contentResolver.query(
                    Telephony.Sms.Inbox.CONTENT_URI,
                    baseProjection,
                    null,
                    null,
                    orderBy
                )
            } catch (_: SecurityException) {
                return@withContext 0
            }
        }

        // Header discovery intentionally stays indeterminate. Keep only likely financial SMS
        // for the second pass so progress can become determinate without retaining the full inbox.
        cursor?.use {
            val addressIdx = it.getColumnIndexOrThrow(Telephony.Sms.ADDRESS)
            val bodyIdx = it.getColumnIndexOrThrow(Telephony.Sms.BODY)
            val dateIdx = it.getColumnIndexOrThrow(Telephony.Sms.DATE)
            val dateSentIdx = it.getColumnIndex(Telephony.Sms.DATE_SENT)

            while (it.moveToNext()) {
                val sender = it.getString(addressIdx) ?: continue
                val body = it.getString(bodyIdx) ?: continue
                val dateReceived = it.getLong(dateIdx)
                val dateSent = if (dateSentIdx >= 0 && !it.isNull(dateSentIdx)) {
                    it.getLong(dateSentIdx)
                } else {
                    null
                }
                val timestamp = SmsMessageIdentity.inboxMessageTime(dateSent, dateReceived)
                if (CarrierBalanceSmsFilter.isServiceBalanceNotice(sender, body)) continue
                if (BankRegistry.shouldIgnoreSmsSender(sender)) continue

                // Use the same sender-ID resolver as the parser (including numeric short codes
                // such as Telebirr's 127 and country-prefixed variants).
                val isBankSender = BankRegistry.findBySender(sender) != null
                if (!isBankSender) {
                    val bodyLower = body.lowercase()
                    val hasBankKeyword = knownSenders.any { senderId -> bodyLower.contains(senderId) }
                    if (!hasBankKeyword) continue
                }
                candidates += SmsInboxCandidate(sender = sender, body = body, timestamp = timestamp)
            }
        }

        val parsedMessages = mutableListOf<ParsedSms>()
        val reviewMessages = mutableListOf<PendingSmsReview>()
        onProgress(SmsInboxScanProgress(progress = 0f, matchedMessages = 0))

        if (candidates.isEmpty()) {
            onProgress(SmsInboxScanProgress(progress = 1f, matchedMessages = 0))
            return@withContext 0
        }

        var matchedMessages = 0
        var lastProgressPercent = -1
        candidates.forEachIndexed { index, candidate ->
            val parsed = parser.parse(candidate.sender, candidate.body, candidate.timestamp)
            if (parsed != null) {
                parsedMessages.add(parsed)
                matchedMessages++
                val missingDirection = parsed.transactionAmount != null && parsed.transactionType == null
                val missingAmount = parsed.transactionType != null && parsed.transactionAmount == null
                val reviewReason = parsed.reviewReason ?: when {
                    missingDirection -> "Transaction amount found, but debit or credit direction was unclear."
                    missingAmount -> "Transaction direction found, but amount could not be read."
                    else -> null
                }
                if (reviewReason != null) {
                    reviewMessages += PendingSmsReview(
                        sender = candidate.sender,
                        body = candidate.body,
                        timestamp = candidate.timestamp,
                        reason = reviewReason,
                        suggestedType = parsed.transactionType,
                        suggestedAmount = parsed.transactionAmount
                    )
                }
            } else if (parser.looksLikeFinancialMessage(candidate.body)) {
                reviewMessages += PendingSmsReview(
                    sender = candidate.sender,
                    body = candidate.body,
                    timestamp = candidate.timestamp,
                    reason = "Financial SMS could not be parsed automatically."
                )
                matchedMessages++
            }

            val processed = index + 1
            val progressPercent = processed * 100 / candidates.size
            if (progressPercent != lastProgressPercent || processed == candidates.size) {
                // Leave the final settle for after persistence succeeds.
                val parsingFraction = processed.toFloat() / candidates.size * 0.94f
                onProgress(
                    SmsInboxScanProgress(
                        progress = parsingFraction,
                        matchedMessages = matchedMessages
                    )
                )
                lastProgressPercent = progressPercent
            }
        }

        if (parsedMessages.isEmpty()) {
            reviewMessages.forEach { review ->
                repository.enqueueSmsForReview(
                    review.sender,
                    review.body,
                    review.timestamp,
                    review.reason,
                    review.suggestedType,
                    review.suggestedAmount
                )
            }
            onProgress(SmsInboxScanProgress(progress = 1f, matchedMessages = matchedMessages))
            return@withContext reviewMessages.size
        }

        // Demo data must never be mixed with the user's real messages: the first real import
        // replaces it. Collecting the messages first guarantees we only clear demo data when
        // there is something real to put in its place.
        if (prefs.isDemoDataLoaded() || DemoSmsSeeder.isDemoOnly(repository.getAccountSnapshot())) {
            repository.deleteAllData()
            prefs.setDemoDataLoaded(false)
        }

        reviewMessages.forEach { review ->
            repository.enqueueSmsForReview(
                review.sender,
                review.body,
                review.timestamp,
                review.reason,
                review.suggestedType,
                review.suggestedAmount
            )
        }
        for (parsed in parsedMessages) {
            repository.processParsedSms(parsed)
        }
        repository.repairAccounts()
        val resultCount = parsedMessages.size + reviewMessages.size
        onProgress(SmsInboxScanProgress(progress = 1f, matchedMessages = matchedMessages))
        resultCount
    }
}
