package ru.nekrasav.deposits.ui.screens.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import java.io.IOException
import java.time.LocalDate
import java.time.LocalDateTime
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import ru.nekrasav.deposits.data.AppContainer
import ru.nekrasav.deposits.data.settings.AppSettings
import ru.nekrasav.deposits.domain.model.Currency

/** Состояние загрузки курсов ЦБ РФ. */
sealed interface FxState {
    data object Idle : FxState
    data object Loading : FxState
    /** Котировки ЦБ на эту дату получены. */
    data class Done(val cbrDate: LocalDate?) : FxState
    data class Error(val message: String) : FxState
}

class SettingsViewModel(private val container: AppContainer) : ViewModel() {
    val settings: StateFlow<AppSettings> = container.settingsRepository.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppSettings())

    private val _fxState = MutableStateFlow<FxState>(FxState.Idle)
    val fxState: StateFlow<FxState> = _fxState.asStateFlow()

    /** Загружает актуальные курсы ЦБ РФ и записывает их в настройки. */
    fun refreshFxRates() {
        if (_fxState.value == FxState.Loading) return
        _fxState.value = FxState.Loading
        viewModelScope.launch {
            _fxState.value = try {
                val fetched = container.fxRateFetcher.fetch()
                container.settingsRepository.updateFxRates(fetched.rates, LocalDateTime.now())
                FxState.Done(fetched.cbrDate)
            } catch (e: IOException) {
                FxState.Error(e.message ?: "нет соединения")
            } catch (e: Exception) {
                FxState.Error("нет соединения")
            }
        }
    }

    fun setReminderEnabled(offset: Int, enabled: Boolean) {
        viewModelScope.launch {
            container.settingsRepository.update { settings ->
                val offsets = if (enabled) settings.reminderOffsets + offset else settings.reminderOffsets - offset
                settings.copy(reminderOffsets = offsets)
            }
            container.rescheduleReminders()
        }
    }

    fun setTaxRate(value: Double) {
        viewModelScope.launch {
            container.settingsRepository.update { it.copy(taxRatePercent = value) }
        }
    }

    fun setDefaultKeyRate(value: Double) {
        viewModelScope.launch {
            container.settingsRepository.update { it.copy(defaultKeyRatePercent = value) }
        }
    }

    fun setFxRate(currency: Currency, rubPerUnit: Double) {
        viewModelScope.launch {
            container.settingsRepository.update { settings ->
                when (currency) {
                    Currency.USD -> settings.copy(fxUsd = rubPerUnit)
                    Currency.CNY -> settings.copy(fxCny = rubPerUnit)
                    Currency.EUR -> settings.copy(fxEur = rubPerUnit)
                    Currency.RUB -> settings
                }
            }
        }
    }

    fun sendTestNotification() = container.reminderNotifier.showTestNotification()
}
