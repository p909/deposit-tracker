package ru.nekrasav.deposits.util

import ru.nekrasav.deposits.domain.model.Currency
import ru.nekrasav.deposits.domain.model.TermUnit
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

private val RUSSIAN: Locale = Locale.Builder().setLanguage("ru").setRegion("RU").build()
private val NON_BREAKING_SPACE = "\u00A0"

/** Разбор чисел, введённых пользователем в русских обозначениях («1 000 000,50»). */
object NumberParsing {
    /** Сумма в копейках или null, если строка не является положительной суммой. */
    fun parseMinor(text: String): Long? {
        val normalized = normalize(text) ?: return null
        return try {
            val value = BigDecimal(normalized).setScale(2, RoundingMode.HALF_UP)
            val minor = value.movePointRight(2).longValueExact()
            if (minor > 0) minor else null
        } catch (_: ArithmeticException) {
            null
        } catch (_: NumberFormatException) {
            null
        }
    }

    /** Положительное число или null, если строка не разбирается. */
    fun parsePositive(text: String): Double? {
        val normalized = normalize(text) ?: return null
        return try {
            val value = BigDecimal(normalized).toDouble()
            if (value.isFinite() && value > 0.0) value else null
        } catch (_: NumberFormatException) {
            null
        }
    }

    private fun normalize(text: String): String? {
        // isWhitespace покрывает обычные и неразрывные пробелы (U+00A0, U+202F).
        val cleaned = text.filterNot { it.isWhitespace() }
        if (cleaned.isEmpty()) return null
        return cleaned.replace(',', '.')
    }
}

/** Форматирование сумм, процентов и дат для русского интерфейса. */
object Formatters {
    private const val AMOUNT_MASK = "••• •••"

    private val LONG_DATE: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMMM yyyy", RUSSIAN)
    private val NUMERIC_DATE: DateTimeFormatter = DateTimeFormatter.ofPattern("dd.MM.yyyy", RUSSIAN)
    // LLLL — месяц в именительном падеже («декабрь»), как принято в заголовках календаря.
    private val MONTH_YEAR: DateTimeFormatter = DateTimeFormatter.ofPattern("LLLL yyyy 'г.'", RUSSIAN)
    private val MONTH: DateTimeFormatter = DateTimeFormatter.ofPattern("LLLL", RUSSIAN)
    private val SHORT_MONTH: DateTimeFormatter = DateTimeFormatter.ofPattern("MMM", RUSSIAN)
    private val SHORT_MONTH_YEAR: DateTimeFormatter = DateTimeFormatter.ofPattern("MMM yy", RUSSIAN)

    private fun decimalPattern(pattern: String): DecimalFormat =
        DecimalFormat(pattern, DecimalFormatSymbols.getInstance(RUSSIAN))

    /** «1 234 567,89 ₽» или та же сумма в валюте вклада: «1 234,56 $». */
    fun money(minor: Long, currency: Currency = Currency.RUB): String =
        decimalPattern("#,##0.00").format(minor / 100.0) + NON_BREAKING_SPACE + currency.symbol

    /** «1 234 568 ₽» — без копеек. */
    fun moneyRounded(minor: Long, currency: Currency = Currency.RUB): String =
        decimalPattern("#,##0").format(minor / 100.0) + NON_BREAKING_SPACE + currency.symbol

    /** Маска скрытой суммы: «••• ••• ₽». Постоянной длины, чтобы не выдавать порядок величины. */
    fun maskedMoney(currency: Currency = Currency.RUB): String = AMOUNT_MASK + NON_BREAKING_SPACE + currency.symbol

    /**
     * Короткая сумма для подписей диаграммы: «4,25 млн ₽», «1,5 млрд ₽».
     * До миллиона — как [moneyRounded]: сокращение «тыс.» в русском длиннее самих цифр.
     */
    fun compactMoney(minor: Long, currency: Currency = Currency.RUB): String {
        val rubles = minor / 100.0
        val (divisor, suffix) = when {
            abs(rubles) >= 1_000_000_000 -> 1_000_000_000.0 to "млрд"
            abs(rubles) >= 1_000_000 -> 1_000_000.0 to "млн"
            else -> return moneyRounded(minor, currency)
        }
        return decimalPattern("#,##0.##").format(rubles / divisor) + NON_BREAKING_SPACE + suffix + NON_BREAKING_SPACE + currency.symbol
    }

    /** Сумма со знаком без копеек: «+ 1 234 ₽» или «− 1 234 ₽»; для нуля знак не ставится. */
    fun moneySigned(minor: Long, currency: Currency = Currency.RUB): String = signed(minor) { moneyRounded(it, currency) }

    /** Сумма со знаком и копейками: «+ 1 234,56 ₽» или «− 1 234,56 ₽». */
    fun moneySignedExact(minor: Long, currency: Currency = Currency.RUB): String = signed(minor) { money(it, currency) }

    private fun signed(minor: Long, format: (Long) -> String): String {
        val body = format(abs(minor))
        return when {
            minor > 0 -> "+$NON_BREAKING_SPACE$body"
            minor < 0 -> "−$NON_BREAKING_SPACE$body"
            else -> body
        }
    }

    /** Сумма для полей ввода, CSV и таблиц: «1234567,89» без разделителей и знака валюты. */
    fun plainMoney(minor: Long): String = decimalPattern("0.00").format(minor / 100.0)

    /** Число для отображения: «16,5»; не больше двух знаков после запятой — «17,08». */
    fun plainNumber(value: Double): String = decimalPattern("0.##").format(value)

    /** Число без округления (до шести знаков) — для полей ввода и CSV, где важна точность значения. */
    fun inputNumber(value: Double): String = decimalPattern("0.######").format(value)

    /** «16,5 %». */
    fun percent(value: Double): String = plainNumber(value) + NON_BREAKING_SPACE + "%"

    /** «+ 18,6 %» или «− 18,6 %»; для нуля знак не ставится. */
    fun percentSigned(value: Double): String = when {
        value > 0 -> "+$NON_BREAKING_SPACE" + percent(value)
        value < 0 -> "−$NON_BREAKING_SPACE" + percent(-value)
        else -> percent(value)
    }

    /** «21 декабря 2026». */
    fun date(date: LocalDate): String = LONG_DATE.format(date)

    /** «21.12.2026». */
    fun dateNumeric(date: LocalDate): String = NUMERIC_DATE.format(date)

    /**
     * Дата в две строки — день над месяцем — для подписи под столбцом диаграммы:
     * «21⏎дек.», с годом — «21⏎дек. 26». Узкая подпись оставляет место датам соседних столбцов.
     */
    fun dateLabel(date: LocalDate, withYear: Boolean = false): String =
        date.dayOfMonth.toString() + "\n" + if (withYear) SHORT_MONTH_YEAR.format(date) else SHORT_MONTH.format(date)

    /** «Декабрь 2026 г.» — заголовок месяца в календаре. */
    fun monthYear(month: YearMonth): String = MONTH_YEAR.format(month).replaceFirstChar { it.titlecase(RUSSIAN) }

    /** «Декабрь» — название месяца само по себе (выбор года в календаре). */
    fun month(month: YearMonth): String = MONTH.format(month).replaceFirstChar { it.titlecase(RUSSIAN) }

    /** «3 мес.» или «110 дн.» */
    fun term(value: Int, unit: TermUnit): String = when (unit) {
        TermUnit.DAYS -> "$value дн."
        TermUnit.MONTHS -> "$value мес."
    }

    /** «день / дня / дней» с учётом числа. */
    fun daysWord(count: Long): String = plural(count, "день", "дня", "дней")

    /** «1 день», «2 дня», «5 дней». */
    fun days(count: Long): String = "$count ${daysWord(count)}"

    /** «1 месяц», «2 месяца», «5 месяцев». */
    fun months(count: Long): String = "$count ${plural(count, "месяц", "месяца", "месяцев")}"

    /** «1 год», «2 года», «5 лет». */
    fun years(count: Long): String = "$count ${plural(count, "год", "года", "лет")}"

    private fun plural(n: Long, one: String, few: String, many: String): String {
        val mod10 = (n % 10).toInt()
        val mod100 = (n % 100).toInt()
        return when {
            mod10 == 1 && mod100 != 11 -> one
            mod10 in 2..4 && mod100 !in 12..14 -> few
            else -> many
        }
    }
}
