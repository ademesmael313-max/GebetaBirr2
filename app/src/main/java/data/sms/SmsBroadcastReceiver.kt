package com.gebetabirr.ethiopia.data.sms

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import android.util.Log
import com.gebetabirr.ethiopia.data.local.datastore.UserPreferences
import com.gebetabirr.ethiopia.domain.repository.FinanceRepository
import com.gebetabirr.ethiopia.util.NotificationHelper
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class SmsBroadcastReceiver : BroadcastReceiver() {

    @Inject lateinit var parser: EthiopianSmsParser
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
                for ((sender, parts) in grouped) {
                    if (sender.isBlank()) continue
                    val fullBody = parts.joinToString("") { it.messageBody ?: "" }
                    val timestamp = parts.first().timestampMillis

                    val parsed = parser.parse(sender, fullBody, timestamp)
                    if (parsed != null) {
                        // A real message replaces the built-in samples instead of mixing with them.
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
                            parsed.transactionType,
                            parsed.transactionAmount
                        )
                        Log.d("SmsReceiver", "Processed SMS from ${parsed.bankCode}")
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}