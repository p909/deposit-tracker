package ru.nekrasav.deposits.ui.screens.tax

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ru.nekrasav.deposits.R
import ru.nekrasav.deposits.domain.KeyRateDefaults
import ru.nekrasav.deposits.domain.TaxYearSummary
import ru.nekrasav.deposits.ui.appViewModel
import ru.nekrasav.deposits.ui.components.InfoRow
import ru.nekrasav.deposits.ui.components.SectionCard
import ru.nekrasav.deposits.util.Formatters
import ru.nekrasav.deposits.util.NumberParsing

/** Откуда взята ключевая ставка года — подсказывается в карточке года. */
private enum class KeyRateSource { CUSTOM, PRESET, SETTINGS }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TaxScreen(
    onBack: () -> Unit,
    viewModel: TaxViewModel = appViewModel { TaxViewModel(it) },
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var editingYear by remember { mutableStateOf<TaxYearSummary?>(null) }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.tax_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.action_back))
                    }
                },
            )
        },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 16.dp,
                top = innerPadding.calculateTopPadding() + 8.dp,
                end = 16.dp,
                bottom = innerPadding.calculateBottomPadding() + 16.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "explanation") {
                SectionCard {
                    Text(stringResource(R.string.tax_explanation_title), style = MaterialTheme.typography.titleSmall)
                    Spacer(Modifier.height(8.dp))
                    Text(stringResource(R.string.tax_explanation_text), style = MaterialTheme.typography.bodyMedium)
                }
            }

            val years = state.report.years
            if (state.loaded && years.isEmpty()) {
                item(key = "empty") {
                    Text(
                        text = stringResource(R.string.tax_no_data),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 32.dp),
                    )
                }
            }

            items(years, key = { "year-${it.year}" }) { year ->
                val source = when {
                    year.year in state.customKeyRates -> KeyRateSource.CUSTOM
                    KeyRateDefaults.forYear(year.year) != null -> KeyRateSource.PRESET
                    else -> KeyRateSource.SETTINGS
                }
                TaxYearCard(
                    year = year,
                    taxRatePercent = state.taxRatePercent,
                    sourceLabel = stringResource(
                        when (source) {
                            KeyRateSource.CUSTOM -> R.string.tax_rate_source_custom
                            KeyRateSource.PRESET -> R.string.tax_rate_source_preset
                            KeyRateSource.SETTINGS -> R.string.tax_rate_source_settings
                        },
                    ),
                    onClick = { editingYear = year },
                )
            }

            if (years.isNotEmpty()) {
                item(key = "total") {
                    SectionCard {
                        Text(
                            text = stringResource(R.string.tax_total_title),
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.padding(bottom = 8.dp),
                        )
                        InfoRow(stringResource(R.string.tax_total_interest), Formatters.money(state.report.totalInterestMinor))
                        InfoRow(
                            label = stringResource(R.string.tax_total_tax),
                            value = Formatters.moneySignedExact(-state.report.totalTaxMinor),
                            valueColor = MaterialTheme.colorScheme.error,
                        )
                        InfoRow(
                            label = stringResource(R.string.tax_total_net),
                            value = Formatters.money(state.report.totalNetMinor),
                            valueColor = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }
        }
    }

    editingYear?.let { year ->
        KeyRateDialog(
            year = year.year,
            currentRate = year.keyRatePercent,
            onDismiss = { editingYear = null },
            onSave = { rate ->
                viewModel.setKeyRate(year.year, rate)
                editingYear = null
            },
        )
    }
}

@Composable
private fun TaxYearCard(
    year: TaxYearSummary,
    taxRatePercent: Double,
    sourceLabel: String,
    onClick: () -> Unit,
) {
    SectionCard(onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = stringResource(R.string.tax_year_title, year.year),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = sourceLabel,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(8.dp))
        InfoRow(stringResource(R.string.tax_interest), Formatters.money(year.interestMinor))
        InfoRow(stringResource(R.string.tax_key_rate), Formatters.percent(year.keyRatePercent))
        InfoRow(stringResource(R.string.tax_exempt_limit), Formatters.moneyRounded(year.exemptLimitMinor))
        InfoRow(stringResource(R.string.tax_taxable), Formatters.money(year.taxableMinor))
        InfoRow(
            label = stringResource(R.string.tax_amount, Formatters.percent(taxRatePercent)),
            value = Formatters.money(year.taxMinor),
            valueColor = MaterialTheme.colorScheme.error,
        )
    }
}

/** Диалог изменения ключевой ставки за год. */
@Composable
private fun KeyRateDialog(
    year: Int,
    currentRate: Double,
    onDismiss: () -> Unit,
    onSave: (Double) -> Unit,
) {
    var text by remember(year) { mutableStateOf(Formatters.inputNumber(currentRate)) }
    val rate = NumberParsing.parsePositive(text)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.tax_edit_rate_title, year)) },
        text = {
            Column {
                Text(stringResource(R.string.tax_edit_rate_text), style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = { Text(stringResource(R.string.tax_key_rate)) },
                    suffix = { Text("%") },
                    singleLine = true,
                    isError = text.isNotEmpty() && rate == null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { rate?.let(onSave) }, enabled = rate != null) {
                Text(stringResource(R.string.action_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        },
    )
}
