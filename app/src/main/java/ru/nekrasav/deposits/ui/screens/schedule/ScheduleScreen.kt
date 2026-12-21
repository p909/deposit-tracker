package ru.nekrasav.deposits.ui.screens.schedule

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ru.nekrasav.deposits.R
import ru.nekrasav.deposits.domain.Accrual
import ru.nekrasav.deposits.domain.model.Currency
import ru.nekrasav.deposits.ui.appViewModel
import ru.nekrasav.deposits.ui.screens.details.DepositUiState
import ru.nekrasav.deposits.ui.screens.details.DepositViewModel
import ru.nekrasav.deposits.util.Formatters

/** График начислений по вкладу в хронологическом порядке. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScheduleScreen(
    depositId: Long,
    onBack: () -> Unit,
    viewModel: DepositViewModel = appViewModel(key = "schedule-$depositId") {
        DepositViewModel(it, depositId)
    },
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.schedule_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.action_back))
                    }
                },
            )
        },
    ) { innerPadding ->
        when (val current = state) {
            DepositUiState.Loading -> Centered(innerPadding) { CircularProgressIndicator() }

            DepositUiState.NotFound -> Centered(innerPadding) {
                Text(stringResource(R.string.detail_not_found))
            }

            is DepositUiState.Ready -> {
                val deposit = current.item.projection.deposit
                val accruals = current.item.projection.accruals
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        top = innerPadding.calculateTopPadding(),
                        bottom = innerPadding.calculateBottomPadding() + 16.dp,
                    ),
                ) {
                    item(key = "summary") {
                        Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                            Text(
                                text = stringResource(R.string.schedule_summary, accruals.size),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 8.dp, bottom = 4.dp),
                            )
                            if (deposit.isClosed) {
                                Text(
                                    text = stringResource(R.string.schedule_closed_note),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.padding(bottom = 4.dp),
                                )
                            }
                        }
                    }
                    accruals.forEach { accrual ->
                        item(key = "accrual-${accrual.date}") { AccrualRow(accrual, deposit.currency) }
                    }
                }
            }
        }
    }
}

/** Содержимое по центру экрана с учётом отступов Scaffold. */
@Composable
private fun Centered(contentPadding: PaddingValues, content: @Composable () -> Unit) {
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
private fun AccrualRow(accrual: Accrual, currency: Currency) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(text = Formatters.date(accrual.date), style = MaterialTheme.typography.bodyLarge)
                Text(
                    text = stringResource(
                        R.string.schedule_period,
                        Formatters.dateNumeric(accrual.periodStart),
                        Formatters.dateNumeric(accrual.date),
                    ) + " · " + stringResource(R.string.schedule_accrual, accrual.days),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                text = Formatters.money(accrual.interestMinor, currency),
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        Spacer(Modifier.height(2.dp))
        Text(
            text = stringResource(R.string.schedule_balance, Formatters.money(accrual.balanceAfterMinor, currency)),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    HorizontalDivider()
}
