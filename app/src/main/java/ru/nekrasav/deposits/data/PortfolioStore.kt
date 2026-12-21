package ru.nekrasav.deposits.data

import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import ru.nekrasav.deposits.data.repository.DepositRepository
import ru.nekrasav.deposits.data.repository.TaxRepository
import ru.nekrasav.deposits.data.settings.SettingsRepository
import ru.nekrasav.deposits.domain.DepositCalculator
import ru.nekrasav.deposits.domain.DepositProjection
import ru.nekrasav.deposits.domain.Portfolio
import ru.nekrasav.deposits.domain.PortfolioCalculator

/** Вклад с расчётом и портфелем, к которому он относится. */
data class DepositItem(
    val projection: DepositProjection,
    val portfolio: Portfolio,
) {
    val taxMinor: Long get() = portfolio.taxFor(projection)
}

/**
 * Общий источник портфеля: объединяет вклады, настройки и ключевые ставки
 * и пересчитывает проценты и налог при любом изменении.
 */
class PortfolioStore(
    private val depositRepository: DepositRepository,
    settingsRepository: SettingsRepository,
    taxRepository: TaxRepository,
) {
    /** Считается ли вклад истёкшим — зависит от текущей даты, поэтому она входит в пересчёт. */
    private val todayFlow = MutableStateFlow(LocalDate.now())

    val portfolio: Flow<Portfolio> = combine(
        depositRepository.observeAll(),
        settingsRepository.settings,
        taxRepository.observeKeyRates(),
        todayFlow,
    ) { deposits, settings, keyRates, today ->
        PortfolioCalculator.build(
            deposits = deposits,
            today = today,
            taxRatePercent = settings.taxRatePercent,
            keyRateByYear = keyRates,
            defaultKeyRatePercent = settings.defaultKeyRatePercent,
            fxRates = settings.fxRates,
        )
    }

    /** Обновляет текущую дату (вызывается при возврате в приложение). */
    fun refreshToday() {
        todayFlow.value = LocalDate.now()
    }

    fun observeItem(id: Long): Flow<DepositItem?> = combine(
        depositRepository.observe(id),
        portfolio,
    ) { deposit, portfolio ->
        deposit?.let { DepositItem(DepositCalculator.project(it, portfolio.today), portfolio) }
    }
}
