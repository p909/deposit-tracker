package ru.nekrasav.deposits.export

import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.time.format.DateTimeParseException
import ru.nekrasav.deposits.domain.DepositCalculator
import ru.nekrasav.deposits.domain.model.AccountType
import ru.nekrasav.deposits.domain.model.Capitalization
import ru.nekrasav.deposits.domain.model.Currency
import ru.nekrasav.deposits.domain.model.Deposit
import ru.nekrasav.deposits.domain.model.InterestBase
import ru.nekrasav.deposits.domain.model.RateChange
import ru.nekrasav.deposits.domain.model.TermUnit

/** Ошибка импорта: понятное пользователю описание того, что не так с файлом. */
class ImportException(message: String) : Exception(message)

/** Данные, восстановленные из JSON-файла и готовые к записи в базу. */
data class ImportedData(
    val deposits: List<Deposit>,
    /** Ключевые ставки ЦБ по годам, заданные в файле. */
    val keyRates: Map<Int, Double>,
)

/**
 * Разбор JSON-файла формата [JsonExport] обратно в модель: вклады и ключевые ставки.
 * Производные поля файла (сводка, начисления, проценты по годам, эффективная ставка)
 * не читаются — приложение пересчитывает их само; плановая дата окончания также
 * пересчитывается из даты открытия и срока, как в редакторе. Незнакомые поля
 * пропускаются, поэтому файлы будущих версий читаемы частично.
 */
object JsonImport {

    /** Диапазон правдоподобных значений ключевой ставки, %. */
    private val KEY_RATE_RANGE = 0.0..200.0

    /** Диапазон правдоподобных лет для ключевых ставок. */
    private val YEAR_RANGE = 1900..2999

    fun parse(text: String): ImportedData {
        val root = try {
            JsonParser.parse(text)
        } catch (e: JsonParser.Exception) {
            throw ImportException("файл повреждён (${e.message})")
        }
        if (root !is JsonObject) throw ImportException("в корне файла ожидался объект")
        checkField(root, "format", JsonExport.FORMAT)
        checkEnumField(root, "currency", "RUB")
        checkEnumField(root, "amountUnit", "rubles")
        val schemaVersion = intNumber(required(root, "schemaVersion", "файл"), "файл", "schemaVersion")
        if (schemaVersion != JsonExport.SCHEMA_VERSION) {
            throw ImportException(
                "версия структуры $schemaVersion не поддерживается (ожидалась ${JsonExport.SCHEMA_VERSION})",
            )
        }
        val deposits = items(root, "deposits").mapIndexed { index, value -> deposit(value, index + 1) }
        val duplicatedId = deposits.filter { it.id != 0L }
            .groupingBy { it.id }.eachCount().filterValues { it > 1 }.keys.firstOrNull()
        if (duplicatedId != null) throw ImportException("в файле несколько вкладов с номером $duplicatedId")
        return ImportedData(deposits = deposits, keyRates = keyRates(root["taxByYear"]))
    }

    // Вклады

    private fun deposit(value: JsonValue, position: Int): Deposit {
        if (value !is JsonObject) throw ImportException("вклад №$position: ожидался объект")
        val what = "вклад №$position"
        val name = stringField(value, "name", what)
        if (name.isBlank()) throw ImportException("$what: пустое название")
        val label = "$what «$name»"
        val bank = stringFieldOrEmpty(value, "bank", position)
        val notes = stringFieldOrEmpty(value, "notes", position)
        // Файлы ранних версий без поля currency читаются как рублёвые.
        val currency = optional(value, "currency")
            ?.let { Currency.valueOf(enumText(it, what, "валюта", namesOf(Currency.entries))) }
            ?: Currency.RUB
        val status = optional(value, "status")
            ?.let { enumText(it, label, "статус", listOf("ACTIVE", "CLOSED")) }
            ?: "ACTIVE"
        val amountMinor = moneyMinor(required(value, "amount", label), label, "сумма")
        if (amountMinor <= 0) throw ImportException("$label: сумма должна быть больше нуля")
        // Тип счёта: файлы без поля — вклады (совместимость с ранними версиями).
        val accountType = optional(value, "accountType")
            ?.let { AccountType.valueOf(enumText(it, label, "тип счёта", namesOf(AccountType.entries))) }
            ?: AccountType.DEPOSIT
        val rate = if (accountType == AccountType.DEPOSIT || accountType == AccountType.SAVINGS) {
            decimalNumber(required(value, "ratePercent", label), label, "ставка").toDouble()
        } else {
            optional(value, "ratePercent")?.let {
                decimalNumber(it, label, "ставка").toDouble()
            } ?: 0.0
        }
        if (rate < 0 || !rate.isFinite()) throw ImportException("$label: ставка должна быть неотрицательной")
        val capitalization = optional(value, "capitalization")
            ?.let { Capitalization.valueOf(enumText(it, what, "капитализация", namesOf(Capitalization.entries))) }
            ?: Capitalization.NONE_END
        // Дата открытия обязательна для вкладов; бессрочным счетам по умолчанию ставится сегодня.
        val startDate = if (accountType == AccountType.DEPOSIT) {
            dateField(value, "startDate", what)
        } else {
            optional(value, "startDate")?.let { dateField(value, "startDate", what) } ?: LocalDate.now()
        }
        val term: Pair<Int, TermUnit> = if (accountType == AccountType.DEPOSIT) {
            val term = value["term"] as? JsonObject ?: throw ImportException("$what: нет поля «term» со сроком")
            val termValue = intNumber(required(term, "value", "$what, срок"), what, "срок")
            if (termValue < 1) throw ImportException("$what: срок должен быть не меньше одного дня или месяца")
            val termUnit = enumText(
                required(term, "unit", "$what, срок"),
                what,
                "единица срока",
                namesOf(TermUnit.entries),
            ).let(TermUnit::valueOf)
            termValue to termUnit
        } else {
            // У бессрочных счетов срока нет.
            0 to TermUnit.MONTHS
        }
        val (termValue, termUnit) = term
        val interestBase = optional(value, "interestBase")
            ?.let { InterestBase.valueOf(enumText(it, what, "база начисления", namesOf(InterestBase.entries))) }
        val rateChanges = optional(value, "rateChanges")?.let { changes ->
            if (changes !is JsonArray) throw ImportException("$what: поле «rateChanges» должно быть массивом")
            changes.items.mapIndexed { index, item ->
                if (item !is JsonObject) throw ImportException("$what: rateChanges[$index] — ожидался объект")
                val changeDate = dateField(item, "date", "$what, rateChanges[$index]")
                val changeRate = decimalNumber(
                    required(item, "ratePercent", "$what, rateChanges[$index]"),
                    what,
                    "ставка",
                ).toDouble()
                val notify = item["notifyOn"]?.let { dateField(item, "notifyOn", "$what, rateChanges[$index]") }
                RateChange(changeDate, changeRate, notify)
            }.sortedBy { it.effectiveDate }
        }.orEmpty()
        // Дата окончания вклада пересчитывается: в файле могла остаться устаревшая.
        val endDate = if (accountType == AccountType.DEPOSIT) {
            DepositCalculator.endDate(startDate, termValue, termUnit)
        } else {
            startDate
        }
        val closedDate = when (status) {
            "CLOSED" -> {
                if (optional(value, "closedDate") == null) {
                    throw ImportException("$what: у закрытого счёта нет даты закрытия")
                }
                val closed = dateField(value, "closedDate", what)
                // Закрытие позже плановой даты окончания допустимо: вклад пролонгировался
                // или деньги лежали сверх срока; проценты считаются до даты закрытия.
                if (closed < startDate) throw ImportException("$what: дата закрытия раньше даты открытия")
                closed
            }
            else -> null
        }
        val id = optional(value, "id")?.let { longNumber(it, what, "номер вклада") } ?: 0L
        if (id < 0) throw ImportException("$what: номер вклада не может быть отрицательным")
        return Deposit(
            id = id,
            name = name,
            bank = bank,
            amountMinor = amountMinor,
            ratePercent = rate,
            currency = currency,
            accountType = accountType,
            startDate = startDate,
            termValue = termValue,
            termUnit = termUnit,
            capitalization = capitalization,
            endDate = endDate,
            closedDate = closedDate,
            notes = notes,
            interestBase = interestBase?.takeIf { accountType == AccountType.SAVINGS },
            rateChanges = rateChanges.takeIf { accountType == AccountType.SAVINGS } ?: emptyList(),
        )
    }

    // Ключевые ставки

    private fun keyRates(value: JsonValue?): Map<Int, Double> {
        val array = when (value) {
            null -> return emptyMap()
            is JsonArray -> value.items
            else -> throw ImportException("taxByYear: ожидался массив")
        }
        val rates = array.mapIndexed { index, item ->
            val what = "taxByYear[$index]"
            if (item !is JsonObject) throw ImportException("$what: ожидался объект")
            val year = intNumber(required(item, "year", what), what, "год")
            if (year !in YEAR_RANGE) throw ImportException("$what: неправдоподобный год $year")
            val rate = decimalNumber(required(item, "keyRatePercent", what), what, "ключевая ставка").toDouble()
            if (rate !in KEY_RATE_RANGE || !rate.isFinite()) {
                throw ImportException("$what: неправдоподобная ключевая ставка $rate")
            }
            year to rate
        }
        val duplicatedYear = rates.groupingBy { it.first }.eachCount().filterValues { it > 1 }.keys.firstOrNull()
        if (duplicatedYear != null) throw ImportException("в файле два блока налога за $duplicatedYear год")
        return rates.toMap()
    }

    // Чтение полей

    private fun required(obj: JsonObject, field: String, what: String): JsonValue =
        obj[field] ?: throw ImportException("$what: нет поля «$field»")

    private fun optional(obj: JsonObject, field: String): JsonValue? = obj[field]

    private fun stringField(obj: JsonObject, field: String, what: String): String = when (val value = required(obj, field, what)) {
        is JsonString -> value.value
        else -> throw ImportException("$what: поле «$field» должно быть строкой")
    }

    private fun stringFieldOrEmpty(obj: JsonObject, field: String, position: Int): String =
        obj[field]?.let { stringField(obj, field, "вклад №$position") } ?: ""

    private fun enumText(value: JsonValue, what: String, field: String, allowed: List<String>): String {
        if (value !is JsonString) throw ImportException("$what: поле «$field» должно быть строкой")
        val text = value.value.trim().uppercase()
        if (text !in allowed) {
            throw ImportException("$what: неизвестное значение поля «$field» — «${value.value}»")
        }
        return text
    }

    private fun <T : Enum<T>> namesOf(values: List<T>): List<String> = values.map { it.name }

    /** Необязательное поле-метка (currency, amountUnit): если есть, должно совпадать с ожидаемым. */
    private fun checkEnumField(obj: JsonObject, field: String, expected: String) {
        val value = obj[field] ?: return
        if (value !is JsonString || value.value != expected) {
            throw ImportException("поле «$field» должно быть «$expected»")
        }
    }

    private fun checkField(obj: JsonObject, field: String, expected: String) {
        when (val value = obj[field]) {
            null -> throw ImportException("нет поля «$field» — это не файл этого приложения")
            is JsonString -> if (value.value != expected) {
                throw ImportException("поле «$field» = «${value.value}», ожидалось «$expected»")
            }
            else -> throw ImportException("поле «$field» должно быть строкой")
        }
    }

    private fun items(obj: JsonObject, field: String): List<JsonValue> {
        val value = required(obj, field, field)
        if (value !is JsonArray) throw ImportException("поле «$field» должно быть массивом")
        return value.items
    }

    private fun intNumber(value: JsonValue, what: String, field: String): Int {
        val decimal = decimalNumber(value, what, field)
        return try {
            decimal.intValueExact()
        } catch (_: ArithmeticException) {
            throw ImportException("$what: поле «$field» — слишком большое число")
        }
    }

    private fun longNumber(value: JsonValue, what: String, field: String): Long {
        val decimal = decimalNumber(value, what, field)
        return try {
            decimal.longValueExact()
        } catch (_: ArithmeticException) {
            throw ImportException("$what: поле «$field» — слишком большое число")
        }
    }

    /** Сумма в рублях из файла — в копейки; дробные копейки округляются по банковским правилам. */
    private fun moneyMinor(value: JsonValue, what: String, field: String): Long {
        val minor = decimalNumber(value, what, field).movePointRight(2).setScale(0, RoundingMode.HALF_UP)
        return try {
            minor.longValueExact()
        } catch (_: ArithmeticException) {
            throw ImportException("$what: поле «$field» — слишком большая сумма")
        }
    }

    private fun decimalNumber(value: JsonValue, what: String, field: String): BigDecimal = when (value) {
        is JsonNumber -> try {
            BigDecimal(value.literal)
        } catch (_: NumberFormatException) {
            throw ImportException("$what: поле «$field» — неправильное число «${value.literal}»")
        }
        else -> throw ImportException("$what: поле «$field» должно быть числом")
    }

    private fun dateField(obj: JsonObject, field: String, what: String): LocalDate =
        when (val value = required(obj, field, what)) {
            is JsonString -> try {
                LocalDate.parse(value.value)
            } catch (_: DateTimeParseException) {
                throw ImportException("$what: дата «${value.value}» не в формате ГГГГ-ММ-ДД")
            }
            else -> throw ImportException("$what: поле «$field» должно быть датой")
        }
}
