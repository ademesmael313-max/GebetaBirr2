package com.gebetabirr.ethiopia.data.propfirm

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import com.gebetabirr.ethiopia.data.local.dao.PropFirmDao
import com.gebetabirr.ethiopia.data.local.entity.PropFirmAccountEntity
import com.gebetabirr.ethiopia.data.local.entity.PropFirmEventEntity
import com.gebetabirr.ethiopia.data.local.entity.PropFirmPaymentEntity
import com.gebetabirr.ethiopia.data.registry.PropFirmRegistry
import com.gebetabirr.ethiopia.domain.model.PropFirmAccountStatus
import com.gebetabirr.ethiopia.domain.model.PropFirmEventKind
import com.gebetabirr.ethiopia.domain.model.PropFirmPaymentKind
import com.gebetabirr.ethiopia.domain.model.PropFirmPhase
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/** Result of one import pass, shown on the import screen when it finishes. */
data class PropFirmImportResult(
    val messagesScanned: Int,
    val firmMessagesFound: Int,
    val newEvents: Int,
    val newPayments: Int,
    val accountsRebuilt: Int,
    val durationMs: Long
)

/**
 * Runs a Takeout import end to end: copy the picked document to a private temp file, stream the
 * firm mail out of it, classify it, persist new events, then rebuild the account projections.
 *
 * Re-importing the same export is safe: events are keyed by Message-ID, so nothing is counted
 * twice and the account table is always rebuilt from the full set of stored events.
 */
@Singleton
class PropFirmImporter @Inject constructor(
    @ApplicationContext private val context: Context,
    private val dao: PropFirmDao,
    private val classifier: PropFirmEmailClassifier,
    private val reader: GmailTakeoutReader
) {

    suspend fun importTakeout(
        uri: Uri,
        onProgress: (GmailTakeoutReader.Progress) -> Unit = {},
        isCancelled: () -> Boolean = { false },
        onStage: (GmailTakeoutReader.ImportStage) -> Unit = {},
        onTemporaryFilesCleaned: (Boolean) -> Unit = {}
    ): PropFirmImportResult = withContext(Dispatchers.IO) {
        val startedAt = System.currentTimeMillis()
        onStage(GmailTakeoutReader.ImportStage.READING_ARCHIVE)
        var cleanupFailed = false
        val reportTemporaryFilesCleaned: (Boolean) -> Unit = { cleaned ->
            if (!cleaned) cleanupFailed = true
            onTemporaryFilesCleaned(!cleanupFailed)
        }
        val workingCopy = copyToCache(uri, reportTemporaryFilesCleaned)
        var scannedMessages = 0

        try {
            val acceptedDomains = PropFirmRegistry.all()
                .flatMap { it.senderDomains }
                .toSet()

            val messages = reader.readFirmMessages(
                archive = workingCopy,
                acceptDomain = { domain ->
                    acceptedDomains.any { domain == it || domain.endsWith(".$it") }
                },
                onProgress = { progress ->
                    scannedMessages = progress.messagesScanned
                    onProgress(progress)
                },
                isCancelled = isCancelled,
                onStage = onStage,
                onTemporaryFilesCleaned = reportTemporaryFilesCleaned
            )

            if (isCancelled()) {
                return@withContext PropFirmImportResult(
                    messagesScanned = scannedMessages,
                    firmMessagesFound = messages.size,
                    newEvents = 0,
                    newPayments = 0,
                    accountsRebuilt = 0,
                    durationMs = System.currentTimeMillis() - startedAt
                )
            }

            onStage(GmailTakeoutReader.ImportStage.DEDUPLICATING)
            val classified = messages.mapNotNull { classifier.classify(it) }

            val eventRows = classified.map { event ->
                PropFirmEventEntity(
                    firmCode = event.firmCode,
                    accountRef = event.accountRef,
                    kind = event.kind.name,
                    occurredAt = event.occurredAt,
                    subject = event.subject,
                    sender = event.sender,
                    phase = event.phase?.name,
                    // Advertised totals and announced-but-unconfirmed payouts are readable in the
                    // app, but a figure nobody confirmed is never treated as money moved.
                    amountUsd = event.amountUsd,
                    ruleName = event.ruleName,
                    sourceEmailKey = event.sourceEmailKey
                )
            }

            val insertedRowIds = dao.insertEvents(eventRows)
            val newEvents = insertedRowIds.count { it != -1L }

            // Payments are always offered to the table; the unique Message-ID index makes this
            // idempotent, and it back-fills payments if an earlier import stored only events.
            val paymentRows = classified.mapNotNull { event ->
                val paymentKind = event.paymentKind
                if (paymentKind != null) {
                    return@mapNotNull PropFirmPaymentEntity(
                        firmCode = event.firmCode,
                        accountRef = event.accountRef,
                        kind = paymentKind.name,
                        amountUsd = event.amountUsd,
                        occurredAt = event.occurredAt,
                        description = event.subject,
                        sourceSubject = event.subject,
                        sourceEmailKey = event.sourceEmailKey,
                        amountUnconfirmed = false,
                        amountSource = event.amountSource
                    )
                }

                // A payout figure the mail announces but does not confirm as transferred. Kept as
                // an unconfirmed row so it is visible in the app, excluded from the income total
                // until the trader enters what they actually received.
                val announced = event.announcedPayoutUsd ?: return@mapNotNull null
                PropFirmPaymentEntity(
                    firmCode = event.firmCode,
                    accountRef = event.accountRef,
                    kind = PropFirmPaymentKind.PAYOUT.name,
                    amountUsd = announced,
                    occurredAt = event.occurredAt,
                    description = event.subject,
                    sourceSubject = event.subject,
                    sourceEmailKey = event.sourceEmailKey,
                    amountUnconfirmed = true
                )
            }
            val newPayments = if (paymentRows.isEmpty()) 0 else
                dao.insertPayments(paymentRows).count { it != -1L }

            val rebuilt = rebuildAccounts()

            PropFirmImportResult(
                messagesScanned = scannedMessages,
                firmMessagesFound = messages.size,
                newEvents = newEvents,
                newPayments = newPayments,
                accountsRebuilt = rebuilt,
                durationMs = System.currentTimeMillis() - startedAt
            )
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            Log.e("PropFirmImporter", "Takeout import failed", error)
            throw error
        } finally {
            reportTemporaryFilesCleaned(!workingCopy.exists() || workingCopy.delete())
        }
    }

    /**
     * Rebuilds the account list from every stored event. Events are grouped by firm + account
     * reference, then folded in chronological order so the latest phase, status and breach win.
     */
    suspend fun rebuildAccounts(): Int {
        val events = dao.getEventsForRebuild()
        if (events.isEmpty()) {
            dao.deleteAllAccounts()
            return 0
        }

        // Promotional events are kept for transparency but must never turn a marketing-only firm
        // into a phantom "account".
        // Only mail that establishes or advances an account is allowed to create one. A generic
        // "OTHER" mail with no reference must not fabricate a placeholder account for a firm the
        // user has never traded with.
        val accountEvents = events.filter { event ->
            val kind = runCatching { PropFirmEventKind.valueOf(event.kind) }
                .getOrDefault(PropFirmEventKind.OTHER)
            if (kind == PropFirmEventKind.AD) return@filter false
            event.accountRef != null || kind != PropFirmEventKind.OTHER
        }
        val grouped = accountEvents.groupBy { event ->
            event.firmCode to (event.accountRef ?: UNKNOWN_REF_PREFIX + event.firmCode)
        }

        val accounts = grouped.map { (key, firmEvents) ->
            val ordered = firmEvents.sortedBy { it.occurredAt }
            val latest = ordered.last()

            var phase = PropFirmPhase.UNKNOWN
            var breached = false
            var funded = false
            var breachRule: String? = null
            var sizeUsd: Double? = null

            for (event in ordered) {
                event.phase?.let { hinted ->
                    val parsed = runCatching { PropFirmPhase.valueOf(hinted) }.getOrNull()
                    if (parsed != null && parsed.ordinal > phase.ordinal) phase = parsed
                }

                // The entity stores the enum name; older rows may hold unknown values.
                val eventKind = runCatching { PropFirmEventKind.valueOf(event.kind) }
                    .getOrDefault(PropFirmEventKind.OTHER)

                when (eventKind) {
                    // Passing a phase advances the account; it never un-breaches one.
                    PropFirmEventKind.PHASE_PASSED -> {
                        phase = when (phase) {
                            PropFirmPhase.UNKNOWN -> PropFirmPhase.PHASE_2
                            PropFirmPhase.PHASE_1 -> PropFirmPhase.PHASE_2
                            PropFirmPhase.PHASE_2, PropFirmPhase.FUNDED -> PropFirmPhase.FUNDED
                        }
                    }

                    PropFirmEventKind.PHASE_FAILED, PropFirmEventKind.BREACH -> {
                        breached = true
                        breachRule = event.ruleName ?: breachRule
                    }

                    // A payout is proof the account reached the funded stage.
                    PropFirmEventKind.PAYOUT -> {
                        funded = true
                        phase = PropFirmPhase.FUNDED
                    }

                    PropFirmEventKind.ACCOUNT_CREATED,
                    PropFirmEventKind.PURCHASE,
                    // Ads are filtered out before this loop; OTHER is not an account event.
                    PropFirmEventKind.AD,
                    PropFirmEventKind.OTHER -> Unit
                }

                sizeUsd = sizeUsd ?: sizeFromEvent(event.subject)
            }

            val status = when {
                breached -> PropFirmAccountStatus.BREACHED
                funded -> PropFirmAccountStatus.PASSED
                else -> PropFirmAccountStatus.IN_PROGRESS
            }

            PropFirmAccountEntity(
                firmCode = key.first,
                accountKey = key.second,
                accountRef = latest.accountRef,
                program = programFrom(ordered.map { it.subject }),
                phase = phase.name,
                status = status.name,
                breachRule = breachRule,
                sizeUsd = sizeUsd,
                openedAt = ordered.firstOrNull()?.occurredAt,
                lastEventAt = latest.occurredAt,
                emailCount = ordered.size
            )
        }

        dao.deleteAllAccounts()
        dao.insertAccounts(accounts)
        return accounts.size
    }

    private fun sizeFromEvent(subject: String): Double? =
        Regex("""\$([\d,]{4,})\s*account""", RegexOption.IGNORE_CASE)
            .find(subject)
            ?.groupValues?.getOrNull(1)
            ?.replace(",", "")
            ?.toDoubleOrNull()

    private fun programFrom(subjects: List<String>): String? {
        val programs = listOf("2 Step", "1 Step", "FLEX", "ELITE", "Instant Funding", "Pro", "Rapid", "Swing")
        return programs.firstOrNull { program ->
            subjects.any { it.contains(program, ignoreCase = true) }
        }
    }

    private fun copyToCache(
        uri: Uri,
        onTemporaryFilesCleaned: (Boolean) -> Unit
    ): File {
        val name = queryDisplayName(uri) ?: "takeout-import.zip"
        val safeSuffix = name.substringAfterLast('.', "zip").take(6)
        val target = File(context.cacheDir, "propfirm-import-${System.currentTimeMillis()}.$safeSuffix")
        try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                target.outputStream().use { output -> input.copyTo(output, DEFAULT_BUFFER_SIZE) }
            } ?: throw IllegalStateException("Could not open the selected file")
            return target
        } catch (failure: Throwable) {
            // If copying fails midway, do not leave a partial Takeout archive in app cache.
            val cleaned = !target.exists() || target.delete()
            onTemporaryFilesCleaned(cleaned)
            throw failure
        }
    }

    private fun queryDisplayName(uri: Uri): String? {
        if (uri.scheme == "file") return uri.lastPathSegment
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) cursor.getString(0) else null
                }
        }.getOrNull()
    }

    private companion object {
        const val UNKNOWN_REF_PREFIX = "no-ref:"
    }
}
