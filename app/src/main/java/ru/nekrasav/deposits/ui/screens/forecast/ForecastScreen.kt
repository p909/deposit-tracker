package ru.nekrasav.deposits.ui.screens.forecast

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.time.LocalDate
import ru.nekrasav.deposits.R
import ru.nekrasav.deposits.domain.CapitalForecast
import ru.nekrasav.deposits.domain.CapitalForecaster
import ru.nekrasav.deposits.domain.Portfolio
import ru.nekrasav.deposits.domain.FxConversion
import ru.nekrasav.deposits.domain.model.Currency
import ru.nekrasav.deposits.ui.appViewModel
import ru.nekrasav.deposits.ui.components.CapitalOverTimeChart
import ru.nekrasav.deposits.ui.components.PayoutChart
import ru.nekrasav.deposits.ui.components.SectionCard
import ru.nekrasav.deposits.ui.currencyName
import ru.nekrasav.deposits.util.Formatters

/** Период отображения диаграммы: начисления до конца выбранного срока; null — весь прогноз. */
enum class ForecastPeriod(val months: Int) {
    MONTHS_3(3),
    MONTHS_6(6),
    YEAR_1(12),
    YEARS_2(24),
}

/** Экран прогноза прироста капитала: диаграмма начислений с выбором валюты и периода. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ForecastScreen(
    onBack: () -> Unit,
    viewModel: ForecastViewModel = appViewModel { ForecastViewModel(it.portfolioStore) },
) {
    val portfolio by viewModel.portfolio.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.refreshToday()
    }

    // Валюта: если открытые вклады в нескольких валютах — диаграмма переключается чипами.
    val currencies = portfolio?.activeCurrencies.orEmpty()
    var currencyName by rememberSaveable { mutableStateOf<String?>(null) }
    val currency = currencyName
        ?.let { name -> currencies.firstOrNull { it.name == name } }
        ?: currencies.firstOrNull()
        ?: Currency.RUB

    var period by rememberSaveable { mutableStateOf(ForecastPeriod.YEAR_1) }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.forecast_screen_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.action_back))
                    }
                },
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val current = portfolio
            if (current == null || currencies.isEmpty()) {
                Text(
                    text = stringResource(R.string.forecast_empty),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 24.dp),
                )
                return@Column
            }

            if (currencies.size > 1) {
                CurrencyRow(selected = currency, currencies = currencies, onSelect = { currencyName = it.name })
            }
            PeriodRow(selected = period, onSelect = { period = it })

            // Горизонт прогноза: выбранный период; накопительные счета бессрочны.
            val horizon = remember(current, period) {
                current.today.plusMonths(period.months.toLong())
            }
            val forecast = remember(current, currency, horizon) {
                CapitalForecaster.build(current.activeItems, current.today, currency, horizon)
            }
            when {
                forecast == null -> Text(
                    text = stringResource(R.string.forecast_empty),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 24.dp),
                )

                forecast.points.isEmpty() -> Text(
                    text = stringResource(R.string.forecast_empty_period),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 24.dp),
                )

                else -> ForecastContent(forecast, current, currency, period, horizon)
            }

            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun ForecastContent(
    forecast: CapitalForecast,
    portfolio: Portfolio,
    currency: Currency,
    period: ForecastPeriod,
    horizon: LocalDate,
) {
    val yearMarks = remember(forecast) {
        val first = forecast.points.first().date
        val last = forecast.points.last().date
        ((first.year + 1)..last.year).map { LocalDate.of(it, 1, 1) }.filter { it.isBefore(last) }
    }
    SectionCard {
        Text(
            text = stringResource(
                R.string.forecast_subtitle,
                currency.currencyName(),
                Formatters.date(horizon),
            ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(12.dp))
        PayoutChart(forecast, yearMarks = yearMarks, currency = currency)
        Spacer(Modifier.height(4.dp))
        HorizontalDivider(Modifier.padding(vertical = 8.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(
                text = stringResource(R.string.forecast_period_gain),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f).padding(end = 16.dp),
            )
            Text(
                text = Formatters.moneySigned(forecast.gainMinor, currency) +
                    " (" + Formatters.percentSigned(forecast.gainPercent ?: 0.0) + ")",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
    if (currency != Currency.RUB) {
        Text(
            text = stringResource(R.string.currency_fx_tax_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }

    // Кумулятивный капитал всего портфеля во времени — в базовой валюте (рублях).
    val capitalPoints = remember(portfolio, horizon) { capitalOverTime(portfolio, today = portfolio.today, horizon = horizon) }
    SectionCard {
        Text(
            text = stringResource(R.string.forecast_capital_title),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
        )
        Text(
            text = stringResource(R.string.forecast_capital_subtitle),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(12.dp))
        CapitalOverTimeChart(
            dates = capitalPoints.map { it.first },
            valuesMinor = capitalPoints.map { it.second },
            investedMinor = portfolio.totalRubMinor,
        )
        Spacer(Modifier.height(4.dp))
        HorizontalDivider(Modifier.padding(vertical = 8.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(
                text = stringResource(R.string.forecast_gain),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f).padding(end = 16.dp),
            )
            Text(
                text = Formatters.moneySigned(capitalPoints.last().second - portfolio.totalRubMinor),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
    Text(
        text = stringResource(R.string.forecast_note),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/**
 * Кумулятивный капитал портфеля в рублях по месяцам до горизонта. Начальная точка —
 * «Общая сумма (по курсу)» с главного экрана: тела открытых счетов по курсу из настроек,
 * без уже начисленных процентов. Дальше капитал растёт только на проценты по графику
 * выплат каждой валюты — тому же, что на диаграмме начислений выше.
 */
private fun capitalOverTime(portfolio: Portfolio, today: LocalDate, horizon: LocalDate): List<Pair<LocalDate, Long>> {
    val active = portfolio.activeItems
    val start = portfolio.totalRubMinor
    val forecasts = portfolio.activeCurrencies.mapNotNull { currency ->
        CapitalForecaster.build(active, today, currency, horizon)?.let { forecast -> currency to forecast }
    }
    val dates = mutableListOf<LocalDate>()
    var date = today
    while (!date.isAfter(horizon)) {
        dates += date
        date = date.plusMonths(1)
    }
    if (dates.last() != horizon) dates += horizon
    return dates.map { pointDate ->
        val interest = forecasts.sumOf { (currency, forecast) ->
            val paid = forecast.points
                .takeWhile { !it.date.isAfter(pointDate) }
                .sumOf { it.interestMinor }
            FxConversion.toRub(paid, currency, portfolio.fxRates)
        }
        pointDate to start + interest
    }
}

@Composable
private fun CurrencyRow(selected: Currency, currencies: List<Currency>, onSelect: (Currency) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        currencies.forEach { option ->
            val name = option.currencyName()
            FilterChip(
                selected = option == selected,
                onClick = { onSelect(option) },
                label = { Text(option.symbol) },
                modifier = Modifier.semantics { contentDescription = name },
            )
        }
    }
}

@Composable
private fun PeriodRow(selected: ForecastPeriod, onSelect: (ForecastPeriod) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ForecastPeriod.entries.forEach { option ->
            FilterChip(
                selected = option == selected,
                onClick = { onSelect(option) },
                label = {
                    Text(
                        stringResource(
                            when (option) {
                                ForecastPeriod.MONTHS_3 -> R.string.forecast_period_3
                                ForecastPeriod.MONTHS_6 -> R.string.forecast_period_6
                                ForecastPeriod.YEAR_1 -> R.string.forecast_period_year
                                ForecastPeriod.YEARS_2 -> R.string.forecast_period_2y
                            },
                        ),
                    )
                },
            )
        }
    }
}
