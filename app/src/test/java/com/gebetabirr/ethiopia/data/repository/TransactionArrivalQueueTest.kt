package com.gebetabirr.ethiopia.data.repository

import com.gebetabirr.ethiopia.domain.model.TransactionArrival
import com.gebetabirr.ethiopia.domain.model.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.coroutines.Continuation
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.coroutines.startCoroutine

class TransactionArrivalQueueTest {
    @Test
    fun foregroundArrivalIsDeliveredOnceAsNonQuiet() = runTest {
        val queue = TransactionArrivalQueue()
        queue.setConsumerAvailable(true)
        queue.offer(arrival(1L))

        val update = checkNotNull(queue.takePending())
        assertEquals(listOf(1L), update.arrivals.map { it.transactionId })
        assertFalse(update.isQuiet)
        assertNull(queue.takePending())
    }

    @Test
    fun backgroundAndBulkArrivalsBecomeOneQuietGroupedUpdate() = runTest {
        val queue = TransactionArrivalQueue()
        queue.offer(arrival(1L))
        queue.offerBulk(listOf(arrival(2L), arrival(3L)))

        val update = checkNotNull(queue.takePending())
        assertEquals(listOf(1L, 2L, 3L), update.arrivals.map { it.transactionId })
        assertTrue(update.isQuiet)
        assertNull(queue.takePending())
    }

    @Test
    fun restoringAnUnroutedUpdatePreservesRowsAndMakesItQuiet() = runTest {
        val queue = TransactionArrivalQueue()
        queue.setConsumerAvailable(true)
        queue.offer(arrival(7L))
        val original = checkNotNull(queue.takePending())

        queue.restore(original)

        val restored = checkNotNull(queue.takePending())
        assertEquals(listOf(7L), restored.arrivals.map { it.transactionId })
        assertTrue(restored.isQuiet)
    }

    private fun arrival(id: Long) = TransactionArrival(
        transactionId = id,
        accountId = 11L,
        bankCode = "CBE",
        type = TransactionType.CREDIT,
        timestamp = id
    )

    /** Queue operations are uncontended in these tests, so the minimal suspend runner is enough. */
    private fun <T> runTest(block: suspend () -> T): T {
        var result: Result<T>? = null
        block.startCoroutine(object : Continuation<T> {
            override val context = EmptyCoroutineContext
            override fun resumeWith(resume: Result<T>) {
                result = resume
            }
        })
        return checkNotNull(result).getOrThrow()
    }
}
