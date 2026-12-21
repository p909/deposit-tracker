package ru.nekrasav.deposits.ui.screens.tax

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import ru.nekrasav.deposits.data.AppContainer
import ru.nekrasav.deposits.domain.TaxReport

data class TaxUiState(
    val report: TaxReport = TaxReport.EMPTY,
    /** Ключевые ставки, явно заданные пользователем на этом экране. */
    val customKeyRates: Map<Int, Double> = emptyMap(),
    val taxRatePercent: Double = 13.0,
    val loaded: Boolean = false,
)

class TaxViewModel(container: AppContainer) : ViewModel() {
    private val taxRepository = container.taxRepository

    val uiState: StateFlow<TaxUiState> = combine(
        container.portfolioStore.portfolio,
        taxRepository.observeKeyRates(),
        container.settingsRepository.settings,
    ) { portfolio, customKeyRates, settings ->
        TaxUiState(
            report = portfolio.taxReport,
            customKeyRates = customKeyRates,
            taxRatePercent = settings.taxRatePercent,
            loaded = true,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TaxUiState())

    fun setKeyRate(year: Int, rate: Double) {
        viewModelScope.launch { taxRepository.setKeyRate(year, rate) }
    }
}
