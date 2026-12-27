package com.gebetabirr.ethiopia.data.notifications

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.gebetabirr.ethiopia.data.local.datastore.UserPreferences
import com.gebetabirr.ethiopia.data.registry.BankRegistry
import com.gebetabirr.ethiopia.data.sms.EthiopianSmsParser
import com.gebetabirr.ethiopia.data.sms.SmsMessageIdentity
import com.gebetabirr.ethiopia.domain.repository.FinanceRepository
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Optional, user-granted notification capture. Alerts are parsed and stored locally only; no
 * notification content is sent to a network service. System notification access is required.
 */
@AndroidEntryPoint
class TransactionNotificationListener : NotificationListenerService() {

    @Inject lateinit var parser: EthiopianSmsParser
    @Inject lateinit var repository: FinanceRepository
    @Inject lateinit var preferences: UserPreferences

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        if (sbn.packageName == packageName) return
        val notification = sbn.notification ?: return
        val extras = notification.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
        val messagingMessage = extras.getParcelableArray(Notification.EXTRA_MESSAGES)
            ?.let { parcels ->
                Notification.MessagingStyle.Message.getMessagesFromBundleArray(parcels)
            }
            ?.filter { !it.text.isNullOrBlank() }
            ?.maxByOrNull { it.timestamp }
        val bigText = messagingMessage?.text?.toString()
            ?: extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()
        val subText = extras.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString()
        val message = SmsMessageIdentity.notificationBody(bigText, text, subText).take(4_000)
        val timestamp = SmsMessageIdentity.notificationMessageTime(
            notificationWhen = messagingMessage?.timestamp ?: notification.`when`,
            notificationPostedAt = sbn.postTime
        )
        if (message.isBlank() || BankRegistry.shouldIgnoreSmsSender(title)) return

        scope.launch {
            if (!preferences.isNotificationCaptureEnabled.first()) return@launch
            val bank = BankRegistry.findBySender(title)
                ?: BankRegistry.findBySender(sbn.packageName)
                ?: BankRegistry.findBySender(message)
                ?: return@launch
            val alias = bank.senderIds
                .sortedByDescending { it.length }
                .firstOrNull { alias ->
                    title.contains(alias, ignoreCase = true) ||
                        sbn.packageName.contains(alias, ignoreCase = true) ||
                        message.contains(alias, ignoreCase = true)
                }
                ?: bank.senderIds.firstOrNull()
                ?: return@launch
            if (BankRegistry.shouldIgnoreSmsSender(alias) || !parser.looksLikeFinancialMessage(message)) {
                return@launch
            }

            val parsed = parser.parse(alias, message, timestamp)
            if (parsed == null) {
                repository.enqueueSmsForReview(
                    sender = alias,
                    body = message,
                    timestamp = timestamp,
                    reason = "Financial notification could not be parsed automatically."
                )
                return@launch
            }

            val missingDirection = parsed.transactionAmount != null && parsed.transactionType == null
            val missingAmount = parsed.transactionType != null && parsed.transactionAmount == null
            val reviewReason = parsed.reviewReason ?: when {
                missingDirection -> "Transaction amount found, but debit or credit direction was unclear."
                missingAmount -> "Transaction direction found, but amount could not be read."
                else -> null
            }
            if (reviewReason != null) {
                repository.enqueueSmsForReview(
                    sender = alias,
                    body = message,
                    timestamp = timestamp,
                    reason = reviewReason,
                    suggestedType = parsed.transactionType,
                    suggestedAmount = parsed.transactionAmount
                )
            }
            repository.processParsedSms(parsed)
        }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }
}
