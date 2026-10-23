package com.gebetabirr.ethiopia.data.sms

import android.content.Context
import android.provider.Telephony
import com.gebetabirr.ethiopia.data.local.datastore.UserPreferences
import com.gebetabirr.ethiopia.data.registry.BankRegistry
import com.gebetabirr.ethiopia.domain.model.ParsedSms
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
    private val repository: FinanceRepository,
    private val prefs: UserPreferences
) {
    suspend fun scanInbox(): Int = withContext(Dispatchers.IO) {
        val parsedMessages = mutableListOf<ParsedSms>()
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

                // Use the same sender-ID resolver as the parser (including numeric short codes
                // such as Telebirr's 127 and country-prefixed variants).
                val isBankSender = BankRegistry.findBySender(sender) != null

                if (!isBankSender) {
                    val bodyLower = body.lowercase()
                    val hasBankKeyword = knownSenders.any { ks -> bodyLower.contains(ks) }
                    if (!hasBankKeyword) continue
                }

                val parsed = parser.parse(sender, body, date)
                if (parsed != null) {
                    parsedMessages.add(parsed)
                }
            }
        }

        if (parsedMessages.isEmpty()) return@withContext 0

        // Demo data must never be mixed with the user's real messages: the first real import
        // replaces it. Collecting the messages first guarantees we only clear demo data when
        // there is something real to put in its place.
        if (prefs.isDemoDataLoaded() || DemoSmsSeeder.isDemoOnly(repository.getAccountSnapshot())) {
            repository.deleteAllData()
            prefs.setDemoDataLoaded(false)
        }

        for (parsed in parsedMessages) {
            repository.processParsedSms(parsed)
        }
        repository.repairAccounts()
        parsedMessages.size
    }
}