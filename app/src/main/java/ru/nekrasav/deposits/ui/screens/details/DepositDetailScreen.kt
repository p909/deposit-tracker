package ru.nekrasav.deposits.ui.screens.details

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.time.LocalDate
import ru.nekrasav.deposits.R
import ru.nekrasav.deposits.data.DepositItem
import ru.nekrasav.deposits.domain.DepositCalculator
import ru.nekrasav.deposits.domain.model.AccountType
import ru.nekrasav.deposits.domain.model.Currency
import ru.nekrasav.deposits.domain.model.TermUnit
import ru.nekrasav.deposits.ui.appViewModel
import ru.nekrasav.deposits.ui.components.InfoRow
import ru.nekrasav.deposits.ui.components.SectionCard
import ru.nekrasav.deposits.ui.components.SectionTitle
import ru.nekrasav.deposits.ui.components.RussianDatePickerDialog
import ru.nekrasav.deposits.ui.components.fromPickerMillis
import ru.nekrasav.deposits.ui.components.rememberRussianDatePickerState
import ru.nekrasav.deposits.ui.components.toPickerMillis
import ru.nekrasav.deposits.ui.label
import ru.nekrasav.deposits.util.Formatters

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DepositDetailScreen(
    depositId: Long,
    onBack: () -> Unit,
    onEdit: (Long) -> Unit,
    onOpenSchedule: (Long) -> Unit,
    onDeleted: () -> Unit,
    viewModel: DepositViewModel = appViewModel(key = "details-$depositId") {
        DepositViewModel(it, depositId)
    },
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(viewModel) {
        viewModel.events.collect { onDeleted() }
    }

    var showDeleteDialog by remember { mutableStateOf(false) }
    var showCloseDialog by remember { mutableStateOf(false) }
    val item = (state as? DepositUiState.Ready)?.item

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = item?.projection?.deposit?.name.orEmpty(),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.action_back))
                    }
                },
                actions = {
                    if (item != null) {
                        IconButton(onClick = { onEdit(depositId) }) {
                            Icon(Icons.Default.Edit, contentDescription = stringResource(R.string.action_edit))
                        }
                        IconButton(onClick = { showDeleteDialog = true }) {
                            Icon(
                                Icons.Default.Delete,
                                contentDescription = stringResource(R.string.action_delete),
                                tint = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                },
            )
        },
    ) { innerPadding ->
        when (val current = state) {
            DepositUiState.Loading -> CenteredMessage(innerPadding) { CircularProgressIndicator() }

            DepositUiState.NotFound -> CenteredMessage(innerPadding) {
                Text(stringResource(R.string.detail_not_found))
            }

            is DepositUiState.Ready -> DetailContent(
                item = current.item,
                today = current.item.portfolio.today,
                contentPadding = innerPadding,
                onOpenSchedule = { onOpenSchedule(depositId) },
                onClose = { showCloseDialog = true },
                onReopen = viewModel::reopen,
            )
        }
    }

    if (showDeleteDialog && item != null) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            title = { Text(stringResource(R.string.detail_delete_title)) },
            text = { Text(stringResource(R.string.detail_delete_text, item.projection.deposit.name)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteDialog = false
                        viewModel.delete()
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                ) {
                    Text(stringResource(R.string.action_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDialog = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }

    if (showCloseDialog && item != null) {
        val deposit = item.projection.deposit
        val today = item.portfolio.today
        // Дату закрытия можно выбрать в пределах от открытия вклада до сегодня.
        val latest = maxOf(today, deposit.startDate)
        // Ограничение дат запоминается: новый объект на каждую рекомпозицию сбрасывал бы выбор.
        val selectableDates = remember(deposit.startDate, latest) {
            object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long): Boolean {
                    val date = utcTimeMillis.fromPickerMillis()
                    return !date.isBefore(deposit.startDate) && !date.isAfter(latest)
                }
            }
        }
        val pickerState = rememberRussianDatePickerState(
            initialSelectedDateMillis = latest.toPickerMillis(),
            selectableDates = selectableDates,
        )
        RussianDatePickerDialog(
            state = pickerState,
            title = stringResource(R.string.detail_close_title),
            note = stringResource(R.string.detail_close_text),
            confirmLabel = stringResource(R.string.action_close),
            onConfirm = {
                pickerState.selectedDateMillis?.let { viewModel.close(it.fromPickerMillis()) }
                showCloseDialog = false
            },
            onDismiss = { showCloseDialog = false },
        )
    }
}

@Composable
private fun CenteredMessage(contentPadding: PaddingValues, content: @Composable () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(contentPadding),
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}

@Composable
private fun DetailContent(
    item: DepositItem,
    today: LocalDate,
    contentPadding: PaddingValues,
    onOpenSchedule: () -> Unit,
    onClose: () -> Unit,
    onReopen: () -> Unit,
) {
    val projection = item.projection
    val deposit = projection.deposit
    val tax = item.taxMinor
    val effectiveRate = DepositCalculator.effectiveRatePercent(deposit, projection.totalInterestMinor)

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 16.dp,
            top = contentPadding.calculateTopPadding() + 8.dp,
            end = 16.dp,
            bottom = contentPadding.calculateBottomPadding() + 16.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        deposit.closedDate?.let { closedDate ->
            item(key = "closed") {
                Text(
                    text = stringResource(R.string.detail_closed_hint, Formatters.dateNumeric(closedDate)),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        item(key = "parameters") {
            SectionCard {
                SectionTitle(stringResource(R.string.detail_parameters))
                Spacer(Modifier.height(8.dp))
                if (deposit.bank.isNotBlank()) {
                    InfoRow(stringResource(R.string.detail_bank), deposit.bank)
                }
                InfoRow(stringResource(R.string.detail_amount), Formatters.money(deposit.amountMinor, deposit.currency))
                when (deposit.accountType) {
                    AccountType.DEPOSIT -> {
                        InfoRow(stringResource(R.string.detail_rate), Formatters.percent(deposit.ratePercent))
                        InfoRow(stringResource(R.string.detail_capitalization), deposit.capitalization.label())
                    }

                    AccountType.SAVINGS -> {
                        InfoRow(stringResource(R.string.savings_current_rate), Formatters.percent(deposit.rateOn(today)))
                        InfoRow(stringResource(R.string.field_interest_base), deposit.interestBase?.label().orEmpty())
                        deposit.rateChanges.sortedBy { it.effectiveDate }.forEach { change ->
                            InfoRow(
                                label = stringResource(R.string.rate_change_from, Formatters.date(change.effectiveDate)),
                                value = Formatters.percent(change.ratePercent) +
                                    (change.notifyOn?.let { " · " + stringResource(R.string.rate_change_notified, Formatters.date(it)) } ?: ""),
                            )
                        }
                    }

                    else -> {}
                }
                InfoRow(stringResource(R.string.detail_start_date), Formatters.date(deposit.startDate))
                if (deposit.accountType == AccountType.DEPOSIT) {
                    InfoRow(
                        label = stringResource(R.string.detail_term),
                        // Для срока в днях повтор («3 дн. (3 дня)») не нужен.
                        value = if (deposit.termUnit == TermUnit.DAYS) {
                            Formatters.days(deposit.termDays.toLong())
                        } else {
                            stringResource(
                                R.string.detail_term_value,
                                deposit.termValue,
                                deposit.termUnit.label(),
                                Formatters.days(deposit.termDays.toLong()),
                            )
                        },
                    )
                    InfoRow(stringResource(R.string.detail_end_date), Formatters.date(deposit.endDate))
                }
                deposit.closedDate?.let { closed ->
                    InfoRow(stringResource(R.string.detail_closed_date), Formatters.date(closed))
                }
            }
        }

        if (deposit.accountType != AccountType.CHECKING && deposit.accountType != AccountType.BROKER) item(key = "calculation") {
            SectionCard {
                SectionTitle(stringResource(R.string.detail_calculation))
                Spacer(Modifier.height(8.dp))
                InfoRow(
                    label = stringResource(
                        if (deposit.accountType == AccountType.SAVINGS) R.string.detail_accrued else R.string.detail_interest_total,
                    ),
                    value = Formatters.moneySigned(projection.totalInterestMinor, deposit.currency),
                    valueColor = MaterialTheme.colorScheme.primary,
                )
                InfoRow(stringResource(R.string.detail_payout), Formatters.moneyRounded(projection.payoutMinor, deposit.currency))
                if (deposit.accountType == AccountType.DEPOSIT) {
                    InfoRow(stringResource(R.string.detail_balance_today), Formatters.moneyRounded(projection.balanceToDateMinor, deposit.currency))
                    InfoRow(
                        label = stringResource(R.string.detail_accrued),
                        value = Formatters.moneySigned(projection.accruedToDateMinor, deposit.currency),
                        valueColor = MaterialTheme.colorScheme.primary,
                    )
                    InfoRow(stringResource(R.string.detail_effective_rate), Formatters.percent(effectiveRate))
                }
                if (deposit.currency == Currency.RUB && deposit.accountType == AccountType.DEPOSIT) {
                    InfoRow(
                        label = stringResource(R.string.detail_tax),
                        value = Formatters.moneySigned(-tax),
                        valueColor = MaterialTheme.colorScheme.error,
                    )
                } else {
                    Text(
                        text = stringResource(R.string.currency_fx_tax_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
                HorizontalDivider(Modifier.padding(vertical = 8.dp))
                InfoRow(
                    label = stringResource(R.string.detail_net),
                    value = Formatters.moneyRounded(projection.payoutMinor - tax, deposit.currency),
                    valueColor = MaterialTheme.colorScheme.primary,
                )
                val taxYears = item.portfolio.taxReport.years
                if (deposit.currency == Currency.RUB && deposit.accountType == AccountType.DEPOSIT && taxYears.isNotEmpty()) {
                    Spacer(Modifier.height(12.dp))
                    Text(stringResource(R.string.detail_tax_by_years), style = MaterialTheme.typography.titleSmall)
                    Spacer(Modifier.height(4.dp))
                    taxYears.forEach { year ->
                        val share = projection.interestByYear[year.year] ?: 0L
                        if (share > 0) {
                            val yearTax = if (year.interestMinor > 0) {
                                Math.round(year.taxMinor * share.toDouble() / year.interestMinor)
                            } else {
                                0L
                            }
                            InfoRow(
                                label = stringResource(R.string.tax_year_title, year.year),
                                value = Formatters.moneyRounded(yearTax),
                            )
                        }
                    }
                }
            }
        }

        if (deposit.notes.isNotBlank()) {
            item(key = "notes") {
                SectionCard {
                    SectionTitle(stringResource(R.string.detail_notes))
                    Spacer(Modifier.height(8.dp))
                    Text(text = deposit.notes, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }

        item(key = "actions") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (deposit.accountType == AccountType.DEPOSIT || deposit.accountType == AccountType.SAVINGS) {
                    OutlinedButton(onClick = onOpenSchedule, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.detail_open_schedule))
                    }
                }
                if (deposit.isClosed) {
                    TextButton(onClick = onReopen, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.detail_reopen_deposit))
                    }
                } else {
                    OutlinedButton(onClick = onClose, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.detail_close_deposit))
                    }
                }
            }
        }
    }
}
