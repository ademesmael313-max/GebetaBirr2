package com.gebetabirr.ethiopia.data.notion

import android.net.Uri
import com.gebetabirr.ethiopia.data.local.dao.TradeJournalDao
import com.gebetabirr.ethiopia.data.local.entity.TradeJournalEntity
import com.gebetabirr.ethiopia.domain.model.TradeJournalEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

data class TradeJournalOptions(
    val pairs: List<String>,
    val strategies: List<String>,
    val psychologyTags: List<String>
)

data class TradeJournalSyncSummary(
    val imported: Int,
    val updated: Int,
    val created: Int,
    val total: Int
)

@Singleton
class TradeJournalRepository @Inject constructor(
    private val dao: TradeJournalDao,
    private val notionApiClient: NotionApiClient,
    private val connectionStore: NotionConnectionStore,
    private val screenshotStore: TradeJournalScreenshotStore
) {
    val entries: Flow<List<TradeJournalEntry>> = dao.observeAll().map { rows ->
        rows.map(TradeJournalEntity::toDomain)
    }

    suspend fun save(entry: TradeJournalEntry) {
        val existing = dao.getById(entry.id)
        dao.upsert(
            TradeJournalEntity.fromDomain(
                entry.copy(
                    notionPageId = existing?.notionPageId ?: entry.notionPageId,
                    updatedAtEpochMs = maxOf(
                        System.currentTimeMillis(),
                        (existing?.lastSyncedAtEpochMs ?: entry.lastSyncedAtEpochMs) + 1L
                    ),
                    lastSyncedAtEpochMs = existing?.lastSyncedAtEpochMs ?: entry.lastSyncedAtEpochMs
                )
            )
        )
        val removedScreenshotPaths = existing?.toDomain()?.screenshotPaths.orEmpty().toSet() -
            entry.screenshotPaths.toSet()
        withContext(Dispatchers.IO) { screenshotStore.delete(removedScreenshotPaths) }
    }

    suspend fun importScreenshot(uri: Uri): String = withContext(Dispatchers.IO) {
        screenshotStore.copyFromUri(uri)
    }

    suspend fun discardScreenshots(paths: Collection<String>) = withContext(Dispatchers.IO) {
        screenshotStore.delete(paths)
    }

    suspend fun isConnected(): Boolean = withContext(Dispatchers.IO) {
        connectionStore.get() != null
    }

    suspend fun connect(token: String, databaseId: String): TradeJournalOptions =
        withContext(Dispatchers.IO) {
            val cleanToken = token.trim()
            if (cleanToken.isBlank()) throw NotionApiException("Paste the Notion integration token first.")
            val info = notionApiClient.resolveDatabase(cleanToken, databaseId)
            val previousDatabaseId = connectionStore.knownDatabaseId()
            if (previousDatabaseId != null && previousDatabaseId != info.databaseId) {
                dao.clearNotionLinks()
            }
            connectionStore.save(
                NotionConnection(
                    token = cleanToken,
                    databaseId = info.databaseId,
                    dataSourceId = info.dataSourceId,
                    pairOptions = info.pairOptions,
                    strategyOptions = info.strategyOptions,
                    psychologyOptions = info.psychologyOptions
                )
            )
            info.toOptions()
        }

    suspend fun options(): TradeJournalOptions = withContext(Dispatchers.IO) {
        val connection = connectionStore.get()
        if (connection == null) DEFAULT_OPTIONS else connection.toOptions()
    }

    suspend fun disconnect() = withContext(Dispatchers.IO) {
        connectionStore.remove()
    }

    suspend fun clearLocalEntries() {
        dao.clearAll()
        withContext(Dispatchers.IO) { screenshotStore.clearAll() }
    }

    suspend fun syncNow(): TradeJournalSyncSummary {
        val connection = withContext(Dispatchers.IO) { connectionStore.get() }
            ?: throw NotionApiException("Connect a Notion integration in Settings before syncing.")
        val info = notionApiClient.readDataSourceInfo(connection)
        val remotePages = notionApiClient.queryTrades(connection)
        var imported = 0
        var updated = 0
        var created = 0

        for (remote in remotePages) {
            val existingEntity = dao.getByNotionPageId(remote.pageId)
                ?: dao.getById(remote.pageId)
            if (existingEntity == null) {
                dao.upsert(
                    TradeJournalEntity.fromDomain(
                        remote.entry.copy(
                            id = remote.pageId,
                            notionPageId = remote.pageId,
                            updatedAtEpochMs = remote.lastEditedAtEpochMs,
                            lastSyncedAtEpochMs = remote.lastEditedAtEpochMs
                        )
                    )
                )
                imported++
                continue
            }

            val local = existingEntity.toDomain()
            val localChanged = local.updatedAtEpochMs > local.lastSyncedAtEpochMs
            val notionChanged = remote.lastEditedAtEpochMs > local.lastSyncedAtEpochMs
            if (localChanged && (!notionChanged || local.updatedAtEpochMs > remote.lastEditedAtEpochMs)) {
                val result = notionApiClient.updateTrade(connection, info, remote.pageId, local)
                dao.upsert(
                    existingEntity.copy(
                        notionPageId = remote.pageId,
                        lastSyncedAtEpochMs = maxOf(
                            existingEntity.updatedAtEpochMs,
                            result.lastEditedAtEpochMs
                        )
                    )
                )
                updated++
            } else if (notionChanged) {
                dao.upsert(
                    TradeJournalEntity.fromDomain(
                        remote.entry.copy(
                            id = local.id,
                            notionPageId = remote.pageId,
                            screenshotPaths = local.screenshotPaths,
                            updatedAtEpochMs = remote.lastEditedAtEpochMs,
                            lastSyncedAtEpochMs = remote.lastEditedAtEpochMs
                        )
                    )
                )
                imported++
            } else if (local.notionPageId != remote.pageId) {
                dao.upsert(
                    existingEntity.copy(
                        notionPageId = remote.pageId,
                        lastSyncedAtEpochMs = maxOf(local.lastSyncedAtEpochMs, remote.lastEditedAtEpochMs)
                    )
                )
            }
        }

        val localEntries = dao.getAll().map(TradeJournalEntity::toDomain)
        for (local in localEntries.filter { it.notionPageId == null }) {
            val createdPage = notionApiClient.createTrade(connection, info, local)
            val syncTime = maxOf(local.updatedAtEpochMs, createdPage.lastEditedAtEpochMs)
            dao.upsert(
                TradeJournalEntity.fromDomain(
                    local.copy(
                        notionPageId = createdPage.pageId,
                        updatedAtEpochMs = syncTime,
                        lastSyncedAtEpochMs = syncTime
                    )
                )
            )
            created++
        }

        return TradeJournalSyncSummary(
            imported = imported,
            updated = updated,
            created = created,
            total = dao.getAll().size
        )
    }

    private fun NotionDatabaseInfo.toOptions() = TradeJournalOptions(
        pairs = pairOptions.ifEmpty { DEFAULT_OPTIONS.pairs },
        strategies = strategyOptions,
        psychologyTags = psychologyOptions.ifEmpty { DEFAULT_OPTIONS.psychologyTags }
    )

    private fun NotionConnection.toOptions() = TradeJournalOptions(
        pairs = pairOptions.ifEmpty { DEFAULT_OPTIONS.pairs },
        strategies = strategyOptions,
        psychologyTags = psychologyOptions.ifEmpty { DEFAULT_OPTIONS.psychologyTags }
    )

    private companion object {
        val DEFAULT_OPTIONS = TradeJournalOptions(
            pairs = listOf("USDCAD", "EURUSD", "US30", "GBPUSD", "XAUUSD"),
            strategies = listOf(
                "Asian Run",
                "Asian Sweep Key level",
                "Main Key level",
                "Trend SbR & RbS",
                "Scalping"
            ),
            psychologyTags = listOf("Revenge", "Bored", "Greedy", "FOMO", "Calm")
        )
    }
}
