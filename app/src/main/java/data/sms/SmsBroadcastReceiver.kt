package com.gebetabirr.ethiopia.data.sms

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import android.util.Log
import com.gebetabirr.ethiopia.data.local.datastore.UserPreferences
import com.gebetabirr.ethiopia.data.registry.BankRegistry
import com.gebetabirr.ethiopia.domain.model.TransactionType
import com.gebetabirr.ethiopia.domain.repository.FinanceRepository
import com.gebetabirr.ethiopia.util.NotificationHelper
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import javax.inject.Inject

private data class BroadcastSmsReview(
    val sender: String,
    val body: String,
    val timestamp: Long,
    val reason: String,
    val suggestedType: TransactionType? = null,
    val suggestedAmount: Double? = null
)

@AndroidEntryPoint
class SmsBroadcastReceiver : BroadcastReceiver() {

    @Inject lateinit var parser: EthiopianSmsParser
    @Inject lateinit var mobileBalanceParser: MobileBalanceParser
    @Inject lateinit var repository: FinanceRepository
    @Inject lateinit var prefs: UserPreferences

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return

        val messages = Telephony.Sms.Intents.getMessagesFromIntent(intent)
        if (messages.isNullOrEmpty()) return

        val grouped = messages.groupBy { it.originatingAddress ?: "" }

        val pendingResult = goAsync()

        scope.launch {
            try {
                var demoCleared = false
                val reviewMessages = mutableListOf<BroadcastSmsReview>()
                for ((sender, parts) in grouped) {
                    if (sender.isBlank()) continue
                    val fullBody = parts.joinToString("") { it.messageBody ?: "" }
                    val timestamp = parts.first().timestampMillis
                    val mobileBalance = mobileBalanceParser.parseSms(sender, fullBody, timestamp)
                    if (mobileBalance != null) {
                        prefs.saveMobileBalanceSnapshot(mobileBalance)
                        Log.d("SmsReceiver", "Captured ${mobileBalance.network.name} balance")
                        continue
                    }
                    if (mobileBalanceParser.isMobileServiceBalanceMessage(sender, fullBody)) continue
                    if (BankRegistry.shouldIgnoreSmsSender(sender)) continue

                    val parsed = parser.parse(sender, fullBody, timestamp)
                    if (parsed != null) {
                        val missingDirection = parsed.transactionAmount != null && parsed.transactionType == null
                        val missingAmount = parsed.transactionType != null && parsed.transactionAmount == null
                        val reviewReason = parsed.reviewReason ?: when {
                            missingDirection -> "Transaction amount found, but debit or credit direction was unclear."
                            missingAmount -> "Transaction direction found, but amount could not be read."
                            else -> null
                        }
                        if (reviewReason != null) {
                            reviewMessages += BroadcastSmsReview(
                                sender = sender,
                                body = fullBody,
                                timestamp = timestamp,
                                reason = reviewReason,
                                suggestedType = parsed.transactionType,
                                suggestedAmount = parsed.transactionAmount
                            )
                        }
                        // A real message replaces the built-in samples instead of mixing them.
                        if (!demoCleared) {
                            if (prefs.isDemoDataLoaded() ||
                                DemoSmsSeeder.isDemoOnly(repository.getAccountSnapshot())
                            ) {
                                repository.deleteAllData()
                                prefs.setDemoDataLoaded(false)
                            }
                            demoCleared = true
                        }
                        repository.processParsedSms(parsed)
                        NotificationHelper.showBalanceUpdate(
                            context,
                            parsed.bankCode,
                            parsed.balance,
                            parsed.transactionType.takeIf { parsed.reviewReason == null },
                            parsed.transactionAmount.takeIf { parsed.reviewReason == null }
                        )
                        Log.d("SmsReceiver", "Processed SMS from ${parsed.bankCode}")
                    } else if (
                        (BankRegistry.findBySender(sender) != null ||
                            BankRegistry.allBanks.any { bank ->
                                bank.senderIds.any { alias -> fullBody.contains(alias, ignoreCase = true) }
                            }) && parser.looksLikeFinancialMessage(fullBody)
                    ) {
                        reviewMessages += BroadcastSmsReview(
                            sender = sender,
                            body = fullBody,
                            timestamp = timestamp,
                            reason = "Financial SMS could not be parsed automatically."
                        )
                    }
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
            } finally {
                pendingResult.finish()
            }
        }
    }
}
