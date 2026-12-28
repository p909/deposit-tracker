package ru.nekrasav.deposits.ui.screens.edit

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import java.time.LocalDate
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import ru.nekrasav.deposits.data.AppContainer
import ru.nekrasav.deposits.domain.DepositCalculator
import ru.nekrasav.deposits.domain.model.AccountType
import ru.nekrasav.deposits.domain.model.Capitalization
import ru.nekrasav.deposits.domain.model.Currency
import ru.nekrasav.deposits.domain.model.Deposit
import ru.nekrasav.deposits.domain.model.InterestBase
import ru.nekrasav.deposits.domain.model.RateChange
import ru.nekrasav.deposits.domain.model.TermUnit
import ru.nekrasav.deposits.util.Formatters
import ru.nekrasav.deposits.util.NumberParsing

/** Предварительный расчёт по заполненным полям формы. */
data class DepositPreview(
    val endDate: LocalDate,
    val termDays: Int,
    val totalInterestMinor: Long,
    val payoutMinor: Long,
    val effectiveRatePercent: Double,
    /** Накопительный счёт: начисление за месяц при текущей ставке. */
    val monthlyInterestMinor: Long? = null,
)

/** Редактируемая строка изменения ставки накопительного счёта. */
data class RateChangeDraft(
    val date: String = "",
    val rate: String = "",
    val notifyOn: String = "",
) {
    fun toRateChange(): RateChange? {
        val effective = runCatching { LocalDate.parse(date.trim()) }.getOrNull() ?: return null
        val rate = NumberParsing.parsePositive(rate) ?: return null
        val notify = notifyOn.trim().takeIf { it.isNotBlank() }?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
        return RateChange(effective, rate, notify)
    }

    val isValid: Boolean get() = toRateChange() != null
}

/** Значения полей формы в том виде, в каком их ввёл пользователь. */
data class DepositDraft(
    val name: String = "",
    val bank: String = "",
    val amount: String = "",
    val rate: String = "",
    val currency: Currency = Currency.RUB,
    val accountType: AccountType = AccountType.DEPOSIT,
    val startDate: LocalDate = LocalDate.now(),
    val term: String = "",
    val termUnit: TermUnit = TermUnit.MONTHS,
    val capitalization: Capitalization = Capitalization.MONTHLY,
    val interestBase: InterestBase = InterestBase.DAILY_BALANCE,
    val rateChanges: List<RateChangeDraft> = emptyList(),
    val notes: String = "",
    val showErrors: Boolean = false,
) {
    val amountMinor: Long? get() = NumberParsing.parseMinor(amount)

    val ratePercent: Double? get() = NumberParsing.parsePositive(rate)?.takeIf { it <= MAX_RATE }

    val termValue: Int?
        get() = term.trim().toIntOrNull()?.takeIf { it > 0 && it <= maxTerm(termUnit) }

    /** Ставка нужна вкладу и накопительному счёту; текущему и брокерскому — нет. */
    val rateRequired: Boolean get() = accountType == AccountType.DEPOSIT || accountType == AccountType.SAVINGS

    /** Заполнены ли обязательные поля; название и сумма — обязательно. */
    val isValid: Boolean
        get() = name.isNotBlank() && amountMinor != null && (!rateRequired || ratePercent != null) &&
            (accountType != AccountType.DEPOSIT || termValue != null) &&
            rateChanges.all { it.isValid }

    fun buildEndDate(): LocalDate =
        if (accountType == AccountType.DEPOSIT) {
            DepositCalculator.endDate(startDate, checkNotNull(termValue), termUnit)
        } else {
            // У бессрочных счетов дата окончания не используется.
            startDate
        }

    /** Расчёт по числовым полям (название для расчёта не нужно) или null, если они не заполнены. */
    fun preview(): DepositPreview? {
        val amount = amountMinor ?: return null
        val rate = ratePercent ?: return null
        // Срок вводится ниже суммы и ставки: пока он не заполнен, превью просто не показываем.
        if (accountType == AccountType.DEPOSIT && termValue == null) return null
        val endDate = buildEndDate()
        val deposit = Deposit(
            name = name,
            bank = bank,
            amountMinor = amount,
            ratePercent = rate,
            currency = currency,
            accountType = accountType,
            startDate = startDate,
            termValue = termValue ?: 0,
            termUnit = termUnit,
            capitalization = capitalization,
            endDate = endDate,
            interestBase = interestBase.takeIf { accountType == AccountType.SAVINGS },
            rateChanges = if (accountType == AccountType.SAVINGS) rateChanges.mapNotNull { it.toRateChange() } else emptyList(),
        )
        val interest = DepositCalculator.project(deposit, startDate).totalInterestMinor
        return DepositPreview(
            endDate = endDate,
            termDays = deposit.termDays,
            totalInterestMinor = interest,
            payoutMinor = deposit.amountMinor + interest,
            effectiveRatePercent = DepositCalculator.effectiveRatePercent(deposit, interest),
            monthlyInterestMinor = if (accountType == AccountType.SAVINGS) {
                deposit.amountMinor * rate.toBigDecimal().toLong() / 100L / 12L
            } else {
                null
            },
        )
    }

    companion object {
        const val MAX_RATE = 1000.0
        const val MAX_TERM_MONTHS = 1200
        const val MAX_TERM_DAYS = 36600

        fun maxTerm(unit: TermUnit): Int = when (unit) {
            TermUnit.DAYS -> MAX_TERM_DAYS
            TermUnit.MONTHS -> MAX_TERM_MONTHS
        }

        fun fromDeposit(deposit: Deposit): DepositDraft = DepositDraft(
            name = deposit.name,
            bank = deposit.bank,
            amount = Formatters.plainMoney(deposit.amountMinor),
            rate = Formatters.inputNumber(deposit.ratePercent),
            currency = deposit.currency,
            accountType = deposit.accountType,
            startDate = deposit.startDate,
            term = deposit.termValue.toString(),
            termUnit = deposit.termUnit,
            capitalization = deposit.capitalization,
            interestBase = deposit.interestBase ?: InterestBase.DAILY_BALANCE,
            rateChanges = deposit.rateChanges.map { change ->
                RateChangeDraft(
                    date = change.effectiveDate.toString(),
                    rate = Formatters.inputNumber(change.ratePercent),
                    notifyOn = change.notifyOn?.toString().orEmpty(),
                )
            },
            notes = deposit.notes,
        )
    }
}

class DepositEditViewModel(
    private val container: AppContainer,
    private val depositId: Long?,
) : ViewModel() {
    private val _draft = MutableStateFlow(DepositDraft())
    val draft: StateFlow<DepositDraft> = _draft.asStateFlow()

    /** Форма заполнена исходными данными: для нового счёта — сразу, для существующего — после чтения из базы. */
    private val _isReady = MutableStateFlow(depositId == null)
    val isReady: StateFlow<Boolean> = _isReady.asStateFlow()

    private val _events = Channel<Event>(Channel.BUFFERED)
    val events: Flow<Event> = _events.receiveAsFlow()

    /** Редактируемый счёт или null при создании нового. */
    private var existing: Deposit? = null

    init {
        if (depositId != null) {
            viewModelScope.launch {
                val deposit = container.depositRepository.get(depositId)
                if (deposit == null) {
                    // Счёт удалён, пока был открыт экран редактирования.
                    _events.send(Event.Saved)
                } else {
                    existing = deposit
                    _draft.value = DepositDraft.fromDeposit(deposit)
                    _isReady.value = true
                }
            }
        }
    }

    fun update(transform: (DepositDraft) -> DepositDraft) {
        _draft.value = transform(_draft.value)
    }

    fun updateRateChange(index: Int, transform: (RateChangeDraft) -> RateChangeDraft) {
        update { draft ->
            val rows = draft.rateChanges.toMutableList()
            if (index in rows.indices) rows[index] = transform(rows[index])
            draft.copy(rateChanges = rows)
        }
    }

    fun addRateChange() {
        update { it.copy(rateChanges = it.rateChanges + RateChangeDraft()) }
    }

    fun removeRateChange(index: Int) {
        update { draft -> draft.copy(rateChanges = draft.rateChanges.filterIndexed { i, _ -> i != index }) }
    }

    /** Сохраняет счёт или, если форма заполнена не полностью, показывает ошибки в полях. */
    fun save() {
        // До загрузки существующего счёта сохранение создало бы дубликат.
        if (!isReady.value) return
        val current = _draft.value
        if (!current.isValid) {
            _draft.value = current.copy(showErrors = true)
            return
        }
        val amountMinor = checkNotNull(current.amountMinor)
        val ratePercent = current.ratePercent ?: 0.0
        val termValue = current.termValue ?: 0
        val endDate = current.buildEndDate()
        viewModelScope.launch {
            val previous = existing
            val saved = Deposit(
                id = previous?.id ?: 0L,
                name = current.name.trim(),
                bank = current.bank.trim(),
                amountMinor = amountMinor,
                ratePercent = ratePercent,
                currency = current.currency,
                accountType = current.accountType,
                startDate = current.startDate,
                termValue = termValue,
                termUnit = current.termUnit,
                capitalization = current.capitalization,
                endDate = endDate,
                closedDate = previous?.closedDate,
                notes = current.notes.trim(),
                // При переносе дат отправленные напоминания больше не соответствуют сроку.
                notifiedDaysBefore = if (previous != null &&
                    (previous.startDate != current.startDate || previous.endDate != endDate)
                ) {
                    emptySet()
                } else {
                    previous?.notifiedDaysBefore.orEmpty()
                },
                interestBase = current.interestBase.takeIf { current.accountType == AccountType.SAVINGS },
                rateChanges = if (current.accountType == AccountType.SAVINGS) {
                    current.rateChanges.mapNotNull { it.toRateChange() }.sortedBy { it.effectiveDate }
                } else {
                    emptyList()
                },
            )
            container.depositRepository.save(saved)
            container.rescheduleReminders()
            _events.send(Event.Saved)
        }
    }

    /** События, после которых экран нужно закрыть. */
    sealed interface Event {
        data object Saved : Event
    }
}
