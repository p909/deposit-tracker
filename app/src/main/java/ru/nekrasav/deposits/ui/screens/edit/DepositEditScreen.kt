package ru.nekrasav.deposits.ui.screens.edit

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.time.LocalDate
import ru.nekrasav.deposits.R
import ru.nekrasav.deposits.domain.model.AccountType
import ru.nekrasav.deposits.domain.model.Capitalization
import ru.nekrasav.deposits.domain.model.Currency
import ru.nekrasav.deposits.domain.model.InterestBase
import ru.nekrasav.deposits.domain.model.TermUnit
import ru.nekrasav.deposits.ui.appViewModel
import ru.nekrasav.deposits.ui.components.DateField
import ru.nekrasav.deposits.ui.components.InfoRow
import ru.nekrasav.deposits.ui.components.SectionCard
import ru.nekrasav.deposits.ui.components.RussianDatePickerDialog
import ru.nekrasav.deposits.ui.components.fromPickerMillis
import ru.nekrasav.deposits.ui.components.rememberRussianDatePickerState
import ru.nekrasav.deposits.ui.components.toPickerMillis
import ru.nekrasav.deposits.ui.currencyName
import ru.nekrasav.deposits.ui.label
import ru.nekrasav.deposits.util.Formatters

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DepositEditScreen(
    depositId: Long?,
    onBack: () -> Unit,
    onSaved: () -> Unit,
    viewModel: DepositEditViewModel = appViewModel(key = "edit-$depositId") {
        DepositEditViewModel(it, depositId)
    },
) {
    val draft by viewModel.draft.collectAsStateWithLifecycle()
    val isReady by viewModel.isReady.collectAsStateWithLifecycle()
    LaunchedEffect(viewModel) {
        viewModel.events.collect { onSaved() }
    }

    var showStartDatePicker by remember { mutableStateOf(false) }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = {
                    Text(stringResource(if (depositId == null) R.string.form_title_new else R.string.form_title_edit))
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.action_back))
                    }
                },
                actions = {
                    TextButton(onClick = viewModel::save, enabled = isReady) {
                        Text(stringResource(R.string.action_save))
                    }
                },
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val requiredError = stringResource(R.string.error_required)

            Text(
                text = stringResource(R.string.field_account_type),
                style = MaterialTheme.typography.titleSmall,
            )
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                AccountType.entries.forEachIndexed { index, option ->
                    SegmentedButton(
                        selected = draft.accountType == option,
                        onClick = { viewModel.update { it.copy(accountType = option) } },
                        shape = SegmentedButtonDefaults.itemShape(index = index, count = AccountType.entries.size),
                    ) {
                        Text(option.label(), maxLines = 1)
                    }
                }
            }

            FormField(
                value = draft.name,
                onValueChange = { value -> viewModel.update { it.copy(name = value) } },
                label = stringResource(R.string.field_name),
                isError = draft.showErrors && draft.name.isBlank(),
                errorText = if (draft.showErrors && draft.name.isBlank()) requiredError else null,
            )
            FormField(
                value = draft.bank,
                onValueChange = { value -> viewModel.update { it.copy(bank = value) } },
                label = stringResource(R.string.field_bank),
            )

            Text(
                text = stringResource(R.string.field_currency),
                style = MaterialTheme.typography.titleSmall,
            )
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                Currency.entries.forEachIndexed { index, option ->
                    val name = option.currencyName()
                    SegmentedButton(
                        selected = draft.currency == option,
                        onClick = { viewModel.update { it.copy(currency = option) } },
                        shape = SegmentedButtonDefaults.itemShape(index = index, count = Currency.entries.size),
                        modifier = Modifier.semantics { contentDescription = name },
                    ) {
                        Text(option.symbol)
                    }
                }
            }
            if (draft.currency != Currency.RUB) {
                Text(
                    text = stringResource(R.string.currency_fx_tax_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            FormField(
                value = draft.amount,
                onValueChange = { value -> viewModel.update { it.copy(amount = value) } },
                label = stringResource(R.string.field_amount),
                keyboardType = KeyboardType.Decimal,
                isError = draft.showErrors && draft.amountMinor == null,
                errorText = if (draft.showErrors && draft.amountMinor == null) stringResource(R.string.error_amount) else null,
            )
            if (draft.rateRequired) {
                FormField(
                    value = draft.rate,
                    onValueChange = { value -> viewModel.update { it.copy(rate = value) } },
                    label = stringResource(R.string.field_rate),
                    keyboardType = KeyboardType.Decimal,
                    isError = draft.showErrors && draft.ratePercent == null,
                    errorText = if (draft.showErrors && draft.ratePercent == null) stringResource(R.string.error_rate) else null,
                )
            }

            DateField(
                label = stringResource(R.string.field_start_date),
                date = draft.startDate,
                onClick = { showStartDatePicker = true },
            )

            if (draft.accountType == AccountType.DEPOSIT) {
                val termError = draft.showErrors && draft.termValue == null
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    FormField(
                        value = draft.term,
                        onValueChange = { value -> viewModel.update { it.copy(term = value.filter { it.isDigit() }) } },
                        label = stringResource(R.string.field_term),
                        keyboardType = KeyboardType.Number,
                        isError = termError,
                        errorText = if (termError) stringResource(R.string.error_term) else null,
                        modifier = Modifier.weight(1f),
                    )
                    SingleChoiceSegmentedButtonRow(Modifier.weight(1f)) {
                        SegmentedButton(
                            selected = draft.termUnit == TermUnit.MONTHS,
                            onClick = { viewModel.update { it.copy(termUnit = TermUnit.MONTHS) } },
                            shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                        ) {
                            Text(stringResource(R.string.term_unit_months))
                        }
                        SegmentedButton(
                            selected = draft.termUnit == TermUnit.DAYS,
                            onClick = { viewModel.update { it.copy(termUnit = TermUnit.DAYS) } },
                            shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                        ) {
                            Text(stringResource(R.string.term_unit_days))
                        }
                    }
                }

                Text(
                    text = stringResource(R.string.field_capitalization),
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.padding(top = 4.dp),
                )
                Capitalization.entries.forEach { option ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .selectable(
                                selected = option == draft.capitalization,
                                role = Role.RadioButton,
                                onClick = { viewModel.update { it.copy(capitalization = option) } },
                            ),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = option == draft.capitalization, onClick = null)
                        Spacer(Modifier.width(12.dp))
                        Text(option.label(), style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }

            if (draft.accountType == AccountType.SAVINGS) {
                Text(
                    text = stringResource(R.string.field_interest_base),
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.padding(top = 4.dp),
                )
                InterestBase.entries.forEach { option ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .selectable(
                                selected = option == draft.interestBase,
                                role = Role.RadioButton,
                                onClick = { viewModel.update { it.copy(interestBase = option) } },
                            ),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = option == draft.interestBase, onClick = null)
                        Spacer(Modifier.width(12.dp))
                        Text(option.label(), style = MaterialTheme.typography.bodyLarge)
                    }
                }

                RateChangesEditor(draft = draft, viewModel = viewModel)
            }

            FormField(
                value = draft.notes,
                onValueChange = { value -> viewModel.update { it.copy(notes = value) } },
                label = stringResource(R.string.field_notes),
                singleLine = false,
                minLines = 3,
            )

            PreviewCard(draft = draft)

            Spacer(Modifier.height(16.dp))
        }
    }

    if (showStartDatePicker) {
        val pickerState = rememberRussianDatePickerState(initialSelectedDateMillis = draft.startDate.toPickerMillis())
        RussianDatePickerDialog(
            state = pickerState,
            title = stringResource(R.string.field_start_date),
            confirmLabel = stringResource(R.string.action_ok),
            onConfirm = {
                pickerState.selectedDateMillis?.let { millis ->
                    viewModel.update { it.copy(startDate = millis.fromPickerMillis()) }
                }
                showStartDatePicker = false
            },
            onDismiss = { showStartDatePicker = false },
        )
    }
}

@Composable
private fun FormField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    keyboardType: KeyboardType = KeyboardType.Text,
    isError: Boolean = false,
    errorText: String? = null,
    singleLine: Boolean = true,
    minLines: Int = 1,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier.fillMaxWidth(),
        label = { Text(label) },
        singleLine = singleLine,
        minLines = minLines,
        isError = isError,
        supportingText = errorText?.let { text -> { Text(text) } },
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
    )
}

/** Предварительный расчёт по заполненным числовым полям. */
@Composable
private fun PreviewCard(draft: DepositDraft) {
    val preview = remember(draft) { draft.preview() }
    if (draft.accountType == AccountType.CHECKING || draft.accountType == AccountType.BROKER) return
    SectionCard {
        Text(
            text = stringResource(R.string.preview_title),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(bottom = 8.dp),
        )
        if (preview == null) {
            Text(
                text = stringResource(R.string.preview_fill_hint),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            if (draft.accountType == AccountType.SAVINGS) {
                InfoRow(
                    label = stringResource(R.string.savings_current_rate),
                    value = Formatters.percent(draft.ratePercent ?: 0.0) + " · " +
                        (draft.interestBase.takeIf { it == InterestBase.MIN_MONTHLY_BALANCE }
                            ?.let { stringResource(R.string.interest_base_min_monthly) }
                            ?: stringResource(R.string.interest_base_daily)),
                )
                InfoRow(
                    label = stringResource(R.string.preview_monthly_interest),
                    value = Formatters.moneySigned(preview.monthlyInterestMinor ?: 0L, draft.currency),
                    valueColor = MaterialTheme.colorScheme.primary,
                )
                InfoRow(
                    label = stringResource(R.string.preview_accrued_total),
                    value = Formatters.moneySigned(preview.totalInterestMinor, draft.currency),
                    valueColor = MaterialTheme.colorScheme.primary,
                )
            } else {
                InfoRow(stringResource(R.string.preview_end_date), Formatters.date(preview.endDate))
                InfoRow(stringResource(R.string.preview_term), Formatters.days(preview.termDays.toLong()))
                InfoRow(
                    label = stringResource(R.string.preview_interest),
                    value = Formatters.moneySigned(preview.totalInterestMinor, draft.currency),
                    valueColor = MaterialTheme.colorScheme.primary,
                )
                InfoRow(stringResource(R.string.preview_payout), Formatters.moneyRounded(preview.payoutMinor, draft.currency))
                InfoRow(stringResource(R.string.preview_effective_rate), Formatters.percent(preview.effectiveRatePercent))
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.preview_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** Редактор истории ставок накопительного счёта: строки с датой, ставкой и датой уведомления. */
@Composable
private fun RateChangesEditor(draft: DepositDraft, viewModel: DepositEditViewModel) {
    Text(
        text = stringResource(R.string.rate_changes_title),
        style = MaterialTheme.typography.titleSmall,
        modifier = Modifier.padding(top = 4.dp),
    )
    draft.rateChanges.forEachIndexed { index, change ->
        RateChangeRow(index = index, change = change, viewModel = viewModel)
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
    OutlinedButton(onClick = viewModel::addRateChange) {
        Text(stringResource(R.string.rate_change_add))
    }
}

@Composable
private fun RateChangeRow(index: Int, change: RateChangeDraft, viewModel: DepositEditViewModel) {
    var showDatePicker by remember(index) { mutableStateOf(false) }
    var showNotifyPicker by remember(index) { mutableStateOf(false) }
    val rateError = change.date.isNotBlank() || change.rate.isNotBlank()

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        DateField(
            label = stringResource(R.string.rate_change_date),
            date = runCatching { LocalDate.parse(change.date) }.getOrDefault(LocalDate.now()),
            onClick = { showDatePicker = true },
        )
        FormField(
            value = change.rate,
            onValueChange = { value -> viewModel.updateRateChange(index) { it.copy(rate = value) } },
            label = stringResource(R.string.rate_change_rate),
            keyboardType = KeyboardType.Decimal,
            isError = rateError && !change.isValid,
        )
        DateField(
            label = stringResource(R.string.rate_change_notify),
            date = runCatching { LocalDate.parse(change.notifyOn) }.getOrDefault(LocalDate.now()),
            onClick = { showNotifyPicker = true },
        )
        TextButton(onClick = { viewModel.removeRateChange(index) }) {
            Text(stringResource(R.string.rate_change_remove))
        }
    }

    if (showDatePicker) {
        val initial = runCatching { LocalDate.parse(change.date) }.getOrNull() ?: LocalDate.now()
        val pickerState = rememberRussianDatePickerState(initialSelectedDateMillis = initial.toPickerMillis())
        RussianDatePickerDialog(
            state = pickerState,
            title = stringResource(R.string.rate_change_date),
            confirmLabel = stringResource(R.string.action_ok),
            onConfirm = {
                pickerState.selectedDateMillis?.let { millis ->
                    viewModel.updateRateChange(index) { it.copy(date = millis.fromPickerMillis().toString()) }
                }
                showDatePicker = false
            },
            onDismiss = { showDatePicker = false },
        )
    }
    if (showNotifyPicker) {
        val initial = runCatching { LocalDate.parse(change.notifyOn) }.getOrNull() ?: LocalDate.now()
        val pickerState = rememberRussianDatePickerState(initialSelectedDateMillis = initial.toPickerMillis())
        RussianDatePickerDialog(
            state = pickerState,
            title = stringResource(R.string.rate_change_notify),
            confirmLabel = stringResource(R.string.action_ok),
            onConfirm = {
                pickerState.selectedDateMillis?.let { millis ->
                    viewModel.updateRateChange(index) { it.copy(notifyOn = millis.fromPickerMillis().toString()) }
                }
                showNotifyPicker = false
            },
            onDismiss = { showNotifyPicker = false },
        )
    }
}
