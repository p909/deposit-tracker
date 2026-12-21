package ru.nekrasav.deposits.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DatePickerFormatter
import androidx.compose.material3.DatePickerState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneOffset
import ru.nekrasav.deposits.R
import ru.nekrasav.deposits.util.Formatters

/** Дата в миллисекундах от полуночи UTC — формат, который использует Material3 DatePicker. */
fun LocalDate.toPickerMillis(): Long = atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

fun Long.fromPickerMillis(): LocalDate = Instant.ofEpochMilli(this).atZone(ZoneOffset.UTC).toLocalDate()

/** Локаль календаря: названия месяцев и дней недели по-русски независимо от языка устройства. */
private val RUSSIAN_CALENDAR_LOCALE = java.util.Locale.Builder().setLanguage("ru").setRegion("RU").build()

/**
 * Форматы дат календаря на русском. Штатный форматтер Material 3 строку с выбранной датой
 * («Dec 21, 2026») выводит в системной локали, игнорируя локаль состояния, поэтому он заменён.
 */
private object RussianDatePickerFormatter : DatePickerFormatter {
    override fun formatDate(dateMillis: Long?, locale: java.util.Locale, forContentDescription: Boolean): String? =
        dateMillis?.let { Formatters.date(it.fromPickerMillis()) }

    override fun formatMonthYear(monthMillis: Long?, locale: java.util.Locale): String? =
        monthMillis?.let { Formatters.monthYear(YearMonth.from(it.fromPickerMillis())) }
}

/**
 * Состояние Material3 DatePicker с русским языком календаря.
 *
 * `rememberDatePickerState` локаль не принимает, а compose-локаль приложения переопределить нельзя,
 * поэтому состояние создаётся явно через [DatePickerState] и запоминается на время показа диалога.
 *
 * @param selectableDates должен быть стабильным объектом (например, из `remember`), иначе выбор будет сбрасываться
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun rememberRussianDatePickerState(
    initialSelectedDateMillis: Long,
    selectableDates: SelectableDates = DatePickerDefaults.AllDates,
): DatePickerState = remember(initialSelectedDateMillis, selectableDates) {
    DatePickerState(
        locale = RUSSIAN_CALENDAR_LOCALE,
        initialSelectedDateMillis = initialSelectedDateMillis,
        selectableDates = selectableDates,
    )
}

/** Поле даты: подпись и кнопка, открывающая диалог выбора даты по [onClick]. */
@Composable
fun DateField(label: String, date: LocalDate, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Column(modifier = modifier) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(bottom = 4.dp),
        )
        OutlinedButton(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
            Text(Formatters.date(date))
        }
    }
}

/**
 * Диалог выбора даты с русским календарём.
 *
 * @param title маленький заголовок над выбранной датой
 * @param note пояснение под заголовком
 * @param confirmLabel подпись кнопки подтверждения
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RussianDatePickerDialog(
    state: DatePickerState,
    title: String,
    note: String? = null,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(confirmLabel)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        },
    ) {
        DatePicker(
            state = state,
            // DatePickerDialog даёт календарю всю нужную ширину — внутри AlertDialog он сжимается.
            dateFormatter = RussianDatePickerFormatter,
            showModeToggle = false,
            // Свой заголовок с пояснением вместо стандартного «Выберите дату»;
            // строка с выбранной датой остаётся — без неё над календарём пустует полоса.
            title = {
                Column(Modifier.padding(start = 24.dp, end = 24.dp)) {
                    Text(title, style = MaterialTheme.typography.titleMedium)
                    if (note != null) {
                        Text(note, style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
        )
    }
}
