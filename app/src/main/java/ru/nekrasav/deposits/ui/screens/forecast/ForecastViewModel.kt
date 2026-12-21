package ru.nekrasav.deposits.ui.screens.forecast

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import ru.nekrasav.deposits.data.PortfolioStore
import ru.nekrasav.deposits.domain.Portfolio

/** Данные для экрана прогноза: портфель, из которого считаются начисления по валютам. */
class ForecastViewModel(private val portfolioStore: PortfolioStore) : ViewModel() {
    val portfolio: StateFlow<Portfolio?> = portfolioStore.portfolio
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun refreshToday() = portfolioStore.refreshToday()
}
