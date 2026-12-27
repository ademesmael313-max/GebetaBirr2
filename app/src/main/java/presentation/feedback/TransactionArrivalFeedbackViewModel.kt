package com.gebetabirr.ethiopia.presentation.feedback

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gebetabirr.ethiopia.data.repository.TransactionArrivalQueue
import com.gebetabirr.ethiopia.domain.model.TransactionArrivalUpdate
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class RoutedTransactionArrivalUpdate(
    val destination: String,
    val update: TransactionArrivalUpdate
)

data class TransactionArrivalFeedbackState(
    val pendingRevision: Long = 0L,
    val activeUpdate: RoutedTransactionArrivalUpdate? = null
)

/** Delivers queued arrivals once to whichever supported destination is visibly active. */
@HiltViewModel
class TransactionArrivalFeedbackViewModel @Inject constructor(
    private val arrivalQueue: TransactionArrivalQueue
) : ViewModel() {
    private val _state = MutableStateFlow(TransactionArrivalFeedbackState())
    val state: StateFlow<TransactionArrivalFeedbackState> = _state.asStateFlow()

    private var activeDestination: String? = null
    private var deliveryJob: Job? = null

    init {
        viewModelScope.launch {
            arrivalQueue.pendingRevision.collect { revision ->
                _state.update { it.copy(pendingRevision = revision) }
                requestDelivery()
            }
        }
    }

    /**
     * Only Home and Transactions consume feedback. A stopped activity, locked root, or another
     * route leaves arrivals queued for one grouped delivery when a supported screen is visible.
     */
    fun setActiveDestination(destination: String?, isStarted: Boolean) {
        val nextDestination = destination?.takeIf {
            isStarted && (it == HOME_ROUTE || it == TRANSACTIONS_ROUTE)
        }
        val previousDestination = activeDestination
        activeDestination = nextDestination
        arrivalQueue.setConsumerAvailable(nextDestination != null)

        // Clear destination-local animation state when it becomes inactive. If its update has
        // not been acknowledged yet, put it back so the next visible destination can consume it
        // once instead of losing or replaying it.
        if (previousDestination != nextDestination) {
            val current = _state.value.activeUpdate
            if (current != null && current.destination != nextDestination) {
                _state.update { it.copy(activeUpdate = null) }
                viewModelScope.launch { arrivalQueue.restore(current.update) }
            }
        }
        requestDelivery()
    }

    /** The screen copies the update into one-shot local animation state, then acknowledges it. */
    fun onUpdateConsumed(updateId: Long) {
        val current = _state.value.activeUpdate ?: return
        if (current.update.id != updateId) return
        _state.update { it.copy(activeUpdate = null) }
        requestDelivery()
    }

    private fun requestDelivery() {
        val destination = activeDestination ?: return
        if (_state.value.activeUpdate != null || deliveryJob?.isActive == true) return

        deliveryJob = viewModelScope.launch {
            try {
                // Combine near-simultaneous receiver events into one update instead of flashing
                // the card or announcing each SMS separately.
                delay(COALESCE_WINDOW_MILLIS)
                if (activeDestination != destination || _state.value.activeUpdate != null) {
                    return@launch
                }
                val update = arrivalQueue.takePending() ?: return@launch
                if (activeDestination != destination) {
                    arrivalQueue.restore(update)
                    return@launch
                }
                _state.update { current ->
                    if (current.activeUpdate == null && activeDestination == destination) {
                        current.copy(
                            activeUpdate = RoutedTransactionArrivalUpdate(
                                destination = destination,
                                update = update
                            )
                        )
                    } else {
                        current
                    }
                }
            } finally {
                deliveryJob = null
                if (
                    activeDestination != null &&
                    _state.value.activeUpdate == null &&
                    arrivalQueue.hasPending()
                ) {
                    requestDelivery()
                }
            }
        }
    }

    override fun onCleared() {
        arrivalQueue.setConsumerAvailable(false)
        super.onCleared()
    }

    private companion object {
        const val HOME_ROUTE = "home"
        const val TRANSACTIONS_ROUTE = "transactions"
        const val COALESCE_WINDOW_MILLIS = 280L
    }
}
