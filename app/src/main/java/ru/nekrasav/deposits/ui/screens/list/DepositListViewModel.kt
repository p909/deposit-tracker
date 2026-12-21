package ru.nekrasav.deposits.ui.screens.list

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import ru.nekrasav.deposits.data.PortfolioStore
import ru.nekrasav.deposits.domain.DepositProjection
import ru.nekrasav.deposits.domain.Portfolio

data class DepositListUiState(
    val portfolio: Portfolio? = null,
) {
    val items: List<DepositProjection> get() = portfolio?.items.orEmpty()
}

/** Список счетов всех типов; группировка по типам выполняется на экране. */
class DepositListViewModel(private val portfolioStore: PortfolioStore) : ViewModel() {
    val uiState: StateFlow<DepositListUiState> = portfolioStore.portfolio
        .map { DepositListUiState(portfolio = it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DepositListUiState())

    fun refreshToday() = portfolioStore.refreshToday()
}
