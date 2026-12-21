package ru.nekrasav.deposits.ui.screens.details

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import java.time.LocalDate
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import ru.nekrasav.deposits.data.AppContainer
import ru.nekrasav.deposits.data.DepositItem

/** Состояние экрана одного вклада (карточка или график начислений). */
sealed interface DepositUiState {
    data object Loading : DepositUiState
    data class Ready(val item: DepositItem) : DepositUiState
    data object NotFound : DepositUiState
}

class DepositViewModel(
    private val container: AppContainer,
    private val depositId: Long,
) : ViewModel() {
    val uiState: StateFlow<DepositUiState> = container.portfolioStore.observeItem(depositId)
        .map { item ->
            if (item == null) DepositUiState.NotFound else DepositUiState.Ready(item)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DepositUiState.Loading)

    private val _events = Channel<Event>(Channel.BUFFERED)
    val events: Flow<Event> = _events.receiveAsFlow()

    /** Помечает вклад закрытым: проценты будут рассчитаны до [date]. */
    fun close(date: LocalDate) {
        viewModelScope.launch {
            container.depositRepository.close(depositId, date)
            container.rescheduleReminders()
        }
    }

    fun reopen() {
        viewModelScope.launch {
            container.depositRepository.reopen(depositId)
            container.rescheduleReminders()
        }
    }

    fun delete() {
        viewModelScope.launch {
            container.depositRepository.delete(depositId)
            _events.send(Event.Deleted)
        }
    }

    /** События, после которых экран нужно закрыть. */
    sealed interface Event {
        data object Deleted : Event
    }
}
