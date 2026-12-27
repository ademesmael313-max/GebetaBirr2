package com.gebetabirr.ethiopia.data.repository

import com.gebetabirr.ethiopia.domain.model.TransactionArrival
import com.gebetabirr.ethiopia.domain.model.TransactionArrivalUpdate
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.atomic.AtomicLong
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Process-local, one-shot handoff from SMS/background import work to the visible Home or
 * Transactions destination. Nothing is persisted, so already-present ledger rows never replay as
 * arrivals after process restart.
 */
@Singleton
class TransactionArrivalQueue @Inject constructor() {
    private data class PendingGroup(
        val arrivals: List<TransactionArrival>,
        val isQuiet: Boolean
    )

    private val mutex = Mutex()
    private val nextUpdateId = AtomicLong(0L)
    private var pendingGroups = emptyList<PendingGroup>()
    private val _pendingRevision = MutableStateFlow(0L)
    val pendingRevision: StateFlow<Long> = _pendingRevision.asStateFlow()

    @Volatile
    private var consumerAvailable = false

    fun setConsumerAvailable(available: Boolean) {
        consumerAvailable = available
    }

    suspend fun offer(arrival: TransactionArrival) {
        val arrivedInBackground = !consumerAvailable
        mutex.withLock {
            pendingGroups = pendingGroups + PendingGroup(
                arrivals = listOf(arrival),
                isQuiet = arrivedInBackground
            )
            _pendingRevision.value += 1L
        }
    }

    /** Bulk inbox imports are deliberately one quiet update, not one event per SMS. */
    suspend fun offerBulk(arrivals: List<TransactionArrival>) {
        if (arrivals.isEmpty()) return
        mutex.withLock {
            pendingGroups = pendingGroups + PendingGroup(arrivals = arrivals, isQuiet = true)
            _pendingRevision.value += 1L
        }
    }

    suspend fun takePending(): TransactionArrivalUpdate? = mutex.withLock {
        val groups = pendingGroups
        if (groups.isEmpty()) return@withLock null

        pendingGroups = emptyList()
        val arrivals = groups.flatMap(PendingGroup::arrivals)
        TransactionArrivalUpdate(
            id = nextUpdateId.incrementAndGet(),
            arrivals = arrivals,
            isQuiet = groups.any(PendingGroup::isQuiet) || arrivals.size > 1
        )
    }

    suspend fun restore(update: TransactionArrivalUpdate) {
        if (update.arrivals.isEmpty()) return
        mutex.withLock {
            pendingGroups = listOf(
                PendingGroup(arrivals = update.arrivals, isQuiet = true)
            ) + pendingGroups
            _pendingRevision.value += 1L
        }
    }

    suspend fun hasPending(): Boolean = mutex.withLock { pendingGroups.isNotEmpty() }
}
