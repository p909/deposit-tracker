package ru.nekrasav.deposits.ui.screens.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ru.nekrasav.deposits.BuildConfig
import ru.nekrasav.deposits.R
import ru.nekrasav.deposits.domain.model.Currency
import ru.nekrasav.deposits.domain.ReminderPlanner
import ru.nekrasav.deposits.notifications.ReminderScheduler
import ru.nekrasav.deposits.ui.appViewModel
import ru.nekrasav.deposits.ui.canPostNotifications
import ru.nekrasav.deposits.ui.components.InfoRow
import ru.nekrasav.deposits.ui.components.SectionCard
import ru.nekrasav.deposits.ui.requestNotifications
import ru.nekrasav.deposits.util.Formatters
import ru.nekrasav.deposits.util.NumberParsing

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    viewModel: SettingsViewModel = appViewModel { SettingsViewModel(it) },
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val fxState by viewModel.fxState.collectAsStateWithLifecycle()
    val context = LocalContext.current

    var notificationsAllowed by remember { mutableStateOf(canPostNotifications(context)) }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        notificationsAllowed = canPostNotifications(context)
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        notificationsAllowed = canPostNotifications(context)
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.settings_title)) },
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
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SectionCard {
                Text(stringResource(R.string.settings_reminders), style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(8.dp))
                ReminderSwitch(
                    label = stringResource(R.string.settings_reminder_7),
                    checked = ReminderPlanner.OFFSET_WEEK in settings.reminderOffsets,
                    onCheckedChange = { viewModel.setReminderEnabled(ReminderPlanner.OFFSET_WEEK, it) },
                )
                ReminderSwitch(
                    label = stringResource(R.string.settings_reminder_3),
                    checked = ReminderPlanner.OFFSET_THREE_DAYS in settings.reminderOffsets,
                    onCheckedChange = { viewModel.setReminderEnabled(ReminderPlanner.OFFSET_THREE_DAYS, it) },
                )
                ReminderSwitch(
                    label = stringResource(R.string.settings_reminder_1),
                    checked = ReminderPlanner.OFFSET_ONE_DAY in settings.reminderOffsets,
                    onCheckedChange = { viewModel.setReminderEnabled(ReminderPlanner.OFFSET_ONE_DAY, it) },
                )
                ReminderSwitch(
                    label = stringResource(R.string.settings_reminder_0),
                    checked = ReminderPlanner.OFFSET_CLOSING_DAY in settings.reminderOffsets,
                    onCheckedChange = { viewModel.setReminderEnabled(ReminderPlanner.OFFSET_CLOSING_DAY, it) },
                )
                Text(
                    text = stringResource(R.string.settings_reminder_time, ReminderScheduler.REMINDER_HOUR),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (!notificationsAllowed) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = stringResource(R.string.settings_notifications_blocked),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(onClick = { requestNotifications(context, permissionLauncher) }) {
                        Text(stringResource(R.string.settings_allow_notifications))
                    }
                }
                Spacer(Modifier.height(8.dp))
                OutlinedButton(onClick = viewModel::sendTestNotification, enabled = notificationsAllowed) {
                    Text(stringResource(R.string.settings_test_notification))
                }
            }

            SectionCard {
                Text(stringResource(R.string.settings_tax), style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(8.dp))
                NumberSetting(
                    label = stringResource(R.string.settings_tax_rate),
                    valueText = Formatters.inputNumber(settings.taxRatePercent),
                    hint = null,
                    onApply = viewModel::setTaxRate,
                )
                Spacer(Modifier.height(12.dp))
                NumberSetting(
                    label = stringResource(R.string.settings_default_key_rate),
                    valueText = Formatters.inputNumber(settings.defaultKeyRatePercent),
                    hint = stringResource(R.string.settings_default_key_rate_hint),
                    onApply = viewModel::setDefaultKeyRate,
                )
            }

            SectionCard {
                Text(stringResource(R.string.settings_fx_title), style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.settings_fx_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedButton(
                        onClick = viewModel::refreshFxRates,
                        enabled = fxState != FxState.Loading,
                    ) {
                        Text(stringResource(R.string.settings_fx_fetch))
                    }
                    Spacer(Modifier.width(12.dp))
                    Text(
                        text = when (val state = fxState) {
                            FxState.Loading -> stringResource(R.string.settings_fx_fetching)
                            is FxState.Done -> state.cbrDate?.let {
                                stringResource(R.string.settings_fx_updated, Formatters.dateNumeric(it))
                            } ?: stringResource(R.string.settings_fx_updated_today)

                            is FxState.Error -> stringResource(R.string.settings_fx_error)
                            FxState.Idle -> settings.fxUpdatedOn?.let {
                                stringResource(R.string.settings_fx_updated, Formatters.dateNumeric(it.toLocalDate()))
                            } ?: stringResource(R.string.settings_fx_manual_hint)
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (fxState is FxState.Error) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.weight(1f),
                    )
                }
                Spacer(Modifier.height(8.dp))
                NumberSetting(
                    label = stringResource(R.string.settings_fx_usd),
                    valueText = Formatters.inputNumber(settings.fxUsd),
                    hint = null,
                    onApply = { viewModel.setFxRate(Currency.USD, it) },
                )
                Spacer(Modifier.height(12.dp))
                NumberSetting(
                    label = stringResource(R.string.settings_fx_cny),
                    valueText = Formatters.inputNumber(settings.fxCny),
                    hint = null,
                    onApply = { viewModel.setFxRate(Currency.CNY, it) },
                )
                Spacer(Modifier.height(12.dp))
                NumberSetting(
                    label = stringResource(R.string.settings_fx_eur),
                    valueText = Formatters.inputNumber(settings.fxEur),
                    hint = null,
                    onApply = { viewModel.setFxRate(Currency.EUR, it) },
                )
            }

            SectionCard {
                Text(stringResource(R.string.settings_about), style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(8.dp))
                InfoRow(stringResource(R.string.app_name), stringResource(R.string.settings_version, BuildConfig.VERSION_NAME))
            }
        }
    }
}

@Composable
private fun ReminderSwitch(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.weight(1f),
        )
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

/** Числовая настройка с кнопкой «Применить», активной, когда введено новое корректное значение. */
@Composable
private fun NumberSetting(label: String, valueText: String, hint: String?, onApply: (Double) -> Unit) {
    var text by remember(valueText) { mutableStateOf(valueText) }
    val parsed = NumberParsing.parsePositive(text)
    val applyLabel = stringResource(R.string.settings_apply)
    OutlinedTextField(
        value = text,
        onValueChange = { text = it },
        label = { Text(label) },
        singleLine = true,
        isError = text.isNotEmpty() && parsed == null,
        supportingText = hint?.let { { Text(it) } },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        trailingIcon = {
            TextButton(
                onClick = { parsed?.let(onApply) },
                enabled = parsed != null && Formatters.inputNumber(parsed) != valueText,
            ) {
                Text(applyLabel, fontWeight = FontWeight.SemiBold)
            }
        },
        modifier = Modifier.fillMaxWidth(),
    )
}
