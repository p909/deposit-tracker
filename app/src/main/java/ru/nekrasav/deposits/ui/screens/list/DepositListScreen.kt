package ru.nekrasav.deposits.ui.screens.list

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import ru.nekrasav.deposits.R
import ru.nekrasav.deposits.domain.DepositProjection
import ru.nekrasav.deposits.domain.Portfolio
import ru.nekrasav.deposits.domain.ReminderPlanner
import ru.nekrasav.deposits.domain.model.AccountType
import ru.nekrasav.deposits.domain.model.Capitalization
import ru.nekrasav.deposits.domain.model.Currency
import ru.nekrasav.deposits.domain.model.Deposit
import ru.nekrasav.deposits.export.CsvLabels
import ru.nekrasav.deposits.export.ExportKind
import ru.nekrasav.deposits.export.ImportedData
import ru.nekrasav.deposits.export.ImportException
import ru.nekrasav.deposits.export.JsonImport
import ru.nekrasav.deposits.ui.LocalAppContainer
import ru.nekrasav.deposits.ui.appViewModel
import ru.nekrasav.deposits.ui.canPostNotifications
import ru.nekrasav.deposits.ui.groupTitle
import ru.nekrasav.deposits.ui.label
import ru.nekrasav.deposits.ui.components.InfoRow
import ru.nekrasav.deposits.ui.components.SectionCard
import ru.nekrasav.deposits.ui.requestNotifications
import ru.nekrasav.deposits.ui.shortLabel
import ru.nekrasav.deposits.util.Formatters

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DepositListScreen(
    onAddDeposit: () -> Unit,
    onOpenDeposit: (Long) -> Unit,
    onOpenTax: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenForecast: () -> Unit,
    viewModel: DepositListViewModel = appViewModel { DepositListViewModel(it.portfolioStore) },
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val amountsHidden by viewModel.amountsHidden.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val container = LocalAppContainer.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val exportFailedMessage = stringResource(R.string.export_failed)
    val exportSavedTemplate = stringResource(R.string.export_saved)
    val importDoneTemplate = stringResource(R.string.import_done)
    val importFailedTemplate = stringResource(R.string.import_failed)
    val importReadFailedMessage = stringResource(R.string.import_failed_read)
    val importErrorUnknown = stringResource(R.string.import_error_unknown)

    // Напоминания имеют смысл только при включённых уведомлениях.
    var notificationsAllowed by remember { mutableStateOf(canPostNotifications(context)) }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        notificationsAllowed = canPostNotifications(context)
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        notificationsAllowed = canPostNotifications(context)
        viewModel.refreshToday()
    }

    // Вид экспорта сохраняется в saved state: системный диалог файла может пересоздать экран.
    var exportKindName by rememberSaveable { mutableStateOf<String?>(null) }
    var showExportDialog by remember { mutableStateOf(false) }
    val csvLabels = rememberCsvLabels()
    val onExportTarget: (Uri?) -> Unit = { uri ->
        val kind = ExportKind.entries.firstOrNull { it.name == exportKindName }
        exportKindName = null
        if (uri != null && kind != null) {
            scope.launch {
                val portfolio = viewModel.uiState.first { it.portfolio != null }.portfolio ?: return@launch
                val saved = runCatching {
                    container.fileExporter.writeTo(uri, kind.build(portfolio, csvLabels), withBom = kind.writesBom)
                }.isSuccess
                val message = if (saved) {
                    exportSavedTemplate.format(kind.extension.uppercase())
                } else {
                    exportFailedMessage
                }
                snackbarHostState.showSnackbar(message)
            }
        }
    }
    // MIME-тип задаётся при создании средства запуска, поэтому для CSV и JSON нужны отдельные.
    val csvLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv"), onExportTarget)
    val jsonLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json"), onExportTarget)
    val launchExport: (ExportKind) -> Unit = { kind ->
        exportKindName = kind.name
        val fileName = kind.fileName(state.portfolio?.today ?: LocalDate.now())
        when (kind) {
            ExportKind.JSON -> jsonLauncher.launch(fileName)
            else -> csvLauncher.launch(fileName)
        }
    }

    // Импорт: сначала файл разбирается целиком, потом пользователю показывается, что будет заменено.
    var pendingImport by remember { mutableStateOf<ImportedData?>(null) }

    // Свёрнутые группы: имена типов счетов. Set не кладётся в Bundle напрямую — через сохранитель.
    var collapsedGroupTypes by rememberSaveable(
        stateSaver = Saver<Set<String>, List<String>>(save = { ArrayList(it) }, restore = { it.toSet() }),
    ) { mutableStateOf(emptySet<String>()) }

    // Фильтр счетов: все, открытые (по умолчанию) или закрытые. Enum не кладётся в Bundle — имя строкой.
    var depositFilterName by rememberSaveable { mutableStateOf<String?>(null) }
    val depositFilter = depositFilterName
        ?.let { name -> DepositListFilter.entries.firstOrNull { it.name == name } }
        ?: DepositListFilter.ACTIVE
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                val result = runCatching {
                    val text = container.fileExporter.readText(uri)
                    withContext(Dispatchers.Default) { JsonImport.parse(text) }
                }
                val data = result.getOrNull()
                if (data != null) {
                    pendingImport = data
                } else {
                    val reason = (result.exceptionOrNull() as? ImportException)?.message.orEmpty()
                    snackbarHostState.showSnackbar(
                        if (reason.isEmpty()) importReadFailedMessage else importFailedTemplate.format(reason),
                    )
                }
            }
        }
    }
    val applyImport: (ImportedData) -> Unit = { data ->
        pendingImport = null
        scope.launch {
            val replaced = runCatching {
                container.importRepository.replaceAll(data)
                // Вклады изменились — напоминания нужно перепланировать по новым данным.
                container.rescheduleReminders()
            }.isSuccess
            snackbarHostState.showSnackbar(
                if (replaced) importDoneTemplate.format(data.deposits.size) else importFailedTemplate.format(importErrorUnknown),
            )
        }
    }

    pendingImport?.let { data ->
        AlertDialog(
            onDismissRequest = { pendingImport = null },
            title = { Text(stringResource(R.string.import_confirm_title)) },
            text = {
                Text(
                    stringResource(
                        R.string.import_confirm_text,
                        data.deposits.size,
                        data.keyRates.keys.sorted().joinToString(", ").ifEmpty { "—" },
                    ),
                )
            },
            confirmButton = {
                Button(onClick = { applyImport(data) }) {
                    Text(stringResource(R.string.import_confirm_action))
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingImport = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }

    // Отправка через системное меню «Поделиться»: файл готовится в кэше и передаётся intent-ом.
    val launchShare: (ExportKind) -> Unit = { kind ->
        scope.launch {
            val portfolio = viewModel.uiState.first { it.portfolio != null }.portfolio ?: return@launch
            runCatching {
                val intent = container.fileExporter.shareIntent(
                    text = kind.build(portfolio, csvLabels),
                    fileName = kind.fileName(portfolio.today),
                    mimeType = kind.mimeType,
                    withBom = kind.writesBom,
                )
                context.startActivity(intent)
            }.onFailure {
                snackbarHostState.showSnackbar(exportFailedMessage)
            }
        }
    }

    if (showExportDialog) {
        AlertDialog(
            onDismissRequest = { showExportDialog = false },
            title = { Text(stringResource(R.string.export_dialog_title)) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                ) {
                    SectionLabel(stringResource(R.string.export_save_header))
                    ExportOption(
                        label = stringResource(R.string.export_deposits),
                        description = stringResource(R.string.export_deposits_desc),
                        onClick = {
                            showExportDialog = false
                            launchExport(ExportKind.DEPOSITS_CSV)
                        },
                    )
                    Spacer(Modifier.height(12.dp))
                    ExportOption(
                        label = stringResource(R.string.export_accruals),
                        description = stringResource(R.string.export_accruals_desc),
                        onClick = {
                            showExportDialog = false
                            launchExport(ExportKind.ACCRUALS_CSV)
                        },
                    )
                    Spacer(Modifier.height(12.dp))
                    ExportOption(
                        label = stringResource(R.string.export_json),
                        description = stringResource(R.string.export_json_desc),
                        onClick = {
                            showExportDialog = false
                            launchExport(ExportKind.JSON)
                        },
                    )
                    Spacer(Modifier.height(16.dp))
                    SectionLabel(stringResource(R.string.export_share_header))
                    ExportOption(
                        label = stringResource(R.string.export_deposits),
                        description = stringResource(R.string.export_share_desc),
                        onClick = {
                            showExportDialog = false
                            launchShare(ExportKind.DEPOSITS_CSV)
                        },
                    )
                    Spacer(Modifier.height(12.dp))
                    ExportOption(
                        label = stringResource(R.string.export_accruals),
                        description = stringResource(R.string.export_share_desc),
                        onClick = {
                            showExportDialog = false
                            launchShare(ExportKind.ACCRUALS_CSV)
                        },
                    )
                    Spacer(Modifier.height(12.dp))
                    ExportOption(
                        label = stringResource(R.string.export_json),
                        description = stringResource(R.string.export_share_desc),
                        onClick = {
                            showExportDialog = false
                            launchShare(ExportKind.JSON)
                        },
                    )
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showExportDialog = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.app_name)) },
                actions = {
                    // Суммы скрыты при запуске приложения: глаз показывает их до конца сессии.
                    IconButton(onClick = viewModel::toggleAmountsHidden) {
                        if (amountsHidden) {
                            Icon(
                                painter = painterResource(R.drawable.ic_visibility),
                                contentDescription = stringResource(R.string.action_show_amounts),
                            )
                        } else {
                            Icon(
                                painter = painterResource(R.drawable.ic_visibility_off),
                                contentDescription = stringResource(R.string.action_hide_amounts),
                            )
                        }
                    }
                    IconButton(onClick = { showExportDialog = true }) {
                        Icon(Icons.Default.Share, contentDescription = stringResource(R.string.export_action))
                    }
                    var menuExpanded by remember { mutableStateOf(false) }
                    IconButton(onClick = { menuExpanded = true }) {
                        Icon(Icons.Default.MoreVert, contentDescription = stringResource(R.string.menu_more))
                    }
                    DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.tax_title)) },
                            onClick = {
                                menuExpanded = false
                                onOpenTax()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.settings_title)) },
                            onClick = {
                                menuExpanded = false
                                onOpenSettings()
                            },
                        )
                        // MIME-типы широкие: файловые менеджеры помечают .json по-разному.
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.import_action)) },
                            onClick = {
                                menuExpanded = false
                                importLauncher.launch(arrayOf("application/json", "text/plain", "application/octet-stream"))
                            },
                        )
                    }
                },
            )
        },
        floatingActionButton = {
            val addDepositLabel = stringResource(R.string.action_add_deposit)
            ExtendedFloatingActionButton(
                onClick = onAddDeposit,
                // Явное описание: иначе для скринридера кнопка остаётся без подписи.
                modifier = Modifier.semantics { contentDescription = addDepositLabel },
                icon = { Icon(Icons.Default.Add, contentDescription = null) },
                text = { Text(addDepositLabel) },
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { innerPadding ->
        val portfolio = state.portfolio
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 16.dp,
                top = innerPadding.calculateTopPadding() + 8.dp,
                end = 16.dp,
                bottom = innerPadding.calculateBottomPadding() + 96.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (portfolio == null) return@LazyColumn

            val hasDeposits = portfolio.items.isNotEmpty()
            // Подсказка стоит первой: пока уведомления выключены, это главное действие на экране,
            // и оно не должно оказаться за первым экраном.
            if (!notificationsAllowed) {
                item(key = "notifications") {
                    NotificationPrompt(onEnable = { requestNotifications(context, permissionLauncher) })
                }
            }
            if (hasDeposits) {
                item(key = "summary") {
                    SummaryCard(portfolio = portfolio, amountsHidden = amountsHidden, onClick = onOpenTax)
                }
                if (portfolio.activeItems.isNotEmpty()) {
                    item(key = "forecast") {
                        ForecastButton(onClick = onOpenForecast)
                    }
                }
                // Фильтр закрытых стоит только там, где они есть: без них выбор не меняет список.
                if (portfolio.closedItems.isNotEmpty()) {
                    item(key = "deposit-filter") {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            DepositListFilter.entries.forEach { option ->
                                FilterChip(
                                    selected = option == depositFilter,
                                    onClick = { depositFilterName = option.name },
                                    label = { Text(stringResource(option.labelRes)) },
                                )
                            }
                        }
                    }
                }
                // Группировка по типам: текущий — накопительный — вклад — брокер.
                accountGroups(portfolio, filter = depositFilter).forEach { (type, items) ->
                    val collapsed = type.name in collapsedGroupTypes
                    item(key = "header-$type") {
                        GroupHeader(
                            title = type.groupTitle(),
                            totalMinor = portfolio.activeAmountOfAccountType(type),
                            amountsHidden = amountsHidden,
                            collapsed = collapsed,
                            onToggle = {
                                collapsedGroupTypes = if (collapsed) {
                                    collapsedGroupTypes - type.name
                                } else {
                                    collapsedGroupTypes + type.name
                                }
                            },
                        )
                    }
                    if (!collapsed) {
                        items(items, key = { "account-${it.deposit.id}" }) { item ->
                            AccountCard(
                                item = item,
                                today = portfolio.today,
                                amountsHidden = amountsHidden,
                                onClick = { onOpenDeposit(item.deposit.id) },
                            )
                        }
                    }
                }
            }

            if (!hasDeposits) {
                item(key = "empty") {
                    EmptyMessage(
                        title = stringResource(R.string.empty_title),
                        text = stringResource(R.string.empty_text),
                        actionLabel = stringResource(R.string.action_add_deposit),
                        onAction = onAddDeposit,
                    )
                }
            }
        }
    }
}

@Composable
private fun rememberCsvLabels(): CsvLabels {
    val capitalization = Capitalization.entries.associateWith { it.shortLabel() }
    val active = stringResource(R.string.status_active)
    val closed = stringResource(R.string.status_closed)
    return remember { CsvLabels(capitalization = capitalization, statusActive = active, statusClosed = closed) }
}

@Composable
private fun SummaryCard(portfolio: Portfolio, amountsHidden: Boolean, onClick: () -> Unit) {
    // НДФЛ считается только по рублёвым вкладам: валютные проценты в рубль не переводятся.
    val tax = portfolio.taxReport.totalTaxMinor
    val fxItems = portfolio.activeItems.filter { it.deposit.currency != Currency.RUB }
    // При скрытых суммах вместо значения показывается маска — порядок величины не выдаётся.
    fun shown(value: String, currency: Currency = Currency.RUB): String =
        if (amountsHidden) Formatters.maskedMoney(currency) else value
    SectionCard(onClick = onClick) {
        Text(
            text = stringResource(R.string.summary_title, portfolio.activeItems.size),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
        )
        Spacer(Modifier.height(8.dp))
        // Валютные счета пересчитаны в рубли по курсу из настроек.
        InfoRow(
            label = stringResource(R.string.summary_total_rub),
            value = shown(Formatters.moneyRounded(portfolio.totalRubMinor)),
            valueColor = MaterialTheme.colorScheme.primary,
        )
        InfoRow(
            label = stringResource(R.string.summary_expected_rub),
            value = shown(Formatters.moneySigned(portfolio.expectedInterestRubMinor)),
            valueColor = MaterialTheme.colorScheme.primary,
        )
        HorizontalDivider(Modifier.padding(vertical = 8.dp))
        portfolio.activeCurrencies.forEach { currency ->
            val items = portfolio.activeItemsOf(currency)
            val invested = items.sumOf { it.deposit.amountMinor }
            InfoRow(stringResource(R.string.summary_invested), shown(Formatters.moneyRounded(invested, currency), currency))
            // Начисления и проценты показываются только в рублёвом блоке: валютные не попадают
            // ни в НДФЛ, ни в «итого», и в рубль приложение их не переводит.
            if (currency != Currency.RUB) return@forEach
            val interest = items.sumOf { it.totalInterestMinor }
            InfoRow(
                label = stringResource(R.string.summary_accrued),
                value = shown(Formatters.moneySigned(items.sumOf { it.accruedToDateMinor }, currency), currency),
                valueColor = MaterialTheme.colorScheme.primary,
            )
            InfoRow(
                label = stringResource(R.string.summary_expected_interest),
                value = shown(Formatters.moneySigned(interest, currency), currency),
                valueColor = MaterialTheme.colorScheme.primary,
            )
            InfoRow(
                label = stringResource(R.string.summary_tax),
                value = shown(Formatters.moneySigned(-tax)),
                valueColor = MaterialTheme.colorScheme.error,
            )
            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            InfoRow(
                label = stringResource(R.string.summary_net),
                value = shown(Formatters.moneyRounded(invested + interest - tax, currency), currency),
                valueColor = MaterialTheme.colorScheme.primary,
            )
        }
        Spacer(Modifier.height(4.dp))
        if (fxItems.isNotEmpty()) {
            Text(
                text = stringResource(R.string.summary_tax_fx_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            Text(
                text = stringResource(R.string.summary_tax_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** Кнопка перехода к экрану прогноза прироста капитала. */
@Composable
private fun ForecastButton(onClick: () -> Unit) {
    SectionCard(onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = Icons.Default.DateRange,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
            )
            Spacer(Modifier.size(16.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.forecast_screen_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = stringResource(R.string.forecast_button_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun NotificationPrompt(onEnable: () -> Unit) {
    SectionCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = Icons.Default.Notifications,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.size(16.dp))
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.notifications_prompt_title), style = MaterialTheme.typography.titleSmall)
                Text(
                    text = stringResource(R.string.notifications_prompt_text),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        OutlinedButton(onClick = onEnable) {
            Text(stringResource(R.string.notifications_prompt_action))
        }
    }
}

@Composable
private fun EmptyMessage(
    title: String,
    text: String,
    actionLabel: String?,
    onAction: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            imageVector = Icons.Default.DateRange,
            contentDescription = null,
            modifier = Modifier.size(56.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(16.dp))
        Text(title, style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(8.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        if (actionLabel != null) {
            Spacer(Modifier.height(16.dp))
            Button(onClick = onAction) {
                Text(actionLabel)
            }
        }
    }
}

/** Порядок групп на экране: текущий — накопительный — вклад — брокер. */
private val groupOrder = listOf(AccountType.CHECKING, AccountType.SAVINGS, AccountType.DEPOSIT, AccountType.BROKER)

/** Фильтр счетов в группах главного экрана: открытые (по умолчанию), закрытые или все сразу. */
private enum class DepositListFilter(val labelRes: Int) {
    ACTIVE(R.string.filter_active),
    CLOSED(R.string.filter_closed),
    ALL(R.string.filter_all),
}

private fun accountGroups(portfolio: Portfolio, filter: DepositListFilter): List<Pair<AccountType, List<DepositProjection>>> =
    groupOrder.map { type -> type to portfolio.items.filter { it.deposit.accountType == type } }
        .filter { (_, items) -> items.isNotEmpty() }
        .map { (type, items) ->
            val visible = when (filter) {
                DepositListFilter.ALL -> items
                DepositListFilter.ACTIVE -> items.filterNot { it.deposit.isClosed }
                DepositListFilter.CLOSED -> items.filter { it.deposit.isClosed }
            }
            type to sortedForGroupList(visible)
        }
        .filter { (_, items) -> items.isNotEmpty() }

/**
 * Порядок счетов внутри группы: открытые в порядке базы (по ближайшему окончанию),
 * затем закрытые по дате закрытия — раньше закрыт выше.
 */
internal fun sortedForGroupList(items: List<DepositProjection>): List<DepositProjection> =
    items.filterNot { it.deposit.isClosed } +
        items.filter { it.deposit.isClosed }.sortedBy { it.deposit.closedDate }

/**
 * Заголовок группы: тап сворачивает и разворачивает список счетов. Справа — общая
 * сумма открытых счетов группы в рублях по курсу (закрытые в суммах не участвуют),
 * и стрелка состояния.
 */
@Composable
private fun GroupHeader(
    title: String,
    totalMinor: Long,
    amountsHidden: Boolean,
    collapsed: Boolean,
    onToggle: () -> Unit,
) {
    val toggleLabel = stringResource(if (collapsed) R.string.group_expand else R.string.group_collapse)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 40.dp)
            .clickable(onClickLabel = toggleLabel, onClick = onToggle)
            .padding(top = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = if (amountsHidden) {
                Formatters.maskedMoney(Currency.RUB)
            } else {
                Formatters.moneyRounded(totalMinor, Currency.RUB)
            },
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.size(6.dp))
        Icon(
            imageVector = if (collapsed) Icons.Default.KeyboardArrowDown else Icons.Default.KeyboardArrowUp,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun AccountCard(
    item: DepositProjection,
    today: LocalDate,
    amountsHidden: Boolean,
    onClick: () -> Unit,
) {
    when (item.deposit.accountType) {
        AccountType.DEPOSIT -> DepositCard(item, today, amountsHidden, onClick)
        AccountType.SAVINGS -> SavingsCard(item, today, amountsHidden, onClick)
        AccountType.CHECKING, AccountType.BROKER -> SimpleCard(item, amountsHidden, onClick)
    }
}

/** Сумма для показа: при скрытых числах — маска вместо значения. */
private fun shown(value: String, amountsHidden: Boolean, currency: Currency): String =
    if (amountsHidden) Formatters.maskedMoney(currency) else value

/** Накопительный счёт: баланс, текущая ставка с базой и начисленное. */
@Composable
private fun SavingsCard(item: DepositProjection, today: LocalDate, amountsHidden: Boolean, onClick: () -> Unit) {
    val deposit = item.deposit
    SectionCard(onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = deposit.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (deposit.bank.isNotBlank()) {
                    Text(
                        text = deposit.bank,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Text(
                text = if (deposit.isClosed) {
                    stringResource(R.string.card_closed_on, Formatters.dateNumeric(checkNotNull(deposit.closedDate)))
                } else {
                    stringResource(R.string.no_term)
                },
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(12.dp))
        InfoRow(
            stringResource(R.string.card_amount),
            shown(Formatters.moneyRounded(deposit.amountMinor, deposit.currency), amountsHidden, deposit.currency),
        )
        InfoRow(
            label = stringResource(R.string.savings_current_rate),
            value = Formatters.percent(deposit.rateOn(today)) + " · " +
                deposit.interestBase?.label().orEmpty(),
        )
        InfoRow(
            label = stringResource(R.string.summary_accrued),
            value = shown(Formatters.moneySigned(item.accruedToDateMinor, deposit.currency), amountsHidden, deposit.currency),
            valueColor = MaterialTheme.colorScheme.primary,
        )
    }
}

/** Текущий или брокерский счёт: только баланс. */
@Composable
private fun SimpleCard(item: DepositProjection, amountsHidden: Boolean, onClick: () -> Unit) {
    val deposit = item.deposit
    SectionCard(onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = deposit.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (deposit.bank.isNotBlank()) {
                    Text(
                        text = deposit.bank,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        InfoRow(
            stringResource(R.string.card_amount),
            shown(Formatters.moneyRounded(deposit.amountMinor, deposit.currency), amountsHidden, deposit.currency),
        )
    }
}

@Composable
private fun DepositCard(item: DepositProjection, today: LocalDate, amountsHidden: Boolean, onClick: () -> Unit) {
    val deposit = item.deposit
    val daysLeft = ReminderPlanner.daysLeft(deposit, today)
    val statusColor = when {
        deposit.isClosed -> MaterialTheme.colorScheme.onSurfaceVariant
        daysLeft <= 3 -> MaterialTheme.colorScheme.error
        else -> MaterialTheme.colorScheme.primary
    }
    SectionCard(onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = deposit.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (deposit.bank.isNotBlank()) {
                    Text(
                        text = deposit.bank,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Text(
                text = statusText(deposit = deposit, daysLeft = daysLeft),
                style = MaterialTheme.typography.labelLarge,
                color = statusColor,
            )
        }
        Spacer(Modifier.height(12.dp))
        InfoRow(
            stringResource(R.string.card_amount),
            shown(Formatters.moneyRounded(deposit.amountMinor, deposit.currency), amountsHidden, deposit.currency),
        )
        InfoRow(
            label = stringResource(R.string.card_rate),
            value = Formatters.percent(deposit.ratePercent) + " · " + deposit.capitalization.shortLabel(),
        )
        InfoRow(
            label = stringResource(R.string.card_interest),
            value = shown(Formatters.moneySigned(item.totalInterestMinor, deposit.currency), amountsHidden, deposit.currency),
            valueColor = MaterialTheme.colorScheme.primary,
        )
        if (!deposit.isClosed) {
            val elapsedDays = ChronoUnit.DAYS.between(deposit.startDate, minOf(today, deposit.endDate)).coerceAtLeast(0L)
            val progress = if (deposit.termDays > 0) {
                elapsedDays.toFloat() / deposit.termDays
            } else {
                1f
            }
            Spacer(Modifier.height(8.dp))
            // Без точки-ограничителя и отступа на концах: для шкалы срока они лишние.
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier.fillMaxWidth(),
                gapSize = 0.dp,
                drawStopIndicator = {},
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.card_elapsed, (progress * 100).toInt()),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun statusText(deposit: Deposit, daysLeft: Long): String = when {
    deposit.isClosed -> stringResource(R.string.card_closed_on, Formatters.dateNumeric(checkNotNull(deposit.closedDate)))

    daysLeft > 1 -> stringResource(R.string.card_ends_in, Formatters.days(daysLeft))
    daysLeft == 1L -> stringResource(R.string.card_ends_tomorrow)
    daysLeft == 0L -> stringResource(R.string.card_ends_today)
    else -> stringResource(R.string.card_overdue, Formatters.days(-daysLeft))
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(bottom = 8.dp),
    )
}

@Composable
private fun ExportOption(label: String, description: String, onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge)
        Text(
            text = description,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
