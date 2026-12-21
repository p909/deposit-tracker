package ru.nekrasav.deposits.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import ru.nekrasav.deposits.R
import ru.nekrasav.deposits.data.AppContainer
import ru.nekrasav.deposits.domain.model.AccountType
import ru.nekrasav.deposits.domain.model.Capitalization
import ru.nekrasav.deposits.domain.model.Currency
import ru.nekrasav.deposits.domain.model.InterestBase
import ru.nekrasav.deposits.domain.model.TermUnit

/** Контейнер зависимостей, доступный composable-функциям. */
val LocalAppContainer = staticCompositionLocalOf<AppContainer> {
    error("AppContainer не предоставлен")
}

/**
 * Создаёт [VM] через [create], если она ещё не создана для этой точки навигации.
 *
 * @param key уникальный ключ для ViewModel, привязанной к аргументу маршрута (например, id вклада)
 */
@Composable
inline fun <reified VM : ViewModel> appViewModel(
    key: String? = null,
    crossinline create: (AppContainer) -> VM,
): VM {
    val container = LocalAppContainer.current
    return viewModel(key = key, factory = viewModelFactory { initializer { create(container) } })
}

/** Название варианта капитализации. */
@Composable
fun Capitalization.label(): String = stringResource(
    when (this) {
        Capitalization.MONTHLY -> R.string.capitalization_monthly
        Capitalization.QUARTERLY -> R.string.capitalization_quarterly
        Capitalization.YEARLY -> R.string.capitalization_yearly
        Capitalization.NONE_MONTHLY -> R.string.capitalization_none_monthly
        Capitalization.NONE_END -> R.string.capitalization_none_end
    },
)

/** Короткое название варианта капитализации для карточек и CSV. */
@Composable
fun Capitalization.shortLabel(): String = stringResource(
    when (this) {
        Capitalization.MONTHLY -> R.string.capitalization_short_monthly
        Capitalization.QUARTERLY -> R.string.capitalization_short_quarterly
        Capitalization.YEARLY -> R.string.capitalization_short_yearly
        Capitalization.NONE_MONTHLY -> R.string.capitalization_short_none_monthly
        Capitalization.NONE_END -> R.string.capitalization_short_none_end
    },
)

/** Название единицы срока. */
@Composable
fun TermUnit.label(): String = stringResource(
    when (this) {
        TermUnit.DAYS -> R.string.term_unit_days
        TermUnit.MONTHS -> R.string.term_unit_months
    },
)

/** Название валюты для описаний и подписей чипов («Рубли», «Доллары США»). */
@Composable
fun Currency.currencyName(): String = stringResource(
    when (this) {
        Currency.RUB -> R.string.currency_rub
        Currency.USD -> R.string.currency_usd
        Currency.CNY -> R.string.currency_cny
        Currency.EUR -> R.string.currency_eur
    },
)

/** Название типа счёта. */
@Composable
fun AccountType.label(): String = stringResource(
    when (this) {
        AccountType.DEPOSIT -> R.string.account_type_deposit
        AccountType.CHECKING -> R.string.account_type_checking
        AccountType.SAVINGS -> R.string.account_type_savings
        AccountType.BROKER -> R.string.account_type_broker
    },
)

/** База начисления процентов накопительного счёта. */
@Composable
fun InterestBase.label(): String = stringResource(
    when (this) {
        InterestBase.DAILY_BALANCE -> R.string.interest_base_daily
        InterestBase.MIN_MONTHLY_BALANCE -> R.string.interest_base_min_monthly
    },
)

/** Заголовок группы списка для типа счёта. */
@Composable
fun AccountType.groupTitle(): String = stringResource(
    when (this) {
        AccountType.CHECKING -> R.string.group_checking
        AccountType.SAVINGS -> R.string.group_savings
        AccountType.DEPOSIT -> R.string.group_deposit
        AccountType.BROKER -> R.string.group_broker
    },
)
