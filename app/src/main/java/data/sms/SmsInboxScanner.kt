package com.gebetabirr.ethiopia.data.sms

import android.content.Context
import android.provider.Telephony
import com.gebetabirr.ethiopia.data.registry.BankRegistry
import com.gebetabirr.ethiopia.domain.repository.FinanceRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SmsInboxScanner @Inject constructor(
    @ApplicationContext private val context: Context,
    private val parser: EthiopianSmsParser,
    private val repository: FinanceRepository
) {
    suspend fun scanInbox(): Int = withContext(Dispatchers.IO) {
        var processedCount = 0
        val knownSenders = BankRegistry.allBanks.flatMap { it.senderIds }
            .map { it.lowercase() }
            .toSet()

        val projection = arrayOf(
            Telephony.Sms.ADDRESS,
            Telephony.Sms.BODY,
            Telephony.Sms.DATE
        )

        val cursor = try {
            context.contentResolver.query(
                Telephony.Sms.Inbox.CONTENT_URI,
                projection,
                null,
                null,
                "${Telephony.Sms.DATE} DESC"
            )
        } catch (e: SecurityException) {
            return@withContext 0
        }

        cursor?.use {
            val addressIdx = it.getColumnIndexOrThrow(Telephony.Sms.ADDRESS)
            val bodyIdx = it.getColumnIndexOrThrow(Telephony.Sms.BODY)
            val dateIdx = it.getColumnIndexOrThrow(Telephony.Sms.DATE)

            while (it.moveToNext()) {
                val sender = it.getString(addressIdx) ?: continue
                val body = it.getString(bodyIdx) ?: continue
                val date = it.getLong(dateIdx)

                val senderLower = sender.trim().lowercase()
                val isBankSender = knownSenders.any { ks ->
                    senderLower == ks || senderLower.contains(ks)
                }

                if (!isBankSender) {
                    val bodyLower = body.lowercase()
                    val hasBankKeyword = knownSenders.any { ks -> bodyLower.contains(ks) }
                    if (!hasBankKeyword) continue
                }

                val parsed = parser.parse(sender, body, date)
                if (parsed != null) {
                    repository.processParsedSms(parsed)
                    processedCount++
                }
            }
        }
        processedCount
    }
}